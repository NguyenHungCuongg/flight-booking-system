# Thiết kế nâng cấp nghiệp vụ OTA, phân quyền động và trải nghiệm quản trị

|               |                                                                            |
| ------------- | -------------------------------------------------------------------------- |
| Ngày          | 2026-12-30                                                                 |
| Trạng thái    | Hoàn thành — đã xong toàn bộ Phase 1–5/5 (Dynamic RBAC, Hạng ghế/Gói giá động, Định danh/Chặn trùng lịch bay, Kinh tế OTA / Báo cáo 3 lớp & Tìm kiếm Dashboard / Seed / Docs / E2E) |
| Phạm vi       | Ứng dụng web (`backend/`, `frontend/`, tài liệu kỹ thuật `docs/`, bộ test) |
| Ngoài phạm vi | Trợ lý AI (`agent/`), cuốn báo cáo (`report/`)                             |

---

## 1. Bối cảnh và mục tiêu

Sau buổi báo cáo đồ án, hệ thống được đánh giá không có lỗi kỹ thuật nhưng gặp **5 lỗ hổng nghiệp vụ lớn** của một đại lý bán vé máy bay trực tuyến (OTA) và **1 vấn đề trải nghiệm vận hành** khi demo:

1. **Báo cáo doanh thu sai bản chất đại lý:** đang lấy `Tổng thu − Tổng hoàn` (thực chất là dòng tiền / GMV qua sàn) làm doanh thu ròng, không tách tiền thu hộ hãng bay với phần lời thực tế của đại lý.
2. **Voucher thiếu thực tế OTA:** đại lý tự tạo mã giảm chung toàn sàn mà không rõ ai chịu chi phí khuyến mãi và phạm vi hãng áp dụng, gây vô lý với doanh thu các hãng bay.
3. **Phân quyền cứng:** chỉ có 3 vai trò cố định (`CUSTOMER`, `STAFF`, `ADMIN`), không tạo được nhóm người dùng mới, không tùy chỉnh ma trận chức năng và giao diện vẫn tách cứng `/staff` với `/admin`.
4. **Hạng ghế cứng & định giá thiếu hệ thống:** hạng ghế bị khóa cứng 4 giá trị cố định; quản lý gói giá bị giấu trong trang chi tiết từng hãng; khi tạo chuyến bay phải gõ tay rời rạc từng mức giá thay vì có cơ chế giá cơ sở và hệ số quy đổi theo hạng ghế/gói giá.
5. **Thiếu định danh hành khách & chặn trùng giờ bay:** chuyến nội địa không yêu cầu giấy tờ định danh (CCCD/hộ chiếu/giấy khai sinh) và hệ thống chưa chặn việc đặt hai chuyến bay chồng giờ cho cùng một hành khách.
6. **Tìm kiếm trên trang quản lý rườm rà:** trang Chuyến bay thiếu ô tìm theo số hiệu/tuyến và chỉ lọc được từng ngày đơn lẻ; các trang danh mục thiếu ô tìm kiếm và nút xóa bộ lọc.

### Mục tiêu

- Xây dựng mô hình kinh tế OTA chặt chẽ, cân bằng kế toán tuyệt đối giữa **Khách trả = Doanh thu thuần đại lý + Tiền đối soát trả hãng** trên mọi luồng (đặt vé, voucher sàn/hãng, đổi chuyến, hoàn vé, hủy chuyến).
- Hỗ trợ **phân quyền động** theo đúng mô hình _Người dùng – Nhóm người dùng – Ma trận Phân quyền_ (tham chiếu ExamFlow) với giao diện nội bộ thống nhất tự ẩn/hiện theo quyền.
- Biến **Hạng ghế** thành danh mục động, đưa **Gói giá** ra quản lý trực tiếp, bổ sung cơ chế **Giá cơ sở × Hệ số hạng ghế × Hệ số gói giá** (vẫn cho tùy chỉnh giá riêng theo từng chuyến).
- Bổ sung **giấy tờ định danh bắt buộc cho hành khách** và **ràng buộc chống chồng lịch bay theo từng hành khách** (đồng thời vẫn cho phép 1 tài khoản đặt trùng giờ cho những người khác nhau).
- Nâng cấp toàn bộ thanh tìm kiếm/lọc trên các trang quản lý để thao tác nhanh trong thực tế và khi demo.

### Ngoài phạm vi (Non-goals)

- Không thay đổi mã nguồn trợ lý AI (`agent/`) và tài liệu cuốn báo cáo (`report/`) trong đợt này.
- Không bổ sung cổng đối tác đăng nhập riêng cho hãng hàng không, không kết nối GDS/NDC thật, không làm xuất hóa đơn thanh toán công nợ tự động ra ngân hàng.
- Không hỗ trợ gộp nhiều voucher trong một booking, không làm voucher đồng tài trợ nhiều bên (chỉ 2 loại: Đại lý tài trợ / Hãng tài trợ).

### Phản mục tiêu (Anti-goals)

- **Lệch sổ sách:** bất kỳ kịch bản nào khiến `Doanh thu đại lý + Đối soát trả hãng ≠ Tiền khách thực trả ròng` đều bị coi là lỗi nghiêm trọng.
- **Tự khóa quyền quản trị:** không được phép bỏ tick 3 quyền quản trị cốt lõi của nhóm `Quản trị viên` mặc định, hoặc xóa nhóm `Quản trị viên`.
- **Phá vỡ kiến trúc module:** không tạo phụ thuộc vòng giữa các module Spring Modulith (`ModularityTest` phải tiếp tục pass); mọi thay đổi DB phải đi qua Flyway migration mới (`ddl-auto=validate`).
- **Mất an toàn đồng thời:** giữ nguyên bảo đảm không bán vượt ghế và mở rộng khóa đồng thời cho kiểm tra trùng lịch bay của cùng một hành khách.

---

## 2. Ràng buộc kỹ thuật chung

- **Backend:** Spring Boot 4 / Java 21 / Spring Modulith (`vn.edu.uit.flightbooking.*`), PostgreSQL 18, Flyway migration mới (không sửa `V1__init.sql`, thêm `V2__...`), cập nhật seed dữ liệu `db/seed/` ở profile `dev` để dữ liệu demo khớp schema mới.
- **Tiền tệ:** `BIGINT` / `long` đơn vị VND; làm tròn half-up cho hoa hồng và giá vé trẻ em/em bé; làm tròn xuống cho mức giảm voucher `%` và phân bổ giảm giá theo chiều; làm tròn đến hàng nghìn đồng (`roundHalfUp(v / 1000.0) * 1000`) cho giá gợi ý từ hệ số.
- **Frontend:** Next.js 16 (Cache Components — không gọi `Date.now()`/`new Date()` trong lúc render), TypeScript, Tailwind CSS tuân thủ `DESIGN.md` (dùng role tokens, không raw hex). Sau khi thay đổi API backend bắt buộc sinh lại `frontend/src/lib/api-types.ts` bằng `npm run gen:api`.
- **Ngôn ngữ:** Toàn bộ giao diện, thông báo lỗi, tài liệu `docs/` và comment mới bằng tiếng Việt.

---

## 3. Thiết kế chi tiết 5 phần nâng cấp

### Phần 1: Mô hình doanh thu đại lý (OTA), Voucher theo bên tài trợ & Báo cáo 3 lớp

#### 3.1. Nguồn thu của đại lý và công thức giá

Mỗi hãng bay (`airlines`) bổ sung thuộc tính cấu hình động:

- `commission_rate NUMERIC(5,2) NOT NULL DEFAULT 5.00 CHECK (commission_rate >= 0 AND commission_rate <= 50)`: tỷ lệ hoa hồng (%) hãng trả cho đại lý trên doanh thu vé thực của hãng.

Bảng `system_settings` bổ sung 2 tham số động (Admin chỉnh được qua màn hình Tham số):

- `pricing.service_fee_domestic` (mặc định `50000`, khoảng `0–500000` VND): phí dịch vụ xuất vé đại lý cho chiều nội địa, tính trên **mỗi khách chiếm ghế mỗi chiều** (em bé miễn phí).
- `pricing.service_fee_international` (mặc định `100000`, khoảng `0–1000000` VND): phí dịch vụ xuất vé đại lý cho chiều quốc tế, tính trên **mỗi khách chiếm ghế mỗi chiều** (em bé miễn phí).

