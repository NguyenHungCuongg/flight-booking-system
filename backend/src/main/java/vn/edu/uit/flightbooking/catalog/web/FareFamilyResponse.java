package vn.edu.uit.flightbooking.catalog.web;

import java.math.BigDecimal;
import java.util.Map;

import vn.edu.uit.flightbooking.catalog.domain.FareFamily;

/** Gói giá trả về cho màn hình quản trị và cho khách (điều kiện hành lý, hoàn, đổi, hệ số, quyền lợi). */
record FareFamilyResponse(long id, String airlineCode, String cabinClass, String cabinClassName, String name,
		int carryOnKg, int checkedBaggageKg, boolean refundable, long refundFee, boolean changeable, long changeFee,
		BigDecimal priceMultiplier, String benefits, boolean active) {

	static FareFamilyResponse of(FareFamily f, Map<String, String> cabinNames) {
		return new FareFamilyResponse(f.getId(), f.getAirlineCode(), f.getCabinClass(),
				cabinNames.getOrDefault(f.getCabinClass(), f.getCabinClass()), f.getName(), f.getCarryOnKg(),
				f.getCheckedBaggageKg(), f.isRefundable(), f.getRefundFee(), f.isChangeable(), f.getChangeFee(),
				f.getPriceMultiplier(), f.getBenefits(), f.isActive());
	}

}
