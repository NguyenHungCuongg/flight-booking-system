package vn.edu.uit.flightbooking.catalog.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.uit.flightbooking.catalog.infra.CabinClassRepository;
import vn.edu.uit.flightbooking.common.BusinessException;
import vn.edu.uit.flightbooking.common.ErrorCode;

/** Quản lý danh mục hạng ghế động (spec §3.9, BR-91). */
@Service
public class CabinClassService {

	private final CabinClassRepository cabinClasses;

	CabinClassService(CabinClassRepository cabinClasses) {
		this.cabinClasses = cabinClasses;
	}

	/** Các hạng ghế đang hoạt động cho tìm kiếm công khai, xếp theo thứ tự hiển thị rồi mã. */
	@Transactional(readOnly = true)
	public List<CabinClassEntity> listActive() {
		return cabinClasses.findByActiveTrueOrderByDisplayOrderAscCodeAsc();
	}

	/** Toàn bộ hạng ghế cho màn hình quản trị, kể cả đã ngừng kích hoạt. */
	@Transactional(readOnly = true)
	public List<CabinClassEntity> list() {
		return cabinClasses.findAllByOrderByDisplayOrderAscCodeAsc();
	}

	@Transactional(readOnly = true)
	public CabinClassEntity get(String code) {
		return cabinClasses.findById(code)
			.orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy hạng ghế"));
	}

	@Transactional
	public CabinClassEntity create(String code, String name, String description, BigDecimal priceMultiplier,
			int displayOrder, boolean active) {
		String normalizedCode = code.strip().toUpperCase(Locale.ROOT);
		if (cabinClasses.existsById(normalizedCode)) {
			throw BusinessException.invalidField("code", "Mã hạng ghế đã tồn tại");
		}
		CabinClassEntity entity = new CabinClassEntity();
		entity.setCode(normalizedCode);
		apply(entity, name, description, priceMultiplier, displayOrder, active);
		return cabinClasses.save(entity);
	}

	@Transactional
	public CabinClassEntity update(String code, String name, String description, BigDecimal priceMultiplier,
			int displayOrder, boolean active) {
		CabinClassEntity entity = get(code);
		apply(entity, name, description, priceMultiplier, displayOrder, active);
		return entity;
	}

	/** BR-91: hạng ghế đã có gói giá hoặc chuyến bay tham chiếu thì khoá ngoại chặn xoá, chỉ ngừng kích hoạt được. */
	@Transactional
	public void delete(String code) {
		try {
			cabinClasses.delete(get(code));
			cabinClasses.flush();
		}
		catch (DataIntegrityViolationException e) {
			throw new BusinessException(ErrorCode.RESOURCE_IN_USE,
					"Hạng ghế đã có gói giá hoặc chuyến bay sử dụng nên không xoá được, hãy ngừng kích hoạt");
		}
	}

	private void apply(CabinClassEntity entity, String name, String description, BigDecimal priceMultiplier,
			int displayOrder, boolean active) {
		String cleanName = name.strip();
		cabinClasses.findByNameIgnoreCase(cleanName)
			.filter(other -> !Objects.equals(other.getCode(), entity.getCode()))
			.ifPresent(other -> {
				throw BusinessException.invalidField("name", "Tên hạng ghế đã tồn tại");
			});
		entity.setName(cleanName);
		entity.setDescription(description == null || description.isBlank() ? null : description.strip());
		entity.setPriceMultiplier(priceMultiplier);
		entity.setDisplayOrder(displayOrder);
		entity.setActive(active);
	}

}
