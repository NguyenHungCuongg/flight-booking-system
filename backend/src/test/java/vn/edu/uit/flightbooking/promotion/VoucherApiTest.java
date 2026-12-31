package vn.edu.uit.flightbooking.promotion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.uit.flightbooking.IntegrationTest;
import vn.edu.uit.flightbooking.common.BusinessException;
import vn.edu.uit.flightbooking.common.ErrorCode;

/** BR-30 (điều kiện 1–4), BR-31 qua {@link VoucherApi#check}. Voucher tạo bằng SQL, mã QV… (seed không nạp khi test). */
@IntegrationTest
@Transactional
class VoucherApiTest {

	@Autowired
	VoucherApi vouchers;

	@Autowired
	JdbcClient jdbc;

	static List<VoucherApi.JourneyCharge> single(String airlineCode, long fare, long baggage, long serviceFee) {
		return List.of(new VoucherApi.JourneyCharge("OUTBOUND", airlineCode, fare, baggage, serviceFee));
	}

	/** Gọi {@code check} và trả {@code reason} của VOUCHER_INVALID; test hỏng nếu không có lỗi hoặc sai loại lỗi. */
	String reasonOf(String code, List<VoucherApi.JourneyCharge> journeys) {
		Throwable thrown = catchThrowable(() -> vouchers.check(code, journeys));
		assertThat(thrown).isInstanceOf(BusinessException.class);
		BusinessException e = (BusinessException) thrown;
		assertThat(e.code()).isEqualTo(ErrorCode.VOUCHER_INVALID);
		return (String) e.properties().get("reason");
	}

	void insertAirline(String code, String name, String prefix) {
		jdbc.sql("INSERT INTO airlines (code, name, ticket_prefix) VALUES (?, ?, ?)")
			.params(code, name, prefix)
			.update();
	}

	@Test
	void usableVoucherReturnsIdCodeAndDiscountWithoutReserving() {
		long id = TestVouchers.insert(jdbc, "QVWELCOME", Map.of("max_discount", 200_000));

		// Ví dụ TDD §8.8: 10% của 6.048.000 vượt mức tối đa nên giảm 200.000.
		assertThat(vouchers.check("QVWELCOME", single("VN", 6_048_000, 0, 0)))
			.isEqualTo(new VoucherApi.Applied(id, "QVWELCOME", "AGENCY", null, 200_000, Map.of("OUTBOUND", 200_000L)));
		assertThat(TestVouchers.usedCount(jdbc, id)).isZero();
	}

	@Test
	void codeIsMatchedIgnoringCaseAndSpaces() {
		TestVouchers.insert(jdbc, "QVLOWER", Map.of());

		assertThat(vouchers.check("  qvlower ", single("VN", 1_000_000, 0, 0)).code()).isEqualTo("QVLOWER");
	}

	@Test
	void eachRejectionReportsItsReason() {
		OffsetDateTime now = OffsetDateTime.now();
		TestVouchers.insert(jdbc, "QVOFF", Map.of("active", false));
		TestVouchers.insert(jdbc, "QVFUTURE",
				Map.of("valid_from", now.plusDays(1), "valid_to", now.plusDays(2)));
		TestVouchers.insert(jdbc, "QVPAST", Map.of("valid_from", now.minusDays(2), "valid_to", now.minusDays(1)));
		TestVouchers.insert(jdbc, "QVFULL", Map.of("usage_limit", 2, "used_count", 2));
		TestVouchers.insert(jdbc, "QVMIN", Map.of("min_order_amount", 1_000_000));

		assertThat(reasonOf("QVNONE", single("VN", 1_000_000, 0, 0))).isEqualTo("NOT_FOUND");
		assertThat(reasonOf("   ", single("VN", 1_000_000, 0, 0))).isEqualTo("NOT_FOUND");
		assertThat(reasonOf("QVOFF", single("VN", 1_000_000, 0, 0))).isEqualTo("INACTIVE");
		assertThat(reasonOf("QVFUTURE", single("VN", 1_000_000, 0, 0))).isEqualTo("NOT_STARTED");
		assertThat(reasonOf("QVPAST", single("VN", 1_000_000, 0, 0))).isEqualTo("EXPIRED");
		assertThat(reasonOf("QVFULL", single("VN", 1_000_000, 0, 0))).isEqualTo("EXHAUSTED");
		assertThat(reasonOf("QVMIN", single("VN", 999_999, 0, 0))).isEqualTo("MIN_ORDER_NOT_MET");
		assertThat(vouchers.check("QVMIN", single("VN", 1_000_000, 0, 0)).discountTotal()).isEqualTo(100_000);
	}