**Quy tắc tính tiền theo từng chiều (`booking_journeys`):**

- Một chiều là quốc tế nếu có ít nhất 1 chặng có `departure_airport.country_code <> arrival_airport.country_code`; ngược lại là nội địa.
- `service_fee_per_seat`: snapshot theo loại chiều tại lúc giữ chỗ.
- `service_fee_total = service_fee_per_seat × số_khách_chiếm_ghế` (người lớn + trẻ em).
- `commission_rate`: snapshot từ `airlines.commission_rate` tại lúc giữ chỗ.
- `fare_total`: tổng giá vé các chặng `ACTIVE` của chiều.
- `baggage_total`: tổng tiền hành lý ký gửi mua thêm của chiều.
- **Tổng thanh toán của booking (`bookings`):**
  $$\text{total\_amount} = \text{fare\_total} + \text{baggage\_total} + \text{service\_fee\_total} - \text{discount\_total}$$
- Ở bước Báo giá (`POST /api/bookings/quote`), Checkout (`/checkout`) và Chi tiết booking (`/bookings/[code]`): hiển thị minh bạch từng dòng: _Giá vé_, _Hành lý mua thêm_, _Phí dịch vụ đại lý_, _Giảm giá (kèm nhãn nguồn tài trợ)_, _Tổng thanh toán_.

#### 3.2. Voucher phân theo bên tài trợ và phạm vi hãng

Bảng `vouchers` bổ sung 2 cột:

- `funded_by VARCHAR(10) NOT NULL DEFAULT 'AGENCY' CHECK (funded_by IN ('AGENCY', 'AIRLINE'))`: bên chịu chi phí khuyến mãi.
- `airline_code VARCHAR(2) REFERENCES airlines (code)`: phạm vi hãng áp dụng.
  - Bắt buộc `CHECK (funded_by <> 'AIRLINE' OR airline_code IS NOT NULL)`: voucher do hãng tài trợ **bắt buộc** gắn với đúng 1 hãng bay.
  - Voucher do đại lý tài trợ (`AGENCY`): `airline_code = NULL` nghĩa là áp dụng toàn sàn (mọi hãng); nếu chỉ định `airline_code` thì chỉ áp cho chuyến của hãng đó nhưng chi phí vẫn do đại lý chịu.

**Quy tắc áp dụng voucher (cập nhật BR-30 – BR-33):**

1. **Xác định các chiều đủ điều kiện (`eligible_journeys`):**
   - Nếu `voucher.airline_code IS NULL`: tất cả các chiều trong booking đều đủ điều kiện.
   - Nếu `voucher.airline_code IS NOT NULL`: chỉ các chiều có `journey.airline_code = voucher.airline_code`. Nếu không có chiều nào khớp → báo `VOUCHER_INVALID` (_"Mã giảm giá chỉ áp dụng cho chuyến bay của hãng {tên hãng}"_).
2. **Xác định cơ sở tính giảm (`eligible_subtotal` của từng chiều đủ điều kiện):**
   - Nếu `funded_by = 'AIRLINE'`: `eligible_subtotal(j) = j.fare_total` (voucher hãng chỉ giảm trên giá vé của chính hãng đó, không trừ vào phí dịch vụ của đại lý hay hành lý).
   - Nếu `funded_by = 'AGENCY'`: `eligible_subtotal(j) = j.fare_total + j.baggage_total + j.service_fee_total` (mã khuyến mãi sàn áp trên tổng tạm tính của các chiều đủ điều kiện).
3. **Kiểm tra đơn tối thiểu:** `sum(eligible_subtotal) >= voucher.min_order_amount`.
4. **Tính mức giảm & phân bổ theo chiều:**
   - `discount_total` tính theo `PERCENT` (làm tròn xuống, trần `max_discount`) hoặc `FIXED`, chặn trên bởi `sum(eligible_subtotal)`.
   - Phân bổ `discount_total` cho các chiều đủ điều kiện theo tỷ lệ `eligible_subtotal(j)` (làm tròn xuống, chiều đủ điều kiện cuối cùng nhận phần dư). Chiều không đủ điều kiện nhận `0`.
   - Lưu snapshot trên `booking_journeys` thành 2 cột tách biệt: `agency_discount_amount` (khi `AGENCY`) và `airline_discount_amount` (khi `AIRLINE`), cùng `discount_amount = agency_discount_amount + airline_discount_amount`.

#### 3.3. Sổ hạch toán sự kiện, hoa hồng, đối soát hãng bay và hậu mãi (cân bằng kế toán 100%)

Để đảm bảo báo cáo các kỳ đã đóng không bị biến động ngược và bất biến kế toán `Doanh thu thuần đại lý + Tiền đối soát trả hãng == Tiền khách thực trả ròng (đã tất toán)` **đúng trong từng kỳ báo cáo** (ngày/tháng/năm), hệ thống bổ sung bảng sổ hạch toán bất biến **`financial_entries`** (do module `booking` hoặc `report` ghi qua sự kiện/service — thiết kế này đặt tại module `booking` và ghi đồng bộ trong transaction của xuất vé, hoàn tất đổi chuyến, hoàn tất hoàn vé; chỉ thêm mới `INSERT`, không sửa/xóa bản ghi cũ):

Mỗi dòng `financial_entries` gắn với `(booking_id, journey_id, airline_code, entry_type, occurred_at)` gồm các cột số tiền (`BIGINT`, có thể âm khi hoàn trả):

- `entry_type`: `'ISSUANCE'` (xuất vé), `'RESCHEDULE'` (hoàn tất đổi chuyến), `'REFUND_CUSTOMER'` (hoàn tất hoàn do khách), `'REFUND_CANCELLED'` (hoàn tất hoàn do hãng hủy chuyến).
- `customer_net_amount`: tiền khách thực trả (+) hoặc được hoàn (−) ở sự kiện này.
- `fare_amount`, `baggage_amount`, `service_fee_amount`, `agency_discount_amount`, `airline_discount_amount`, `fee_retained_amount` (phí đổi/hoàn hãng hưởng), `commission_amount`, `agency_net_revenue`, `airline_net_payable`.
- Ràng buộc ngay trong DB: `CHECK (agency_net_revenue + airline_net_payable = customer_net_amount)`.

**Công thức ghi sổ cho từng sự kiện trên một chiều `booking_journeys`:**

1. **Xuất vé (`ISSUANCE`, tại `bookings.issued_at`):**
   - `paid = fare + baggage + service_fee − agency_discount − airline_discount`
   - `net_airline_fare = max(0, fare − airline_discount)`
   - `commission = roundHalfUp(net_airline_fare × commission_rate / 100)`
   - `agency_net_revenue = commission + service_fee − agency_discount`
   - `airline_net_payable = fare + baggage − airline_discount − commission`
   - _Kiểm chứng:_ `agency_net_revenue + airline_net_payable = paid = customer_net_amount`.

2. **Hoàn tất đổi chuyến (`RESCHEDULE`, tại `reschedules.completed_at`):**
   - Khách trả thêm `amount_due = change_fee_total + fare_diff_up` (với `fare_diff_up = max(0, new_fare_total − old_fare_total)`; nếu chuyến mới rẻ hơn, phần không hoàn `retained_fare_diff = max(0, old_fare_total − new_fare_total)` vẫn nằm trong công nợ hãng từ bút toán `ISSUANCE` trước đó theo BR-72).
   - Hoa hồng tăng thêm trên phần chênh lệch giá vé tăng: `extra_commission = roundHalfUp(fare_diff_up × commission_rate / 100)` (nếu chuyến mới rẻ hơn thì `extra_commission = 0`, giữ nguyên hoa hồng đã hạch toán; `change_fee_total` thuộc 100% về hãng bay; không thu thêm `service_fee`).
   - `agency_net_revenue = extra_commission`
   - `airline_net_payable = change_fee_total + fare_diff_up − extra_commission`
   - _Kiểm chứng:_ `agency_net_revenue + airline_net_payable = amount_due = customer_net_amount`.

