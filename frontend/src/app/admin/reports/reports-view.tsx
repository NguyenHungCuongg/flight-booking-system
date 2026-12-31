"use client";

import { useState, useSyncExternalStore } from "react";
import { AdminPage, AdminTabs, tableBox, td, th } from "../admin-ui";
import {
  Field,
  FormSkeleton,
  Notice,
  SelectField,
  pillLine,
} from "@/components/form";
import { vnd } from "@/app/flights/itineraries";
import { type Schemas } from "@/lib/api";
import { clock, dmy } from "@/lib/booking";
import { downloadCsv, printPage } from "@/lib/export";
import { useApi } from "@/lib/use-api";

type AgencyRevenue = Schemas["AgencyRevenueReport"];
type AirlineSettlement = Schemas["AirlineSettlementReport"];
type CashFlow = Schemas["CashFlowReport"];
type Sales = Schemas["SalesReport"];
type LoadFactor = Schemas["LoadFactorReport"];
type PublicAirline = Schemas["PublicAirlineResponse"];

type Tab = "agency-revenue" | "settlement-sales" | "cash-flow" | "load-factor";
type PeriodGroupBy = "DAY" | "MONTH" | "YEAR";
type SettlementMode = "AIRLINE_SETTLEMENT" | "ROUTE_SALES";

/** Ngày theo giờ Việt Nam, n ngày sau thời điểm ms (yyyy-mm-dd). */
const vnDate = (ms: number, n = 0) =>
  new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Ho_Chi_Minh" }).format(
    ms + n * 86_400_000,
  );

const noSubscribe = () => () => {};

/** Kỳ báo cáo (ngày đầu kỳ) theo cách nhóm. */
const periodLabel = (period: string, groupBy: PeriodGroupBy) =>
  groupBy === "DAY"
    ? dmy(period)
    : groupBy === "MONTH"
      ? `${period.slice(5, 7)}/${period.slice(0, 4)}`
      : period.slice(0, 4);

