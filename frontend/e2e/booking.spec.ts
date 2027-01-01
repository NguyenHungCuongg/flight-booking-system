import {
  expect,
  test,
  type Locator,
  type Page,
  type Request,
} from "@playwright/test";

// C-07, C-08, C-09 trên backend thật (profile dev). Seed: ngày mai có VJ123 HAN→SGN 08:00–10:10 gói Eco 990.000 đ,
// QH201 HAN→SGN, VN651 SGN→SIN (V106); hành lý VJ 15, 20, 25, 30 kg, mức 20 kg 350.000 đ (V103); WELCOME10 giảm 10%
// (V104); customer@demo.local (V105). Trình duyệt ở múi giờ New York: giờ trên màn hình phải là giờ sân bay (TDD §7).
test.use({ timezoneId: "America/New_York" });

import { uniqueCccd } from "./helpers";

/** Ngày theo giờ Việt Nam, n ngày sau hôm nay (yyyy-mm-dd). */
const day = (n: number) =>
  new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Ho_Chi_Minh" }).format(
    Date.now() + n * 86_400_000,
  );

const search = (q: Record<string, string>) =>
  "/flights?" +
  new URLSearchParams({
    adults: "1",
    children: "0",
    infants: "0",
    cabin: "ECONOMY",
    ...q,
  });

const field = (scope: Page | Locator, label: string) =>
  scope.getByLabel(label, { exact: true });

const group = (page: Page, name: string) =>
  page.getByRole("group", { name, exact: true });

async function login(page: Page, email: string, password: string) {
  await field(page, "Email").fill(email);
  await field(page, "Mật khẩu").fill(password);
  await page.getByRole("button", { name: "Đăng nhập" }).click();
}

/** Mở chi tiết một hành trình trên C-02 rồi chọn gói. */
async function choose(page: Page, card: string, fare: string) {
  const it = page.getByRole("article", { name: card });
  await it.getByRole("button", { name: "Xem gói vé", exact: true }).click();
  await it.getByRole("button", { name: `Chọn gói ${fare}` }).click();
}

async function fillPassenger(
  scope: Locator,
  p: {
    last: string;
    first: string;
    gender: "Nam" | "Nữ";
    dob: string;
    cccd?: string;
  },
) {
  await field(scope, "Họ").fill(p.last);
  await field(scope, "Tên đệm và tên").fill(p.first);
  await field(scope, "Giới tính").selectOption({ label: p.gender });
  await field(scope, "Ngày sinh").fill(p.dob);
  if (p.cccd) {
    await field(scope, "Số CCCD").fill(p.cccd);
  }
}

const isBagQuote = (r: Request) =>
  r.method() === "POST" &&
  r.url().endsWith("/api/bookings/quote") &&
  r.postDataJSON().baggage.length > 0;

