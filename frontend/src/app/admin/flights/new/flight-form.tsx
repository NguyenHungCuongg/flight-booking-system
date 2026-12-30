"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { AdminPage } from "../../admin-ui";
import {
  Field,
  FormSkeleton,
  Notice,
  SelectField,
  pillPrimary,
  pillLine,
  textLink,
} from "@/components/form";
import { apiFetch, type ApiError, type Schemas } from "@/lib/api";
import { vnd } from "@/app/flights/itineraries";
import { useAirports } from "@/lib/airports";
import { errorText, WEEKDAY_OPTIONS } from "@/lib/admin";
import { suggestedPrice } from "@/lib/cabin-classes";
import { useApi } from "@/lib/use-api";

type CreatedFlights = Schemas["CreatedFlights"];
type FareFamily = Schemas["FareFamilyResponse"];
type CabinClass = Schemas["CabinClassResponse"];
type NewFlights = Schemas["NewFlights"];

/** Thứ 2 (1) … Chủ nhật (7) của WEEKDAY_OPTIONS sang DayOfWeek của backend. */
const DAY_OF_WEEK: NewFlights["daysOfWeek"] = [
  "MONDAY",
  "TUESDAY",
  "WEDNESDAY",
  "THURSDAY",
  "FRIDAY",
  "SATURDAY",
  "SUNDAY",
];

const DEFAULT_BASE_PRICE = 1_500_000;

