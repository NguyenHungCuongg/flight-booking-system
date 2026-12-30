package vn.edu.uit.flightbooking.identity.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.uit.flightbooking.common.BusinessException;
import vn.edu.uit.flightbooking.common.ErrorCode;
import vn.edu.uit.flightbooking.common.PermissionCode;
import vn.edu.uit.flightbooking.identity.infra.PermissionRepository;
import vn.edu.uit.flightbooking.identity.infra.RoleRepository;
import vn.edu.uit.flightbooking.identity.infra.UserRepository;

/** Ma trận phân quyền động (spec §3.6–3.7). Đọc/ghi trực tiếp bảng {@code role_permissions}. */
@Service
public class PermissionService {

	public record PermissionItem(String code, String name, String screenName, String moduleGroup, int displayOrder,
			boolean lockedForAdmin) {
	}

	public record RoleMatrixColumn(long id, String code, String name, boolean system, boolean admin,
			List<String> permissions) {
	}

	public record PermissionMatrix(List<PermissionItem> permissions, List<RoleMatrixColumn> roles) {
	}

	private final PermissionRepository permissionRepo;

	private final RoleRepository roleRepo;

	private final UserRepository userRepo;

	private final JdbcClient jdbc;

	PermissionService(PermissionRepository permissionRepo, RoleRepository roleRepo, UserRepository userRepo,
			JdbcClient jdbc) {
		this.permissionRepo = permissionRepo;
		this.roleRepo = roleRepo;
		this.userRepo = userRepo;
		this.jdbc = jdbc;
	}

	@Transactional(readOnly = true)
	public Set<PermissionCode> permissionsOfRole(long roleId) {
		List<String> codes = jdbc.sql("SELECT permission_code FROM role_permissions WHERE role_id = ?")
			.param(roleId)
			.query(String.class)
			.list();
		Set<PermissionCode> result = EnumSet.noneOf(PermissionCode.class);
		for (String code : codes) {
			result.add(PermissionCode.valueOf(code));
		}
		return result;
	}

	@Transactional(readOnly = true)
	public List<String> permissionCodesOfRole(long roleId) {
		return jdbc.sql("""
				SELECT rp.permission_code
				FROM role_permissions rp
				JOIN permissions p ON p.code = rp.permission_code
				WHERE rp.role_id = ?
				ORDER BY p.display_order ASC
				""")
			.param(roleId)
			.query(String.class)
			.list();
	}

	@Transactional(readOnly = true)
	public Map<Long, List<String>> permissionCodesByRoleIds(Collection<Long> roleIds) {
		if (roleIds.isEmpty()) {
			return Map.of();
		}
		Map<Long, List<String>> result = new HashMap<>();
		jdbc.sql("""
				SELECT rp.role_id, rp.permission_code
				FROM role_permissions rp
				JOIN permissions p ON p.code = rp.permission_code
				WHERE rp.role_id IN (:roleIds)
				ORDER BY p.display_order ASC
				""")
			.param("roleIds", roleIds)
			.query((rs, rowNum) -> {
				long rId = rs.getLong("role_id");
				String code = rs.getString("permission_code");
				result.computeIfAbsent(rId, k -> new ArrayList<>()).add(code);
				return null;
			})
			.list();
		return result;
	}

	@Transactional(readOnly = true)
	public PermissionMatrix getMatrix() {
		List<PermissionItem> permissions = permissionRepo.findAllByOrderByDisplayOrderAsc().stream()
			.map(p -> new PermissionItem(p.getCode(), p.getName(), p.getScreenName(), p.getModuleGroup(),
					p.getDisplayOrder(), p.isLockedForAdmin()))
			.toList();
		List<RoleEntity> internalRoles = roleRepo.findInternalRoles();
		Map<Long, List<String>> byRole = permissionCodesByRoleIds(
				internalRoles.stream().map(RoleEntity::getId).toList());
		List<RoleMatrixColumn> columns = internalRoles.stream()
			.map(r -> new RoleMatrixColumn(r.getId(), r.getCode(), r.getName(), r.isSystem(), r.isAdmin(),
					byRole.getOrDefault(r.getId(), Collections.emptyList())))
			.toList();
		return new PermissionMatrix(permissions, columns);
	}

	@Transactional
	public void updatePermission(long actorUserId, long targetRoleId, PermissionCode permissionCode, boolean granted) {
		User actor = userRepo.findById(actorUserId)
			.orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "Tài khoản không tồn tại"));
		RoleEntity targetRole = roleRepo.findById(targetRoleId)
			.orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy nhóm người dùng"));
		if (targetRole.isCustomer()) {
			throw new BusinessException(ErrorCode.INVALID_STATE,
					"Nhóm Khách hàng không nằm trong ma trận phân quyền nội bộ");
		}
		PermissionEntity permission = permissionRepo.findById(permissionCode.name())
			.orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy mã chức năng"));

		boolean actorIsAdmin = actor.getRole().isAdmin();

		// Chống leo thang đặc quyền: tài khoản không phải ADMIN không được động vào cột ADMIN
		if (targetRole.isAdmin() && !actorIsAdmin) {
			throw new BusinessException(ErrorCode.FORBIDDEN,
					"Chỉ Quản trị viên mới được chỉnh sửa quyền của nhóm Quản trị viên");
		}

		// Không được bỏ tick 3 quyền quản trị cốt lõi khỏi nhóm Quản trị viên
		if (targetRole.isAdmin() && !granted && permission.isLockedForAdmin()) {
			throw new BusinessException(ErrorCode.INVALID_STATE,
					"Không thể bỏ quyền quản trị cốt lõi của nhóm Quản trị viên");
		}

		if (!actorIsAdmin) {
			if (!permissionsOfRole(actor.getRole().getId()).contains(permissionCode)) {
				throw new BusinessException(ErrorCode.FORBIDDEN,
						"Bạn không thể cấp hoặc thu hồi quyền chức năng mà chính mình không sở hữu");
			}
			if (!granted && targetRole.getId().equals(actor.getRole().getId())
					&& permissionCode == PermissionCode.PERMISSION_MANAGE) {
				throw new BusinessException(ErrorCode.INVALID_STATE,
						"Bạn không thể tự tước quyền Phân quyền khỏi chính nhóm của mình");
			}
		}

		if (granted) {
			jdbc.sql("""
					INSERT INTO role_permissions (role_id, permission_code)
					VALUES (?, ?)
					ON CONFLICT (role_id, permission_code) DO NOTHING
					""")
				.params(targetRoleId, permissionCode.name())
				.update();
		}
		else {
			jdbc.sql("DELETE FROM role_permissions WHERE role_id = ? AND permission_code = ?")
				.params(targetRoleId, permissionCode.name())
				.update();
		}
	}

}
