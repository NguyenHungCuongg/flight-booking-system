package vn.edu.uit.flightbooking.identity.web;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.edu.uit.flightbooking.TestCsrf.csrf;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import vn.edu.uit.flightbooking.IntegrationTest;
import vn.edu.uit.flightbooking.TestUsers;
import vn.edu.uit.flightbooking.common.BusinessException;
import vn.edu.uit.flightbooking.common.ErrorCode;
import vn.edu.uit.flightbooking.common.Role;
import vn.edu.uit.flightbooking.identity.domain.AccountService;
import vn.edu.uit.flightbooking.identity.domain.UserStatus;

@IntegrationTest
@Transactional
class DynamicRbacTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	AccountService accounts;

	private long createRole(MockHttpSession session, String code, String name, String description) throws Exception {
		String body = mvc.perform(post("/api/admin/roles").with(csrf(mvc)).session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"code": "%s", "name": "%s", "description": "%s"}
						""".formatted(code, name, description)))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return ((Number) JsonPath.read(body, "$.id")).longValue();
	}

	private ResultActions setPermission(MockHttpSession session, long roleId, String permissionCode, boolean granted)
			throws Exception {
		return mvc.perform(put("/api/admin/permissions").with(csrf(mvc)).session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"roleId": %d, "permissionCode": "%s", "granted": %s}
						""".formatted(roleId, permissionCode, granted)));
	}

	private long createUserWithRole(MockHttpSession session, String email, long roleId) throws Exception {
		String body = mvc.perform(post("/api/admin/users").with(csrf(mvc)).session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email": "%s", "password": "%s", "fullName": "Nhân sự RBAC",
						 "phone": "0912345678", "roleId": %d}
						""".formatted(email, TestUsers.PASSWORD, roleId)))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return ((Number) JsonPath.read(body, "$.id")).longValue();
	}

	private long roleIdByCode(String code) {
		return jdbc.sql("SELECT id FROM roles WHERE code = ?").param(code).query(Long.class).single();
	}

	@Test
	void adminCanCreateCustomRoleAndAssignPermissions() throws Exception {
		var admin = TestUsers.loggedIn(mvc, jdbc, Role.ADMIN);

		long promoRoleId = createRole(admin.session(), "PROMO_MGR", "Quản lý khuyến mãi", "Quản lý voucher và báo cáo");
		setPermission(admin.session(), promoRoleId, "VOUCHER_MANAGE", true).andExpect(status().isNoContent());
		setPermission(admin.session(), promoRoleId, "REPORT_VIEW", true).andExpect(status().isNoContent());

		String email = TestUsers.randomEmail();
		createUserWithRole(admin.session(), email, promoRoleId);
		MockHttpSession promoSession = TestUsers.login(mvc, email, TestUsers.PASSWORD);

		mvc.perform(get("/api/me").session(promoSession))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.roleId").value(promoRoleId))
			.andExpect(jsonPath("$.roleCode").value("PROMO_MGR"))
			.andExpect(jsonPath("$.roleName").value("Quản lý khuyến mãi"))
			.andExpect(jsonPath("$.customer").value(false))
			.andExpect(jsonPath("$.permissions", containsInAnyOrder("VOUCHER_MANAGE", "REPORT_VIEW")));

		mvc.perform(get("/api/admin/vouchers").session(promoSession)).andExpect(status().isOk());
		mvc.perform(get("/api/admin/airports").session(promoSession))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	void revokingPermissionOrChangingRoleAppliesImmediatelyOnExistingSession() throws Exception {
		var admin = TestUsers.loggedIn(mvc, jdbc, Role.ADMIN);

		long promoRoleId = createRole(admin.session(), "PROMO_LIVE", "Nhóm KM Live", "Test thu hồi tức thì");
		setPermission(admin.session(), promoRoleId, "VOUCHER_MANAGE", true).andExpect(status().isNoContent());
		setPermission(admin.session(), promoRoleId, "REPORT_VIEW", true).andExpect(status().isNoContent());

		long airportRoleId = createRole(admin.session(), "AIRPORT_OPS", "Quản lý sân bay", "Chỉ có quyền sân bay");
		setPermission(admin.session(), airportRoleId, "AIRPORT_MANAGE", true).andExpect(status().isNoContent());

		String email = TestUsers.randomEmail();
		long userId = createUserWithRole(admin.session(), email, promoRoleId);
		MockHttpSession userSession = TestUsers.login(mvc, email, TestUsers.PASSWORD);

		// Ban đầu gọi báo cáo thành công
		mvc.perform(get("/api/admin/reports/cash-flow")
				.param("from", "2026-01-01")
				.param("to", "2026-01-31")
				.param("groupBy", "DAY")
				.session(userSession))
			.andExpect(status().isOk());

		// Admin thu hồi quyền REPORT_VIEW → request kế tiếp trên cùng session bị 403 ngay
		setPermission(admin.session(), promoRoleId, "REPORT_VIEW", false).andExpect(status().isNoContent());
		mvc.perform(get("/api/admin/reports/cash-flow")
				.param("from", "2026-01-01")
				.param("to", "2026-01-31")
				.param("groupBy", "DAY")
				.session(userSession))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		// Admin đổi nhóm người dùng sang AIRPORT_OPS → request kế tiếp gọi sân bay 200 ngay trên cùng session
		mvc.perform(put("/api/admin/users/{id}", userId).with(csrf(mvc)).session(admin.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"fullName": "Nhân sự RBAC", "phone": "0912345678", "roleId": %d}
						""".formatted(airportRoleId)))
			.andExpect(status().isOk());

		mvc.perform(get("/api/admin/airports").session(userSession)).andExpect(status().isOk());
		mvc.perform(get("/api/admin/vouchers").session(userSession)).andExpect(status().isForbidden());
	}

	@Test
	void coreAdminPermissionsCannotBeUncheckedAndSystemOrInUseRolesCannotBeDeleted() throws Exception {
		var admin = TestUsers.loggedIn(mvc, jdbc, Role.ADMIN);
		long adminRoleId = roleIdByCode("ADMIN");
		long staffRoleId = roleIdByCode("STAFF");

		for (String lockedPerm : new String[] { "USER_MANAGE", "ROLE_MANAGE", "PERMISSION_MANAGE" }) {
			setPermission(admin.session(), adminRoleId, lockedPerm, false)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_STATE"));
		}

		// Không được xóa nhóm hệ thống
		mvc.perform(delete("/api/admin/roles/{id}", staffRoleId).with(csrf(mvc)).session(admin.session()))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("INVALID_STATE"));
		mvc.perform(delete("/api/admin/roles/{id}", adminRoleId).with(csrf(mvc)).session(admin.session()))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("INVALID_STATE"));

		// Không được xóa nhóm đang có tài khoản
		long customRoleId = createRole(admin.session(), "IN_USE_ROLE", "Nhóm Đang Dùng", "Có user");
		createUserWithRole(admin.session(), TestUsers.randomEmail(), customRoleId);

		mvc.perform(delete("/api/admin/roles/{id}", customRoleId).with(csrf(mvc)).session(admin.session()))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("RESOURCE_IN_USE"));
	}

	@Test
	void nonAdminWithUserOrPermissionManageCannotEscalatePrivileges() throws Exception {
		var admin = TestUsers.loggedIn(mvc, jdbc, Role.ADMIN);
		long adminRoleId = roleIdByCode("ADMIN");
		long staffRoleId = roleIdByCode("STAFF");

		long delegateRoleId = createRole(admin.session(), "DELEGATE_MGR", "Quản lý ủy quyền", "Có USER_MANAGE và PERMISSION_MANAGE");
		setPermission(admin.session(), delegateRoleId, "USER_MANAGE", true).andExpect(status().isNoContent());
		setPermission(admin.session(), delegateRoleId, "PERMISSION_MANAGE", true).andExpect(status().isNoContent());

		String delegateEmail = TestUsers.randomEmail();
		createUserWithRole(admin.session(), delegateEmail, delegateRoleId);
		MockHttpSession delegateSession = TestUsers.login(mvc, delegateEmail, TestUsers.PASSWORD);

		// Không được sửa / khóa / xóa tài khoản ADMIN
		mvc.perform(put("/api/admin/users/{id}", admin.id()).with(csrf(mvc)).session(delegateSession)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"fullName": "Hack Admin", "phone": "0900000001", "roleId": %d}
						""".formatted(staffRoleId)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		mvc.perform(patch("/api/admin/users/{id}/status", admin.id()).with(csrf(mvc)).session(delegateSession)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"status": "LOCKED"}
						"""))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		mvc.perform(delete("/api/admin/users/{id}", admin.id()).with(csrf(mvc)).session(delegateSession))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		// Không được gán nhóm ADMIN khi tạo mới hoặc sửa user
		mvc.perform(post("/api/admin/users").with(csrf(mvc)).session(delegateSession)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email": "esc@test.local", "password": "%s", "fullName": "Escalate",
						 "phone": "0912345678", "roleId": %d}
						""".formatted(TestUsers.PASSWORD, adminRoleId)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		// Không được chỉnh sửa bất kỳ quyền nào trên cột ADMIN
		setPermission(delegateSession, adminRoleId, "VOUCHER_MANAGE", false)
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		// Không được cấp quyền mà bản thân không có (VD FLIGHT_MANAGE)
		setPermission(delegateSession, staffRoleId, "FLIGHT_MANAGE", true)
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		// Không được tự tước quyền PERMISSION_MANAGE khỏi chính nhóm của mình
		setPermission(delegateSession, delegateRoleId, "PERMISSION_MANAGE", false)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("INVALID_STATE"));

		// Issue #2: không được thu hồi quyền mà chính mình không sở hữu khỏi nhóm khác
		setPermission(delegateSession, staffRoleId, "BOOKING_MANAGE", false)
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	void nonAdminUserManageCannotCreateOrModifyHigherPrivilegedNonAdminRoles() throws Exception {
		var admin = TestUsers.loggedIn(mvc, jdbc, Role.ADMIN);
		long staffRoleId = roleIdByCode("STAFF");

		// Nhóm chỉ có USER_MANAGE (không có quyền vận hành/báo cáo nào khác)
		long hrRoleId = createRole(admin.session(), "HR_ONLY", "Nhân sự chỉ quản lý user", "Chỉ có USER_MANAGE");
		setPermission(admin.session(), hrRoleId, "USER_MANAGE", true).andExpect(status().isNoContent());

		// Nhóm rỗng (0 quyền — là tập con của HR_ONLY)
		long emptyRoleId = createRole(admin.session(), "EMPTY_ROLE", "Nhóm chưa cấp quyền", "Không có quyền");

		String hrEmail = TestUsers.randomEmail();
		long hrUserId = createUserWithRole(admin.session(), hrEmail, hrRoleId);
		MockHttpSession hrSession = TestUsers.login(mvc, hrEmail, TestUsers.PASSWORD);

		long existingStaffId = createUserWithRole(admin.session(), TestUsers.randomEmail(), staffRoleId);
		long existingEmptyId = createUserWithRole(admin.session(), TestUsers.randomEmail(), emptyRoleId);

		// Không được tạo user mới vào nhóm có quyền mình không sở hữu (STAFF có BOOKING_MANAGE, ...)
		mvc.perform(post("/api/admin/users").with(csrf(mvc)).session(hrSession)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email": "esc-staff@test.local", "password": "%s", "fullName": "Escalate Staff",
						 "phone": "0912345678", "roleId": %d}
						""".formatted(TestUsers.PASSWORD, staffRoleId)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		// Không được sửa user từ nhóm rỗng lên STAFF
		mvc.perform(put("/api/admin/users/{id}", existingEmptyId).with(csrf(mvc)).session(hrSession)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"fullName": "Escalate", "phone": "0912345678", "roleId": %d}
						""".formatted(staffRoleId)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		// Không được sửa / khoá / xoá user đang thuộc nhóm có quyền mình không sở hữu (STAFF)
		mvc.perform(put("/api/admin/users/{id}", existingStaffId).with(csrf(mvc)).session(hrSession)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"fullName": "Demote Staff", "phone": "0912345678", "roleId": %d}
						""".formatted(emptyRoleId)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		mvc.perform(patch("/api/admin/users/{id}/status", existingStaffId).with(csrf(mvc)).session(hrSession)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"status": "LOCKED"}
						"""))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		mvc.perform(delete("/api/admin/users/{id}", existingStaffId).with(csrf(mvc)).session(hrSession))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		// Tự sửa mình sang nhóm khác có thêm quyền cũng bị chặn (403)
		long superNonAdminRoleId = createRole(admin.session(), "SUPER_DELEGATE", "Siêu ủy quyền", "Có thêm VOUCHER_MANAGE");
		setPermission(admin.session(), superNonAdminRoleId, "USER_MANAGE", true).andExpect(status().isNoContent());
		setPermission(admin.session(), superNonAdminRoleId, "VOUCHER_MANAGE", true).andExpect(status().isNoContent());
		mvc.perform(put("/api/admin/users/{id}", hrUserId).with(csrf(mvc)).session(hrSession)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"fullName": "Self Escalate", "phone": "0912345678", "roleId": %d}
						""".formatted(superNonAdminRoleId)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		// Tạo và quản lý user trong nhóm có tập quyền là tập con (EMPTY_ROLE) vẫn thành công bình thường
		mvc.perform(post("/api/admin/users").with(csrf(mvc)).session(hrSession)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email": "ok-empty@test.local", "password": "%s", "fullName": "OK User",
						 "phone": "0912345678", "roleId": %d}
						""".formatted(TestUsers.PASSWORD, emptyRoleId)))
			.andExpect(status().isCreated());
	}

	@Test
	void lastActiveAdminCannotBeLockedOrDemoted() throws Exception {
		var admin1 = TestUsers.loggedIn(mvc, jdbc, Role.ADMIN);
		var admin2 = TestUsers.loggedIn(mvc, jdbc, Role.ADMIN);
		long staffRoleId = roleIdByCode("STAFF");

		// Khóa hết mọi ADMIN active khác (nếu có) trừ admin1, giữ admin2 để thực hiện thao tác trên admin1
		jdbc.sql("UPDATE users SET status = 'LOCKED' WHERE role_id = (SELECT id FROM roles WHERE code = 'ADMIN') AND id NOT IN (?, ?)")
			.params(admin1.id(), admin2.id())
			.update();

		// Tạo một delegate có USER_MANAGE không phải ADMIN? Không, delegate không sửa được ADMIN.
		// Admin2 khóa admin1 trước (lúc này còn 2 active admin nên thành công)
		mvc.perform(patch("/api/admin/users/{id}/status", admin1.id()).with(csrf(mvc)).session(admin2.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"status": "LOCKED"}
						"""))
			.andExpect(status().isOk());

		// Bây giờ chỉ còn đúng 1 active admin (admin2); mở khóa admin1 lại rồi khóa admin2 từ admin1? Không, test trực tiếp:
		// Nếu chỉ còn 1 active admin thì ngay cả khi thử khóa/hạ quyền bởi admin đó (bị chặn bởi self-lock/self-demote)
		// hoặc nếu admin2 bị khóa trong DB, kiểm tra case: có 2 admin (admin1 ACTIVE, admin2 LOCKED) -> không?
		// Thực tế: khi chỉ còn 1 active admin, admin đó không thể tự khóa/hạ quyền;
		// ngoài ra nếu một admin thứ 2 ở trạng thái ACTIVE cố khóa/hạ quyền người kia thì vẫn còn mình nên còn 1.
		// Case last-active-admin thật sự xảy ra khi 1 admin (ví dụ admin1 là active duy nhất) không thể bị khóa/hạ quyền
		// ngay cả khi gọi AccountService trực tiếp hoặc qua chính nó.
		mvc.perform(patch("/api/admin/users/{id}/status", admin2.id()).with(csrf(mvc)).session(admin2.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"status": "LOCKED"}
						"""))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("INVALID_STATE"));

		// Kiểm chứng trực tiếp rule last-active-admin trong AccountService độc lập với self-lock/self-demote:
		// admin1 đang LOCKED (actor != target), admin2 là ADMIN active duy nhất -> không thể khóa, hạ quyền hay xóa admin2
		assertThatThrownBy(() -> accounts.setStatus(admin1.id(), admin2.id(), UserStatus.LOCKED))
			.isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException) e).code())
			.isEqualTo(ErrorCode.INVALID_STATE);

		assertThatThrownBy(() -> accounts.updateUser(admin1.id(), admin2.id(), "Admin 2", "0900000002", staffRoleId))
			.isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException) e).code())
			.isEqualTo(ErrorCode.INVALID_STATE);

		assertThatThrownBy(() -> accounts.deleteUser(admin1.id(), admin2.id()))
			.isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException) e).code())
			.isEqualTo(ErrorCode.INVALID_STATE);
	}

}
