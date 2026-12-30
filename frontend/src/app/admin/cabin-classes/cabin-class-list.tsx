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
  SelectField,
  pillLine,
  pillPrimary,
  textLink,
} from "@/components/form";
import { apiFetch, type ApiError, type Schemas } from "@/lib/api";
import { errorText } from "@/lib/admin";
import { invalidateCabinClassesCache } from "@/lib/cabin-classes";
import { useApi } from "@/lib/use-api";

type CabinClass = Schemas["CabinClassResponse"];

const norm = (s: string) =>
  s
    .toLowerCase()
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/đ/g, "d")
    .trim();

export default function CabinClassList() {
  const [version, setVersion] = useState(0);
  const cabinsRes = useApi<CabinClass[]>("/admin/cabin-classes", version);

  const [keyword, setKeyword] = useState("");
  const [statusFilter, setStatusFilter] = useState<"all" | "active" | "inactive">("all");

  const [modalState, setModalState] = useState<{
    mode: "create" | "edit";
    cabin?: CabinClass;
  } | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<CabinClass | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const reload = () => {
    invalidateCabinClassesCache();
    setVersion((v) => v + 1);
  };

  const handleSave = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    setActionError(null);
    setLoading(true);

    const fd = new FormData(e.currentTarget);
    const code = (fd.get("code") as string)?.toUpperCase().trim();
    const name = (fd.get("name") as string)?.trim();
    const description = (fd.get("description") as string)?.trim() || undefined;
    const priceMultiplier = Number(fd.get("priceMultiplier"));
    const displayOrder = Number(fd.get("displayOrder"));
    const active = fd.get("active") === "on";

    try {
      if (modalState?.mode === "create") {
        await apiFetch("/admin/cabin-classes", {
          method: "POST",
          body: {
            code,
            name,
            description,
            priceMultiplier,
            displayOrder,
            active,
          } satisfies Schemas["CreateCabinClassRequest"],
        });
      } else if (modalState?.mode === "edit" && modalState.cabin) {
        await apiFetch(`/admin/cabin-classes/${modalState.cabin.code}`, {
          method: "PUT",
          body: {
            name,
            description,
            priceMultiplier,
            displayOrder,
            active,
          } satisfies Schemas["UpdateCabinClassRequest"],
        });
      }
      setModalState(null);
      reload();
    } catch (err: unknown) {
      setActionError(errorText(err as ApiError) || "Không thể lưu hạng ghế.");
    } finally {
      setLoading(false);
    }
  };

  const handleDelete = async () => {
    if (!deleteTarget) return;
    setActionError(null);
    setLoading(true);
    try {
      await apiFetch(`/admin/cabin-classes/${deleteTarget.code}`, {
        method: "DELETE",
      });
      setDeleteTarget(null);
      reload();
    } catch (err: unknown) {
      const apiErr = err as ApiError;
      if (apiErr.code === "RESOURCE_IN_USE") {
        setActionError(
          `Hạng ghế "${deleteTarget.name}" (${deleteTarget.code}) đang được sử dụng bởi gói giá hoặc chuyến bay nên không thể xoá. Hãy chọn Sửa và tắt trạng thái Hoạt động.`,
        );
      } else {
        setActionError(errorText(apiErr) || "Không thể xoá hạng ghế.");
      }
      setDeleteTarget(null);
    } finally {
      setLoading(false);
    }
  };

  const filteredCabins =
    cabinsRes && "data" in cabinsRes
      ? cabinsRes.data.filter((c) => {
          if (statusFilter === "active" && !c.active) return false;
          if (statusFilter === "inactive" && c.active) return false;
          const q = norm(keyword);
          if (!q) return true;
          return norm(`${c.code} ${c.name} ${c.description ?? ""}`).includes(q);
        })
      : [];

  const hasFilter = keyword.trim() !== "" || statusFilter !== "all";

  return (
    <AdminPage>
      <div className="flex flex-wrap items-center justify-between gap-16">
        <div>
          <h1 className="text-heading-lg font-bold">Hạng ghế.</h1>
          <p className="text-caption text-muted mt-4">
            Quản lý danh mục hạng ghế động, thứ tự hiển thị và hệ số quy đổi giá
            vé (spec §3.9).
          </p>
        </div>
        <button
          type="button"
          onClick={() => {
            setActionError(null);
            setModalState({ mode: "create" });
          }}
          className={pillPrimary}
        >
          + Thêm hạng ghế
        </button>
      </div>

      <div className="grid gap-16 sm:grid-cols-[minmax(0,1fr)_220px_auto] sm:items-end">
        <Field
          label="Tìm kiếm"
          name="q"
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
          placeholder="Nhập mã, tên hoặc mô tả hạng ghế..."
        />
        <SelectField
          label="Trạng thái"
          name="status"
          value={statusFilter}
          onChange={(e) =>
            setStatusFilter(e.target.value as "all" | "active" | "inactive")
          }
        >
          <option value="all">Tất cả</option>
          <option value="active">Đang hoạt động</option>
          <option value="inactive">Ngừng kích hoạt</option>
        </SelectField>
        {hasFilter && (
          <button
            type="button"
            onClick={() => {
              setKeyword("");
              setStatusFilter("all");
            }}
            className={pillLine}
          >
            Xoá bộ lọc
          </button>
        )}
      </div>

      {actionError && modalState === null && <Notice>{actionError}</Notice>}

      {cabinsRes === undefined ? (
        <FormSkeleton rows={3} />
      ) : "error" in cabinsRes ? (
        <Notice>{cabinsRes.error.detail}</Notice>
      ) : filteredCabins.length === 0 ? (
        <p className="text-muted">Không có hạng ghế nào khớp bộ lọc.</p>
      ) : (
        <div className={tableBox}>
          <table aria-label="Bảng hạng ghế" className="w-full border-collapse">
            <thead>
              <tr>
                <th className={th}>Mã</th>
                <th className={th}>Tên hạng ghế</th>
                <th className={th}>Mô tả</th>
                <th className={th}>Hệ số giá</th>
                <th className={th}>Thứ tự</th>
                <th className={th}>Trạng thái</th>
                <th className={th}>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {filteredCabins.map((c) => (
                <tr key={c.code}>
                  <td className={`${td} font-mono font-bold`}>{c.code}</td>
                  <td className={`${td} font-bold`}>{c.name}</td>
                  <td className={`${td} text-muted`}>
                    {c.description || "—"}
                  </td>
                  <td className={`${td} font-bold tabular-nums`}>
                    ×{Number(c.priceMultiplier).toFixed(2)}
                  </td>
                  <td className={`${td} tabular-nums`}>{c.displayOrder}</td>
                  <td className={td}>
                    {c.active ? (
                      <span className="font-bold text-ink">Hoạt động</span>
                    ) : (
                      <span className="text-muted">Ngừng kích hoạt</span>
                    )}
                  </td>
                  <td className={`${td} space-x-16 whitespace-nowrap`}>
                    <button
                      type="button"
                      onClick={() => {
                        setActionError(null);
                        setModalState({ mode: "edit", cabin: c });
                      }}
                      className={textLink}
                    >
                      Sửa
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setActionError(null);
                        setDeleteTarget(c);
                      }}
                      className={`${textLink} text-muted hover:text-ink`}
                    >
                      Xoá
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <AdminModal
        title={
          modalState?.mode === "create"
            ? "Thêm hạng ghế mới"
            : `Sửa hạng ghế ${modalState?.cabin?.code}`
        }
        isOpen={modalState !== null}
        onClose={() => {
          setActionError(null);
          setModalState(null);
        }}
      >
        <form onSubmit={handleSave} className="grid gap-16">
          {actionError && <Notice>{actionError}</Notice>}
          {modalState?.mode === "create" && (
            <Field
              label="Mã hạng ghế (in hoa, số hoặc _)"
              name="code"
              required
              maxLength={30}
              pattern="[A-Za-z0-9_]{2,30}"
              placeholder="SKYBOSS"
              invalidMessage="Mã hạng ghế gồm 2–30 ký tự chữ in hoa, số hoặc gạch dưới"
            />
          )}
          <Field
            label="Tên hiển thị"
            name="name"
            required
            maxLength={100}
            defaultValue={modalState?.cabin?.name ?? ""}
            placeholder="SkyBoss"
          />
          <Field
            label="Mô tả ngắn"
            name="description"
            maxLength={255}
            defaultValue={modalState?.cabin?.description ?? ""}
            placeholder="Ưu tiên làm thủ tục, phòng chờ thương gia..."
          />
          <div className="grid grid-cols-2 gap-16">
            <Field
              label="Hệ số quy đổi giá (0.01–20.00)"
              name="priceMultiplier"
              type="number"
              min={0.01}
              max={20}
              step={0.01}
              required
              defaultValue={modalState?.cabin?.priceMultiplier ?? 1.0}
            />
            <Field
              label="Thứ tự hiển thị"
              name="displayOrder"
              type="number"
              min={0}
              required
              defaultValue={
                modalState?.cabin?.displayOrder ??
                (cabinsRes && "data" in cabinsRes
                  ? cabinsRes.data.length + 1
                  : 1)
              }
            />
          </div>
          <label className="flex items-center gap-10 text-caption font-bold cursor-pointer">
            <input
              type="checkbox"
              name="active"
              defaultChecked={modalState?.cabin?.active ?? true}
              className="size-18"
            />
            Đang hoạt động (hiển thị trên tìm kiếm và cho phép tạo chuyến mới)
          </label>
          <div className="flex justify-end gap-11 mt-11">
            <button
              type="button"
              onClick={() => {
                setActionError(null);
                setModalState(null);
              }}
              className={pillLine}
              disabled={loading}
            >
              Huỷ
            </button>
            <button type="submit" className={pillPrimary} disabled={loading}>
              {loading ? "Đang lưu..." : "Lưu hạng ghế"}
            </button>
          </div>
        </form>
      </AdminModal>

      <ConfirmModal
        title={`Xoá hạng ghế ${deleteTarget?.name}?`}
        message={`Bạn có chắc muốn xoá hạng ghế ${deleteTarget?.name} (${deleteTarget?.code})? Nếu đã có gói giá hoặc chuyến bay sử dụng, hệ thống sẽ từ chối và yêu cầu tắt trạng thái Hoạt động.`}
        confirmLabel="Xoá hạng ghế"
        isOpen={deleteTarget !== null}
        isLoading={loading}
        onConfirm={handleDelete}
        onClose={() => setDeleteTarget(null)}
      />
    </AdminPage>
  );
}
