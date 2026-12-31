package vn.edu.uit.flightbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.edu.uit.flightbooking.TestCsrf.csrf;
import static vn.edu.uit.flightbooking.booking.TestBookings.ADULT_BORN;
import static vn.edu.uit.flightbooking.booking.TestBookings.CHILD_BORN;
import static vn.edu.uit.flightbooking.flight.TestFlights.DAY;
import static vn.edu.uit.flightbooking.flight.TestFlights.createOne;
import static vn.edu.uit.flightbooking.flight.TestFlights.newFlight;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;
import vn.edu.uit.flightbooking.IntegrationTest;
import vn.edu.uit.flightbooking.TestUsers;
import vn.edu.uit.flightbooking.aftersales.TestRefunds;
import vn.edu.uit.flightbooking.aftersales.TestReschedules;
import vn.edu.uit.flightbooking.booking.domain.BookingRequest;
import vn.edu.uit.flightbooking.booking.domain.BookingRequest.ContactRequest;
import vn.edu.uit.flightbooking.booking.domain.BookingRequest.JourneyRequest;
import vn.edu.uit.flightbooking.booking.domain.BookingRequest.PassengerRequest;
import vn.edu.uit.flightbooking.booking.domain.BookingService;
import vn.edu.uit.flightbooking.booking.domain.Direction;
import vn.edu.uit.flightbooking.booking.domain.DocumentType;
import vn.edu.uit.flightbooking.booking.domain.Gender;
import vn.edu.uit.flightbooking.booking.domain.PassengerType;
import vn.edu.uit.flightbooking.common.BusinessException;
import vn.edu.uit.flightbooking.common.ErrorCode;
import vn.edu.uit.flightbooking.common.Role;
import vn.edu.uit.flightbooking.flight.TestFlights;
import vn.edu.uit.flightbooking.payment.domain.Vnpay;

/**
 * Định danh hành khách (CCCD/Hộ chiếu/Giấy khai sinh) & chặn trùng lịch bay trên báo giá, giữ chỗ, đổi chuyến và đồng
 * thời.
 */
