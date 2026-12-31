package vn.edu.uit.flightbooking.report.domain;

import java.util.List;

/**
 * Báo cáo Đối soát theo hãng bay (spec §3.4) tổng hợp từ {@code financial_entries}. Tổng {@code totalNetPayable} khớp
 * tuyệt đối từng đồng với {@code totalAirlinePayable} của báo cáo Doanh thu đại lý trong cùng khoảng thời gian.
 */
public record AirlineSettlementReport(List<AirlineSettlementItem> items, long totalJourneys, long totalFareAndBaggage,
		long totalAirlineVoucherCost, long totalFeeRetained, long totalCommissionDeducted, long totalNetPayable) {

	public static AirlineSettlementReport of(List<AirlineSettlementItem> items) {
		long journeys = items.stream().mapToLong(AirlineSettlementItem::journeyCount).sum();
		long fareAndBaggage = items.stream().mapToLong(AirlineSettlementItem::fareAndBaggage).sum();
		long airlineVoucherCost = items.stream().mapToLong(AirlineSettlementItem::airlineVoucherCost).sum();
		long feeRetained = items.stream().mapToLong(AirlineSettlementItem::feeRetained).sum();
		long commissionDeducted = items.stream().mapToLong(AirlineSettlementItem::commissionDeducted).sum();
		long netPayable = items.stream().mapToLong(AirlineSettlementItem::netPayable).sum();
		return new AirlineSettlementReport(items, journeys, fareAndBaggage, airlineVoucherCost, feeRetained,
				commissionDeducted, netPayable);
	}

}
