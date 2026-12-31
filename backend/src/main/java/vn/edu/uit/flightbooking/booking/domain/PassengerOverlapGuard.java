package vn.edu.uit.flightbooking.booking.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vn.edu.uit.flightbooking.booking.BookingApi.TimeWindow;
import vn.edu.uit.flightbooking.booking.domain.BookingRequest.PassengerRequest;
import vn.edu.uit.flightbooking.common.BusinessException;
import vn.edu.uit.flightbooking.common.ErrorCode;
import vn.edu.uit.flightbooking.common.SettingKey;
import vn.edu.uit.flightbooking.common.SettingsApi;
import vn.edu.uit.flightbooking.flight.FlightApi.PricedJourney;
import vn.edu.uit.flightbooking.flight.FlightApi.PricedSegment;

/**
 * Kiểm tra chống chồng lấn lịch bay theo từng hành khách (spec §3.13) kèm khoá advisory theo thứ tự tăng dần
 * {@code (id_type, id_number)} trên các đường ghi (giữ chỗ, đổi chuyến) để chống race condition.
 */
@Component
public class PassengerOverlapGuard {

	private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

	private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private record ExistingSegment(String flightNumber, OffsetDateTime departureLocal, OffsetDateTime arrivalLocal) {

		Instant departureInstant() {
			return departureLocal.toInstant();
		}

		Instant arrivalInstant() {
			return arrivalLocal.toInstant();
		}

	}

	private record BookingPassenger(String fullName, DocumentType idType, String idNumber) {
	}

	private final JdbcClient jdbc;

	private final SettingsApi settings;

	PassengerOverlapGuard(JdbcClient jdbc, SettingsApi settings) {
		this.jdbc = jdbc;
		this.settings = settings;
	}

	/**
	 * Khoá advisory mức transaction theo thứ tự tăng dần mã khoá 64-bit {@code hashtextextended(id_type:id_number, 0)}
	 * trước khi kiểm tra trùng giờ và ghi booking. Tự động nhả khi transaction commit hoặc rollback.
	 */
	public void lockPassengers(List<PassengerRequest> passengers) {
		List<String> keys = passengers.stream()
			.filter(p -> p.idType() != null && p.idNumber() != null)
			.map(p -> p.idType().name() + ":" + p.idNumber())
			.distinct()
			.toList();
		if (keys.isEmpty()) {
			return;
		}
		List<Long> lockKeys = jdbc.sql("""
				SELECT DISTINCT hashtextextended(k, 0) AS lock_key
				FROM unnest(:keys) AS k
				ORDER BY lock_key
				""")
			.param("keys", keys.toArray(String[]::new))
			.query(Long.class)
			.list();
		lockKeys.forEach(this::advisoryLock);
	}

	/** Khoá advisory mức transaction cho toàn bộ hành khách của booking đang đổi chuyến, cùng thứ tự khoá 64-bit. */
	public void lockBookingPassengers(long bookingId) {
		List<Long> lockKeys = jdbc.sql("""
				SELECT DISTINCT hashtextextended(id_type || ':' || id_number, 0) AS lock_key
				FROM passengers
				WHERE booking_id = ?
				ORDER BY lock_key
				""")
			.param(bookingId)
			.query(Long.class)
			.list();
		lockKeys.forEach(this::advisoryLock);
	}

	/**
	 * Kiểm tra trùng khung giờ khi báo giá / giữ chỗ: kiểm tra khoảng đệm giữa các chiều khác nhau trong cùng booking
	 * (nếu khứ hồi) và giữa toàn bộ chặng mới với các chặng ACTIVE/PENDING_CHANGE của booking PENDING_PAYMENT/ISSUED
	 * khác (không phân biệt tài khoản đặt).
	 */
	public void checkNewBooking(List<PassengerRequest> passengers, List<PricedJourney> journeys) {
		Duration buffer = buffer();
		checkCrossJourneysInBooking(passengers, journeys, buffer);
		List<TimeWindow> windows = journeys.stream()
			.flatMap(j -> j.segments().stream())
			.map(s -> new TimeWindow(s.departureTime().toInstant(), s.arrivalTime().toInstant()))
			.toList();
		for (PassengerRequest p : passengers) {
			if (p.idType() == null || p.idNumber() == null) {
				continue;
			}
			String fullName = p.lastName() + " " + p.firstName();
			checkAgainstExisting(fullName, p.idType(), p.idNumber(), windows, null, buffer);
		}
	}

	/**
	 * Kiểm tra trùng khung giờ khi đổi chuyến cho toàn bộ hành khách của booking, loại trừ các chặng thuộc chính chiều
	 * đang được đổi ({@code excludeJourneyId}).
	 */
	public void checkForReschedule(long bookingId, long excludeJourneyId, List<TimeWindow> newSegments,
			boolean acquireLocks) {
		if (acquireLocks) {
			lockBookingPassengers(bookingId);
		}
		Duration buffer = buffer();
		List<BookingPassenger> passengers = jdbc.sql("""
				SELECT last_name || ' ' || first_name AS full_name, id_type, id_number
				FROM passengers
				WHERE booking_id = ?
				ORDER BY id
				""")
			.param(bookingId)
			.query((rs, n) -> new BookingPassenger(rs.getString("full_name"),
					DocumentType.valueOf(rs.getString("id_type")), rs.getString("id_number")))
			.list();
		for (BookingPassenger p : passengers) {
			checkAgainstExisting(p.fullName(), p.idType(), p.idNumber(), newSegments, excludeJourneyId, buffer);
		}
	}