export default function FlightCreateForm() {
  const { airports, failed: airportsFailed } = useAirports();
  const airlinesRes = useApi<Schemas["AirlineResponse"][]>("/airlines");
  const cabinsRes = useApi<CabinClass[]>("/admin/cabin-classes");

  // Chưa chọn thì lấy hãng đầu tiên của danh sách.
  const [chosenAirline, setSelectedAirline] = useState<string>("");
  const selectedAirline =
    chosenAirline ||
    (airlinesRes && "data" in airlinesRes
      ? (airlinesRes.data[0]?.code ?? "")
      : "");
  const faresRes = useApi<FareFamily[]>(
    selectedAirline ? `/admin/airlines/${selectedAirline}/fare-families` : null,
  );
  const loadingFares = faresRes === undefined;

  const activeCabins =
    cabinsRes && "data" in cabinsRes
      ? cabinsRes.data.filter((c) => c.active)
      : [];
  const cabinByCode = new Map(activeCabins.map((c) => [c.code, c]));
  const fareFamilies =
    faresRes && "data" in faresRes
      ? faresRes.data.filter((f) => f.active && cabinByCode.has(f.cabinClass))
      : [];

  // Giá cơ sở và các dòng gói giá bị sửa tay (override) để không bị ghi đè khi đổi giá cơ sở.
  const [basePrice, setBasePrice] = useState<number>(DEFAULT_BASE_PRICE);
  const [manualFares, setManualFares] = useState<Record<number, number>>({});

  // Chế độ tạo: 'single' (lẻ 1 ngày) hoặc 'recurring' (hàng loạt nhiều ngày)
  const [mode, setMode] = useState<"single" | "recurring">("single");
  const [selectedDays, setSelectedDays] = useState<number[]>([
    1, 2, 3, 4, 5, 6, 7,
  ]);

  const [createdResult, setCreatedResult] = useState<CreatedFlights | null>(
    null,
  );
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const calcSuggested = (ff: FareFamily) => {
    const cabinMult = Number(cabinByCode.get(ff.cabinClass)?.priceMultiplier ?? 1);
    const fareMult = Number(ff.priceMultiplier ?? 1);
    return suggestedPrice(basePrice, cabinMult, fareMult);
  };

  const toggleDay = (day: number) => {
    setSelectedDays((prev) =>
      prev.includes(day)
        ? prev.filter((d) => d !== day)
        : [...prev, day].sort(),
    );
  };

  const handleFarePriceChange = (ff: FareFamily, nextVal: number) => {
    const auto = calcSuggested(ff);
    setManualFares((prev) => {
      const next = { ...prev };
      if (nextVal === auto) {
        delete next[ff.id];
      } else {
        next[ff.id] = nextVal;
      }
      return next;
    });
  };

  const resetAllOverrides = () => setManualFares({});
  const overrideCount = fareFamilies.filter(
    (ff) =>
      manualFares[ff.id] !== undefined &&
      manualFares[ff.id] !== calcSuggested(ff),
  ).length;

  const handleSubmit = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    setError(null);
    setSubmitting(true);

    const fd = new FormData(e.currentTarget);
    const flightNumber = (fd.get("flightNumber") as string)
      ?.toUpperCase()
      .trim();
    const departureAirport = (fd.get("departureAirport") as string)?.trim();
    const arrivalAirport = (fd.get("arrivalAirport") as string)?.trim();
    const departureTime = (fd.get("departureTime") as string)?.trim();
    const durationMinutes = Number(fd.get("durationMinutes"));
    const startDate = (fd.get("startDate") as string)?.trim();
    const endDate =
      mode === "single" ? startDate : (fd.get("endDate") as string)?.trim();
    const aircraftModel = (fd.get("aircraftModel") as string)?.trim();

    if (departureAirport === arrivalAirport) {
      setError("Sân bay đi và đến không được trùng nhau.");
      setSubmitting(false);
      return;
    }

    if (!Number.isFinite(basePrice) || basePrice <= 0) {
      setError("Giá cơ sở chuyến bay phải lớn hơn 0.");
      setSubmitting(false);
      return;
    }

    if (mode === "recurring" && selectedDays.length === 0) {
      setError(
        "Vui lòng chọn ít nhất một thứ trong tuần để tạo chuyến định kỳ.",
      );
      setSubmitting(false);
      return;
    }

    // Ghế theo hạng động: ít nhất 1 hạng có ghế > 0
    const cabins = activeCabins
      .map((c) => ({
        cabinClass: c.code,
        totalSeats: Number(fd.get(`cabin_${c.code}`) || 0),
      }))
      .filter((c) => c.totalSeats > 0);

    if (cabins.length === 0) {
      setError(
        "Mỗi chuyến bay phải có ít nhất một hạng ghế với số ghế lớn hơn 0.",
      );
      setSubmitting(false);
      return;
    }

    // Giá theo gói của các hạng ghế đã mở
    const cabinClasses = new Set(cabins.map((c) => c.cabinClass));
    const fares = fareFamilies
      .filter((f) => cabinClasses.has(f.cabinClass))
      .map((f) => ({
        fareFamilyId: f.id,
        price: manualFares[f.id] ?? calcSuggested(f),
      }))
      .filter((f) => f.price > 0);

    if (fares.length === 0) {
      setError(
        "Vui lòng nhập giá bán cho các gói giá thuộc các hạng ghế đã cấu hình.",
      );
      setSubmitting(false);
      return;
    }

    const payload: NewFlights = {
      airlineCode: selectedAirline,
      flightNumber,
      departureAirport,
      arrivalAirport,
      departureTime,
      durationMinutes,
      fromDate: startDate,
      toDate: endDate,
      daysOfWeek:
        mode === "single"
          ? DAY_OF_WEEK
          : selectedDays.map((d) => DAY_OF_WEEK[d - 1]),
      aircraftModel,
      basePrice,
      cabins,
      fares,
    };

    try {
      const res = await apiFetch<CreatedFlights>("/admin/flights", {
        method: "POST",
        body: payload,
      });
      setCreatedResult(res);
    } catch (err: unknown) {
      setError(errorText(err as ApiError) || "Không thể tạo chuyến bay.");
    } finally {
      setSubmitting(false);
    }
  };

  if (
    airportsFailed ||
    (airlinesRes && "error" in airlinesRes) ||
    (cabinsRes && "error" in cabinsRes)
  ) {
    return (
      <AdminPage>
        <Notice>
          Không tải được danh mục sân bay, hãng bay hoặc hạng ghế. Hãy tải lại
          trang.
        </Notice>
      </AdminPage>
    );
  }
  if (!airports || !airlinesRes || !cabinsRes) {
    return (
      <AdminPage>
        <FormSkeleton rows={4} />
      </AdminPage>
    );
  }

  return (
    <AdminPage>
      <div className="flex items-center gap-16">
        <Link
          href="/admin/flights"
          className={`${textLink} text-caption text-muted hover:text-ink`}
        >
          ← Danh sách chuyến bay
        </Link>
      </div>

      <div>
        <h1 className="text-heading-lg font-bold">Tạo chuyến bay mới.</h1>
        <p className="text-caption text-muted mt-4">
          Tạo một chuyến lẻ hoặc phát hành lịch bay định kỳ hàng loạt (FR-90,
          BR-85, spec §3.11).
        </p>
      </div>

      {error && <Notice>{error}</Notice>}

      {createdResult ? (
        <div className="card p-16 grid gap-16">
          <h2 className="text-subheading font-bold">Kết quả tạo chuyến bay:</h2>
          <div className="grid gap-8 text-caption">
            <p className="font-bold text-ink">
              ✓ Đã tạo thành công: {createdResult.created} chuyến bay.
            </p>
            {createdResult.skipped > 0 && (
              <p className="text-muted">
                ℹ Đã bỏ qua: {createdResult.skipped} ngày vì bị trùng số hiệu và
                giờ cất cánh (BR-80).
              </p>
            )}
          </div>
          <div className="flex gap-11 mt-11">
            <Link href="/admin/flights" className={pillPrimary}>
              Xem danh sách chuyến bay
            </Link>
            <button
              type="button"
              onClick={() => {
                setCreatedResult(null);
              }}
              className={pillLine}
            >
              Tiếp tục tạo chuyến khác
            </button>
          </div>
        </div>
      ) : (
        <form onSubmit={handleSubmit} className="grid gap-16 max-w-720">
          {/* Thông tin cơ bản */}
          <div className="grid gap-16 sm:grid-cols-2">
            <SelectField
              label="Hãng hàng không"
              name="airlineCode"
              value={selectedAirline}
              onChange={(e) => {
                setSelectedAirline(e.target.value);
                setManualFares({});
              }}
            >
              {airlinesRes.data.map((al) => (
                <option key={al.code} value={al.code}>
                  {al.code} - {al.name}
                </option>
              ))}
            </SelectField>
            <Field
              label="Số hiệu chuyến bay"
              name="flightNumber"
              required
              placeholder={`${selectedAirline || "VN"}213`}
            />
          </div>

          <div className="grid gap-16 sm:grid-cols-2">
            <SelectField
              label="Sân bay đi"
              name="departureAirport"
              defaultValue="HAN"
            >
              {airports.map((a) => (
                <option key={a.code} value={a.code}>
                  {a.code} ({a.city}) - {a.name}
                </option>
              ))}
            </SelectField>
            <SelectField
              label="Sân bay đến"
              name="arrivalAirport"
              defaultValue="SGN"
            >
              {airports.map((a) => (
                <option key={a.code} value={a.code}>
                  {a.code} ({a.city}) - {a.name}
                </option>
              ))}
            </SelectField>
          </div>

          <div className="grid gap-16 sm:grid-cols-3">
            <Field
              label="Giờ cất cánh (giờ địa phương)"
              name="departureTime"
              type="time"
              required
              defaultValue="08:00"
            />
            <Field
              label="Thời lượng bay (phút)"
              name="durationMinutes"
              type="number"
              min={15}
              max={1440}
              required
              defaultValue={125}
            />
            <Field
              label="Loại máy bay"
              name="aircraftModel"
              required
              defaultValue="Airbus A321"
              placeholder="Boeing 787"
            />
          </div>

          {/* Lựa chọn Chuyến lẻ hay Định kỳ */}
          <div className="border-t border-line pt-16 grid gap-16">
            <span className="text-caption font-bold">Lịch bay</span>
            <div className="flex gap-16">
              <label className="flex items-center gap-8 text-caption font-bold cursor-pointer">
                <input
                  type="radio"
                  name="flightMode"
                  value="single"
                  checked={mode === "single"}
                  onChange={() => setMode("single")}
                  className="size-18"
                />
                Tạo 1 chuyến lẻ
              </label>
              <label className="flex items-center gap-8 text-caption font-bold cursor-pointer">
                <input
                  type="radio"
                  name="flightMode"
                  value="recurring"
                  checked={mode === "recurring"}
                  onChange={() => setMode("recurring")}
                  className="size-18"
                />
                Tạo lịch định kỳ hàng loạt
              </label>
            </div>

            {mode === "single" ? (
              <Field label="Ngày bay" name="startDate" type="date" required />
            ) : (
              <div className="grid gap-16">
                <div className="grid grid-cols-2 gap-16">
                  <Field
                    label="Từ ngày"
                    name="startDate"
                    type="date"
                    required
                  />
                  <Field
                    label="Đến ngày (tối đa 180 ngày)"
                    name="endDate"
                    type="date"
                    required
                  />
                </div>
                <div>
                  <span className="text-caption text-muted mb-8 block">
                    Chọn các thứ bay trong tuần:
                  </span>
                  <div className="flex flex-wrap gap-11">
                    {WEEKDAY_OPTIONS.map((w) => {
                      const checked = selectedDays.includes(w.day);
                      return (
                        <button
                          key={w.day}
                          type="button"
                          onClick={() => toggleDay(w.day)}
                          className={checked ? pillPrimary : pillLine}
                        >
                          {w.label}
                        </button>
                      );
                    })}
                  </div>
                </div>
              </div>
            )}
          </div>

          {/* Cấu hình kho ghế theo hạng động */}
          <div className="border-t border-line pt-16 grid gap-16">
            <div>
              <span className="text-caption font-bold">
                Số ghế từng hạng (BR-81)
              </span>
              <p className="text-caption text-muted">
                Nhập số ghế cho các hạng ghế đang hoạt động (0 nếu chuyến không
                mở bán hạng đó).
              </p>
            </div>
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-16">
              {activeCabins.map((c) => (
                <Field
                  key={c.code}
                  label={`${c.name} (×${Number(c.priceMultiplier).toFixed(2)})`}
                  name={`cabin_${c.code}`}
                  type="number"
                  min={0}
                  max={999}
                  defaultValue={
                    c.code === "ECONOMY"
                      ? 180
                      : c.code === "BUSINESS"
                        ? 16
                        : 0
                  }
                />
              ))}
            </div>
          </div>

          {/* Giá cơ sở & tự động tính giá theo hệ số */}
          <div className="border-t border-line pt-16 grid gap-16">
            <div className="flex flex-wrap items-end justify-between gap-16">
              <div className="min-w-240 flex-1 max-w-320">
                <Field
                  label="Giá cơ sở (₫)"
                  name="basePrice"
                  type="number"
                  min={1000}
                  step={10000}
                  required
                  value={basePrice}
                  onChange={(e) => setBasePrice(Number(e.target.value || 0))}
                  placeholder="1500000"
                />
              </div>
              {overrideCount > 0 && (
                <button
                  type="button"
                  onClick={resetAllOverrides}
                  className={pillLine}
                >
                  Áp lại giá theo hệ số ({overrideCount})
                </button>
              )}
            </div>
            <p className="text-caption text-muted">
              Giá gợi ý = Giá cơ sở × Hệ số hạng ghế × Hệ số gói giá (làm tròn
              đến 1.000 đ). Bạn có thể sửa tay từng gói giá bên dưới nếu cần.
            </p>

            {loadingFares ? (
              <FormSkeleton rows={2} />
            ) : fareFamilies.length === 0 ? (
              <p className="text-muted">
                Hãng {selectedAirline} chưa có gói giá đang hoạt động cho các
                hạng ghế hiện hành. Vui lòng vào màn hình{" "}
                <Link href="/admin/fare-families" className={textLink}>
                  Gói giá
                </Link>{" "}
                để tạo trước.
              </p>
            ) : (
              <div className="grid gap-12 sm:grid-cols-2">
                {fareFamilies.map((ff) => {
                  const cabin = cabinByCode.get(ff.cabinClass);
                  const cabinMult = Number(cabin?.priceMultiplier ?? 1);
                  const fareMult = Number(ff.priceMultiplier ?? 1);
                  const auto = calcSuggested(ff);
                  const currentVal = manualFares[ff.id] ?? auto;
                  const isOverridden =
                    manualFares[ff.id] !== undefined &&
                    manualFares[ff.id] !== auto;
                  return (
                    <div
                      key={ff.id}
                      className="grid gap-8 rounded-inner border border-line bg-surface p-12"
                    >
                      <div className="flex flex-wrap items-center justify-between gap-6">
                        <span className="text-caption font-bold text-ink">
                          {ff.name} ({ff.cabinClassName})
                        </span>
                        {isOverridden && (
                          <span className="rounded-badge bg-warn-soft px-8 py-2 text-badge font-bold text-warn">
                            Tùy chỉnh
                          </span>
                        )}
                      </div>
                      <p className="text-badge text-muted tabular-nums">
                        × {cabinMult.toFixed(2)} × {fareMult.toFixed(2)} ={" "}
                        {vnd(auto)}
                      </p>
                      <div className="flex items-end gap-8">
                        <div className="flex-1">
                          <Field
                            label={`Giá vé ${ff.name} (₫)`}
                            name={`fare_${ff.id}`}
                            type="number"
                            min={1000}
                            step={1000}
                            required
                            value={currentVal}
                            onChange={(e) =>
                              handleFarePriceChange(
                                ff,
                                Number(e.target.value || 0),
                              )
                            }
                          />
                        </div>
                        {isOverridden && (
                          <button
                            type="button"
                            onClick={() => handleFarePriceChange(ff, auto)}
                            className={`${textLink} pb-10 text-badge whitespace-nowrap`}
                          >
                            Áp lại
                          </button>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          <div className="flex justify-end gap-11 border-t border-line pt-16">
            <Link href="/admin/flights" className={pillLine}>
              Huỷ bỏ
            </Link>
            <button
              type="submit"
              disabled={submitting || fareFamilies.length === 0}
              className={pillPrimary}
            >
              {submitting ? "Đang tạo chuyến..." : "Phát hành chuyến bay"}
            </button>
          </div>
        </form>
      )}
    </AdminPage>
  );
}