@IntegrationTest
class BookingOverlapTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	Vnpay vnpay;

	@Autowired
	BookingService bookingService;

	private static Map<String, Object> pax(String type, LocalDate dob, String idType, String idNumber) {
		Map<String, Object> p = new LinkedHashMap<>();
		p.put("type", type);
		p.put("lastName", "NGUYEN");
		p.put("firstName", "VAN AN");
		p.put("gender", "MALE");
		p.put("dateOfBirth", dob.toString());
		if (idType != null) {
			p.put("idType", idType);
		}
		if (idNumber != null) {
			p.put("idNumber", idNumber);
		}
		return p;
	}

	private static String bookingBody(long fareFamilyId, List<Map<String, Object>> journeys,
			List<Map<String, Object>> passengers) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("journeys", journeys);
		body.put("passengers", passengers);
		body.put("contact", Map.of("name", "NGUYEN VAN AN", "email", "an@example.com", "phone", "0901234567"));
		return JsonMapper.shared().writeValueAsString(body);
	}

	@Nested
	@Transactional
	class ValidationAndOverlapRules {

		TestFlights.Catalog catalog;

		MockHttpSession admin;

		TestUsers.TestUser accountA;

		TestUsers.TestUser accountB;

		long f0800; // 08:00 - 10:00 (DAY)

		long f0930; // 09:30 - 11:30 (DAY) - direct overlap

		long f1030; // 10:30 - 12:30 (DAY) - within 60m buffer

		long f1105; // 11:05 - 13:05 (DAY) - outside 60m buffer

		long fReturnClose; // 10:30 - 12:30 (DAY) QHB->QHA - return within 60m of f0800

		@BeforeEach
		void setUp() throws Exception {
			admin = TestUsers.loggedIn(mvc, jdbc, Role.ADMIN).session();
			accountA = TestUsers.loggedIn(mvc, jdbc, Role.CUSTOMER);
			accountB = TestUsers.loggedIn(mvc, jdbc, Role.CUSTOMER);
			catalog = TestFlights.catalog(jdbc);
			jdbc.sql("UPDATE fare_families SET changeable = TRUE, change_fee = 200000 WHERE id = ?")
				.param(catalog.economyFare())
				.update();
			f0800 = createFlight("Q1501", "QHA", "QHB", DAY, "08:00", 120);
			f0930 = createFlight("Q1502", "QHA", "QHB", DAY, "09:30", 120);
			f1030 = createFlight("Q1503", "QHA", "QHB", DAY, "10:30", 120);
			f1105 = createFlight("Q1504", "QHA", "QHB", DAY, "11:05", 120);
			fReturnClose = createFlight("Q1505", "QHB", "QHA", DAY, "10:30", 120);
		}

		long createFlight(String number, String from, String to, LocalDate day, String time, int duration)
				throws Exception {
			return createOne(mvc, admin, newFlight(catalog, Map.of(
					"flightNumber", number,
					"departureAirport", from,
					"arrivalAirport", to,
					"fromDate", day.toString(),
					"toDate", day.toString(),
					"departureTime", time,
					"durationMinutes", duration,
					"fares", List.of(Map.of("fareFamilyId", catalog.economyFare(), "price", 1_500_000)))));
		}

		Map<String, Object> oneWay(long flightId) {
			return Map.of("direction", "OUTBOUND", "flightIds", List.of(flightId), "fareFamilyId",
					catalog.economyFare());
		}

		ResultActions quote(MockHttpSession session, long flightId, List<Map<String, Object>> passengers)
				throws Exception {
			return mvc.perform(post("/api/bookings/quote").with(csrf(mvc))
				.session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content(bookingBody(catalog.economyFare(), List.of(oneWay(flightId)), passengers)));
		}

		ResultActions hold(MockHttpSession session, long flightId, List<Map<String, Object>> passengers)
				throws Exception {
			return mvc.perform(post("/api/bookings").with(csrf(mvc))
				.session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content(bookingBody(catalog.economyFare(), List.of(oneWay(flightId)), passengers)));
		}

		@Test
		void domesticValidationRequiresValidDocumentPerType() throws Exception {
			quote(accountA.session(), f0800, List.of(pax("ADULT", ADULT_BORN, null, null)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("PASSENGER_RULES_VIOLATED"));

			quote(accountA.session(), f0800, List.of(pax("ADULT", ADULT_BORN, "CCCD", "07920001234")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("PASSENGER_RULES_VIOLATED"));

			quote(accountA.session(), f0800, List.of(
					pax("ADULT", ADULT_BORN, "CCCD", "079200012345"),
					pax("CHILD", CHILD_BORN, "BIRTH_CERT", "KS202000123")))
				.andExpect(status().isOk());
		}

		@Test
		void normalizesWhitespaceAndCaseOnIdNumberAcrossBookings() throws Exception {
			String code = TestBookings.holdCode(mvc, accountA.session(),
					bookingBody(catalog.economyFare(), List.of(oneWay(f0800)),
							List.of(pax("ADULT", ADULT_BORN, "CCCD", " 0792 0001 2345 "))));

			assertThat(jdbc.sql("""
					SELECT p.id_type || ':' || p.id_number FROM passengers p
					JOIN bookings b ON b.id = p.booking_id WHERE b.code = ?
					""").param(code).query(String.class).single()).isEqualTo("CCCD:079200012345");

			hold(accountB.session(), f0930, List.of(pax("ADULT", ADULT_BORN, "CCCD", "079200012345")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PASSENGER_SCHEDULE_CONFLICT"));

			String passCode = TestBookings.holdCode(mvc, accountA.session(),
					bookingBody(catalog.economyFare(), List.of(oneWay(f0800)),
							List.of(pax("ADULT", ADULT_BORN, "PASSPORT", "b1234567"))));
			assertThat(jdbc.sql("""
					SELECT p.id_type || ':' || p.id_number FROM passengers p
					JOIN bookings b ON b.id = p.booking_id WHERE b.code = ?
					""").param(passCode).query(String.class).single()).isEqualTo("PASSPORT:B1234567");

			quote(accountB.session(), f0930, List.of(pax("ADULT", ADULT_BORN, "PASSPORT", " B123 4567 ")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PASSENGER_SCHEDULE_CONFLICT"));
		}

		@Test
		void blocksOverlappingOrWithinBufferAcrossDifferentAccounts() throws Exception {
			String code = TestBookings.holdCode(mvc, accountA.session(),
					bookingBody(catalog.economyFare(), List.of(oneWay(f0800)),
							List.of(pax("ADULT", ADULT_BORN, "CCCD", "079200012345"))));

			// Overlap directly (09:30–11:30 vs 08:00–10:00) on both quote and hold
			quote(accountB.session(), f0930, List.of(pax("ADULT", ADULT_BORN, "CCCD", "079200012345")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PASSENGER_SCHEDULE_CONFLICT"))
				.andExpect(jsonPath("$.detail").value(containsString("079200012345")))
				.andExpect(jsonPath("$.detail").value(containsString("Q1501")));
			hold(accountB.session(), f0930, List.of(pax("ADULT", ADULT_BORN, "CCCD", "079200012345")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PASSENGER_SCHEDULE_CONFLICT"));

			// Within 60-minute buffer (10:30–12:30 vs 08:00–10:00)
			hold(accountB.session(), f1030, List.of(pax("ADULT", ADULT_BORN, "CCCD", "079200012345")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PASSENGER_SCHEDULE_CONFLICT"));

			// Outside 60-minute buffer (11:05–13:05 vs 08:00–10:00) -> succeeds
			hold(accountB.session(), f1105, List.of(pax("ADULT", ADULT_BORN, "CCCD", "079200012345")))
				.andExpect(status().isCreated());

			// Cancelling Account A's booking (08:00–10:00) releases the conflict with f0800
			// (f0800 is 65m before Account B's f1105, so Account B can now book f0800)
			mvc.perform(post("/api/bookings/{code}/cancel", code).with(csrf(mvc)).session(accountA.session()))
				.andExpect(status().isNoContent());
			hold(accountB.session(), f0800, List.of(pax("ADULT", ADULT_BORN, "CCCD", "079200012345")))
				.andExpect(status().isCreated());
		}

		@Test
		void exactBufferBoundaryAllowsExactMinuteAndBlocksOneMinuteBefore() throws Exception {
			long f1059 = createFlight("Q1508", "QHA", "QHB", DAY, "10:59", 120);
			long f1100 = createFlight("Q1509", "QHA", "QHB", DAY, "11:00", 120);
			String cccd = "079200044444";

			hold(accountA.session(), f0800, List.of(pax("ADULT", ADULT_BORN, "CCCD", cccd)))
				.andExpect(status().isCreated());

			// 10:59 < 10:00 + 60m (11:00) -> blocked
			hold(accountB.session(), f1059, List.of(pax("ADULT", ADULT_BORN, "CCCD", cccd)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PASSENGER_SCHEDULE_CONFLICT"));

			// 11:00 == 10:00 + 60m -> allowed (strict <)
			hold(accountB.session(), f1100, List.of(pax("ADULT", ADULT_BORN, "CCCD", cccd)))
				.andExpect(status().isCreated());
		}

		@Test
		void allowsSameAccountOverlappingForDifferentPassengers() throws Exception {
			hold(accountA.session(), f0800, List.of(pax("ADULT", ADULT_BORN, "CCCD", "079200012345")))
				.andExpect(status().isCreated());
			hold(accountA.session(), f0930, List.of(pax("ADULT", ADULT_BORN, "CCCD", "079200099999")))
				.andExpect(status().isCreated());
		}

		@Test
		void roundTripReturnWithinBufferOfOutboundIsBlocked() throws Exception {
			List<Map<String, Object>> roundTrip = List.of(
					Map.of("direction", "OUTBOUND", "flightIds", List.of(f0800), "fareFamilyId", catalog.economyFare()),
					Map.of("direction", "RETURN", "flightIds", List.of(fReturnClose), "fareFamilyId",
							catalog.economyFare()));
			mvc.perform(post("/api/bookings/quote").with(csrf(mvc))
				.session(accountA.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content(bookingBody(catalog.economyFare(), roundTrip,
						List.of(pax("ADULT", ADULT_BORN, "CCCD", "079200012345")))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PASSENGER_SCHEDULE_CONFLICT"));
		}

		@Test
		void rescheduleBlocksConflictWithOtherBookingButNotOwnOldSegment() throws Exception {
			long fDay4Morning = createFlight("Q1510", "QHA", "QHB", DAY.plusDays(4), "14:00", 120);
			long fDay4Overlap = createFlight("Q1511", "QHA", "QHB", DAY.plusDays(4), "14:30", 120);
			long fDay0OverlapOwn = createFlight("Q1512", "QHA", "QHB", DAY, "08:30", 120);

			String cccd = "079200055555";
			String code1 = TestRefunds.issued(mvc, jdbc, vnpay, accountA,
					bookingBody(catalog.economyFare(), List.of(oneWay(f0800)),
							List.of(pax("ADULT", ADULT_BORN, "CCCD", cccd))));
			TestRefunds.issued(mvc, jdbc, vnpay, accountB,
					bookingBody(catalog.economyFare(), List.of(oneWay(fDay4Morning)),
							List.of(pax("ADULT", ADULT_BORN, "CCCD", cccd))));

			// Rescheduling booking 1 to overlap booking 2 -> 409 PASSENGER_SCHEDULE_CONFLICT
			TestReschedules.confirm(mvc, accountA.session(), code1, "OUTBOUND", fDay4Overlap)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PASSENGER_SCHEDULE_CONFLICT"));

			// Rescheduling booking 1 to overlap ONLY its own old segment -> succeeds
			TestReschedules.confirm(mvc, accountA.session(), code1, "OUTBOUND", fDay0OverlapOwn)
				.andExpect(status().isCreated());
		}

	}

	@Nested
	class ConcurrentOverlapHold {

		long userA;

		long userB;

		long fareFamilyId;

		long flight1;

		long flight2;

		@BeforeEach
		void setUp() {
			jdbc.sql("INSERT INTO airlines (code, name, ticket_prefix) VALUES ('Q6', 'Hãng Trùng', '906')").update();
			jdbc.sql("""
					INSERT INTO airports (code, name, city, country_code, timezone) VALUES
					    ('QZA', 'Đi', 'Hà Nội', 'VN', 'Asia/Ho_Chi_Minh'),
					    ('QZB', 'Đến', 'Đà Nẵng', 'VN', 'Asia/Ho_Chi_Minh')
					""").update();
			fareFamilyId = jdbc.sql("""
					INSERT INTO fare_families (airline_code, cabin_class, name, carry_on_kg, checked_baggage_kg,
					                           refundable, changeable)
					VALUES ('Q6', 'ECONOMY', 'Eco', 7, 0, FALSE, TRUE)
					RETURNING id
					""").query(Long.class).single();
			flight1 = jdbc.sql("""
					INSERT INTO flights (airline_code, flight_number, departure_airport, arrival_airport,
					                     departure_time, arrival_time)
					VALUES ('Q6', 'Q6100', 'QZA', 'QZB', now() + interval '10 days', now() + interval '10 days 2 hours')
					RETURNING id
					""").query(Long.class).single();
			flight2 = jdbc.sql("""
					INSERT INTO flights (airline_code, flight_number, departure_airport, arrival_airport,
					                     departure_time, arrival_time)
					VALUES ('Q6', 'Q6101', 'QZA', 'QZB', now() + interval '10 days 1 hour', now() + interval '10 days 3 hours')
					RETURNING id
					""").query(Long.class).single();
			for (long fid : List.of(flight1, flight2)) {
				jdbc.sql("""
						INSERT INTO flight_cabins (flight_id, cabin_class, total_seats, available_seats)
						VALUES (?, 'ECONOMY', 10, 10)
						""").param(fid).update();
				jdbc.sql("INSERT INTO flight_fares (flight_id, fare_family_id, price) VALUES (?, ?, 1000000)")
					.params(fid, fareFamilyId)
					.update();
			}
			userA = TestUsers.create(jdbc, Role.CUSTOMER, TestUsers.randomEmail());
			userB = TestUsers.create(jdbc, Role.CUSTOMER, TestUsers.randomEmail());
		}

		@AfterEach
		void cleanUp() {
			for (long uid : List.of(userA, userB)) {
				jdbc.sql("""
						DELETE FROM tickets WHERE passenger_id IN
						    (SELECT p.id FROM passengers p JOIN bookings b ON b.id = p.booking_id WHERE b.user_id = ?)
						""").param(uid).update();
				jdbc.sql("""
						DELETE FROM booking_segments WHERE journey_id IN
						    (SELECT j.id FROM booking_journeys j JOIN bookings b ON b.id = j.booking_id WHERE b.user_id = ?)
						""").param(uid).update();
				jdbc.sql("DELETE FROM booking_journeys WHERE booking_id IN (SELECT id FROM bookings WHERE user_id = ?)")
					.param(uid)
					.update();
				jdbc.sql("DELETE FROM passengers WHERE booking_id IN (SELECT id FROM bookings WHERE user_id = ?)")
					.param(uid)
					.update();
				jdbc.sql("DELETE FROM bookings WHERE user_id = ?").param(uid).update();
				jdbc.sql("DELETE FROM users WHERE id = ?").param(uid).update();
			}
			jdbc.sql("DELETE FROM flights WHERE airline_code = 'Q6'").update();
			jdbc.sql("DELETE FROM fare_families WHERE airline_code = 'Q6'").update();
			jdbc.sql("DELETE FROM airports WHERE code IN ('QZA', 'QZB')").update();
			jdbc.sql("DELETE FROM airlines WHERE code = 'Q6'").update();
		}

		@Test
		void concurrentHoldForSamePassengerAllowsOnlyOne() throws Exception {
			BookingRequest req1 = new BookingRequest(
					List.of(new JourneyRequest(Direction.OUTBOUND, List.of(flight1), fareFamilyId)),
					List.of(new PassengerRequest(PassengerType.ADULT, "NGUYEN", "VAN AN", Gender.MALE,
							LocalDate.of(1990, 5, 20), DocumentType.CCCD, "079200077777", null, null)),
					List.of(), new ContactRequest("NGUYEN VAN AN", "a@example.com", "0901234567"), null);
			BookingRequest req2 = new BookingRequest(
					List.of(new JourneyRequest(Direction.OUTBOUND, List.of(flight2), fareFamilyId)),
					List.of(new PassengerRequest(PassengerType.ADULT, "NGUYEN", "VAN AN", Gender.MALE,
							LocalDate.of(1990, 5, 20), DocumentType.CCCD, " 0792 0007 7777 ", null, null)),
					List.of(), new ContactRequest("NGUYEN VAN AN", "b@example.com", "0907654321"), null);

			ExecutorService pool = Executors.newFixedThreadPool(2);
			CountDownLatch start = new CountDownLatch(1);
			List<Future<String>> futures = new ArrayList<>();
			futures.add(pool.submit(() -> runHold(start, userA, req1)));
			futures.add(pool.submit(() -> runHold(start, userB, req2)));
			start.countDown();
			pool.shutdown();
			assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();

			List<String> results = List.of(futures.get(0).get(), futures.get(1).get());
			assertThat(results).containsExactlyInAnyOrder("OK", ErrorCode.PASSENGER_SCHEDULE_CONFLICT.name());
		}

		@Test
		void concurrentMultiPassengerReversedOrderHoldDoesNotDeadlockAndAllowsOnlyOne() throws Exception {
			PassengerRequest p1 = new PassengerRequest(PassengerType.ADULT, "NGUYEN", "MOT", Gender.MALE,
					LocalDate.of(1990, 5, 20), DocumentType.CCCD, "079200066661", null, null);
			PassengerRequest p2 = new PassengerRequest(PassengerType.ADULT, "NGUYEN", "HAI", Gender.FEMALE,
					LocalDate.of(1992, 6, 15), DocumentType.CCCD, "079200066662", null, null);
			BookingRequest req1 = new BookingRequest(
					List.of(new JourneyRequest(Direction.OUTBOUND, List.of(flight1), fareFamilyId)),
					List.of(p1, p2), List.of(), new ContactRequest("NGUYEN MOT", "a@example.com", "0901234567"), null);
			BookingRequest req2 = new BookingRequest(
					List.of(new JourneyRequest(Direction.OUTBOUND, List.of(flight2), fareFamilyId)),
					List.of(p2, p1), List.of(), new ContactRequest("NGUYEN HAI", "b@example.com", "0907654321"), null);

			ExecutorService pool = Executors.newFixedThreadPool(2);
			CountDownLatch start = new CountDownLatch(1);
			List<Future<String>> futures = new ArrayList<>();
			futures.add(pool.submit(() -> runHold(start, userA, req1)));
			futures.add(pool.submit(() -> runHold(start, userB, req2)));
			start.countDown();
			pool.shutdown();
			assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();

			List<String> results = List.of(futures.get(0).get(), futures.get(1).get());
			assertThat(results).containsExactlyInAnyOrder("OK", ErrorCode.PASSENGER_SCHEDULE_CONFLICT.name());
		}

		private String runHold(CountDownLatch start, long uid, BookingRequest req) throws InterruptedException {
			start.await();
			try {
				bookingService.create(uid, req);
				return "OK";
			}
			catch (BusinessException e) {
				return e.code().name();
			}
		}

	}

}
