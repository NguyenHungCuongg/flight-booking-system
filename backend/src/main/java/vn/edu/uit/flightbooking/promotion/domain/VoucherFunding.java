package vn.edu.uit.flightbooking.promotion.domain;

/** Bên chịu chi phí khuyến mãi của voucher (spec §3.2). */
public enum VoucherFunding {

	/** Đại lý tự tài trợ: trừ trực tiếp vào doanh thu thuần đại lý, không giảm tiền trả hãng. */
	AGENCY,

	/** Hãng hàng không tài trợ: bắt buộc gắn với 1 hãng, chỉ giảm trên giá vé của hãng đó. */
	AIRLINE

}
