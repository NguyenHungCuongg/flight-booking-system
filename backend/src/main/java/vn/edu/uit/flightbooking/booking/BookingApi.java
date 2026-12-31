package vn.edu.uit.flightbooking.booking;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.uit.flightbooking.booking.domain.BookingCancellation;
import vn.edu.uit.flightbooking.booking.domain.BookingChanges;
import vn.edu.uit.flightbooking.booking.domain.FinancialLedger;
import vn.edu.uit.flightbooking.booking.domain.PassengerOverlapGuard;
import vn.edu.uit.flightbooking.flight.FlightApi.PricedSegment;

/**
 * API công khai của booking (TDD §3.2). Có dữ liệu cho email vé (FR-31, FR-73) và các hàm đọc, khoá, hoàn một chiều
 * cho hậu mãi (Plan 14), các hàm đổi chuyến (Plan 15), và các hàm cho chuyến bị huỷ (Plan 16).
 */
@Service
public class BookingApi {

	/** Khung giờ một chặng bay để kiểm tra chống trùng lịch (spec §3.13). */
	public record TimeWindow(Instant departure, Instant arrival) {
	}

	/** Giờ theo múi giờ sân bay tương ứng (TDD §5.1), kèm định danh hành khách (spec §3.12). */
	public record IssuedTicket(String passengerName, String idType, String idNumber, String flightNumber,
			String departureAirport, OffsetDateTime departureTime, String arrivalAirport, OffsetDateTime arrivalTime,
			String ticketNumber) {

		public String idTypeLabel() {
			return switch (idType) {
				case "CCCD" -> "CCCD";
				case "PASSPORT" -> "Hộ chiếu";
				case "BIRTH_CERT" -> "Giấy khai sinh";
				default -> idType;
			};
		}

	}

	/** {@code tickets}: vé đã có số của các chặng ACTIVE, theo chiều, thứ tự chặng rồi thứ tự khách. */
	public record IssuedBooking(String code, String contactName, String contactEmail, long serviceFeeTotal,
			long totalAmount, List<IssuedTicket> tickets) {
	}

	/** Người liên hệ của booking trên chuyến cho thông báo đổi giờ hoặc huỷ chuyến (Plan 16). */
	public record FlightContact(String code, String contactName, String contactEmail) {
	}

	/**
	 * Một chiều của booking cho hậu mãi. {@code value}: giá trị chiều hoàn được khi khách tự hủy (không hoàn phí dịch
	 * vụ đại lý, spec §3.3); {@code currentPaid}: số tiền khách thực trả cho giá trị hiện hữu của chiều (gồm phí dịch
	 * vụ, dùng khi hãng hủy chuyến); {@code activeFareTotal}: tổng giá vé các chặng ACTIVE hiện tại.
	 */
	public record JourneyRef(long bookingId, long journeyId, boolean bookingIssued, boolean journeyActive,
			boolean refundable, long refundFee, boolean changeable, long changeFee, int seated, Instant firstDeparture,
			long value, long currentPaid, long activeFareTotal) {
	}

	/**
	 * Một chiều để đổi (BR-71): {@code flightIds}, {@code origin}, {@code destination} của các chặng ACTIVE theo
	 * {@code seq}; {@code fareTotal}: tổng giá vé các chặng đó (BR-72). {@code departAfter}: giờ hạ cánh của chiều đi,
	 * chỉ có khi đây là chiều về và chiều đi còn ACTIVE; {@code arriveBefore}: giờ cất cánh của chiều về, chỉ có khi đây
	 * là chiều đi và chiều về còn ACTIVE. Chiều không còn chặng ACTIVE (đã hoàn, booking đã huỷ): {@code flightIds}
	 * rỗng, {@code origin}, {@code destination} là {@code null}, {@code fareTotal} là 0.
	 */
	public record ChangeRef(JourneyRef journey, long fareFamilyId, String cabinClass, int adults, int children,
			int infants, List<Long> flightIds, String origin, String destination, long fareTotal, Instant departAfter,
			Instant arriveBefore) {
	}

