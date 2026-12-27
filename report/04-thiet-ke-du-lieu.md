# Chương 4. Thiết kế dữ liệu

Chương này trình bày quá trình thiết kế cơ sở dữ liệu cho hệ thống SkyLine theo phương pháp thiết kế dữ liệu của môn học, xuất phát từ 13 yêu cầu nghiệp vụ ở Chương 2 để đáp ứng lần lượt ba mục tiêu: **tính đúng đắn**, **tính tiến hóa** và **yêu cầu hiệu quả** (thời gian truy xuất và dung lượng lưu trữ). Kết quả là lược đồ logic hoàn chỉnh gồm **20 bảng** cài đặt trên PostgreSQL 18.

---

## 4.1. Thuật toán thiết kế dữ liệu

Thuật toán duyệt tuần tự qua 13 yêu cầu nghiệp vụ (`YCNV-01` đến `YCNV-13`), xét hai khía cạnh cho mỗi bước: (1) *tính đúng đắn* (xác định thuộc tính mới từ biểu mẫu `BMx`, bố trí bảng, khóa chính và sơ đồ logic tăng dần) và (2) *tính tiến hóa* (tham số quy định đưa vào bảng `system_settings` đóng vai trò bảng `THAMSO`, cột snapshot và ràng buộc nghiệp vụ). Chi tiết kiểu dữ liệu và ràng buộc SQL của từng cột được tổng hợp đầy đủ tại mục 4.4 để tránh lặp lại. Sau 13 bước, mục 4.1.14 bổ sung bảng phục vụ yêu cầu bảo mật và mục 4.1.15 trình bày thiết kế cho yêu cầu hiệu quả.

---

### 4.1.1. Bước 1: Xét yêu cầu Tiếp nhận đăng ký tài khoản khách hàng (YCNV-01)

#### 1. Thiết kế dữ liệu với tính đúng đắn

- **Biểu mẫu & SĐLD:** `BM1` (`C-04 Đăng ký`), `Hình 2.2`.
- **Thuộc tính mới:** `email`, `password_hash`, `full_name`, `phone`, `role`, `status`, `created_at`, `updated_at`.
- **Thiết kế & khóa chính:** Tạo bảng mới `users`. Dù `email` duy nhất và không đổi, bổ sung thuộc tính trừu tượng `id` (`BIGINT` tự tăng) làm khóa chính để các khóa ngoại tham chiếu gọn và tối ưu phép nối bảng; `email` giữ tính duy nhất bằng `UNIQUE`.

```mermaid
erDiagram
    users {
        BIGINT id PK
        VARCHAR email
        VARCHAR password_hash
        VARCHAR full_name
        VARCHAR phone
        VARCHAR role
        VARCHAR status
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
```

_Hình 4.1: Sơ đồ logic bước 1 (Bảng users)_

#### 2. Thiết kế dữ liệu với tính tiến hóa

- **Quy định liên quan:** `QĐ1.1`, `QĐ1.2` (không có tham số thay đổi động).
- **Thiết kế:** `email` luôn lưu chữ thường và duy nhất; miền giá trị `role`, `status` kiểm soát bằng ràng buộc `CHECK` (mục 4.4.1). Sơ đồ logic giữ nguyên Hình 4.1.

---

### 4.1.2. Bước 2: Xét yêu cầu Tiếp nhận thông tin sân bay (YCNV-02)

#### 1. Thiết kế dữ liệu với tính đúng đắn

- **Biểu mẫu & SĐLD:** `BM2` (`A-01 Sân bay`), `Hình 2.3`.
- **Thuộc tính mới:** `code`, `name`, `city`, `country_code`, `timezone`, `active`.
- **Thiết kế & khóa chính:** Tạo bảng danh mục `airports`. Chọn mã IATA 3 ký tự `code` làm khóa chính tự nhiên (tối thiểu, không rỗng, duy nhất, bất biến).

```mermaid
erDiagram
    airports {
        VARCHAR code PK
        VARCHAR name
        VARCHAR city
        VARCHAR country_code
        VARCHAR timezone
        BOOLEAN active
    }
```

_Hình 4.2: Sơ đồ logic bước 2 (Bảng airports)_

#### 2. Thiết kế dữ liệu với tính tiến hóa

- **Quy định liên quan:** `QĐ2.1`, `QĐ2.2` (không có tham số thay đổi động).
- **Thiết kế:** Định dạng mã IATA và mã quốc gia được ràng buộc bằng `CHECK` (mục 4.4.4); cờ `active` cho phép ngừng kích hoạt sân bay đã được tham chiếu mà không xóa dữ liệu cũ. Sơ đồ logic giữ nguyên Hình 4.2.

---

### 4.1.3. Bước 3: Xét yêu cầu Tiếp nhận thông tin hãng hàng không, gói giá và bảng giá hành lý (YCNV-03)

#### 1. Thiết kế dữ liệu với tính đúng đắn

- **Biểu mẫu & SĐLD:** `BM3` (`A-02 Hãng bay`, `A-03 Chi tiết hãng`), `Hình 2.4`.
- **Thuộc tính mới:** Hãng bay (`code`, `name`, `ticket_prefix`, `active`); Gói giá (`airline_code`, `cabin_class`, `name`, `carry_on_kg`, `checked_baggage_kg`, `refundable`, `refund_fee`, `changeable`, `change_fee`, `active`); Bảng giá hành lý (`airline_code`, `weight_kg`, `price`, `active`).
- **Thiết kế & khóa chính:** Phân rã thành 3 bảng để tránh lặp thông tin: `airlines` (khóa chính tự nhiên `code` 2 ký tự), `fare_families` và `baggage_options` (đều dùng khóa chính trừu tượng `id` tự tăng, liên kết 1-n từ `airlines` qua `airline_code`).

```mermaid
erDiagram
    airlines ||--o{ fare_families : "định nghĩa"
    airlines ||--o{ baggage_options : "bán"
    airlines {
        VARCHAR code PK
        VARCHAR name
        VARCHAR ticket_prefix
        BOOLEAN active
    }
    fare_families {
        BIGINT id PK
        VARCHAR airline_code FK
        VARCHAR cabin_class
        VARCHAR name
        INT carry_on_kg
        INT checked_baggage_kg
        BOOLEAN refundable
        BIGINT refund_fee
        BOOLEAN changeable
        BIGINT change_fee
        BOOLEAN active
    }
    baggage_options {
        BIGINT id PK
        VARCHAR airline_code FK
        INT weight_kg
        BIGINT price
        BOOLEAN active
    }
```

_Hình 4.3: Sơ đồ logic bước 3 (Bảng airlines, fare_families, baggage_options)_

#### 2. Thiết kế dữ liệu với tính tiến hóa

- **Quy định liên quan:** `QĐ3.1`–`QĐ3.3` (không có tham số thay đổi động).
- **Thiết kế:** Cờ `active` dùng thay thao tác xóa khi đã có tham chiếu; tính duy nhất trong phạm vi hãng (`ticket_prefix`, tên gói giá, mức kg hành lý) được bảo đảm bằng `UNIQUE` (mục 4.4.5–4.4.7). Cơ chế snapshot gói giá thiết kế ở bước 7. Sơ đồ logic giữ nguyên Hình 4.3.

---

### 4.1.4. Bước 4: Xét yêu cầu Lập lịch chuyến bay (YCNV-04)

#### 1. Thiết kế dữ liệu với tính đúng đắn

- **Biểu mẫu & SĐLD:** `BM4` (`A-05 Tạo chuyến`), `Hình 2.5`.
- **Thuộc tính mới:** Chuyến bay (`airline_code`, `flight_number`, `departure_airport`, `arrival_airport`, `departure_time`, `arrival_time`, `aircraft_model`, `status`, `created_at`, `updated_at`); Kho ghế (`flight_id`, `cabin_class`, `total_seats`, `available_seats`); Giá bán (`flight_id`, `fare_family_id`, `price`).
- **Thiết kế & khóa chính:** Tạo 3 bảng đều dùng khóa chính trừu tượng `id` tự tăng: `flights` (khóa ngoại tới `airlines` và `airports`), `flight_cabins` (quan hệ 1-n từ `flights` lưu kho ghế từng hạng) và `flight_fares` (bảng trung gian phân rã quan hệ n-n giữa `flights` và `fare_families`, kèm giá cơ sở `price`).

```mermaid
erDiagram
    airlines ||--o{ flights : "khai thác"
    airports ||--o{ flights : "sân bay đi"
    airports ||--o{ flights : "sân bay đến"
    flights ||--|{ flight_cabins : "có hạng ghế"
    flights ||--o{ flight_fares : "bán gói"
    fare_families ||--o{ flight_fares : "được bán trên"
    flights {
        BIGINT id PK
        VARCHAR airline_code FK
        VARCHAR flight_number
        VARCHAR departure_airport FK
        VARCHAR arrival_airport FK
        TIMESTAMPTZ departure_time
        TIMESTAMPTZ arrival_time
        VARCHAR aircraft_model
        VARCHAR status
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    flight_cabins {
        BIGINT id PK
        BIGINT flight_id FK
        VARCHAR cabin_class
        INT total_seats
        INT available_seats
    }
    flight_fares {
        BIGINT id PK
        BIGINT flight_id FK
        BIGINT fare_family_id FK
        BIGINT price
    }
```

_Hình 4.4: Sơ đồ logic bước 4 (Bảng flights, flight_cabins, flight_fares)_

#### 2. Thiết kế dữ liệu với tính tiến hóa

- **Quy định liên quan:** `QĐ4.1`–`QĐ4.4` (không có tham số thay đổi động; giới hạn 180 ngày là hằng số).
- **Thiết kế:** Các điều kiện không trùng chuyến, sân bay đi khác đến và giờ hạ cánh sau cất cánh được ràng buộc ở mức bảng trên `flights` (mục 4.4.8–4.4.10). Sơ đồ logic giữ nguyên Hình 4.4.

---

### 4.1.5. Bước 5: Xét yêu cầu Tiếp nhận mã giảm giá (voucher) (YCNV-05)

#### 1. Thiết kế dữ liệu với tính đúng đắn

- **Biểu mẫu & SĐLD:** `BM5` (`A-07 Voucher`), `Hình 2.6`.
- **Thuộc tính mới:** `code`, `description`, `discount_type`, `discount_value`, `max_discount`, `min_order_amount`, `valid_from`, `valid_to`, `usage_limit`, `used_count`, `active`, `created_at`.
- **Thiết kế & khóa chính:** Tạo bảng mới `vouchers` dùng khóa chính trừu tượng `id` tự tăng (nhỏ gọn cho khóa ngoại ở `bookings`); `code` giữ `UNIQUE`.