3. **Hoàn tất hoàn vé nguồn `CUSTOMER` (`REFUND_CUSTOMER`, tại `refund_requests.completed_at`):**
   - Lưu ý: snapshot `active_fare_total` hiện tại của chiều vào `refund_requests` (hoặc đọc ngay trước khi chuyển chặng sang `CANCELLED`) để không bị mất dấu khi chặng chuyển `CANCELLED`.
   - Tổng tiền khách đã thực trả cho giá trị hiện hữu của chiều (không tính `change_fee_total` và `retained_fare_diff` đã chốt về hãng):
     `current_paid = max(0, active_fare + baggage + service_fee − agency_discount − airline_discount)`
   - Giá trị chiều hoàn được (cập nhật BR-52, không hoàn phí dịch vụ đại lý):
     `base_amount = max(0, active_fare + baggage − agency_discount − airline_discount)`
   - `refund_amount = max(0, base_amount − fee_amount)`
   - Phần phí dịch vụ đại lý thực thu được từ khách sau giảm giá sàn (tránh lệch sổ khi voucher sàn > `fare + baggage`, vẫn giữ nguyên `BR-40` tổng 0đ xuất vé ngay):
     `retained_service_fee = current_paid − base_amount` _(luôn thỏa `0 ≤ retained_service_fee ≤ service_fee`)_
   - Phần hãng giữ lại trên giá trị chiều này: `retained_refund_fee = base_amount − refund_amount` _(luôn bằng `min(fee_amount, base_amount)`)_.
   - **Bút toán đảo ngược khi `REFUND_CUSTOMER`:**
     - `customer_net_amount = −refund_amount`
     - `agency_net_revenue = retained_service_fee − (tổng agency_net_revenue đã ghi từ ISSUANCE + hoa hồng RESCHEDULE của chiều)` _(đưa lũy kế doanh thu đại lý của chiều về đúng `retained_service_fee`, thu hồi toàn bộ hoa hồng và xóa lỗ voucher đại lý vì khoản giảm đã trừ khỏi tiền hoàn khách)_
     - `airline_net_payable = −refund_amount − agency_net_revenue` _(đưa lũy kế tiền trả hãng của phần chiều hiện hữu về đúng `retained_refund_fee`, giữ nguyên `change_fee_total` và `retained_fare_diff` đã chốt từ đổi chuyến trước đó nếu có)_.
   - _Kiểm chứng:_ `agency_net_revenue + airline_net_payable = −refund_amount = customer_net_amount`.

4. **Hoàn tất hoàn vé nguồn `FLIGHT_CANCELLED` (`REFUND_CANCELLED`, tại `refund_requests.completed_at`):**
   - Khách được hoàn 100% `current_paid` (bao gồm cả `service_fee`, `fee_amount = 0`): `refund_amount = current_paid`.
   - Bút toán đảo ngược đưa lũy kế đại lý của chiều về `0` và lũy kế công nợ hãng của phần chiều hiện hữu về `0` (riêng `change_fee_total` và `retained_fare_diff` của các lần đổi chuyến đã hoàn tất trước đó — nếu có — vẫn giữ nguyên ở hãng theo BR-52/BR-72).
   - _Kiểm chứng:_ `agency_net_revenue + airline_net_payable = −refund_amount = customer_net_amount`.

5. **Nguồn `INVALID_PAYMENT` và hoàn tiền đang xử lý (`PENDING`/`APPROVED` chưa `COMPLETED`):**
   - Không ghi vào `financial_entries` (chưa tất toán doanh thu/công nợ). Trên giao diện Báo cáo ghi chú rõ: Tab 1 & Tab 2 hạch toán theo các giao dịch **đã xuất vé / đã hoàn tất đổi-hoàn**, còn Tab 3 (_Dòng tiền VNPay_) phản ánh toàn bộ tiền mặt thực thu/thực chi qua cổng thanh toán (kể cả khoản thu lỗi `INVALID_PAYMENT` đang chờ hoàn).

#### 3.4. Báo cáo doanh thu mới (`/admin/reports`)

Thay vì gọi `Tổng thu − Tổng hoàn` là "Doanh thu ròng", trang Báo cáo được cơ cấu lại rõ ràng gồm **4 tab** (xuất CSV & in được):

1. **Doanh thu đại lý (tab mặc định mới — `GET /api/admin/reports/agency-revenue`):** tổng hợp từ `financial_entries` nhóm theo ngày / tháng / năm (giờ Việt Nam, theo `occurred_at`):
   - Tổng giá trị giao dịch đã tất toán (GMV ròng)
   - Hoa hồng từ hãng bay
   - Phí dịch vụ đại lý
   - Chi phí voucher đại lý tài trợ
   - **Doanh thu thuần đại lý** (`SUM(agency_net_revenue)`)
   - **Tổng phải trả các hãng bay** (`SUM(airline_net_payable)`)
2. **Đối soát & Doanh số (tab 2):** gồm 2 chế độ chuyển đổi rõ ràng:
   - **Đối soát theo hãng bay (mặc định — `GET /api/admin/reports/airline-settlement`):** tổng hợp từ `financial_entries` ở cấp chiều theo từng hãng: Số chiều/vé, Tỷ lệ hoa hồng bình quân, Tiền vé & hành lý, Voucher hãng tài trợ, Phí hoàn/đổi hãng hưởng, Hoa hồng trích đại lý, **Thực trả cho hãng (`SUM(airline_net_payable)`)** — tổng cột _Thực trả cho hãng_ khớp tuyệt đối từng đồng với Tab 1.
   - **Doanh số theo tuyến (`GET /api/admin/reports/sales?groupBy=ROUTE`):** giữ nguyên thống kê theo chặng `ACTIVE` (BR-111: số vé và tổng giá vé theo tuyến `sân bay đi → sân bay đến`).
3. **Dòng tiền cổng thanh toán (GMV — `GET /api/admin/reports/cash-flow`):** đổi nhãn rõ từ "Doanh thu ròng" thành **"Dòng tiền ròng qua cổng thanh toán"** (= Tổng thu `CHARGE` − Tổng hoàn `REFUND`), kèm ghi chú phân biệt với doanh thu thực của đại lý và các khoản treo `INVALID_PAYMENT`.
4. **Tỉ lệ lấp đầy (`GET /api/admin/reports/load-factor`):** giữ nguyên (BR-112).

---

### Phần 2: Phân quyền động (Dynamic RBAC) & Giao diện quản trị thống nhất

#### 3.5. Mô hình dữ liệu phân quyền

Thay thế cột enum `users.role` bằng 3 bảng do module `identity` sở hữu:

- **`roles` (Nhóm người dùng):**
  - `id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY`
  - `code VARCHAR(50) NOT NULL UNIQUE` (chữ in hoa + số + `_`, VD `ADMIN`, `STAFF`, `CUSTOMER`, hoặc mã tự sinh/nhập cho nhóm mới)
  - `name VARCHAR(100) NOT NULL UNIQUE` (tên hiển thị, VD `Quản trị viên`, `Nhân viên vận hành`, `Kế toán`)
  - `description VARCHAR(255)`
  - `is_system BOOLEAN NOT NULL DEFAULT FALSE` (nhóm hệ thống `CUSTOMER`, `ADMIN`, `STAFF` không được xóa; `CUSTOMER` không hiển thị trong ma trận nội bộ)
  - `is_admin BOOLEAN NOT NULL DEFAULT FALSE` (chỉ nhóm `ADMIN` có `true` — khóa cứng 3 quyền quản trị cốt lõi)
  - `is_customer BOOLEAN NOT NULL DEFAULT FALSE` (chỉ nhóm `CUSTOMER` có `true` — phân tách tài khoản đặt vé B2C khỏi nhân sự nội bộ)
  - `created_at TIMESTAMPTZ NOT NULL DEFAULT now()`
- **`permissions` (Danh mục chức năng — cố định do dev seed qua Flyway, không thêm/xóa trên UI):**
  - `code VARCHAR(50) PRIMARY KEY`
  - `name VARCHAR(100) NOT NULL` (tên cột _Chức năng_ trên bảng phân quyền)
  - `screen_name VARCHAR(100) NOT NULL` (tên cột _Màn hình_ trên bảng phân quyền)
  - `module_group VARCHAR(50) NOT NULL` (nhóm hiển thị: `OPERATIONS`, `CATALOG`, `BUSINESS`, `ADMINISTRATION`)
  - `display_order INT NOT NULL`
  - `locked_for_admin BOOLEAN NOT NULL DEFAULT FALSE` (`TRUE` cho 3 quyền cốt lõi)