	private record Profile(long fareFamilyId, String cabinClass, int adults, int children, int infants) {
	}

	private record Leg(long flightId, String departureAirport, String arrivalAirport) {
	}

	private record Other(String direction, Instant firstDeparture, Instant lastArrival) {
	}

	private record Contact(String code, String name, String email, long serviceFeeTotal, long totalAmount) {
	}

	private static final String TICKETS = """
			SELECT p.last_name || ' ' || p.first_name AS passenger, p.id_type, p.id_number, f.flight_number,
			       f.departure_airport, dep.timezone AS departure_timezone, f.departure_time,
			       f.arrival_airport, arr.timezone AS arrival_timezone, f.arrival_time, t.ticket_number
			FROM tickets t
			JOIN passengers p ON p.id = t.passenger_id
			JOIN booking_segments s ON s.id = t.segment_id
			JOIN booking_journeys j ON j.id = s.journey_id
			JOIN flights f ON f.id = s.flight_id
			JOIN airports dep ON dep.code = f.departure_airport
			JOIN airports arr ON arr.code = f.arrival_airport
			WHERE j.booking_id = :id AND s.status = 'ACTIVE' AND t.ticket_number IS NOT NULL
			ORDER BY j.direction, s.seq, p.id
			""";

	/** Q-08 + spec §3.3: {@code value} loại phí dịch vụ (hoàn CUSTOMER), {@code current_paid} gồm phí dịch vụ (FLIGHT_CANCELLED). */
	private static final String JOURNEY_COLUMNS = """
			SELECT b.id AS booking_id, b.user_id, b.status = 'ISSUED' AS booking_issued,
			       j.id AS journey_id, j.status = 'ACTIVE' AS journey_active, j.refundable, j.refund_fee,
			       j.changeable, j.change_fee,
			       (SELECT count(*) FROM passengers p WHERE p.booking_id = b.id AND p.type <> 'INFANT') AS seated,
			       (SELECT min(f.departure_time) FROM booking_segments s JOIN flights f ON f.id = s.flight_id
			        WHERE s.journey_id = j.id AND s.status = 'ACTIVE') AS first_departure,
			       COALESCE((SELECT SUM(t.fare_amount) FROM tickets t JOIN booking_segments s ON s.id = t.segment_id
			                 WHERE s.journey_id = j.id AND s.status = 'ACTIVE'), 0) AS active_fare_total,
			       GREATEST(COALESCE((SELECT SUM(t.fare_amount) FROM tickets t JOIN booking_segments s ON s.id = t.segment_id
			                          WHERE s.journey_id = j.id AND s.status = 'ACTIVE'), 0)
			              + COALESCE((SELECT SUM(bb.price) FROM booking_baggage bb WHERE bb.journey_id = j.id), 0)
			              - j.discount_amount, 0) AS value,
			       GREATEST(COALESCE((SELECT SUM(t.fare_amount) FROM tickets t JOIN booking_segments s ON s.id = t.segment_id
			                          WHERE s.journey_id = j.id AND s.status = 'ACTIVE'), 0)
			              + COALESCE((SELECT SUM(bb.price) FROM booking_baggage bb WHERE bb.journey_id = j.id), 0)
			              + j.service_fee_total - j.discount_amount, 0) AS current_paid
			FROM bookings b
			JOIN booking_journeys j ON j.booking_id = b.id
			""";

	private static final String JOURNEY = JOURNEY_COLUMNS + "WHERE b.code = :code AND j.direction = :direction\n";

	private static final String PROFILE = """
			SELECT j.fare_family_id, j.cabin_class,
			       count(*) FILTER (WHERE p.type = 'ADULT') AS adults,
			       count(*) FILTER (WHERE p.type = 'CHILD') AS children,
			       count(*) FILTER (WHERE p.type = 'INFANT') AS infants
			FROM booking_journeys j
			JOIN passengers p ON p.booking_id = j.booking_id
			WHERE j.id = :journeyId
			GROUP BY j.id
			""";