```mermaid
erDiagram
    vouchers {
        BIGINT id PK
        VARCHAR code
        VARCHAR description
        VARCHAR discount_type
        BIGINT discount_value
        BIGINT max_discount
        BIGINT min_order_amount
        TIMESTAMPTZ valid_from
        TIMESTAMPTZ valid_to
        INT usage_limit
        INT used_count
        BOOLEAN active
        TIMESTAMPTZ created_at
    }
```

_Hình 4.5: Sơ đồ logic bước 5 (Bảng vouchers)_

#### 2. Thiết kế dữ liệu với tính tiến hóa

- **Quy định liên quan:** `QĐ5.1`–`QĐ5.3` (không có tham số thay đổi động).
- **Thiết kế:** Mỗi chương trình khuyến mại lưu thành một bản ghi mang đủ điều kiện giảm, thời hạn và giới hạn lượt (ràng buộc chi tiết tại mục 4.4.11), giúp thêm khuyến mại mới không cần sửa cấu trúc bảng. Giới hạn mỗi tài khoản dùng một voucher tối đa một lần được thiết kế ở bước 7. Sơ đồ logic giữ nguyên Hình 4.5.

---

### 4.1.6. Bước 6: Xét yêu cầu Tra cứu chuyến bay (YCNV-06)

#### 1. Thiết kế dữ liệu với tính đúng đắn

- **Biểu mẫu & SĐLD:** `BM6` (`C-01 Tìm chuyến`, `C-02 Kết quả tìm kiếm`), `Hình 2.7`.
- **Thiết kế:** Yêu cầu chỉ đọc dữ liệu từ các bảng đã thiết kế (`flights`, `flight_cabins`, `flight_fares`, `fare_families`, `airports`, `airlines`), không phát sinh thuộc tính hay bảng mới.

#### 2. Thiết kế dữ liệu với tính tiến hóa

- **Quy định & SĐLD thay đổi quy định:** `QĐ6.1`, `QĐ6.2`, `QĐ6.5`; `Hình 2.15` và `Bảng 2.15` (6 tham số: `booking.min_hours_before_departure`, `booking.max_seated_passengers`, `pricing.child_percent`, `pricing.infant_percent`, `search.min_connection_minutes`, `search.max_connection_minutes`).
- **Thuộc tính mới:** `key`, `value`, `description`, `updated_at`, `updated_by`.
- **Thiết kế & khóa chính:** Tạo bảng `system_settings` (đóng vai trò bảng `THAMSO` theo cặp khóa–giá trị), dùng `key` làm khóa chính tự nhiên và `updated_by` tham chiếu `users(id)` để truy vết người sửa. Nạp 6 tham số trên thành các bản ghi; Admin chỉ sửa giá trị tại `A-09`, không thêm/xóa khóa tham số.

```mermaid
erDiagram
    users |o--o{ system_settings : "sửa gần nhất"
    system_settings {
        VARCHAR key PK
        VARCHAR value
        VARCHAR description
        TIMESTAMPTZ updated_at
        BIGINT updated_by FK
    }
```

_Hình 4.6: Sơ đồ logic bước 6 (Tính tiến hóa - Bảng system_settings)_

---

### 4.1.7. Bước 7: Xét yêu cầu Tiếp nhận đặt vé và giữ chỗ (YCNV-07)

#### 1. Thiết kế dữ liệu với tính đúng đắn

- **Biểu mẫu & SĐLD:** `BM7` (`C-07 Đặt vé`), `Hình 2.8`.
- **Thuộc tính mới:** Phân nhóm theo đơn đặt vé (`code`, `user_id`, `status`, thông tin liên hệ, `voucher_id`, các khoản tiền tổng, `hold_expires_at`, mốc thời gian), chiều bay (`booking_id`, `direction`, `status`, `airline_code`, `fare_family_id`, `discount_amount`), chặng bay (`journey_id`, `flight_id`, `seq`, `status`, `created_at`), hành khách (`booking_id`, `type`, họ tên, giới tính, ngày sinh, giấy tờ hộ chiếu), vé (`segment_id`, `passenger_id`) và hành lý mua thêm (`journey_id`, `passenger_id`, `baggage_option_id`).
- **Thiết kế & khóa chính:** Tách cấu trúc đặt vé nhiều cấp thành 6 bảng đều dùng khóa chính trừu tượng `id` tự tăng: `bookings` (mã `code` 6 ký tự giữ `UNIQUE`), `booking_journeys` (1-n từ `bookings`), `booking_segments` (1-n từ `booking_journeys`), `passengers` (1-n từ `bookings`), `tickets` (bảng trung gian n-n giữa `booking_segments` và `passengers`) và `booking_baggage` (bảng trung gian n-n giữa `booking_journeys` và `passengers`, tham chiếu `baggage_options`).

```mermaid
erDiagram
    users ||--o{ bookings : "đặt"
    vouchers |o--o{ bookings : "áp dụng cho"
    bookings ||--|{ booking_journeys : "gồm chiều"
    bookings ||--|{ passengers : "gồm khách"
    airlines ||--o{ booking_journeys : "khai thác"
    fare_families ||--o{ booking_journeys : "được chọn cho"
    booking_journeys ||--|{ booking_segments : "gồm chặng"
    flights ||--o{ booking_segments : "được đặt trong"
    booking_segments ||--|{ tickets : "có vé"
    passengers ||--|{ tickets : "có vé"
    booking_journeys ||--o{ booking_baggage : "có hành lý"
    passengers ||--o{ booking_baggage : "mua"
    baggage_options ||--o{ booking_baggage : "được chọn trong"
    bookings {
        BIGINT id PK
        VARCHAR code
        BIGINT user_id FK
        VARCHAR status
        VARCHAR contact_name
        VARCHAR contact_email
        VARCHAR contact_phone
        BIGINT voucher_id FK
        BIGINT fare_total
        BIGINT baggage_total
        BIGINT discount_total
        BIGINT total_amount
        TIMESTAMPTZ hold_expires_at
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    booking_journeys {
        BIGINT id PK
        BIGINT booking_id FK
        VARCHAR direction
        VARCHAR status
        VARCHAR airline_code FK
        BIGINT fare_family_id FK
        BIGINT discount_amount
    }
    booking_segments {
        BIGINT id PK
        BIGINT journey_id FK
        BIGINT flight_id FK
        SMALLINT seq
        VARCHAR status
        TIMESTAMPTZ created_at
    }
    passengers {
        BIGINT id PK
        BIGINT booking_id FK
        VARCHAR type
        VARCHAR last_name
        VARCHAR first_name
        VARCHAR gender
        DATE date_of_birth
        VARCHAR nationality
        VARCHAR passport_number
        DATE passport_expiry
    }
    tickets {
        BIGINT id PK
        BIGINT segment_id FK
        BIGINT passenger_id FK
    }
    booking_baggage {
        BIGINT id PK
        BIGINT journey_id FK
        BIGINT passenger_id FK
        BIGINT baggage_option_id FK
    }
```

_Hình 4.7: Sơ đồ logic bước 7 (Tính đúng đắn - Cụm bảng đặt vé)_

#### 2. Thiết kế dữ liệu với tính tiến hóa

- **Quy định & SĐLD thay đổi quy định:** `QĐ7.1`–`QĐ7.6`; `Hình 2.15` (`Bảng 2.15`), bổ sung bản ghi tham số `booking.hold_minutes` (mặc định 15 phút) vào `system_settings` (dùng lại 3 tham số số khách/giá vé đã nạp ở bước 6).
- **Thuộc tính mới (snapshot theo `QĐ7.4`):** Bổ sung vào 4 bảng đã có để chốt giá và điều kiện gói giá tại thời điểm giữ chỗ: `booking_journeys` (`fare_family_name`, `cabin_class`, `carry_on_kg`, `checked_baggage_kg`, `refundable`, `refund_fee`, `changeable`, `change_fee`), `booking_segments` (`adult_price`), `tickets` (`fare_amount`) và `booking_baggage` (`weight_kg`, `price`).
- **Thiết kế:** Ngoài các cột snapshot, bổ sung chỉ mục duy nhất một phần trên `bookings(voucher_id, user_id)` cho các trạng thái còn hiệu lực để thực thi `QĐ5.3` và `QĐ7.6` (chi tiết ràng buộc xem mục 4.4.12–4.4.17).

```mermaid
erDiagram
    booking_journeys ||--|{ booking_segments : "gồm chặng"
    booking_segments ||--|{ tickets : "có vé"
    booking_journeys ||--o{ booking_baggage : "có hành lý"
    booking_journeys {
        BIGINT id PK
        VARCHAR fare_family_name
        VARCHAR cabin_class
        INT carry_on_kg
        INT checked_baggage_kg
        BOOLEAN refundable
        BIGINT refund_fee
        BOOLEAN changeable
        BIGINT change_fee
    }
    booking_segments {
        BIGINT id PK
        BIGINT adult_price
    }
    tickets {
        BIGINT id PK
        BIGINT fare_amount
    }
    booking_baggage {
        BIGINT id PK
        INT weight_kg
        BIGINT price
    }
```

_Hình 4.8: Sơ đồ logic bước 7 (Tính tiến hóa - Các cột snapshot)_

---

### 4.1.8. Bước 8: Xét yêu cầu Thanh toán và xuất vé điện tử (YCNV-08)

#### 1. Thiết kế dữ liệu với tính đúng đắn

- **Biểu mẫu & SĐLD:** `BM8` (`C-09 Chi tiết booking`, cổng VNPay), `Hình 2.9`.
- **Thuộc tính mới:** Lượt thanh toán (`booking_id`, `kind`, `provider`, `status`, `amount`, `txn_ref`, `provider_txn_no`, `provider_txn_date`, `response_code`, `raw_response`, `expires_at`, `created_at`, `completed_at`); Xuất vé (`bookings.issued_at`, `tickets.ticket_number`, `tickets.issued_at`).
- **Thiết kế & khóa chính:** Do một booking có thể thử thanh toán nhiều lần, tạo bảng mới `payments` (khóa chính trừu tượng `id` tự tăng, `txn_ref` duy nhất, quan hệ 1-n từ `bookings`) để lưu đối soát VNPay; bổ sung các cột xuất vé vào `bookings` và `tickets` (để `NULL` trước khi xuất vé).

