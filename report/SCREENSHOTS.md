# Quy trình tự động chụp và quản lý ảnh chụp màn hình (cho AI agent)

Agent **tự khởi chạy ứng dụng và tự chụp ảnh màn hình** bằng `playwright-cli` (đọc trước `.claude/skills/playwright-cli/SKILL.md`), kiểm tra trực quan từng ảnh và **chèn trực tiếp vào báo cáo Chương 5** (`report/05-thiet-ke-giao-dien.md`), không cần để người dùng chụp thủ công.

---

## 1. Tài khoản demo (profile `dev`, seed `V105`)

| Vai trò | Email | Mật khẩu | Trang mặc định sau đăng nhập |
| --- | --- | --- | --- |
| Khách hàng (`CUSTOMER`) | `customer@demo.local` | `Demo@1234` | `/bookings` |
| Nhân viên (`STAFF`) | `staff@demo.local` | `Demo@1234` | `/staff/bookings` |
| Quản trị viên (`ADMIN`) | `admin@demo.local` | `Demo@1234` | `/admin/flights` |

---

## 2. Khởi chạy hệ thống (đúng phạm vi báo cáo)

**Chỉ khởi chạy 4 dịch vụ thuộc phạm vi báo cáo (`postgres`, `mailpit`, `backend`, `frontend`) — KHÔNG khởi chạy dịch vụ `agent`:**

```powershell
# Đảm bảo Docker Desktop đang chạy và file .env đã tồn tại
docker compose up -d --build postgres mailpit backend frontend
docker compose ps
```

- Chờ đến khi `postgres`, `backend` (`http://localhost:8080/actuator/health`) và `frontend` (`http://localhost:3000/`) đều `healthy`.
- Nếu seed `V106` đã cũ hơn ~58 ngày (không còn chuyến bay trong vài ngày tới), làm mới dữ liệu bằng `docker compose down -v; docker compose up -d --build postgres mailpit backend frontend`.
- Khi cần dữ liệu `ISSUED` cho `C-09`, `C-10`, `C-11`, `S-03`/`S-04` và `A-10`: tạo booking qua `C-07` rồi hoàn tất thanh toán ở môi trường dev (có thể gọi callback Return URL đã ký bằng `VNPAY_HASH_SECRET` trong `.env` tương tự `frontend/e2e/aftersales.spec.ts` để không bị phụ thuộc trang cổng thanh toán ngoài; tuyệt đối không vượt CAPTCHA nếu mở trang ngoài).
- Khi cần token đặt lại mật khẩu cho `C-06`: gửi yêu cầu ở `C-05`, sau đó đọc email mới nhất từ Mailpit API `http://localhost:8025/api/v1/messages` để lấy đường dẫn `/reset-password?token=...`.

---

## 3. Quy chuẩn chụp ảnh bằng `playwright-cli`

1. **Dùng phiên riêng theo vai trò** để đăng nhập một lần cho mỗi vai trò, tránh đăng nhập lại nhiều lần:
   - `-s=guest` (chưa đăng nhập), `-s=customer`, `-s=staff`, `-s=admin`.
2. **Kích thước khung hình và giao diện thống nhất:**
   - Desktop chuẩn báo cáo: `playwright-cli -s=<session> resize 1440 900`.
   - Giao diện sáng (dễ in trên nền giấy trắng A4): `playwright-cli -s=<session> set-color-scheme light` (nếu trang đang ở dark mode thì xóa key `skyline-theme` trong `localStorage` hoặc đặt `light` và tải lại).
3. **Ẩn mục "Trợ lý đặt vé" khỏi thanh điều hướng trước khi chụp khu vực Khách hàng / Công khai:**
   - Theo quy tắc phạm vi của `report/AGENTS.md`, báo cáo tuyệt đối không nhắc hoặc hiển thị phần Trợ lý đặt vé AI. Trên `SiteHeader` của `customer`, mục `a[href="/assistant"]` không thuộc báo cáo — chạy lệnh sau ngay trước khi chụp mỗi màn hình `C-xx` (chỉ ẩn tạm trên DOM trình duyệt, **không sửa mã nguồn**):
   ```powershell
   playwright-cli -s=customer eval "document.querySelectorAll('a[href=\"/assistant\"]').forEach(el => el.remove())"
   ```
4. **URL có dấu `&` trên Windows PowerShell:** luôn dùng `--%` trước `goto` (xem `.claude/skills/playwright-cli/SKILL.md`):
   ```powershell
   playwright-cli --% -s=guest goto "http://localhost:3000/flights?from=HAN&to=SGN&date=2026-12-30&adults=1&children=0&infants=0&cabin=ECONOMY"
   ```
