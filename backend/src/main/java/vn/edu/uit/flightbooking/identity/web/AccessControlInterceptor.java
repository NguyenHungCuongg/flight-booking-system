package vn.edu.uit.flightbooking.identity.web;

import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import vn.edu.uit.flightbooking.common.BusinessException;
import vn.edu.uit.flightbooking.common.CurrentUser;
import vn.edu.uit.flightbooking.common.ErrorCode;
import vn.edu.uit.flightbooking.common.PermissionCode;
import vn.edu.uit.flightbooking.common.RequirePermission;
import vn.edu.uit.flightbooking.identity.domain.AccountService;
import vn.edu.uit.flightbooking.identity.domain.PermissionService;
import vn.edu.uit.flightbooking.identity.domain.UserAccessState;
import vn.edu.uit.flightbooking.identity.domain.UserStatus;

/**
 * Kiểm soát truy cập sống theo DB ở mỗi request đã đăng nhập (BR-102, spec §3.7):
 * <ol>
 *   <li>Tài khoản bị khoá mất hiệu lực ngay ở request kế tiếp (huỷ session, trả 401 ACCOUNT_LOCKED).</li>
 *   <li>Mọi endpoint nội bộ ({@code /api/staff/**}, {@code /api/admin/**}) đọc {@code role_id} và tập quyền hiện hành
 *       từ DB (không tin bản chụp cũ trong session) rồi đối chiếu với {@link RequirePermission} (mặc định từ chối nếu
 *       endpoint quên gắn annotation).</li>
 * </ol>
 */
@Component
class AccessControlInterceptor implements HandlerInterceptor, WebMvcConfigurer {

	private final AccountService accounts;

	private final PermissionService permissions;

	AccessControlInterceptor(AccountService accounts, PermissionService permissions) {
		this.accounts = accounts;
		this.permissions = permissions;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(this).addPathPatterns("/api/**");
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		String path = request.getRequestURI();
		if (authentication == null) {
			return true;
		}
		if (!(authentication.getPrincipal() instanceof CurrentUser user)) {
			if (isInternalPath(path)) {
				throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này");
			}
			return true;
		}

		UserAccessState state = accounts.findAccessState(user.id()).orElse(null);
		if (state == null || state.status() != UserStatus.ACTIVE) {
			HttpSession session = request.getSession(false);
			if (session != null) {
				session.invalidate();
			}
			SecurityContextHolder.clearContext();
			throw new BusinessException(ErrorCode.ACCOUNT_LOCKED, "Tài khoản đã bị khoá");
		}

		if (isInternalPath(path)) {
			if (state.customer()) {
				throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này");
			}
			if (handler instanceof HandlerMethod hm) {
				RequirePermission required = findRequirement(hm);
				if (required == null || required.value().length == 0) {
					throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này");
				}
				Set<PermissionCode> granted = permissions.permissionsOfRole(state.roleId());
				boolean allowed = false;
				for (PermissionCode code : required.value()) {
					if (granted.contains(code)) {
						allowed = true;
						break;
					}
				}
				if (!allowed) {
					throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này");
				}
			}
		}

		return true;
	}

	private static boolean isInternalPath(String path) {
		return path != null && (path.startsWith("/api/staff/") || path.startsWith("/api/admin/")
				|| path.equals("/api/staff") || path.equals("/api/admin"));
	}

	private static RequirePermission findRequirement(HandlerMethod hm) {
		RequirePermission methodAnn = hm.getMethodAnnotation(RequirePermission.class);
		if (methodAnn != null) {
			return methodAnn;
		}
		return hm.getBeanType().getAnnotation(RequirePermission.class);
	}

}
