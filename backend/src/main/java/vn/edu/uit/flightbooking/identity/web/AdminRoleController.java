package vn.edu.uit.flightbooking.identity.web;

import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.edu.uit.flightbooking.common.CurrentUser;
import vn.edu.uit.flightbooking.common.PermissionCode;
import vn.edu.uit.flightbooking.common.RequirePermission;
import vn.edu.uit.flightbooking.identity.domain.RoleService;
import vn.edu.uit.flightbooking.identity.domain.RoleService.RoleView;

/** Màn hình Nhóm người dùng ({@code /admin/groups}, spec §3.5–3.8). */
@RestController
@RequestMapping("/api/admin/roles")
class AdminRoleController {

	record RoleResponse(long id, String code, String name, String description, boolean system, boolean admin,
			boolean customer, long userCount, List<String> permissions, Instant createdAt) {

		static RoleResponse of(RoleView v) {
			return new RoleResponse(v.id(), v.code(), v.name(), v.description(), v.system(), v.admin(), v.customer(),
					v.userCount(), v.permissions(), v.createdAt());
		}

	}

	record CreateRoleRequest(
			@NotBlank @Pattern(regexp = "^[A-Za-z0-9_]{2,50}$", message = "Mã nhóm gồm 2–50 ký tự chữ, số hoặc dấu gạch dưới") String code,
			@NotBlank @Size(max = 100) String name,
			@Size(max = 255) String description) {
	}

	record UpdateRoleRequest(
			@NotBlank @Size(max = 100) String name,
			@Size(max = 255) String description) {
	}

	private final RoleService roles;

	AdminRoleController(RoleService roles) {
		this.roles = roles;
	}

	@GetMapping
	@RequirePermission({ PermissionCode.ROLE_MANAGE, PermissionCode.USER_MANAGE })
	List<RoleResponse> list(@RequestParam(defaultValue = "false") boolean includeCustomer) {
		return roles.list(includeCustomer).stream().map(RoleResponse::of).toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@RequirePermission(PermissionCode.ROLE_MANAGE)
	RoleResponse create(@Valid @RequestBody CreateRoleRequest body) {
		return RoleResponse.of(roles.create(body.code(), body.name(), body.description()));
	}

	@PutMapping("/{id}")
	@RequirePermission(PermissionCode.ROLE_MANAGE)
	RoleResponse update(@PathVariable long id, @Valid @RequestBody UpdateRoleRequest body,
			@AuthenticationPrincipal CurrentUser me) {
		return RoleResponse.of(roles.update(me.id(), id, body.name(), body.description()));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@RequirePermission(PermissionCode.ROLE_MANAGE)
	void delete(@PathVariable long id) {
		roles.delete(id);
	}

}
