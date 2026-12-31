package vn.edu.uit.flightbooking.booking.domain;

import java.time.LocalDate;
import java.time.Period;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import vn.edu.uit.flightbooking.booking.domain.BookingRequest.PassengerRequest;
import vn.edu.uit.flightbooking.common.ErrorCode;

/**
 * BR-10, BR-11, BR-13 (cập nhật định danh hành khách theo spec §3.12). Định dạng tên và số giấy tờ cơ bản do Bean
 * Validation ở {@link BookingRequest} kiểm tra; quy tắc theo loại khách/loại hành trình và trùng lặp trong cùng đặt chỗ
 * nằm tại đây và báo PASSENGER_RULES_VIOLATED kèm {@code errors}.
 */
final class PassengerRules {

	static final String DETAIL = "Thông tin hành khách chưa hợp lệ";

	private static final Pattern CCCD_PATTERN = Pattern.compile("^[0-9]{12}$");

	private static final Pattern ALNUM_ID_PATTERN = Pattern.compile("^[A-Z0-9]{6,20}$");

	private PassengerRules() {
	}

	/** BR-11. Chạy trước khi kiểm tra hành trình, vì số ghế cần kiểm tra (BR-06) phụ thuộc số khách. */
	static void checkCounts(List<PassengerRequest> passengers, int maxSeated) {
		long adults = count(passengers, PassengerType.ADULT);
		long infants = count(passengers, PassengerType.INFANT);
		long seated = passengers.size() - infants;
		FieldErrors errors = new FieldErrors();
		if (adults == 0) {
			errors.add("passengers", "Cần ít nhất 1 người lớn");
		}
		if (infants > adults) {
			errors.add("passengers", "Số em bé không được nhiều hơn số người lớn");
		}
		if (seated > maxSeated) {
			errors.add("passengers", "Tối đa %d khách chiếm ghế (người lớn và trẻ em)".formatted(maxSeated));
		}
		errors.throwIfAny(ErrorCode.PASSENGER_RULES_VIOLATED, DETAIL);
	}

	/**
	 * BR-10 tại {@code firstDeparture} (ngày cất cánh chặng đầu chiều đi, giờ địa phương) và BR-13 (spec §3.12):
	 * mọi hành khách bắt buộc có cặp {@code (idType, idNumber)} hợp lệ theo loại khách & hành trình, không trùng nhau
	 * trong cùng booking; hành trình quốc tế bắt buộc {@code PASSPORT} + quốc tịch + hạn >= chặng cuối + 6 tháng.
	 */
	static void checkDetails(List<PassengerRequest> passengers, LocalDate firstDeparture, LocalDate lastDeparture,
			boolean international, FieldErrors errors) {
		Set<String> identities = new HashSet<>();
		for (int i = 0; i < passengers.size(); i++) {
			PassengerRequest p = passengers.get(i);
			String field = "passengers[%d].".formatted(i);
			if (p.dateOfBirth().isAfter(firstDeparture)) {
				errors.add(field + "dateOfBirth", "Ngày sinh không được sau ngày bay");
			}
			else if (typeAt(p.dateOfBirth(), firstDeparture) != p.type()) {
				errors.add(field + "dateOfBirth", "Theo ngày sinh, hành khách là %s tại ngày bay"
					.formatted(typeAt(p.dateOfBirth(), firstDeparture).label()));
			}

			DocumentType idType = p.idType();
			String idNumber = p.idNumber();
			if (idType == null) {
				errors.add(field + "idType", "Cần chọn loại giấy tờ định danh");
			}
			else if (international && idType != DocumentType.PASSPORT) {
				errors.add(field + "idType", "Hành trình quốc tế bắt buộc dùng hộ chiếu");
			}
			else if (!international && p.type() == PassengerType.ADULT && idType == DocumentType.BIRTH_CERT) {
				errors.add(field + "idType", "Người lớn chỉ được dùng CCCD hoặc hộ chiếu");
			}

			if (idNumber == null) {
				errors.add(field + "idNumber", "Cần khai số giấy tờ định danh");
			}
			else if (idType == DocumentType.CCCD && !international) {
				if (!CCCD_PATTERN.matcher(idNumber).matches()) {
					errors.add(field + "idNumber", "Số CCCD phải gồm đúng 12 chữ số");
				}
			}
			else if (!ALNUM_ID_PATTERN.matcher(idNumber).matches()) {
				errors.add(field + "idNumber", "Số giấy tờ gồm 6–20 chữ in hoa hoặc chữ số");
			}

			if (idType != null && idNumber != null && !identities.add(idType.name() + ":" + idNumber)) {
				errors.add(field + "idNumber", "Giấy tờ định danh bị trùng với hành khách khác trong cùng đặt chỗ");
			}

			if (international) {
				if (p.nationality() == null) {
					errors.add(field + "nationality", "Hành trình quốc tế cần khai quốc tịch");
				}
				if (p.passportExpiry() == null) {
					errors.add(field + "passportExpiry", "Hành trình quốc tế cần khai ngày hết hạn hộ chiếu");
				}
				else if (p.passportExpiry().isBefore(lastDeparture.plusMonths(6))) {
					errors.add(field + "passportExpiry",
							"Hộ chiếu phải còn hạn ít nhất 6 tháng tính từ ngày bay của chặng cuối");
				}
			}
		}
	}

	/** BR-10: loại khách theo tuổi tròn năm tại {@code day}. */
	static PassengerType typeAt(LocalDate dateOfBirth, LocalDate day) {
		int age = Period.between(dateOfBirth, day).getYears();
		if (age >= 12) {
			return PassengerType.ADULT;
		}
		return age >= 2 ? PassengerType.CHILD : PassengerType.INFANT;
	}

	private static long count(List<PassengerRequest> passengers, PassengerType type) {
		return passengers.stream().filter(p -> p.type() == type).count();
	}

}