	@Test
	void airlineVoucherOnMixedRoundTripAppliesOnlyToMatchingAirlineFare() {
		insertAirline("Q1", "Hãng Một", "801");
		insertAirline("Q2", "Hãng Hai", "802");
		long id = TestVouchers.insert(jdbc, "QVQ1TEN", Map.of("funded_by", "AIRLINE", "airline_code", "Q1",
				"discount_type", "PERCENT", "discount_value", 10, "min_order_amount", 900_000));
		TestVouchers.insert(jdbc, "QVQ1HIGH", Map.of("funded_by", "AIRLINE", "airline_code", "Q1",
				"discount_type", "PERCENT", "discount_value", 10, "min_order_amount", 1_000_001));

		List<VoucherApi.JourneyCharge> roundTrip = List.of(
				new VoucherApi.JourneyCharge("OUTBOUND", "Q1", 1_000_000, 200_000, 50_000),
				new VoucherApi.JourneyCharge("RETURN", "Q2", 800_000, 0, 50_000));

		VoucherApi.Applied applied = vouchers.check("QVQ1TEN", roundTrip);
		assertThat(applied).isEqualTo(new VoucherApi.Applied(id, "QVQ1TEN", "AIRLINE", "Q1", 100_000,
				Map.of("OUTBOUND", 100_000L, "RETURN", 0L)));
		// Chiều Q1 có fare + bag + fee = 1.250.000 nhưng AIRLINE voucher chỉ tính trên fare = 1.000.000
		assertThat(reasonOf("QVQ1HIGH", roundTrip)).isEqualTo("MIN_ORDER_NOT_MET");
	}

	@Test
	void airlineVoucherRejectedWhenBookingHasNoMatchingAirline() {
		insertAirline("Q3", "Hãng Ba Đặc Biệt", "803");
		insertAirline("Q4", "Hãng Bốn", "804");
		TestVouchers.insert(jdbc, "QVQ3ONLY",
				Map.of("funded_by", "AIRLINE", "airline_code", "Q3", "discount_type", "FIXED", "discount_value", 50_000));

		Throwable thrown = catchThrowable(() -> vouchers.check("QVQ3ONLY", single("Q4", 1_000_000, 0, 50_000)));
		assertThat(thrown).isInstanceOf(BusinessException.class);
		BusinessException e = (BusinessException) thrown;
		assertThat(e.code()).isEqualTo(ErrorCode.VOUCHER_INVALID);
		assertThat(e.properties()).containsEntry("reason", "AIRLINE_NOT_MATCHED");
		assertThat(e.getMessage()).contains("Hãng Ba Đặc Biệt");
	}

	@Test
	void agencyVoucherAllAirlinesProratesAcrossAllJourneys() {
		long id = TestVouchers.insert(jdbc, "QVAGENCY",
				Map.of("funded_by", "AGENCY", "discount_type", "FIXED", "discount_value", 100_000));

		List<VoucherApi.JourneyCharge> roundTrip = List.of(
				new VoucherApi.JourneyCharge("OUTBOUND", "Q1", 750_000, 200_000, 50_000), // subtotal = 1.000.000
				new VoucherApi.JourneyCharge("RETURN", "Q2", 1_950_000, 0, 50_000)); // subtotal = 2.000.000

		VoucherApi.Applied applied = vouchers.check("QVAGENCY", roundTrip);
		assertThat(applied).isEqualTo(new VoucherApi.Applied(id, "QVAGENCY", "AGENCY", null, 100_000,
				Map.of("OUTBOUND", 33_333L, "RETURN", 66_667L)));
	}

}
