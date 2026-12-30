package vn.edu.uit.flightbooking.catalog.domain;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Các trường Admin nhập cho một gói giá (FR-82, spec §3.10), dùng làm body của cả POST lẫn PUT. Kiểu bọc
 * (Integer, Boolean...) để thiếu trường thì báo lỗi thay vì ngầm hiểu là 0 hoặc false.
 */
public record FareFamilyFields(
		@NotBlank @Pattern(regexp = "[A-Z0-9_]{2,30}", message = "Mã hạng ghế gồm 2–30 ký tự chữ in hoa, số hoặc dấu gạch dưới") String cabinClass,
		@NotBlank @Size(max = 50) String name, @NotNull @Min(0) Integer carryOnKg,
		@NotNull @Min(0) Integer checkedBaggageKg, @NotNull Boolean refundable, @NotNull @Min(0) Long refundFee,
		@NotNull Boolean changeable, @NotNull @Min(0) Long changeFee,
		@DecimalMin(value = "0.01", message = "Hệ số giá phải lớn hơn 0") @DecimalMax(value = "10.00", message = "Hệ số giá tối đa 10.00") @Digits(integer = 2, fraction = 2, message = "Hệ số giá tối đa 2 chữ số thập phân") BigDecimal priceMultiplier,
		@Size(max = 500) String benefits, @NotNull Boolean active) {

	public FareFamilyFields {
		priceMultiplier = priceMultiplier == null ? BigDecimal.ONE : priceMultiplier;
	}

}
