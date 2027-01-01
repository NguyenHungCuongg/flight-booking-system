import { expect, test, type Browser, type Page } from "@playwright/test";
import type { Schemas } from "../src/lib/api";
import { csrfHeaders, day, field, paidReturn, register, uniqueCccd } from "./helpers";

// E2E tổng hợp 5 phần nâng cấp nghiệp vụ OTA (spec 2026-12-30, Task 12 Step 2).
test.use({ timezoneId: "America/New_York" });

async function loginAs(page: Page, email: string, password = "Demo@1234") {
  await page.context().clearCookies();
  await page.goto("/login");
  await field(page, "Email").fill(email);
  await field(page, "Mật khẩu").fill(password);
  await page.getByRole("button", { name: "Đăng nhập" }).click();
  await expect(page).not.toHaveURL(/\/login/);
}

async function otherPage(browser: Browser) {
  const ctx = await browser.newContext({
    baseURL: test.info().project.use.baseURL,
    timezoneId: "America/New_York",
  });
  return ctx.newPage();
}

test("OTA-1: phân quyền động — tạo nhóm, cấp quyền, sidebar thu gọn và thu hồi hiệu lực tức thì", async ({
  page,
  browser,
}) => {
  test.slow();
  await loginAs(page, "admin@demo.local");
  await expect(page).toHaveURL("/staff/bookings");

  const suffix = String(Date.now()).slice(-6);
  const roleCode = `PROMO_${suffix}`;
  const roleName = `Khuyến mãi ${suffix}`;
  const userEmail = `promo.${suffix}@example.com`;
  let createdRoleId: number | null = null;
  let createdUserId: number | null = null;

  try {
    // 1. Tạo nhóm mới ở /admin/groups
    await page.goto("/admin/groups");
    await page.getByRole("button", { name: "+ Thêm nhóm người dùng" }).click();
    const dialog = page.getByRole("dialog");
    await field(dialog, "Mã nhóm").fill(roleCode);
    await field(dialog, "Tên nhóm hiển thị").fill(roleName);
    await field(dialog, "Mô tả").fill("Nhóm thử nghiệm phân quyền động");
    await dialog.getByRole("button", { name: "Tạo nhóm" }).click();
    await expect(dialog).toHaveCount(0);
    await expect(page.getByRole("cell", { name: roleName })).toBeVisible();

    const roles = (await (await page.request.get("/api/admin/roles")).json()) as Schemas["RoleResponse"][];
    createdRoleId = roles.find((r) => r.code === roleCode)!.id;

    // 2. Cấp đúng 2 quyền VOUCHER_MANAGE và REPORT_VIEW trên ma trận /admin/permissions
    await page.goto("/admin/permissions");
    const matrix = page.getByRole("table", { name: "Ma trận phân quyền" });
    await expect(matrix).toBeVisible();
    const grantBox = (permName: string) =>
      matrix
        .getByRole("row")
        .filter({ hasText: permName })
        .getByRole("checkbox", { name: new RegExp(roleName) });

    const waitPermissionPut = () =>
      page.waitForResponse(
        (r) =>
          r.url().includes("/api/admin/permissions") &&
          r.request().method() === "PUT" &&
          r.ok(),
      );

    await Promise.all([waitPermissionPut(), grantBox("Quản lý mã giảm giá").check()]);
    await Promise.all([
      waitPermissionPut(),
      grantBox("Xem báo cáo doanh thu & đối soát").check(),
    ]);

    // 3. Tạo tài khoản thuộc nhóm mới
    const headers = await csrfHeaders(page);
    const userRes = await page.request.post("/api/admin/users", {
      headers,
      data: {
        email: userEmail,
        password: "Password1",
        fullName: "Nhân Viên Khuyến Mãi",
        phone: "0901234567",
        roleId: createdRoleId,
      } satisfies Schemas["CreateUserRequest"],
    });
    expect(userRes.status(), await userRes.text()).toBe(201);
    createdUserId = ((await userRes.json()) as Schemas["UserResponse"]).id;

    // 4. Đăng nhập bằng tài khoản mới: sidebar chỉ hiển thị đúng 2 mục Voucher & Báo cáo
    const promoPage = await otherPage(browser);
    await loginAs(promoPage, userEmail, "Password1");
    await expect(promoPage).toHaveURL("/admin/vouchers");
    const navLinks = promoPage
      .getByRole("navigation", { name: "Điều hướng quản trị" })
      .getByRole("link");
    await expect(navLinks).toHaveCount(2);
    await expect(navLinks.nth(0)).toContainText("Voucher");
    await expect(navLinks.nth(1)).toContainText("Báo cáo");

    await promoPage.goto("/admin/reports");
    await expect(promoPage.getByRole("heading", { level: 1 })).toHaveText("Báo cáo & Đối soát OTA.");

    // 5. Admin thu hồi REPORT_VIEW -> chờ PUT hoàn tất rồi reload: tài khoản bị chặn ngay (Review Focus #1)
    await Promise.all([
      waitPermissionPut(),
      grantBox("Xem báo cáo doanh thu & đối soát").uncheck(),
    ]);
    await promoPage.reload();
    await expect(promoPage.getByRole("heading", { level: 1 })).toHaveText("Không có quyền truy cập.");
    expect((await promoPage.request.get("/api/admin/reports/agency-revenue?from=2026-01-01&to=2026-01-01&groupBy=DAY")).status()).toBe(403);
    await promoPage.context().close();
  } finally {
    const headers = await csrfHeaders(page);
    if (createdUserId) {
      await page.request.delete(`/api/admin/users/${createdUserId}`, { headers });
    }
    if (createdRoleId) {
      await page.request.delete(`/api/admin/roles/${createdRoleId}`, { headers });
    }
  }
});

