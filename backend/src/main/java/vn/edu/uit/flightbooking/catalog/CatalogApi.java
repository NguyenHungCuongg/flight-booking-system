package vn.edu.uit.flightbooking.catalog;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.uit.flightbooking.catalog.domain.Airline;
import vn.edu.uit.flightbooking.catalog.domain.BaggageOption;
import vn.edu.uit.flightbooking.catalog.domain.FareFamily;
import vn.edu.uit.flightbooking.catalog.infra.AirlineRepository;
import vn.edu.uit.flightbooking.catalog.infra.AirportRepository;
import vn.edu.uit.flightbooking.catalog.infra.BaggageOptionRepository;
import vn.edu.uit.flightbooking.catalog.infra.CabinClassRepository;
import vn.edu.uit.flightbooking.catalog.infra.FareFamilyRepository;

/**
 * Những gì module khác cần đọc từ danh mục (TDD §3.2): flight dùng khi tạo và sửa chuyến, booking dùng khi báo giá
 * hành lý.
 */
@Service
public class CatalogApi {

	/** {@code zone} lấy từ tên múi giờ IANA của sân bay (BR-90). */
	public record AirportRef(ZoneId zone, boolean active) {
	}

	/** Một mức hành lý, kể cả đã ngừng bán; giá cho mỗi hành khách, mỗi chiều (BR-22). */
	public record BaggageRef(String airlineCode, int weightKg, long price, boolean active) {
	}

	/** Thông tin hạng ghế động kèm hệ số giá và trạng thái hoạt động (spec §3.9). */
	public record CabinClassRef(String code, String name, BigDecimal priceMultiplier, boolean active) {
	}

	private final AirportRepository airports;

	private final AirlineRepository airlines;

	private final CabinClassRepository cabinClasses;

	private final FareFamilyRepository fareFamilies;

	private final BaggageOptionRepository baggage;

	CatalogApi(AirportRepository airports, AirlineRepository airlines, CabinClassRepository cabinClasses,
			FareFamilyRepository fareFamilies, BaggageOptionRepository baggage) {
		this.airports = airports;
		this.airlines = airlines;
		this.cabinClasses = cabinClasses;
		this.fareFamilies = fareFamilies;
		this.baggage = baggage;
	}

	@Transactional(readOnly = true)
	public Optional<AirportRef> airport(String code) {
		return airports.findById(code).map(a -> new AirportRef(ZoneId.of(a.getTimezone()), a.isActive()));
	}

	/** Hãng không tồn tại cũng trả {@code false}. */
	@Transactional(readOnly = true)
	public boolean airlineActive(String code) {
		return airlines.findById(code).map(Airline::isActive).orElse(false);
	}

	/** Tên hãng theo mã IATA; rỗng nếu mã không tồn tại. */
	@Transactional(readOnly = true)
	public Optional<String> airlineName(String code) {
		return airlines.findById(code).map(Airline::getName);
	}

	/** Tỷ lệ hoa hồng (%) của hãng cho đại lý (spec §3.1). */
	@Transactional(readOnly = true)
	public BigDecimal airlineCommissionRate(String airlineCode) {
		return airlines.findById(airlineCode)
			.map(Airline::getCommissionRate)
			.orElseThrow(() -> new vn.edu.uit.flightbooking.common.BusinessException(
					vn.edu.uit.flightbooking.common.ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy hãng bay"));
	}

	@Transactional(readOnly = true)
	public Optional<CabinClassRef> cabinClass(String code) {
		return cabinClasses.findById(code)
			.map(c -> new CabinClassRef(c.getCode(), c.getName(), c.getPriceMultiplier(), c.isActive()));
	}

	/**
	 * Giá gợi ý theo cơ chế Giá cơ sở × Hệ số hạng ghế × Hệ số gói giá (spec §3.11):
	 * làm tròn half-up đến hàng nghìn đồng, tối thiểu 1.000đ.
	 */
	public static long suggestedPrice(long basePrice, BigDecimal cabinMultiplier, BigDecimal fareMultiplier) {
		BigDecimal raw = BigDecimal.valueOf(basePrice).multiply(cabinMultiplier).multiply(fareMultiplier);
		long thousands = raw.divide(BigDecimal.valueOf(1_000), 0, RoundingMode.HALF_UP).longValue();
		return Math.max(1_000L, thousands * 1_000L);
	}

	/** Mọi gói giá của hãng, kể cả đã ngừng bán: id gói → mã hạng ghế. */
	@Transactional(readOnly = true)
	public Map<Long, String> fareFamilyCabins(String airlineCode) {
		return fareFamilies.findByAirlineCodeOrderById(airlineCode)
			.stream()
			.collect(Collectors.toMap(FareFamily::getId, FareFamily::getCabinClass));
	}

	/** Mức hành lý theo id; id không tồn tại thì không có trong kết quả. */
	@Transactional(readOnly = true)
	public Map<Long, BaggageRef> baggageOptions(Collection<Long> ids) {
		return baggage.findAllById(ids)
			.stream()
			.collect(Collectors.toMap(BaggageOption::getId,
					b -> new BaggageRef(b.getAirlineCode(), b.getWeightKg(), b.getPrice(), b.isActive())));
	}

}