- **`role_permissions` (Ma trận phân quyền):**
  - `role_id BIGINT NOT NULL REFERENCES roles (id) ON DELETE CASCADE`
  - `permission_code VARCHAR(50) NOT NULL REFERENCES permissions (code)`
  - `PRIMARY KEY (role_id, permission_code)`
- **`users`:** thay cột `role VARCHAR(20)` bằng `role_id BIGINT NOT NULL REFERENCES roles (id)`. Migration ánh xạ dữ liệu cũ `CUSTOMER` → role `CUSTOMER`, `STAFF` → role `STAFF`, `ADMIN` → role `ADMIN`.

#### 3.6. Danh mục 14 chức năng chuẩn trong ma trận phân quyền

| Thứ tự | Mã quyền (`code`)      | Chức năng                             | Màn hình              | Đường dẫn              | Khóa ở Quản trị viên |
| -----: | ---------------------- | ------------------------------------- | --------------------- | ---------------------- | :------------------: |
|      1 | `USER_MANAGE`          | Quản lý người dùng                    | Người dùng            | `/admin/users`         |          🔒          |
|      2 | `ROLE_MANAGE`          | Quản lý nhóm người dùng               | Nhóm người dùng       | `/admin/groups`        |          🔒          |
|      3 | `PERMISSION_MANAGE`    | Phân quyền                            | Phân quyền            | `/admin/permissions`   |          🔒          |
|      4 | `SETTINGS_MANAGE`      | Thay đổi tham số hệ thống             | Tham số               | `/admin/settings`      |                      |
|      5 | `AIRPORT_MANAGE`       | Quản lý sân bay                       | Sân bay               | `/admin/airports`      |                      |
|      6 | `AIRLINE_MANAGE`       | Quản lý hãng bay & hành lý            | Hãng bay              | `/admin/airlines`      |                      |
|      7 | `CABIN_CLASS_MANAGE`   | Quản lý hạng ghế & hệ số giá          | Hạng ghế              | `/admin/cabin-classes` |                      |
|      8 | `FARE_FAMILY_MANAGE`   | Quản lý gói giá                       | Gói giá               | `/admin/fare-families` |                      |
|      9 | `FLIGHT_MANAGE`        | Quản lý chuyến bay                    | Quản lý chuyến bay    | `/admin/flights`       |                      |
|     10 | `VOUCHER_MANAGE`       | Quản lý mã giảm giá                   | Voucher               | `/admin/vouchers`      |                      |
|     11 | `REPORT_VIEW`          | Xem báo cáo doanh thu & đối soát      | Báo cáo               | `/admin/reports`       |                      |
|     12 | `BOOKING_MANAGE`       | Tra cứu đặt chỗ & gửi lại vé          | Đặt chỗ               | `/staff/bookings`      |                      |
|     13 | `REFUND_MANAGE`        | Xử lý yêu cầu hoàn tiền               | Yêu cầu hoàn          | `/staff/refunds`       |                      |
|     14 | `FLIGHT_MANIFEST_VIEW` | Xem chuyến bay & danh sách hành khách | Hành khách chuyến bay | `/staff/flights`       |                      |

**Nhóm mặc định:**

