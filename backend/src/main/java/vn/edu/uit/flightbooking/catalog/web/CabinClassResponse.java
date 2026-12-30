package vn.edu.uit.flightbooking.catalog.web;

import java.math.BigDecimal;

import vn.edu.uit.flightbooking.catalog.domain.CabinClassEntity;

/** Hạng ghế trả về cho API công khai và quản trị. */
record CabinClassResponse(String code, String name, String description, BigDecimal priceMultiplier, int displayOrder,
		boolean active) {

	static CabinClassResponse of(CabinClassEntity c) {
		return new CabinClassResponse(c.getCode(), c.getName(), c.getDescription(), c.getPriceMultiplier(),
				c.getDisplayOrder(), c.isActive());
	}

}
