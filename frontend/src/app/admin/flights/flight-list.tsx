"use client";

import { useRef } from "react";
import Link from "next/link";
import StatusBadge from "@/components/status-badge";
import Form from "next/form";
import { useRouter, useSearchParams } from "next/navigation";
import { AdminPage, tableBox, td, th } from "../admin-ui";
import {
  Field,
  FormSkeleton,
  Notice,
  SelectField,
  pillLine,
  pillPrimary,
  textLink,
} from "@/components/form";
import { errorText } from "@/lib/admin";
import type { Schemas } from "@/lib/api";
import { useAirports } from "@/lib/airports";
import { clock, dmy } from "@/lib/booking";
import { downloadCsv, printPage } from "@/lib/export";
import { FLIGHT_STATUS, cabinLabel, listQuery, withCurrent } from "@/lib/staff";
import { Pager } from "../../staff/staff-ui";
import { useApi } from "@/lib/use-api";

const STATUS_OPTIONS = [
  { value: "", label: "Tất cả" },
  ...Object.entries(FLIGHT_STATUS).map(([value, label]) => ({ value, label })),
];

const SORT_OPTIONS = [
  { value: "departure_asc", label: "Sắp cất cánh nhất" },
  { value: "created_desc", label: "Mới tạo nhất" },
  { value: "departure_desc", label: "Giờ bay muộn nhất" },
];

/** Tính ngày YYYY-MM-DD theo múi giờ Việt Nam (+07:00); chỉ gọi trong event handler, không gọi khi render. */
function vnDateOffset(days: number): string {
  const vn = new Date(Date.now() + 7 * 60 * 60 * 1000);
  vn.setUTCDate(vn.getUTCDate() + days);
  return vn.toISOString().slice(0, 10);
}

