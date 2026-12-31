package vn.edu.uit.flightbooking.booking.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sổ hạch toán bất biến {@code financial_entries} (spec §3.3). Ghi đồng bộ trong transaction của xuất vé, hoàn tất đổi
 * chuyến và hoàn tất hoàn vé (chỉ INSERT, không sửa/xóa dòng cũ). Mọi dòng thỏa ràng buộc
 * {@code agency_net_revenue + airline_net_payable = customer_net_amount}.
 */
@Service
public class FinancialLedger {

	private record JourneyIssuance(long journeyId, String airlineCode, BigDecimal commissionRate, long serviceFee,
			long agencyDiscount, long airlineDiscount, long fare, long baggage) {
	}

	private record JourneySnapshot(String airlineCode, long serviceFee, long agencyDiscount, long airlineDiscount,
			long baggage) {
	}

	private record RescheduleJourney(String airlineCode, BigDecimal commissionRate) {
	}

	private record PriorTotals(long commission, long serviceFee, long agencyDiscount, long airlineDiscount,
			long agencyNet) {
	}

	private static final String INSERT_ENTRY = """
			INSERT INTO financial_entries (
			    booking_id, journey_id, airline_code, entry_type, occurred_at,
			    customer_net_amount, fare_amount, baggage_amount, service_fee_amount,
			    agency_discount_amount, airline_discount_amount, fee_retained_amount,
			    commission_amount, agency_net_revenue, airline_net_payable
			) VALUES (
			    :bookingId, :journeyId, :airlineCode, :entryType, :occurredAt,
			    :customerNet, :fare, :baggage, :serviceFee,
			    :agencyDiscount, :airlineDiscount, :feeRetained,
			    :commission, :agencyNet, :airlineNet
			)
			""";

	private final JdbcClient jdbc;