export default function ReportsView() {
  const [tab, setTab] = useState<Tab>("agency-revenue");

  // Mặc định 30 ngày gần nhất theo giờ Việt Nam; chỉ đọc giờ sau khi hydrate (server: null).
  const today = useSyncExternalStore(
    noSubscribe,
    () => vnDate(Date.now()),
    () => null,
  );
  const [fromInput, setFrom] = useState<string>();
  const [toInput, setTo] = useState<string>();
  const from = fromInput ?? (today ? vnDate(Date.parse(today), -30) : "");
  const to = toInput ?? today ?? "";

  const [periodGroupBy, setPeriodGroupBy] = useState<PeriodGroupBy>("DAY");
  const [settlementMode, setSettlementMode] =
    useState<SettlementMode>("AIRLINE_SETTLEMENT");
  const [airlineFilter, setAirlineFilter] = useState<string>("");

  const airlinesRes = useApi<PublicAirline[]>("/airlines");

  const range = `from=${from}&to=${to}`;
  const path =
    tab === "agency-revenue"
      ? `/admin/reports/agency-revenue?${range}&groupBy=${periodGroupBy}`
      : tab === "settlement-sales"
        ? settlementMode === "AIRLINE_SETTLEMENT"
          ? `/admin/reports/airline-settlement?${range}`
          : `/admin/reports/sales?${range}&groupBy=ROUTE`
        : tab === "cash-flow"
          ? `/admin/reports/cash-flow?${range}&groupBy=${periodGroupBy}`
          : `/admin/reports/load-factor?${range}${airlineFilter ? `&airline=${airlineFilter}` : ""}`;

  return (
    <AdminPage>
      <div>
        <h1 className="text-heading-lg font-bold">Báo cáo & Đối soát OTA.</h1>
        <p className="text-caption text-muted mt-4">
          Doanh thu thuần đại lý, đối soát phải trả hãng bay, dòng tiền cổng
          thanh toán và tỉ lệ lấp đầy theo múi giờ Việt Nam (A-10).
        </p>
      </div>

      <AdminTabs
        activeKey={tab}
        onChange={(k) => setTab(k as Tab)}
        tabs={[
          { key: "agency-revenue", label: "Doanh thu đại lý" },
          { key: "settlement-sales", label: "Đối soát & Doanh số" },
          { key: "cash-flow", label: "Dòng tiền cổng thanh toán (GMV)" },
          { key: "load-factor", label: "Tỉ lệ lấp đầy" },
        ]}
      />

      {/* Bộ lọc khoảng ngày và nhóm */}
      <div className="grid gap-16 sm:grid-cols-[200px_200px_1fr] sm:items-end border-b border-line pb-16">
        <Field
          label="Từ ngày"
          name="from"
          type="date"
          value={from}
          onChange={(e) => setFrom(e.target.value)}
        />
        <Field
          label="Đến ngày"
          name="to"
          type="date"
          value={to}
          onChange={(e) => setTo(e.target.value)}
        />

        {(tab === "agency-revenue" || tab === "cash-flow") && (
          <SelectField
            label="Nhóm theo"
            name="periodGroupBy"
            value={periodGroupBy}
            onChange={(e) => setPeriodGroupBy(e.target.value as PeriodGroupBy)}
          >
            <option value="DAY">Theo ngày</option>
            <option value="MONTH">Theo tháng</option>
            <option value="YEAR">Theo năm</option>
          </SelectField>
        )}

        {tab === "settlement-sales" && (
          <SelectField
            label="Chế độ xem"
            name="settlementMode"
            value={settlementMode}
            onChange={(e) =>
              setSettlementMode(e.target.value as SettlementMode)
            }
          >
            <option value="AIRLINE_SETTLEMENT">
              Đối soát công nợ theo hãng bay
            </option>
            <option value="ROUTE_SALES">Doanh số vé theo tuyến bay</option>
          </SelectField>
        )}

        {tab === "load-factor" && (
          <SelectField
            label="Lọc theo hãng bay"
            name="airlineFilter"
            value={airlineFilter}
            onChange={(e) => setAirlineFilter(e.target.value)}
          >
            <option value="">Tất cả các hãng</option>
            {airlinesRes &&
              "data" in airlinesRes &&
              airlinesRes.data.map((al) => (
                <option key={al.code} value={al.code}>
                  {al.code} - {al.name}
                </option>
              ))}
          </SelectField>
        )}
      </div>

      {/* Chỉ tải khi đã biết khoảng ngày; báo cáo được tải lại khi đổi tab hoặc bộ lọc (đổi path). */}
      {from && to ? (
        <ReportBody
          tab={tab}
          path={path}
          from={from}
          to={to}
          periodGroupBy={periodGroupBy}
          settlementMode={settlementMode}
        />
      ) : (
        <FormSkeleton rows={3} />
      )}
    </AdminPage>
  );
}

