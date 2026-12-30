"use client";

import { useRef, useState } from "react";
import { AdminPage, tableBox, td, th } from "../admin-ui";
import { FormSkeleton, Notice } from "@/components/form";
import { errorText } from "@/lib/admin";
import { apiFetch, type ApiError, type Schemas } from "@/lib/api";
import { useApi } from "@/lib/use-api";
import { useCurrentUser } from "@/lib/use-current-user";

type Matrix = Schemas["PermissionMatrixResponse"];
type PermissionCode = Schemas["UpdatePermissionRequest"]["permissionCode"];

export default function PermissionMatrix() {
  const currentUser = useCurrentUser();
  const res = useApi<Matrix>("/admin/permissions");

  // Bản ghi lạc quan theo ô `${roleId}:${permissionCode}`, tránh copy props/data vào state bằng useEffect.
  const [overrides, setOverrides] = useState<Record<string, boolean>>({});
  const [savingKeys, setSavingKeys] = useState<Record<string, boolean>>({});
  const seqRef = useRef<Record<string, number>>({});
  const [error, setError] = useState<string | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);

  const matrix = res && "data" in res ? res.data : null;

  const actorIsAdmin = matrix
    ? matrix.roles.some((r) => r.admin && r.id === currentUser?.roleId)
    : false;

  const togglePermission = async (
    roleId: number,
    permissionCode: PermissionCode,
    nextGranted: boolean,
  ) => {
    if (!matrix) return;
    const key = `${roleId}:${permissionCode}`;
    if (savingKeys[key]) return;

    const seq = (seqRef.current[key] ?? 0) + 1;
    seqRef.current[key] = seq;

    setError(null);
    setStatusMessage(null);
    setSavingKeys((prev) => ({ ...prev, [key]: true }));

    const hadOverride = Object.prototype.hasOwnProperty.call(overrides, key);
    const prevValue = overrides[key];
    setOverrides((prev) => ({ ...prev, [key]: nextGranted }));

    try {
      await apiFetch("/admin/permissions", {
        method: "PUT",
        body: {
          roleId,
          permissionCode,
          granted: nextGranted,
        } satisfies Schemas["UpdatePermissionRequest"],
      });
      setStatusMessage("Đã lưu thay đổi phân quyền.");
    } catch (err: unknown) {
      if (seqRef.current[key] === seq) {
        setOverrides((prev) => {
          const next = { ...prev };
          if (hadOverride) next[key] = prevValue;
          else delete next[key];
          return next;
        });
      }
      setError(errorText(err as ApiError) || "Không thể cập nhật phân quyền.");
    } finally {
      if (seqRef.current[key] === seq) {
        setSavingKeys((prev) => {
          const next = { ...prev };
          delete next[key];
          return next;
        });
      }
    }
  };

  return (
    <AdminPage requiredPermission="PERMISSION_MANAGE">
      <div className="flex flex-wrap items-end justify-between gap-16">
        <div>
          <h1 className="text-heading-lg font-bold">Phân quyền.</h1>
          <p className="mt-4 text-caption text-muted">
            Cấp hoặc thu hồi quyền truy cập từng màn hình cho các nhóm người
            dùng nội bộ.
          </p>
        </div>
        {statusMessage && (
          <p role="status" className="text-caption font-semibold text-ok">
            {statusMessage}
          </p>
        )}
      </div>

      {error && <Notice>{error}</Notice>}

      {res === undefined && !matrix ? (
        <FormSkeleton rows={5} />
      ) : res && "error" in res ? (
        <Notice>{res.error.detail}</Notice>
      ) : matrix ? (
        <div className="grid gap-12">
          <div className={tableBox}>
            <table
              aria-label="Ma trận phân quyền"
              className="w-full border-collapse"
            >
              <thead>
                <tr>
                  <th
                    className={`${th} sticky left-0 z-10 min-w-220 border-r border-line bg-tint`}
                  >
                    Chức năng
                  </th>
                  <th
                    className={`${th} min-w-160 border-r border-line bg-tint`}
                  >
                    Màn hình
                  </th>
                  {matrix.roles.map((role) => (
                    <th key={role.id} className={`${th} min-w-132 text-center`}>
                      <div className="grid justify-items-center gap-2">
                        <span className="font-bold text-ink">{role.name}</span>
                        <span className="font-mono text-badge font-normal text-muted">
                          {role.code}
                        </span>
                      </div>
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {matrix.permissions.map((perm) => (
                  <tr key={perm.code}>
                    <td
                      className={`${td} sticky left-0 z-10 border-r border-line bg-surface font-semibold text-ink`}
                    >
                      {perm.name}
                    </td>
                    <td
                      className={`${td} border-r border-line text-muted whitespace-nowrap`}
                    >
                      {perm.screenName}
                    </td>
                    {matrix.roles.map((role) => {
                      const cellKey = `${role.id}:${perm.code}`;
                      const checked =
                        overrides[cellKey] ??
                        role.permissions.includes(perm.code);
                      const lockedCore = role.admin && perm.lockedForAdmin;
                      const adminReadonlyForDelegate =
                        role.admin && !actorIsAdmin;
                      const cannotManageMissingPerm =
                        !actorIsAdmin &&
                        !currentUser?.permissions.includes(perm.code);
                      const cannotSelfRevoke =
                        !actorIsAdmin &&
                        checked &&
                        role.id === currentUser?.roleId &&
                        perm.code === "PERMISSION_MANAGE";

                      const disabled =
                        lockedCore ||
                        adminReadonlyForDelegate ||
                        cannotManageMissingPerm ||
                        cannotSelfRevoke ||
                        Boolean(savingKeys[cellKey]);

                      const lockTitle = lockedCore
                        ? "Quyền quản trị cốt lõi của Quản trị viên không thể bỏ tick"
                        : adminReadonlyForDelegate
                          ? "Chỉ Quản trị viên mới được chỉnh sửa cột Quản trị viên"
                          : cannotManageMissingPerm
                            ? "Bạn không thể cấp hoặc thu hồi quyền mà chính mình không có"
                            : cannotSelfRevoke
                              ? "Không thể tự tước quyền Phân quyền khỏi nhóm của chính mình"
                              : undefined;

                      return (
                        <td
                          key={role.id}
                          className={`${td} text-center align-middle`}
                        >
                          <label
                            title={lockTitle}
                            className={`inline-flex items-center justify-center gap-4 ${
                              disabled ? "cursor-not-allowed opacity-70" : "cursor-pointer"
                            }`}
                          >
                            <input
                              type="checkbox"
                              aria-label={`${perm.name} — ${role.name}`}
                              checked={checked}
                              disabled={disabled}
                              onChange={(e) =>
                                togglePermission(
                                  role.id,
                                  perm.code as PermissionCode,
                                  e.target.checked,
                                )
                              }
                              className="h-16 w-16 accent-accent"
                            />
                            {lockedCore && (
                              <span
                                aria-label="Quyền bị khoá"
                                className="text-badge leading-none"
                              >
                                🔒
                              </span>
                            )}
                          </label>
                        </td>
                      );
                    })}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p className="text-caption text-muted">
            Tick để cấp chức năng cho nhóm; thay đổi áp dụng ngay ở lần tải
            trang tiếp theo của tài khoản thuộc nhóm. Danh sách chức năng do
            người phát triển tạo, không thêm/xóa trên giao diện.
          </p>
        </div>
      ) : null}
    </AdminPage>
  );
}