test("đặt vé từ C-07 tới VNPay, hết hạn rồi huỷ trên C-09", async ({
  page,
}) => {
  test.slow();
  // Tài khoản mới mỗi lần chạy: WELCOME10 chỉ dùng được một lần mỗi tài khoản (BR-30 điều kiện 5).
  const email = `e2e-${test.info().testId}-${Date.now()}@example.com`;
  await page.goto("/register");
  await field(page, "Họ và tên").fill("Trần Minh Khoa");
  await field(page, "Email").fill(email);
  await field(page, "Số điện thoại").fill("0912345678");
  await field(page, "Mật khẩu").fill("matkhau1");
  await page.getByRole("button", { name: "Tạo tài khoản" }).click();
  await expect(page).toHaveURL("/bookings");
  await expect(page.getByText("Bạn chưa có đặt chỗ nào.")).toBeVisible();

  // UF-01: chọn vé khi chưa đăng nhập, đăng nhập xong quay lại C-07 với lựa chọn còn nguyên.
  await page.context().clearCookies();
  await page.goto(search({ from: "HAN", to: "SGN", date: day(1) }));
  await choose(page, "Vietjet Air VJ123", "Eco");
  await expect(page).toHaveURL("/login?next=%2Fcheckout");
  await login(page, email, "matkhau1");
  await expect(page).toHaveURL("/checkout");
  // Header theo bước: bước 1 quay về đúng kết quả tìm, không có menu chính.
  const steps = page.getByRole("navigation", { name: "Các bước đặt vé" });
  await expect(
    steps.getByRole("link", { name: "1. Chọn chuyến" }),
  ).toHaveAttribute(
    "href",
    `/flights?from=HAN&to=SGN&date=${day(1)}&adults=1&children=0&infants=0&cabin=ECONOMY`,
  );
  await expect(steps.getByText("2. Thông tin hành khách")).toHaveAttribute(
    "aria-current",
    "step",
  );
  await expect(page.getByRole("link", { name: "Đặt chỗ của tôi" })).toHaveCount(
    0,
  );
  await expect(page.getByRole("heading", { level: 1 })).toHaveText(
    "Hoàn tất đặt vé.",
  );
  await expect(page.getByRole("region", { name: "Hành trình" })).toContainText(
    "VJ123: 08:00 HAN → 10:10 SGN",
  );

  // Liên hệ điền sẵn từ tài khoản (FR-21); chuyến nội địa mặc định yêu cầu CCCD 12 số (spec §3.12).
  await expect(field(page, "Họ tên người liên hệ")).toHaveValue(
    "Trần Minh Khoa",
  );
  await expect(page.getByLabel("Số hộ chiếu")).toHaveCount(0);

  // Họ tên có dấu được bỏ dấu và viết hoa khi rời ô (BR-12, TDD §7).
  const adult = group(page, "Người lớn 1");
  await fillPassenger(adult, {
    last: "nguyễn",
    first: "văn  đức",
    gender: "Nam",
    dob: "1990-05-20",
    cccd: uniqueCccd(),
  });
  await expect(field(adult, "Họ")).toHaveValue("NGUYEN");
  await expect(field(adult, "Tên đệm và tên")).toHaveValue("VAN DUC");

  // Đủ thông tin thì tự báo giá (FR-20): giá vé 990.000 + phí dịch vụ đại lý nội địa 50.000 = 1.040.000 đ.
  const prices = page.getByRole("region", { name: "Bảng giá" });
  const total = prices.getByRole("definition").last();
  await expect(prices).toContainText("Chiều đi, người lớn × 1");
  await expect(prices).toContainText("Phí dịch vụ đại lý");
  await expect(total).toHaveText("1.040.000 đ");

  // Báo giá về sai thứ tự: phản hồi về trễ của lần sửa trước không được đè lần sửa sau.
  const bag = group(page, "Hành lý chiều đi").getByLabel("Người lớn 1", {
    exact: true,
  });
  await page.route("**/api/bookings/quote", async (route) => {
    if (isBagQuote(route.request())) {
      await new Promise((r) => setTimeout(r, 1500));
    }
    await route.continue();
  });
  const slowSent = page.waitForRequest(isBagQuote);
  const slowDone = page.waitForResponse((r) => isBagQuote(r.request()));
  await bag.selectOption({ index: 2 }); // 20 kg
  await slowSent;
  await bag.selectOption({ index: 0 }); // Không mua thêm
  await slowDone;
  await page.waitForTimeout(500); // để trang xử lý xong phản hồi về trễ
  await expect(total).toHaveText("1.040.000 đ");
  await page.unroute("**/api/bookings/quote");

  await bag.selectOption({ index: 2 });
  await expect(prices).toContainText("Chiều đi, hành lý");
  await expect(total).toHaveText("1.390.000 đ");

  // Voucher sai báo ngay dưới ô; Enter trong ô voucher không giữ chỗ (FR-23).
  const voucher = field(page, "Mã giảm giá");
  await voucher.fill("KHONGCO");
  await voucher.press("Enter");
  await expect(page.getByText("Mã giảm giá không tồn tại")).toBeVisible();
  await expect(page).toHaveURL("/checkout");
  await voucher.fill("welcome10");
  await page.getByRole("button", { name: "Áp dụng" }).click();
  await expect(prices).toContainText("Giảm giá WELCOME10");
  // WELCOME10 (AGENCY 10% trên 1.390.000 = 139.000) -> 1.251.000 đ.
  await expect(total).toHaveText("1.251.000 đ");

  // Bấm đúp "Giữ chỗ" chỉ tạo một booking (FR-24).
  await page.getByRole("button", { name: "Giữ chỗ", exact: true }).dblclick();
  await expect(page).toHaveURL(/\/bookings\/[A-Z0-9]{6}$/);
  const code = page.url().slice(-6);
  const mine = await (await page.request.get("/api/bookings")).json();
  expect(mine.content.map((b: { code: string }) => b.code)).toEqual([code]);

  // Lựa chọn đã dùng thì xoá: mở lại C-07 không giữ chỗ lần nữa được.
  await page.goto("/checkout");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText(
    "Chưa có chuyến bay nào được chọn.",
  );
  // C-09: tiêu đề, đếm ngược, giờ sân bay, hành khách, vé chưa xuất, bảng giá (FR-41).
  await page.goto(`/bookings/${code}`);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText(
    `Đặt chỗ ${code}.`,
  );
  await expect(page.getByText("Chờ thanh toán", { exact: true })).toBeVisible();
  await expect(page.getByText(/^Còn \d{2}:\d{2} để thanh toán$/)).toBeVisible();
  await expect(page.getByRole("region", { name: "Hành trình" })).toContainText(
    "VJ123: 08:00 HAN → 10:10 SGN",
  );
  const passengers = page.getByRole("region", { name: "Hành khách" });
  await expect(passengers).toContainText("NGUYEN VAN DUC");
  await expect(passengers).toContainText("Vé VJ123: chưa xuất vé");
  await expect(passengers).toContainText("Hành lý mua thêm chiều đi: 20 kg");
  await expect(
    page
      .getByRole("region", { name: "Bảng giá" })
      .getByRole("definition")
      .last(),
  ).toHaveText("1.251.000 đ");

  // Thanh toán: chuyển sang VNPay với đúng số tiền (vnp_Amount = tiền × 100). Trang VNPay giả lập, không cần mạng.
  await page.route("https://sandbox.vnpayment.vn/**", (route) =>
    route.fulfill({ contentType: "text/html", body: "<h1>VNPay sandbox</h1>" }),
  );
  await page.getByRole("button", { name: /^Thanh toán/ }).click();
  await expect(page).toHaveURL(
    /^https:\/\/sandbox\.vnpayment\.vn\/paymentv2\/vpcpay\.html\?.*vnp_Amount=125100000/,
  );

  // Return URL báo thất bại (FR-30): có thông báo, lượt thu còn chờ, vẫn thanh toán lại được.
  await page.goto(`/bookings/${code}?payment=failed`);
  await expect(page.getByText("Thanh toán chưa thành công.")).toBeVisible();
  await expect(
    page.getByRole("region", { name: "Lịch sử thanh toán" }),
  ).toContainText("Thanh toán, đang xử lý, 1.251.000 đ");
  await expect(page.getByRole("button", { name: /^Thanh toán/ })).toBeVisible();

  // Hết hạn giữ chỗ khi đang mở trang thì ẩn nút thanh toán (BR-41). Chỉ đồng hồ trình duyệt chạy nhanh 16 phút.
  await page.clock.install();
  await page.reload();
  await expect(page.getByText(/^Còn \d{2}:\d{2} để thanh toán$/)).toBeVisible();
  await page.clock.fastForward("16:00");
  await expect(page.getByText("Đã hết hạn giữ chỗ.")).toBeVisible();
  await expect(page.getByRole("button", { name: /^Thanh toán/ })).toHaveCount(
    0,
  );

  // Huỷ giữ chỗ (FR-33): hỏi lại, rồi booking thành Đã huỷ.
  page.once("dialog", (dialog) => dialog.accept());
  await page.getByRole("button", { name: "Huỷ giữ chỗ" }).click();
  await expect(page.getByText("Đã huỷ", { exact: true })).toBeVisible();
  await expect(page.getByRole("button", { name: "Huỷ giữ chỗ" })).toHaveCount(
    0,
  );
  // C-08 (FR-40): đúng một booking (bấm đúp không tạo thêm), giờ sân bay, lọc theo trạng thái.
  await page.goto("/bookings");
  const rows = page
    .getByRole("list", { name: "Danh sách đặt chỗ" })
    .getByRole("listitem");
  await expect(rows).toHaveCount(1);
  await expect(rows.first()).toContainText(`${code}, Đã huỷ`);
  await expect(rows.first()).toContainText("Chiều đi: HAN → SGN, 08:00");
  await page
    .getByRole("navigation", { name: "Lọc theo trạng thái" })
    .getByRole("link", { name: "Chờ thanh toán" })
    .click();
  await expect(page).toHaveURL("/bookings?status=PENDING_PAYMENT");
  await expect(
    page.getByText("Không có đặt chỗ nào ở trạng thái này."),
  ).toBeVisible();

  // Return URL không xác định được booking thì về C-08 kèm ?payment=failed (Plan 12).
  await page.goto("/bookings?payment=failed");
  await expect(page.getByText("Thanh toán chưa thành công.")).toBeVisible();
  await rows.first().getByRole("link").click();
  await expect(page).toHaveURL(`/bookings/${code}`);
});