	FinancialLedger(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Hoa hồng đại lý làm tròn half-up theo spec §2 & §3.3. */
	static long commission(long baseAmount, BigDecimal commissionRate) {
		if (baseAmount <= 0 || commissionRate.signum() <= 0) {
			return 0L;
		}
		return BigDecimal.valueOf(baseAmount)
			.multiply(commissionRate)
			.divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
			.longValueExact();
	}

	/** Ghi bút toán {@code ISSUANCE} cho từng chiều của booking vừa xuất vé (spec §3.3 mục 1). */
	@Transactional(propagation = Propagation.MANDATORY)
	public void recordIssuance(long bookingId, Instant occurredAt) {
		List<JourneyIssuance> journeys = jdbc.sql("""
				SELECT j.id AS journey_id, j.airline_code, j.commission_rate, j.service_fee_total,
				       j.agency_discount_amount, j.airline_discount_amount,
				       COALESCE((SELECT SUM(t.fare_amount) FROM tickets t JOIN booking_segments s ON s.id = t.segment_id
				                 WHERE s.journey_id = j.id AND s.status = 'ACTIVE'), 0) AS fare,
				       COALESCE((SELECT SUM(bb.price) FROM booking_baggage bb WHERE bb.journey_id = j.id), 0) AS baggage
				FROM booking_journeys j
				WHERE j.booking_id = :bookingId
				ORDER BY j.id
				""")
			.param("bookingId", bookingId)
			.query((rs, n) -> new JourneyIssuance(rs.getLong("journey_id"), rs.getString("airline_code"),
					rs.getBigDecimal("commission_rate"), rs.getLong("service_fee_total"),
					rs.getLong("agency_discount_amount"), rs.getLong("airline_discount_amount"), rs.getLong("fare"),
					rs.getLong("baggage")))
			.list();

		OffsetDateTime at = occurredAt.atOffset(ZoneOffset.UTC);
		for (JourneyIssuance j : journeys) {
			long paid = j.fare() + j.baggage() + j.serviceFee() - j.agencyDiscount() - j.airlineDiscount();
			long netAirlineFare = Math.max(0L, j.fare() - j.airlineDiscount());
			long comm = commission(netAirlineFare, j.commissionRate());
			long agencyNet = comm + j.serviceFee() - j.agencyDiscount();
			long airlineNet = j.fare() + j.baggage() - j.airlineDiscount() - comm;
			insert(bookingId, j.journeyId(), j.airlineCode(), "ISSUANCE", at, paid, j.fare(), j.baggage(),
					j.serviceFee(), j.agencyDiscount(), j.airlineDiscount(), 0L, comm, agencyNet, airlineNet);
		}
	}

	private boolean hasIssuance(long journeyId) {
		return jdbc.sql("SELECT EXISTS (SELECT 1 FROM financial_entries WHERE journey_id = ? AND entry_type = 'ISSUANCE')")
			.param(journeyId)
			.query(Boolean.class)
			.single();
	}

	/** Ghi bút toán {@code RESCHEDULE} khi đổi chuyến hoàn tất (spec §3.3 mục 2). Bỏ qua nếu chưa có {@code ISSUANCE}. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void recordReschedule(long bookingId, long journeyId, long oldFareTotal, long newFareTotal,
			long changeFeeTotal, long amountDue, Instant occurredAt) {
		if (!hasIssuance(journeyId)) {
			return;
		}
		RescheduleJourney j = jdbc.sql("SELECT airline_code, commission_rate FROM booking_journeys WHERE id = ?")
			.param(journeyId)
			.query((rs, n) -> new RescheduleJourney(rs.getString("airline_code"), rs.getBigDecimal("commission_rate")))
			.single();

		long fareDiffUp = Math.max(0L, newFareTotal - oldFareTotal);
		long extraComm = commission(fareDiffUp, j.commissionRate());
		long agencyNet = extraComm;
		long airlineNet = amountDue - extraComm;
		insert(bookingId, journeyId, j.airlineCode(), "RESCHEDULE", occurredAt.atOffset(ZoneOffset.UTC), amountDue,
				fareDiffUp, 0L, 0L, 0L, 0L, changeFeeTotal, extraComm, agencyNet, airlineNet);
	}

	/**
	 * Ghi bút toán đảo ngược {@code REFUND_CUSTOMER} hoặc {@code REFUND_CANCELLED} khi hoàn vé hoàn tất (spec §3.3 mục
	 * 3 & 4). Bỏ qua nếu chiều chưa từng có bút toán {@code ISSUANCE}.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void recordRefund(long bookingId, long journeyId, String source, long activeFareTotal, long baseAmount,
			long feeAmount, long refundAmount, Instant occurredAt) {
		if (!hasIssuance(journeyId)) {
			return;
		}
		JourneySnapshot j = jdbc.sql("""
				SELECT j.airline_code, j.service_fee_total, j.agency_discount_amount, j.airline_discount_amount,
				       COALESCE((SELECT SUM(bb.price) FROM booking_baggage bb WHERE bb.journey_id = j.id), 0) AS baggage
				FROM booking_journeys j
				WHERE j.id = :journeyId
				""")
			.param("journeyId", journeyId)
			.query((rs, n) -> new JourneySnapshot(rs.getString("airline_code"), rs.getLong("service_fee_total"),
					rs.getLong("agency_discount_amount"), rs.getLong("airline_discount_amount"), rs.getLong("baggage")))
			.single();

		PriorTotals prior = jdbc.sql("""
				SELECT COALESCE(SUM(commission_amount), 0) AS commission,
				       COALESCE(SUM(service_fee_amount), 0) AS service_fee,
				       COALESCE(SUM(agency_discount_amount), 0) AS agency_discount,
				       COALESCE(SUM(airline_discount_amount), 0) AS airline_discount,
				       COALESCE(SUM(agency_net_revenue), 0) AS agency_net
				FROM financial_entries
				WHERE journey_id = :journeyId
				""")
			.param("journeyId", journeyId)
			.query((rs, n) -> new PriorTotals(rs.getLong("commission"), rs.getLong("service_fee"),
					rs.getLong("agency_discount"), rs.getLong("airline_discount"), rs.getLong("agency_net")))
			.single();

		OffsetDateTime at = occurredAt.atOffset(ZoneOffset.UTC);
		long customerNet = -refundAmount;
		long commDelta = -prior.commission();
		long agencyDiscountDelta = -prior.agencyDiscount();
		long airlineDiscountDelta = -prior.airlineDiscount();
		long baggageDelta = -j.baggage();

		if ("CUSTOMER".equals(source)) {
			long currentPaid = Math.max(0L,
					activeFareTotal + j.baggage() + j.serviceFee() - j.agencyDiscount() - j.airlineDiscount());
			long retainedServiceFee = Math.max(0L, currentPaid - baseAmount);
			long retainedRefundFee = baseAmount - refundAmount;
			long serviceFeeDelta = retainedServiceFee - prior.serviceFee();
			long agencyNet = retainedServiceFee - prior.agencyNet();
			long airlineNet = customerNet - agencyNet;
			long fareDelta = airlineNet - baggageDelta + airlineDiscountDelta - retainedRefundFee + commDelta;
			insert(bookingId, journeyId, j.airlineCode(), "REFUND_CUSTOMER", at, customerNet, fareDelta, baggageDelta,
					serviceFeeDelta, agencyDiscountDelta, airlineDiscountDelta, retainedRefundFee, commDelta, agencyNet,
					airlineNet);
		}
		else if ("FLIGHT_CANCELLED".equals(source)) {
			long serviceFeeDelta = -prior.serviceFee();
			long agencyNet = -prior.agencyNet();
			long airlineNet = customerNet - agencyNet;
			long fareDelta = airlineNet - baggageDelta + airlineDiscountDelta + commDelta;
			insert(bookingId, journeyId, j.airlineCode(), "REFUND_CANCELLED", at, customerNet, fareDelta, baggageDelta,
					serviceFeeDelta, agencyDiscountDelta, airlineDiscountDelta, 0L, commDelta, agencyNet, airlineNet);
		}
	}

	private void insert(long bookingId, long journeyId, String airlineCode, String entryType, OffsetDateTime occurredAt,
			long customerNet, long fare, long baggage, long serviceFee, long agencyDiscount, long airlineDiscount,
			long feeRetained, long commission, long agencyNet, long airlineNet) {
		jdbc.sql(INSERT_ENTRY)
			.param("bookingId", bookingId)
			.param("journeyId", journeyId)
			.param("airlineCode", airlineCode)
			.param("entryType", entryType)
			.param("occurredAt", occurredAt)
			.param("customerNet", customerNet)
			.param("fare", fare)
			.param("baggage", baggage)
			.param("serviceFee", serviceFee)
			.param("agencyDiscount", agencyDiscount)
			.param("airlineDiscount", airlineDiscount)
			.param("feeRetained", feeRetained)
			.param("commission", commission)
			.param("agencyNet", agencyNet)
			.param("airlineNet", airlineNet)
			.update();
	}

}
