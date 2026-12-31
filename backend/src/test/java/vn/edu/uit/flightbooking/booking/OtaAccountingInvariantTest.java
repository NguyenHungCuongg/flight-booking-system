package vn.edu.uit.flightbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.edu.uit.flightbooking.TestCsrf.csrf;
import static vn.edu.uit.flightbooking.booking.TestBookings.ADULT_BORN;
import static vn.edu.uit.flightbooking.booking.TestBookings.bag;
import static vn.edu.uit.flightbooking.booking.TestBookings.baggageOption;
import static vn.edu.uit.flightbooking.booking.TestBookings.body;
import static vn.edu.uit.flightbooking.booking.TestBookings.bookingId;
import static vn.edu.uit.flightbooking.booking.TestBookings.passenger;
import static vn.edu.uit.flightbooking.flight.TestFlights.DAY;
import static vn.edu.uit.flightbooking.flight.TestFlights.createOne;
import static vn.edu.uit.flightbooking.flight.TestFlights.newFlight;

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

import vn.edu.uit.flightbooking.IntegrationTest;
import vn.edu.uit.flightbooking.TestUsers;
import vn.edu.uit.flightbooking.aftersales.TestRefunds;
import vn.edu.uit.flightbooking.aftersales.TestReschedules;
import vn.edu.uit.flightbooking.common.Role;
import vn.edu.uit.flightbooking.flight.TestFlights;
import vn.edu.uit.flightbooking.payment.TestVnpay;
import vn.edu.uit.flightbooking.payment.TestVnpayApi;
import vn.edu.uit.flightbooking.payment.domain.Vnpay;
import vn.edu.uit.flightbooking.promotion.TestVouchers;

/**
 * Kiểm chứng bất biến kế toán OTA (spec §3.1–§3.3): trên mọi luồng (xuất vé, voucher đại lý, voucher hãng, khứ hồi khác
 * hãng, hoàn do khách, voucher 100%, voucher vượt vé+hành lý, đổi sang chuyến rẻ hơn rồi hủy chuyến), tổng
 * {@code agency_net_revenue + airline_net_payable == customer_net_amount} và từng con số khớp từng đồng.
 */
@IntegrationTest
@Transactional
class OtaAccountingInvariantTest {

	record LedgerTotals(long agencyNet, long airlineNet, long customerNet) {
	}

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	Vnpay vnpay;

	@Autowired
	TestVnpayApi vnpayApi;

	MockHttpSession admin;

	MockHttpSession staff;

	TestUsers.TestUser customer;

	TestFlights.Catalog catalog;

	long q1Flight;

	long q1Bag200k;

	@BeforeEach
	void setUp() throws Exception {
		vnpayApi.reset();
		admin = TestUsers.loggedIn(mvc, jdbc, Role.ADMIN).session();
		staff = TestUsers.loggedIn(mvc, jdbc, Role.STAFF).session();
		customer = TestUsers.loggedIn(mvc, jdbc, Role.CUSTOMER);
		catalog = TestFlights.catalog(jdbc);
		// Đảm bảo Q1 có hoa hồng 5.00%, gói Eco cho phép hoàn (300k) & đổi (200k)
		jdbc.sql("UPDATE airlines SET commission_rate = 5.00 WHERE code = 'Q1'").update();
		jdbc.sql("UPDATE fare_families SET refundable = TRUE, refund_fee = 300000, changeable = TRUE, change_fee = 200000 WHERE id = ?")
			.param(catalog.economyFare())
			.update();
		q1Flight = createOne(mvc, admin, newFlight(catalog, Map.of("flightNumber", "Q1501", "fares",
				List.of(Map.of("fareFamilyId", catalog.economyFare(), "price", 1_000_000)))));
		q1Bag200k = baggageOption(jdbc, "Q1", 20, 200_000);
	}

	LedgerTotals totalsForBooking(long bId) {
		return jdbc.sql("""
				SELECT COALESCE(SUM(agency_net_revenue), 0) AS agency,
				       COALESCE(SUM(airline_net_payable), 0) AS airline,
				       COALESCE(SUM(customer_net_amount), 0) AS customer
				FROM financial_entries
				WHERE booking_id = ?
				""")
			.param(bId)
			.query((rs, n) -> new LedgerTotals(rs.getLong("agency"), rs.getLong("airline"), rs.getLong("customer")))
			.single();
	}

	LedgerTotals totalsForAirline(long bId, String airlineCode) {
		return jdbc.sql("""
				SELECT COALESCE(SUM(agency_net_revenue), 0) AS agency,
				       COALESCE(SUM(airline_net_payable), 0) AS airline,
				       COALESCE(SUM(customer_net_amount), 0) AS customer
				FROM financial_entries
				WHERE booking_id = ? AND airline_code = ?
				""")
			.params(bId, airlineCode)
			.query((rs, n) -> new LedgerTotals(rs.getLong("agency"), rs.getLong("airline"), rs.getLong("customer")))
			.single();
	}