test("hành trình quốc tế hỏi hộ chiếu, báo giá đánh dấu đúng ô sai", async ({
  page,
}) => {
  await page.goto(
    search({ from: "SGN", to: "SIN", date: day(1), children: "1" }),
  );
  await choose(page, "Vietnam Airlines VN651", "Economy Lite");
  await expect(page).toHaveURL("/login?next=%2Fcheckout");
  await login(page, "customer@demo.local", "Demo@1234");
  await expect(page).toHaveURL("/checkout");

  const adult = group(page, "Người lớn 1");
  const child = group(page, "Trẻ em 1");
  await fillPassenger(adult, {
    last: "tran",
    first: "thi mai",
    gender: "Nữ",
    dob: "1985-02-14",
  });
  await field(adult, "Quốc tịch").fill("vn");
  await field(adult, "Số hộ chiếu").fill("c1234567");
  await field(adult, "Ngày hết hạn hộ chiếu").fill(day(800));
  await expect(field(adult, "Quốc tịch")).toHaveValue("VN");
  await expect(field(adult, "Số hộ chiếu")).toHaveValue("C1234567");

  // Trẻ em khai ngày sinh của người lớn (BR-10), hộ chiếu chỉ còn 30 ngày (BR-13).
  await fillPassenger(child, {
    last: "tran",
    first: "minh an",
    gender: "Nam",
    dob: "1990-01-01",
  });
  await field(child, "Quốc tịch").fill("VN");
  await field(child, "Số hộ chiếu").fill("C7654321");
  await field(child, "Ngày hết hạn hộ chiếu").fill(day(30));

  await expect(
    child.getByText("Theo ngày sinh, hành khách là người lớn tại ngày bay"),
  ).toBeVisible();
  await expect(
    child.getByText(
      "Hộ chiếu phải còn hạn ít nhất 6 tháng tính từ ngày bay của chặng cuối",
    ),
  ).toBeVisible();
  await expect(field(child, "Ngày sinh")).toHaveAttribute(
    "aria-invalid",
    "true",
  );

  // Bấm "Giữ chỗ" vẫn ở lại C-07, giữ nguyên lỗi theo ô (APP_FLOW C-07).
  await page.getByRole("button", { name: "Giữ chỗ", exact: true }).click();
  await expect(
    page.getByText("Thông tin hành khách chưa hợp lệ"),
  ).toBeVisible();
  await expect(page).toHaveURL("/checkout");
});

