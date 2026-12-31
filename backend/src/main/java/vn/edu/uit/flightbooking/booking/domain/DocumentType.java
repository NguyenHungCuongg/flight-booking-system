package vn.edu.uit.flightbooking.booking.domain;

/** Loại giấy tờ định danh hành khách (spec §3.12). */
public enum DocumentType {

	CCCD("CCCD"),
	PASSPORT("Hộ chiếu"),
	BIRTH_CERT("Giấy khai sinh");

	private final String label;

	DocumentType(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

}