- `Quản trị viên` (`ADMIN`, hệ thống, khóa 3 quyền đầu): có đủ 14 quyền.
- `Nhân viên vận hành` (`STAFF`, hệ thống): mặc định có 3 quyền vận hành (#12, #13, #14); Quản trị viên có thể tùy chỉnh thêm/bớt trên ma trận.
- `Khách hàng` (`CUSTOMER`, hệ thống, tách riêng khỏi ma trận nội bộ): dành cho người dùng tự đăng ký mua vé ở khu công khai.
- Trong dữ liệu seed `dev`: thêm sẵn 1 nhóm mẫu không phải hệ thống là `Kế toán` (`ACCOUNTANT`) có 2 quyền (`REPORT_VIEW`, `BOOKING_MANAGE`) kèm tài khoản demo `accountant@demo.local` (`Demo@1234`) để khi demo thấy ngay ma trận nhiều cột và kiểm chứng UI động tức thì.

#### 3.7. Kiến trúc kiểm tra quyền & bảo toàn ranh giới Spring Modulith

- Module `common` (OPEN) khai báo enum `PermissionCode` (14 mã trên), annotation `@RequirePermission(PermissionCode... anyOf)` (cho phép khai báo 1 hoặc nhiều quyền OR — VD API `GET /api/staff/flights` cho phép cả `FLIGHT_MANIFEST_VIEW` lẫn `FLIGHT_MANAGE`), và cập nhật `CurrentUser(long id, long roleId, String roleCode, boolean customer)`.
- `SecurityConfig` trong `common` giữ kiểm tra xác thực mức đường dẫn:
  - Công khai: `GET /api/flights/search`, `GET /api/airports`, `GET /api/airlines/**`, `GET /api/cabin-classes`, `GET /api/fare-families/**`, `GET /api/settings/public`, `/api/auth/**` (trừ `logout`), `/api/payments/vnpay/**`, `/actuator/health`, swagger.
  - Khách hàng: `/api/bookings/**`, `/api/reschedules/**` yêu cầu `CUSTOMER`.
  - Nội bộ: `/api/staff/**`, `/api/admin/**` yêu cầu đã đăng nhập và **không phải** `CUSTOMER` (phân quyền chi tiết do interceptor xử lý).
- Module `identity` nâng cấp `LockedAccountInterceptor` thành `AccessControlInterceptor`:
  1. Kiểm tra trạng thái tài khoản (`ACTIVE`), nếu `LOCKED` → hủy session, trả 401 `ACCOUNT_LOCKED`.
  2. Với request gọi handler thuộc `/api/staff/**` hoặc `/api/admin/**`: đọc danh sách `PermissionCode` hiện tại của `user.roleId` trực tiếp từ DB (theo chỉ mục khóa chính nên rất nhanh và có hiệu lực ngay ở request tiếp theo ngay khi Admin tick/bỏ tick trên ma trận).
  3. Đối chiếu với `@RequirePermission` trên method/class controller; nếu không khớp (hoặc endpoint nội bộ nào quên gắn annotation — mặc định từ chối) → trả 403 `FORBIDDEN`.
- Các ràng buộc an toàn nghiệp vụ & chống leo thang đặc quyền:
  - Không cho xóa nhóm hệ thống (`is_system = true`) hoặc nhóm đang còn tài khoản (`RESOURCE_IN_USE`).
  - Không cho bỏ tick 3 quyền `locked_for_admin` khỏi nhóm `is_admin = true` (backend chặn ở API `PUT /api/admin/permissions`).
  - **Chống leo thang đặc quyền đối với nhóm không phải `Quản trị viên` (`!is_admin`) nhưng được cấp `USER_MANAGE` hoặc `PERMISSION_MANAGE`:**
    - Tài khoản không thuộc nhóm `is_admin` **không được** gán nhóm `is_admin` cho bất kỳ ai, cũng **không được** sửa, khóa hay xóa tài khoản đang thuộc nhóm `is_admin`.
    - Tài khoản không thuộc nhóm `is_admin` **không được** chỉnh sửa bất kỳ quyền nào trên cột nhóm `is_admin` (cả cột `Quản trị viên` chỉ đọc đối với họ), không được cấp quyền mà chính họ không có, và không được tự tước quyền `PERMISSION_MANAGE` khỏi chính nhóm của mình.
  - Quản lý người dùng (`/admin/users`): khi tạo tài khoản nội bộ hoặc sửa nhóm người dùng, dropdown chọn nhóm tải động từ danh sách nhóm nội bộ (`!is_customer`, và ẩn nhóm `is_admin` nếu người thao tác không phải `is_admin`); không cho chuyển tài khoản `CUSTOMER` thành nội bộ hay ngược lại; không cho tự khóa hoặc tự đổi nhóm làm mất quyền quản trị của chính mình; luôn bảo vệ **tài khoản `ADMIN` đang hoạt động cuối cùng** khỏi bị khóa, xóa hoặc hạ quyền.

#### 3.8. Giao diện quản trị thống nhất theo quyền

- Gộp 2 khung giao diện `StaffPage` và `AdminPage` dùng chung một khung **`WorkspaceShell`** có **thanh sidebar bên trái** (thu gọn thành drawer trên màn hình nhỏ) phân nhóm rõ ràng giống ảnh mẫu:
  - **VẬN HÀNH:** _Đặt chỗ_, _Yêu cầu hoàn_, _Hành khách chuyến bay_
  - **DANH MỤC & LỊCH BAY:** _Quản lý chuyến bay_, _Sân bay_, _Hãng bay_, _Hạng ghế_, _Gói giá_
  - **KINH DOANH:** _Voucher_, _Báo cáo_
  - **QUẢN TRỊ:** _Người dùng_, _Nhóm người dùng_, _Phân quyền_, _Tham số_
- `GET /api/me` trả thêm `roleId`, `roleCode`, `roleName`, `customer`, `permissions: string[]`.
- Sidebar **chỉ hiển thị những mục mà `user.permissions` có quyền tương ứng** (nhóm mục rỗng sẽ tự ẩn).
- Mỗi trang nội bộ kiểm tra quyền khi render: nếu người dùng gõ tay URL không có quyền, hiển thị thông báo không có quyền truy cập kèm nút quay về trang làm việc hợp lệ đầu tiên (đồng thời backend cũng trả 403).
- Sau khi đăng nhập (và nút _Trang làm việc_ trong `UserMenu`), hệ thống tự điều hướng tới **màn hình đầu tiên** trong danh sách sidebar mà tài khoản có quyền.
- **Màn hình Nhóm người dùng (`/admin/groups`):** bảng danh sách nhóm nội bộ (tên nhóm, mã, mô tả, số tài khoản, nhãn _Mặc định_ nếu `is_system`), nút thêm/sửa/xóa nhóm.
- **Màn hình Phân quyền (`/admin/permissions`):** giống ảnh mẫu ExamFlow: bảng ma trận cố định 2 cột trái _Chức năng_ và _Màn hình_, các cột tiếp theo là toàn bộ nhóm người dùng nội bộ; mỗi ô là checkbox (riêng 3 quyền cốt lõi của _Quản trị viên_ hiển thị checkbox đã tick + biểu tượng ổ khóa 🔒 disabled); hỗ trợ lưu trực tiếp khi tick (optimistic + báo lỗi nếu thất bại) kèm ghi chú chân trang _"Tick để cấp chức năng cho nhóm; thay đổi áp dụng ngay ở lần tải trang tiếp theo của tài khoản thuộc nhóm. Danh sách chức năng do người phát triển tạo, không thêm/xóa trên giao diện."_

---

### Phần 3: Hạng ghế động, Gói giá động & Cơ chế định giá theo hệ số

#### 3.9. Danh mục Hạng ghế động (`cabin_classes`)

- Bảng mới `cabin_classes` thuộc module `catalog`:
  - `code VARCHAR(30) PRIMARY KEY CHECK (code ~ '^[A-Z0-9_]{2,30}$')`
  - `name VARCHAR(100) NOT NULL UNIQUE`
  - `description VARCHAR(255)`
  - `price_multiplier NUMERIC(5,2) NOT NULL DEFAULT 1.00 CHECK (price_multiplier > 0 AND price_multiplier <= 20.00)`
  - `display_order INT NOT NULL DEFAULT 0`
  - `active BOOLEAN NOT NULL DEFAULT TRUE`
- Seed 4 hạng ghế ban đầu trong migration:
  - `ECONOMY` — _Phổ thông_ — hệ số `1.00` — thứ tự `1`
  - `PREMIUM_ECONOMY` — _Phổ thông đặc biệt_ — hệ số `1.40` — thứ tự `2`
  - `BUSINESS` — _Thương gia_ — hệ số `2.50` — thứ tự `3`
  - `FIRST` — _Hạng nhất_ — hệ số `4.00` — thứ tự `4`
- Bỏ ràng buộc `CHECK (cabin_class IN (...))` ở `fare_families`, `flight_cabins`, `booking_journeys` và thay bằng khóa ngoại `REFERENCES cabin_classes (code)`.
- Bổ sung cột snapshot `cabin_class_name VARCHAR(100) NOT NULL` vào `booking_journeys` (migration điền sẵn theo tên 4 hạng mặc định cho dữ liệu cũ) để đổi tên hạng ghế sau này không làm thay đổi lịch sử vé đã xuất.
- Thay thế Java enum `catalog.CabinClass` bằng mã `String` đã kiểm chứng hợp lệ qua `CatalogApi` (giống cách hệ thống đang xử lý mã `airportCode`, `airlineCode`).
- Quy tắc xóa/ngừng kích hoạt giống `BR-91`: hạng ghế đã có `fare_families` hoặc `flight_cabins` tham chiếu thì chỉ được **ngừng kích hoạt** (không xóa được — báo `RESOURCE_IN_USE`); chưa tham chiếu thì cho xóa hẳn.
- API công khai `GET /api/cabin-classes` (chỉ trả các hạng `active`, sắp theo `display_order, code`) phục vụ form tìm kiếm chuyến bay (Landing & `/flights`); API quản trị `/api/admin/cabin-classes` (`GET`, `POST`, `PUT /{code}`, `DELETE /{code}`, quyền `CABIN_CLASS_MANAGE`).

#### 3.10. Gói giá động (`fare_families`)

- Bổ sung 2 cột vào `fare_families`:
  - `price_multiplier NUMERIC(5,2) NOT NULL DEFAULT 1.00 CHECK (price_multiplier > 0 AND price_multiplier <= 10.00)`: hệ số phân cấp giữa các gói giá trong cùng một hạng ghế (VD: _Economy Lite_ `1.00`, _Economy Classic_ `1.12`, _Economy Flex_ `1.25`).
  - `benefits VARCHAR(500)`: mô tả quyền lợi đi kèm hiển thị cho khách lúc chọn gói (VD: _"Chọn chỗ tiêu chuẩn miễn phí, ưu tiên làm thủ tục"_).
- Snapshot thêm `benefits` vào `booking_journeys` tại lúc giữ chỗ (BR-24).
- Bổ sung API `GET /api/admin/fare-families` (hỗ trợ lọc `airline`, `cabinClass`, `active`, `q`) và đưa **Gói giá** lên thành màn hình quản lý độc lập `/admin/fare-families` trên sidebar (quyền `FARE_FAMILY_MANAGE`), đồng thời vẫn giữ nút/tab dẫn nhanh từ trang chi tiết Hãng bay.

#### 3.11. Giá cơ sở chuyến bay & Tự động tính giá theo hệ số

- Bổ sung cột `base_price BIGINT CHECK (base_price > 0)` vào bảng `flights` (migration tự điền cho dữ liệu cũ bằng giá thấp nhất của gói giá trên chuyến hoặc `1000000` nếu chưa có).
- **Công thức giá gợi ý cho mỗi gói giá trên chuyến bay:**
  $$\text{suggested\_price} = \text{roundToThousand}\!\left(\text{base\_price} \times \text{cabin.price\_multiplier} \times \text{fare\_family.price\_multiplier}\right)$$
  _(làm tròn half-up đến bội số `1.000đ`, tối thiểu `1.000đ`)_.
- **Trải nghiệm tạo và sửa chuyến bay (`/admin/flights/new`, `/admin/flights/[id]`):**
  - Admin nhập **Giá cơ sở (`base_price`)** của chuyến bay.
  - Khi chọn Hãng bay và nhập Giá cơ sở, hệ thống tự động tải danh sách hạng ghế + gói giá đang hoạt động của hãng và **tự điền sẵn giá gợi ý** cho từng gói giá (kèm hiển thị rõ hệ số, VD `× 1.0 × 1.2 = 1.800.000đ`).
  - Admin **vẫn có thể chỉnh tay (override)** trực tiếp giá bán từng gói giá cho chuyến bay cụ thể (đánh dấu nhãn _"Tùy chỉnh"_ trên dòng đã sửa tay để không bị tự ghi đè khi đổi giá cơ sở, kèm nút _"Áp lại giá theo hệ số"_).
  - Backend vẫn lưu giá thực bán từng gói vào `flight_fares.price` như hiện tại (nên tìm kiếm, báo giá, đổi chuyến tiếp tục chạy mượt và bảo toàn `BR-86`: đổi hệ số danh mục sau này không làm đổi giá các chuyến đã mở bán).

---

### Phần 4: Định danh hành khách & Chặn trùng lịch bay

#### 3.12. Chuẩn hóa giấy tờ định danh hành khách (`passengers`)

Bổ sung 2 cột vào bảng `passengers` (giữ `passport_number`, `nationality`, `passport_expiry` hoặc thống nhất sạch sẽ):

- Thiết kế gọn và không trùng lặp: dùng 2 cột định danh chuẩn trên `passengers`:
  - `id_type VARCHAR(20) NOT NULL CHECK (id_type IN ('CCCD', 'PASSPORT', 'BIRTH_CERT'))`
  - `id_number VARCHAR(20) NOT NULL CHECK (id_number ~ '^[A-Z0-9]{6,20}$')`
  - Giữ `nationality VARCHAR(2)` và `passport_expiry DATE` cho trường hợp quốc tế / hộ chiếu (khi `id_type = 'PASSPORT'`, `id_number` chính là số hộ chiếu; xóa bỏ sự nhập nhằng lưu 2 nơi giữa `passport_number` và `id_number`, migration dữ liệu cũ map `passport_number` sang `id_type = 'PASSPORT', id_number = passport_number` và các bản ghi nội địa cũ sang giá trị tạm hợp lệ trong seed).
- **Quy tắc kiểm tra theo loại khách và loại hành trình (cập nhật BR-13):**
  - **Hành trình có chặng quốc tế:** mọi hành khách (`ADULT`, `CHILD`, `INFANT`) **bắt buộc** `id_type = 'PASSPORT'`, `id_number` gồm 6–20 ký tự `[A-Z0-9]`, có `nationality` (ISO 3166-1 alpha-2) và `passport_expiry` còn hạn tối thiểu 6 tháng tính từ ngày cất cánh chặng cuối cùng.
  - **Hành trình hoàn toàn nội địa:**
    - `ADULT`: bắt buộc `id_type IN ('CCCD', 'PASSPORT')`. Nếu `CCCD` thì `id_number` phải đúng **12 chữ số** (`^[0-9]{12}$`). Nếu `PASSPORT` thì 6–20 ký tự `[A-Z0-9]`.
    - `CHILD` hoặc `INFANT`: bắt buộc `id_type IN ('BIRTH_CERT', 'CCCD', 'PASSPORT')`. Nếu `BIRTH_CERT` (số giấy khai sinh / mã định danh cá nhân) thì 6–20 ký tự `[A-Z0-9]`.
  - **Chuẩn hóa đầu vào:** loại bỏ khoảng trắng thừa, viết hoa trước khi validate và lưu.
  - **Không trùng hành khách trong cùng booking:** trong một booking không được có 2 hành khách cùng cặp `(id_type, id_number)` → báo `PASSENGER_RULES_VIOLATED`.

#### 3.13. Ràng buộc chống chồng lấn lịch bay theo từng hành khách

- Tham số hệ thống mới trong `system_settings`:
  - `booking.passenger_overlap_buffer_minutes` (mặc định `60`, khoảng `0–360` phút): khoảng đệm tối thiểu giữa hai chuyến bay thuộc các chiều/booking khác nhau của cùng một hành khách.
- **Định nghĩa xung đột thời gian:**
  - Cho một hành khách có khóa định danh `(id_type, id_number)`.
  - Hai chặng bay $A = [\text{dep}_A, \text{arr}_A]$ và $B = [\text{dep}_B, \text{arr}_B]$ **không thuộc cùng một chiều nối chuyến hợp lệ** bị coi là xung đột nếu:
    $$\text{dep}_A < \text{arr}_B + \text{buffer} \quad \text{VÀ} \quad \text{dep}_B < \text{arr}_A + \text{buffer}$$
  - Chỉ kiểm tra với các chặng đang hiệu lực: `booking_segments.status IN ('ACTIVE', 'PENDING_CHANGE')` thuộc các booking có `bookings.status IN ('PENDING_PAYMENT', 'ISSUED')`, **không phân biệt tài khoản đặt (`user_id`)**.
  - **Lưu ý quan trọng:**
    - **Cùng hành khách (trùng `id_type + id_number`), dù khác tài khoản hay cùng tài khoản:** CHẶN nếu chồng giờ!
    - **Khác hành khách (khác `id_number`), dù cùng một tài khoản:** CHO PHÉP bình thường (phục vụ người dùng đặt hộ đồng nghiệp, người thân bay trùng giờ).
    - **Trong cùng một booking khứ hồi:** chiều đi và chiều về đã được kiểm tra thứ tự theo BR-04, đồng thời cũng phải cách nhau tối thiểu theo cùng quy tắc hoặc ≥ 0 phút (giữ BR-04: chặng đầu chiều về cất cánh sau giờ hạ cánh chặng cuối chiều đi; nếu cần đồng bộ thì áp dụng luôn khoảng đệm giữa chiều đi và chiều về nếu cùng hành khách, hoặc chỉ áp buffer cho booking khác — _Quyết định mặc định:_ áp dụng khoảng đệm cho các booking khác nhau và các chiều khác nhau, còn 2 chặng nối chuyến trong cùng 1 chiều vẫn theo `search.min_connection_minutes`..`search.max_connection_minutes` của BR-03).
- **Thời điểm kiểm tra & xử lý đồng thời:**
  - Kiểm tra tại **3 điểm**: Báo giá (`POST /api/bookings/quote`), Giữ chỗ (`POST /api/bookings`), và Đổi chuyến (`POST /api/bookings/{code}/journeys/{dir}/reschedule` — loại trừ các chặng `ACTIVE` cũ của chính chiều đang được đổi!).
  - **Chống race condition khi 2 request cùng giữ chỗ song song cho cùng 1 số CCCD/hộ chiếu:** dùng PostgreSQL transaction-level advisory lock (`pg_advisory_xact_lock(hashtextextended(id_type || ':' || id_number, 0))`) theo thứ tự đã sắp xếp tăng dần của `(id_type, id_number)` ngay trước khi kiểm tra chồng giờ và ghi booking. Không cần thêm bảng phụ, khóa tự động nhả khi transaction commit/rollback, không deadlock nhờ luôn khóa theo thứ tự tăng dần.
  - Bổ sung mã lỗi mới `PASSENGER_SCHEDULE_CONFLICT` (`409 Conflict`) vào `ErrorCode`, trả thông báo tiếng Việt nêu rõ tên hành khách và chuyến bay bị trùng giờ (VD: _"Hành khách NGUYEN VAN A (CCCD 079200012345) đã có chuyến bay VN213 (08:00–10:10 ngày 15/01/2027) trùng khung giờ"_).
  - Thêm chỉ mục `CREATE INDEX ix_passengers_identity ON passengers (id_type, id_number)` để truy vấn kiểm tra trùng giờ đạt tốc độ nhanh theo NFR-01.

---

### Phần 5: Nâng cấp tìm kiếm & lọc trên các trang quản lý

| Màn hình                                            | Cải tiến tìm kiếm & lọc                                                                                                                                                                                                                                                                                                                                            | API / Kỹ thuật                                                                                                      |
| --------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------- |
| **Chuyến bay** (`/admin/flights`, `/staff/flights`) | Thêm ô tìm từ khóa `q` đầu dòng (tìm không phân biệt hoa thường theo số hiệu `VN213`, tuyến `HAN-SGN`, loại máy bay); đổi `date` đơn thành khoảng ngày `fromDate` – `toDate` kèm chip chọn nhanh (_Hôm nay_, _7 ngày tới_, _30 ngày tới_, _Tất cả_); thêm chọn sắp xếp (_Sắp cất cánh nhất_ mặc định, _Mới tạo nhất_, _Giờ bay muộn nhất_); thêm nút _Xóa bộ lọc_. | Mở rộng `GET /api/staff/flights` nhận `q`, `fromDate`, `toDate`, `sort` (giữ tương thích ngược nếu truyền `date`).  |
| **Đặt chỗ** (`/staff/bookings`)                     | Mở rộng ô tìm `q` để tìm thêm theo **họ tên hành khách** và **số giấy tờ (CCCD / Hộ chiếu / Giấy khai sinh)** bên cạnh mã đặt chỗ, email, SĐT; thêm nút _Xóa bộ lọc_.                                                                                                                                                                                              | Mở rộng truy vấn `GET /api/staff/bookings` với `EXISTS` trên bảng `passengers` (tận dụng `ix_passengers_identity`). |
| **Sân bay, Hãng bay, Hạng ghế**                     | Thêm ô tìm kiếm tức thì theo mã/tên/thành phố + lọc trạng thái (_Tất cả / Đang hoạt động / Ngừng kích hoạt_) + nút _Xóa bộ lọc_.                                                                                                                                                                                                                                   | Lọc client-side mượt tức thì vì số lượng bản ghi nhỏ (vài chục đến vài trăm).                                       |
| **Gói giá** (`/admin/fare-families`)                | Ô tìm theo tên gói/quyền lợi + lọc theo Hãng bay, Hạng ghế, Trạng thái + nút _Xóa bộ lọc_.                                                                                                                                                                                                                                                                         | `GET /api/admin/fare-families` hỗ trợ query params + đồng bộ URL.                                                   |
| **Voucher** (`/admin/vouchers`)                     | Ô tìm theo mã/mô tả + lọc theo **Bên tài trợ** (_Tất cả / Đại lý / Hãng bay_), **Hãng bay**, **Trạng thái** + nút _Xóa bộ lọc_.                                                                                                                                                                                                                                    | Lọc trực tiếp từ danh sách (hoặc query param) kèm nút _Xóa bộ lọc_.                                                 |
| **Người dùng** (`/admin/users`)                     | Giữ tìm theo email/họ tên + đổi bộ lọc Vai trò tải động theo danh sách nhóm người dùng + lọc Trạng thái (`ACTIVE`/`LOCKED`) + nút _Xóa bộ lọc_.                                                                                                                                                                                                                    | Mở rộng `GET /api/admin/users` lọc theo `roleId` và `status`.                                                       |

---

## 4. Tác động kiến trúc & lộ trình Migration

### 4.1. Thay đổi theo từng module Backend

- **`common`:** thêm `PermissionCode`, `@RequirePermission`, `ErrorCode.PASSENGER_SCHEDULE_CONFLICT`, cập nhật `CurrentUser`, thêm 3 `SettingKey` mới (`pricing.service_fee_domestic`, `pricing.service_fee_international`, `booking.passenger_overlap_buffer_minutes`), cập nhật `SecurityConfig`.
- **`identity`:** bảng `roles`, `permissions`, `role_permissions`; cập nhật `users.role_id`; thêm `RoleService`, `PermissionService`, `AdminRoleController`, `AdminPermissionController`; nâng cấp `LockedAccountInterceptor` thành `AccessControlInterceptor`; cập nhật `MeController` & `AdminUserController` trả `roleId`/`roleCode`/`roleName`/`customer`/`permissions`.
- **`catalog`:** bảng `cabin_classes`, bỏ enum `CabinClass` sang `String` code được kiểm tra hợp lệ; thêm `airlines.commission_rate`; thêm `fare_families.price_multiplier`, `fare_families.benefits`; thêm `CabinClassService`, `AdminCabinClassController`, `GET /api/cabin-classes`, `GET /api/admin/fare-families`.
- **`flight`:** thêm `flights.base_price`; đổi `flight_cabins.cabin_class` sang FK `cabin_classes(code)`; mở rộng `FlightQueries` hỗ trợ `q`, `fromDate`, `toDate`, `sort`; gắn `@RequirePermission` cho các endpoint quản trị/manifest.
- **`promotion`:** thêm `vouchers.funded_by`, `vouchers.airline_code`; mở rộng `VoucherApi` nhận danh sách chiều (hãng, `fare_total`, `baggage_total`, `service_fee_total`) để kiểm tra phạm vi hãng và tính giảm giá theo đúng nguồn tài trợ.
- **`booking`:** thêm snapshot tài chính trên `bookings` & `booking_journeys` (`service_fee_total`, `service_fee_per_seat`, `commission_rate`, `agency_discount_amount`, `airline_discount_amount`, `cabin_class_name`, `benefits`); sở hữu bảng sổ hạch toán bất biến `financial_entries` (ghi đồng bộ qua `BookingApi` khi xuất vé, hoàn tất đổi chuyến, hoàn tất hoàn vé); cập nhật `passengers` (`id_type`, `id_number`) & `PassengerRules`; thêm dịch vụ kiểm tra chồng lịch bay + advisory lock; cập nhật `BookingQueries` hỗ trợ tìm theo tên/CCCD hành khách.
- **`aftersales`:** lưu snapshot `active_fare_total` trên `refund_requests` trước khi hủy chặng; cập nhật công thức tính hoàn vé (`CUSTOMER` giữ lại `service_fee_total` trong giới hạn tiền thực trả, `FLIGHT_CANCELLED` hoàn cả `service_fee_total`); gọi `BookingApi` ghi bút toán `financial_entries` khi hoàn tất đổi chuyến/hoàn vé; gọi kiểm tra chồng lịch bay khi xác nhận đổi chuyến (loại trừ chặng cũ của chiều đang đổi).
- **`report`:** viết mới báo cáo **Doanh thu đại lý** (`/api/admin/reports/agency-revenue`) và **Đối soát hãng bay** (`/api/admin/reports/airline-settlement`) tổng hợp từ `financial_entries`; giữ **Doanh số theo tuyến** (`/api/admin/reports/sales?groupBy=ROUTE`); cập nhật nhãn **Dòng tiền cổng thanh toán (GMV)**; giữ **Tỉ lệ lấp đầy**.
- **`notification`:** cập nhật email vé điện tử hiển thị phí dịch vụ đại lý và giấy tờ định danh hành khách (che bớt một phần số nếu cần hoặc hiện đúng thông tin xuất vé).

### 4.2. Migration & Seed Data

- Thêm Flyway migration mới trong `backend/src/main/resources/db/migration/` (VD `V2__ota_business_and_dynamic_rbac.sql`) — có thể tách gọn theo nhóm logic nếu dễ bảo trì nhưng phải chạy sạch nối tiếp sau `V1__init.sql`.
- Cập nhật các file seed `V100`–`V106` (hoặc thêm `V107__...` / cập nhật seed) để:
  - Các hãng bay mẫu có `commission_rate` thực tế (VD `VN: 5%`, `VJ: 4%`, `QH: 6%`, `SQ: 7%`).
  - Các gói giá mẫu có `price_multiplier` và `benefits`.
  - Các chuyến bay mẫu có `base_price`.
  - Các voucher mẫu có đủ cả 2 loại (`WELCOME10` do Đại lý tài trợ toàn sàn, `VN150K` do Vietnam Airlines tài trợ chỉ áp cho `VN`, `VJ100K` do Vietjet tài trợ chỉ áp cho `VJ`).
  - Có sẵn nhóm `Kế toán` và tài khoản `accountant@demo.local` (`Demo@1234`) để demo phân quyền động.

### 4.3. Tài liệu kỹ thuật (`docs/`)

- Cập nhật đồng bộ `docs/PRD.md`, `docs/BACKEND_SCHEMA.md`, `docs/TDD.md`, `docs/APP_FLOW.md`, `docs/DEMO.md` phản ánh đầy đủ các quy tắc mới (`BR-xx`, `FR-xx`, DDL, API, kịch bản demo).

---

## 5. Kịch bản kiểm thử & tiêu chí nghiệm thu

Ngoài toàn bộ test hiện có phải tiếp tục pass (`./mvnw verify`, `npm run lint`, `npm run build`, `ModularityTest`), cần bổ sung integration test và E2E cho các kịch bản trọng tâm sau:

1. **Cân bằng kế toán OTA & Voucher:**
   - Booking dùng voucher `AGENCY` toàn sàn → tiền trả hãng không giảm, doanh thu thuần đại lý bị trừ đúng số tiền giảm.
   - Booking dùng voucher `AIRLINE` cho hãng khác → bị từ chối `VOUCHER_INVALID`; dùng đúng hãng (kể cả khứ hồi khác hãng) → chỉ giảm trên chiều của hãng đó, trừ vào công nợ hãng đó.
   - Hoàn vé nguồn `CUSTOMER` (kể cả trường hợp voucher sàn vượt giá vé+hành lý hoặc voucher 100%) → khách không được hoàn `service_fee`, đại lý giữ đúng phần phí dịch vụ thực thu (`current_paid − base_amount`), hãng giữ `min(refund_fee, base_amount)`, hoa hồng về 0.
   - Hủy chuyến `FLIGHT_CANCELLED` (kể cả trường hợp trước đó đã đổi sang chuyến rẻ hơn) → khách được hoàn 100% `current_paid` gồm cả `service_fee`, sổ hạch toán vẫn cân bằng tuyệt đối.
   - Báo cáo Doanh thu đại lý + Đối soát hãng bay khớp tuyệt đối từng kỳ (`Agency + Airline == Settled Net GMV`).
2. **Phân quyền động & UI động:**
   - Admin tạo nhóm mới (VD _Quản lý khuyến mãi_), chỉ cấp `VOUCHER_MANAGE` và `REPORT_VIEW`, gán cho tài khoản mới.
   - Tài khoản đó đăng nhập: sidebar chỉ hiện 2 mục _Voucher_ và _Báo cáo_; gọi API `/api/admin/flights` nhận `403`.
   - Admin bỏ tick `REPORT_VIEW` trên ma trận → request kế tiếp của tài khoản đó vào `/api/admin/reports` nhận ngay `403` mà không cần đăng xuất.
   - Thử bỏ tick quyền `PERMISSION_MANAGE` của nhóm `ADMIN`, xóa nhóm đang có tài khoản, hoặc tài khoản không phải `is_admin` cố sửa/gán nhóm `ADMIN` hay khóa tài khoản `ADMIN` cuối cùng → backend từ chối.
3. **Hạng ghế, Gói giá & Hệ số giá:**
   - Admin tạo hạng ghế mới (VD `SKYBOSS`, hệ số `3.0`), tạo gói giá thuộc hạng ghế đó, tạo chuyến bay mới với `base_price` → giá gợi ý tự tính đúng và cho phép override; khách tìm kiếm thấy hạng ghế mới trong bộ lọc và đặt được vé.
   - Không cho xóa hạng ghế đã có gói giá/chuyến bay (chỉ cho ngừng kích hoạt).
4. **Định danh & Chặn trùng lịch bay:**
   - Đặt chuyến nội địa thiếu CCCD hoặc CCCD sai 12 số → báo `PASSENGER_RULES_VIOLATED`.
   - Tài khoản A đặt chuyến 08:00–10:00 cho hành khách CCCD `X`; sau đó tài khoản B đặt chuyến 09:30–11:30 (hoặc 10:30–12:30 trong khoảng đệm 60 phút) cho cùng CCCD `X` → báo `PASSENGER_SCHEDULE_CONFLICT` (`409`).
   - Tài khoản A đặt cùng khung giờ 08:00–10:00 cho hành khách CCCD `Y` khác → thành công bình thường.
   - Test đồng thời 2 thread cùng giữ chỗ song song cho cùng 1 CCCD trên 2 chuyến chồng giờ → đúng 1 booking thành công, 1 booking nhận `PASSENGER_SCHEDULE_CONFLICT`.
   - Đổi chuyến sang giờ mới chồng với booking khác của cùng hành khách → bị chặn; đổi sang giờ mới không chồng (không bị tự xung đột với chặng cũ của chính nó) → thành công.
5. **Tìm kiếm Dashboard:**
   - Tìm chuyến bay trực tiếp theo số hiệu `VN213` không cần nhập ngày bay → trả đúng kết quả; lọc theo khoảng ngày và xóa bộ lọc hoạt động chuẩn.
   - Tìm đặt chỗ theo số CCCD hành khách → trả đúng booking.

---

## 6. Các quyết định mặc định của người thiết kế & phần để mở cho bước triển khai

### Quyết định mặc định đã chốt trong thiết kế này (để bạn rà lại khi duyệt)

1. **Hạch toán theo ngày phát sinh sự kiện (`financial_entries`):** xuất vé, đổi chuyến, hoàn vé ghi nhận theo đúng ngày hoàn tất sự kiện để báo cáo kỳ cũ không bị biến động ngược và bất biến `Doanh thu đại lý + Công nợ hãng == GMV đã tất toán` đúng tuyệt đối trong từng ngày/tháng/năm. Các khoản treo (`INVALID_PAYMENT`, hoàn chưa `COMPLETED`) chỉ nằm ở Tab 3 (_Dòng tiền cổng thanh toán_).
2. **Bảo toàn cân bằng kế toán khi voucher sàn vượt giá vé+hành lý hoặc khi đổi sang chuyến rẻ hơn:** khi khách tự hoàn vé (`CUSTOMER`), phí dịch vụ đại lý giữ lại được giới hạn tối đa bằng phần tiền khách thực sự trả cho phí dịch vụ (`current_paid − base_amount`), nên voucher 100% vẫn hoạt động khớp `BR-40` mà không lệch sổ. Khi đổi sang chuyến rẻ hơn (BR-72), phần chênh lệch không hoàn và phí đổi chuyến giữ nguyên ở hãng bay kể cả nếu chuyến mới bị hủy sau đó.
3. **Nhóm `Khách hàng` tách biệt khỏi ma trận phân quyền nội bộ & chống leo thang đặc quyền:** tài khoản tự đăng ký luôn thuộc nhóm `CUSTOMER`; tài khoản không thuộc nhóm `Quản trị viên` (dù được cấp `USER_MANAGE`/`PERMISSION_MANAGE`) không được chỉnh sửa tài khoản hay cột quyền của `Quản trị viên`, và luôn bảo vệ tài khoản `Quản trị viên` hoạt động cuối cùng.
4. **Đối soát theo hãng (cấp chiều) tách biệt với Doanh số theo tuyến (cấp chặng):** trong Tab 2, chế độ mặc định _Đối soát hãng bay_ tổng hợp từ `financial_entries` khớp 100% với Tab 1, còn _Doanh số theo tuyến_ giữ nguyên thống kê theo chặng `ACTIVE` (BR-111).
5. **Hoa hồng tính trên giá vé thực sau giảm của hãng (`max(0, fare − airline_discount)`):** công bằng khi hãng chạy mã khuyến mãi riêng; voucher đại lý không làm thay đổi tiền trả hãng.
6. **Phí dịch vụ đại lý cấu hình theo 2 mức nội địa / quốc tế trong `system_settings`**, không thu thêm lần 2 khi đổi chuyến, không hoàn khi khách tự hủy (`CUSTOMER`), hoàn 100% khi hãng hủy chuyến (`FLIGHT_CANCELLED`).
7. **Hành khách dùng cặp chuẩn `(id_type, id_number)`** thay cho cột `passport_number` rời rạc, hỗ trợ `CCCD` (12 số), `PASSPORT` (6–20 ký tự), `BIRTH_CERT` (trẻ em/em bé nội địa); áp dụng khoảng đệm trùng giờ cho các booking/chiều khác nhau, còn 2 chặng nối chuyến trong cùng 1 chiều vẫn theo BR-03.

### Phần để mở cho người lập kế hoạch & cài đặt (builder)

- Cách chia nhỏ Flyway migration (`V2` gộp hay tách `V2`–`V5`) và tổ chức gói nội bộ trong từng module miễn giữ đúng `ModularityTest`.
- Thiết kế chi tiết giao diện sidebar, chip lọc nhanh, bảng ma trận phân quyền theo đúng các token hiện có trong `DESIGN.md` và `globals.css`.
- Lựa chọn dùng `pg_advisory_xact_lock` với `hashtextextended` hay khóa trên 2 tham số `int` miễn đảm bảo khóa theo thứ tự xác định và không deadlock.
- Chi tiết tối ưu câu SQL báo cáo (CTE/subquery) và cấu trúc test tích hợp / Playwright E2E.
