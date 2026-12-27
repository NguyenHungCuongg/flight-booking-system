# Chương 3. Thiết kế hệ thống

Chương này trình bày kiến trúc của hệ thống SkyLine theo ba bước thiết kế kiến trúc của môn học: phân rã hệ thống thành các thành phần, bố trí các thành phần và thiết lập quan hệ giữa các thành phần. Hệ thống dùng **kiến trúc 3 lớp** (Presentation, Business, Data) theo mô hình **Client – Server**. Lớp Business là một ứng dụng Spring Boot tổ chức theo kiểu **modular monolith**: một ứng dụng duy nhất, chia thành các module có ranh giới rõ ràng.

---

## 3.1. Kiến trúc hệ thống

### 3.1.1. Các bước thiết kế kiến trúc hệ thống

1. **Phân rã hệ thống.** Hệ thống được chia thành bốn nhóm thành phần theo chức năng:
   - Giao diện người dùng: hiển thị dữ liệu và nhận thao tác của khách hàng, nhân viên và quản trị viên.
   - Xử lý nghiệp vụ: kiểm tra quy định, tính giá, giữ chỗ, thanh toán, hoàn vé, đổi chuyến, báo cáo, xác thực và phân quyền.
   - Lưu trữ dữ liệu.
   - Dịch vụ bên ngoài: cổng thanh toán và máy chủ thư điện tử.

2. **Bố trí các thành phần.** Các nhóm trên được bố trí vào ba lớp và nhóm dịch vụ bên ngoài:
   - **Lớp Presentation:** trình duyệt web của người dùng và máy chủ giao diện Next.js (chạy trên Node.js).
   - **Lớp Business:** máy chủ ứng dụng Spring Boot (Java 21).
   - **Lớp Data:** hệ quản trị cơ sở dữ liệu PostgreSQL 18.
   - **Dịch vụ bên ngoài:** VNPay Sandbox (môi trường thử nghiệm của cổng thanh toán VNPay) và máy chủ SMTP (Simple Mail Transfer Protocol, giao thức gửi thư điện tử; môi trường phát triển dùng Mailpit).
   - Khi triển khai, PostgreSQL, Mailpit, Spring Boot và Next.js chạy thành bốn container Docker do Docker Compose khởi động theo thứ tự sẵn sàng (`healthcheck`).

3. **Thiết lập quan hệ giữa các thành phần.**
   - Trình duyệt và Next.js giao tiếp qua HTTP/HTTPS: Next.js trả về HTML, mã JavaScript của React và tài nguyên tĩnh.
   - Trình duyệt và Next.js gọi Spring Boot qua REST API (Representational State Transfer, trao đổi dữ liệu JSON). Mọi request có tiền tố `/api/*` đi tới Next.js rồi được chuyển tiếp (`rewrite`) sang Spring Boot; các request thay đổi dữ liệu kèm cookie phiên đăng nhập và CSRF token.
   - Spring Boot kết nối PostgreSQL qua JDBC (Java Database Connectivity), dùng pool kết nối HikariCP.
   - Spring Boot và VNPay: tham số thanh toán được ký bằng HMAC-SHA512. VNPay báo kết quả thanh toán qua IPN (gọi thẳng máy chủ backend) và Return URL (chuyển trình duyệt của khách về hệ thống); khi hoàn tiền, Spring Boot gọi Refund API của VNPay.
   - Spring Boot gửi email qua giao thức SMTP.

---

### 3.1.2. Lựa chọn mô hình kiến trúc

#### 1. Kiến trúc 3 lớp theo mô hình Client – Server

- **Lớp Presentation:** hiển thị dữ liệu và nhận thao tác người dùng; không tính giá và không quyết định trạng thái booking, chỉ lọc và sắp xếp lại kết quả tìm kiếm đã nhận từ server.
- **Lớp Business:** thực hiện 13 yêu cầu nghiệp vụ `YCNV-01` đến `YCNV-13` của Chương 2, xác thực người dùng, phân quyền, giữ chỗ, tính giá và điều phối giao dịch.
- **Lớp Data:** lưu dữ liệu, bảo đảm toàn vẹn bằng các ràng buộc (khóa chính, khóa ngoại, `UNIQUE`, `CHECK`, `NOT NULL`) và thực hiện giao dịch theo tính chất ACID (Atomicity, Consistency, Isolation, Durability).

