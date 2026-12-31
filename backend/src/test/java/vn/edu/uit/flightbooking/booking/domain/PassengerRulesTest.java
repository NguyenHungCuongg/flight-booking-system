package vn.edu.uit.flightbooking.booking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static vn.edu.uit.flightbooking.booking.domain.PassengerType.ADULT;
import static vn.edu.uit.flightbooking.booking.domain.PassengerType.CHILD;
import static vn.edu.uit.flightbooking.booking.domain.PassengerType.INFANT;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import vn.edu.uit.flightbooking.booking.domain.BookingRequest.PassengerRequest;
import vn.edu.uit.flightbooking.common.BusinessException;
import vn.edu.uit.flightbooking.common.ErrorCode;

/** BR-10, BR-11, BR-13 (định danh CCCD/Hộ chiếu/Giấy khai sinh): logic thuần, không cần Spring. */
class PassengerRulesTest {

	static final LocalDate FLIGHT = LocalDate.of(2026, 12, 1);

	static final LocalDate ADULT_BORN = LocalDate.of(1990, 5, 20);

	static final LocalDate CHILD_BORN = LocalDate.of(2020, 1, 1);

	static final LocalDate INFANT_BORN = LocalDate.of(2026, 1, 1);

	static PassengerRequest domestic(PassengerType type, LocalDate dateOfBirth, DocumentType idType, String idNumber) {
		return new PassengerRequest(type, "NGUYEN", "VAN AN", Gender.MALE, dateOfBirth, idType, idNumber, null, null);
	}

	static PassengerRequest withPassport(PassengerType type, LocalDate dateOfBirth, String number, LocalDate expiry) {
		return new PassengerRequest(type, "NGUYEN", "VAN AN", Gender.MALE, dateOfBirth, DocumentType.PASSPORT, number,
				"VN", expiry);
	}

	/** Gọi {@link PassengerRules#checkDetails} rồi ném lỗi như báo giá làm khi chỉ có lỗi hành khách. */
	static void details(List<PassengerRequest> passengers, LocalDate first, LocalDate last, boolean international) {
		FieldErrors errors = new FieldErrors();
		PassengerRules.checkDetails(passengers, first, last, international, errors);
		errors.throwIfAny(ErrorCode.PASSENGER_RULES_VIOLATED, PassengerRules.DETAIL);
	}

	/** Các trường trong {@code errors} của PASSENGER_RULES_VIOLATED; test hỏng nếu không có lỗi hoặc sai mã. */
	@SuppressWarnings("unchecked")
	static List<String> fieldsOf(ThrowingCallable call) {
		Throwable thrown = catchThrowable(call);
		assertThat(thrown).isInstanceOf(BusinessException.class);
		BusinessException e = (BusinessException) thrown;
		assertThat(e.code()).isEqualTo(ErrorCode.PASSENGER_RULES_VIOLATED);
		return ((List<Map<String, String>>) e.properties().get("errors")).stream().map(m -> m.get("field")).toList();
	}

	/** Tuổi tròn năm: đúng sinh nhật thứ 12 là người lớn, thứ 2 là trẻ em; sinh đúng ngày bay là em bé. */
	@Test
	void ageIsCountedInWholeYearsOnFlightDate() {
		assertThat(PassengerRules.typeAt(LocalDate.of(2014, 12, 1), FLIGHT)).isEqualTo(ADULT);
		assertThat(PassengerRules.typeAt(LocalDate.of(2014, 12, 2), FLIGHT)).isEqualTo(CHILD);
		assertThat(PassengerRules.typeAt(LocalDate.of(2024, 12, 1), FLIGHT)).isEqualTo(CHILD);
		assertThat(PassengerRules.typeAt(LocalDate.of(2024, 12, 2), FLIGHT)).isEqualTo(INFANT);
		assertThat(PassengerRules.typeAt(FLIGHT, FLIGHT)).isEqualTo(INFANT);
	}

	/** BR-10: loại khách khớp tuổi, ngày sinh không sau ngày bay; mọi lỗi trả một lần, đúng vị trí khách. */
	@Test
	void declaredTypeMustMatchAgeAndBirthCannotFollowFlight() {
		details(List.of(domestic(ADULT, ADULT_BORN, DocumentType.CCCD, "079200012345"),
				domestic(INFANT, FLIGHT, DocumentType.BIRTH_CERT, "KS20260001")), FLIGHT, FLIGHT, false);

		assertThat(fieldsOf(() -> details(List.of(
				domestic(ADULT, ADULT_BORN, DocumentType.CCCD, "079200012345"),
				domestic(CHILD, LocalDate.of(2024, 12, 2), DocumentType.BIRTH_CERT, "KS20240001"),
				domestic(INFANT, FLIGHT.plusDays(1), DocumentType.BIRTH_CERT, "KS20260002")), FLIGHT, FLIGHT, false)))
			.containsExactly("passengers[1].dateOfBirth", "passengers[2].dateOfBirth");
	}

	/** BR-11: ít nhất 1 người lớn, em bé không nhiều hơn người lớn, em bé không chiếm ghế. */
	@Test
	void countsNeedAnAdultFewerInfantsAndSeatLimit() {
		PassengerRequest adult = domestic(ADULT, ADULT_BORN, DocumentType.CCCD, "079200012345");
		PassengerRequest child = domestic(CHILD, CHILD_BORN, DocumentType.BIRTH_CERT, "KS20200001");
		PassengerRequest infant = domestic(INFANT, INFANT_BORN, DocumentType.BIRTH_CERT, "KS20260001");

		PassengerRules.checkCounts(List.of(adult, adult, infant, infant), 2);
		assertThat(fieldsOf(() -> PassengerRules.checkCounts(List.of(child), 9))).containsExactly("passengers");
		assertThat(fieldsOf(() -> PassengerRules.checkCounts(List.of(adult, infant, infant), 9)))
			.containsExactly("passengers");
		assertThat(fieldsOf(() -> PassengerRules.checkCounts(List.of(adult, adult, child), 2)))
			.containsExactly("passengers");
	}