```mermaid
erDiagram
    bookings ||--o{ payments : "được thanh toán bởi"
    bookings {
        BIGINT id PK
        TIMESTAMPTZ issued_at
    }
    tickets {
        BIGINT id PK
        VARCHAR ticket_number
        TIMESTAMPTZ issued_at
    }
    payments {
        BIGINT id PK
        BIGINT booking_id FK
        VARCHAR kind
        VARCHAR provider
        VARCHAR status
        BIGINT amount
        VARCHAR txn_ref
        VARCHAR provider_txn_no
        VARCHAR provider_txn_date
        VARCHAR response_code
        JSONB raw_response
        TIMESTAMPTZ expires_at
        TIMESTAMPTZ created_at
        TIMESTAMPTZ completed_at
    }
```

_Hình 4.9: Sơ đồ logic bước 8 (Bảng payments và cột xuất vé)_

#### 2. Thiết kế dữ liệu với tính tiến hóa

- **Quy định liên quan:** `QĐ8.1`–`QĐ8.4` (dùng lại tham số `booking.hold_minutes` từ bước 7, không phát sinh tham số mới).
- **Thiết kế:** Hai cột `kind` (`CHARGE`/`REFUND`) và `provider` (`VNPAY`/`MANUAL`) cho phép gộp chung sổ cái thu–hoàn vào một bảng và dễ mở rộng thêm cổng thanh toán mới mà không đổi cấu trúc bảng. Ràng buộc chi tiết trình bày ở mục 4.4.16 và 4.4.20; yêu cầu hoàn `QĐ8.4` thiết kế ở bước 9. Sơ đồ logic giữ nguyên Hình 4.9.

---

### 4.1.9. Bước 9: Xét yêu cầu Tiếp nhận và xử lý yêu cầu hoàn vé (YCNV-09)

#### 1. Thiết kế dữ liệu với tính đúng đắn

- **Biểu mẫu & SĐLD:** `BM9` (`C-10 Hoàn vé`, `S-04 Chi tiết yêu cầu hoàn`), `Hình 2.10`.
- **Thuộc tính mới:** Yêu cầu hoàn (`booking_id`, `journey_id`, `payment_id`, `source`, `status`, `base_amount`, `fee_amount`, `refund_amount`, `reason`, `staff_note`, `last_error`, `requested_by`, `processed_by`, `processed_at`, `completed_at`, `created_at`); Lượt hoàn trên `payments` (`refund_request_id`, `original_payment_id`).
- **Thiết kế & khóa chính:** Tạo bảng `refund_requests` (khóa chính trừu tượng `id` tự tăng) tham chiếu tới `bookings`, `booking_journeys` (`NULL` khi nguồn `INVALID_PAYMENT`), `payments` (lượt thu gốc cần hoàn khi `INVALID_PAYMENT`) và `users` (`requested_by`, `processed_by`). Bổ sung vào `payments` khóa ngoại `refund_request_id` và khóa ngoại tự tham chiếu `original_payment_id` để ghi nhận các lượt hoàn `kind = 'REFUND'` và theo dõi số dư còn hoàn của từng lượt thu.

```mermaid
erDiagram
    bookings ||--o{ refund_requests : "có"
    booking_journeys |o--o{ refund_requests : "được hoàn bởi"
    users |o--o{ refund_requests : "gửi / xử lý"
    payments |o--o{ refund_requests : "lượt thu gốc (payment_id)"
    refund_requests |o--o{ payments : "chi trả bằng lượt hoàn"
    payments |o--o{ payments : "hoàn cho lượt thu"
    refund_requests {
        BIGINT id PK
        BIGINT booking_id FK
        BIGINT journey_id FK
        BIGINT payment_id FK
        VARCHAR source
        VARCHAR status
        BIGINT base_amount
        BIGINT fee_amount
        BIGINT refund_amount
        VARCHAR reason
        VARCHAR staff_note
        VARCHAR last_error
        BIGINT requested_by FK
        BIGINT processed_by FK
        TIMESTAMPTZ processed_at
        TIMESTAMPTZ completed_at
        TIMESTAMPTZ created_at
    }
    payments {
        BIGINT id PK
        BIGINT refund_request_id FK
        BIGINT original_payment_id FK
    }
```

_Hình 4.10: Sơ đồ logic bước 9 (Bảng refund_requests và liên kết hoàn tiền)_

#### 2. Thiết kế dữ liệu với tính tiến hóa

- **Quy định & SĐLD thay đổi quy định:** `QĐ9.1`–`QĐ9.6`; `Hình 2.15` (`Bảng 2.15`), nạp thêm bản ghi tham số `aftersales.min_hours_before_departure` (mặc định 24 giờ) vào `system_settings`.
- **Thiết kế:** Chỉ mục duy nhất một phần trên `refund_requests(journey_id)` chặn mở hai yêu cầu hoàn cùng lúc cho một chiều; các ràng buộc `CHECK` bảo đảm công thức tính tiền hoàn và miễn phí/không từ chối cho nguồn hệ thống (chi tiết tại mục 4.4.19). Sơ đồ logic giữ nguyên Hình 4.10.

---

### 4.1.10. Bước 10: Xét yêu cầu Đổi lịch trình chuyến bay (YCNV-10)

#### 1. Thiết kế dữ liệu với tính đúng đắn

- **Biểu mẫu & SĐLD:** `BM10` (`C-11 Đổi chuyến`), `Hình 2.11`.
- **Thuộc tính mới:** Yêu cầu đổi (`booking_id`, `journey_id`, `status`, `old_fare_total`, `new_fare_total`, `change_fee_total`, `amount_due`, `hold_expires_at`, `created_at`, `completed_at`); Khóa ngoại `reschedule_id` trên `booking_segments` và `payments`.
- **Thiết kế & khóa chính:** Tạo bảng `reschedules` (khóa chính trừu tượng `id` tự tăng) tham chiếu `bookings` và `booking_journeys`. Thêm khóa ngoại `reschedule_id` vào `booking_segments` (gắn các chặng mới `PENDING_CHANGE`) và vào `payments` (gắn lượt thu chênh lệch/phí đổi).

```mermaid
erDiagram
    bookings ||--o{ reschedules : "có"
    booking_journeys ||--o{ reschedules : "được đổi bởi"
    reschedules |o--o{ booking_segments : "tạo chặng mới"
    reschedules |o--o{ payments : "thu tiền đổi"
    reschedules {
        BIGINT id PK
        BIGINT booking_id FK
        BIGINT journey_id FK
        VARCHAR status
        BIGINT old_fare_total
        BIGINT new_fare_total
        BIGINT change_fee_total
        BIGINT amount_due
        TIMESTAMPTZ hold_expires_at
        TIMESTAMPTZ created_at
        TIMESTAMPTZ completed_at
    }
    booking_segments {
        BIGINT id PK
        BIGINT reschedule_id FK
    }
    payments {
        BIGINT id PK
        BIGINT reschedule_id FK
    }
```

_Hình 4.11: Sơ đồ logic bước 10 (Bảng reschedules)_

#### 2. Thiết kế dữ liệu với tính tiến hóa

- **Quy định liên quan:** `QĐ10.1`–`QĐ10.5` (dùng lại hai tham số `booking.hold_minutes` và `aftersales.min_hours_before_departure`, không phát sinh tham số mới).
- **Thiết kế:** Chỉ mục duy nhất một phần trên `reschedules(journey_id)` và `booking_segments(journey_id, seq)` bảo đảm mỗi chiều có tối đa một yêu cầu đổi đang chờ và một chặng `ACTIVE` ở mỗi vị trí, đồng thời giữ lại chặng cũ ở trạng thái `REPLACED` làm lịch sử (chi tiết tại mục 4.4.14 và 4.4.18). Sơ đồ logic giữ nguyên Hình 4.11.

---

### 4.1.11. Bước 11: Xét yêu cầu Lập báo cáo doanh thu và dòng tiền (YCNV-11)

#### 1. Thiết kế dữ liệu với tính đúng đắn

- **Biểu mẫu & SĐLD:** `BM11` (`A-10 Báo cáo`), `Hình 2.12`.
- **Thiết kế:** Không phát sinh bảng hay cột mới. Báo cáo tổng hợp trực tiếp bằng truy vấn trên các bảng đã có: `payments` (dòng tiền theo `completed_at`), `tickets`–`booking_segments`–`flights`–`airlines` (doanh số vé theo `issued_at`) và `flight_cabins` (tỉ lệ lấp đầy từ `total_seats`, `available_seats`), tối ưu tốc độ bằng các chỉ mục ở mục 4.1.15.

#### 2. Thiết kế dữ liệu với tính tiến hóa

- **Quy định liên quan:** `QĐ11.1`–`QĐ11.3` (không có tham số thay đổi động).
- **Thiết kế:** Các tiêu chí lọc và nhóm đều dùng cột sẵn có nên mở rộng chiều thống kê không cần sửa cấu trúc bảng; giữ nguyên sơ đồ logic.

---

### 4.1.12. Bước 12: Xét yêu cầu Tra cứu booking (YCNV-12)

#### 1. Thiết kế dữ liệu với tính đúng đắn

- **Biểu mẫu & SĐLD:** `BM12` (`C-08`, `C-09`, `S-01`, `S-02`), `Hình 2.13`.
- **Thiết kế:** Không phát sinh bảng hay cột mới; dữ liệu được kết nối từ `bookings` sang các bảng chi tiết và tìm theo `code`, `contact_email`, `contact_phone`. Bổ sung chỉ mục `ix_bookings_user` trên `bookings(user_id, created_at DESC)` (mục 4.1.15).

#### 2. Thiết kế dữ liệu với tính tiến hóa

- **Quy định liên quan:** `QĐ12.1`, `QĐ12.2` (không có tham số thay đổi động). Phân quyền tra cứu dựa trên `users.role` và `bookings.user_id` sẵn có; giữ nguyên sơ đồ logic.

---

### 4.1.13. Bước 13: Xét yêu cầu Hủy chuyến bay (YCNV-13)

#### 1. Thiết kế dữ liệu với tính đúng đắn

