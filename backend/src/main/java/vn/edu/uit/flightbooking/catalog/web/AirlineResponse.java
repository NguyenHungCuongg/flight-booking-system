package vn.edu.uit.flightbooking.catalog.web;

import java.math.BigDecimal;

import vn.edu.uit.flightbooking.catalog.domain.Airline;

/** Hãng bay trả về cho màn hình quản trị A-02 (kèm tỷ lệ hoa hồng đại lý). */
record AirlineResponse(String code, String name, String ticketPrefix, BigDecimal commissionRate, boolean active) {

	static AirlineResponse of(Airline airline) {
		return new AirlineResponse(airline.getCode(), airline.getName(), airline.getTicketPrefix(),
				airline.getCommissionRate(), airline.isActive());
	}

}
