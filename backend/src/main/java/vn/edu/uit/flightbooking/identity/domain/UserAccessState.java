package vn.edu.uit.flightbooking.identity.domain;

/** Trạng thái truy cập sống của tài khoản, đọc theo khoá chính ở mỗi request đã đăng nhập. */
public record UserAccessState(UserStatus status, long roleId, String roleCode, boolean admin, boolean customer) {
}
