package vn.edu.uit.flightbooking.report.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.uit.flightbooking.IntegrationTest;
import vn.edu.uit.flightbooking.report.TestReports;

@IntegrationTest
@Transactional
class ReportServiceTest {

	private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

	@Autowired
	ReportService reportService;

	@Autowired
	JdbcClient jdbc;

	@Test
	void calculatesCashFlowAccuratelyGroupedByDay() {
		LocalDate day1 = LocalDate.of(2026, 10, 1);
		LocalDate day2 = LocalDate.of(2026, 10, 2);

		Instant t1 = day1.atTime(10, 0).atZone(VIETNAM).toInstant();
		Instant t2 = day1.atTime(15, 30).atZone(VIETNAM).toInstant();
		Instant t3 = day2.atTime(9, 0).atZone(VIETNAM).toInstant();

		TestReports.insertPayment(jdbc, "CHARGE", "SUCCESS", 2_000_000, t1);
		TestReports.insertPayment(jdbc, "REFUND", "SUCCESS", 500_000, t2);
		TestReports.insertPayment(jdbc, "CHARGE", "SUCCESS", 3_000_000, t3);
		TestReports.insertPayment(jdbc, "CHARGE", "PENDING", 10_000_000, t1); // Không tính PENDING
		TestReports.insertPayment(jdbc, "CHARGE", "FAILED", 5_000_000, t1); // Không tính FAILED

		CashFlowReport report = reportService.getCashFlow(day1, day2, CashFlowGroupBy.DAY);

		assertThat(report.totalCharged()).isEqualTo(5_000_000);
		assertThat(report.totalRefunded()).isEqualTo(500_000);
		assertThat(report.netRevenue()).isEqualTo(4_500_000);

		assertThat(report.items()).hasSize(2);
		CashFlowItem item1 = report.items().get(0);
		assertThat(item1.period()).isEqualTo(day1);
		assertThat(item1.charged()).isEqualTo(2_000_000);
		assertThat(item1.refunded()).isEqualTo(500_000);
		assertThat(item1.net()).isEqualTo(1_500_000);

		CashFlowItem item2 = report.items().get(1);
		assertThat(item2.period()).isEqualTo(day2);
		assertThat(item2.charged()).isEqualTo(3_000_000);
		assertThat(item2.refunded()).isZero();
		assertThat(item2.net()).isEqualTo(3_000_000);
	}

	@Test
	void calculatesSalesGroupedByAirlineAndRoute() {
		LocalDate from = LocalDate.of(2026, 10, 1);
		LocalDate to = LocalDate.of(2026, 10, 5);
		Instant issueTime = from.atTime(8, 0).atZone(VIETNAM).toInstant();

		TestReports.insertAirline(jdbc, "QA", "Hãng Hàng Không A");
		TestReports.insertAirline(jdbc, "QB", "Hãng Hàng Không B");
		TestReports.insertAirport(jdbc, "QAA", "Sân bay AA", "Hà Nội");
		TestReports.insertAirport(jdbc, "QBB", "Sân bay BB", "TP. Hồ Chí Minh");

		long flight1 = TestReports.insertFlight(jdbc, "QA101", "QA", "QAA", "QBB", issueTime.plusSeconds(86400), "SCHEDULED");
		long flight2 = TestReports.insertFlight(jdbc, "QB201", "QB", "QBB", "QAA", issueTime.plusSeconds(86400), "SCHEDULED");

		long booking = TestReports.insertBooking(jdbc, "BKREPSAL01", 3_000_000);
		long p1 = TestReports.insertPassenger(jdbc, booking, "NGUYEN", "VAN A");
		long p2 = TestReports.insertPassenger(jdbc, booking, "TRAN", "THI B");

		long seg1 = TestReports.insertSegment(jdbc, booking, flight1, "ACTIVE");
		long seg2 = TestReports.insertSegment(jdbc, booking, flight2, "ACTIVE");
		long segCancelled = TestReports.insertSegment(jdbc, booking, flight1, "CANCELLED"); // Không tính

		TestReports.insertTicket(jdbc, booking, seg1, p1, "9990000000001", 1_200_000, issueTime);
		TestReports.insertTicket(jdbc, booking, seg2, p2, "9990000000002", 1_800_000, issueTime);
		TestReports.insertTicket(jdbc, booking, segCancelled, p1, "9990000000003", 500_000, issueTime);

		// 1. Nhóm theo hãng
		SalesReport byAirline = reportService.getSales(from, to, SalesGroupBy.AIRLINE);
		assertThat(byAirline.totalTickets()).isEqualTo(2);
		assertThat(byAirline.totalRevenue()).isEqualTo(3_000_000);
		assertThat(byAirline.items()).hasSize(2);
		assertThat(byAirline.items().get(0).groupKey()).isEqualTo("QB");
		assertThat(byAirline.items().get(0).revenue()).isEqualTo(1_800_000);
		assertThat(byAirline.items().get(1).groupKey()).isEqualTo("QA");
		assertThat(byAirline.items().get(1).revenue()).isEqualTo(1_200_000);

		// 2. Nhóm theo tuyến
		SalesReport byRoute = reportService.getSales(from, to, SalesGroupBy.ROUTE);
		assertThat(byRoute.totalTickets()).isEqualTo(2);
		assertThat(byRoute.totalRevenue()).isEqualTo(3_000_000);
		assertThat(byRoute.items().get(0).groupKey()).isEqualTo("QBB-QAA");
		assertThat(byRoute.items().get(1).groupKey()).isEqualTo("QAA-QBB");
	}