	/** Nội địa: người lớn bắt buộc CCCD 12 số hoặc Hộ chiếu; trẻ em/em bé được dùng Giấy khai sinh. */
	@Test
	void domesticDocumentRulesByPassengerType() {
		details(List.of(
				domestic(ADULT, ADULT_BORN, DocumentType.CCCD, "079200012345"),
				domestic(ADULT, ADULT_BORN, DocumentType.PASSPORT, "B1234567"),
				domestic(CHILD, CHILD_BORN, DocumentType.BIRTH_CERT, "KS20200001"),
				domestic(INFANT, INFANT_BORN, DocumentType.BIRTH_CERT, "KS20260001")), FLIGHT, FLIGHT, false);

		assertThat(fieldsOf(() -> details(List.of(domestic(ADULT, ADULT_BORN, null, null)), FLIGHT, FLIGHT, false)))
			.containsExactly("passengers[0].idType", "passengers[0].idNumber");
		assertThat(fieldsOf(() -> details(
				List.of(domestic(ADULT, ADULT_BORN, DocumentType.BIRTH_CERT, "KS19900001")), FLIGHT, FLIGHT, false)))
			.containsExactly("passengers[0].idType");
		assertThat(fieldsOf(() -> details(
				List.of(domestic(ADULT, ADULT_BORN, DocumentType.CCCD, "07920001234")), FLIGHT, FLIGHT, false)))
			.containsExactly("passengers[0].idNumber");
		assertThat(fieldsOf(() -> details(
				List.of(domestic(ADULT, ADULT_BORN, DocumentType.CCCD, "0792000123456")), FLIGHT, FLIGHT, false)))
			.containsExactly("passengers[0].idNumber");
		assertThat(fieldsOf(() -> details(
				List.of(domestic(ADULT, ADULT_BORN, DocumentType.CCCD, "07920001234A")), FLIGHT, FLIGHT, false)))
			.containsExactly("passengers[0].idNumber");
	}

	/** BR-13: quốc tế bắt buộc Hộ chiếu + quốc tịch + hạn >= chặng cuối + 6 tháng cho mọi loại khách. */
	@Test
	void internationalTripNeedsPassportValidSixMonthsAfterLastDeparture() {
		LocalDate last = FLIGHT.plusDays(5);

		details(List.of(withPassport(ADULT, ADULT_BORN, "C1234567", last.plusMonths(6)),
				withPassport(CHILD, CHILD_BORN, "C7654321", last.plusMonths(6))), FLIGHT, last, true);
		assertThat(fieldsOf(() -> details(
				List.of(withPassport(ADULT, ADULT_BORN, "C1234567", last.plusMonths(6).minusDays(1))), FLIGHT, last,
				true)))
			.containsExactly("passengers[0].passportExpiry");
		assertThat(fieldsOf(() -> details(
				List.of(domestic(ADULT, ADULT_BORN, DocumentType.CCCD, "079200012345")), FLIGHT, last, true)))
			.containsExactly("passengers[0].idType", "passengers[0].nationality", "passengers[0].passportExpiry");
		assertThat(fieldsOf(() -> details(
				List.of(domestic(ADULT, ADULT_BORN, DocumentType.PASSPORT, "C1234567")), FLIGHT, last, true)))
			.containsExactly("passengers[0].nationality", "passengers[0].passportExpiry");
	}

	/** Review Focus #3: chuẩn hoá bỏ mọi khoảng trắng và viết hoa trước khi validate & kiểm tra trùng trong booking. */
	@Test
	void normalizesWhitespaceAndCaseOnIdNumberAndRejectsDuplicatesInSameBooking() {
		PassengerRequest spacedCccd = domestic(ADULT, ADULT_BORN, DocumentType.CCCD, " 0792 0001 2345 ");
		PassengerRequest plainCccd = domestic(ADULT, ADULT_BORN, DocumentType.CCCD, "079200012345");
		assertThat(spacedCccd.idNumber()).isEqualTo("079200012345");

		assertThat(fieldsOf(() -> details(List.of(spacedCccd, plainCccd), FLIGHT, FLIGHT, false)))
			.containsExactly("passengers[1].idNumber");

		PassengerRequest lowerPassport = withPassport(ADULT, ADULT_BORN, " b123 4567 ", FLIGHT.plusYears(2));
		PassengerRequest upperPassport = withPassport(ADULT, ADULT_BORN, "B1234567", FLIGHT.plusYears(2));
		assertThat(lowerPassport.idNumber()).isEqualTo("B1234567");

		assertThat(fieldsOf(() -> details(List.of(lowerPassport, upperPassport), FLIGHT, FLIGHT, true)))
			.containsExactly("passengers[1].idNumber");
	}

	/** Fix Review #4: bỏ cả khoảng trắng Unicode (NBSP \u00A0, khoảng trắng toàn giác \u3000) khi chuẩn hoá số giấy tờ. */
	@Test
	void normalizesUnicodeWhitespaceOnIdNumber() {
		PassengerRequest nbspCccd = domestic(ADULT, ADULT_BORN, DocumentType.CCCD, "\u00A00792\u00A00001\u30002345\u00A0");
		assertThat(nbspCccd.idNumber()).isEqualTo("079200012345");
		details(List.of(nbspCccd), FLIGHT, FLIGHT, false);
	}

}