test("OTA-2: hạng ghế động, gói giá động, giá cơ sở × hệ số và tìm kiếm khách hàng", async ({
  page,
}) => {
  test.slow();
  await loginAs(page, "admin@demo.local");
  const suffix = String(Date.now()).slice(-5);
  const cabinCode = `E2E_CAB_${suffix}`;
  const cabinName = `Hạng thử ${suffix}`;
  const fareName = `Gói thử ${suffix}`;
  const flightNumber = `VN${String((Date.now() % 8000) + 1000)}`;
  const flightDate = day(22);

  let fareId: number | null = null;
  let flightId: number | null = null;

  try {
    // 1. Tạo hạng ghế động trên /admin/cabin-classes
    await page.goto("/admin/cabin-classes");
    await page.getByRole("button", { name: "+ Thêm hạng ghế" }).click();
    let dialog = page.getByRole("dialog");
    await field(dialog, "Mã hạng ghế (in hoa, số hoặc _)").fill(cabinCode);
    await field(dialog, "Tên hiển thị").fill(cabinName);
    await field(dialog, "Hệ số quy đổi giá (0.01–20.00)").fill("2.00");
    await dialog.getByRole("button", { name: "Lưu hạng ghế" }).click();
    await expect(dialog).toHaveCount(0);
    await expect(page.getByRole("cell", { name: cabinCode })).toBeVisible();

    // 2. Tạo gói giá thuộc hạng ghế mới trên /admin/fare-families
    await page.goto("/admin/fare-families");
    await page.getByRole("button", { name: "+ Thêm gói giá" }).click();
    dialog = page.getByRole("dialog");
    await field(dialog, "Hãng bay").selectOption("VN");
    await field(dialog, "Hạng ghế").selectOption(cabinCode);
    await field(dialog, "Tên gói giá").fill(fareName);
    await field(dialog, "Hệ số gói giá (0.01–10.00)").fill("1.50");
    await field(dialog, "Quyền lợi đi kèm (hiển thị cho khách)").fill("Phòng chờ VIP E2E");
    await dialog.getByRole("button", { name: "Lưu gói giá" }).click();
    await expect(dialog).toHaveCount(0);

    const fares = (await (
      await page.request.get(`/api/admin/fare-families?airline=VN&cabinClass=${cabinCode}`)
    ).json()) as Schemas["FareFamilyResponse"][];
    fareId = fares.find((f) => f.name === fareName)!.id;

    // 3. Tạo chuyến bay bằng form với giá cơ sở 1.000.000 -> gợi ý = 1.000.000 × 2.0 × 1.5 = 3.000.000; sửa tay override 3.150.000
    await page.goto("/admin/flights/new");
    const form = page.locator("form", {
      has: page.getByRole("button", { name: "Phát hành chuyến bay" }),
    });
    await field(form, "Hãng hàng không").selectOption("VN");
    await field(form, "Số hiệu chuyến bay").fill(flightNumber);
    await field(form, "Sân bay đi").selectOption("HAN");
    await field(form, "Sân bay đến").selectOption("DAD");
    await field(form, "Giờ cất cánh (giờ địa phương)").fill("04:15");
    await field(form, "Thời lượng bay (phút)").fill("80");
    await field(form, "Loại máy bay").fill("Airbus A321");
    await field(form, "Ngày bay").fill(flightDate);
    await field(form, "Giá cơ sở (₫)").fill("1000000");

    // Mở ghế cho hạng mới và kiểm tra giá gợi ý 3.000.000 rồi override thành 3.150.000
    await form.locator(`input[name="cabin_${cabinCode}"]`).fill("20");
    const priceInput = field(form, `Giá vé ${fareName} (₫)`);
    await expect(priceInput).toHaveValue("3000000");
    await priceInput.fill("3150000");
    await expect(form).toContainText("Tùy chỉnh");

    await form.getByRole("button", { name: "Phát hành chuyến bay" }).click();
    await expect(page.getByText("Đã tạo thành công: 1 chuyến bay.")).toBeVisible();

    const listRes = (await (
      await page.request.get(`/api/staff/flights?q=${flightNumber}`)
    ).json()) as Schemas["PagedModelFlightView"];
    flightId = listRes.content[0].id;

    // 4. Khách hàng tìm thấy chuyến bay theo hạng ghế động mới tạo
    await page.goto(
      `/flights?from=HAN&to=DAD&date=${flightDate}&adults=1&children=0&infants=0&cabin=${cabinCode}`,
    );
    const card = page.getByRole("article", { name: `Vietnam Airlines ${flightNumber}` });
    await expect(card).toBeVisible();
    await expect(card).toContainText("3.150.000 đ");
  } finally {
    const headers = await csrfHeaders(page);
    if (flightId) await page.request.delete(`/api/admin/flights/${flightId}`, { headers });
    if (fareId) await page.request.delete(`/api/admin/fare-families/${fareId}`, { headers });
    await page.request.delete(`/api/admin/cabin-classes/${cabinCode}`, { headers });
  }
});