	@Test
	void calculatesLoadFactorRespectingOccupiedSeatsAndAirlineFilter() {
		LocalDate from = LocalDate.of(2026, 11, 1);
		LocalDate to = LocalDate.of(2026, 11, 2);
		Instant dep1 = from.atTime(6, 0).atZone(VIETNAM).toInstant();
		Instant dep2 = from.atTime(12, 0).atZone(VIETNAM).toInstant();

		TestReports.insertAirline(jdbc, "QC", "Hãng Hàng Không C");
		TestReports.insertAirline(jdbc, "QD", "Hãng Hàng Không D");
		TestReports.insertAirport(jdbc, "QCC", "Sân bay CC", "Đà Nẵng");
		TestReports.insertAirport(jdbc, "QDD", "Sân bay DD", "Hải Phòng");

		long f1 = TestReports.insertFlight(jdbc, "QC101", "QC", "QCC", "QDD", dep1, "SCHEDULED");
		TestReports.insertCabin(jdbc, f1, "ECONOMY", 100, 20); // Đã lấp 80/100 = 80.0%

		long f2 = TestReports.insertFlight(jdbc, "QD201", "QD", "QDD", "QCC", dep2, "SCHEDULED");
		TestReports.insertCabin(jdbc, f2, "BUSINESS", 20, 10); // Đã lấp 10/20 = 50.0%

		// Lọc toàn bộ
		LoadFactorReport all = reportService.getLoadFactor(from, to, null);
		assertThat(all.items()).hasSize(2);
		assertThat(all.totalSeats()).isEqualTo(120);
		assertThat(all.occupiedSeats()).isEqualTo(90);
		assertThat(all.averageLoadFactorPercent()).isEqualTo(75.0); // 90 / 120 = 75.0%

		assertThat(all.items().get(0).flightNumber()).isEqualTo("QC101");
		assertThat(all.items().get(0).loadFactorPercent()).isEqualTo(80.0);

		// Lọc theo hãng QC
		LoadFactorReport qcOnly = reportService.getLoadFactor(from, to, "QC");
		assertThat(qcOnly.items()).hasSize(1);
		assertThat(qcOnly.items().get(0).flightNumber()).isEqualTo("QC101");
		assertThat(qcOnly.totalSeats()).isEqualTo(100);
		assertThat(qcOnly.occupiedSeats()).isEqualTo(80);
		assertThat(qcOnly.averageLoadFactorPercent()).isEqualTo(80.0);
	}