Theo mô hình Client – Server, phía client gồm trình duyệt và máy chủ giao diện Next.js (dùng App Router với Server Components dựng HTML phía máy chủ và Client Components cho tương tác như đếm ngược giữ chỗ ở `C-09 Chi tiết booking` hay lọc/sắp xếp ở `C-02 Kết quả tìm kiếm`), phía server là Spring Boot xử lý nghiệp vụ và truy xuất dữ liệu.

#### 2. Modular monolith ở lớp Business

- Toàn bộ backend chạy trong một tiến trình duy nhất; các module gọi nhau trong bộ nhớ và dùng chung giao dịch cơ sở dữ liệu, tránh độ phức tạp của giao dịch phân tán.
- Backend gồm 10 module: `common`, `identity`, `catalog`, `flight`, `promotion`, `booking`, `payment`, `aftersales`, `report`, `notification`. Thư viện Spring Modulith kiểm soát ranh giới: module ngoài chỉ gọi các lớp ở gói gốc (public API); các gói `web` (controller, DTO), `domain` (entity, service) và `infra` (repository, client dịch vụ ngoài) là nội bộ. Kiểm thử kiến trúc tự động chặn phụ thuộc vòng giữa các module.
- Mỗi bảng chỉ do một module ghi; liên kết chéo giữa các module đi qua ID (vẫn giữ khóa ngoại trong cơ sở dữ liệu), còn các tác động xuyên module (xuất vé sau thanh toán, gửi email...) đi qua sự kiện nội bộ.

---

### 3.1.3. Sơ đồ kiến trúc hệ thống

```mermaid
flowchart TB
    subgraph Presentation ["Lớp Presentation"]
        Browser["Trình duyệt web<br/>Chrome, Edge, Firefox, Safari"]
        NextJS["Máy chủ giao diện Next.js 16 (Node.js 24)<br/>Dựng giao diện, chuyển tiếp /api/*"]
    end

    subgraph Business ["Lớp Business: Spring Boot 4 / Java 21"]
        Security["Spring Security và Spring Web MVC<br/>Phiên đăng nhập, CSRF, phân quyền, REST controller"]

        subgraph Modulith ["Các module (Spring Modulith)"]
            M_Common["common<br/>Tham số hệ thống, mã lỗi, bảo mật"]
            M_Identity["identity<br/>Tài khoản, đăng nhập, phân quyền"]
            M_Catalog["catalog<br/>Sân bay, hãng bay, gói giá, hành lý"]
            M_Flight["flight<br/>Chuyến bay, kho ghế, tìm chuyến"]
            M_Promo["promotion<br/>Voucher"]
            M_Booking["booking<br/>Báo giá, giữ chỗ, xuất vé"]
            M_Payment["payment<br/>Thanh toán VNPay, lượt thu và hoàn"]
            M_Aftersales["aftersales<br/>Hoàn vé, đổi chuyến"]
            M_Report["report<br/>Báo cáo"]
            M_Notify["notification<br/>Email"]
        end

        Jobs["Tác vụ định kỳ<br/>BookingExpiryJob, RescheduleExpiryJob"]
    end

    subgraph Data ["Lớp Data"]
        Postgres[("PostgreSQL 18")]
    end

    subgraph External ["Dịch vụ bên ngoài"]
        VNPay["VNPay Sandbox<br/>Trang thanh toán, IPN, Refund API"]
        SMTP["Máy chủ SMTP<br/>Mailpit khi phát triển"]
    end

    Browser <-->|"HTTP/HTTPS: HTML, JavaScript, cookie"| NextJS
    Browser -.->|"Chuyển sang trang thanh toán"| VNPay
    VNPay -.->|"Chuyển trình duyệt về Return URL"| NextJS
    NextJS <-->|"REST /api/*: JSON, cookie phiên, CSRF token"| Security

    Security --> Modulith
    Jobs --> M_Booking
    Jobs --> M_Aftersales

    VNPay -->|"IPN: kết quả thanh toán"| M_Payment
    M_Payment -->|"Refund API"| VNPay
    M_Notify -->|"SMTP"| SMTP

    Modulith -->|"JDBC qua HikariCP: đọc và ghi dữ liệu"| Postgres
```

