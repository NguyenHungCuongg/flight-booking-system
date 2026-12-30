package vn.edu.uit.flightbooking.identity.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.CreationTimestamp;

import lombok.Getter;
import lombok.Setter;

/** Bảng {@code roles}: nhóm người dùng động (spec §3.5). */
@Entity
@Table(name = "roles")
@Getter
@Setter
public class RoleEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String code;

	private String name;

	private String description;

	@Column(name = "is_system")
	private boolean system;

	@Column(name = "is_admin")
	private boolean admin;

	@Column(name = "is_customer")
	private boolean customer;

	@CreationTimestamp
	@Column(name = "created_at", updatable = false)
	private Instant createdAt;

}