	@Test
	void agencyRevenueAndAirlineSettlementReconcilePerPeriod() {
		TestReports.insertAirline(jdbc, "QE", "Hãng E");
		TestReports.insertAirline(jdbc, "QF", "Hãng F");
		TestReports.insertAirport(jdbc, "QEE", "Sân bay EE", "Hà Nội");
		TestReports.insertAirport(jdbc, "QFF", "Sân bay FF", "Đà Nẵng");
		Instant dep = LocalDate.of(2026, 12, 1).atTime(8, 0).atZone(VIETNAM).toInstant();
		long f1 = TestReports.insertFlight(jdbc, "QE101", "QE", "QEE", "QFF", dep, "SCHEDULED");
		long f2 = TestReports.insertFlight(jdbc, "QF201", "QF", "QFF", "QEE", dep, "SCHEDULED");
		long bookingId = TestReports.insertBooking(jdbc, "BKOTA1", 1_920_000);
		long seg1 = TestReports.insertSegment(jdbc, bookingId, f1, "ACTIVE");
		long seg2 = TestReports.insertSegment(jdbc, bookingId, f2, "ACTIVE");
		long j1 = jdbc.sql("SELECT journey_id FROM booking_segments WHERE id = ?").param(seg1).query(Long.class).single();
		long j2 = jdbc.sql("SELECT journey_id FROM booking_segments WHERE id = ?").param(seg2).query(Long.class).single();

		Instant month1Time = LocalDate.of(2026, 10, 15).atTime(10, 0).atZone(VIETNAM).toInstant();
		Instant month2Time = LocalDate.of(2026, 11, 5).atTime(14, 0).atZone(VIETNAM).toInstant();

		// Tháng 10: xuất vé QE (agency voucher 80k) và QF (airline voucher 100k)
		jdbc.sql("""
				INSERT INTO financial_entries (
				    booking_id, journey_id, airline_code, entry_type, occurred_at,
				    customer_net_amount, fare_amount, baggage_amount, service_fee_amount,
				    agency_discount_amount, airline_discount_amount, fee_retained_amount,
				    commission_amount, agency_net_revenue, airline_net_payable
				) VALUES
				    (?, ?, 'QE', 'ISSUANCE', ?, 1170000, 1000000, 200000, 50000, 80000, 0, 0, 50000, 20000, 1150000),
				    (?, ?, 'QF', 'ISSUANCE', ?,  750000,  800000,      0, 50000,     0, 100000, 0, 28000, 78000,  672000)
				""")
			.params(bookingId, j1, month1Time.atOffset(java.time.ZoneOffset.UTC),
					bookingId, j2, month1Time.atOffset(java.time.ZoneOffset.UTC))
			.update();

		// Tháng 11: hoàn vé do khách trên QE (refund=820k, agency=+30k, airline=-850k)
		jdbc.sql("""
				INSERT INTO financial_entries (
				    booking_id, journey_id, airline_code, entry_type, occurred_at,
				    customer_net_amount, fare_amount, baggage_amount, service_fee_amount,
				    agency_discount_amount, airline_discount_amount, fee_retained_amount,
				    commission_amount, agency_net_revenue, airline_net_payable
				) VALUES
				    (?, ?, 'QE', 'REFUND_CUSTOMER', ?, -820000, -1000000, -200000, 0, -80000, 0, 300000, -50000, 30000, -850000)
				""")
			.params(bookingId, j1, month2Time.atOffset(java.time.ZoneOffset.UTC))
			.update();

		// Kiểm tra Tháng 10
		LocalDate m1From = LocalDate.of(2026, 10, 1);
		LocalDate m1To = LocalDate.of(2026, 10, 31);
		AgencyRevenueReport m1Agency = reportService.getAgencyRevenue(m1From, m1To, CashFlowGroupBy.MONTH);
		AirlineSettlementReport m1Airlines = reportService.getAirlineSettlement(m1From, m1To);

		assertThat(m1Agency.totalSettledGmv()).isEqualTo(1_920_000);
		assertThat(m1Agency.totalCommission()).isEqualTo(78_000);
		assertThat(m1Agency.totalServiceFee()).isEqualTo(100_000);
		assertThat(m1Agency.totalAgencyVoucherCost()).isEqualTo(80_000);
		assertThat(m1Agency.totalAgencyNetRevenue()).isEqualTo(98_000);
		assertThat(m1Agency.totalAirlinePayable()).isEqualTo(1_822_000);
		assertThat(m1Agency.totalAgencyNetRevenue() + m1Agency.totalAirlinePayable())
			.isEqualTo(m1Agency.totalSettledGmv());
		assertThat(m1Airlines.totalNetPayable()).isEqualTo(m1Agency.totalAirlinePayable());

		// Kiểm tra Tháng 11 (bút toán đảo ngược)
		LocalDate m2From = LocalDate.of(2026, 11, 1);
		LocalDate m2To = LocalDate.of(2026, 11, 30);
		AgencyRevenueReport m2Agency = reportService.getAgencyRevenue(m2From, m2To, CashFlowGroupBy.MONTH);
		AirlineSettlementReport m2Airlines = reportService.getAirlineSettlement(m2From, m2To);

		assertThat(m2Agency.totalSettledGmv()).isEqualTo(-820_000);
		assertThat(m2Agency.totalAgencyNetRevenue()).isEqualTo(30_000);
		assertThat(m2Agency.totalAirlinePayable()).isEqualTo(-850_000);
		assertThat(m2Agency.totalAgencyNetRevenue() + m2Agency.totalAirlinePayable())
			.isEqualTo(m2Agency.totalSettledGmv());
		assertThat(m2Airlines.totalNetPayable()).isEqualTo(m2Agency.totalAirlinePayable());
	}

