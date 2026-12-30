package vn.edu.uit.flightbooking.common;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Khai báo quyền chức năng cho endpoint nội bộ ({@code /api/staff/**}, {@code /api/admin/**}).
 * Khi liệt kê nhiều mã quyền, chỉ cần tài khoản sở hữu ít nhất một quyền trong danh sách (ngữ nghĩa OR).
 */
@Target({ ElementType.METHOD, ElementType.TYPE })
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequirePermission {

	PermissionCode[] value();

}
