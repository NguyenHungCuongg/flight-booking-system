package vn.edu.uit.flightbooking.promotion;

import java.math.BigInteger;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.uit.flightbooking.catalog.CatalogApi;
import vn.edu.uit.flightbooking.promotion.domain.Voucher;
import vn.edu.uit.flightbooking.promotion.domain.VoucherFunding;
import vn.edu.uit.flightbooking.promotion.infra.VoucherRepository;

/**
 * API công khai của module promotion (TDD §3.2, spec §3.2): kiểm tra voucher theo danh sách chiều bay, bên tài trợ
 * ({@code AGENCY}/{@code AIRLINE}) và phạm vi hãng, giữ và trả lượt dùng. Booking gọi trong transaction của mình; giữ
 * lượt sau cùng vì {@code vouchers} khoá sau cùng (TDD §5.4).
 */
@Service
public class VoucherApi {

	/** Chi phí của một chiều bay truyền vào {@link #check} để xác định điều kiện và phân bổ mức giảm. */
	public record JourneyCharge(String direction, String airlineCode, long fareTotal, long baggageTotal,
			long serviceFeeTotal) {
	}

	/**
	 * Kết quả {@link #check}: kèm nguồn tài trợ ({@code AGENCY}/{@code AIRLINE}), phạm vi hãng và mức giảm phân bổ cho
	 * từng chiều (spec §3.2).
	 */
	public record Applied(long voucherId, String code, String fundedBy, String airlineCode, long discountTotal,
			Map<String, Long> discountByDirection) {
	}

	private final VoucherRepository vouchers;

	private final CatalogApi catalog;

	private final JdbcClient jdbc;

	VoucherApi(VoucherRepository vouchers, CatalogApi catalog, JdbcClient jdbc) {
		this.vouchers = vouchers;
		this.catalog = catalog;
		this.jdbc = jdbc;
	}

	/**
	 * BR-30 điều kiện 1–4, phạm vi hãng và BR-31 theo spec §3.2. Chỉ đọc, chưa giữ lượt. Mã không phân biệt hoa thường
	 * và bỏ khoảng trắng hai đầu. Không dùng được thì ném VOUCHER_INVALID kèm {@code reason}.
	 */
	@Transactional(readOnly = true)
	public Applied check(String code, List<JourneyCharge> journeys) {
		Voucher voucher = vouchers.findByCode(code.strip().toUpperCase(Locale.ROOT))
			.orElseThrow(VoucherRejection.NOT_FOUND::toException);
		voucher.availabilityRejection(Instant.now()).ifPresent(rejection -> {
			throw rejection.toException();
		});

		String scopeAirline = voucher.getAirlineCode();
		VoucherFunding funding = voucher.getFundedBy();
		long[] eligibleSubtotals = new long[journeys.size()];
		boolean[] eligible = new boolean[journeys.size()];
		int eligibleCount = 0;
		long eligibleSum = 0;
		for (int i = 0; i < journeys.size(); i++) {
			JourneyCharge j = journeys.get(i);
			if (scopeAirline == null || scopeAirline.equals(j.airlineCode())) {
				eligible[i] = true;
				eligibleCount++;
				long sub = funding == VoucherFunding.AIRLINE ? j.fareTotal()
						: j.fareTotal() + j.baggageTotal() + j.serviceFeeTotal();
				eligibleSubtotals[i] = sub;
				eligibleSum += sub;
			}
		}
		if (eligibleCount == 0) {
			String airlineName = catalog.airlineName(scopeAirline).orElse(scopeAirline);
			throw VoucherRejection.AIRLINE_NOT_MATCHED
				.toException("Mã giảm giá chỉ áp dụng cho chuyến bay của hãng " + airlineName);
		}
		if (eligibleSum < voucher.getMinOrderAmount()) {
			throw VoucherRejection.MIN_ORDER_NOT_MET.toException();
		}

		long discountTotal = voucher.discountFor(eligibleSum);
		Map<String, Long> shares = allocate(discountTotal, journeys, eligible, eligibleSubtotals, eligibleSum);
		return new Applied(voucher.getId(), voucher.getCode(), funding.name(), scopeAirline, discountTotal, shares);
	}

	private static Map<String, Long> allocate(long discountTotal, List<JourneyCharge> journeys, boolean[] eligible,
			long[] eligibleSubtotals, long eligibleSum) {
		Map<String, Long> result = new LinkedHashMap<>();
		int lastPositive = -1;
		for (int i = 0; i < journeys.size(); i++) {
			if (eligible[i] && eligibleSubtotals[i] > 0) {
				lastPositive = i;
			}
		}
		long allocated = 0;
		BigInteger totalBig = BigInteger.valueOf(discountTotal);
		BigInteger sumBig = BigInteger.valueOf(eligibleSum);
		for (int i = 0; i < journeys.size(); i++) {
			long share = 0;
			if (discountTotal > 0 && eligible[i] && eligibleSubtotals[i] > 0) {
				if (i == lastPositive) {
					share = discountTotal - allocated;
				}
				else {
					share = totalBig.multiply(BigInteger.valueOf(eligibleSubtotals[i])).divide(sumBig).longValueExact();
					allocated += share;
				}
			}
			result.put(journeys.get(i).direction(), share);
		}
		return Map.copyOf(result);
	}

	/**
	 * Q-14 (BR-32). Hết lượt thì báo EXHAUSTED. Không kiểm tra lại {@code active} và thời hạn: {@link #check} đã làm
	 * trong cùng transaction, và thay đổi của Admin chỉ áp dụng cho booking mới (FR-100).
	 */
	@Transactional
	public void reserve(long voucherId) {
		int updated = jdbc.sql("""
				UPDATE vouchers
				SET used_count = used_count + 1
				WHERE id = :id AND (usage_limit IS NULL OR used_count < usage_limit)
				""").param("id", voucherId).update();
		if (updated == 0) {
			throw VoucherRejection.EXHAUSTED.toException();
		}
	}

	/** Q-15. Mỗi lượt rời trạng thái giữ thì gọi đúng một lần (APP_FLOW §4.3); không bao giờ xuống dưới 0. */
	@Transactional
	public void release(long voucherId) {
		jdbc.sql("UPDATE vouchers SET used_count = used_count - 1 WHERE id = :id AND used_count > 0")
			.param("id", voucherId)
			.update();
	}

}
