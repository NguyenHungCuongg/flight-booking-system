package vn.edu.uit.flightbooking.identity.domain;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.uit.flightbooking.common.BusinessException;
import vn.edu.uit.flightbooking.common.ErrorCode;
import vn.edu.uit.flightbooking.identity.infra.RoleRepository;
import vn.edu.uit.flightbooking.identity.infra.UserRepository;

/** Quản lý nhóm người dùng động (spec §3.5–3.7). */
@Service
public class RoleService {

	public record RoleView(long id, String code, String name, String description, boolean system, boolean admin,
			boolean customer, long userCount, List<String> permissions, Instant createdAt) {
	}

	private final RoleRepository roles;

	private final UserRepository users;

	private final PermissionService permissions;

	private final JdbcClient jdbc;

	RoleService(RoleRepository roles, UserRepository users, PermissionService permissions, JdbcClient jdbc) {
		this.roles = roles;
		this.users = users;
		this.permissions = permissions;
		this.jdbc = jdbc;
	}

	@Transactional(readOnly = true)
	public List<RoleView> list(boolean includeCustomer) {
		List<RoleEntity> list = includeCustomer
				? roles.findAll().stream()
					.sorted((a, b) -> {
						int cmp = Boolean.compare(a.isCustomer(), b.isCustomer());
						if (cmp != 0) return cmp;
						cmp = Boolean.compare(b.isAdmin(), a.isAdmin());
						if (cmp != 0) return cmp;
						cmp = Boolean.compare(b.isSystem(), a.isSystem());
						if (cmp != 0) return cmp;
						return Long.compare(a.getId(), b.getId());
					})
					.toList()
				: roles.findInternalRoles();
		Map<Long, Long> counts = userCountsByRole();
		Map<Long, List<String>> permsByRole = permissions.permissionCodesByRoleIds(
				list.stream().filter(r -> !r.isCustomer()).map(RoleEntity::getId).toList());
		return list.stream()
			.map(r -> toView(r, counts.getOrDefault(r.getId(), 0L),
					r.isCustomer() ? List.of() : permsByRole.getOrDefault(r.getId(), List.of())))
			.toList();
	}

	@Transactional(readOnly = true)
	public RoleEntity get(long id) {
		return roles.findById(id)
			.orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy nhóm người dùng"));
	}

	@Transactional
	public RoleView create(String rawCode, String rawName, String rawDescription) {
		String code = rawCode.strip().toUpperCase(Locale.ROOT);
		String name = rawName.strip();
		String description = normalizeDescription(rawDescription);

		if (roles.existsByCode(code)) {
			throw BusinessException.invalidField("code", "Mã nhóm người dùng đã tồn tại");
		}
		if (roles.existsByNameIgnoreCase(name)) {
			throw BusinessException.invalidField("name", "Tên nhóm người dùng đã tồn tại");
		}

		RoleEntity role = new RoleEntity();
		role.setCode(code);
		role.setName(name);
		role.setDescription(description);
		role.setSystem(false);
		role.setAdmin(false);
		role.setCustomer(false);
		try {
			RoleEntity saved = roles.saveAndFlush(role);
			return toView(saved, 0L, List.of());
		}
		catch (DataIntegrityViolationException e) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "Mã hoặc tên nhóm người dùng đã tồn tại");
		}
	}

	@Transactional
	public RoleView update(long actorUserId, long roleId, String rawName, String rawDescription) {
		User actor = users.findById(actorUserId)
			.orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "Tài khoản không tồn tại"));
		RoleEntity role = get(roleId);
		if (role.isCustomer()) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "Không thể chỉnh sửa nhóm Khách hàng");
		}
		if (role.isAdmin() && !actor.getRole().isAdmin()) {
			throw new BusinessException(ErrorCode.FORBIDDEN,
					"Chỉ Quản trị viên mới được chỉnh sửa nhóm Quản trị viên");
		}
		String name = rawName.strip();
		if (roles.existsByNameIgnoreCaseAndIdNot(name, roleId)) {
			throw BusinessException.invalidField("name", "Tên nhóm người dùng đã tồn tại");
		}
		role.setName(name);
		role.setDescription(normalizeDescription(rawDescription));
		try {
			RoleEntity saved = roles.saveAndFlush(role);
			return toView(saved, users.countByRoleId(roleId), permissions.permissionCodesOfRole(roleId));
		}
		catch (DataIntegrityViolationException e) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "Tên nhóm người dùng đã tồn tại");
		}
	}

	@Transactional
	public void delete(long roleId) {
		RoleEntity role = get(roleId);
		if (role.isSystem()) {
			throw new BusinessException(ErrorCode.INVALID_STATE,
					"Không thể xoá nhóm người dùng mặc định của hệ thống");
		}
		if (users.countByRoleId(roleId) > 0) {
			throw new BusinessException(ErrorCode.RESOURCE_IN_USE,
					"Nhóm người dùng đang có tài khoản nên không thể xoá");
		}
		try {
			roles.delete(role);
			roles.flush();
		}
		catch (DataIntegrityViolationException e) {
			throw new BusinessException(ErrorCode.RESOURCE_IN_USE,
					"Nhóm người dùng đang được sử dụng nên không thể xoá");
		}
	}

	private Map<Long, Long> userCountsByRole() {
		Map<Long, Long> map = new HashMap<>();
		jdbc.sql("SELECT role_id, COUNT(*) AS cnt FROM users GROUP BY role_id")
			.query((rs, rowNum) -> {
				map.put(rs.getLong("role_id"), rs.getLong("cnt"));
				return null;
			})
			.list();
		return map;
	}

	private static RoleView toView(RoleEntity r, long userCount, List<String> permissions) {
		return new RoleView(r.getId(), r.getCode(), r.getName(), r.getDescription(), r.isSystem(), r.isAdmin(),
				r.isCustomer(), userCount, permissions, r.getCreatedAt());
	}

	private static String normalizeDescription(String description) {
		if (description == null || description.isBlank()) {
			return null;
		}
		return description.strip();
	}

}
