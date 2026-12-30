"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useState, type ReactNode } from "react";
import { Brand } from "./auth-shell";
import { FormSkeleton, pillLine, pillPrimary } from "./form";
import { ThemeToggle } from "./theme-toggle";
import UserMenu from "./user-menu";
import { homeOf } from "@/lib/api";
import {
  NAV_GROUPS,
  hasAnyPermission,
  hasPermission,
  requiredPermissionsForPath,
  type PermissionCode,
} from "@/lib/permissions";
import { useCurrentUser } from "@/lib/use-current-user";

/** Biểu tượng nét mảnh (18px) phân biệt trực quan nút điều hướng với nhãn nhóm trên sidebar. */
function NavIcon({
  permission,
  active,
}: {
  permission: PermissionCode;
  active: boolean;
}) {
  const cls = `h-18 w-18 shrink-0 transition-colors ${
    active ? "text-accent" : "text-muted group-hover:text-ink"
  }`;
  const props = {
    viewBox: "0 0 24 24",
    fill: "none",
    stroke: "currentColor",
    strokeWidth: active ? 2 : 1.75,
    strokeLinecap: "round" as const,
    strokeLinejoin: "round" as const,
    className: cls,
    "aria-hidden": true,
  };

  switch (permission) {
    case "BOOKING_MANAGE":
      return (
        <svg {...props}>
          <path d="M3 7a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v3a2 2 0 0 0 0 4v3a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-3a2 2 0 0 0 0-4Z" />
          <path d="M9 5v14" />
        </svg>
      );
    case "REFUND_MANAGE":
      return (
        <svg {...props}>
          <path d="M3 12a9 9 0 1 0 3-6.7L3 8" />
          <path d="M3 3v5h5" />
          <path d="M12 7v5l3 2" />
        </svg>
      );
    case "FLIGHT_MANIFEST_VIEW":
      return (
        <svg {...props}>
          <path d="M9 5H7a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2" />
          <rect x="9" y="3" width="6" height="4" rx="1" />
          <path d="M9 12h6" />
          <path d="M9 16h4" />
        </svg>
      );
    case "FLIGHT_MANAGE":
      return (
        <svg {...props}>
          <path d="M17.8 19.2 16 11l3.5-3.5C21 6 21.5 4 21 3c-1-.5-3 0-4.5 1.5L13 8 4.8 6.2c-.5-.1-.9.1-1.1.5l-.3.5c-.2.5-.1 1 .3 1.3L9 12l-2 3H4l-1 1 3 2 2 3 1-1v-3l3-2 3.5 5.3c.3.4.8.5 1.3.3l.5-.2c.4-.3.6-.7.5-1.2Z" />
        </svg>
      );
    case "AIRPORT_MANAGE":
      return (
        <svg {...props}>
          <path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0Z" />
          <circle cx="12" cy="10" r="3" />
        </svg>
      );
    case "AIRLINE_MANAGE":
      return (
        <svg {...props}>
          <path d="M4 21h16" />
          <path d="M6 21V7l6-4 6 4v14" />
          <path d="M10 11h4" />
          <path d="M10 15h4" />
        </svg>
      );
    case "CABIN_CLASS_MANAGE":
      return (
        <svg {...props}>
          <path d="M7 18v-5a2 2 0 0 1 2-2h6a2 2 0 0 1 2 2v5" />
          <path d="M5 18h14" />
          <path d="M9 11V6a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v5" />
        </svg>
      );
    case "FARE_FAMILY_MANAGE":
      return (
        <svg {...props}>
          <rect x="3" y="5" width="18" height="14" rx="2" />
          <path d="M3 10h18" />
          <path d="M7 15h4" />
        </svg>
      );
    case "VOUCHER_MANAGE":
      return (
        <svg {...props}>
          <path d="M20.59 13.41 13.42 20.58a2 2 0 0 1-2.83 0L2 12V2h10l8.59 8.59a2 2 0 0 1 0 2.82Z" />
          <circle cx="7" cy="7" r="1.5" />
        </svg>
      );
    case "REPORT_VIEW":
      return (
        <svg {...props}>
          <path d="M3 3v18h18" />
          <path d="M7 15v3" />
          <path d="M12 11v7" />
          <path d="M17 7v11" />
        </svg>
      );
    case "USER_MANAGE":
      return (
        <svg {...props}>
          <circle cx="12" cy="8" r="4" />
          <path d="M4 20a8 8 0 0 1 16 0" />
        </svg>
      );
    case "ROLE_MANAGE":
      return (
        <svg {...props}>
          <circle cx="9" cy="8" r="3.5" />
          <path d="M2.5 19a6.5 6.5 0 0 1 13 0" />
          <circle cx="17.5" cy="9.5" r="2.5" />
          <path d="M16.5 14.5a5 5 0 0 1 5 4.5" />
        </svg>
      );
    case "PERMISSION_MANAGE":
      return (
        <svg {...props}>
          <path d="M12 3 4 7v5c0 5 3.5 8.5 8 9 4.5-.5 8-4 8-9V7l-8-4Z" />
          <path d="m9 12 2 2 4-4" />
        </svg>
      );
    case "SETTINGS_MANAGE":
      return (
        <svg {...props}>
          <path d="M4 6h16" />
          <circle cx="9" cy="6" r="2" />
          <path d="M4 12h16" />
          <circle cx="15" cy="12" r="2" />
          <path d="M4 18h16" />
          <circle cx="10" cy="18" r="2" />
        </svg>
      );
  }
}

