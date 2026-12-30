package vn.edu.uit.flightbooking.identity.web;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
import vn.edu.uit.flightbooking.identity.domain.AccountService;
import vn.edu.uit.flightbooking.identity.domain.PermissionService;
import vn.edu.uit.flightbooking.identity.domain.User;
import vn.edu.uit.flightbooking.identity.domain.UserStatus;

/** Màn hình A-08 (FR-110). */
@RestController
@RequestMapping("/api/admin/users")
@RequirePermission(PermissionCode.USER_MANAGE)
class AdminUserController {

	record CreateUserRequest(@NotBlank @Email @Size(max = 255) String email, @Password String password,
			@NotBlank @Size(max = 100) String fullName, @NotBlank @Size(max = 20) String phone, @NotNull Long roleId) {
	}

	record UpdateUserRequest(@NotBlank @Size(max = 100) String fullName, @NotBlank @Size(max = 20) String phone,
			@NotNull Long roleId) {
	}

	record UpdateStatusRequest(@NotNull UserStatus status) {
	}

	private final AccountService accounts;

	private final PermissionService permissions;

	AdminUserController(AccountService accounts, PermissionService permissions) {
		this.accounts = accounts;
		this.permissions = permissions;
	}

	@GetMapping
	PagedModel<UserResponse> search(@RequestParam(defaultValue = "") String q,
			@RequestParam(required = false) Long roleId,
			@RequestParam(required = false) UserStatus status,
			@PageableDefault(size = 20) Pageable pageable) {
		Page<User> page = accounts.search(q, roleId, status, pageable);
		Set<Long> roleIds = page.getContent().stream()
			.filter(u -> !u.getRole().isCustomer())
			.map(u -> u.getRole().getId())
			.collect(Collectors.toSet());
		Map<Long, List<String>> permsByRole = permissions.permissionCodesByRoleIds(roleIds);
		return new PagedModel<>(page.map(u -> UserResponse.of(u,
				u.getRole().isCustomer() ? List.of() : permsByRole.getOrDefault(u.getRole().getId(), List.of()))));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	UserResponse create(@Valid @RequestBody CreateUserRequest body, @AuthenticationPrincipal CurrentUser me) {
		User created = accounts.createOperator(me.id(), body.email(), body.password(), body.fullName(), body.phone(),
				body.roleId());
		return toResponse(created);
	}

	@PatchMapping("/{id}/status")
	UserResponse updateStatus(@PathVariable long id, @Valid @RequestBody UpdateStatusRequest body,
			@AuthenticationPrincipal CurrentUser me) {
		return toResponse(accounts.setStatus(me.id(), id, body.status()));
	}

	@PutMapping("/{id}")
	UserResponse update(@PathVariable long id, @Valid @RequestBody UpdateUserRequest body,
			@AuthenticationPrincipal CurrentUser me) {
		return toResponse(accounts.updateUser(me.id(), id, body.fullName(), body.phone(), body.roleId()));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable long id, @AuthenticationPrincipal CurrentUser me) {
		accounts.deleteUser(me.id(), id);
	}

	private UserResponse toResponse(User user) {
		List<String> perms = user.getRole().isCustomer()
				? List.of()
				: permissions.permissionCodesOfRole(user.getRole().getId());
		return UserResponse.of(user, perms);
	}

}
