# Bảng phân công công việc

Nhóm 14 (lớp `SE104.R11`) gồm 5 thành viên:

1. **Nguyễn Hùng Cường** — MSSV: `23520201` *(Trưởng nhóm)*
2. **Hồ Minh Đạt** — MSSV: `23520246`
3. **Phạm Duy Hoàng** — MSSV: `23520537`
4. **Đặng Nguyễn Hoàng Thạch** — MSSV: `23521411`
5. **Huỳnh Quang Minh Quân** — MSSV: `23521253`

## 1. Bảng xác nhận tham gia và mức độ đóng góp

_Bảng PCCV.1: Bảng phân công công việc và mức độ đóng góp của Nhóm 14_

| Công việc | 23520201 | 23520246 | 23520537 | 23521411 | 23521253 |
| --- | :-: | :-: | :-: | :-: | :-: |
| Bài tập Xác định yêu cầu | x | x | x | x | x |
| Bài tập Phân tích qui định | x | x | x | x | x |
| 1. Giới thiệu tổng quan về đề tài, mô tả qui trình thực hiện các công việc chính của đề tài | x | x | x | x | x |
| 2. Xác định và mô hình hóa yêu cầu phần mềm | x | x | x | x | x |
| 3. Thiết kế hệ thống | x | x | x | x | |
| 4. Thiết kế dữ liệu | x | x | x | | x |
| 5. Thiết kế giao diện | x | x | x | x | x |
| 6. Cài đặt | x | x | x | x | x |
| 7. Kiểm thử | x | x | x | x | x |
| **Mức độ đóng góp cho kết quả của đồ án (%)** | **28** | **21** | **19** | **17** | **15** |

*Thời gian thực hiện: 12 tuần. Tổng mức độ đóng góp: 100%.*

## 2. Chi tiết phân công kỹ thuật và màn hình phụ trách

_Bảng PCCV.2: Chi tiết vai trò, phân hệ kỹ thuật và màn hình phụ trách từng thành viên_

| STT | Thành viên (MSSV) | Vai trò chính | Phân hệ backend & kỹ thuật đảm nhiệm | Màn hình phụ trách | Đóng góp |
| :-: | --- | --- | --- | --- | :-: |
| 1 | Nguyễn Hùng Cường (`23520201`) | Trưởng nhóm — Tech Lead & Core Booking Engine | Thiết kế kiến trúc modular monolith, chuẩn hóa lược đồ CSDL & Flyway, quy ước khóa chống deadlock, review PR, kiểm soát `ModularityTest`, Docker Compose/CI và tích hợp tổng. Module `booking` (báo giá trực tiếp, kiểm tra tuổi/hộ chiếu, snapshot giá, trừ ghế nguyên tử, kiểm thử 20 luồng đồng thời, vòng đời booking và `BookingExpiryJob`). | `C-07` (Đặt vé), `C-08` (Booking của tôi), `C-09` (Chi tiết booking) | 28% |
| 2 | Hồ Minh Đạt (`23520246`) | Thanh toán & Hậu mãi | Module `payment` (VNPay Sandbox, ký HMAC-SHA512, xử lý IPN/Return URL một lần, Refund API) và `aftersales` (hoàn vé, phân bổ hoàn nhiều lượt thu, hoàn thủ công, đổi chuyến, `RescheduleExpiryJob`, tự tạo yêu cầu hoàn `INVALID_PAYMENT`/`FLIGHT_CANCELLED`), kiểm thử hoàn tiền đồng thời. | `C-10` (Hoàn vé), `C-11` (Đổi chuyến), `S-03` (Yêu cầu hoàn), `S-04` (Chi tiết yêu cầu hoàn) | 21% |
| 3 | Phạm Duy Hoàng (`23520537`) | Lịch bay, Kho ghế & Tìm kiếm | Module `flight` (tạo chuyến đơn lẻ/hàng loạt 180 ngày, kho ghế `SeatInventory`, đổi giờ/hủy chuyến `YCNV-13`, danh sách hành khách manifest, thuật toán tìm chuyến thẳng và nối chuyến 1 điểm dừng đạt `p95 < 1s`). | `C-01` (Trang chủ), `C-02` (Kết quả tìm kiếm), `S-05`–`S-06`, `A-04`–`A-06` | 19% |
| 4 | Đặng Nguyễn Hoàng Thạch (`23521411`) | Xác thực, Bảo mật & Thông báo | Module `common` (bảo mật phiên/CSRF, phân quyền URL, `GlobalExceptionHandler`, `system_settings`), `identity` (đăng ký/đăng nhập, đặt lại mật khẩu 30 phút, khóa tài khoản) và `notification` (6 nhóm email bất đồng bộ sau commit qua SMTP/Mailpit). | `C-03`–`C-06`, `C-12`, `S-01`–`S-02`, `A-08`, `A-09` | 17% |
| 5 | Huỳnh Quang Minh Quân (`23521253`) | Danh mục, Voucher & Báo cáo | Module `catalog` (sân bay, hãng bay, gói giá, hành lý, chặn xóa dữ liệu đang tham chiếu), `promotion` (voucher `PERCENT`/`FIXED`, trừ/hoàn lượt nguyên tử), `report` (dòng tiền, doanh số vé, tỉ lệ lấp đầy theo giờ Việt Nam) và dữ liệu mẫu. | `A-01`–`A-03`, `A-07`, `A-10`, các trang chính sách | 15% |