/**
 * Khung quản trị thống nhất (spec §3.8): thanh đầu trang gọn, sidebar phân nhóm bên trái tự ẩn/hiện theo
 * `user.permissions` (thu gọn thành drawer trên màn hình nhỏ), và lớp chặn truy cập khi người dùng mở trực tiếp
 * URL không có quyền.
 */
export default function WorkspaceShell({
  requiredPermission,
  children,
}: {
  requiredPermission?: PermissionCode | readonly PermissionCode[];
  children: ReactNode;
}) {
  const pathname = usePathname();
  const user = useCurrentUser();
  const [drawerOpen, setDrawerOpen] = useState(false);

  const effectivePermissions =
    requiredPermission === undefined
      ? requiredPermissionsForPath(pathname)
      : Array.isArray(requiredPermission)
        ? requiredPermission
        : [requiredPermission];

  useEffect(() => {
    if (!drawerOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setDrawerOpen(false);
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [drawerOpen]);

  const visibleGroups = NAV_GROUPS.map((group) => ({
    ...group,
    items: group.items.filter((item) => hasPermission(user, item.permission)),
  })).filter((group) => group.items.length > 0);

  const isLoaded = user !== undefined;
  const hasAccess =
    user !== null &&
    user !== undefined &&
    !user.customer &&
    (!effectivePermissions || hasAnyPermission(user, effectivePermissions));

  const renderNav = (onSelect?: () => void) => (
    <nav aria-label="Điều hướng quản trị" className="grid gap-14 p-14">
      {visibleGroups.length === 0 ? (
        <p className="px-10 py-8 text-caption text-muted">
          Tài khoản chưa được cấp chức năng nội bộ nào.
        </p>
      ) : (
        visibleGroups.map((group, idx) => (
          <div
            key={group.key}
            className={`grid gap-6 ${idx > 0 ? "border-t border-line pt-14" : ""}`}
          >
            <p className="select-none px-10 text-[11px] leading-[16px] font-semibold tracking-[0.08em] text-muted uppercase">
              {group.title}
            </p>
            <div className="grid gap-4">
              {group.items.map((item) => {
                const active =
                  pathname === item.href ||
                  pathname.startsWith(`${item.href}/`);
                return (
                  <Link
                    key={item.href}
                    href={item.href}
                    onClick={onSelect}
                    aria-current={active ? "page" : undefined}
                    className={`group flex items-center gap-10 rounded-inner border px-10 py-8 text-caption transition-all duration-150 ${
                      active
                        ? "border-accent/30 bg-accent-soft font-bold text-accent shadow-card"
                        : "border-transparent bg-transparent font-medium text-ink-2 hover:border-line hover:bg-paper hover:text-ink"
                    }`}
                  >
                    <NavIcon permission={item.permission} active={active} />
                    <span className="min-w-0 flex-1 truncate">
                      {item.label}
                    </span>
                    <span
                      aria-hidden="true"
                      className={`text-badge leading-none transition-opacity ${
                        active
                          ? "text-accent opacity-80"
                          : "text-muted opacity-0 group-hover:opacity-70"
                      }`}
                    >
                      ›
                    </span>
                  </Link>
                );
              })}
            </div>
          </div>
        ))
      )}
    </nav>
  );

  return (
    <div className="min-h-dvh bg-paper text-ink">
      {/* Đầu trang gọn */}
      <div className="sticky top-0 z-20 border-b border-line bg-paper print:hidden">
        <header className="flex h-58 items-center justify-between gap-16 px-16 sm:px-24">
          <div className="flex items-center gap-12">
            {user && !user.customer && (
              <button
                type="button"
                aria-label="Mở menu điều hướng"
                aria-expanded={drawerOpen}
                onClick={() => setDrawerOpen((v) => !v)}
                className="inline-flex h-36 w-36 items-center justify-center rounded-inner border border-line bg-surface text-ink transition-colors hover:bg-tint lg:hidden"
              >
                <span aria-hidden="true" className="text-nav leading-none">
                  ☰
                </span>
              </button>
            )}
            <Brand />
            {user && !user.customer && (
              <span className="hidden items-center gap-8 border-l border-line pl-12 text-caption font-medium text-muted select-none sm:inline-flex">
                <span
                  aria-hidden="true"
                  className="h-6 w-6 rounded-full bg-accent"
                />
                {user.roleName}
              </span>
            )}
          </div>

          <div className="flex items-center gap-12">
            <ThemeToggle />
            {user === undefined ? (
              <span className="min-w-120" aria-hidden="true" />
            ) : user === null ? (
              <Link href="/login" className={pillLine}>
                Đăng nhập
              </Link>
            ) : (
              <UserMenu user={user} className={pillLine} />
            )}
          </div>
        </header>
      </div>

      {/* Drawer di động */}
      {drawerOpen && user && !user.customer && (
        <div
          className="fixed inset-0 z-30 flex lg:hidden print:hidden"
          role="dialog"
          aria-modal="true"
          aria-label="Menu điều hướng quản trị"
        >
          <div
            className="fixed inset-0 bg-deep-ink/45 backdrop-blur-xs"
            onClick={() => setDrawerOpen(false)}
          />
          <aside className="relative z-10 flex w-268 max-w-[85vw] flex-col overflow-y-auto border-r border-line bg-surface shadow-card-hover">
            <div className="flex items-center justify-between border-b border-line px-16 py-12">
              <span className="inline-flex items-center gap-8 text-caption font-semibold text-muted select-none">
                <span
                  aria-hidden="true"
                  className="h-6 w-6 rounded-full bg-accent"
                />
                {user.roleName}
              </span>
              <button
                type="button"
                onClick={() => setDrawerOpen(false)}
                aria-label="Đóng menu"
                className="rounded-inner px-8 py-4 text-caption font-bold text-muted hover:bg-tint hover:text-ink"
              >
                ✕
              </button>
            </div>
            {renderNav(() => setDrawerOpen(false))}
          </aside>
        </div>
      )}

      {/* Bố cục chính: sidebar trái + nội dung */}
      <div
        className={
          user && !user.customer
            ? "lg:grid lg:grid-cols-[260px_minmax(0,1fr)]"
            : ""
        }
      >
        {user && !user.customer && (
          <aside className="hidden border-r border-line bg-surface lg:sticky lg:top-58 lg:block lg:h-[calc(100dvh-58px)] lg:overflow-y-auto print:hidden">
            {renderNav()}
          </aside>
        )}

        <main className="min-w-0 px-16 pt-22 pb-80 sm:px-32 lg:px-38">
          <div className="mx-auto grid max-w-page gap-28">
            {!isLoaded ? (
              <div className="grid gap-16">
                <h1 className="sr-only">Đang tải trang làm việc</h1>
                <FormSkeleton rows={3} />
              </div>
            ) : !hasAccess ? (
              <section role="alert" className="card grid max-w-560 gap-16 p-24">
                <div className="grid gap-8">
                  <p className="text-badge font-bold tracking-wider text-danger uppercase">
                    403 — Từ chối truy cập
                  </p>
                  <h1 className="text-heading font-bold">
                    Không có quyền truy cập.
                  </h1>
                  <p className="text-caption text-muted">
                    {user === null
                      ? "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại để tiếp tục."
                      : user.customer
                        ? "Khu vực này chỉ dành cho nhân sự vận hành và quản trị của SkyLine."
                        : `Nhóm "${user.roleName}" hiện không được cấp quyền truy cập màn hình này. Hãy liên hệ Quản trị viên nếu bạn cần bổ sung quyền.`}
                  </p>
                </div>
                <div className="flex flex-wrap gap-12">
                  <Link
                    href={user ? homeOf(user) : "/login"}
                    className={pillPrimary}
                  >
                    {user
                      ? user.customer
                        ? "Về đặt chỗ của tôi"
                        : "Về trang làm việc hợp lệ"
                      : "Đăng nhập"}
                  </Link>
                  <Link href="/" className={pillLine}>
                    Về trang chủ
                  </Link>
                </div>
              </section>
            ) : (
              children
            )}
          </div>
        </main>
      </div>
    </div>
  );
}
