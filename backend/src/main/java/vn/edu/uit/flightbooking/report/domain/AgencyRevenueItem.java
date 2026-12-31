package vn.edu.uit.flightbooking.report.domain;

import java.time.LocalDate;

/** Một kỳ (ngày/tháng/năm theo giờ Việt Nam) trong báo cáo Doanh thu đại lý (spec §3.4). */
public record AgencyRevenueItem(LocalDate period, long settledGmv, long commission, long serviceFee,
		long agencyVoucherCost, long agencyNetRevenue, long airlineNetPayable) {
}
