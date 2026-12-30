package vn.edu.uit.flightbooking.catalog.domain;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.uit.flightbooking.catalog.infra.CabinClassRepository;
import vn.edu.uit.flightbooking.catalog.infra.FareFamilyRepository;
import vn.edu.uit.flightbooking.common.BusinessException;
import vn.edu.uit.flightbooking.common.ErrorCode;

/** Gói giá của hãng (FR-82, BR-91, BR-92, spec §3.10). Sửa gói không ảnh hưởng vé đã bán vì booking lưu bản sao (BR-24). */
@Service
public class FareFamilyService {

	private final FareFamilyRepository fareFamilies;

	private final AirlineService airlines;

	private final CabinClassRepository cabinClasses;

	FareFamilyService(FareFamilyRepository fareFamilies, AirlineService airlines, CabinClassRepository cabinClasses) {
		this.fareFamilies = fareFamilies;
		this.airlines = airlines;
		this.cabinClasses = cabinClasses;
	}

	/** Danh sách gói giá toàn hệ thống (màn hình /admin/fare-families), hỗ trợ lọc hãng, hạng ghế, trạng thái và từ khoá. */
	@Transactional(readOnly = true)
	public List<FareFamily> listAll(String airline, String cabinClass, Boolean active, String q) {
		String airlineFilter = airline == null || airline.isBlank() ? null : airline.strip().toUpperCase(Locale.ROOT);
		String cabinFilter = cabinClass == null || cabinClass.isBlank() ? null : cabinClass.strip().toUpperCase(Locale.ROOT);
		String query = q == null || q.isBlank() ? null : fold(q);
		return fareFamilies.findAllByOrderByAirlineCodeAscIdAsc()
			.stream()
			.filter(f -> airlineFilter == null || f.getAirlineCode().equals(airlineFilter))
			.filter(f -> cabinFilter == null || f.getCabinClass().equals(cabinFilter))
			.filter(f -> active == null || f.isActive() == active)
			.filter(f -> query == null || matchesQuery(f, query))
			.toList();
	}

	/** Màn hình A-03: mọi gói của hãng, kể cả đã ngừng bán. */
	@Transactional(readOnly = true)
	public List<FareFamily> list(String airlineCode) {
		airlines.get(airlineCode);
		return fareFamilies.findByAirlineCodeOrderById(airlineCode);
	}

	/** Gói đang bán của hãng thuộc các hạng ghế đang hoạt động, cho khách và trợ lý đặt vé xem điều kiện. */
	@Transactional(readOnly = true)
	public List<FareFamily> listActive(String airlineCode) {
		airlines.get(airlineCode);
		Set<String> activeCabins = cabinClasses.findByActiveTrueOrderByDisplayOrderAscCodeAsc()
			.stream()
			.map(CabinClassEntity::getCode)
			.collect(Collectors.toSet());
		return fareFamilies.findByAirlineCodeAndActiveTrueOrderById(airlineCode)
			.stream()
			.filter(f -> activeCabins.contains(f.getCabinClass()))
			.toList();
	}

	@Transactional(readOnly = true)
	public Map<String, String> cabinClassNames() {
		return cabinClasses.findAll()
			.stream()
			.collect(Collectors.toMap(CabinClassEntity::getCode, CabinClassEntity::getName));
	}

	@Transactional
	public FareFamily create(String airlineCode, FareFamilyFields fields) {
		airlines.get(airlineCode);
		boolean cabinActive = cabinClasses.findById(fields.cabinClass())
			.map(CabinClassEntity::isActive)
			.orElse(false);
		if (!cabinActive) {
			throw BusinessException.invalidField("cabinClass", "Hạng ghế không tồn tại hoặc đã ngừng hoạt động");
		}
		FareFamily fareFamily = new FareFamily();
		fareFamily.setAirlineCode(airlineCode);
		fareFamily.setCabinClass(fields.cabinClass());
		apply(fareFamily, fields);
		return fareFamilies.save(fareFamily);
	}

	/** Không đổi được hạng ghế: giá bán của các chuyến đã đặt theo gói giá trong đúng hạng ghế đó. */
	@Transactional
	public FareFamily update(long id, FareFamilyFields fields) {
		FareFamily fareFamily = get(id);
		if (!Objects.equals(fields.cabinClass(), fareFamily.getCabinClass())) {
			throw BusinessException.invalidField("cabinClass", "Không đổi được hạng ghế của gói giá đã tạo");
		}
		apply(fareFamily, fields);
		return fareFamily;
	}

	/** BR-91: gói đã có giá bán trên chuyến hoặc đã nằm trong booking thì khoá ngoại chặn xoá. */
	@Transactional
	public void delete(long id) {
		try {
			fareFamilies.delete(get(id));
			fareFamilies.flush();
		}
		catch (DataIntegrityViolationException e) {
			throw new BusinessException(ErrorCode.RESOURCE_IN_USE,
					"Gói giá đã được bán trên chuyến bay nên không xoá được, hãy ngừng bán");
		}
	}

	private FareFamily get(long id) {
		return fareFamilies.findById(id)
			.orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy gói giá"));
	}

	/** BR-92: trong một hãng, tên gói không trùng nhau; không hoàn/đổi thì phí tương ứng phải bằng 0. */
	private void apply(FareFamily fareFamily, FareFamilyFields fields) {
		if (!fields.refundable() && fields.refundFee() > 0) {
			throw BusinessException.invalidField("refundFee", "Gói không cho hoàn vé thì phí hoàn phải bằng 0");
		}
		if (!fields.changeable() && fields.changeFee() > 0) {
			throw BusinessException.invalidField("changeFee", "Gói không cho đổi chuyến thì phí đổi phải bằng 0");
		}
		String cleanName = fields.name().strip();
		fareFamilies.findByAirlineCodeAndName(fareFamily.getAirlineCode(), cleanName)
			.filter(other -> !Objects.equals(other.getId(), fareFamily.getId()))
			.ifPresent(other -> {
				throw BusinessException.invalidField("name", "Hãng đã có gói giá tên này");
			});
		fareFamily.setName(cleanName);
		fareFamily.setCarryOnKg(fields.carryOnKg());
		fareFamily.setCheckedBaggageKg(fields.checkedBaggageKg());
		fareFamily.setRefundable(fields.refundable());
		fareFamily.setRefundFee(fields.refundFee());
		fareFamily.setChangeable(fields.changeable());
		fareFamily.setChangeFee(fields.changeFee());
		fareFamily.setPriceMultiplier(fields.priceMultiplier());
		fareFamily.setBenefits(fields.benefits() == null || fields.benefits().isBlank() ? null : fields.benefits().strip());
		fareFamily.setActive(fields.active());
	}

	private static boolean matchesQuery(FareFamily f, String q) {
		String hay = f.getName() + " " + (f.getBenefits() == null ? "" : f.getBenefits()) + " "
				+ f.getAirlineCode() + " " + f.getCabinClass();
		return fold(hay).contains(q);
	}

	private static String fold(String s) {
		return Normalizer.normalize(s.strip(), Normalizer.Form.NFD)
			.replaceAll("\\p{M}", "")
			.replace('đ', 'd')
			.replace('Đ', 'D')
			.toLowerCase(Locale.ROOT);
	}

}
