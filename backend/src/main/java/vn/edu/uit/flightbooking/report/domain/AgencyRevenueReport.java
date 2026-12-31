package vn.edu.uit.flightbooking.report.domain;

import java.util.List;

/**
 * Báo cáo Doanh thu đại lý (tab mặc định, spec §3.4) tổng hợp từ sổ hạch toán bất biến {@code financial_entries}. Luôn
 * bảo toàn bất biến {@code totalAgencyNetRevenue + totalAirlinePayable == totalSettledGmv}.
 */
public record AgencyRevenueReport(List<AgencyRevenueItem> items, long totalSettledGmv, long totalCommission,
		long totalServiceFee, long totalAgencyVoucherCost, long totalAgencyNetRevenue, long totalAirlinePayable) {

	public static AgencyRevenueReport of(List<AgencyRevenueItem> items) {
		long settledGmv = items.stream().mapToLong(AgencyRevenueItem::settledGmv).sum();
		long commission = items.stream().mapToLong(AgencyRevenueItem::commission).sum();
		long serviceFee = items.stream().mapToLong(AgencyRevenueItem::serviceFee).sum();
		long agencyVoucherCost = items.stream().mapToLong(AgencyRevenueItem::agencyVoucherCost).sum();
		long agencyNetRevenue = items.stream().mapToLong(AgencyRevenueItem::agencyNetRevenue).sum();
		long airlinePayable = items.stream().mapToLong(AgencyRevenueItem::airlineNetPayable).sum();
		return new AgencyRevenueReport(items, settledGmv, commission, serviceFee, agencyVoucherCost, agencyNetRevenue,
				airlinePayable);
	}

}
