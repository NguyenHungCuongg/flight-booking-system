package vn.edu.uit.flightbooking.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;

/** Bảng {@code permissions}: danh mục 14 chức năng cố định do hệ thống seed (spec §3.5–3.6). */
@Entity
@Table(name = "permissions")
@Getter
@Setter
public class PermissionEntity {

	@Id
	private String code;

	private String name;

	@Column(name = "screen_name")
	private String screenName;

	@Column(name = "module_group")
	private String moduleGroup;

	@Column(name = "display_order")
	private int displayOrder;

	@Column(name = "locked_for_admin")
	private boolean lockedForAdmin;

}
