import type { User } from "./api";

export type PermissionCode =
  | "USER_MANAGE"
  | "ROLE_MANAGE"
  | "PERMISSION_MANAGE"
  | "SETTINGS_MANAGE"
  | "AIRPORT_MANAGE"
  | "AIRLINE_MANAGE"
  | "CABIN_CLASS_MANAGE"
  | "FARE_FAMILY_MANAGE"
  | "FLIGHT_MANAGE"
  | "VOUCHER_MANAGE"
  | "REPORT_VIEW"
  | "BOOKING_MANAGE"
  | "REFUND_MANAGE"
  | "FLIGHT_MANIFEST_VIEW";

export type NavItem = {
  href: string;
  label: string;
  /** Quyền hiển thị mục này trên sidebar. */
  permission: PermissionCode;
  /**
   * Danh sách quyền hợp lệ để mở route (ngữ nghĩa OR, khớp @RequirePermission ở backend).
   * Mặc định chỉ gồm `[permission]`.
   */
  accessPermissions?: readonly PermissionCode[];
};

export type NavGroup = {
  key: "OPERATIONS" | "CATALOG" | "BUSINESS" | "ADMINISTRATION";
  title: string;
  items: readonly NavItem[];
};

/**
 * Danh sách màn hình nội bộ theo nhóm trên sidebar thống nhất (spec §3.8).
 * Thứ tự này cũng quyết định trang mặc định đầu tiên sau đăng nhập cho từng tài khoản nội bộ.
 */
export const NAV_GROUPS: readonly NavGroup[] = [
  {
    key: "OPERATIONS",
    title: "Vận hành",
    items: [
      { href: "/staff/bookings", label: "Đặt chỗ", permission: "BOOKING_MANAGE" },
      { href: "/staff/refunds", label: "Yêu cầu hoàn", permission: "REFUND_MANAGE" },
      {
        href: "/staff/flights",
        label: "Hành khách chuyến bay",
        permission: "FLIGHT_MANIFEST_VIEW",
        // FlightController cho phép cả FLIGHT_MANIFEST_VIEW và FLIGHT_MANAGE xem danh sách & manifest hành khách.
        accessPermissions: ["FLIGHT_MANIFEST_VIEW", "FLIGHT_MANAGE"],
      },
    ],
  },
  {
    key: "CATALOG",
    title: "Danh mục & Lịch bay",
    items: [
      { href: "/admin/flights", label: "Quản lý chuyến bay", permission: "FLIGHT_MANAGE" },
      { href: "/admin/airports", label: "Sân bay", permission: "AIRPORT_MANAGE" },
      { href: "/admin/airlines", label: "Hãng bay", permission: "AIRLINE_MANAGE" },
      { href: "/admin/cabin-classes", label: "Hạng ghế", permission: "CABIN_CLASS_MANAGE" },
      { href: "/admin/fare-families", label: "Gói giá", permission: "FARE_FAMILY_MANAGE" },
    ],
  },
  {
    key: "BUSINESS",
    title: "Kinh doanh",
    items: [
      { href: "/admin/vouchers", label: "Voucher", permission: "VOUCHER_MANAGE" },
      { href: "/admin/reports", label: "Báo cáo", permission: "REPORT_VIEW" },
    ],
  },
  {
    key: "ADMINISTRATION",
    title: "Quản trị",
    items: [
      { href: "/admin/users", label: "Người dùng", permission: "USER_MANAGE" },
      { href: "/admin/groups", label: "Nhóm người dùng", permission: "ROLE_MANAGE" },
      { href: "/admin/permissions", label: "Phân quyền", permission: "PERMISSION_MANAGE" },
      { href: "/admin/settings", label: "Tham số", permission: "SETTINGS_MANAGE" },
    ],
  },
];

const ALL_ITEMS: readonly NavItem[] = NAV_GROUPS.flatMap((g) => g.items);

export function hasPermission(
  user: User | null | undefined,
  permission: PermissionCode,
): boolean {
  if (!user || user.customer) return false;
  return user.permissions.includes(permission);
}

export function hasAnyPermission(
  user: User | null | undefined,
  permissions: readonly PermissionCode[],
): boolean {
  return permissions.some((p) => hasPermission(user, p));
}

/** Trang làm việc hợp lệ đầu tiên trên sidebar theo quyền của tài khoản nội bộ. */
export function firstAllowedRoute(user: User | null | undefined): string {
  if (!user) return "/login";
  if (user.customer) return "/bookings";
  const first = ALL_ITEMS.find((item) => hasPermission(user, item.permission));
  return first ? first.href : "/account";
}

/**
 * Suy ra danh sách quyền hợp lệ (ngữ nghĩa OR) từ đường dẫn hiện tại (khớp cả trang con như /admin/flights/123
 * hoặc /staff/flights/12/passengers).
 */
export function requiredPermissionsForPath(
  pathname: string,
): readonly PermissionCode[] | undefined {
  const hit = ALL_ITEMS.find(
    (item) => pathname === item.href || pathname.startsWith(`${item.href}/`),
  );
  if (!hit) return undefined;
  return hit.accessPermissions ?? [hit.permission];
}

export function canAccessPath(
  user: User | null | undefined,
  pathname: string,
): boolean {
  if (!user || user.customer) return false;
  const required = requiredPermissionsForPath(pathname);
  return !required || hasAnyPermission(user, required);
}