	private void checkCrossJourneysInBooking(List<PassengerRequest> passengers, List<PricedJourney> journeys,
			Duration buffer) {
		if (journeys.size() < 2 || passengers.isEmpty()) {
			return;
		}
		PassengerRequest first = passengers.getFirst();
		String fullName = first.lastName() + " " + first.firstName();
		for (int i = 0; i < journeys.size(); i++) {
			for (int j = i + 1; j < journeys.size(); j++) {
				for (PricedSegment a : journeys.get(i).segments()) {
					for (PricedSegment b : journeys.get(j).segments()) {
						if (overlaps(a.departureTime().toInstant(), a.arrivalTime().toInstant(),
								b.departureTime().toInstant(), b.arrivalTime().toInstant(), buffer)) {
							throw new BusinessException(ErrorCode.PASSENGER_SCHEDULE_CONFLICT,
									"Hành khách %s (%s %s) có chuyến bay %s (%s–%s ngày %s) trùng khung giờ với chiều còn lại"
										.formatted(fullName, first.idType().label(), first.idNumber(),
												a.flightNumber(), TIME_FMT.format(a.departureTime()),
												TIME_FMT.format(a.arrivalTime()), DATE_FMT.format(a.departureTime())));
						}
					}
				}
			}
		}
	}

	private void checkAgainstExisting(String fullName, DocumentType idType, String idNumber,
			List<TimeWindow> candidates, Long excludeJourneyId, Duration buffer) {
		if (candidates.isEmpty()) {
			return;
		}
		Instant minStart = candidates.stream()
			.map(TimeWindow::departure)
			.min(Instant::compareTo)
			.orElseThrow()
			.minus(buffer);
		Instant maxEnd = candidates.stream()
			.map(TimeWindow::arrival)
			.max(Instant::compareTo)
			.orElseThrow()
			.plus(buffer);

		StringBuilder sql = new StringBuilder("""
				SELECT f.flight_number,
				       f.departure_time, dep.timezone AS departure_timezone,
				       f.arrival_time, arr.timezone AS arrival_timezone
				FROM passengers p
				JOIN bookings b ON b.id = p.booking_id
				JOIN booking_journeys j ON j.booking_id = b.id
				JOIN booking_segments s ON s.journey_id = j.id
				JOIN flights f ON f.id = s.flight_id
				JOIN airports dep ON dep.code = f.departure_airport
				JOIN airports arr ON arr.code = f.arrival_airport
				WHERE p.id_type = :idType
				  AND p.id_number = :idNumber
				  AND b.status IN ('PENDING_PAYMENT', 'ISSUED')
				  AND s.status IN ('ACTIVE', 'PENDING_CHANGE')
				  AND f.departure_time < :maxEnd
				  AND f.arrival_time > :minStart
				""");
		Map<String, Object> params = new HashMap<>();
		params.put("idType", idType.name());
		params.put("idNumber", idNumber);
		params.put("minStart", minStart.atOffset(ZoneOffset.UTC));
		params.put("maxEnd", maxEnd.atOffset(ZoneOffset.UTC));
		if (excludeJourneyId != null) {
			sql.append(" AND s.journey_id <> :excludeJourneyId");
			params.put("excludeJourneyId", excludeJourneyId);
		}
		sql.append(" ORDER BY f.departure_time");

		List<ExistingSegment> existing = jdbc.sql(sql.toString())
			.params(params)
			.query((rs, n) -> new ExistingSegment(rs.getString("flight_number"),
					rs.getObject("departure_time", OffsetDateTime.class)
						.atZoneSameInstant(ZoneId.of(rs.getString("departure_timezone")))
						.toOffsetDateTime(),
					rs.getObject("arrival_time", OffsetDateTime.class)
						.atZoneSameInstant(ZoneId.of(rs.getString("arrival_timezone")))
						.toOffsetDateTime()))
			.list();

		for (ExistingSegment ex : existing) {
			for (TimeWindow cand : candidates) {
				if (overlaps(cand.departure(), cand.arrival(), ex.departureInstant(), ex.arrivalInstant(), buffer)) {
					throw new BusinessException(ErrorCode.PASSENGER_SCHEDULE_CONFLICT,
							"Hành khách %s (%s %s) đã có chuyến bay %s (%s–%s ngày %s) trùng khung giờ".formatted(
									fullName, idType.label(), idNumber, ex.flightNumber(),
									TIME_FMT.format(ex.departureLocal()), TIME_FMT.format(ex.arrivalLocal()),
									DATE_FMT.format(ex.departureLocal())));
				}
			}
		}
	}

	private static boolean overlaps(Instant depA, Instant arrA, Instant depB, Instant arrB, Duration buffer) {
		return depA.isBefore(arrB.plus(buffer)) && depB.isBefore(arrA.plus(buffer));
	}

	private Duration buffer() {
		return Duration.ofMinutes(settings.getInt(SettingKey.BOOKING_PASSENGER_OVERLAP_BUFFER_MINUTES));
	}

	private void advisoryLock(long lockKey) {
		jdbc.sql("SELECT pg_advisory_xact_lock(?)")
			.param(lockKey)
			.query((rs, n) -> 1)
			.single();
	}

}