	Map<String, Object> oneWay(long flightId, long fareFamilyId) {
		return Map.of("direction", "OUTBOUND", "flightIds", List.of(flightId), "fareFamilyId", fareFamilyId);
	}

	String bookingJson(List<Map<String, Object>> journeys, List<Map<String, Object>> baggage, String voucherCode) {
		Map<String, Object> payload = new java.util.LinkedHashMap<>();
		payload.put("journeys", journeys);
		payload.put("passengers", List.of(passenger("ADULT", ADULT_BORN)));
		payload.put("contact", Map.of("name", "NGUYEN VAN AN", "email", "an@example.com", "phone", "0901234567"));
		if (baggage != null) {
			payload.put("baggage", baggage);
		}
		if (voucherCode != null) {
			payload.put("voucherCode", voucherCode);
		}
		return tools.jackson.databind.json.JsonMapper.shared().writeValueAsString(payload);
	}

	void approveRefund(long refundId) throws Exception {
		mvc.perform(post("/api/staff/refund-requests/{id}/approve", refundId).with(csrf(mvc))
			.session(staff)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"note\": \"Duyệt hoàn\"}"))
			.andExpect(status().isOk());
	}

	/** Case 1: Xuất vé thường (fare=1_000_000, bag=200_000, serviceFee=50_000, comm=5%). */
	@Test
	void case1NormalIssuanceMatchesExactOtaLedger() throws Exception {
		String req = bookingJson(List.of(oneWay(q1Flight, catalog.economyFare())),
				List.of(bag(0, "OUTBOUND", q1Bag200k)), null);

		String code = TestRefunds.issued(mvc, jdbc, vnpay, customer, req);
		long bId = bookingId(jdbc, code);

		LedgerTotals t = totalsForBooking(bId);
		assertThat(t).isEqualTo(new LedgerTotals(100_000, 1_150_000, 1_250_000));
		assertThat(t.agencyNet() + t.airlineNet()).isEqualTo(t.customerNet());
	}

	/** Case 2: Voucher AGENCY 80.000 — tiền trả hãng giữ nguyên 1.150.000, doanh thu đại lý còn 20.000. */
	@Test
	void case2AgencyVoucherReducesAgencyRevenueWithoutTouchingAirlinePayable() throws Exception {
		TestVouchers.insert(jdbc, "QVAG80K", Map.of("funded_by", "AGENCY", "discount_type", "FIXED",
				"discount_value", 80_000));
		String req = bookingJson(List.of(oneWay(q1Flight, catalog.economyFare())),
				List.of(bag(0, "OUTBOUND", q1Bag200k)), "QVAG80K");

		String code = TestRefunds.issued(mvc, jdbc, vnpay, customer, req);
		long bId = bookingId(jdbc, code);

		LedgerTotals t = totalsForBooking(bId);
		assertThat(t).isEqualTo(new LedgerTotals(20_000, 1_150_000, 1_170_000));
		assertThat(t.agencyNet() + t.airlineNet()).isEqualTo(t.customerNet());
	}

	/** Case 3: Voucher AIRLINE 100.000 — hoa hồng 5% trên 900.000 = 45.000 → agency=95.000, airline=1.055.000. */
	@Test
	void case3AirlineVoucherCalculatesCommissionOnNetAirlineFare() throws Exception {
		TestVouchers.insert(jdbc, "QVQ1100K", Map.of("funded_by", "AIRLINE", "airline_code", "Q1",
				"discount_type", "FIXED", "discount_value", 100_000));
		String req = bookingJson(List.of(oneWay(q1Flight, catalog.economyFare())),
				List.of(bag(0, "OUTBOUND", q1Bag200k)), "QVQ1100K");

		String code = TestRefunds.issued(mvc, jdbc, vnpay, customer, req);
		long bId = bookingId(jdbc, code);

		LedgerTotals t = totalsForBooking(bId);
		assertThat(t).isEqualTo(new LedgerTotals(95_000, 1_055_000, 1_150_000));
		assertThat(t.agencyNet() + t.airlineNet()).isEqualTo(t.customerNet());
	}

	/** Case 4 (Review Focus #4): Khứ hồi khác hãng Q1 + Q2 áp mã AIRLINE của Q1 — Q2 không bị ảnh hưởng một đồng nào. */
	@Test
	void case4MixedRoundTripAirlineVoucherDoesNotAffectOtherAirlineSettlement() throws Exception {
		jdbc.sql("INSERT INTO airlines (code, name, ticket_prefix, commission_rate) VALUES ('Q9', 'Hãng Chín', '999', 4.00)")
			.update();
		long q9Fare = jdbc.sql("""
				INSERT INTO fare_families (airline_code, cabin_class, name, carry_on_kg, checked_baggage_kg,
				                           refundable, refund_fee, changeable, change_fee)
				VALUES ('Q9', 'ECONOMY', 'Eco Q9', 7, 0, true, 0, true, 0) RETURNING id
				""").query(Long.class).single();
		String returnDay = DAY.plusDays(3).toString();
		long q9Flight = createOne(mvc, admin, newFlight(catalog, Map.of("airlineCode", "Q9", "flightNumber", "Q9501",
				"departureAirport", "QHB", "arrivalAirport", "QHA", "fromDate", returnDay, "toDate", returnDay,
				"fares", List.of(Map.of("fareFamilyId", q9Fare, "price", 800_000)))));

		TestVouchers.insert(jdbc, "QVQ1MIX", Map.of("funded_by", "AIRLINE", "airline_code", "Q1",
				"discount_type", "FIXED", "discount_value", 100_000));
		String req = bookingJson(
				List.of(oneWay(q1Flight, catalog.economyFare()),
						Map.of("direction", "RETURN", "flightIds", List.of(q9Flight), "fareFamilyId", q9Fare)),
				List.of(bag(0, "OUTBOUND", q1Bag200k)), "QVQ1MIX");

		String code = TestRefunds.issued(mvc, jdbc, vnpay, customer, req);
		long bId = bookingId(jdbc, code);

		assertThat(totalsForAirline(bId, "Q1")).isEqualTo(new LedgerTotals(95_000, 1_055_000, 1_150_000));
		// Q9: fare=800k, serviceFee=50k, comm=4%=32k → agency=82k, airline=768k, customer=850k, airline_discount=0
		assertThat(totalsForAirline(bId, "Q9")).isEqualTo(new LedgerTotals(82_000, 768_000, 850_000));
		long q9AirlineDiscount = jdbc
			.sql("SELECT airline_discount_amount FROM financial_entries WHERE booking_id = ? AND airline_code = 'Q9'")
			.param(bId)
			.query(Long.class)
			.single();
		assertThat(q9AirlineDiscount).isZero();
	}

	/** Case 5: Hoàn do khách (refundFee=300k) trên Case 2 — khách nhận 820k, lũy kế agency=50k, airline=300k. */
	@Test
	void case5CustomerRefundKeepsServiceFeeForAgencyAndRefundFeeForAirline() throws Exception {
		TestVouchers.insert(jdbc, "QVAG80R", Map.of("funded_by", "AGENCY", "discount_type", "FIXED",
				"discount_value", 80_000));
		String req = bookingJson(List.of(oneWay(q1Flight, catalog.economyFare())),
				List.of(bag(0, "OUTBOUND", q1Bag200k)), "QVAG80R");

		String code = TestRefunds.issued(mvc, jdbc, vnpay, customer, req);
		long refundId = TestRefunds.requestId(mvc, customer.session(), code, "OUTBOUND", "Đổi kế hoạch");
		long refundAmount = jdbc.sql("SELECT refund_amount FROM refund_requests WHERE id = ?")
			.param(refundId)
			.query(Long.class)
			.single();
		assertThat(refundAmount).isEqualTo(820_000);

		approveRefund(refundId);
		long bId = bookingId(jdbc, code);
		LedgerTotals t = totalsForBooking(bId);
		assertThat(t).isEqualTo(new LedgerTotals(50_000, 300_000, 350_000));
		assertThat(t.agencyNet() + t.airlineNet()).isEqualTo(t.customerNet());
	}

	/** Case 6: Hoàn do khách với voucher AGENCY 100% (BR-40 paid=0) và voucher AGENCY > fare + baggage (paid=30k). */
	@Test
	void case6CustomerRefundWithFullAndOverlappingAgencyVouchersStaysBalanced() throws Exception {
		// 6a: 100% AGENCY voucher → BR-40 xuất vé ngay, paid = 0
		TestVouchers.insert(jdbc, "QVFREE100", Map.of("funded_by", "AGENCY", "discount_type", "PERCENT",
				"discount_value", 100));
		String reqFull = bookingJson(List.of(oneWay(q1Flight, catalog.economyFare())), null, "QVFREE100");
		String fullCode = TestBookings.holdCode(mvc, customer.session(), reqFull);
		long fullRefundId = TestRefunds.requestId(mvc, customer.session(), fullCode, "OUTBOUND", "Hủy vé miễn phí");
		approveRefund(fullRefundId);
		assertThat(totalsForBooking(bookingId(jdbc, fullCode))).isEqualTo(new LedgerTotals(0, 0, 0));

		// 6b: fare=180k, serviceFee=50k, agencyDiscount=200k → paid=30k, base=0, retainedServiceFee=30k
		long cheapFlight = createOne(mvc, admin, newFlight(catalog, Map.of("flightNumber", "Q1502", "departureTime",
				"14:00", "fares", List.of(Map.of("fareFamilyId", catalog.economyFare(), "price", 180_000)))));
		TestVouchers.insert(jdbc, "QVAG200K", Map.of("funded_by", "AGENCY", "discount_type", "FIXED",
				"discount_value", 200_000));
		String reqOver = bookingJson(List.of(oneWay(cheapFlight, catalog.economyFare())), null, "QVAG200K");
		String overCode = TestRefunds.issued(mvc, jdbc, vnpay, customer, reqOver);
		long overRefundId = TestRefunds.requestId(mvc, customer.session(), overCode, "OUTBOUND", "Hủy vé giảm sâu");
		approveRefund(overRefundId);
		assertThat(totalsForBooking(bookingId(jdbc, overCode))).isEqualTo(new LedgerTotals(30_000, 0, 30_000));
	}

	/** Case 7: Đổi sang chuyến rẻ hơn (1.5M → 1.2M, phí đổi 200k) rồi hãng hủy chuyến mới → hoàn 1.25M, lũy kế airline=500k. */
	@Test
	void case7RescheduleToCheaperFlightThenFlightCancelledStaysBalanced() throws Exception {
		long expensiveFlight = createOne(mvc, admin, newFlight(catalog, Map.of("flightNumber", "Q1510", "departureTime",
				"08:00", "fares", List.of(Map.of("fareFamilyId", catalog.economyFare(), "price", 1_500_000)))));
		long cheaperFlight = createOne(mvc, admin, newFlight(catalog, Map.of("flightNumber", "Q1511", "departureTime",
				"15:00", "fares", List.of(Map.of("fareFamilyId", catalog.economyFare(), "price", 1_200_000)))));

		String req = bookingJson(List.of(oneWay(expensiveFlight, catalog.economyFare())), null, null);
		String code = TestRefunds.issued(mvc, jdbc, vnpay, customer, req);

		// Đổi sang chuyến rẻ hơn: trả phí đổi 200k
		long rescheduleId = TestReschedules.confirmId(mvc, customer.session(), code, "OUTBOUND", cheaperFlight);
		String txnRef = TestReschedules.payTxnRef(mvc, customer.session(), rescheduleId);
		mvc.perform(get("/api/payments/vnpay/ipn").params(TestVnpay.callback(vnpay, txnRef, 200_000, "00")))
			.andExpect(status().isOk());

		// Admin hủy chuyến mới → tạo yêu cầu hoàn FLIGHT_CANCELLED = 1.200.000 + 50.000 serviceFee = 1.250.000
		mvc.perform(post("/api/admin/flights/{id}/cancel", cheaperFlight).with(csrf(mvc)).session(admin))
			.andExpect(status().isOk());

		long bId = bookingId(jdbc, code);
		long refundId = jdbc
			.sql("SELECT id FROM refund_requests WHERE booking_id = ? AND source = 'FLIGHT_CANCELLED'")
			.param(bId)
			.query(Long.class)
			.single();
		long refundAmount = jdbc.sql("SELECT refund_amount FROM refund_requests WHERE id = ?")
			.param(refundId)
			.query(Long.class)
			.single();
		assertThat(refundAmount).isEqualTo(1_250_000);

		approveRefund(refundId);
		LedgerTotals t = totalsForBooking(bId);
		// Lũy kế: agency=0, airline = 200k changeFee + 300k retainedFareDiff = 500k, customer = 1.55M + 200k - 1.25M = 500k
		assertThat(t).isEqualTo(new LedgerTotals(0, 500_000, 500_000));
		assertThat(t.agencyNet() + t.airlineNet()).isEqualTo(t.customerNet());
	}

	/** Fix #1: Booking đã xuất vé trước khi có V5 (chưa có bút toán ISSUANCE) không được ghi bút toán đảo ngược lẻ. */
	@Test
	void legacyBookingWithoutIssuanceLedgerSkipsRefundEntry() throws Exception {
		String req = bookingJson(List.of(oneWay(q1Flight, catalog.economyFare())), null, null);
		String code = TestRefunds.issued(mvc, jdbc, vnpay, customer, req);
		long bId = bookingId(jdbc, code);

		// Giả lập booking xuất vé trước V5: chưa có dòng ISSUANCE trong financial_entries
		jdbc.sql("DELETE FROM financial_entries WHERE booking_id = ?").param(bId).update();

		long refundId = TestRefunds.requestId(mvc, customer.session(), code, "OUTBOUND", "Hoàn vé cũ");
		approveRefund(refundId);

		long entryCount = jdbc.sql("SELECT count(*) FROM financial_entries WHERE booking_id = ?")
			.param(bId)
			.query(Long.class)
			.single();
		assertThat(entryCount).isZero();
	}

}
