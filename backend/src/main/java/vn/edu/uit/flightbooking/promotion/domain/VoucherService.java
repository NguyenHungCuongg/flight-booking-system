package vn.edu.uit.flightbooking.promotion.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.uit.flightbooking.catalog.CatalogApi;
import vn.edu.uit.flightbooking.common.BusinessException;
import vn.edu.uit.flightbooking.common.ErrorCode;
import vn.edu.uit.flightbooking.promotion.infra.VoucherRepository;

/**
 * Quản trị voucher (FR-100). Sửa voucher không ảnh hưởng booking đã tạo vì booking lưu mức giảm đã tính, chỉ giữ
 * {@code voucher_id} để tra lại.
 */
@Service
public class VoucherService {

	private final VoucherRepository vouchers;

	private final CatalogApi catalog;

	private final JdbcClient jdbc;

	VoucherService(VoucherRepository vouchers, CatalogApi catalog, JdbcClient jdbc) {
		this.vouchers = vouchers;
		this.catalog = catalog;
		this.jdbc = jdbc;
	}

	/** Màn hình A-07: mọi voucher, mới tạo xếp trước, kèm số lượt đã dùng. */
	@Transactional(readOnly = true)
	public List<Voucher> list() {
		return vouchers.findAllByOrderByIdDesc();
	}

	@Transactional
	public Voucher create(VoucherFields fields) {
		if (vouchers.existsByCode(fields.code())) {
			throw BusinessException.invalidField("code", "Mã voucher đã tồn tại");
		}
		Voucher voucher = new Voucher();
		voucher.setCode(fields.code());
		apply(voucher, fields);
		return vouchers.save(voucher);
	}

	/** Khoá dòng trước khi so {@code usageLimit} với {@code usedCount} để lượt vừa giữ ở request khác không bị bỏ sót. */
	@Transactional
	public Voucher update(long id, VoucherFields fields) {
		Voucher voucher = vouchers.findForUpdate(id)
			.orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy voucher"));
		if (!voucher.getCode().equals(fields.code())) {
			throw BusinessException.invalidField("code", "Không đổi được mã voucher đã tạo");
		}
		if (fields.usageLimit() != null && fields.usageLimit() < voucher.getUsedCount()) {
			throw BusinessException.invalidField("usageLimit",
					"Không được nhỏ hơn số lượt đã dùng (" + voucher.getUsedCount() + ")");
		}
		String nextAirline = normalizeAirline(fields.airlineCode());
		boolean referenced = voucher.getUsedCount() > 0 || jdbc
			.sql("SELECT EXISTS (SELECT 1 FROM bookings WHERE voucher_id = ?)")
			.param(id)
			.query(Boolean.class)
			.single();
		if (referenced) {
			if (voucher.getFundedBy() != fields.fundedBy()) {
				throw BusinessException.invalidField("fundedBy",
						"Không đổi được bên tài trợ của voucher đã có đặt chỗ sử dụng");
			}
			if (!Objects.equals(voucher.getAirlineCode(), nextAirline)) {
				throw BusinessException.invalidField("airlineCode",
						"Không đổi được phạm vi hãng bay của voucher đã có đặt chỗ sử dụng");
			}
		}
		apply(voucher, fields);
		return voucher;
	}

	/** Khoá ngoại từ bookings chặn xoá voucher đã từng được dùng; voucher chưa dùng thì xoá hẳn. */
	@Transactional
	public void delete(long id) {
		Voucher voucher = vouchers.findById(id)
			.orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy voucher"));
		try {
			vouchers.delete(voucher);
			vouchers.flush();
		}
		catch (DataIntegrityViolationException e) {
			throw new BusinessException(ErrorCode.RESOURCE_IN_USE,
					"Voucher đã được sử dụng trong đặt chỗ nên không xoá được, hãy tắt kích hoạt");
		}
	}

	/** Các ràng buộc CHECK của bảng {@code vouchers} mà Bean Validation không bắt được, báo theo trường. */
	private void apply(Voucher voucher, VoucherFields fields) {
		if (fields.discountType() == DiscountType.PERCENT && fields.discountValue() > 100) {
			throw BusinessException.invalidField("discountValue", "Phần trăm giảm từ 1 đến 100");
		}
		if (fields.discountType() == DiscountType.FIXED && fields.maxDiscount() != null) {
			throw BusinessException.invalidField("maxDiscount", "Chỉ dùng cho voucher giảm theo phần trăm");
		}
		Instant from = fields.validFrom().toInstant();
		Instant to = fields.validTo().toInstant();
		if (!to.isAfter(from)) {
			throw BusinessException.invalidField("validTo", "Thời điểm kết thúc phải sau thời điểm bắt đầu");
		}
		String airlineCode = normalizeAirline(fields.airlineCode());
		if (fields.fundedBy() == VoucherFunding.AIRLINE && airlineCode == null) {
			throw BusinessException.invalidField("airlineCode", "Voucher do hãng tài trợ phải gắn với một hãng bay");
		}
		if (airlineCode != null && catalog.airlineName(airlineCode).isEmpty()) {
			throw BusinessException.invalidField("airlineCode", "Không tìm thấy hãng bay " + airlineCode);
		}
		voucher.setDescription(fields.description());
		voucher.setDiscountType(fields.discountType());
		voucher.setDiscountValue(fields.discountValue());
		voucher.setMaxDiscount(fields.maxDiscount());
		voucher.setMinOrderAmount(fields.minOrderAmount());
		voucher.setValidFrom(from);
		voucher.setValidTo(to);
		voucher.setUsageLimit(fields.usageLimit());
		voucher.setFundedBy(fields.fundedBy());
		voucher.setAirlineCode(airlineCode);
		voucher.setActive(fields.active());
	}

	private static String normalizeAirline(String airlineCode) {
		return airlineCode != null && !airlineCode.isBlank() ? airlineCode.strip() : null;
	}

}