export default function AdminFlightList() {
  const router = useRouter();
  const params = useSearchParams();
  const formRef = useRef<HTMLFormElement>(null);
  const q = params.get("q") ?? "";
  const from = params.get("from") ?? "";
  const to = params.get("to") ?? "";
  const legacyDate = params.get("date") ?? "";
  const fromDate = params.get("fromDate") ?? legacyDate;
  const toDate = params.get("toDate") ?? legacyDate;
  const airline = params.get("airline") ?? "";
  const status = params.get("status") ?? "";
  const sort = params.get("sort") ?? "departure_asc";

  const hasFilter = Boolean(
    q.trim() ||
      from ||
      to ||
      fromDate ||
      toDate ||
      legacyDate ||
      airline ||
      status ||
      (sort && sort !== "departure_asc"),
  );

  const { airports, failed: airportsFailed } = useAirports();
  const airlinesRes = useApi<Schemas["AirlineResponse"][]>("/airlines");
  const airlinesReady = airlinesRes !== undefined;
  const airportsReady = airports !== null || airportsFailed;

  const query = listQuery(params, [
    "q",
    "from",
    "to",
    "fromDate",
    "toDate",
    "date",
    "airline",
    "status",
    "sort",
  ]);
  const flightsRes = useApi<Schemas["PagedModelFlightView"]>(
    `/staff/flights?${query}`,
  );

  const applyQuickRange = (days: number | null) => {
    const fd = formRef.current ? new FormData(formRef.current) : null;
    const next = new URLSearchParams();
    for (const key of ["q", "from", "to", "airline", "status", "sort"]) {
      const raw = fd ? fd.get(key) : params.get(key);
      const val = typeof raw === "string" ? raw.trim() : "";
      if (val && !(key === "sort" && val === "departure_asc")) {
        next.set(key, val);
      }
    }
    if (days !== null) {
      next.set("fromDate", vnDateOffset(0));
      next.set("toDate", vnDateOffset(days));
    }
    const qs = next.toString();
    router.push(qs ? `/admin/flights?${qs}` : "/admin/flights");
  };

  const airportOptions = [
    { value: "", label: "Tất cả" },
    ...(airports ?? []).map((a) => ({
      value: a.code,
      label: `${a.code}, ${a.city}`,
    })),
  ];

  const airlineOptions = [
    { value: "", label: "Tất cả" },
    ...(airlinesRes && "data" in airlinesRes ? airlinesRes.data : []).map(
      (a) => ({
        value: a.code,
        label: `${a.code}, ${a.name}`,
      }),
    ),
  ];

  return (
    <AdminPage>
      <div className="flex flex-wrap items-center justify-between gap-16">
        <div>
          <h1 className="text-heading-lg font-bold">Chuyến bay.</h1>
          <p className="text-caption text-muted mt-4">
            Quản trị lịch bay, kho ghế và trạng thái vận hành của các chuyến
            (A-04).
          </p>
        </div>
        <Link href="/admin/flights/new" className={pillPrimary}>
          + Tạo chuyến bay
        </Link>
      </div>

      {!airportsReady || !airlinesReady ? (
        <FormSkeleton rows={1} />
      ) : (
        <div className="grid gap-12 print:hidden">
          <Form
            ref={formRef}
            action="/admin/flights"
            key={params.toString()}
            className="grid gap-16 sm:grid-cols-[repeat(auto-fit,minmax(160px,1fr))] sm:items-end"
          >
            <div className="sm:col-span-2">
              <Field
                label="Tìm nhanh"
                name="q"
                type="search"
                defaultValue={q}
                placeholder="Số hiệu (VN213), tuyến (HAN-SGN), máy bay..."
              />
            </div>
            <SelectField label="Điểm đi" name="from" defaultValue={from}>
              {withCurrent(airportOptions, from).map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </SelectField>
            <SelectField label="Điểm đến" name="to" defaultValue={to}>
              {withCurrent(airportOptions, to).map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </SelectField>
            <Field
              label="Từ ngày"
              name="fromDate"
              type="date"
              defaultValue={fromDate}
            />
            <Field
              label="Đến ngày"
              name="toDate"
              type="date"
              defaultValue={toDate}
            />
            <SelectField label="Hãng bay" name="airline" defaultValue={airline}>
              {withCurrent(airlineOptions, airline).map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </SelectField>
            <SelectField label="Trạng thái" name="status" defaultValue={status}>
              {STATUS_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </SelectField>
            <SelectField label="Sắp xếp" name="sort" defaultValue={sort}>
              {SORT_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </SelectField>
            <div className="flex flex-wrap items-center gap-10">
              <button type="submit" className={pillPrimary}>
                Lọc
              </button>
              {hasFilter && (
                <Link href="/admin/flights" className={pillLine}>
                  Xoá bộ lọc
                </Link>
              )}
            </div>
          </Form>
          <div className="flex flex-wrap items-center gap-8 text-caption">
            <span className="text-muted">Chọn nhanh ngày:</span>
            <button
              type="button"
              onClick={() => applyQuickRange(0)}
              className="rounded-pill border border-line bg-surface px-12 py-6 font-medium text-ink hover:border-ink"
            >
              Hôm nay
            </button>
            <button
              type="button"
              onClick={() => applyQuickRange(7)}
              className="rounded-pill border border-line bg-surface px-12 py-6 font-medium text-ink hover:border-ink"
            >
              7 ngày tới
            </button>
            <button
              type="button"
              onClick={() => applyQuickRange(30)}
              className="rounded-pill border border-line bg-surface px-12 py-6 font-medium text-ink hover:border-ink"
            >
              30 ngày tới
            </button>
            <button
              type="button"
              onClick={() => applyQuickRange(null)}
              className="rounded-pill border border-line bg-surface px-12 py-6 font-medium text-muted hover:border-ink hover:text-ink"
            >
              Tất cả ngày
            </button>
          </div>
        </div>
      )}

      {flightsRes === undefined && <FormSkeleton rows={2} />}
      {flightsRes && "error" in flightsRes && (
        <Notice>{errorText(flightsRes.error)}</Notice>
      )}
      {flightsRes && "data" in flightsRes && (
        <>
          {flightsRes.data.content.length === 0 ? (
            <p className="text-muted">
              Không có chuyến bay nào khớp với bộ lọc.
            </p>
          ) : (
            <div className="grid gap-16">
              <div className="flex flex-wrap justify-end gap-11 print:hidden">
                <button
                  type="button"
                  onClick={() =>
                    downloadCsv(
                      "danh-sach-chuyen-bay",
                      ["Chuyến", "Tuyến", "Cất cánh", "Hạ cánh", "Máy bay", "Trạng thái", "Ghế trống"],
                      flightsRes.data.content.map((f) => [
                        f.flightNumber,
                        `${f.departureAirport} -> ${f.arrivalAirport}`,
                        `${clock(f.departureTime)} ${dmy(f.departureTime)}`,
                        `${clock(f.arrivalTime)} ${dmy(f.arrivalTime)}`,
                        f.aircraftModel ?? "",
                        FLIGHT_STATUS[f.status] ?? f.status,
                        f.cabins
                          .map((c) => `${c.cabinClassName || cabinLabel(c.cabinClass)}: ${c.availableSeats}/${c.totalSeats}`)
                          .join("; "),
                      ]),
                    )
                  }
                  className={pillLine}
                >
                  Xuất CSV
                </button>
                <button type="button" onClick={printPage} className={pillLine}>
                  In kết quả
                </button>
              </div>
              <div className={tableBox}>
                <table
                  aria-label="Danh sách chuyến bay"
                  className="w-full border-collapse"
                >
                  <thead>
                    <tr>
                      <th className={th}>Chuyến</th>
                      <th className={th}>Tuyến</th>
                      <th className={th}>Cất cánh</th>
                      <th className={th}>Hạ cánh</th>
                      <th className={th}>Máy bay</th>
                      <th className={th}>Trạng thái</th>
                      <th className={th}>Ghế trống</th>
                      <th className={th}>Thao tác</th>
                    </tr>
                  </thead>
                  <tbody>
                    {flightsRes.data.content.map((f) => (
                      <tr key={f.id}>
                        <td className={`${td} font-bold`}>{f.flightNumber}</td>
                        <td
                          className={td}
                        >{`${f.departureAirport} → ${f.arrivalAirport}`}</td>
                        <td
                          className={td}
                        >{`${clock(f.departureTime)} ${dmy(f.departureTime)}`}</td>
                        <td
                          className={td}
                        >{`${clock(f.arrivalTime)} ${dmy(f.arrivalTime)}`}</td>
                        <td className={td}>{f.aircraftModel}</td>
                        <td className={td}>
                          <StatusBadge
                            status={f.status}
                            label={FLIGHT_STATUS[f.status] ?? f.status}
                          />
                        </td>
                        <td className={td}>
                          {f.cabins.map((c) => (
                            <p key={c.cabinClass} className="whitespace-nowrap">
                              {`${c.cabinClassName || cabinLabel(c.cabinClass)}: ${c.availableSeats}/${c.totalSeats}`}
                            </p>
                          ))}
                        </td>
                        <td className={`${td} space-x-16 whitespace-nowrap`}>
                          <Link
                            href={`/admin/flights/${f.id}`}
                            className={textLink}
                          >
                            Chi tiết
                          </Link>
                          <Link
                            href={`/staff/flights/${f.id}/passengers`}
                            className={`${textLink} text-muted hover:text-ink`}
                          >
                            Hành khách
                          </Link>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <p className="text-caption text-muted">
                Giờ hiển thị theo múi giờ địa phương của sân bay.
              </p>
            </div>
          )}
          <Pager
            path="/admin/flights"
            params={params}
            totalPages={flightsRes.data.page.totalPages}
          />
        </>
      )}
    </AdminPage>
  );
}