- **Biểu mẫu & SĐLD:** `BM13` (`A-06 Chi tiết chuyến`), `Hình 2.14`.
- **Thiết kế:** Không phát sinh bảng hay cột mới. Thao tác hủy chuyến cập nhật trong một giao dịch trên các bảng đã có: chuyển `flights.status = 'CANCELLED'`, hủy booking/yêu cầu đổi `PENDING_PAYMENT` kèm trả ghế và lượt voucher, đồng thời tạo/chuyển bản ghi `refund_requests` nguồn `FLIGHT_CANCELLED` (phí 0) cho các chiều đã xuất vé.

#### 2. Thiết kế dữ liệu với tính tiến hóa

- **Quy định liên quan:** `QĐ13.1`, `QĐ13.2` (không có tham số thay đổi động). Khóa ngoại `booking_segments.flight_id` không xóa dây chuyền nên chuyến đã có booking chỉ chuyển `CANCELLED`, bảo toàn lịch sử đặt vé; giữ nguyên sơ đồ logic.

---

### 4.1.14. Thiết kế dữ liệu cho yêu cầu hệ thống (bảo mật đặt lại mật khẩu)

Để đáp ứng yêu cầu bảo mật liên kết đặt lại mật khẩu dùng một lần và hết hạn sau 30 phút (mục 2.1.3), tạo bảng `password_reset_tokens` (khóa chính trừu tượng `id`, quan hệ 1-n từ `users` qua `user_id`) lưu giá trị băm SHA-256 của token (`token_hash` duy nhất), thời điểm hết hạn (`expires_at`), thời điểm sử dụng (`used_at`) và thời điểm tạo (`created_at`).

```mermaid
erDiagram
    users ||--o{ password_reset_tokens : "có"
    users {
        BIGINT id PK
    }
    password_reset_tokens {
        BIGINT id PK
        BIGINT user_id FK
        VARCHAR token_hash
        TIMESTAMPTZ expires_at
        TIMESTAMPTZ used_at
        TIMESTAMPTZ created_at
    }
```

_Hình 4.12: Sơ đồ logic cho yêu cầu hệ thống (Bảng password_reset_tokens)_

---

### 4.1.15. Thiết kế dữ liệu với yêu cầu hiệu quả

1. **Hiệu quả về thời gian truy xuất:**
   - *Thuộc tính tính toán:* Lưu sẵn `flight_cabins.available_seats` (cập nhật nguyên tử khi giữ/trả ghế), `vouchers.used_count`, các cột tổng tiền trên `bookings` (`fare_total`, `baggage_total`, `discount_total`, `total_amount`), `reschedules.amount_due` và `refund_requests.refund_amount` để tránh quét tổng hợp khi đọc.
   - *Chỉ mục truy vấn:* Chỉ mục kết hợp tìm chuyến (`ix_flights_route_time`, `ix_flights_origin_time`), tra cứu đơn theo khách (`ix_bookings_user`), cùng 4 chỉ mục một phần (partial index) kích thước nhỏ phục vụ quét hết hạn và báo cáo (`ix_bookings_hold`, `ix_reschedules_hold`, `ix_payments_completed`, `ix_tickets_issued_at`).
2. **Hiệu quả về dung lượng lưu trữ và chuẩn hóa:**
   - *Tách tổng quát – chi tiết và bảng danh mục:* Tách `bookings` với các bảng con, `flights` với `flight_cabins`/`flight_fares`; tách danh mục `airports`, `airlines`, `fare_families`, `baggage_options` và chỉ lưu mã khóa ngoại tại bảng giao dịch.
   - *Mức chuẩn hóa:* Toàn bộ cột đều nguyên tố; phần lớn bảng đạt 3NF, chỉ giữ dư thừa có chủ đích cho các thuộc tính tính toán, cột snapshot (`QĐ7.4`) và `booking_journeys.airline_code` nhằm bảo đảm hiệu năng và tính tiến hóa.
   - *Các kiểu mã hóa:* Mã liên tiếp (`id` tự tăng, 10 số cuối số vé), mã diễn nghĩa (mã IATA sân bay 3 ký tự, hãng 2 ký tự) và mã phân đoạn (số hiệu chuyến `VN213`, số vé 13 chữ số = 3 số tiền tố hãng + 10 số tăng dần).

---

## 4.2. Sơ đồ logic hoàn chỉnh

Sơ đồ logic hoàn chỉnh tổng hợp toàn bộ **20 bảng** và **35 khóa ngoại** từ mục 4.1:

```mermaid
erDiagram
    users ||--o{ password_reset_tokens : "có"
    users |o--o{ system_settings : "sửa gần nhất"
    users ||--o{ bookings : "đặt"
    users |o--o{ refund_requests : "gửi (requested_by)"
    users |o--o{ refund_requests : "xử lý (processed_by)"
    airlines ||--o{ fare_families : "định nghĩa"
    airlines ||--o{ baggage_options : "bán"
    airlines ||--o{ flights : "khai thác"
    airlines ||--o{ booking_journeys : "khai thác"
    airports ||--o{ flights : "sân bay đi"
    airports ||--o{ flights : "sân bay đến"
    flights ||--|{ flight_cabins : "có hạng ghế"
    flights ||--o{ flight_fares : "bán gói"
    fare_families ||--o{ flight_fares : "được bán trên"
    fare_families ||--o{ booking_journeys : "được chọn cho"
    vouchers |o--o{ bookings : "áp dụng cho"
    bookings ||--|{ booking_journeys : "gồm chiều"
    bookings ||--|{ passengers : "gồm khách"
    booking_journeys ||--|{ booking_segments : "gồm chặng"
    flights ||--o{ booking_segments : "được đặt trong"
    booking_segments ||--|{ tickets : "có vé"
    passengers ||--|{ tickets : "có vé"
    booking_journeys ||--o{ booking_baggage : "có hành lý"
    passengers ||--o{ booking_baggage : "mua"
    baggage_options ||--o{ booking_baggage : "được chọn trong"
    bookings ||--o{ payments : "thu và hoàn"
    payments |o--o{ payments : "lượt hoàn của lượt thu"
    bookings ||--o{ refund_requests : "có"
    booking_journeys |o--o{ refund_requests : "được hoàn bởi"
    payments |o--o{ refund_requests : "lượt thu gốc"
    refund_requests |o--o{ payments : "chi trả hoàn"
    bookings ||--o{ reschedules : "có"
    booking_journeys ||--o{ reschedules : "được đổi bởi"
    reschedules |o--o{ booking_segments : "tạo chặng mới"
    reschedules |o--o{ payments : "thu tiền đổi"
    users {
        BIGINT id PK
        VARCHAR email
        VARCHAR password_hash
        VARCHAR full_name
        VARCHAR phone
        VARCHAR role
        VARCHAR status
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    password_reset_tokens {
        BIGINT id PK
        BIGINT user_id FK
        VARCHAR token_hash
        TIMESTAMPTZ expires_at
        TIMESTAMPTZ used_at
        TIMESTAMPTZ created_at
    }
    system_settings {
        VARCHAR key PK
        VARCHAR value
        VARCHAR description
        TIMESTAMPTZ updated_at
        BIGINT updated_by FK
    }
    airports {
        VARCHAR code PK
        VARCHAR name
        VARCHAR city
        VARCHAR country_code
        VARCHAR timezone
        BOOLEAN active
    }
    airlines {
        VARCHAR code PK
        VARCHAR name
        VARCHAR ticket_prefix
        BOOLEAN active
    }
    fare_families {
        BIGINT id PK
        VARCHAR airline_code FK
        VARCHAR cabin_class
        VARCHAR name
        INT carry_on_kg
        INT checked_baggage_kg
        BOOLEAN refundable
        BIGINT refund_fee
        BOOLEAN changeable
        BIGINT change_fee
        BOOLEAN active
    }
    baggage_options {
        BIGINT id PK
        VARCHAR airline_code FK
        INT weight_kg
        BIGINT price
        BOOLEAN active
    }
    flights {
        BIGINT id PK
        VARCHAR airline_code FK
        VARCHAR flight_number
        VARCHAR departure_airport FK
        VARCHAR arrival_airport FK
        TIMESTAMPTZ departure_time
        TIMESTAMPTZ arrival_time
        VARCHAR aircraft_model
        VARCHAR status
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    flight_cabins {
        BIGINT id PK
        BIGINT flight_id FK
        VARCHAR cabin_class
        INT total_seats
        INT available_seats
    }
    flight_fares {
        BIGINT id PK
        BIGINT flight_id FK
        BIGINT fare_family_id FK
        BIGINT price
    }
    vouchers {
        BIGINT id PK
        VARCHAR code
        VARCHAR description
        VARCHAR discount_type
        BIGINT discount_value
        BIGINT max_discount
        BIGINT min_order_amount
        TIMESTAMPTZ valid_from
        TIMESTAMPTZ valid_to
        INT usage_limit
        INT used_count
        BOOLEAN active
        TIMESTAMPTZ created_at
    }
    bookings {
        BIGINT id PK
        VARCHAR code
        BIGINT user_id FK
        VARCHAR status
        VARCHAR contact_name
        VARCHAR contact_email
        VARCHAR contact_phone
        BIGINT voucher_id FK
        BIGINT fare_total
        BIGINT baggage_total
        BIGINT discount_total
        BIGINT total_amount
        TIMESTAMPTZ hold_expires_at
        TIMESTAMPTZ issued_at
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }
    booking_journeys {
        BIGINT id PK
        BIGINT booking_id FK
        VARCHAR direction
        VARCHAR status
        VARCHAR airline_code FK
        BIGINT fare_family_id FK
        VARCHAR fare_family_name
        VARCHAR cabin_class
        INT carry_on_kg
        INT checked_baggage_kg
        BOOLEAN refundable
        BIGINT refund_fee
        BOOLEAN changeable
        BIGINT change_fee
        BIGINT discount_amount
    }
    booking_segments {
        BIGINT id PK
        BIGINT journey_id FK
        BIGINT flight_id FK
        SMALLINT seq
        VARCHAR status
        BIGINT adult_price
        BIGINT reschedule_id FK
        TIMESTAMPTZ created_at
    }
    passengers {
        BIGINT id PK
        BIGINT booking_id FK
        VARCHAR type
        VARCHAR last_name
        VARCHAR first_name
        VARCHAR gender
        DATE date_of_birth
        VARCHAR nationality
        VARCHAR passport_number
        DATE passport_expiry
    }
    tickets {
        BIGINT id PK
        BIGINT segment_id FK
        BIGINT passenger_id FK
        BIGINT fare_amount
        VARCHAR ticket_number
        TIMESTAMPTZ issued_at
    }
    booking_baggage {
        BIGINT id PK
        BIGINT journey_id FK
        BIGINT passenger_id FK
        BIGINT baggage_option_id FK
        INT weight_kg
        BIGINT price
    }
    reschedules {
        BIGINT id PK
        BIGINT booking_id FK
        BIGINT journey_id FK
        VARCHAR status
        BIGINT old_fare_total
        BIGINT new_fare_total
        BIGINT change_fee_total
        BIGINT amount_due
        TIMESTAMPTZ hold_expires_at
        TIMESTAMPTZ created_at
        TIMESTAMPTZ completed_at
    }
    refund_requests {
        BIGINT id PK
        BIGINT booking_id FK
        BIGINT journey_id FK
        BIGINT payment_id FK
        VARCHAR source
        VARCHAR status
        BIGINT base_amount
        BIGINT fee_amount
        BIGINT refund_amount
        VARCHAR reason
        VARCHAR staff_note
        VARCHAR last_error
        BIGINT requested_by FK
        BIGINT processed_by FK
        TIMESTAMPTZ processed_at
        TIMESTAMPTZ completed_at
        TIMESTAMPTZ created_at
    }
    payments {
        BIGINT id PK
        BIGINT booking_id FK
        VARCHAR kind
        VARCHAR provider
        VARCHAR status
        BIGINT amount
        BIGINT reschedule_id FK
        BIGINT refund_request_id FK
        BIGINT original_payment_id FK
        VARCHAR txn_ref
        VARCHAR provider_txn_no
        VARCHAR provider_txn_date
        VARCHAR response_code
        JSONB raw_response
        TIMESTAMPTZ expires_at
        TIMESTAMPTZ created_at
        TIMESTAMPTZ completed_at
    }
```