	private static final String LEGS = """
			SELECT s.flight_id, f.departure_airport, f.arrival_airport
			FROM booking_segments s
			JOIN flights f ON f.id = s.flight_id
			WHERE s.journey_id = :journeyId AND s.status = 'ACTIVE'
			ORDER BY s.seq
			""";

	private static final String FARE_TOTAL = """
			SELECT COALESCE(SUM(t.fare_amount), 0)
			FROM tickets t
			JOIN booking_segments s ON s.id = t.segment_id
			WHERE s.journey_id = :journeyId AND s.status = 'ACTIVE'
			""";

	private static final String OTHER_JOURNEY = """
			SELECT j.direction, min(f.departure_time) AS first_departure, max(f.arrival_time) AS last_arrival
			FROM booking_journeys j
			JOIN booking_segments s ON s.journey_id = j.id AND s.status = 'ACTIVE'
			JOIN flights f ON f.id = s.flight_id
			WHERE j.booking_id = :bookingId AND j.id <> :journeyId AND j.status = 'ACTIVE'
			GROUP BY j.direction
			""";

	private record Found(long userId, JourneyRef ref) {
	}

	private final JdbcClient jdbc;

	private final BookingCancellation cancellation;

	private final BookingChanges changes;

	private final PassengerOverlapGuard overlapGuard;

	private final FinancialLedger ledger;

	BookingApi(JdbcClient jdbc, BookingCancellation cancellation, BookingChanges changes,
			PassengerOverlapGuard overlapGuard, FinancialLedger ledger) {
		this.jdbc = jdbc;
		this.cancellation = cancellation;
		this.changes = changes;
		this.overlapGuard = overlapGuard;
		this.ledger = ledger;
	}

	/** BR-104: rỗng khi không có booking, booking của người khác hoặc booking không có chiều đó. */
	@Transactional(readOnly = true)
	public Optional<JourneyRef> journey(long userId, String code, String direction) {
		return read(userId, code, direction);
	}

	/** Như {@link #journey} nhưng khoá {@code bookings} (FOR UPDATE) trước khi đọc, để giá trị không đổi giữa chừng. */
	@Transactional
	public Optional<JourneyRef> lockJourney(long userId, String code, String direction) {
		jdbc.sql("SELECT id FROM bookings WHERE code = ? FOR UPDATE")
			.param(code.toUpperCase(Locale.ROOT))
			.query(Long.class)
			.list();
		return read(userId, code, direction);
	}

	@Transactional
	public void lock(long bookingId) {
		jdbc.sql("SELECT id FROM bookings WHERE id = ? FOR UPDATE").param(bookingId).query(Long.class).list();
	}

	/** Bên gọi đã khoá booking. Trả ghế, chuyển chiều sang REFUNDED; lượt voucher không được trả (BR-32). */
	@Transactional(propagation = Propagation.MANDATORY)
	public void refundJourney(long journeyId) {
		cancellation.refundJourney(journeyId);
	}

	/** BR-104: rỗng khi không có booking, booking của người khác hoặc booking không có chiều đó. */
	@Transactional(readOnly = true)
	public Optional<ChangeRef> change(long userId, String code, String direction) {
		return read(userId, code, direction).map(this::changeOf);
	}

	/** Như {@link #change} nhưng khoá {@code bookings} (FOR UPDATE) trước khi đọc, như {@link #lockJourney}. */
	@Transactional
	public Optional<ChangeRef> lockChange(long userId, String code, String direction) {
		return lockJourney(userId, code, direction).map(this::changeOf);
	}

	/**
	 * Spec §3.13: khoá advisory và kiểm tra trùng khung giờ khi xác nhận đổi chuyến, loại trừ chặng cũ của chiều đang
	 * đổi ({@code excludeJourneyId}). Bên gọi đã mở transaction và khoá booking.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void checkPassengerOverlapForReschedule(long bookingId, long excludeJourneyId,
			List<TimeWindow> newSegments) {
		overlapGuard.checkForReschedule(bookingId, excludeJourneyId, newSegments, true);
	}

	/** Spec §3.13: kiểm tra chỉ đọc trùng khung giờ khi báo giá đổi chuyến (không giữ khoá advisory). */
	@Transactional(readOnly = true)
	public void checkPassengerOverlapForRescheduleReadOnly(long bookingId, long excludeJourneyId,
			List<TimeWindow> newSegments) {
		overlapGuard.checkForReschedule(bookingId, excludeJourneyId, newSegments, false);
	}

