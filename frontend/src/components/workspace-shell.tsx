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
    <nav aria-label="Điều hướng quản trị" className="grid gap-16 p-14">
      {visibleGroups.length === 0 ? (
        <p className="px-10 py-8 text-caption text-muted">
          Tài khoản chưa được cấp chức năng nội bộ nào.
        </p>
      ) : (
        visibleGroups.map((group) => (
          <div key={group.key} className="grid gap-4">
            <p className="px-12 pt-4 pb-4 text-badge font-bold tracking-wider text-muted uppercase">
              {group.title}
            </p>
            <div className="grid gap-2">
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
                    className={`rounded-inner px-12 py-8 text-caption transition-colors duration-150 ${
                      active
                        ? "bg-accent-soft font-bold text-accent"
                        : "font-semibold text-ink-2 hover:bg-tint hover:text-ink"
                    }`}
                  >
                    {item.label}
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
              <span className="hidden rounded-badge bg-tint px-10 py-3 text-badge font-bold text-ink-2 sm:inline-block">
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
              <span className="text-caption font-bold text-ink">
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
            ? "lg:grid lg:grid-cols-[248px_minmax(0,1fr)]"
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