test("OTA-3: định danh hành khách CCCD và chặn chồng lịch bay cùng CCCD nhưng cho phép khác CCCD", async ({
  page,
  browser,
}) => {
  test.slow();
  const d = day(12);
  const sharedCccd = uniqueCccd();
  const otherCccd = uniqueCccd();

  // Lấy 2 chuyến cùng khung giờ sáng HAN->SGN ngày d (VN213 06:00-08:10 và VJ123 08:00-10:10)
  const searchRes = (await (
    await page.request.get(
      `/api/flights/search?from=HAN&to=SGN&date=${d}&adults=1&children=0&infants=0&cabin=ECONOMY`,
    )
  ).json()) as Schemas["SearchResult"];
  const vn213 = searchRes.itineraries.find(
    (x) => x.segments.length === 1 && x.segments[0].flightNumber === "VN213",
  )!;
  const vj123 = searchRes.itineraries.find(
    (x) => x.segments.length === 1 && x.segments[0].flightNumber === "VJ123",
  )!;

  // Tài khoản A giữ chỗ VN213 cho sharedCccd
  const emailA = await register(page);
  const headersA = await csrfHeaders(page);
  const firstHold = await page.request.post("/api/bookings", {
    headers: headersA,
    data: {
      journeys: [
        {
          direction: "OUTBOUND",
          flightIds: [vn213.segments[0].flightId],
          fareFamilyId: vn213.fareOptions[0].fareFamilyId,
        },
      ],
      passengers: [
        {
          type: "ADULT",
          lastName: "NGUYEN",
          firstName: "MINH TUAN",
          gender: "MALE",
          dateOfBirth: "1991-05-10",
          idType: "CCCD",
          idNumber: sharedCccd,
        },
      ],
      baggage: [],
      contact: { name: "Nguyễn Minh Tuấn", email: emailA, phone: "0911111111" },
      voucherCode: "",
    },
  });
  expect(firstHold.status(), await firstHold.text()).toBe(201);

  // Tài khoản B đặt VJ123 chồng giờ cho CÙNG sharedCccd (kể cả có khoảng trắng) -> 409 PASSENGER_SCHEDULE_CONFLICT
  const pageB = await otherPage(browser);
  const emailB = await register(pageB);
  const headersB = await csrfHeaders(pageB);
  const spacedCccd = `${sharedCccd.slice(0, 4)} ${sharedCccd.slice(4, 8)} ${sharedCccd.slice(8)}`;
  const conflict = await pageB.request.post("/api/bookings", {
    headers: headersB,
    data: {
      journeys: [
        {
          direction: "OUTBOUND",
          flightIds: [vj123.segments[0].flightId],
          fareFamilyId: vj123.fareOptions[0].fareFamilyId,
        },
      ],
      passengers: [
        {
          type: "ADULT",
          lastName: "NGUYEN",
          firstName: "MINH TUAN",
          gender: "MALE",
          dateOfBirth: "1991-05-10",
          idType: "CCCD",
          idNumber: spacedCccd,
        },
      ],
      baggage: [],
      contact: { name: "Người Đặt Hộ", email: emailB, phone: "0922222222" },
      voucherCode: "",
    },
  });
  expect(conflict.status()).toBe(409);
  expect(((await conflict.json()) as { code: string }).code).toBe("PASSENGER_SCHEDULE_CONFLICT");
  await pageB.context().close();

  // Cùng tài khoản A đặt VJ123 chồng giờ cho hành khách KHÁC (otherCccd) -> thành công 201
  const differentPerson = await page.request.post("/api/bookings", {
    headers: headersA,
    data: {
      journeys: [
        {
          direction: "OUTBOUND",
          flightIds: [vj123.segments[0].flightId],
          fareFamilyId: vj123.fareOptions[0].fareFamilyId,
        },
      ],
      passengers: [
        {
          type: "ADULT",
          lastName: "TRAN",
          firstName: "QUOC BAO",
          gender: "MALE",
          dateOfBirth: "1993-07-15",
          idType: "CCCD",
          idNumber: otherCccd,
        },
      ],
      baggage: [],
      contact: { name: "Nguyễn Minh Tuấn", email: emailA, phone: "0911111111" },
      voucherCode: "",
    },
  });
  expect(differentPerson.status(), await differentPerson.text()).toBe(201);
});