	/** BR-73. Bên gọi đã khoá booking. Giữ ghế các chuyến mới, thêm chặng PENDING_CHANGE kèm vé chưa có số. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void holdChange(long journeyId, long rescheduleId, List<PricedSegment> segments, int childPercent,
			int infantPercent) {
		changes.hold(journeyId, rescheduleId, segments, childPercent, infantPercent);
	}

	/** BR-74. Bên gọi đã khoá booking. Chặng cũ REPLACED và trả ghế, chặng mới ACTIVE và được cấp số vé. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void completeChange(long journeyId, long rescheduleId) {
		changes.complete(journeyId, rescheduleId);
	}

	/** BR-75. Bên gọi đã khoá booking. Chặng mới CANCELLED và trả ghế; chặng cũ giữ nguyên. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void cancelChange(long rescheduleId) {
		changes.cancel(rescheduleId);
	}

	/** Spec §3.3: ghi bút toán đổi chuyến vào sổ {@code financial_entries} trong transaction hoàn tất đổi chuyến. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void recordRescheduleLedger(long bookingId, long journeyId, long oldFareTotal, long newFareTotal,
			long changeFeeTotal, long amountDue, Instant occurredAt) {
		ledger.recordReschedule(bookingId, journeyId, oldFareTotal, newFareTotal, changeFeeTotal, amountDue,
				occurredAt);
	}

	/** Spec §3.3: ghi bút toán hoàn vé vào sổ {@code financial_entries} trong transaction hoàn tất hoàn vé. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void recordRefundLedger(long bookingId, long journeyId, String source, long activeFareTotal,
			long baseAmount, long feeAmount, long refundAmount, Instant occurredAt) {
		ledger.recordRefund(bookingId, journeyId, source, activeFareTotal, baseAmount, feeAmount, refundAmount,
				occurredAt);
	}

	/**
	 * BR-84 (c): các chiều ACTIVE của booking ISSUED có chặng ACTIVE trên chuyến, theo booking id rồi journey id.
	 * Bên gọi đã khoá booking.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public List<JourneyRef> issuedJourneysOn(long flightId) {
		return jdbc.sql(JOURNEY_COLUMNS + """
				WHERE b.status = 'ISSUED' AND j.status = 'ACTIVE'
				  AND EXISTS (SELECT 1 FROM booking_segments s
				              WHERE s.journey_id = j.id AND s.flight_id = :flightId AND s.status = 'ACTIVE')
				ORDER BY b.id, j.id
				""")
			.param("flightId", flightId)
			.query(BookingApi::found)
			.list()
			.stream()
			.map(Found::ref)
			.toList();
	}

	/**
	 * Booking ISSUED có chặng ACTIVE trên chuyến, mỗi booking một dòng, theo booking id (FR-130, Plan 16).
	 */
	@Transactional(readOnly = true)
	public List<FlightContact> contactsOn(long flightId) {
		return jdbc.sql("""
				SELECT DISTINCT b.id, b.code, b.contact_name, b.contact_email
				FROM bookings b
				JOIN booking_journeys j ON j.booking_id = b.id
				JOIN booking_segments s ON s.journey_id = j.id
				WHERE s.flight_id = ? AND s.status = 'ACTIVE' AND b.status = 'ISSUED'
				ORDER BY b.id
				""")
			.param(flightId)
			.query((rs, rowNum) -> new FlightContact(rs.getString("code"), rs.getString("contact_name"),
					rs.getString("contact_email")))
			.list();
	}