5. **Chụp và lưu trực tiếp vào `report/images/`:**
   ```powershell
   playwright-cli -s=customer screenshot --filename="report/images/ch5-c08-booking-cua-toi.png"
   ```
   - Với màn hình dài cần chụp trọn nội dung, có thể dùng `playwright-cli -s=<session> run-code "async page => await page.screenshot({ path: 'report/images/<file>.png', fullPage: true })"` (giới hạn hợp lý để ảnh không quá mảnh khi chèn vào trang A4).
6. **Kiểm tra trực quan và chèn vào báo cáo:**
   - Mở ảnh vừa chụp bằng công cụ đọc file ảnh để xác nhận: giao diện đã tải xong (không còn skeleton/loading), không có lỗi đỏ, có dữ liệu minh họa rõ ràng và **không có chữ "Trợ lý đặt vé"**.
   - Chèn trực tiếp vào `report/05-thiet-ke-giao-dien.md` theo đúng cú pháp Markdown (kèm đánh số hình liên tục):
     ```markdown
     ![Hình 5.2: Màn hình C-01 Trang chủ / Tìm chuyến](images/ch5-c01-trang-chu.png)
     ```
   - Đánh dấu `x` vào cột **Đã chụp** ở bảng bên dưới.
   - Đóng tất cả phiên trình duyệt sau khi xong: `playwright-cli close-all`.

> Chỉ đặt placeholder `[👉 CHÚ Ý: Người dùng chèn ảnh chụp màn hình ... tại đây]` làm phương án dự phòng khi không thể khởi chạy Docker/ứng dụng hoặc gặp trở ngại ngoài môi trường cục bộ.

---

## 4. Danh sách ảnh chụp màn hình Chương 5