	@Test
	void invalidPaymentDoesNotPolluteAgencyRevenue() {
		LocalDate day = LocalDate.of(2026, 9, 15);
		Instant at = day.atTime(12, 0).atZone(VIETNAM).toInstant();
		TestReports.insertPayment(jdbc, "CHARGE", "SUCCESS", 1_500_000, at);
		TestReports.insertPayment(jdbc, "REFUND", "SUCCESS", 1_500_000, at.plusSeconds(60));

		CashFlowReport cashFlow = reportService.getCashFlow(day, day, CashFlowGroupBy.DAY);
		assertThat(cashFlow.totalCharged()).isEqualTo(1_500_000);
		assertThat(cashFlow.totalRefunded()).isEqualTo(1_500_000);

		AgencyRevenueReport agency = reportService.getAgencyRevenue(day, day, CashFlowGroupBy.DAY);
		AirlineSettlementReport settlement = reportService.getAirlineSettlement(day, day);
		assertThat(agency.items()).isEmpty();
		assertThat(agency.totalSettledGmv()).isZero();
		assertThat(settlement.items()).isEmpty();
		assertThat(settlement.totalNetPayable()).isZero();
	}

	/** Fix #3: Hoa hồng bình quân trên báo cáo Đối soát hãng bay tính theo từng chiều phân biệt, không bị nhân trọng số theo số bút toán. */
	@Test
	void airlineSettlementAvgCommissionRateWeightsEachDistinctJourneyOnce() {
		TestReports.insertAirline(jdbc, "QG", "Hãng G");
		TestReports.insertAirport(jdbc, "QGG", "Sân bay GG", "Hà Nội");
		TestReports.insertAirport(jdbc, "QHH", "Sân bay HH", "Cần Thơ");
		Instant dep = LocalDate.of(2026, 12, 10).atTime(8, 0).atZone(VIETNAM).toInstant();
		long f1 = TestReports.insertFlight(jdbc, "QG101", "QG", "QGG", "QHH", dep, "SCHEDULED");
		long f2 = TestReports.insertFlight(jdbc, "QG102", "QG", "QHH", "QGG", dep.plusSeconds(14400), "SCHEDULED");
		long bookingId = TestReports.insertBooking(jdbc, "BKAVG1", 2_000_000);
		long seg1 = TestReports.insertSegment(jdbc, bookingId, f1, "ACTIVE");
		long seg2 = TestReports.insertSegment(jdbc, bookingId, f2, "ACTIVE");
		long j1 = jdbc.sql("SELECT journey_id FROM booking_segments WHERE id = ?").param(seg1).query(Long.class).single();
		long j2 = jdbc.sql("SELECT journey_id FROM booking_segments WHERE id = ?").param(seg2).query(Long.class).single();

		// Chiều 1: hoa hồng 4.00% (có cả ISSUANCE và REFUND_CUSTOMER → 2 dòng trong financial_entries)
		// Chiều 2: hoa hồng 8.00% (chỉ có ISSUANCE → 1 dòng)
		// Trung bình đúng theo chiều phân biệt phải là (4.00 + 8.00) / 2 = 6.00%, KHÔNG phải (4 + 4 + 8) / 3 = 5.33%
		jdbc.sql("UPDATE booking_journeys SET commission_rate = 4.00 WHERE id = ?").param(j1).update();
		jdbc.sql("UPDATE booking_journeys SET commission_rate = 8.00 WHERE id = ?").param(j2).update();

		Instant t1 = LocalDate.of(2026, 10, 20).atTime(9, 0).atZone(VIETNAM).toInstant();
		Instant t2 = LocalDate.of(2026, 10, 21).atTime(9, 0).atZone(VIETNAM).toInstant();
		jdbc.sql("""
				INSERT INTO financial_entries (
				    booking_id, journey_id, airline_code, entry_type, occurred_at,
				    customer_net_amount, fare_amount, baggage_amount, service_fee_amount,
				    agency_discount_amount, airline_discount_amount, fee_retained_amount,
				    commission_amount, agency_net_revenue, airline_net_payable
				) VALUES
				    (?, ?, 'QG', 'ISSUANCE',        ?, 1050000, 1000000, 0, 50000, 0, 0, 0,  40000,  90000,  960000),
				    (?, ?, 'QG', 'REFUND_CUSTOMER', ?, -700000, -1000000, 0,    0, 0, 0, 300000, -40000, -40000, -660000),
				    (?, ?, 'QG', 'ISSUANCE',        ?, 1050000, 1000000, 0, 50000, 0, 0, 0,  80000, 130000,  920000)
				""")
			.params(bookingId, j1, t1.atOffset(java.time.ZoneOffset.UTC),
					bookingId, j1, t2.atOffset(java.time.ZoneOffset.UTC),
					bookingId, j2, t1.atOffset(java.time.ZoneOffset.UTC))
			.update();

		AirlineSettlementReport report = reportService.getAirlineSettlement(LocalDate.of(2026, 10, 1),
				LocalDate.of(2026, 10, 31));
		AirlineSettlementItem qg = report.items().stream().filter(i -> i.airlineCode().equals("QG")).findFirst()
			.orElseThrow();
		assertThat(qg.journeyCount()).isEqualTo(2);
		assertThat(qg.avgCommissionRate()).isEqualByComparingTo("6.00");
	}

}
