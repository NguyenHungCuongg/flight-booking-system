package vn.edu.uit.flightbooking.identity.domain;

import java.util.Locale;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.edu.uit.flightbooking.common.BusinessException;
import vn.edu.uit.flightbooking.common.ErrorCode;
import vn.edu.uit.flightbooking.common.PermissionCode;
import vn.edu.uit.flightbooking.identity.infra.RoleRepository;
import vn.edu.uit.flightbooking.identity.infra.UserRepository;

/** Tài khoản: đăng ký, đăng nhập, hồ sơ, mật khẩu (FR-01–04) và quản trị tài khoản (FR-110). */
@Service
public class AccountService {

	private final PasswordEncoder encoder = new BCryptPasswordEncoder();

	/** Email không tồn tại vẫn chạy BCrypt với hash này, để thời gian phản hồi không lộ email nào đã đăng ký. */
	private final String dummyHash = encoder.encode("timing-attack-protection");

	private final UserRepository users;

	private final RoleRepository roles;

	private final PermissionService permissions;

	AccountService(UserRepository users, RoleRepository roles, PermissionService permissions) {
		this.users = users;
		this.roles = roles;
		this.permissions = permissions;
	}

	/** FR-01, BR-101: tự đăng ký luôn thuộc nhóm CUSTOMER. */
	@Transactional
	public User register(String email, String password, String fullName, String phone) {
		RoleEntity customerRole = roles.findByCode("CUSTOMER")
			.orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR, "Thiếu nhóm người dùng CUSTOMER"));
		return create(email, password, fullName, phone, customerRole);
	}

	/** FR-110, BR-101: chỉ tạo tài khoản nội bộ (!customer); chặn leo thang đặc quyền. */
	@Transactional
	public User createOperator(long actorId, String email, String password, String fullName, String phone, long roleId) {
		User actor = get(actorId);
		RoleEntity targetRole = roles.findById(roleId)
			.orElseThrow(() -> BusinessException.invalidField("roleId", "Nhóm người dùng không tồn tại"));
		if (targetRole.isCustomer()) {
			throw BusinessException.invalidField("roleId", "Chỉ tạo được tài khoản nội bộ ở màn hình quản trị");
		}
		if (targetRole.isAdmin() && !actor.getRole().isAdmin()) {
			throw new BusinessException(ErrorCode.FORBIDDEN,
					"Chỉ Quản trị viên mới được gán nhóm Quản trị viên");
		}
		return create(email, password, fullName, phone, targetRole);
	}

	/** FR-02: sai email và sai mật khẩu báo cùng một lỗi; kiểm tra khoá sau khi mật khẩu đúng (BR-102). */
	@Transactional(readOnly = true)
	public User authenticate(String email, String password) {
		User user = users.findByEmail(normalize(email)).orElse(null);
		String hash = user != null ? user.getPasswordHash() : dummyHash;
		if (!encoder.matches(password, hash) || user == null) {
			throw new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Email hoặc mật khẩu không đúng");
		}
		if (user.getStatus() == UserStatus.LOCKED) {
			throw new BusinessException(ErrorCode.ACCOUNT_LOCKED, "Tài khoản đã bị khoá");
		}
		return user;
	}

	@Transactional(readOnly = true)
	public User get(long id) {
		return users.findById(id)
			.orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy tài khoản"));
	}

	@Transactional(readOnly = true)
	public Optional<User> findByEmail(String email) {
		return users.findByEmail(normalize(email));
	}

	@Transactional(readOnly = true)
	public Optional<UserAccessState> findAccessState(long id) {
		return users.findAccessStateById(id);
	}

	/** FR-04: email không đổi được. */
	@Transactional
	public User updateProfile(long id, String fullName, String phone) {
		User user = get(id);
		user.setFullName(fullName);
		user.setPhone(phone);
		return user;
	}

	/** FR-04: phải nhập đúng mật khẩu hiện tại. */
	@Transactional
	public void changePassword(long id, String currentPassword, String newPassword) {
		User user = get(id);
		if (!encoder.matches(currentPassword, user.getPasswordHash())) {
			throw BusinessException.invalidField("currentPassword", "Mật khẩu hiện tại không đúng");
		}
		user.setPasswordHash(encoder.encode(newPassword));
	}

	/** Dùng sau khi token đặt lại mật khẩu đã được kiểm tra (FR-03). */
	@Transactional
	public void setPassword(long id, String newPassword) {
		get(id).setPasswordHash(encoder.encode(newPassword));
	}

	/** FR-110. Bỏ sort client gửi lên: truy vấn đã có ORDER BY, sort lạ sẽ làm hỏng câu JPQL. */
	@Transactional(readOnly = true)
	public Page<User> search(String query, Long roleId, UserStatus status, Pageable pageable) {
		String pattern = "%" + query.strip().toLowerCase(Locale.ROOT) + "%";
		return users.search(pattern, roleId, status, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
	}

	/** FR-110, BR-105: chống tự khoá, chống leo thang và bảo vệ tài khoản ADMIN hoạt động cuối cùng. */
	@Transactional
	public User setStatus(long actorId, long userId, UserStatus status) {
		if (actorId == userId && status == UserStatus.LOCKED) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "Bạn không thể tự khoá tài khoản của chính mình");
		}
		User actor = get(actorId);
		User target = get(userId);
		if (target.getRole().isAdmin() && !actor.getRole().isAdmin()) {
			throw new BusinessException(ErrorCode.FORBIDDEN,
					"Chỉ Quản trị viên mới được khoá hoặc mở khoá tài khoản Quản trị viên");
		}
		if (target.getRole().isAdmin() && target.getStatus() == UserStatus.ACTIVE && status == UserStatus.LOCKED
				&& users.countActiveAdmins() <= 1) {
			throw new BusinessException(ErrorCode.INVALID_STATE,
					"Không thể khoá tài khoản Quản trị viên hoạt động cuối cùng");
		}
		target.setStatus(status);
		return target;
	}

	/** FR-110: sửa thông tin và nhóm người dùng; giữ an toàn đặc quyền và bảo vệ ADMIN cuối cùng. */
	@Transactional
	public User updateUser(long actorId, long userId, String fullName, String phone, long roleId) {
		User actor = get(actorId);
		User target = get(userId);
		RoleEntity newRole = roles.findById(roleId)
			.orElseThrow(() -> BusinessException.invalidField("roleId", "Nhóm người dùng không tồn tại"));

		boolean actorIsAdmin = actor.getRole().isAdmin();
		if (target.getRole().isAdmin() && !actorIsAdmin) {
			throw new BusinessException(ErrorCode.FORBIDDEN,
					"Chỉ Quản trị viên mới được sửa tài khoản thuộc nhóm Quản trị viên");
		}
		if (newRole.isAdmin() && !actorIsAdmin) {
			throw new BusinessException(ErrorCode.FORBIDDEN,
					"Chỉ Quản trị viên mới được gán nhóm Quản trị viên");
		}
		if (target.getRole().isCustomer() != newRole.isCustomer()) {
			throw new BusinessException(ErrorCode.INVALID_STATE,
					"Không thể chuyển đổi giữa tài khoản khách hàng và tài khoản nội bộ");
		}
		if (actorId == userId && !target.getRole().getId().equals(newRole.getId())) {
			if (actorIsAdmin && !newRole.isAdmin()) {
				throw new BusinessException(ErrorCode.INVALID_STATE,
						"Bạn không thể hạ quyền tài khoản của chính mình");
			}
			if (!actorIsAdmin && !permissions.permissionsOfRole(newRole.getId()).contains(PermissionCode.USER_MANAGE)) {
				throw new BusinessException(ErrorCode.INVALID_STATE,
						"Bạn không thể tự đổi sang nhóm làm mất quyền Quản lý người dùng");
			}
		}
		if (target.getRole().isAdmin() && target.getStatus() == UserStatus.ACTIVE && !newRole.isAdmin()
				&& users.countActiveAdmins() <= 1) {
			throw new BusinessException(ErrorCode.INVALID_STATE,
					"Không thể hạ quyền tài khoản Quản trị viên hoạt động cuối cùng");
		}

		target.setFullName(fullName);
		target.setPhone(phone);
		target.setRole(newRole);
		return target;
	}

	/** FR-110: xoá hẳn tài khoản chưa phát sinh dữ liệu liên quan; đã có ràng buộc khoá ngoại thì báo RESOURCE_IN_USE. */
	@Transactional
	public void deleteUser(long actorId, long userId) {
		if (actorId == userId) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "Bạn không thể tự xoá tài khoản của chính mình");
		}
		User actor = get(actorId);
		User target = get(userId);
		if (target.getRole().isAdmin() && !actor.getRole().isAdmin()) {
			throw new BusinessException(ErrorCode.FORBIDDEN,
					"Chỉ Quản trị viên mới được xoá tài khoản Quản trị viên");
		}
		if (target.getRole().isAdmin() && target.getStatus() == UserStatus.ACTIVE && users.countActiveAdmins() <= 1) {
			throw new BusinessException(ErrorCode.INVALID_STATE,
					"Không thể xoá tài khoản Quản trị viên hoạt động cuối cùng");
		}
		try {
			users.delete(target);
			users.flush();
		}
		catch (DataIntegrityViolationException e) {
			throw new BusinessException(ErrorCode.RESOURCE_IN_USE,
					"Tài khoản đã có dữ liệu liên quan nên không xoá được, hãy khoá tài khoản");
		}
	}

	private User create(String email, String password, String fullName, String phone, RoleEntity role) {
		User user = new User();
		user.setEmail(normalize(email));
		user.setPasswordHash(encoder.encode(password));
		user.setFullName(fullName);
		user.setPhone(phone);
		user.setRole(role);
		try {
			return users.saveAndFlush(user);
		}
		catch (DataIntegrityViolationException e) {
			// Bắt lỗi UNIQUE thay vì kiểm tra trước: hai request đăng ký cùng email cùng lúc vẫn ra 409.
			throw new BusinessException(ErrorCode.EMAIL_ALREADY_USED, "Email đã được đăng ký");
		}
	}

	/** BR-100: email không phân biệt hoa thường. */
	private static String normalize(String email) {
		return email.strip().toLowerCase(Locale.ROOT);
	}

}
