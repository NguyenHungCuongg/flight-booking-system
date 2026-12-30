"use client";

import Form from "next/form";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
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
import { vnd } from "@/app/flights/itineraries";
import { errorText } from "@/lib/admin";
import { useApi } from "@/lib/use-api";

type FareFamily = Schemas["FareFamilyResponse"];
type Airline = Schemas["AirlineResponse"];
type CabinClass = Schemas["CabinClassResponse"];

export default function FareFamilyList() {
  const params = useSearchParams();
  const airline = params.get("airline") ?? "";
  const cabinClass = params.get("cabinClass") ?? "";
  const active = params.get("active") ?? "";
  const q = params.get("q") ?? "";

  const [version, setVersion] = useState(0);

  const query = (() => {
    const out = new URLSearchParams();
    if (airline.trim()) out.set("airline", airline.trim());
    if (cabinClass.trim()) out.set("cabinClass", cabinClass.trim());
    if (active === "true" || active === "false") out.set("active", active);
    if (q.trim()) out.set("q", q.trim());
    const qs = out.toString();
    return qs ? `/admin/fare-families?${qs}` : "/admin/fare-families";
  })();

  const faresRes = useApi<FareFamily[]>(query, version);
  const airlinesRes = useApi<Airline[]>("/admin/airlines");
  const cabinsRes = useApi<CabinClass[]>("/admin/cabin-classes");

  const airlines =
    airlinesRes && "data" in airlinesRes ? airlinesRes.data : [];
  const allCabins = cabinsRes && "data" in cabinsRes ? cabinsRes.data : [];
  const activeCabins = allCabins.filter((c) => c.active);

  const [modalState, setModalState] = useState<{
    mode: "create" | "edit";
    item?: FareFamily;
  } | null>(null);
  const [fareRefundable, setFareRefundable] = useState(true);
  const [fareChangeable, setFareChangeable] = useState(true);
  const [deleteTarget, setDeleteTarget] = useState<FareFamily | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const reload = () => setVersion((v) => v + 1);
  const hasFilter = Boolean(airline || cabinClass || active || q);

  const handleSave = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    setActionError(null);
    setLoading(true);

    const fd = new FormData(e.currentTarget);
    const targetAirline =
      (fd.get("airlineCode") as string) || modalState?.item?.airlineCode || "";
    const refundable = fd.get("refundable") === "on";
    const changeable = fd.get("changeable") === "on";
    const body = {
      name: (fd.get("name") as string)?.trim(),
      cabinClass:
        (fd.get("cabinClass") as string) || modalState?.item?.cabinClass || "",
      carryOnKg: Number(fd.get("carryOnKg")),
      checkedBaggageKg: Number(fd.get("checkedBaggageKg")),
      refundable,
      refundFee: refundable ? Number(fd.get("refundFee") || 0) : 0,
      changeable,
      changeFee: changeable ? Number(fd.get("changeFee") || 0) : 0,
      priceMultiplier: Number(fd.get("priceMultiplier") || 1),
      benefits: (fd.get("benefits") as string)?.trim() || undefined,
      active: fd.get("active") === "on",
    } satisfies Schemas["FareFamilyFields"];

    try {
      if (modalState?.mode === "create") {
        await apiFetch(`/admin/airlines/${targetAirline}/fare-families`, {
          method: "POST",
          body,
        });
      } else if (modalState?.mode === "edit" && modalState.item) {
        await apiFetch(`/admin/fare-families/${modalState.item.id}`, {
          method: "PUT",
          body,
        });
      }
      setModalState(null);
      reload();
    } catch (err: unknown) {
      setActionError(errorText(err as ApiError) || "Không thể lưu gói giá.");
    } finally {
      setLoading(false);
    }
  };

  const handleDelete = async () => {
    if (!deleteTarget) return;
    setActionError(null);
    setLoading(true);
    try {
      await apiFetch(`/admin/fare-families/${deleteTarget.id}`, {
        method: "DELETE",
      });
      setDeleteTarget(null);
      reload();
    } catch (err: unknown) {
      const apiErr = err as ApiError;
      if (apiErr.code === "RESOURCE_IN_USE") {
        setActionError(
          `Gói giá "${deleteTarget.name}" đã được bán trên chuyến bay nên không thể xoá. Hãy chọn Sửa và tắt trạng thái Đang mở bán.`,
        );
      } else {
        setActionError(errorText(apiErr) || "Không thể xoá gói giá.");
      }
      setDeleteTarget(null);
    } finally {
      setLoading(false);
    }
  };

  return (
    <AdminPage>
      <div className="flex flex-wrap items-center justify-between gap-16">
        <div>
          <h1 className="text-heading-lg font-bold">Gói giá.</h1>
          <p className="text-caption text-muted mt-4">
            Quản lý gói giá theo hãng bay và hạng ghế, kèm hệ số phân cấp giá và
            quyền lợi hiển thị cho khách (spec §3.10).
          </p>
        </div>
        <button
          type="button"
          onClick={() => {
            setActionError(null);
            setFareRefundable(true);
            setFareChangeable(true);
            setModalState({ mode: "create" });
          }}
          className={pillPrimary}
        >
          + Thêm gói giá
        </button>
      </div>

      <Form
        action="/admin/fare-families"
        key={params.toString()}
        className="grid gap-16 sm:grid-cols-[repeat(auto-fit,minmax(170px,1fr))] sm:items-end"
      >
        <Field
          label="Từ khoá"
          name="q"
          defaultValue={q}
          placeholder="Tên gói hoặc quyền lợi..."
        />
        <SelectField label="Hãng bay" name="airline" defaultValue={airline}>
          <option value="">Tất cả hãng</option>
          {airlines.map((a) => (
            <option key={a.code} value={a.code}>
              {a.code} - {a.name}
            </option>
          ))}
        </SelectField>
        <SelectField label="Hạng ghế" name="cabinClass" defaultValue={cabinClass}>
          <option value="">Tất cả hạng ghế</option>
          {allCabins.map((c) => (
            <option key={c.code} value={c.code}>
              {c.name} ({c.code})
            </option>
          ))}
        </SelectField>
        <SelectField label="Trạng thái" name="active" defaultValue={active}>
          <option value="">Tất cả</option>
          <option value="true">Đang bán</option>
          <option value="false">Ngừng bán</option>
        </SelectField>
        <div className="flex flex-wrap gap-10">
          <button type="submit" className={pillPrimary}>
            Lọc
          </button>
          {hasFilter && (
            <Link href="/admin/fare-families" className={pillLine}>
              Xoá bộ lọc
            </Link>
          )}
        </div>
      </Form>

      {actionError && modalState === null && <Notice>{actionError}</Notice>}

      {faresRes === undefined ? (
        <FormSkeleton rows={3} />
      ) : "error" in faresRes ? (
        <Notice>{faresRes.error.detail}</Notice>
      ) : faresRes.data.length === 0 ? (
        <p className="text-muted">Không có gói giá nào khớp bộ lọc.</p>
      ) : (
        <div className={tableBox}>
          <table aria-label="Bảng gói giá" className="w-full border-collapse">
            <thead>
              <tr>
                <th className={th}>Hãng</th>
                <th className={th}>Tên gói giá</th>
                <th className={th}>Hạng ghế</th>
                <th className={th}>Hệ số</th>
                <th className={th}>Hành lý</th>
                <th className={th}>Hoàn / Đổi</th>
                <th className={th}>Quyền lợi</th>
                <th className={th}>Trạng thái</th>
                <th className={th}>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {faresRes.data.map((f) => (
                <tr key={f.id}>
                  <td className={`${td} font-mono font-bold`}>
                    {f.airlineCode}
                  </td>
                  <td className={`${td} font-bold`}>{f.name}</td>
                  <td className={td}>{f.cabinClassName}</td>
                  <td className={`${td} font-bold tabular-nums`}>
                    ×{Number(f.priceMultiplier).toFixed(2)}
                  </td>
                  <td className={`${td} whitespace-nowrap`}>
                    {f.carryOnKg}kg / {f.checkedBaggageKg}kg
                  </td>
                  <td className={td}>
                    <p className="whitespace-nowrap">
                      Hoàn: {f.refundable ? vnd(f.refundFee) : "Không"}
                    </p>
                    <p className="whitespace-nowrap text-caption text-muted">
                      Đổi: {f.changeable ? vnd(f.changeFee) : "Không"}
                    </p>
                  </td>
                  <td className={`${td} max-w-220 text-caption text-muted`}>
                    {f.benefits || "—"}
                  </td>
                  <td className={td}>
                    {f.active ? (
                      <span className="font-bold text-ink">Đang bán</span>
                    ) : (
                      <span className="text-muted">Ngừng bán</span>
                    )}
                  </td>
                  <td className={`${td} space-x-16 whitespace-nowrap`}>
                    <button
                      type="button"
                      onClick={() => {
                        setActionError(null);
                        setFareRefundable(f.refundable);
                        setFareChangeable(f.changeable);
                        setModalState({ mode: "edit", item: f });
                      }}
                      className={textLink}
                    >
                      Sửa
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setActionError(null);
                        setDeleteTarget(f);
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
            ? "Thêm gói giá mới"
            : `Sửa gói giá ${modalState?.item?.name}`
        }
        isOpen={modalState !== null}
        onClose={() => {
          setActionError(null);
          setModalState(null);
        }}
      >
        <form
          onSubmit={handleSave}
          className="grid gap-16 max-h-[75vh] overflow-y-auto pr-6"
        >
          {actionError && <Notice>{actionError}</Notice>}
          {modalState?.mode === "create" ? (
            <div className="grid grid-cols-2 gap-16">
              <SelectField
                label="Hãng bay"
                name="airlineCode"
                defaultValue={airline || airlines[0]?.code || ""}
              >
                {airlines.map((a) => (
                  <option key={a.code} value={a.code}>
                    {a.code} - {a.name}
                  </option>
                ))}
              </SelectField>
              <SelectField
                label="Hạng ghế"
                name="cabinClass"
                defaultValue={cabinClass || activeCabins[0]?.code || "ECONOMY"}
              >
                {activeCabins.map((c) => (
                  <option key={c.code} value={c.code}>
                    {c.name} (×{Number(c.priceMultiplier).toFixed(2)})
                  </option>
                ))}
              </SelectField>
            </div>
          ) : (
            <div className="grid grid-cols-2 gap-16 text-caption">
              <div>
                <span className="font-bold">Hãng bay</span>
                <p className="text-muted mt-2">
                  {modalState?.item?.airlineCode}
                </p>
              </div>
              <div>
                <span className="font-bold">Hạng ghế (không thể đổi)</span>
                <p className="text-muted mt-2">
                  {modalState?.item?.cabinClassName}
                </p>
              </div>
            </div>
          )}

          <div className="grid grid-cols-2 gap-16">
            <Field
              label="Tên gói giá"
              name="name"
              required
              maxLength={50}
              defaultValue={modalState?.item?.name ?? ""}
              placeholder="Economy Flex"
            />
            <Field
              label="Hệ số gói giá (0.01–10.00)"
              name="priceMultiplier"
              type="number"
              min={0.01}
              max={10}
              step={0.01}
              required
              defaultValue={modalState?.item?.priceMultiplier ?? 1.0}
            />
          </div>

          <Field
            label="Quyền lợi đi kèm (hiển thị cho khách)"
            name="benefits"
            maxLength={500}
            defaultValue={modalState?.item?.benefits ?? ""}
            placeholder="Chọn chỗ tiêu chuẩn miễn phí, ưu tiên làm thủ tục"
          />

          <div className="grid grid-cols-2 gap-16">
            <Field
              label="Hành lý xách tay (kg)"
              name="carryOnKg"
              type="number"
              min={0}
              required
              defaultValue={modalState?.item?.carryOnKg ?? 7}
            />
            <Field
              label="Hành lý ký gửi (kg)"
              name="checkedBaggageKg"
              type="number"
              min={0}
              required
              defaultValue={modalState?.item?.checkedBaggageKg ?? 20}
            />
          </div>

          <div className="grid grid-cols-2 gap-16 border-t border-line pt-16">
            <label className="flex items-center gap-10 text-caption font-bold cursor-pointer">
              <input
                type="checkbox"
                name="refundable"
                checked={fareRefundable}
                onChange={(e) => setFareRefundable(e.target.checked)}
                className="size-18"
              />
              Được hoàn vé
            </label>
            <Field
              label="Phí hoàn vé (₫)"
              name="refundFee"
              type="number"
              min={0}
              step={10000}
              disabled={!fareRefundable}
              defaultValue={
                fareRefundable ? (modalState?.item?.refundFee ?? 350000) : 0
              }
            />
          </div>

          <div className="grid grid-cols-2 gap-16">
            <label className="flex items-center gap-10 text-caption font-bold cursor-pointer">
              <input
                type="checkbox"
                name="changeable"
                checked={fareChangeable}
                onChange={(e) => setFareChangeable(e.target.checked)}
                className="size-18"
              />
              Được đổi chuyến
            </label>
            <Field
              label="Phí đổi chuyến (₫)"
              name="changeFee"
              type="number"
              min={0}
              step={10000}
              disabled={!fareChangeable}
              defaultValue={
                fareChangeable ? (modalState?.item?.changeFee ?? 350000) : 0
              }
            />
          </div>

          <label className="flex items-center gap-10 text-caption font-bold cursor-pointer border-t border-line pt-16">
            <input
              type="checkbox"
              name="active"
              defaultChecked={modalState?.item?.active ?? true}
              className="size-18"
            />
            Đang mở bán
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
              {loading ? "Đang lưu..." : "Lưu gói giá"}
            </button>
          </div>
        </form>
      </AdminModal>

      <ConfirmModal
        title={`Xoá gói giá ${deleteTarget?.name}?`}
        message={`Bạn có chắc muốn xoá gói giá "${deleteTarget?.name}" của hãng ${deleteTarget?.airlineCode}? Nếu gói giá đã được bán trên chuyến bay, hệ thống sẽ từ chối xoá.`}
        confirmLabel="Xoá gói giá"
        isOpen={deleteTarget !== null}
        isLoading={loading}
        onConfirm={handleDelete}
        onClose={() => setDeleteTarget(null)}
      />
    </AdminPage>
  );
}
