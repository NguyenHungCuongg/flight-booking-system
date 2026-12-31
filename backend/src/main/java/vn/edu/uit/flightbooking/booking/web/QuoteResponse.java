package vn.edu.uit.flightbooking.booking.web;

import java.util.List;

import vn.edu.uit.flightbooking.booking.domain.Direction;
import vn.edu.uit.flightbooking.booking.domain.Quote;

/**
 * Phản hồi của POST /bookings/quote (FR-20, spec §3.1–3.2): minh bạch giá vé, hành lý, phí dịch vụ đại lý và giảm giá
 * kèm nguồn tài trợ voucher.
 */
public record QuoteResponse(List<JourneyTotals> journeys, long fareTotal, long baggageTotal, long serviceFeeTotal,
		long discountTotal, String voucherFundedBy, String voucherAirlineCode, long totalAmount) {

	public record JourneyTotals(Direction direction, long fareTotal, long baggageTotal, long serviceFeeTotal,
			long agencyDiscount, long airlineDiscount, long discount, List<Quote.PassengerFare> passengerFares) {
	}

	static QuoteResponse of(Quote quote) {
		return new QuoteResponse(quote.journeys()
			.stream()
			.map(j -> new JourneyTotals(j.direction(), j.fareTotal(), j.baggageTotal(), j.serviceFeeTotal(),
					j.agencyDiscount(), j.airlineDiscount(), j.discount(), j.passengerFares()))
			.toList(), quote.fareTotal(), quote.baggageTotal(), quote.serviceFeeTotal(), quote.discountTotal(),
				quote.voucherFundedBy(), quote.voucherAirlineCode(), quote.totalAmount());
	}

}
