package vn.edu.uit.flightbooking.report.domain;

import java.math.BigDecimal;

/** Một hãng bay trong báo cáo Đối soát hãng bay (spec §3.4). */
public record AirlineSettlementItem(String airlineCode, String airlineName, long journeyCount,
		BigDecimal avgCommissionRate, long fareAndBaggage, long airlineVoucherCost, long feeRetained,
		long commissionDeducted, long netPayable) {
}