_Hình 4.13: Sơ đồ logic hoàn chỉnh của cơ sở dữ liệu hệ thống_

---

## 4.3. Danh sách các bảng dữ liệu (table) trong sơ đồ

_Bảng 4.1: Danh sách 20 bảng dữ liệu trong sơ đồ logic_

| STT | Tên bảng dữ liệu        | Diễn giải                                                                     |
| :-: | :---------------------- | :---------------------------------------------------------------------------- |
|  1  | `users`                 | Tài khoản người dùng hệ thống (`CUSTOMER`, `STAFF`, `ADMIN`)                  |
|  2  | `password_reset_tokens` | Token dùng một lần để đặt lại mật khẩu                                        |
|  3  | `system_settings`       | Tham số nghiệp vụ thay đổi động (bảng `THAMSO`)                               |
|  4  | `airports`              | Danh mục sân bay (mã IATA, thành phố, quốc gia, múi giờ IANA)                 |
|  5  | `airlines`              | Danh mục hãng hàng không (mã IATA, tiền tố vé 3 chữ số)                       |
|  6  | `fare_families`         | Danh mục gói giá dịch vụ (hành lý miễn cước, điều kiện và phí hoàn/đổi)       |
|  7  | `baggage_options`       | Bảng giá các mức hành lý ký gửi mua thêm của từng hãng                        |
|  8  | `flights`               | Lịch trình các chuyến bay khai thác                                           |
|  9  | `flight_cabins`         | Kho ghế và số ghế còn trống theo hạng ghế trên từng chuyến                    |
| 10  | `flight_fares`          | Giá bán người lớn theo từng gói giá trên mỗi chuyến bay                       |
| 11  | `vouchers`              | Mã giảm giá khuyến mại kèm điều kiện, thời hạn và giới hạn lượt               |
| 12  | `bookings`              | Thông tin tổng quát đơn đặt vé, mã đặt chỗ, liên hệ và tổng tiền              |
| 13  | `booking_journeys`      | Chiều bay của đơn đặt vé kèm snapshot điều kiện gói giá                       |
| 14  | `booking_segments`      | Chặng bay cấu thành chiều bay, gắn chuyến bay và snapshot giá người lớn       |
| 15  | `passengers`            | Danh sách hành khách của đơn đặt vé và giấy tờ hộ chiếu                       |
| 16  | `tickets`               | Vé điện tử (1 hành khách × 1 chặng) kèm số vé 13 chữ số                       |
| 17  | `booking_baggage`       | Hành lý ký gửi mua thêm (1 hành khách × 1 chiều) kèm snapshot giá             |
| 18  | `reschedules`           | Yêu cầu đổi lịch trình chuyến bay kèm phí đổi và chênh lệch giá               |
| 19  | `refund_requests`       | Yêu cầu hoàn vé theo chiều hoặc lượt thu lỗi kèm trạng thái duyệt             |
| 20  | `payments`              | Sổ cái giao dịch thu tiền (`CHARGE`) và hoàn tiền (`REFUND`)                  |

---

## 4.4. Mô tả từng bảng dữ liệu

Ký hiệu viết gọn trong cột Ràng buộc: `PK` (khóa chính), `IDENTITY` (`GENERATED ALWAYS AS IDENTITY`), `FK → bảng(cột)` (khóa ngoại), `NN` (`NOT NULL`), `UQ` (`UNIQUE`), `DF` (`DEFAULT`).

### 4.4.1. Bảng users (Tài khoản người dùng)

_Bảng 4.2: Cấu trúc bảng users_

| STT | Thuộc tính      | Kiểu dữ liệu | Ràng buộc                                                        | Diễn giải                         |
| :-: | :-------------- | :----------- | :--------------------------------------------------------------- | :-------------------------------- |
|  1  | `id`            | BIGINT       | PK, IDENTITY                                                     | Khóa chính tự tăng                |
|  2  | `email`         | VARCHAR(255) | NN, UQ, CHECK (email = lower(email))                             | Email đăng nhập (chữ thường)      |
|  3  | `password_hash` | VARCHAR(100) | NN                                                               | Chuỗi băm mật khẩu BCrypt         |
|  4  | `full_name`     | VARCHAR(100) | NN                                                               | Họ và tên chủ tài khoản           |
|  5  | `phone`         | VARCHAR(20)  | NN                                                               | Số điện thoại liên hệ             |
|  6  | `role`          | VARCHAR(20)  | NN, CHECK (role IN ('CUSTOMER','STAFF','ADMIN'))                 | Vai trò người dùng                |
|  7  | `status`        | VARCHAR(20)  | NN, DF 'ACTIVE', CHECK (status IN ('ACTIVE','LOCKED'))           | Trạng thái tài khoản              |
|  8  | `created_at`    | TIMESTAMPTZ  | NN, DF now()                                                     | Thời điểm tạo (UTC)               |
|  9  | `updated_at`    | TIMESTAMPTZ  | NN, DF now()                                                     | Thời điểm cập nhật gần nhất       |

### 4.4.2. Bảng password_reset_tokens (Token đặt lại mật khẩu)

_Bảng 4.3: Cấu trúc bảng password_reset_tokens_

| STT | Thuộc tính   | Kiểu dữ liệu | Ràng buộc                  | Diễn giải                               |
| :-: | :----------- | :----------- | :------------------------- | :-------------------------------------- |
|  1  | `id`         | BIGINT       | PK, IDENTITY               | Khóa chính tự tăng                      |
|  2  | `user_id`    | BIGINT       | NN, FK → users(id)         | Tài khoản yêu cầu đặt lại mật khẩu      |
|  3  | `token_hash` | VARCHAR(64)  | NN, UQ                     | Giá trị băm SHA-256 của token           |
|  4  | `expires_at` | TIMESTAMPTZ  | NN                         | Thời điểm hết hạn (sau 30 phút)         |
|  5  | `used_at`    | TIMESTAMPTZ  | NULL                       | Thời điểm đã sử dụng token              |
|  6  | `created_at` | TIMESTAMPTZ  | NN, DF now()               | Thời điểm tạo token                     |

### 4.4.3. Bảng system_settings (Tham số hệ thống - Bảng THAMSO)

_Bảng 4.4: Cấu trúc bảng system_settings_

| STT | Thuộc tính    | Kiểu dữ liệu | Ràng buộc            | Diễn giải                           |
| :-: | :------------ | :----------- | :------------------- | :---------------------------------- |
|  1  | `key`         | VARCHAR(100) | PK                   | Khóa định danh tham số              |
|  2  | `value`       | VARCHAR(100) | NN                   | Giá trị hiện hành (dạng chuỗi)      |
|  3  | `description` | VARCHAR(255) | NN                   | Ý nghĩa và phạm vi áp dụng          |
|  4  | `updated_at`  | TIMESTAMPTZ  | NN, DF now()         | Thời điểm sửa gần nhất              |
|  5  | `updated_by`  | BIGINT       | NULL, FK → users(id) | Quản trị viên sửa gần nhất          |

### 4.4.4. Bảng airports (Danh mục sân bay)

_Bảng 4.5: Cấu trúc bảng airports_

| STT | Thuộc tính     | Kiểu dữ liệu | Ràng buộc                               | Diễn giải                            |
| :-: | :------------- | :----------- | :-------------------------------------- | :----------------------------------- |
|  1  | `code`         | VARCHAR(3)   | PK, CHECK (code ~ '^[A-Z]{3}$')         | Mã IATA 3 chữ cái in hoa             |
|  2  | `name`         | VARCHAR(100) | NN                                      | Tên sân bay                          |
|  3  | `city`         | VARCHAR(100) | NN                                      | Thành phố                            |
|  4  | `country_code` | VARCHAR(2)   | NN, CHECK (country_code ~ '^[A-Z]{2}$') | Mã quốc gia ISO 3166-1 alpha-2       |
|  5  | `timezone`     | VARCHAR(50)  | NN                                      | Múi giờ chuẩn IANA                   |
|  6  | `active`       | BOOLEAN      | NN, DF TRUE                             | Trạng thái kích hoạt                 |

### 4.4.5. Bảng airlines (Danh mục hãng hàng không)

_Bảng 4.6: Cấu trúc bảng airlines_

| STT | Thuộc tính      | Kiểu dữ liệu | Ràng buộc                                          | Diễn giải                          |
| :-: | :-------------- | :----------- | :------------------------------------------------- | :--------------------------------- |
|  1  | `code`          | VARCHAR(2)   | PK, CHECK (code ~ '^[A-Z0-9]{2}$')                 | Mã IATA 2 ký tự của hãng           |
|  2  | `name`          | VARCHAR(100) | NN                                                 | Tên hãng hàng không                |
|  3  | `ticket_prefix` | VARCHAR(3)   | NN, UQ, CHECK (ticket_prefix ~ '^[0-9]{3}$')       | Tiền tố 3 chữ số tạo số vé         |
|  4  | `active`        | BOOLEAN      | NN, DF TRUE                                        | Trạng thái kích hoạt               |