test("chuyến không còn bán thì quay lại C-02 kèm thông báo", async ({
  page,
}) => {
  const d = day(1);
  await page.goto(search({ from: "HAN", to: "SGN", date: d }));
  await choose(page, "Bamboo Airways QH201", "Economy Saver");
  await expect(page).toHaveURL("/login?next=%2Fcheckout");
  await login(page, "customer@demo.local", "Demo@1234");
  await expect(page).toHaveURL("/checkout");

  // Giả lập chuyến bị gỡ sau khi khách chọn: id chuyến không tồn tại.
  await page.evaluate(() => {
    const s = JSON.parse(sessionStorage.getItem("skyline.selection") ?? "{}");
    s.journeys[0].flightIds = [2147483647];
    sessionStorage.setItem("skyline.selection", JSON.stringify(s));
  });
  await page.reload();
  await fillPassenger(group(page, "Người lớn 1"), {
    last: "le",
    first: "van binh",
    gender: "Nam",
    dob: "1988-08-08",
    cccd: uniqueCccd(),
  });
  // Báo giá đã báo lỗi ngay khi đủ thông tin.
  await expect(
    page.getByText("Chuyến bay đã chọn không còn được bán"),
  ).toBeVisible();

  await page.getByRole("button", { name: "Giữ chỗ", exact: true }).click();
  await expect(page).toHaveURL(
    `/flights?from=HAN&to=SGN&date=${d}&adults=1&children=0&infants=0&cabin=ECONOMY&unavailable=1`,
  );
  await expect(
    page.getByText("Chuyến bay bạn chọn không còn đủ chỗ hoặc đã ngừng bán."),
  ).toBeVisible();
  await expect(page.getByRole("heading", { level: 1 })).toHaveText(
    "Chọn chuyến bay.",
  );
});
