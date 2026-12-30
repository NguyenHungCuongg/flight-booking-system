package vn.edu.uit.flightbooking.catalog.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.edu.uit.flightbooking.TestCsrf.csrf;
import static vn.edu.uit.flightbooking.booking.TestBookings.ADULT_BORN;
import static vn.edu.uit.flightbooking.flight.TestFlights.DAY;
import static vn.edu.uit.flightbooking.flight.TestFlights.create;
import static vn.edu.uit.flightbooking.flight.TestFlights.createOne;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.json.JsonMapper;
import vn.edu.uit.flightbooking.IntegrationTest;
import vn.edu.uit.flightbooking.TestUsers;
import vn.edu.uit.flightbooking.booking.TestBookings;
import vn.edu.uit.flightbooking.booking.domain.BookingService;
import vn.edu.uit.flightbooking.catalog.CatalogApi;
import vn.edu.uit.flightbooking.common.Role;
import vn.edu.uit.flightbooking.flight.TestFlights;

/** Hạng ghế động, gói giá có hệ số/quyền lợi, và giá cơ sở chuyến bay (Phase 2 — Task 3). */
@IntegrationTest
@Transactional
class CabinClassControllerTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	BookingService bookingService;

	MockHttpSession admin;

	TestFlights.Catalog catalog;

	@BeforeEach
	void setUp() throws Exception {
		admin = TestUsers.loggedIn(mvc, jdbc, Role.ADMIN).session();
		catalog = TestFlights.catalog(jdbc);
	}

	private String flightBody(String flightNumber, String date, long fareFamilyId, long basePrice, long farePrice) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("airlineCode", "Q1");
		body.put("flightNumber", flightNumber);
		body.put("departureAirport", "QHA");
		body.put("arrivalAirport", "QHB");
		body.put("departureTime", "08:00");
		body.put("durationMinutes", 120);
		body.put("fromDate", date);
		body.put("toDate", date);
		body.put("daysOfWeek", DayOfWeek.values());
		body.put("aircraftModel", "Airbus A321");
		body.put("basePrice", basePrice);
		body.put("cabins", List.of(Map.of("cabinClass", "SKYBOSS", "totalSeats", 20)));
		body.put("fares", List.of(Map.of("fareFamilyId", fareFamilyId, "price", farePrice)));
		return JsonMapper.shared().writeValueAsString(body);
	}

	@Test
	void crudCustomCabinClassAndUseInFareFamilyAndFlight() throws Exception {
		assertThat(CatalogApi.suggestedPrice(1_000_000L, new BigDecimal("3.00"), new BigDecimal("1.20")))
			.isEqualTo(3_600_000L);
		assertThat(CatalogApi.suggestedPrice(1_234_500L, BigDecimal.ONE, BigDecimal.ONE))
			.isEqualTo(1_235_000L);
		assertThat(CatalogApi.suggestedPrice(100L, BigDecimal.ONE, BigDecimal.ONE))
			.isEqualTo(1_000L);

		mvc.perform(post("/api/admin/cabin-classes").with(csrf(mvc))
			.session(admin)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"code": "SKYBOSS", "name": "SkyBoss", "description": "Khoang thương gia đặc biệt",
					 "priceMultiplier": 3.00, "displayOrder": 5, "active": true}
					"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.code").value("SKYBOSS"))
			.andExpect(jsonPath("$.name").value("SkyBoss"))
			.andExpect(jsonPath("$.priceMultiplier").value(3.0))
			.andExpect(jsonPath("$.displayOrder").value(5))
			.andExpect(jsonPath("$.active").value(true));

		mvc.perform(get("/api/cabin-classes"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].code", hasItem("SKYBOSS")));

		String fareRes = mvc.perform(post("/api/admin/airlines/Q1/fare-families").with(csrf(mvc))
			.session(admin)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"cabinClass": "SKYBOSS", "name": "SkyBoss Flex", "carryOnKg": 14, "checkedBaggageKg": 30,
					 "refundable": true, "refundFee": 300000, "changeable": true, "changeFee": 0,
					 "priceMultiplier": 1.20, "benefits": "Phòng chờ VIP", "active": true}
					"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.cabinClass").value("SKYBOSS"))
			.andExpect(jsonPath("$.priceMultiplier").value(1.2))
			.andExpect(jsonPath("$.benefits").value("Phòng chờ VIP"))
			.andReturn()
			.getResponse()
			.getContentAsString();
		long fareId = ((Number) JsonPath.read(fareRes, "$.id")).longValue();

		long flightId = createOne(mvc, admin, flightBody("Q1500", DAY.toString(), fareId, 1_000_000L, 3_600_000L));

		mvc.perform(get("/api/admin/flights/{id}", flightId).session(admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.flight.basePrice").value(1_000_000))
			.andExpect(jsonPath("$.flight.cabins[0].cabinClass").value("SKYBOSS"))
			.andExpect(jsonPath("$.fares[0].price").value(3_600_000));

		mvc.perform(get("/api/flights/search")
			.param("from", "QHA")
			.param("to", "QHB")
			.param("date", DAY.toString())
			.param("adults", "1")
			.param("cabin", "SKYBOSS"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.itineraries.length()").value(1))
			.andExpect(jsonPath("$.itineraries[0].fareOptions[0].cabinClass").value("SKYBOSS"))
			.andExpect(jsonPath("$.itineraries[0].fareOptions[0].cabinClassName").value("SkyBoss"))
			.andExpect(jsonPath("$.itineraries[0].fareOptions[0].benefits").value("Phòng chờ VIP"))
			.andExpect(jsonPath("$.itineraries[0].fareOptions[0].adultPrice").value(3_600_000));
	}

	@Test
	void unusedCabinClassDeletedAndInUseCabinClassRejected() throws Exception {
		mvc.perform(post("/api/admin/cabin-classes").with(csrf(mvc))
			.session(admin)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"code": "TEMP_CABIN", "name": "Hạng Tạm", "description": "",
					 "priceMultiplier": 1.50, "displayOrder": 9, "active": true}
					"""))
			.andExpect(status().isCreated());
		mvc.perform(delete("/api/admin/cabin-classes/TEMP_CABIN").with(csrf(mvc)).session(admin))
			.andExpect(status().isNoContent());

		// Hạng ghế đã có gói giá tham chiếu (tạo bằng SQL) không thể xóa -> 409 RESOURCE_IN_USE.
		jdbc.sql("""
				INSERT INTO cabin_classes (code, name, price_multiplier, display_order, active)
				VALUES ('SKYBOSS', 'SkyBoss', 3.00, 5, TRUE)
				""").update();
		jdbc.sql("""
				INSERT INTO fare_families (airline_code, cabin_class, name, carry_on_kg, checked_baggage_kg,
				                           refundable, changeable, price_multiplier, benefits)
				VALUES ('Q1', 'SKYBOSS', 'SkyBoss Flex', 14, 30, TRUE, TRUE, 1.20, 'Phòng chờ VIP')
				""").update();

		mvc.perform(delete("/api/admin/cabin-classes/SKYBOSS").with(csrf(mvc)).session(admin))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("RESOURCE_IN_USE"));
	}

	/** Review Focus #2: Hạng ghế ngừng kích hoạt ẩn khỏi tìm kiếm/tạo chuyến mới nhưng booking cũ vẫn giữ snapshot và hoàn/đổi bình thường. */
	@Test
	void deactivatedCabinClassHiddenFromPublicSearchButPreservedOnExistingBookings() throws Exception {
		jdbc.sql("""
				INSERT INTO cabin_classes (code, name, price_multiplier, display_order, active)
				VALUES ('SKYBOSS', 'SkyBoss', 3.00, 5, TRUE)
				""").update();
		long fareId = jdbc.sql("""
				INSERT INTO fare_families (airline_code, cabin_class, name, carry_on_kg, checked_baggage_kg,
				                           refundable, refund_fee, changeable, change_fee, price_multiplier, benefits)
				VALUES ('Q1', 'SKYBOSS', 'SkyBoss Flex', 14, 30, TRUE, 300000, TRUE, 100000, 1.20, 'Phòng chờ VIP')
				RETURNING id
				""").query(Long.class).single();

		long flight1 = createOne(mvc, admin, flightBody("Q1501", DAY.toString(), fareId, 1_000_000L, 3_600_000L));
		long flight2 = createOne(mvc, admin, flightBody("Q1502", DAY.plusDays(1).toString(), fareId, 1_000_000L, 3_800_000L));

		MockHttpSession customer = TestUsers.loggedIn(mvc, jdbc, Role.CUSTOMER).session();
		String holdBody = JsonMapper.shared().writeValueAsString(Map.of(
				"journeys", List.of(Map.of("direction", "OUTBOUND", "flightIds", List.of(flight1), "fareFamilyId", fareId)),
				"passengers", List.of(TestBookings.passenger("ADULT", ADULT_BORN)),
				"contact", Map.of("name", "NGUYEN VAN AN", "email", "an@example.com", "phone", "0901234567")));
		String code = TestBookings.holdCode(mvc, customer, holdBody);
		long bookingId = TestBookings.bookingId(jdbc, code);
		bookingService.issue(bookingId);

		// Ngừng kích hoạt hạng ghế SKYBOSS
		mvc.perform(put("/api/admin/cabin-classes/SKYBOSS").with(csrf(mvc))
			.session(admin)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"name": "SkyBoss Đã Đổi Tên", "description": "Ngừng bán",
					 "priceMultiplier": 3.00, "displayOrder": 5, "active": false}
					"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.active").value(false));

		// 1. Công khai không còn thấy SKYBOSS trong danh mục, gói giá công khai và tìm kiếm
		mvc.perform(get("/api/cabin-classes"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].code", not(hasItem("SKYBOSS"))));
		mvc.perform(get("/api/airlines/Q1/fare-families"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].cabinClass", not(hasItem("SKYBOSS"))));
		mvc.perform(get("/api/flights/search")
			.param("from", "QHA")
			.param("to", "QHB")
			.param("date", DAY.toString())
			.param("adults", "1")
			.param("cabin", "SKYBOSS"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.itineraries").isEmpty());

		// 1b. Báo giá & giữ chỗ mới cho hạng ghế đã ngừng kích hoạt bị từ chối (Important #1)
		String newBookingBody = JsonMapper.shared().writeValueAsString(Map.of(
				"journeys", List.of(Map.of("direction", "OUTBOUND", "flightIds", List.of(flight2), "fareFamilyId", fareId)),
				"passengers", List.of(TestBookings.passenger("ADULT", ADULT_BORN)),
				"contact", Map.of("name", "NGUYEN VAN AN", "email", "an@example.com", "phone", "0901234567")));
		mvc.perform(post("/api/bookings/quote").with(csrf(mvc))
			.session(customer)
			.contentType(MediaType.APPLICATION_JSON)
			.content(newBookingBody))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("FLIGHT_NOT_BOOKABLE"));

		// 2. Tạo chuyến bay mới dùng SKYBOSS bị từ chối
		create(mvc, admin, flightBody("Q1503", DAY.plusDays(2).toString(), fareId, 1_000_000L, 3_600_000L))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("cabins[0].cabinClass"));

		// 3. Booking cũ vẫn giữ nguyên snapshot cabinClassName & benefits
		mvc.perform(get("/api/bookings/{code}", code).session(customer))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.journeys[0].cabinClass").value("SKYBOSS"))
			.andExpect(jsonPath("$.journeys[0].cabinClassName").value("SkyBoss"))
			.andExpect(jsonPath("$.journeys[0].benefits").value("Phòng chờ VIP"));

		// 4. Hoàn vé và đổi chuyến trên booking cũ vẫn hoạt động bình thường
		mvc.perform(get("/api/bookings/{code}/journeys/OUTBOUND/refund-quote", code).session(customer))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.refundAmount").value(3_300_000));
		mvc.perform(get("/api/bookings/{code}/journeys/OUTBOUND/reschedule-options", code)
			.param("date", DAY.plusDays(1).toString())
			.session(customer))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.options.length()").value(1))
			.andExpect(jsonPath("$.options[0].itinerary.segments[0].flightId").value(flight2));
		mvc.perform(post("/api/bookings/{code}/journeys/OUTBOUND/reschedule-quote", code).with(csrf(mvc))
			.session(customer)
			.contentType(MediaType.APPLICATION_JSON)
			.content(JsonMapper.shared().writeValueAsString(Map.of("flightIds", List.of(flight2)))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.amountDue").value(300_000));
		mvc.perform(post("/api/bookings/{code}/journeys/OUTBOUND/reschedules", code).with(csrf(mvc))
			.session(customer)
			.contentType(MediaType.APPLICATION_JSON)
			.content(JsonMapper.shared().writeValueAsString(Map.of("flightIds", List.of(flight2)))))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.amountDue").value(300_000));
	}

	@Test
	void rejectsMultiplierWithMoreThanTwoDecimalPlaces() throws Exception {
		mvc.perform(post("/api/admin/cabin-classes").with(csrf(mvc))
			.session(admin)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"code": "EXTRA_DEC", "name": "Nhiều số thập phân", "description": "",
					 "priceMultiplier": 1.125, "displayOrder": 8, "active": true}
					"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("priceMultiplier"));

		mvc.perform(post("/api/admin/airlines/Q1/fare-families").with(csrf(mvc))
			.session(admin)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"cabinClass": "ECONOMY", "name": "Eco Bad Mult", "carryOnKg": 7, "checkedBaggageKg": 0,
					 "refundable": false, "refundFee": 0, "changeable": false, "changeFee": 0,
					 "priceMultiplier": 1.125, "active": true}
					"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("priceMultiplier"));
	}

	@Test
	void fareFamilyGlobalListFiltersByAirlineCabinStatusAndQuery() throws Exception {
		jdbc.sql("""
				INSERT INTO fare_families (airline_code, cabin_class, name, carry_on_kg, checked_baggage_kg,
				                           refundable, changeable, price_multiplier, benefits, active)
				VALUES ('Q1', 'ECONOMY', 'Economy Flex Plus', 10, 23, TRUE, TRUE, 1.25, 'Chọn chỗ miễn phí', TRUE),
				       ('Q1', 'ECONOMY', 'Economy Flex Old',  7,  0, FALSE, FALSE, 1.00, 'Không hoàn', FALSE),
				       ('Q2', 'ECONOMY', 'Q2 Flex',          10, 20, TRUE, TRUE, 1.20, 'Ưu tiên', TRUE)
				""").update();

		mvc.perform(get("/api/admin/fare-families")
			.param("airline", "Q1")
			.param("cabinClass", "ECONOMY")
			.param("active", "true")
			.param("q", "Flex")
			.session(admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].name", contains("Economy Flex Plus")));

		mvc.perform(get("/api/admin/fare-families")
			.param("airline", "Q1")
			.param("q", "Chọn chỗ")
			.session(admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].name", contains("Economy Flex Plus")));
	}

}
