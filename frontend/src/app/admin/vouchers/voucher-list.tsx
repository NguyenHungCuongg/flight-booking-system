"use client";

import { useState, type FormEvent } from "react";
import { AdminModal, AdminPage, ConfirmModal, tableBox, td, th } from "../admin-ui";
import { Field, FormSkeleton, Notice, SelectField, pillPrimary, pillLine, textLink } from "@/components/form";
import { apiFetch, type ApiError, type Schemas } from "@/lib/api";
import { vnd } from "@/app/flights/itineraries";
import { errorText, VOUCHER_FUNDING_LABEL, VOUCHER_TYPE_LABEL } from "@/lib/admin";
import { dmy } from "@/lib/booking";
import { useApi } from "@/lib/use-api";

type Voucher = Schemas["VoucherResponse"];
type Airline = Schemas["AirlineResponse"];

const norm = (s: string) =>
  s
    .toLowerCase()
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/đ/g, "d")
    .trim();

export default function VoucherList() {
  const [version, setVersion] = useState(0);
  const vouchersRes = useApi<Voucher[]>("/admin/vouchers", version);
  const airlinesRes = useApi<Airline[]>("/admin/airlines");
  const airlines = airlinesRes && "data" in airlinesRes ? airlinesRes.data : [];
  const airlineName = (code?: string) =>
    code ? (airlines.find((a) => a.code === code)?.name ?? code) : "";

  const [keyword, setKeyword] = useState("");
  const [fundedFilter, setFundedFilter] = useState<"" | "AGENCY" | "AIRLINE">("");
  const [airlineFilter, setAirlineFilter] = useState<string>("");
  const [statusFilter, setStatusFilter] = useState<"all" | "active" | "inactive">("all");

  const [modalState, setModalState] = useState<{
    mode: "create" | "edit";
    voucher?: Voucher;
  } | null>(null);
  const [discountType, setDiscountType] = useState<"PERCENT" | "FIXED">("PERCENT");
  const [fundedBy, setFundedBy] = useState<"AGENCY" | "AIRLINE">("AGENCY");
  const [airlineCode, setAirlineCode] = useState<string>("");
  const [deleteTarget, setDeleteTarget] = useState<Voucher | null>(null);

  const [actionError, setActionError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const reload = () => setVersion((v) => v + 1);

  const handleSave = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    setActionError(null);

    const fd = new FormData(e.currentTarget);
    const code = (fd.get("code") as string)?.toUpperCase().trim() || modalState?.voucher?.code;
    const type = fd.get("discountType") as "PERCENT" | "FIXED";
    const discountValue = Number(fd.get("discountValue"));
    const maxDiscountRaw = fd.get("maxDiscount");
    const maxDiscount = type === "PERCENT" && maxDiscountRaw ? Number(maxDiscountRaw) : undefined;
    const minOrderAmount = Number(fd.get("minOrderAmount") || 0);
    const usageLimitRaw = fd.get("usageLimit");
    const usageLimit = usageLimitRaw ? Number(usageLimitRaw) : undefined;
    const rawFrom = String(fd.get("validFrom") ?? "");
    const rawTo = String(fd.get("validTo") ?? "");
    if (rawFrom && rawTo && rawTo <= rawFrom) {
      setActionError("Thời điểm kết thúc phải sau thời điểm bắt đầu.");
      return;
    }
    // Ô datetime-local nhập giờ Việt Nam (API trả và nhận voucher theo +07:00).
    const validFrom = `${rawFrom}:00+07:00`;
    const validTo = `${rawTo}:00+07:00`;
    const active = fd.get("active") === "on";
    const selectedAirline = (fd.get("airlineCode") as string)?.trim() || undefined;
    if (fundedBy === "AIRLINE" && !selectedAirline) {
      setActionError("Voucher do hãng tài trợ bắt buộc phải chọn hãng bay áp dụng.");
      return;
    }

    const payload: Schemas["VoucherFields"] = {
      code: code ?? "",
      description: (fd.get("description") as string)?.trim(),
      discountType: type,
      discountValue,
      maxDiscount,
      minOrderAmount,
      usageLimit,
      validFrom,
      validTo,
      fundedBy,
      airlineCode: selectedAirline,
      active,
    };

    setLoading(true);
    try {
      if (modalState?.mode === "create") {
        await apiFetch("/admin/vouchers", {
          method: "POST",
          body: payload,
        });
      } else if (modalState?.mode === "edit" && modalState.voucher) {
        await apiFetch(`/admin/vouchers/${modalState.voucher.id}`, {
          method: "PUT",
          body: payload,
        });
      }
      setModalState(null);
      reload();
    } catch (err: unknown) {
      setActionError(errorText(err as ApiError) || "Không thể lưu voucher.");
    } finally {
      setLoading(false);
    }
  };

  const handleDelete = async () => {
    if (!deleteTarget) return;
    setActionError(null);
    setLoading(true);
    try {
      await apiFetch(`/admin/vouchers/${deleteTarget.id}`, {
        method: "DELETE",
      });
      setDeleteTarget(null);
      reload();
    } catch (err: unknown) {
      const apiErr = err as ApiError;
      if (apiErr.code === "RESOURCE_IN_USE") {
        setActionError(
          `Voucher ${deleteTarget.code} đã được sử dụng trong đặt chỗ nên không thể xoá. Hãy chọn Sửa và tắt kích hoạt.`,
        );
      } else {
        setActionError(errorText(apiErr) || "Không thể xoá voucher.");
      }
      setDeleteTarget(null);
    } finally {
      setLoading(false);
    }
  };

  const filteredVouchers =
    vouchersRes && "data" in vouchersRes
      ? vouchersRes.data.filter((v) => {
          if (fundedFilter && v.fundedBy !== fundedFilter) return false;
          if (airlineFilter === "__ALL_PLATFORM__" && v.airlineCode) return false;
          if (
            airlineFilter &&
            airlineFilter !== "__ALL_PLATFORM__" &&
            v.airlineCode !== airlineFilter
          ) {
            return false;
          }
          if (statusFilter === "active" && !v.active) return false;
          if (statusFilter === "inactive" && v.active) return false;
          const q = norm(keyword);
          if (!q) return true;
          return norm(`${v.code} ${v.description} ${v.airlineCode ?? ""}`).includes(q);
        })
      : [];
  const hasFilter =
    keyword.trim() !== "" ||
    fundedFilter !== "" ||
    airlineFilter !== "" ||
    statusFilter !== "all";

  return (
    <AdminPage>
      <div className="flex flex-wrap items-center justify-between gap-16">
        <div>
          <h1 className="text-heading-lg font-bold">Voucher khuyến mãi.</h1>
          <p className="text-caption text-muted mt-4">
            Quản trị mã giảm giá, theo dõi số lượt đã sử dụng và cấu hình hiệu lực (A-07).
          </p>
        </div>
        <button
          type="button"
          onClick={() => {
            setActionError(null);
            setDiscountType("PERCENT");
            setFundedBy("AGENCY");
            setAirlineCode("");
            setModalState({ mode: "create" });
          }}
          className={pillPrimary}
        >
          + Thêm voucher
        </button>
      </div>

      <div className="grid gap-16 sm:grid-cols-[minmax(0,1fr)_180px_200px_170px_auto] sm:items-end">
        <Field
          label="Tìm kiếm"
          name="q"
          type="search"
          value={keyword}
          onChange={(e) => setKeyword(e.target.value)}
          placeholder="Nhập mã hoặc mô tả voucher..."
        />
        <SelectField
          label="Bên tài trợ"
          name="fundedByFilter"
          value={fundedFilter}
          onChange={(e) =>
            setFundedFilter(e.target.value as "" | "AGENCY" | "AIRLINE")
          }
        >
          <option value="">Tất cả</option>
          <option value="AGENCY">{VOUCHER_FUNDING_LABEL.AGENCY}</option>
          <option value="AIRLINE">{VOUCHER_FUNDING_LABEL.AIRLINE}</option>
        </SelectField>
        <SelectField
          label="Hãng bay"
          name="airlineFilter"
          value={airlineFilter}
          onChange={(e) => setAirlineFilter(e.target.value)}
        >
          <option value="">Tất cả</option>
          <option value="__ALL_PLATFORM__">Toàn sàn (mọi hãng)</option>
          {airlines.map((al) => (
            <option key={al.code} value={al.code}>
              {al.code} – {al.name}
            </option>
          ))}
        </SelectField>
        <SelectField
          label="Trạng thái"
          name="statusFilter"
          value={statusFilter}
          onChange={(e) =>
            setStatusFilter(e.target.value as "all" | "active" | "inactive")
          }
        >
          <option value="all">Tất cả</option>
          <option value="active">Đang hoạt động</option>
          <option value="inactive">Đã tắt</option>
        </SelectField>
        {hasFilter && (
          <button
            type="button"
            onClick={() => {
              setKeyword("");
              setFundedFilter("");
              setAirlineFilter("");
              setStatusFilter("all");
            }}
            className={pillLine}
          >
            Xoá bộ lọc
          </button>
        )}
      </div>

      {actionError && modalState === null && <Notice>{actionError}</Notice>}

      {vouchersRes === undefined ? (
        <FormSkeleton rows={3} />
      ) : "error" in vouchersRes ? (
        <Notice>{vouchersRes.error.detail}</Notice>
      ) : filteredVouchers.length === 0 ? (
        <p className="text-muted">Không có voucher nào khớp bộ lọc.</p>
      ) : (
        <div className={tableBox}>
          <table aria-label="Bảng voucher" className="w-full border-collapse">
            <thead>
              <tr>
                <th className={th}>Mã voucher</th>
                <th className={th}>Bên tài trợ</th>
                <th className={th}>Phạm vi hãng</th>
                <th className={th}>Mức giảm</th>
                <th className={th}>Đơn tối thiểu</th>
                <th className={th}>Giảm tối đa</th>
                <th className={th}>Lượt dùng</th>
                <th className={th}>Thời hạn</th>
                <th className={th}>Trạng thái</th>
                <th className={th}>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {filteredVouchers.map((v) => (
                <tr key={v.id}>
                  <td className={`${td} font-bold font-mono text-caption`}>{v.code}</td>
                  <td className={td}>
                    {VOUCHER_FUNDING_LABEL[v.fundedBy] ?? v.fundedBy}
                  </td>
                  <td className={td}>
                    {v.airlineCode
                      ? `${v.airlineCode} – ${airlineName(v.airlineCode)}`
                      : "Toàn sàn"}
                  </td>
                  <td className={td}>
                    {v.discountType === "PERCENT"
                      ? `${v.discountValue}%`
                      : vnd(v.discountValue)}
                  </td>
                  <td className={td}>{v.minOrderAmount > 0 ? vnd(v.minOrderAmount) : "Không"}</td>
                  <td className={td}>{v.maxDiscount ? vnd(v.maxDiscount) : "Không giới hạn"}</td>
                  <td className={td}>
                    {v.usedCount} / {v.usageLimit ?? "∞"}
                  </td>
                  <td className={td}>
                    {dmy(v.validFrom)} → {dmy(v.validTo)}
                  </td>
                  <td className={td}>
                    {v.active ? (
                      <span className="font-bold text-ink">Hoạt động</span>
                    ) : (
                      <span className="text-muted">Đã tắt</span>
                    )}
                  </td>
                  <td className={`${td} space-x-16 whitespace-nowrap`}>
                    <button
                      type="button"
                      onClick={() => {
                        setActionError(null);
                        setDiscountType(v.discountType);
                        setFundedBy(v.fundedBy);
                        setAirlineCode(v.airlineCode ?? "");
                        setModalState({ mode: "edit", voucher: v });
                      }}
                      className={textLink}
                    >
                      Sửa
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setActionError(null);
                        setDeleteTarget(v);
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

      {/* Modal Thêm / Sửa Voucher */}
      <AdminModal
        title={modalState?.mode === "create" ? "Tạo voucher mới" : `Sửa voucher ${modalState?.voucher?.code}`}
        isOpen={modalState !== null}
        onClose={() => setModalState(null)}
      >
        <form onSubmit={handleSave} className="grid gap-16 max-h-[75vh] overflow-y-auto pr-8">
          {actionError && <Notice>{actionError}</Notice>}
          {modalState?.mode === "create" ? (
            <Field
              label="Mã voucher (in hoa, duy nhất)"
              name="code"
              required
              placeholder="SUMMER2026"
            />
          ) : (
            <div className="grid gap-4">
              <span className="text-caption font-bold">Mã voucher (không thể đổi)</span>
              <p className="font-mono font-bold text-caption text-ink">{modalState?.voucher?.code}</p>
            </div>
          )}

          <Field
            label="Mô tả"
            name="description"
            required
            maxLength={255}
            defaultValue={modalState?.voucher?.description ?? ""}
            placeholder="Giảm 10% cho đơn đầu tiên"
          />

          <div className="grid grid-cols-2 gap-16">
            <SelectField
              label="Bên tài trợ khuyến mãi"
              name="fundedBy"
              required
              value={fundedBy}
              onChange={(e) => {
                const next = e.target.value as "AGENCY" | "AIRLINE";
                setFundedBy(next);
              }}
            >
              <option value="AGENCY">{VOUCHER_FUNDING_LABEL.AGENCY}</option>
              <option value="AIRLINE">{VOUCHER_FUNDING_LABEL.AIRLINE}</option>
            </SelectField>
            <SelectField
              label="Phạm vi hãng bay"
              name="airlineCode"
              required={fundedBy === "AIRLINE"}
              value={airlineCode}
              onChange={(e) => setAirlineCode(e.target.value)}
              hint={
                fundedBy === "AIRLINE"
                  ? "Bắt buộc chọn 1 hãng; chỉ giảm trên giá vé của hãng đó."
                  : "Để trống nếu áp dụng cho mọi hãng."
              }
            >
              {fundedBy === "AIRLINE" ? (
                <option value="" disabled>
                  Chọn hãng bay
                </option>
              ) : (
                <option value="">Toàn sàn (mọi hãng)</option>
              )}
              {airlines.map((al) => (
                <option key={al.code} value={al.code}>
                  {al.code} – {al.name}
                </option>
              ))}
            </SelectField>
          </div>

          <div className="grid grid-cols-2 gap-16">
            <SelectField
              label="Loại giảm giá"
              name="discountType"
              required
              value={discountType}
              onChange={(e) => setDiscountType(e.target.value as "PERCENT" | "FIXED")}
            >
              <option value="PERCENT">{VOUCHER_TYPE_LABEL.PERCENT}</option>
              <option value="FIXED">{VOUCHER_TYPE_LABEL.FIXED}</option>
            </SelectField>
            <Field
              label="Giá trị giảm (% hoặc ₫)"
              name="discountValue"
              type="number"
              min={1}
              max={discountType === "PERCENT" ? 100 : undefined}
              required
              defaultValue={modalState?.voucher?.discountValue ?? 10}
              invalidMessage={
                discountType === "PERCENT"
                  ? "Phần trăm giảm từ 1 đến 100"
                  : "Giá trị giảm phải lớn hơn 0"
              }
            />
          </div>

          <div className="grid grid-cols-2 gap-16">
            <Field
              label="Mức giảm tối đa (₫)"
              name="maxDiscount"
              type="number"
              min={1}
              disabled={discountType === "FIXED"}
              defaultValue={modalState?.voucher?.maxDiscount ?? ""}
              placeholder={
                discountType === "FIXED"
                  ? "Chỉ áp dụng cho giảm theo %"
                  : "Để trống nếu không giới hạn"
              }
            />
            <Field
              label="Đơn hàng tối thiểu (₫)"
              name="minOrderAmount"
              type="number"
              min={0}
              defaultValue={modalState?.voucher?.minOrderAmount ?? 0}
            />
          </div>

          <Field
            label="Số lượt dùng tối đa"
            name="usageLimit"
            type="number"
            min={1}
            defaultValue={modalState?.voucher?.usageLimit ?? ""}
            placeholder="Để trống nếu không giới hạn"
          />

          <div className="grid grid-cols-2 gap-16">
            <Field
              label="Hiệu lực từ (giờ Việt Nam)"
              type="datetime-local"
              name="validFrom"
              required
              defaultValue={modalState?.voucher?.validFrom.slice(0, 16)}
            />
            <Field
              label="Hiệu lực đến (giờ Việt Nam)"
              type="datetime-local"
              name="validTo"
              required
              defaultValue={modalState?.voucher?.validTo.slice(0, 16)}
            />
          </div>

          <label className="flex items-center gap-10 text-caption font-bold cursor-pointer">
            <input
              type="checkbox"
              name="active"
              defaultChecked={modalState?.voucher?.active ?? true}
              className="size-18"
            />
            Đang kích hoạt
          </label>

          <div className="flex justify-end gap-11 mt-11">
            <button type="button" onClick={() => setModalState(null)} className={pillLine} disabled={loading}>
              Huỷ
            </button>
            <button type="submit" className={pillPrimary} disabled={loading}>
              {loading ? "Đang lưu..." : "Lưu voucher"}
            </button>
          </div>
        </form>
      </AdminModal>

      <ConfirmModal
        title={`Xoá voucher ${deleteTarget?.code}?`}
        message={`Bạn có chắc muốn xoá voucher ${deleteTarget?.code}? Nếu voucher đã được dùng trong đặt chỗ, hệ thống sẽ từ chối và yêu cầu tắt kích hoạt.`}
        confirmLabel="Xoá voucher"
        isOpen={deleteTarget !== null}
        isLoading={loading}
        onConfirm={handleDelete}
        onClose={() => setDeleteTarget(null)}
      />
    </AdminPage>
  );
}
