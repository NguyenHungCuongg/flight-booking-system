package vn.edu.uit.flightbooking.common;

import java.util.Arrays;

/** Tham số nghiệp vụ trong bảng system_settings, kèm khoảng hợp lệ (PRD §7). */
public enum SettingKey {

	BOOKING_HOLD_MINUTES("booking.hold_minutes", 5, 60),
	BOOKING_MIN_HOURS_BEFORE_DEPARTURE("booking.min_hours_before_departure", 0, 72),
	BOOKING_MAX_SEATED_PASSENGERS("booking.max_seated_passengers", 1, 9),
	BOOKING_PASSENGER_OVERLAP_BUFFER_MINUTES("booking.passenger_overlap_buffer_minutes", 0, 360),
	PRICING_CHILD_PERCENT("pricing.child_percent", 0, 100),
	PRICING_INFANT_PERCENT("pricing.infant_percent", 0, 100),
	PRICING_SERVICE_FEE_DOMESTIC("pricing.service_fee_domestic", 0, 500_000),
	PRICING_SERVICE_FEE_INTERNATIONAL("pricing.service_fee_international", 0, 1_000_000),
	AFTERSALES_MIN_HOURS_BEFORE_DEPARTURE("aftersales.min_hours_before_departure", 0, 168),
	SEARCH_MIN_CONNECTION_MINUTES("search.min_connection_minutes", 30, 600),
	SEARCH_MAX_CONNECTION_MINUTES("search.max_connection_minutes", 60, 1440);

	private final String key;

	private final int min;

	private final int max;

	SettingKey(String key, int min, int max) {
		this.key = key;
		this.min = min;
		this.max = max;
	}

	/** Tìm theo khoá trong DB (VD {@code booking.hold_minutes}); khoá lạ thì báo RESOURCE_NOT_FOUND. */
	public static SettingKey of(String key) {
		return Arrays.stream(values())
			.filter(k -> k.key.equals(key))
			.findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không có tham số " + key));
	}

	public String key() {
		return key;
	}

	public int min() {
		return min;
	}

	public int max() {
		return max;
	}

}
