package vn.edu.uit.flightbooking.catalog.web;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.edu.uit.flightbooking.catalog.domain.CabinClassService;
import vn.edu.uit.flightbooking.common.PermissionCode;
import vn.edu.uit.flightbooking.common.RequirePermission;

/** Màn hình quản lý Hạng ghế & hệ số giá (spec §3.9). */
@RestController
@RequestMapping("/api/admin/cabin-classes")
@RequirePermission(PermissionCode.CABIN_CLASS_MANAGE)
class AdminCabinClassController {

	record CreateCabinClassRequest(
			@NotNull @Pattern(regexp = "[A-Z0-9_]{2,30}", message = "Mã hạng ghế gồm 2–30 ký tự chữ in hoa, số hoặc dấu gạch dưới") String code,
			@NotBlank @Size(max = 100) String name, @Size(max = 255) String description,
			@NotNull @DecimalMin(value = "0.01", message = "Hệ số giá phải lớn hơn 0") @DecimalMax(value = "20.00", message = "Hệ số giá tối đa 20.00") @Digits(integer = 2, fraction = 2, message = "Hệ số giá tối đa 2 chữ số thập phân") BigDecimal priceMultiplier,
			@NotNull @Min(0) Integer displayOrder, @NotNull Boolean active) {
	}

	record UpdateCabinClassRequest(@NotBlank @Size(max = 100) String name, @Size(max = 255) String description,
			@NotNull @DecimalMin(value = "0.01", message = "Hệ số giá phải lớn hơn 0") @DecimalMax(value = "20.00", message = "Hệ số giá tối đa 20.00") @Digits(integer = 2, fraction = 2, message = "Hệ số giá tối đa 2 chữ số thập phân") BigDecimal priceMultiplier,
			@NotNull @Min(0) Integer displayOrder, @NotNull Boolean active) {
	}

	private final CabinClassService cabinClasses;

	AdminCabinClassController(CabinClassService cabinClasses) {
		this.cabinClasses = cabinClasses;
	}

	@GetMapping
	@RequirePermission({ PermissionCode.CABIN_CLASS_MANAGE, PermissionCode.FARE_FAMILY_MANAGE,
			PermissionCode.AIRLINE_MANAGE, PermissionCode.FLIGHT_MANAGE })
	List<CabinClassResponse> list() {
		return cabinClasses.list().stream().map(CabinClassResponse::of).toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	CabinClassResponse create(@Valid @RequestBody CreateCabinClassRequest body) {
		return CabinClassResponse.of(cabinClasses.create(body.code(), body.name(), body.description(),
				body.priceMultiplier(), body.displayOrder(), body.active()));
	}

	@PutMapping("/{code}")
	CabinClassResponse update(@PathVariable String code, @Valid @RequestBody UpdateCabinClassRequest body) {
		return CabinClassResponse.of(cabinClasses.update(code, body.name(), body.description(),
				body.priceMultiplier(), body.displayOrder(), body.active()));
	}

	@DeleteMapping("/{code}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable String code) {
		cabinClasses.delete(code);
	}

}
