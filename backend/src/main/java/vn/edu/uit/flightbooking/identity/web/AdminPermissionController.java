package vn.edu.uit.flightbooking.identity.web;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.edu.uit.flightbooking.common.CurrentUser;
import vn.edu.uit.flightbooking.common.PermissionCode;
import vn.edu.uit.flightbooking.common.RequirePermission;
import vn.edu.uit.flightbooking.identity.domain.PermissionService;
import vn.edu.uit.flightbooking.identity.domain.PermissionService.PermissionItem;
import vn.edu.uit.flightbooking.identity.domain.PermissionService.PermissionMatrix;
import vn.edu.uit.flightbooking.identity.domain.PermissionService.RoleMatrixColumn;

/** Màn hình Ma trận phân quyền ({@code /admin/permissions}, spec §3.6–3.8). */
@RestController
@RequestMapping("/api/admin/permissions")
@RequirePermission(PermissionCode.PERMISSION_MANAGE)
class AdminPermissionController {

	record PermissionMatrixResponse(List<PermissionItem> permissions, List<RoleMatrixColumn> roles) {

		static PermissionMatrixResponse of(PermissionMatrix matrix) {
			return new PermissionMatrixResponse(matrix.permissions(), matrix.roles());
		}

	}

	record UpdatePermissionRequest(@NotNull Long roleId, @NotNull PermissionCode permissionCode,
			@NotNull Boolean granted) {
	}

	private final PermissionService permissions;

	AdminPermissionController(PermissionService permissions) {
		this.permissions = permissions;
	}

	@GetMapping
	PermissionMatrixResponse matrix() {
		return PermissionMatrixResponse.of(permissions.getMatrix());
	}

	@PutMapping
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void update(@Valid @RequestBody UpdatePermissionRequest body, @AuthenticationPrincipal CurrentUser me) {
		permissions.updatePermission(me.id(), body.roleId(), body.permissionCode(), body.granted());
	}

}