### 4.4.6. Bảng fare_families (Danh mục gói giá dịch vụ)

_Bảng 4.7: Cấu trúc bảng fare_families_

| STT | Thuộc tính           | Kiểu dữ liệu | Ràng buộc                                                                  | Diễn giải                           |
| :-: | :------------------- | :----------- | :------------------------------------------------------------------------- | :---------------------------------- |
|  1  | `id`                 | BIGINT       | PK, IDENTITY                                                               | Khóa chính tự tăng                  |
|  2  | `airline_code`       | VARCHAR(2)   | NN, FK → airlines(code)                                                    | Hãng sở hữu gói giá                 |
|  3  | `cabin_class`        | VARCHAR(20)  | NN, CHECK (cabin_class IN ('ECONOMY','PREMIUM_ECONOMY','BUSINESS','FIRST')) | Hạng khoang ghế                     |
|  4  | `name`               | VARCHAR(50)  | NN                                                                         | Tên gói giá                         |
|  5  | `carry_on_kg`        | INT          | NN, CHECK (carry_on_kg >= 0)                                               | Hành lý xách tay miễn cước (kg)     |
|  6  | `checked_baggage_kg` | INT          | NN, CHECK (checked_baggage_kg >= 0)                                        | Hành lý ký gửi miễn cước (kg)       |
|  7  | `refundable`         | BOOLEAN      | NN                                                                         | Cho phép hoàn vé                    |
|  8  | `refund_fee`         | BIGINT       | NN, DF 0, CHECK (refund_fee >= 0)                                          | Phí hoàn mỗi khách chiếm ghế (VND)  |
|  9  | `changeable`         | BOOLEAN      | NN                                                                         | Cho phép đổi chuyến                 |
| 10  | `change_fee`         | BIGINT       | NN, DF 0, CHECK (change_fee >= 0)                                          | Phí đổi mỗi khách chiếm ghế (VND)   |
| 11  | `active`             | BOOLEAN      | NN, DF TRUE                                                                | Trạng thái kích hoạt                |

_Ràng buộc bảng:_ `UNIQUE (airline_code, name)`.

### 4.4.7. Bảng baggage_options (Bảng giá hành lý ký gửi mua thêm)

_Bảng 4.8: Cấu trúc bảng baggage_options_

| STT | Thuộc tính     | Kiểu dữ liệu | Ràng buộc                       | Diễn giải                           |
| :-: | :------------- | :----------- | :------------------------------ | :---------------------------------- |
|  1  | `id`           | BIGINT       | PK, IDENTITY                    | Khóa chính tự tăng                  |
|  2  | `airline_code` | VARCHAR(2)   | NN, FK → airlines(code)         | Hãng cung cấp dịch vụ               |
|  3  | `weight_kg`    | INT          | NN, CHECK (weight_kg > 0)       | Khối lượng mua thêm (kg)            |
|  4  | `price`        | BIGINT       | NN, CHECK (price > 0)           | Đơn giá mỗi khách / chiều (VND)     |
|  5  | `active`       | BOOLEAN      | NN, DF TRUE                     | Trạng thái mở bán                   |

_Ràng buộc bảng:_ `UNIQUE (airline_code, weight_kg)`.

### 4.4.8. Bảng flights (Lịch trình chuyến bay)

_Bảng 4.9: Cấu trúc bảng flights_

| STT | Thuộc tính          | Kiểu dữ liệu | Ràng buộc                                                           | Diễn giải                         |
| :-: | :------------------ | :----------- | :------------------------------------------------------------------ | :-------------------------------- |
|  1  | `id`                | BIGINT       | PK, IDENTITY                                                        | Khóa chính tự tăng                |
|  2  | `airline_code`      | VARCHAR(2)   | NN, FK → airlines(code)                                             | Hãng khai thác                    |
|  3  | `flight_number`     | VARCHAR(6)   | NN, CHECK (flight_number ~ '^[A-Z0-9]{2}[0-9]{1,4}$')               | Số hiệu chuyến bay                |
|  4  | `departure_airport` | VARCHAR(3)   | NN, FK → airports(code)                                             | Sân bay cất cánh                  |
|  5  | `arrival_airport`   | VARCHAR(3)   | NN, FK → airports(code)                                             | Sân bay hạ cánh                   |
|  6  | `departure_time`    | TIMESTAMPTZ  | NN                                                                  | Giờ cất cánh dự kiến (UTC)        |
|  7  | `arrival_time`      | TIMESTAMPTZ  | NN                                                                  | Giờ hạ cánh dự kiến (UTC)         |
|  8  | `aircraft_model`    | VARCHAR(50)  | NULL                                                                | Loại tàu bay                      |
|  9  | `status`            | VARCHAR(20)  | NN, DF 'SCHEDULED', CHECK (status IN ('SCHEDULED','CANCELLED'))     | Trạng thái chuyến bay             |
| 10  | `created_at`        | TIMESTAMPTZ  | NN, DF now()                                                        | Thời điểm tạo                     |
| 11  | `updated_at`        | TIMESTAMPTZ  | NN, DF now()                                                        | Thời điểm cập nhật gần nhất       |

_Ràng buộc bảng:_ `CHECK (left(flight_number, 2) = airline_code)`, `CHECK (departure_airport <> arrival_airport)`, `CHECK (arrival_time > departure_time)`, `UNIQUE (airline_code, flight_number, departure_time)`.

### 4.4.9. Bảng flight_cabins (Kho ghế theo hạng của chuyến bay)

_Bảng 4.10: Cấu trúc bảng flight_cabins_

| STT | Thuộc tính        | Kiểu dữ liệu | Ràng buộc                                                                  | Diễn giải                             |
| :-: | :---------------- | :----------- | :------------------------------------------------------------------------- | :------------------------------------ |
|  1  | `id`              | BIGINT       | PK, IDENTITY                                                               | Khóa chính tự tăng                    |
|  2  | `flight_id`       | BIGINT       | NN, FK → flights(id) ON DELETE CASCADE                                     | Chuyến bay áp dụng                    |
|  3  | `cabin_class`     | VARCHAR(20)  | NN, CHECK (cabin_class IN ('ECONOMY','PREMIUM_ECONOMY','BUSINESS','FIRST')) | Hạng khoang ghế                       |
|  4  | `total_seats`     | INT          | NN, CHECK (total_seats > 0)                                                | Tổng số ghế mở bán                    |
|  5  | `available_seats` | INT          | NN                                                                         | Thuộc tính tính toán: ghế còn trống   |

_Ràng buộc bảng:_ `UNIQUE (flight_id, cabin_class)`, `CHECK (available_seats BETWEEN 0 AND total_seats)`.

### 4.4.10. Bảng flight_fares (Giá bán theo gói giá của chuyến bay)

_Bảng 4.11: Cấu trúc bảng flight_fares_

| STT | Thuộc tính       | Kiểu dữ liệu | Ràng buộc                               | Diễn giải                           |
| :-: | :--------------- | :----------- | :-------------------------------------- | :---------------------------------- |
|  1  | `id`             | BIGINT       | PK, IDENTITY                            | Khóa chính tự tăng                  |
|  2  | `flight_id`      | BIGINT       | NN, FK → flights(id) ON DELETE CASCADE  | Chuyến bay áp dụng                  |
|  3  | `fare_family_id` | BIGINT       | NN, FK → fare_families(id)              | Gói giá mở bán                      |
|  4  | `price`          | BIGINT       | NN, CHECK (price > 0)                   | Giá người lớn / chặng (VND)         |

_Ràng buộc bảng:_ `UNIQUE (flight_id, fare_family_id)`.

### 4.4.11. Bảng vouchers (Mã giảm giá khuyến mại)

_Bảng 4.12: Cấu trúc bảng vouchers_

| STT | Thuộc tính         | Kiểu dữ liệu | Ràng buộc                                       | Diễn giải                              |
| :-: | :----------------- | :----------- | :---------------------------------------------- | :------------------------------------- |
|  1  | `id`               | BIGINT       | PK, IDENTITY                                    | Khóa chính tự tăng                     |
|  2  | `code`             | VARCHAR(30)  | NN, UQ, CHECK (code ~ '^[A-Z0-9]{3,30}$')       | Mã khuyến mại                          |
|  3  | `description`      | VARCHAR(255) | NN                                              | Mô tả chương trình ưu đãi              |
|  4  | `discount_type`    | VARCHAR(10)  | NN, CHECK (discount_type IN ('PERCENT','FIXED')) | Loại giảm giá                          |
|  5  | `discount_value`   | BIGINT       | NN, CHECK (discount_value > 0)                  | Mức giảm (% hoặc VND)                  |
|  6  | `max_discount`     | BIGINT       | NULL, CHECK (max_discount > 0)                  | Giảm tối đa (chỉ cho `PERCENT`)        |
|  7  | `min_order_amount` | BIGINT       | NN, DF 0, CHECK (min_order_amount >= 0)         | Giá trị đơn tối thiểu (VND)            |
|  8  | `valid_from`       | TIMESTAMPTZ  | NN                                              | Thời điểm bắt đầu hiệu lực             |
|  9  | `valid_to`         | TIMESTAMPTZ  | NN                                              | Thời điểm kết thúc hiệu lực            |
| 10  | `usage_limit`      | INT          | NULL, CHECK (usage_limit > 0)                   | Giới hạn lượt dùng (`NULL`: vô hạn)    |
| 11  | `used_count`       | INT          | NN, DF 0                                        | Thuộc tính tính toán: số lượt đã dùng  |
| 12  | `active`           | BOOLEAN      | NN, DF TRUE                                     | Trạng thái kích hoạt                   |
| 13  | `created_at`       | TIMESTAMPTZ  | NN, DF now()                                    | Thời điểm tạo                          |

_Ràng buộc bảng:_ `CHECK (valid_to > valid_from)`, `CHECK (discount_type <> 'PERCENT' OR discount_value <= 100)`, `CHECK (discount_type = 'PERCENT' OR max_discount IS NULL)`, `CHECK (used_count >= 0 AND (usage_limit IS NULL OR used_count <= usage_limit))`.

### 4.4.12. Bảng bookings (Đơn đặt vé)

_Bảng 4.13: Cấu trúc bảng bookings_

