package vn.edu.uit.flightbooking.booking.web;

import java.time.OffsetDateTime;
import java.util.List;

import vn.edu.uit.flightbooking.booking.domain.BookingService;
import vn.edu.uit.flightbooking.booking.domain.BookingStatus;

/** Phản hồi 201 của POST /bookings: phần bảng giá giống hệt POST /bookings/quote (spec §3.1–3.2). */
public record BookingCreatedResponse(String code, BookingStatus status, OffsetDateTime holdExpiresAt,
		List<QuoteResponse.JourneyTotals> journeys, long fareTotal, long baggageTotal, long serviceFeeTotal,
		long discountTotal, String voucherFundedBy, String voucherAirlineCode, long totalAmount) {

	static BookingCreatedResponse of(BookingService.Created created) {
		QuoteResponse totals = QuoteResponse.of(created.quote());
		return new BookingCreatedResponse(created.code(), created.status(), created.holdExpiresAt(), totals.journeys(),
				totals.fareTotal(), totals.baggageTotal(), totals.serviceFeeTotal(), totals.discountTotal(),
				totals.voucherFundedBy(), totals.voucherAirlineCode(), totals.totalAmount());
	}

}