test("OTA-4 & OTA-5: voucher hãng VN150K, hoàn vé + báo cáo đối soát 3 lớp khớp tuyệt đối và tìm nhanh Dashboard", async ({
  page,
}) => {
  test.setTimeout(180_000);
  const d = day(14);
  const cccd = uniqueCccd();
  const email = await register(page);

  // 1. Vào checkout chuyến VN213 -> thấy Phí dịch vụ đại lý, áp mã hãng VN150K, kiểm tra từ chối mã VJ100K
  await page.goto(
    `/flights?from=HAN&to=SGN&date=${d}&adults=1&children=0&infants=0&cabin=ECONOMY`,
  );
  const card = page.getByRole("article", { name: "Vietnam Airlines VN213" });
  await card.getByRole("button", { name: "Xem gói vé", exact: true }).click();
  await card.getByRole("button", { name: "Chọn gói Economy Classic" }).click();
  await expect(page).toHaveURL("/checkout");

  const pax = page.getByRole("group", { name: "Người lớn 1", exact: true });
  await field(pax, "Họ").fill("DO");
  await field(pax, "Tên đệm và tên").fill("MINH QUANG");
  await field(pax, "Giới tính").selectOption({ label: "Nam" });
  await field(pax, "Ngày sinh").fill("1990-04-12");
  await field(pax, "Số CCCD").fill(cccd);

  const prices = page.getByRole("region", { name: "Bảng giá" });
  await expect(prices).toContainText("Phí dịch vụ đại lý");
  await expect(prices).toContainText("50.000 đ");

  // VJ100K chỉ áp cho Vietjet Air -> bị từ chối trên chuyến VN213
  const voucher = field(page, "Mã giảm giá");
  await voucher.fill("VJ100K");
  await page.getByRole("button", { name: "Áp dụng" }).click();
  await expect(page.getByText(/Vietjet Air|chỉ áp dụng cho chuyến bay của hãng/i)).toBeVisible();

  // VN150K do hãng VN tài trợ -> áp thành công, hiện nhãn hãng tài trợ
  await voucher.fill("VN150K");
  await page.getByRole("button", { name: "Áp dụng" }).click();
  await expect(prices).toContainText("Giảm giá VN150K (hãng VN tài trợ)");

  await page.getByRole("button", { name: "Giữ chỗ", exact: true }).click();
  await expect(page).toHaveURL(/\/bookings\/[A-Z0-9]{6}$/);
  const code = page.url().slice(-6);

  // Thanh toán xuất vé để ghi sổ financial_entries
  const headers = await csrfHeaders(page);
  const payRes = await page.request.post(`/api/bookings/${code}/payments`, { headers });
  expect(payRes.ok()).toBe(true);
  const { paymentUrl } = (await payRes.json()) as Schemas["PaymentUrlResponse"];
  await page.goto(paidReturn(paymentUrl));
  await expect(page).toHaveURL(`/bookings/${code}?payment=success`);

  // 2. Khách gửi yêu cầu hoàn vé (gói Economy Classic cho phép hoàn) -> Admin duyệt & xác nhận hoàn thủ công
  const refundRes = await page.request.post(
    `/api/bookings/${code}/journeys/OUTBOUND/refund-requests`,
    { headers, data: { reason: "Kiểm thử đối soát sau hoàn vé OTA" } },
  );
  expect(refundRes.ok(), await refundRes.text()).toBe(true);
  const refundId = ((await refundRes.json()) as { id: number }).id;

  // 3. Admin kiểm tra báo cáo Doanh thu đại lý và Đối soát hãng bay cân bằng tuyệt đối cả trước và sau hoàn vé
  await loginAs(page, "admin@demo.local");
  const adminHeaders = await csrfHeaders(page);
  const today = day(0);
  const assertReconciled = async () => {
    const agencyRes = (await (
      await page.request.get(`/api/admin/reports/agency-revenue?from=${today}&to=${today}&groupBy=DAY`)
    ).json()) as Schemas["AgencyRevenueReport"];
    const settleRes = (await (
      await page.request.get(`/api/admin/reports/airline-settlement?from=${today}&to=${today}`)
    ).json()) as Schemas["AirlineSettlementReport"];
    expect(agencyRes.totalAgencyNetRevenue + agencyRes.totalAirlinePayable).toBe(
      agencyRes.totalSettledGmv,
    );
    expect(settleRes.totalNetPayable).toBe(agencyRes.totalAirlinePayable);
    return { agencyRes, settleRes };
  };

  const beforeRefund = await assertReconciled();
  expect(beforeRefund.agencyRes.totalSettledGmv).toBeGreaterThan(0);

  // Duyệt yêu cầu hoàn (sandbox trả 502 PAYMENT_GATEWAY_ERROR trên charge tự ký và lưu trạng thái APPROVED)
  // rồi xác nhận hoàn thủ công -> COMPLETED.
  const approveRes = await page.request.post(`/api/staff/refund-requests/${refundId}/approve`, {
    headers: adminHeaders,
  });
  expect([200, 502]).toContain(approveRes.status());
  const approvedBody = (await approveRes.json()) as { status?: string; code?: string };
  if (approveRes.status() === 502 || approvedBody.status === "APPROVED") {
    const manualRes = await page.request.post(
      `/api/staff/refund-requests/${refundId}/mark-manual`,
      { headers: adminHeaders, data: { note: "Hoàn thủ công kiểm thử OTA-4" } },
    );
    expect(manualRes.ok(), await manualRes.text()).toBe(true);
  }
  const afterRefund = await assertReconciled();
  expect(afterRefund.agencyRes.totalSettledGmv).toBeLessThan(
    beforeRefund.agencyRes.totalSettledGmv,
  );

  await page.goto("/admin/reports");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Báo cáo & Đối soát OTA.");
  await page.getByRole("tab", { name: "Đối soát & Doanh số" }).click();
  await expect(page.getByRole("table", { name: "Báo cáo đối soát hãng bay" })).toContainText("VN");

  // 4. Tìm kiếm Dashboard (Task 10 & 11):
  // /admin/flights: bấm chip nhanh khi vừa gõ Tìm nhanh không làm mất chữ đang nhập, và báo rõ lỗi khi fromDate > toDate
  await page.goto("/admin/flights");
  await field(page, "Tìm nhanh").fill("VN213");
  await page.getByRole("button", { name: "30 ngày tới" }).click();
  await expect(page).toHaveURL(/q=VN213/);
  await expect(page.getByRole("table", { name: "Danh sách chuyến bay" })).toContainText("VN213");
  await expect(page.getByRole("link", { name: "Xoá bộ lọc" })).toBeVisible();

  await page.goto(`/admin/flights?fromDate=${day(10)}&toDate=${day(5)}`);
  await expect(page.getByRole("alert").first()).toContainText(
    "Đến ngày không được nhỏ hơn từ ngày",
  );

  // /staff/bookings: tìm theo CCCD và theo họ tên có dấu tiếng Việt
  await page.goto("/staff/bookings");
  const bookingQuery = field(
    page,
    "Mã đặt chỗ, liên hệ hoặc hành khách (tên, CCCD/hộ chiếu)",
  );
  await bookingQuery.fill(cccd);
  await page.getByRole("button", { name: "Tìm", exact: true }).click();
  const rows = page.getByRole("table", { name: "Kết quả tra cứu" }).getByRole("row");
  await expect(rows).toHaveCount(2);
  await expect(rows.nth(1)).toContainText(code);
  await expect(rows.nth(1)).toContainText(email);

  await bookingQuery.fill("Đỗ Minh Quang");
  await page.getByRole("button", { name: "Tìm", exact: true }).click();
  await expect(page.getByRole("table", { name: "Kết quả tra cứu" })).toContainText(code);
});
