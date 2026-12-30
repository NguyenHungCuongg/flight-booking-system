package vn.edu.uit.flightbooking.identity.web;

import java.time.Instant;
import java.util.List;

import vn.edu.uit.flightbooking.identity.domain.RoleEntity;
import vn.edu.uit.flightbooking.identity.domain.User;
import vn.edu.uit.flightbooking.identity.domain.UserStatus;

/** Tài khoản trả về cho đăng nhập, {@code /me} và màn hình A-08. Không bao giờ chứa hash mật khẩu. */
record UserResponse(long id, String email, String fullName, String phone, long roleId, String roleCode,
		String roleName, boolean customer, UserStatus status, List<String> permissions, Instant createdAt) {

	static UserResponse of(User user, List<String> permissions) {
		RoleEntity role = user.getRole();
		return new UserResponse(user.getId(), user.getEmail(), user.getFullName(), user.getPhone(), role.getId(),
				role.getCode(), role.getName(), role.isCustomer(), user.getStatus(), permissions, user.getCreatedAt());
	}

}
