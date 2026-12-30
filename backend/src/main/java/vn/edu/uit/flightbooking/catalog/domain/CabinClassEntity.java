package vn.edu.uit.flightbooking.catalog.domain;

import java.math.BigDecimal;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

/** Bảng {@code cabin_classes} — danh mục hạng ghế động kèm hệ số quy đổi giá. */
@Entity
@Table(name = "cabin_classes")
@Getter
@Setter
public class CabinClassEntity {

	@Id
	private String code;

	private String name;

	private String description;

	private BigDecimal priceMultiplier = BigDecimal.ONE;

	private int displayOrder;

	private boolean active = true;

}