| STT | Thuộc tính        | Kiểu dữ liệu | Ràng buộc                                                                             | Diễn giải                           |
| :-: | :---------------- | :----------- | :------------------------------------------------------------------------------------ | :---------------------------------- |
|  1  | `id`              | BIGINT       | PK, IDENTITY                                                                          | Khóa chính tự tăng                  |
|  2  | `code`            | VARCHAR(6)   | NN, UQ, CHECK (code ~ '^[A-HJ-NP-Z2-9]{6}$')                                          | Mã đặt chỗ 6 ký tự (PNR)            |
|  3  | `user_id`         | BIGINT       | NN, FK → users(id)                                                                    | Khách hàng đặt vé                   |
|  4  | `status`          | VARCHAR(20)  | NN, CHECK (status IN ('PENDING_PAYMENT','ISSUED','EXPIRED','CANCELLED','REFUNDED'))   | Trạng thái đơn đặt vé               |
|  5  | `contact_name`    | VARCHAR(100) | NN                                                                                    | Họ tên người liên hệ                |
|  6  | `contact_email`   | VARCHAR(255) | NN                                                                                    | Email nhận vé và thông báo          |
|  7  | `contact_phone`   | VARCHAR(20)  | NN                                                                                    | Số điện thoại liên hệ               |
|  8  | `voucher_id`      | BIGINT       | NULL, FK → vouchers(id)                                                               | Voucher áp dụng (nếu có)            |
|  9  | `fare_total`      | BIGINT       | NN, CHECK (fare_total >= 0)                                                           | Tổng tiền vé (tính toán)            |
| 10  | `baggage_total`   | BIGINT       | NN, CHECK (baggage_total >= 0)                                                        | Tổng tiền hành lý (tính toán)       |
| 11  | `discount_total`  | BIGINT       | NN, CHECK (discount_total >= 0)                                                       | Tổng tiền giảm giá (tính toán)      |
| 12  | `total_amount`    | BIGINT       | NN, CHECK (total_amount >= 0)                                                         | Tổng thanh toán cuối (tính toán)    |
| 13  | `hold_expires_at` | TIMESTAMPTZ  | NN                                                                                    | Hạn giữ chỗ thanh toán              |
| 14  | `issued_at`       | TIMESTAMPTZ  | NULL                                                                                  | Thời điểm xuất vé điện tử           |
| 15  | `created_at`      | TIMESTAMPTZ  | NN, DF now()                                                                          | Thời điểm tạo đơn                   |
| 16  | `updated_at`      | TIMESTAMPTZ  | NN, DF now()                                                                          | Thời điểm cập nhật gần nhất         |

_Ràng buộc bảng:_ `CHECK (total_amount = fare_total + baggage_total - discount_total)`, `CHECK (voucher_id IS NOT NULL OR discount_total = 0)`, chỉ mục duy nhất một phần `uq_bookings_voucher_user` trên `(voucher_id, user_id) WHERE voucher_id IS NOT NULL AND status IN ('PENDING_PAYMENT','ISSUED','REFUNDED')`.

### 4.4.13. Bảng booking_journeys (Chiều bay của đơn đặt vé)

_Bảng 4.14: Cấu trúc bảng booking_journeys_

| STT | Thuộc tính           | Kiểu dữ liệu | Ràng buộc                                                                  | Diễn giải                           |
| :-: | :------------------- | :----------- | :------------------------------------------------------------------------- | :---------------------------------- |
|  1  | `id`                 | BIGINT       | PK, IDENTITY                                                               | Khóa chính tự tăng                  |
|  2  | `booking_id`         | BIGINT       | NN, FK → bookings(id)                                                      | Đơn đặt vé sở hữu                   |
|  3  | `direction`          | VARCHAR(10)  | NN, CHECK (direction IN ('OUTBOUND','RETURN'))                             | Chiều đi hoặc chiều về              |
|  4  | `status`             | VARCHAR(10)  | NN, DF 'ACTIVE', CHECK (status IN ('ACTIVE','REFUNDED'))                   | Trạng thái chiều bay                |
|  5  | `airline_code`       | VARCHAR(2)   | NN, FK → airlines(code)                                                    | Hãng khai thác chiều bay            |
|  6  | `fare_family_id`     | BIGINT       | NN, FK → fare_families(id)                                                 | Gói giá đã chọn                     |
|  7  | `fare_family_name`   | VARCHAR(50)  | NN                                                                         | Snapshot tên gói giá                |
|  8  | `cabin_class`        | VARCHAR(20)  | NN, CHECK (cabin_class IN ('ECONOMY','PREMIUM_ECONOMY','BUSINESS','FIRST')) | Snapshot hạng ghế                   |
|  9  | `carry_on_kg`        | INT          | NN                                                                         | Snapshot hành lý xách tay (kg)      |
| 10  | `checked_baggage_kg` | INT          | NN                                                                         | Snapshot hành lý ký gửi (kg)        |
| 11  | `refundable`         | BOOLEAN      | NN                                                                         | Snapshot quyền hoàn vé              |
| 12  | `refund_fee`         | BIGINT       | NN                                                                         | Snapshot phí hoàn vé                |
| 13  | `changeable`         | BOOLEAN      | NN                                                                         | Snapshot quyền đổi chuyến           |
| 14  | `change_fee`         | BIGINT       | NN                                                                         | Snapshot phí đổi chuyến             |
| 15  | `discount_amount`    | BIGINT       | NN, DF 0, CHECK (discount_amount >= 0)                                     | Tiền giảm giá phân bổ cho chiều     |

_Ràng buộc bảng:_ `UNIQUE (booking_id, direction)`.

### 4.4.14. Bảng booking_segments (Chặng bay của đơn đặt vé)

_Bảng 4.15: Cấu trúc bảng booking_segments_

| STT | Thuộc tính      | Kiểu dữ liệu | Ràng buộc                                                                | Diễn giải                           |
| :-: | :-------------- | :----------- | :----------------------------------------------------------------------- | :---------------------------------- |
|  1  | `id`            | BIGINT       | PK, IDENTITY                                                             | Khóa chính tự tăng                  |
|  2  | `journey_id`    | BIGINT       | NN, FK → booking_journeys(id)                                            | Chiều bay chứa chặng                |
|  3  | `flight_id`     | BIGINT       | NN, FK → flights(id)                                                     | Chuyến bay được đặt                 |
|  4  | `seq`           | SMALLINT     | NN, CHECK (seq IN (1, 2))                                                | Thứ tự chặng (1 hoặc 2)             |
|  5  | `status`        | VARCHAR(20)  | NN, CHECK (status IN ('ACTIVE','PENDING_CHANGE','CANCELLED','REPLACED')) | Trạng thái chặng bay                |
|  6  | `adult_price`   | BIGINT       | NN, CHECK (adult_price > 0)                                              | Snapshot giá người lớn của chặng    |
|  7  | `reschedule_id` | BIGINT       | NULL, FK → reschedules(id)                                               | Yêu cầu đổi tạo ra chặng (nếu có)   |
|  8  | `created_at`    | TIMESTAMPTZ  | NN, DF now()                                                             | Thời điểm tạo                       |

_Ràng buộc bảng:_ `CHECK (status <> 'PENDING_CHANGE' OR reschedule_id IS NOT NULL)`, chỉ mục duy nhất một phần `uq_segments_active_seq` trên `(journey_id, seq) WHERE status = 'ACTIVE'`.

### 4.4.15. Bảng passengers (Danh sách hành khách)

_Bảng 4.16: Cấu trúc bảng passengers_

| STT | Thuộc tính        | Kiểu dữ liệu | Ràng buộc                                         | Diễn giải                           |
| :-: | :---------------- | :----------- | :------------------------------------------------ | :---------------------------------- |
|  1  | `id`              | BIGINT       | PK, IDENTITY                                      | Khóa chính tự tăng                  |
|  2  | `booking_id`      | BIGINT       | NN, FK → bookings(id)                             | Đơn đặt vé chứa hành khách          |
|  3  | `type`            | VARCHAR(10)  | NN, CHECK (type IN ('ADULT','CHILD','INFANT'))    | Loại hành khách                     |
|  4  | `last_name`       | VARCHAR(50)  | NN, CHECK (last_name ~ '^[A-Z]+( [A-Z]+)*$')      | Họ (in hoa không dấu)               |
|  5  | `first_name`      | VARCHAR(50)  | NN, CHECK (first_name ~ '^[A-Z]+( [A-Z]+)*$')     | Tên đệm và tên (in hoa không dấu)   |
|  6  | `gender`          | VARCHAR(10)  | NN, CHECK (gender IN ('MALE','FEMALE'))           | Giới tính                           |
|  7  | `date_of_birth`   | DATE         | NN                                                | Ngày sinh                           |
|  8  | `nationality`     | VARCHAR(2)   | NULL, CHECK (nationality ~ '^[A-Z]{2}$')          | Quốc tịch (chặng quốc tế)           |
|  9  | `passport_number` | VARCHAR(20)  | NULL, CHECK (passport_number ~ '^[A-Z0-9]{6,20}$') | Số hộ chiếu (chặng quốc tế)        |
| 10  | `passport_expiry` | DATE         | NULL                                              | Ngày hết hạn hộ chiếu               |

### 4.4.16. Bảng tickets (Vé máy bay điện tử)

_Bảng 4.17: Cấu trúc bảng tickets_

| STT | Thuộc tính      | Kiểu dữ liệu | Ràng buộc                                         | Diễn giải                             |
| :-: | :-------------- | :----------- | :------------------------------------------------ | :------------------------------------ |
|  1  | `id`            | BIGINT       | PK, IDENTITY                                      | Khóa chính tự tăng                    |
|  2  | `segment_id`    | BIGINT       | NN, FK → booking_segments(id)                     | Chặng bay áp dụng                     |
|  3  | `passenger_id`  | BIGINT       | NN, FK → passengers(id)                           | Hành khách sở hữu vé                  |
|  4  | `fare_amount`   | BIGINT       | NN, CHECK (fare_amount >= 0)                      | Giá vé snapshot của khách trên chặng  |
|  5  | `ticket_number` | VARCHAR(13)  | NULL, UQ, CHECK (ticket_number ~ '^[0-9]{13}$')   | Số vé điện tử 13 chữ số               |
|  6  | `issued_at`     | TIMESTAMPTZ  | NULL                                              | Thời điểm phát hành vé                |

