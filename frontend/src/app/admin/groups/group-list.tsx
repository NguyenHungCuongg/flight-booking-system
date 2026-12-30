"use client";

import { useState, type FormEvent } from "react";
import {
  AdminModal,
  AdminPage,
  ConfirmModal,
  tableBox,
  td,
  th,
} from "../admin-ui";
import {
  Field,
  FormSkeleton,
  Notice,
  pillLine,
  pillPrimary,
  textLink,
} from "@/components/form";
import { errorText } from "@/lib/admin";
import { apiFetch, type ApiError, type Schemas } from "@/lib/api";
import { useApi } from "@/lib/use-api";
import { useCurrentUser } from "@/lib/use-current-user";

type RoleItem = Schemas["RoleResponse"];

export default function GroupList() {
  const currentUser = useCurrentUser();
  const [version, setVersion] = useState(0);
  const rolesRes = useApi<RoleItem[]>("/admin/roles", version);

  const [createOpen, setCreateOpen] = useState(false);
  const [editTarget, setEditTarget] = useState<RoleItem | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<RoleItem | null>(null);

  const [actionError, setActionError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const reload = () => setVersion((v) => v + 1);

  const actorIsAdmin =
    rolesRes && "data" in rolesRes
      ? rolesRes.data.some((r) => r.admin && r.id === currentUser?.roleId)
      : currentUser?.roleCode === "ADMIN";

  const handleCreate = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    setActionError(null);
    setLoading(true);
    const fd = new FormData(e.currentTarget);
    const code = (fd.get("code") as string)?.trim().toUpperCase();
    const name = (fd.get("name") as string)?.trim();
    const description = (fd.get("description") as string)?.trim() || undefined;

    try {
      await apiFetch("/admin/roles", {
        method: "POST",
        body: { code, name, description } satisfies Schemas["CreateRoleRequest"],
      });
      setCreateOpen(false);
      reload();
    } catch (err: unknown) {
      setActionError(errorText(err as ApiError) || "Không thể tạo nhóm người dùng.");
    } finally {
      setLoading(false);
    }
  };

  const handleUpdate = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    if (!editTarget) return;
    setActionError(null);
    setLoading(true);
    const fd = new FormData(e.currentTarget);
    const name = (fd.get("name") as string)?.trim();
    const description = (fd.get("description") as string)?.trim() || undefined;

    try {
      await apiFetch(`/admin/roles/${editTarget.id}`, {
        method: "PUT",
        body: { name, description } satisfies Schemas["UpdateRoleRequest"],
      });
      setEditTarget(null);
      reload();
    } catch (err: unknown) {
      setActionError(
        errorText(err as ApiError) || "Không thể cập nhật nhóm người dùng.",
      );
    } finally {
      setLoading(false);
    }
  };

  const handleDelete = async () => {
    if (!deleteTarget) return;
    setActionError(null);
    setLoading(true);
    try {
      await apiFetch(`/admin/roles/${deleteTarget.id}`, { method: "DELETE" });
      setDeleteTarget(null);
      reload();
    } catch (err: unknown) {
      setActionError(errorText(err as ApiError) || "Không thể xoá nhóm người dùng.");
      setDeleteTarget(null);
    } finally {
      setLoading(false);
    }
  };

  return (
    <AdminPage requiredPermission="ROLE_MANAGE">
      <div className="flex flex-wrap items-center justify-between gap-16">
        <div>
          <h1 className="text-heading-lg font-bold">Nhóm người dùng.</h1>
          <p className="mt-4 text-caption text-muted">
            Quản lý các nhóm nhân sự nội bộ dùng cho ma trận phân quyền. Nhóm
            Khách hàng được tách riêng cho tài khoản đặt vé công khai.
          </p>
        </div>
        <button
          type="button"
          onClick={() => {
            setActionError(null);
            setCreateOpen(true);
          }}
          className={pillPrimary}
        >
          + Thêm nhóm người dùng
        </button>
      </div>

      {actionError && !createOpen && !editTarget && (
        <Notice>{actionError}</Notice>
      )}

      {rolesRes === undefined ? (
        <FormSkeleton rows={3} />
      ) : "error" in rolesRes ? (
        <Notice>{rolesRes.error.detail}</Notice>
      ) : rolesRes.data.length === 0 ? (
        <p className="text-muted">Chưa có nhóm người dùng nào.</p>
      ) : (
        <div className={tableBox}>
          <table
            aria-label="Danh sách nhóm người dùng"
            className="w-full border-collapse"
          >
            <thead>
              <tr>
                <th className={th}>Tên nhóm</th>
                <th className={th}>Mã nhóm</th>
                <th className={th}>Mô tả</th>
                <th className={th}>Số tài khoản</th>
                <th className={th}>Phân loại</th>
                <th className={th}>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {rolesRes.data.map((r) => {
                const canEdit = !r.admin || actorIsAdmin;
                const canDelete = !r.system;
                return (
                  <tr key={r.id}>
                    <td className={`${td} font-bold`}>{r.name}</td>
                    <td className={`${td} font-mono text-ink-2`}>{r.code}</td>
                    <td className={`${td} text-muted`}>
                      {r.description || "—"}
                    </td>
                    <td className={`${td} font-semibold`}>{r.userCount}</td>
                    <td className={td}>
                      {r.system ? (
                        <span className="inline-block rounded-badge bg-tint px-8 py-2 text-badge font-bold text-ink-2">
                          Mặc định
                        </span>
                      ) : (
                        <span className="inline-block rounded-badge bg-accent-soft px-8 py-2 text-badge font-bold text-accent">
                          Tuỳ chỉnh
                        </span>
                      )}
                    </td>
                    <td className={`${td} space-x-16 whitespace-nowrap`}>
                      {canEdit ? (
                        <button
                          type="button"
                          onClick={() => {
                            setActionError(null);
                            setEditTarget(r);
                          }}
                          className={textLink}
                        >
                          Sửa
                        </button>
                      ) : (
                        <span className="text-caption text-muted">
                          (Chỉ Quản trị viên)
                        </span>
                      )}
                      {canDelete && (
                        <button
                          type="button"
                          onClick={() => {
                            setActionError(null);
                            setDeleteTarget(r);
                          }}
                          className={`${textLink} text-muted hover:text-ink`}
                        >
                          Xoá
                        </button>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {/* Modal tạo nhóm mới */}
      <AdminModal
        title="Thêm nhóm người dùng mới"
        isOpen={createOpen}
        onClose={() => setCreateOpen(false)}
      >
        <form onSubmit={handleCreate} className="grid gap-16">
          {actionError && <Notice>{actionError}</Notice>}
          <Field
            label="Mã nhóm"
            name="code"
            required
            maxLength={50}
            pattern="^[A-Za-z0-9_]{2,50}$"
            invalidMessage="Mã nhóm gồm 2–50 ký tự chữ không dấu, số hoặc dấu gạch dưới."
            placeholder="VD: PROMO_MGR, ACCOUNTANT"
            hint="Chữ in hoa không dấu, số và dấu gạch dưới (_). Không đổi được sau khi tạo."
          />
          <Field
            label="Tên nhóm hiển thị"
            name="name"
            required
            maxLength={100}
            placeholder="VD: Quản lý khuyến mãi"
          />
          <Field
            label="Mô tả"
            name="description"
            maxLength={255}
            placeholder="Mô tả phạm vi công việc của nhóm..."
          />
          <div className="mt-11 flex justify-end gap-11">
            <button
              type="button"
              onClick={() => setCreateOpen(false)}
              className={pillLine}
              disabled={loading}
            >
              Huỷ
            </button>
            <button type="submit" className={pillPrimary} disabled={loading}>
              {loading ? "Đang tạo..." : "Tạo nhóm"}
            </button>
          </div>
        </form>
      </AdminModal>

      {/* Modal sửa nhóm */}
      <AdminModal
        title={`Sửa nhóm ${editTarget?.name ?? ""}`}
        isOpen={editTarget !== null}
        onClose={() => setEditTarget(null)}
      >
        <form onSubmit={handleUpdate} className="grid gap-16">
          {actionError && <Notice>{actionError}</Notice>}
          <div className="grid gap-4">
            <span className="text-caption font-bold">
              Mã nhóm (không thể đổi)
            </span>
            <p className="font-mono text-caption text-muted">
              {editTarget?.code}
            </p>
          </div>
          <Field
            label="Tên nhóm hiển thị"
            name="name"
            required
            maxLength={100}
            defaultValue={editTarget?.name ?? ""}
          />
          <Field
            label="Mô tả"
            name="description"
            maxLength={255}
            defaultValue={editTarget?.description ?? ""}
          />
          <div className="mt-11 flex justify-end gap-11">
            <button
              type="button"
              onClick={() => setEditTarget(null)}
              className={pillLine}
              disabled={loading}
            >
              Huỷ
            </button>
            <button type="submit" className={pillPrimary} disabled={loading}>
              {loading ? "Đang lưu..." : "Lưu thay đổi"}
            </button>
          </div>
        </form>
      </AdminModal>

      {/* Modal xác nhận xoá nhóm */}
      <ConfirmModal
        title={`Xoá nhóm "${deleteTarget?.name}"?`}
        message={`Bạn có chắc muốn xoá nhóm ${deleteTarget?.name} (${deleteTarget?.code})? Nhóm đang còn tài khoản sẽ không thể xoá cho đến khi chuyển hết tài khoản sang nhóm khác.`}
        confirmLabel="Xoá nhóm"
        isOpen={deleteTarget !== null}
        isLoading={loading}
        onConfirm={handleDelete}
        onClose={() => setDeleteTarget(null)}
      />
    </AdminPage>
  );
}