function ReportBody({
  tab,
  path,
  from,
  to,
  periodGroupBy,
  settlementMode,
}: {
  tab: Tab;
  path: string;
  from: string;
  to: string;
  periodGroupBy: PeriodGroupBy;
  settlementMode: SettlementMode;
}) {
  const res = useApi<
    AgencyRevenue | AirlineSettlement | CashFlow | Sales | LoadFactor
  >(path);
  if (res === undefined) return <FormSkeleton rows={3} />;
  if ("error" in res) return <Notice>{res.error.detail}</Notice>;

  if (tab === "agency-revenue") {
    const data = res.data as AgencyRevenue;
    const exportCsv = () =>
      downloadCsv(
        `bao-cao-doanh-thu-dai-ly_${from}_${to}`,
        [
          "Thời kỳ",
          "GMV tất toán (VND)",
          "Hoa hồng hãng (VND)",
          "Phí dịch vụ đại lý (VND)",
          "Chi phí voucher đại lý (VND)",
          "Doanh thu thuần đại lý (VND)",
          "Phải trả hãng bay (VND)",
        ],
        [
          ...data.items.map((item) => [
            periodLabel(item.period, periodGroupBy),
            item.settledGmv,
            item.commission,
            item.serviceFee,
            item.agencyVoucherCost,
            item.agencyNetRevenue,
            item.airlineNetPayable,
          ]),
          [
            "Tổng cộng",
            data.totalSettledGmv,
            data.totalCommission,
            data.totalServiceFee,
            data.totalAgencyVoucherCost,
            data.totalAgencyNetRevenue,
            data.totalAirlinePayable,
          ],
        ],
      );

    return (
      <div className="grid gap-16">
        <div className="flex flex-wrap items-center justify-between gap-11">
          <p className="text-caption text-muted">
            Hạch toán theo các giao dịch đã xuất vé và hoàn/đổi hoàn tất. Luôn
            cân bằng: <strong>Doanh thu thuần đại lý + Phải trả hãng</strong> ={" "}
            <strong>GMV đã tất toán</strong>.
          </p>
          <div className="flex flex-wrap gap-11 print:hidden">
            <button type="button" onClick={exportCsv} className={pillLine}>
              Xuất CSV
            </button>
            <button type="button" onClick={printPage} className={pillLine}>
              In báo cáo
            </button>
          </div>
        </div>

        <div className="grid gap-16 sm:grid-cols-3">
          <div className="card-hi p-16">
            <span className="text-caption text-muted">
              Doanh thu thuần đại lý
            </span>
            <p className="text-heading font-bold text-ink mt-4">
              {vnd(data.totalAgencyNetRevenue)}
            </p>
            <p className="text-caption text-muted mt-4">
              Hoa hồng + Phí dịch vụ − Voucher đại lý
            </p>
          </div>
          <div className="card p-16">
            <span className="text-caption text-muted">
              Tổng phải trả các hãng bay
            </span>
            <p className="text-heading font-bold text-ink mt-4">
              {vnd(data.totalAirlinePayable)}
            </p>
            <p className="text-caption text-muted mt-4">
              Khớp tuyệt đối với tab Đối soát hãng bay
            </p>
          </div>
          <div className="card p-16">
            <span className="text-caption text-muted">
              GMV đã tất toán (ròng)
            </span>
            <p className="text-heading font-bold text-ink mt-4">
              {vnd(data.totalSettledGmv)}
            </p>
            <p className="text-caption text-muted mt-4">
              Không gồm khoản treo INVALID_PAYMENT
            </p>
          </div>
        </div>

        <div className="grid gap-16 sm:grid-cols-3">
          <div className="card p-16">
            <span className="text-caption text-muted">Hoa hồng từ hãng bay</span>
            <p className="text-subheading font-bold text-ink mt-4">
              {vnd(data.totalCommission)}
            </p>
          </div>
          <div className="card p-16">
            <span className="text-caption text-muted">Phí dịch vụ đại lý</span>
            <p className="text-subheading font-bold text-ink mt-4">
              {vnd(data.totalServiceFee)}
            </p>
          </div>
          <div className="card p-16">
            <span className="text-caption text-muted">
              Chi phí voucher đại lý tài trợ
            </span>
            <p className="text-subheading font-bold text-danger mt-4">
              {vnd(data.totalAgencyVoucherCost)}
            </p>
          </div>
        </div>

        <div className={tableBox}>
          <table
            aria-label="Báo cáo doanh thu đại lý"
            className="w-full border-collapse"
          >
            <thead>
              <tr>
                <th className={th}>Thời kỳ</th>
                <th className={th}>GMV tất toán</th>
                <th className={th}>Hoa hồng hãng</th>
                <th className={th}>Phí dịch vụ</th>
                <th className={th}>Voucher đại lý</th>
                <th className={th}>Doanh thu thuần ĐL</th>
                <th className={th}>Phải trả hãng</th>
              </tr>
            </thead>
            <tbody>
              {data.items.length === 0 ? (
                <tr>
                  <td colSpan={7} className={`${td} text-muted text-center`}>
                    Chưa có bút toán doanh thu trong khoảng thời gian này.
                  </td>
                </tr>
              ) : (
                data.items.map((item) => (
                  <tr key={item.period}>
                    <td className={`${td} font-bold font-mono`}>
                      {periodLabel(item.period, periodGroupBy)}
                    </td>
                    <td className={td}>{vnd(item.settledGmv)}</td>
                    <td className={td}>{vnd(item.commission)}</td>
                    <td className={td}>{vnd(item.serviceFee)}</td>
                    <td className={`${td} text-danger`}>
                      {vnd(item.agencyVoucherCost)}
                    </td>
                    <td className={`${td} font-bold`}>
                      {vnd(item.agencyNetRevenue)}
                    </td>
                    <td className={td}>{vnd(item.airlineNetPayable)}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    );
  }

  if (tab === "settlement-sales") {
    if (settlementMode === "AIRLINE_SETTLEMENT") {
      const data = res.data as AirlineSettlement;
      const exportCsv = () =>
        downloadCsv(
          `doi-soat-hang-bay_${from}_${to}`,
          [
            "Mã hãng",
            "Tên hãng",
            "Số chiều",
            "Hoa hồng bình quân (%)",
            "Tiền vé & hành lý (VND)",
            "Voucher hãng tài trợ (VND)",
            "Phí hoàn/đổi hãng hưởng (VND)",
            "Hoa hồng trích đại lý (VND)",
            "Thực trả cho hãng (VND)",
          ],
          [
            ...data.items.map((item) => [
              item.airlineCode,
              item.airlineName,
              item.journeyCount,
              item.avgCommissionRate,
              item.fareAndBaggage,
              item.airlineVoucherCost,
              item.feeRetained,
              item.commissionDeducted,
              item.netPayable,
            ]),
            [
              "Tổng cộng",
              "",
              data.totalJourneys,
              "",
              data.totalFareAndBaggage,
              data.totalAirlineVoucherCost,
              data.totalFeeRetained,
              data.totalCommissionDeducted,
              data.totalNetPayable,
            ],
          ],
        );

      return (
        <div className="grid gap-16">
          <div className="flex flex-wrap items-center justify-between gap-11">
            <p className="text-caption text-muted">
              Tổng hợp công nợ đối soát trả từng hãng bay theo sổ hạch toán (cấp
              chiều). Tổng cột <strong>Thực trả cho hãng</strong> khớp tuyệt đối
              với tab Doanh thu đại lý.
            </p>
            <div className="flex flex-wrap gap-11 print:hidden">
              <button type="button" onClick={exportCsv} className={pillLine}>
                Xuất CSV
              </button>
              <button type="button" onClick={printPage} className={pillLine}>
                In báo cáo
              </button>
            </div>
          </div>

          <div className="grid gap-16 sm:grid-cols-4">
            <div className="card p-16">
              <span className="text-caption text-muted">Số chiều phát sinh</span>
              <p className="text-heading font-bold text-ink mt-4">
                {data.totalJourneys.toLocaleString("vi-VN")}
              </p>
            </div>
            <div className="card p-16">
              <span className="text-caption text-muted">
                Tiền vé & hành lý ròng
              </span>
              <p className="text-heading font-bold text-ink mt-4">
                {vnd(data.totalFareAndBaggage)}
              </p>
            </div>
            <div className="card p-16">
              <span className="text-caption text-muted">
                Voucher hãng tài trợ
              </span>
              <p className="text-heading font-bold text-danger mt-4">
                {vnd(data.totalAirlineVoucherCost)}
              </p>
            </div>
            <div className="card-hi p-16">
              <span className="text-caption text-muted">
                Tổng thực trả cho hãng
              </span>
              <p className="text-heading font-bold text-ink mt-4">
                {vnd(data.totalNetPayable)}
              </p>
            </div>
          </div>

          <div className={tableBox}>
            <table
              aria-label="Báo cáo đối soát hãng bay"
              className="w-full border-collapse"
            >
              <thead>
                <tr>
                  <th className={th}>Hãng bay</th>
                  <th className={th}>Số chiều</th>
                  <th className={th}>Hoa hồng BQ</th>
                  <th className={th}>Tiền vé & hành lý</th>
                  <th className={th}>Voucher hãng</th>
                  <th className={th}>Phí hoàn/đổi hãng hưởng</th>
                  <th className={th}>Hoa hồng trích ĐL</th>
                  <th className={th}>Thực trả cho hãng</th>
                </tr>
              </thead>
              <tbody>
                {data.items.length === 0 ? (
                  <tr>
                    <td colSpan={8} className={`${td} text-muted text-center`}>
                      Chưa có dữ liệu đối soát trong khoảng thời gian này.
                    </td>
                  </tr>
                ) : (
                  data.items.map((item) => (
                    <tr key={item.airlineCode}>
                      <td className={`${td} font-bold`}>
                        {item.airlineCode} – {item.airlineName}
                      </td>
                      <td className={td}>{item.journeyCount}</td>
                      <td className={`${td} font-mono`}>
                        {item.avgCommissionRate}%
                      </td>
                      <td className={td}>{vnd(item.fareAndBaggage)}</td>
                      <td className={`${td} text-danger`}>
                        {vnd(item.airlineVoucherCost)}
                      </td>
                      <td className={td}>{vnd(item.feeRetained)}</td>
                      <td className={td}>{vnd(item.commissionDeducted)}</td>
                      <td className={`${td} font-bold`}>
                        {vnd(item.netPayable)}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      );
    }

    const data = res.data as Sales;
    const exportCsv = () =>
      downloadCsv(
        `doanh-so-tuyen-bay_${from}_${to}`,
        ["Tuyến bay", "Số lượng vé", "Doanh số vé (VND)"],
        [
          ...data.items.map((item) => [
            item.groupName,
            item.ticketCount,
            item.revenue,
          ]),
          ["Tổng cộng", data.totalTickets, data.totalRevenue],
        ],
      );
    return (
      <div className="grid gap-16">
        <div className="flex flex-wrap justify-end gap-11 print:hidden">
          <button type="button" onClick={exportCsv} className={pillLine}>
            Xuất CSV
          </button>
          <button type="button" onClick={printPage} className={pillLine}>
            In báo cáo
          </button>
        </div>
        <div className="grid gap-16 sm:grid-cols-2">
          <div className="card p-16">
            <span className="text-caption text-muted">
              Tổng số vé xuất kỳ này (chặng đang hiệu lực)
            </span>
            <p className="text-heading font-bold text-ink mt-4">
              {data.totalTickets.toLocaleString("vi-VN")} vé
            </p>
          </div>
          <div className="card p-16">
            <span className="text-caption text-muted">
              Tổng doanh số vé theo tuyến
            </span>
            <p className="text-heading font-bold text-ink mt-4">
              {vnd(data.totalRevenue)}
            </p>
          </div>
        </div>

        <div className={tableBox}>
          <table
            aria-label="Báo cáo doanh số theo tuyến bay"
            className="w-full border-collapse"
          >
            <thead>
              <tr>
                <th className={th}>Tuyến bay</th>
                <th className={th}>Số lượng vé</th>
                <th className={th}>Doanh số vé</th>
              </tr>
            </thead>
            <tbody>
              {data.items.map((item) => (
                <tr key={item.groupKey}>
                  <td className={`${td} font-bold`}>{item.groupName}</td>
                  <td className={td}>{item.ticketCount} vé</td>
                  <td className={`${td} font-bold`}>{vnd(item.revenue)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    );
  }

  if (tab === "cash-flow") {
    const data = res.data as CashFlow;
    const exportCsv = () =>
      downloadCsv(
        `bao-cao-dong-tien-gmv_${from}_${to}`,
        [
          "Thời kỳ",
          "Tiền thu qua cổng (VND)",
          "Tiền hoàn qua cổng (VND)",
          "Dòng tiền ròng qua cổng (VND)",
        ],
        [
          ...data.items.map((item) => [
            periodLabel(item.period, periodGroupBy),
            item.charged,
            item.refunded,
            item.net,
          ]),
          ["Tổng cộng", data.totalCharged, data.totalRefunded, data.netRevenue],
        ],
      );
    return (
      <div className="grid gap-16">
        <div className="flex flex-wrap items-center justify-between gap-11">
          <p className="text-caption text-muted">
            Phản ánh toàn bộ tiền mặt thực thu và thực chi qua cổng thanh toán
            VNPay/thủ công (bao gồm cả các khoản thu lỗi{" "}
            <code>INVALID_PAYMENT</code> đang chờ hoàn), khác với doanh thu thực
            của đại lý ở tab Doanh thu đại lý.
          </p>
          <div className="flex flex-wrap gap-11 print:hidden">
            <button type="button" onClick={exportCsv} className={pillLine}>
              Xuất CSV
            </button>
            <button type="button" onClick={printPage} className={pillLine}>
              In báo cáo
            </button>
          </div>
        </div>
        <div className="grid gap-16 sm:grid-cols-3">
          <div className="card p-16">
            <span className="text-caption text-muted">
              Tổng thu qua cổng (CHARGE)
            </span>
            <p className="text-heading font-bold text-ink mt-4">
              {vnd(data.totalCharged)}
            </p>
          </div>
          <div className="card p-16">
            <span className="text-caption text-muted">
              Tổng hoàn qua cổng (REFUND)
            </span>
            <p className="text-heading font-bold text-danger mt-4">
              {vnd(data.totalRefunded)}
            </p>
          </div>
          <div className="card p-16">
            <span className="text-caption text-muted">
              Dòng tiền ròng qua cổng thanh toán
            </span>
            <p className="text-heading font-bold text-ink mt-4">
              {vnd(data.netRevenue)}
            </p>
          </div>
        </div>

        <div className={tableBox}>
          <table
            aria-label="Báo cáo dòng tiền cổng thanh toán"
            className="w-full border-collapse"
          >
            <thead>
              <tr>
                <th className={th}>Thời kỳ</th>
                <th className={th}>Tiền thu</th>
                <th className={th}>Tiền hoàn</th>
                <th className={th}>Dòng tiền ròng</th>
              </tr>
            </thead>
            <tbody>
              {data.items.map((item) => (
                <tr key={item.period}>
                  <td className={`${td} font-bold font-mono`}>
                    {periodLabel(item.period, periodGroupBy)}
                  </td>
                  <td className={td}>{vnd(item.charged)}</td>
                  <td className={`${td} text-danger`}>{vnd(item.refunded)}</td>
                  <td className={`${td} font-bold`}>{vnd(item.net)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    );
  }

  const data = res.data as LoadFactor;
  const exportCsv = () =>
    downloadCsv(
      `bao-cao-lap-day_${from}_${to}`,
      [
        "Chuyến",
        "Tuyến bay",
        "Cất cánh (giờ Việt Nam)",
        "Tổng ghế",
        "Ghế đã lấp",
        "Tỉ lệ lấp đầy (%)",
      ],
      data.items.map((item) => [
        item.flightNumber,
        `${item.departureAirport} -> ${item.arrivalAirport}`,
        `${dmy(item.departureTime)} ${clock(item.departureTime)}`,
        item.totalSeats,
        item.occupiedSeats,
        item.loadFactorPercent.toFixed(1),
      ]),
    );
  return (
    <div className="grid gap-16">
      <div className="flex flex-wrap justify-end gap-11 print:hidden">
        <button type="button" onClick={exportCsv} className={pillLine}>
          Xuất CSV
        </button>
        <button type="button" onClick={printPage} className={pillLine}>
          In báo cáo
        </button>
      </div>
      <div className="card p-16">
        <span className="text-caption text-muted">
          Tỉ lệ lấp đầy bình quân toàn bộ chuyến
        </span>
        <p className="text-heading font-bold text-ink mt-4">
          {data.averageLoadFactorPercent.toFixed(1)}%
        </p>
      </div>

      <div className={tableBox}>
        <table
          aria-label="Báo cáo tỉ lệ lấp đầy"
          className="w-full border-collapse"
        >
          <thead>
            <tr>
              <th className={th}>Chuyến</th>
              <th className={th}>Tuyến bay</th>
              <th className={th}>Cất cánh (giờ Việt Nam)</th>
              <th className={th}>Tổng ghế</th>
              <th className={th}>Ghế đã lấp</th>
              <th className={th}>Tỉ lệ lấp đầy</th>
            </tr>
          </thead>
          <tbody>
            {data.items.map((item) => (
              <tr key={item.flightId}>
                <td className={`${td} font-bold`}>{item.flightNumber}</td>
                <td
                  className={td}
                >{`${item.departureAirport} → ${item.arrivalAirport}`}</td>
                <td className={td}>
                  {dmy(item.departureTime)} {clock(item.departureTime)}
                </td>
                <td className={td}>{item.totalSeats}</td>
                <td className={td}>{item.occupiedSeats}</td>
                <td className={`${td} font-bold`}>
                  {item.loadFactorPercent.toFixed(1)}%
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