_Hình 3.1: Sơ đồ kiến trúc 3 lớp của hệ thống SkyLine_

---

### 3.1.4. Nguyên tắc tương tác giữa các thành phần

1. **Không gọi vượt lớp:** Lớp Presentation chỉ gọi lớp Business qua REST API; chỉ lớp Business truy cập lớp Data. Trình duyệt và Next.js không kết nối trực tiếp PostgreSQL.
2. **Một origin cho trình duyệt:** Trình duyệt làm việc với Next.js (cổng `3000`); Next.js chuyển tiếp `/api/*` sang Spring Boot (cổng `8080`, cấu hình qua biến `BACKEND_URL`). Nhờ cùng origin, hệ thống không cần mở CORS và trình duyệt tự gửi cookie phiên trong mọi request `/api/*`.
3. **Phiên đăng nhập và chống CSRF:** Đăng nhập ở `C-03` (Đăng nhập) tạo phiên phía server với cookie `JSESSIONID` (`HttpOnly`, `SameSite=Lax`, bật `Secure` khi chạy HTTPS), hết hạn sau 30 phút không hoạt động; tài khoản bị khóa (`LOCKED`) bị hủy phiên ngay ở request kế tiếp. Chống CSRF dùng cookie `XSRF-TOKEN` gửi lại trong header `X-XSRF-TOKEN` ở mọi request ghi.
4. **Sự kiện nội bộ giữa các module:**
   - **Listener đồng bộ (`@EventListener`):** Chạy cùng transaction (ví dụ `PaymentSucceeded` để xuất vé, `FlightCancelled` để xử lý booking và hoàn vé khi hủy chuyến); nếu bước sau lỗi, toàn bộ transaction được rollback.
   - **Listener bất đồng bộ (`@ApplicationModuleListener`):** Chạy sau khi commit cho toàn bộ email của module `notification`, bảo đảm lỗi gửi thư không ảnh hưởng giao dịch chính.
5. **Kiểm soát đồng thời:** Giữ ghế dùng câu `UPDATE` nguyên tử (`WHERE available_seats >= :seats`) sau khi khóa chia sẻ chuyến bay (`SELECT ... FOR SHARE`) để chặn xung đột với thao tác hủy chuyến (`SELECT ... FOR UPDATE`). Mọi giao dịch khóa theo thứ tự cố định `flights` → `payments` → `bookings` → `refund_requests`/`reschedules` → `flight_cabins` → `vouchers` để tránh deadlock.

---

## 3.2. Mô tả các thành phần trong hệ thống

_Bảng 3.1: Mô tả các thành phần trong hệ thống SkyLine_