_Ràng buộc bảng:_ `UNIQUE (segment_id, passenger_id)`, `CHECK ((ticket_number IS NULL) = (issued_at IS NULL))`.

### 4.4.17. Bảng booking_baggage (Hành lý ký gửi mua thêm)

_Bảng 4.18: Cấu trúc bảng booking_baggage_

| STT | Thuộc tính          | Kiểu dữ liệu | Ràng buộc                     | Diễn giải                       |
| :-: | :------------------ | :----------- | :---------------------------- | :------------------------------ |
|  1  | `id`                | BIGINT       | PK, IDENTITY                  | Khóa chính tự tăng              |
|  2  | `journey_id`        | BIGINT       | NN, FK → booking_journeys(id) | Chiều bay mua hành lý           |
|  3  | `passenger_id`      | BIGINT       | NN, FK → passengers(id)       | Hành khách mua hành lý          |
|  4  | `baggage_option_id` | BIGINT       | NN, FK → baggage_options(id)  | Gói hành lý đã chọn             |
|  5  | `weight_kg`         | INT          | NN, CHECK (weight_kg > 0)     | Snapshot số kg hành lý          |
|  6  | `price`             | BIGINT       | NN, CHECK (price > 0)         | Snapshot đơn giá hành lý (VND)  |

_Ràng buộc bảng:_ `UNIQUE (journey_id, passenger_id)`.

### 4.4.18. Bảng reschedules (Yêu cầu đổi lịch trình chuyến bay)

_Bảng 4.19: Cấu trúc bảng reschedules_

| STT | Thuộc tính         | Kiểu dữ liệu | Ràng buộc                                                                 | Diễn giải                           |
| :-: | :----------------- | :----------- | :------------------------------------------------------------------------ | :---------------------------------- |
|  1  | `id`               | BIGINT       | PK, IDENTITY                                                              | Khóa chính tự tăng                  |
|  2  | `booking_id`       | BIGINT       | NN, FK → bookings(id)                                                     | Đơn đặt vé cần đổi                  |
|  3  | `journey_id`       | BIGINT       | NN, FK → booking_journeys(id)                                             | Chiều bay cần đổi                   |
|  4  | `status`           | VARCHAR(20)  | NN, CHECK (status IN ('PENDING_PAYMENT','COMPLETED','EXPIRED','CANCELLED')) | Trạng thái yêu cầu đổi            |
|  5  | `old_fare_total`   | BIGINT       | NN, CHECK (old_fare_total >= 0)                                           | Tổng giá vé cũ (VND)                |
|  6  | `new_fare_total`   | BIGINT       | NN, CHECK (new_fare_total >= 0)                                           | Tổng giá vé mới (VND)               |
|  7  | `change_fee_total` | BIGINT       | NN, CHECK (change_fee_total >= 0)                                         | Tổng phí đổi (VND)                  |
|  8  | `amount_due`       | BIGINT       | NN                                                                        | Tổng tiền phải trả (tính toán)      |
|  9  | `hold_expires_at`  | TIMESTAMPTZ  | NN                                                                        | Hạn thanh toán giữ chỗ mới          |
| 10  | `created_at`       | TIMESTAMPTZ  | NN, DF now()                                                              | Thời điểm tạo yêu cầu               |
| 11  | `completed_at`     | TIMESTAMPTZ  | NULL                                                                      | Thời điểm hoàn tất đổi chuyến       |

_Ràng buộc bảng:_ `CHECK (amount_due = change_fee_total + GREATEST(new_fare_total - old_fare_total, 0))`, chỉ mục duy nhất một phần `uq_reschedules_open_journey` trên `(journey_id) WHERE status = 'PENDING_PAYMENT'`.

### 4.4.19. Bảng refund_requests (Yêu cầu hoàn vé)

_Bảng 4.20: Cấu trúc bảng refund_requests_

| STT | Thuộc tính      | Kiểu dữ liệu | Ràng buộc                                                                    | Diễn giải                           |
| :-: | :-------------- | :----------- | :--------------------------------------------------------------------------- | :---------------------------------- |
|  1  | `id`            | BIGINT       | PK, IDENTITY                                                                 | Khóa chính tự tăng                  |
|  2  | `booking_id`    | BIGINT       | NN, FK → bookings(id)                                                        | Đơn đặt vé có yêu cầu hoàn          |
|  3  | `journey_id`    | BIGINT       | NULL, FK → booking_journeys(id)                                              | Chiều cần hoàn (`NULL` nếu thu lỗi) |
|  4  | `payment_id`    | BIGINT       | NULL, FK → payments(id)                                                      | Lượt thu gốc (nguồn `INVALID_PAYMENT`) |
|  5  | `source`        | VARCHAR(20)  | NN, CHECK (source IN ('CUSTOMER','FLIGHT_CANCELLED','INVALID_PAYMENT'))      | Nguồn phát sinh yêu cầu             |
|  6  | `status`        | VARCHAR(20)  | NN, CHECK (status IN ('PENDING','APPROVED','REJECTED','COMPLETED'))          | Trạng thái xử lý yêu cầu            |
|  7  | `base_amount`   | BIGINT       | NN, CHECK (base_amount >= 0)                                                 | Giá trị gốc tính hoàn (VND)         |
|  8  | `fee_amount`    | BIGINT       | NN, CHECK (fee_amount >= 0)                                                  | Phí hoàn khấu trừ (VND)             |
|  9  | `refund_amount` | BIGINT       | NN                                                                           | Số tiền thực hoàn (tính toán)       |
| 10  | `reason`        | VARCHAR(500) | NULL                                                                         | Lý do khách yêu cầu hoàn            |
| 11  | `staff_note`    | VARCHAR(500) | NULL                                                                         | Lý do từ chối / ghi chú thủ công    |
| 12  | `last_error`    | VARCHAR(500) | NULL                                                                         | Lỗi gần nhất từ cổng VNPay          |
| 13  | `requested_by`  | BIGINT       | NULL, FK → users(id)                                                         | Khách tạo yêu cầu (`NULL`: hệ thống) |
| 14  | `processed_by`  | BIGINT       | NULL, FK → users(id)                                                         | Nhân viên xử lý                     |
| 15  | `processed_at`  | TIMESTAMPTZ  | NULL                                                                         | Thời điểm duyệt hoặc từ chối        |
| 16  | `completed_at`  | TIMESTAMPTZ  | NULL                                                                         | Thời điểm hoàn tiền xong            |
| 17  | `created_at`    | TIMESTAMPTZ  | NN, DF now()                                                                 | Thời điểm tạo yêu cầu               |

_Ràng buộc bảng:_ `CHECK (refund_amount = GREATEST(base_amount - fee_amount, 0))`, `CHECK ((source = 'INVALID_PAYMENT') = (journey_id IS NULL))`, `CHECK ((source = 'INVALID_PAYMENT') = (payment_id IS NOT NULL))`, `CHECK (source = 'CUSTOMER' OR fee_amount = 0)`, `CHECK (source = 'CUSTOMER' OR status <> 'REJECTED')`, chỉ mục duy nhất một phần `uq_refund_open_journey` trên `(journey_id) WHERE status IN ('PENDING','APPROVED')`.

### 4.4.20. Bảng payments (Sổ cái giao dịch thanh toán và hoàn tiền)

_Bảng 4.21: Cấu trúc bảng payments_

| STT | Thuộc tính            | Kiểu dữ liệu | Ràng buộc                                                  | Diễn giải                           |
| :-: | :-------------------- | :----------- | :--------------------------------------------------------- | :---------------------------------- |
|  1  | `id`                  | BIGINT       | PK, IDENTITY                                               | Khóa chính tự tăng                  |
|  2  | `booking_id`          | BIGINT       | NN, FK → bookings(id)                                      | Đơn đặt vé liên quan                |
|  3  | `kind`                | VARCHAR(10)  | NN, CHECK (kind IN ('CHARGE','REFUND'))                    | Loại giao dịch (thu / hoàn)         |
|  4  | `provider`            | VARCHAR(10)  | NN, CHECK (provider IN ('VNPAY','MANUAL'))                 | Kênh thanh toán                     |
|  5  | `status`              | VARCHAR(10)  | NN, CHECK (status IN ('PENDING','SUCCESS','FAILED'))       | Trạng thái giao dịch                |
|  6  | `amount`              | BIGINT       | NN, CHECK (amount > 0)                                     | Số tiền giao dịch (VND)             |
|  7  | `reschedule_id`       | BIGINT       | NULL, FK → reschedules(id)                                 | Yêu cầu đổi chuyến (nếu thu đổi)    |
|  8  | `refund_request_id`   | BIGINT       | NULL, FK → refund_requests(id)                             | Yêu cầu hoàn (`kind = 'REFUND'`)    |
|  9  | `original_payment_id` | BIGINT       | NULL, FK → payments(id)                                    | Lượt thu gốc khi hoàn tiền          |
| 10  | `txn_ref`             | VARCHAR(40)  | NN, UQ                                                     | Mã tham chiếu giao dịch duy nhất    |
| 11  | `provider_txn_no`     | VARCHAR(30)  | NULL                                                       | Mã giao dịch phía VNPay             |
| 12  | `provider_txn_date`   | VARCHAR(14)  | NULL                                                       | Thời điểm thanh toán tại VNPay      |
| 13  | `response_code`       | VARCHAR(10)  | NULL                                                       | Mã phản hồi VNPay (`00`: thành công) |
| 14  | `raw_response`        | JSONB        | NULL                                                       | Toàn bộ dữ liệu phản hồi đối soát   |
| 15  | `expires_at`          | TIMESTAMPTZ  | NULL                                                       | Hạn liên kết thanh toán             |
| 16  | `created_at`          | TIMESTAMPTZ  | NN, DF now()                                               | Thời điểm tạo lượt giao dịch        |
| 17  | `completed_at`        | TIMESTAMPTZ  | NULL                                                       | Thời điểm hoàn tất giao dịch        |

_Ràng buộc bảng:_ `CHECK ((kind = 'REFUND') = (original_payment_id IS NOT NULL))`, `CHECK ((kind = 'REFUND') = (refund_request_id IS NOT NULL))`, `CHECK (kind = 'CHARGE' OR reschedule_id IS NULL)`, `CHECK (provider = 'VNPAY' OR kind = 'REFUND')`, `CHECK (kind = 'CHARGE' OR status <> 'PENDING')`, `CHECK ((status = 'PENDING') = (completed_at IS NULL))`.