	private ChangeRef changeOf(JourneyRef ref) {
		Map<String, Object> id = Map.of("journeyId", ref.journeyId());
		Profile profile = jdbc.sql(PROFILE)
			.params(id)
			.query((rs, n) -> new Profile(rs.getLong("fare_family_id"), rs.getString("cabin_class"),
					rs.getInt("adults"), rs.getInt("children"), rs.getInt("infants")))
			.single();
		List<Leg> legs = jdbc.sql(LEGS)
			.params(id)
			.query((rs, n) -> new Leg(rs.getLong("flight_id"), rs.getString("departure_airport"),
					rs.getString("arrival_airport")))
			.list();
		long fareTotal = jdbc.sql(FARE_TOTAL).params(id).query(Long.class).single();
		Other other = jdbc.sql(OTHER_JOURNEY)
			.param("bookingId", ref.bookingId())
			.param("journeyId", ref.journeyId())
			.query((rs, n) -> new Other(rs.getString("direction"),
					rs.getObject("first_departure", OffsetDateTime.class).toInstant(),
					rs.getObject("last_arrival", OffsetDateTime.class).toInstant()))
			.optional()
			.orElse(null);
		boolean otherIsOutbound = other != null && other.direction().equals("OUTBOUND");
		return new ChangeRef(ref, profile.fareFamilyId(), profile.cabinClass(), profile.adults(), profile.children(),
				profile.infants(), legs.stream().map(Leg::flightId).toList(),
				legs.isEmpty() ? null : legs.getFirst().departureAirport(),
				legs.isEmpty() ? null : legs.getLast().arrivalAirport(), fareTotal, otherIsOutbound ? other.lastArrival() : null,
				other != null && !otherIsOutbound ? other.firstDeparture() : null);
	}

	private static Found found(ResultSet rs, int rowNum) throws SQLException {
		OffsetDateTime first = rs.getObject("first_departure", OffsetDateTime.class);
		return new Found(rs.getLong("user_id"),
				new JourneyRef(rs.getLong("booking_id"), rs.getLong("journey_id"),
						rs.getBoolean("booking_issued"), rs.getBoolean("journey_active"),
						rs.getBoolean("refundable"), rs.getLong("refund_fee"), rs.getBoolean("changeable"),
						rs.getLong("change_fee"), rs.getInt("seated"),
						first == null ? null : first.toInstant(), rs.getLong("value"), rs.getLong("current_paid"),
						rs.getLong("active_fare_total")));
	}

	private Optional<JourneyRef> read(long userId, String code, String direction) {
		return jdbc.sql(JOURNEY)
			.param("code", code.toUpperCase(Locale.ROOT))
			.param("direction", direction.toUpperCase(Locale.ROOT))
			.query(BookingApi::found)
			.optional()
			.filter(found -> found.userId() == userId)
			.map(Found::ref);
	}

	@Transactional(readOnly = true)
	public IssuedBooking issued(long bookingId) {
		Contact contact = jdbc
			.sql("SELECT code, contact_name, contact_email, service_fee_total, total_amount FROM bookings WHERE id = ?")
			.param(bookingId)
			.query((rs, rowNum) -> new Contact(rs.getString("code"), rs.getString("contact_name"),
					rs.getString("contact_email"), rs.getLong("service_fee_total"), rs.getLong("total_amount")))
			.single();
		List<IssuedTicket> tickets = jdbc.sql(TICKETS)
			.param("id", bookingId)
			.query((rs, rowNum) -> new IssuedTicket(rs.getString("passenger"), rs.getString("id_type"),
					rs.getString("id_number"), rs.getString("flight_number"),
					rs.getString("departure_airport"), local(rs, "departure_time", "departure_timezone"),
					rs.getString("arrival_airport"), local(rs, "arrival_time", "arrival_timezone"),
					rs.getString("ticket_number")))
			.list();
		return new IssuedBooking(contact.code(), contact.name(), contact.email(), contact.serviceFeeTotal(),
				contact.totalAmount(), tickets);
	}

	private static OffsetDateTime local(ResultSet rs, String time, String zone) throws SQLException {
		return rs.getObject(time, OffsetDateTime.class)
			.atZoneSameInstant(ZoneId.of(rs.getString(zone)))
			.toOffsetDateTime();
	}

}
