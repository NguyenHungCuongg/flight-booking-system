package vn.edu.uit.flightbooking.catalog.web;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import vn.edu.uit.flightbooking.catalog.domain.AirlineService;
import vn.edu.uit.flightbooking.catalog.domain.AirportService;
import vn.edu.uit.flightbooking.catalog.domain.BaggageOptionService;
import vn.edu.uit.flightbooking.catalog.domain.CabinClassService;
import vn.edu.uit.flightbooking.catalog.domain.FareFamilyService;

/** API danh mục công khai (TDD §8.2), không cần đăng nhập. */
@RestController
@RequestMapping("/api")
class CatalogController {

	private final AirportService airports;

	private final AirlineService airlines;

	private final CabinClassService cabinClasses;

	private final BaggageOptionService baggageOptions;

	private final FareFamilyService fareFamilies;

	CatalogController(AirportService airports, AirlineService airlines, CabinClassService cabinClasses,
			BaggageOptionService baggageOptions, FareFamilyService fareFamilies) {
		this.airports = airports;
		this.airlines = airlines;
		this.cabinClasses = cabinClasses;
		this.baggageOptions = baggageOptions;
		this.fareFamilies = fareFamilies;
	}

	/** FR-10. Không có {@code q} thì trả mọi sân bay đang hoạt động. */
	@GetMapping("/airports")
	List<AirportResponse> airports(@RequestParam(defaultValue = "") String q) {
		return airports.suggest(q).stream().map(AirportResponse::of).toList();
	}

	/** Hãng bay công khai (không lộ tỷ lệ hoa hồng thương mại của đại lý). */
	record PublicAirlineResponse(String code, String name, String ticketPrefix, boolean active) {
		static PublicAirlineResponse of(vn.edu.uit.flightbooking.catalog.domain.Airline a) {
			return new PublicAirlineResponse(a.getCode(), a.getName(), a.getTicketPrefix(), a.isActive());
		}
	}

	@GetMapping("/airlines")
	List<PublicAirlineResponse> airlines() {
		return airlines.listActive().stream().map(PublicAirlineResponse::of).toList();
	}

	/** Danh sách hạng ghế đang hoạt động cho form tìm kiếm chuyến bay (spec §3.9). */
	@GetMapping("/cabin-classes")
	List<CabinClassResponse> cabinClasses() {
		return cabinClasses.listActive().stream().map(CabinClassResponse::of).toList();
	}

	/** FR-22: mức hành lý đang bán của hãng. */
	@GetMapping("/airlines/{code}/baggage-options")
	List<BaggageOptionResponse> baggageOptions(@PathVariable String code) {
		return baggageOptions.listActive(code).stream().map(BaggageOptionResponse::of).toList();
	}

	/** FR-82: điều kiện gói giá đang bán của hãng. */
	@GetMapping("/airlines/{code}/fare-families")
	List<FareFamilyResponse> fareFamilies(@PathVariable String code) {
		Map<String, String> names = fareFamilies.cabinClassNames();
		return fareFamilies.listActive(code).stream().map(f -> FareFamilyResponse.of(f, names)).toList();
	}

}