| STT | File ảnh | Chương / Mục | Màn hình (route) | Tài khoản | Dữ liệu / trạng thái cần chuẩn bị | Đã chụp |
| :-: | --- | --- | --- | --- | --- | :-: |
| 1 | `ch5-c01-trang-chu.png` | 5.3 | C-01 Trang chủ / Tìm chuyến (`/`) | Chưa đăng nhập | Ô tìm kiếm đã nhập tuyến mẫu (VD `HAN` → `SGN`) | x |
| 2 | `ch5-c02-ket-qua-tim-kiem.png` | 5.3 | C-02 Kết quả tìm kiếm (`/flights?from=HAN&to=SGN&...`) | Chưa đăng nhập | Có danh sách chuyến bay thẳng/nối chuyến và bộ lọc | x |
| 3 | `ch5-c03-dang-nhap.png` | 5.3 | C-03 Đăng nhập (`/login`) | Chưa đăng nhập | Form đăng nhập trống | x |
| 4 | `ch5-c04-dang-ky.png` | 5.3 | C-04 Đăng ký (`/register`) | Chưa đăng nhập | Form đăng ký tài khoản khách hàng | x |
| 5 | `ch5-c05-quen-mat-khau.png` | 5.3 | C-05 Quên mật khẩu (`/forgot-password`) | Chưa đăng nhập | Form nhập email khôi phục | x |
| 6 | `ch5-c06-dat-lai-mat-khau.png` | 5.3 | C-06 Đặt lại mật khẩu (`/reset-password?token=...`) | Chưa đăng nhập | Token hợp lệ lấy từ Mailpit sau khi gửi ở C-05 | x |
| 7 | `ch5-c07-dat-ve.png` | 5.3 | C-07 Đặt vé (`/checkout`) | `customer@demo.local` | Chọn xong chuyến ở C-02, đã điền hành khách, hành lý, voucher và hiện bảng giá | x |
| 8 | `ch5-c08-booking-cua-toi.png` | 5.3 | C-08 Booking của tôi (`/bookings`) | `customer@demo.local` | Có ít nhất 1–2 booking (`PENDING_PAYMENT` / `ISSUED`) | x |
| 9 | `ch5-c09-chi-tiet-booking.png` | 5.3 | C-09 Chi tiết booking (`/bookings/[code]`) | `customer@demo.local` | Booking `ISSUED` có số vé 13 chữ số và nút Hoàn/Đổi (hoặc thêm ảnh `PENDING_PAYMENT` có đếm ngược) | x |
| 10 | `ch5-c10-hoan-ve.png` | 5.3 | C-10 Hoàn vé (`/bookings/[code]/refund/OUTBOUND`) | `customer@demo.local` | Booking `ISSUED` đủ điều kiện hoàn, hiện báo giá tiền hoàn và ô nhập lý do | x |
| 11 | `ch5-c11-doi-chuyen.png` | 5.3 | C-11 Đổi chuyến (`/bookings/[code]/reschedule/OUTBOUND`) | `customer@demo.local` | Booking `ISSUED` đủ điều kiện đổi, đã chọn ngày mới và hiện hành trình thay thế + chênh lệch | x |
| 12 | `ch5-c12-tai-khoan.png` | 5.3 | C-12 Tài khoản (`/account`) | `customer@demo.local` | Hồ sơ cá nhân và form đổi mật khẩu | x |
| 13 | `ch5-s01-tra-cuu-booking.png` | 5.3 | S-01 Tra cứu booking (`/staff/bookings`) | `staff@demo.local` | Bảng kết quả có danh sách booking và ô lọc | x |
| 14 | `ch5-s02-chi-tiet-booking.png` | 5.3 | S-02 Chi tiết booking (`/staff/bookings/[code]`) | `staff@demo.local` | Mở một booking `ISSUED`, thấy tài khoản đặt và nút gửi lại email vé | x |
| 15 | `ch5-s03-yeu-cau-hoan.png` | 5.3 | S-03 Yêu cầu hoàn (`/staff/refunds`) | `staff@demo.local` | Hàng đợi có ít nhất 1 yêu cầu hoàn (tạo từ C-10) | x |
| 16 | `ch5-s04-chi-tiet-yeu-cau-hoan.png` | 5.3 | S-04 Chi tiết yêu cầu hoàn (`/staff/refunds/[id]`) | `staff@demo.local` | Mở yêu cầu hoàn `PENDING`, hiện thông tin khoản hoàn và nút Duyệt/Từ chối | x |
| 17 | `ch5-s05-danh-sach-chuyen.png` | 5.3 | S-05 Danh sách chuyến (`/staff/flights`) | `staff@demo.local` | Bảng chuyến bay có tổng ghế và ghế còn | x |
| 18 | `ch5-s06-hanh-khach-theo-chuyen.png` | 5.3 | S-06 Hành khách theo chuyến (`/staff/flights/[id]/passengers`) | `staff@demo.local` | Mở chuyến đã có booking `ISSUED` để hiện bảng manifest | x |
| 19 | `ch5-a01-san-bay.png` | 5.3 | A-01 Sân bay (`/admin/airports`) | `admin@demo.local` | Danh sách sân bay và nút/form thêm | x |
| 20 | `ch5-a02-hang-bay.png` | 5.3 | A-02 Hãng bay (`/admin/airlines`) | `admin@demo.local` | Danh sách hãng bay và tiền tố vé | x |
| 21 | `ch5-a03-chi-tiet-hang.png` | 5.3 | A-03 Chi tiết hãng (`/admin/airlines/VN`) | `admin@demo.local` | Chi tiết Vietnam Airlines với tab Gói giá và Bảng giá hành lý | x |
| 22 | `ch5-a04-chuyen-bay.png` | 5.3 | A-04 Chuyến bay (`/admin/flights`) | `admin@demo.local` | Danh sách chuyến bay khu quản trị và nút Tạo chuyến | x |
| 23 | `ch5-a05-tao-chuyen.png` | 5.3 | A-05 Tạo chuyến (`/admin/flights/new`) | `admin@demo.local` | Đã chọn hãng để hiện bảng nhập giá gói và kho ghế | x |
| 24 | `ch5-a06-chi-tiet-chuyen.png` | 5.3 | A-06 Chi tiết chuyến (`/admin/flights/[id]`) | `admin@demo.local` | Thông tin chuyến, kho ghế, giá bán và nút Sửa/Hủy/Xem manifest | x |
| 25 | `ch5-a07-voucher.png` | 5.3 | A-07 Voucher (`/admin/vouchers`) | `admin@demo.local` | Danh sách voucher (`WELCOME10`...) kèm số lượt đã dùng | x |
| 26 | `ch5-a08-tai-khoan-nguoi-dung.png` | 5.3 | A-08 Tài khoản người dùng (`/admin/users`) | `admin@demo.local` | Danh sách tài khoản theo vai trò và thao tác khóa/tạo | x |
| 27 | `ch5-a09-tham-so-he-thong.png` | 5.3 | A-09 Tham số hệ thống (`/admin/settings`) | `admin@demo.local` | Đủ 8 tham số kèm khoảng hợp lệ | x |
| 28 | `ch5-a10-bao-cao.png` | 5.3 | A-10 Báo cáo (`/admin/reports`) | `admin@demo.local` | Tab Dòng tiền (hoặc Doanh số / Lấp đầy) có số liệu từ booking đã xuất vé | x |