| STT | Thành phần                        | Diễn giải                                                                                                                                                                     |
| :-: | --------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
|  1  | Trình duyệt web                   | Lớp Presentation (Chrome, Edge, Firefox, Safari). Hiển thị giao diện, giữ cookie phiên `JSESSIONID` và `XSRF-TOKEN`, gửi HTTP request tới Next.js.                           |
|  2  | Máy chủ giao diện Next.js         | Lớp Presentation: Next.js 16 (React, TypeScript, Tailwind CSS) trên Node.js 24. Dựng giao diện cho các vai trò và chuyển tiếp `/api/*` sang Spring Boot.                      |
|  3  | Máy chủ ứng dụng Spring Boot      | Thành phần chính của lớp Business (Spring Boot 4, Java 21), chứa 10 module nghiệp vụ và quản lý kết nối PostgreSQL qua HikariCP.                                              |
|  4  | Spring Security và Spring Web MVC | Xác thực phiên, kiểm tra CSRF, phân quyền theo URL (`ADMIN` kế thừa `STAFF`), định tuyến REST controller và chuẩn hóa lỗi theo RFC 9457 qua `GlobalExceptionHandler`.        |
|  5  | Module `identity`                 | Quản lý tài khoản (`users`), đăng ký (`YCNV-01`), đăng nhập, đặt lại mật khẩu (token 30 phút ở `password_reset_tokens`), khóa/mở khóa tài khoản; băm mật khẩu bằng BCrypt.   |
|  6  | Module `catalog`                  | Quản lý danh mục dùng chung: sân bay (`YCNV-02`), hãng bay, gói giá và bảng giá hành lý mua thêm (`YCNV-03`).                                                                |
|  7  | Module `flight`                   | Lập lịch bay đơn lẻ/lặp lại (`YCNV-04`), kho ghế, tìm chuyến thẳng và nối chuyến (`YCNV-06`), đổi giờ/hủy chuyến (`YCNV-13`) và danh sách hành khách theo chuyến.            |
|  8  | Module `promotion`                | Quản lý voucher (`YCNV-05`): điều kiện áp dụng, thời hạn, giới hạn lượt và quy định mỗi tài khoản dùng một voucher tối đa một lần.                                           |
|  9  | Module `booking`                  | Báo giá, giữ chỗ có thời hạn (`YCNV-07`), sinh mã đặt chỗ, hủy giữ chỗ, cấp số vé 13 chữ số (`YCNV-08`) và tra cứu booking (`YCNV-12`).                                      |
| 10  | Module `payment`                  | Tích hợp VNPay: tạo URL thanh toán ký HMAC-SHA512, xử lý IPN/Return URL (mỗi lượt thu chỉ xử lý một lần), gọi Refund API và lưu sổ cái thu/hoàn trong `payments`.            |
| 11  | Module `aftersales`               | Xử lý hoàn vé (`YCNV-09`) và đổi lịch trình (`YCNV-10`); tự động tạo yêu cầu hoàn khi hủy chuyến (`YCNV-13`) hoặc thanh toán không hợp lệ.                                    |
| 12  | Module `report`                   | Truy vấn chỉ đọc qua `JdbcClient` lập báo cáo dòng tiền, doanh số vé và tỉ lệ lấp đầy chuyến bay (`YCNV-11`).                                                                |
| 13  | Module `notification`             | Nhận sự kiện nội bộ và gửi email bất đồng bộ qua SMTP theo mẫu Thymeleaf (vé điện tử, hoàn vé, đổi chuyến, đổi giờ/hủy chuyến, đặt lại mật khẩu).                            |
| 14  | Module `common`                   | Module mở dùng chung: đọc/ghi tham số hệ thống (`system_settings`), định nghĩa mã lỗi và cấu hình bảo mật chung.                                                              |
| 15  | Tác vụ định kỳ                    | Chạy mỗi 60 giây: `BookingExpiryJob` và `RescheduleExpiryJob` hủy các booking hoặc yêu cầu đổi quá hạn thanh toán, trả ghế và lượt voucher.                                  |
| 16  | PostgreSQL 18                     | Lớp Data: lưu trữ toàn bộ dữ liệu, ràng buộc toàn vẹn, khóa dòng và giao dịch ACID; quản lý phiên bản lược đồ bằng Flyway.                                                    |
| 17  | VNPay Sandbox                     | Dịch vụ bên ngoài: trang thanh toán thử nghiệm, phản hồi IPN/Return URL và Refund API.                                                                                        |
| 18  | Máy chủ SMTP (Mailpit)            | Dịch vụ bên ngoài nhận thư từ `notification`; khi phát triển, Mailpit hứng thư tại cổng 1025 và hiển thị qua web cổng 8025.                                                  |
