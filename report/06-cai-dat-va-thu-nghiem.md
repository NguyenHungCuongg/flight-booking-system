# Chương 6. Cài đặt và thử nghiệm

Chương này tóm tắt môi trường cài đặt, đánh giá mức độ hoàn thành của từng chức năng so với các yêu cầu đã xác định ở Chương 2, đồng thời trình bày kết quả kiểm thử tự động và đo hiệu năng thực tế của hệ thống SkyLine.

---

## 6.1. Môi trường và công cụ cài đặt

Toàn bộ hệ thống được đóng gói thành 4 dịch vụ container độc lập (cơ sở dữ liệu, máy chủ thư điện tử thử nghiệm, máy chủ ứng dụng backend và máy chủ giao diện frontend) khởi chạy đồng bộ bằng Docker Compose. Các công cụ và phiên bản sử dụng thực tế được tổng hợp trong Bảng 6.1.

_Bảng 6.1: Môi trường và công cụ cài đặt hệ thống SkyLine_

| STT | Hạng mục | Công nghệ / Phiên bản | Vai trò trong hệ thống |
| :-: | --- | --- | --- |
| 1 | Backend | Java 21, Spring Boot 4, Spring Modulith, Spring Security | Cài đặt 10 module nghiệp vụ, REST API, phiên đăng nhập và tác vụ định kỳ |
| 2 | Frontend | Node.js 24, Next.js 16 (App Router), React, TypeScript, Tailwind CSS | Xây dựng 28 màn hình chức năng cho 4 nhóm người dùng và chuyển tiếp `/api/*` |
| 3 | Cơ sở dữ liệu | PostgreSQL 18, Flyway | Lưu trữ 20 bảng dữ liệu, ràng buộc toàn vẹn, khóa dòng và quản lý phiên bản lược đồ |
| 4 | Dịch vụ bên ngoài | VNPay Sandbox 2.1.0, Mailpit (SMTP) | Giả lập cổng thanh toán/hoàn tiền trực tuyến (HMAC-SHA512) và hứng email kiểm thử |
| 5 | Triển khai & CI | Docker Compose, GitHub Actions | Khởi chạy đồng bộ toàn hệ thống có kiểm tra sẵn sàng (`healthcheck`) và tự động kiểm thử |
| 6 | Kiểm thử tự động | JUnit 5, Testcontainers, Playwright, ESLint | Kiểm thử đơn vị, tích hợp, đồng thời, ranh giới kiến trúc và kiểm thử giao diện đầu cuối |

---

## 6.2. Đánh giá mức độ hoàn thành chức năng

Bảng 6.2 tổng hợp mức độ hoàn thành thực tế của 13 yêu cầu nghiệp vụ (`YCNV-01` đến `YCNV-13`) và các nhóm yêu cầu hệ thống, chất lượng đã đề ra ở Chương 1 và Chương 2.

_Bảng 6.2: Bảng đánh giá mức độ hoàn thành các chức năng của hệ thống_

| STT | Chức năng | Mức độ hoàn thành (%) | Ghi chú |
| :-: | --- | :-: | --- |
| 1 | Tiếp nhận đăng ký tài khoản khách hàng (`YCNV-01`) | 100% | Hoàn thiện giao diện `C-04` (Đăng ký), kiểm tra trùng email không phân biệt hoa thường, băm mật khẩu BCrypt và đăng nhập tự động |
| 2 | Đăng nhập, quản lý hồ sơ, đặt lại mật khẩu và phân quyền (`C-03`, `C-05`, `C-06`, `C-12`, `A-08`) | 100% | Phiên máy chủ `HttpOnly`/`SameSite=Lax`, chống CSRF, token đặt lại mật khẩu 30 phút qua Mailpit, khóa tài khoản có hiệu lực tức thời |
| 3 | Tiếp nhận và quản lý danh mục sân bay (`YCNV-02`, `A-01`) | 100% | Kiểm tra mã IATA, ISO 3166-1 alpha-2, múi giờ IANA; chặn xóa sân bay đã tham chiếu, chuyển sang ngừng kích hoạt |
| 4 | Tiếp nhận hãng bay, gói giá và bảng giá hành lý (`YCNV-03`, `A-02`, `A-03`) | 100% | Quản lý đầy đủ hãng bay, gói giá theo hạng ghế và bảng giá hành lý ký gửi mua thêm; bảo toàn dữ liệu đã tham chiếu |
| 5 | Lập lịch chuyến bay đơn lẻ, hàng loạt và quản lý kho ghế (`YCNV-04`, `A-04`, `A-05`, `A-06`) | 100% | Hỗ trợ tạo hàng loạt tối đa 180 ngày (bỏ qua ngày trùng), sửa chuyến có gửi email khi đổi giờ; dữ liệu lịch bay mô phỏng do Admin nhập |
| 6 | Tiếp nhận và quản lý mã giảm giá (`YCNV-05`, `A-07`) | 100% | Hỗ trợ giảm theo `%` (có trần giảm tối đa) và số tiền cố định; trừ/hoàn lượt dùng nguyên tử; giới hạn 1 lượt/tài khoản |
| 7 | Tra cứu chuyến bay thẳng và nối chuyến (`YCNV-06`, `C-01`, `C-02`) | 100% | Hỗ trợ một chiều và khứ hồi 2 bước, nối chuyến tối đa 1 điểm dừng cùng hãng, lọc và sắp xếp trực tiếp phía trình duyệt |
| 8 | Tiếp nhận đặt vé, báo giá trực tiếp và giữ chỗ (`YCNV-07`, `C-07`) | 100% | Báo giá tự động theo dữ liệu nhập, kiểm tra tuổi và hộ chiếu chặng quốc tế, snapshot giá và quy định gói giá, trừ ghế nguyên tử |
| 9 | Thanh toán VNPay và xuất vé điện tử (`YCNV-08`, `C-09`) | 100% | Tích hợp VNPay Sandbox 2.1.0 (ký HMAC-SHA512, xử lý IPN và Return URL một lần), cấp số vé 13 chữ số, gửi email vé; môi trường cục bộ hoàn tất qua Return URL (IPN cần URL công khai) |
| 10 | Tiếp nhận và xử lý yêu cầu hoàn vé (`YCNV-09`, `C-10`, `S-03`, `S-04`) | 100% | Hỗ trợ báo giá hoàn, hàng đợi nhân viên, duyệt/từ chối/thử lại/xác nhận hoàn thủ công và hoàn tự động khi thanh toán không hợp lệ; VNPay Refund API chạy ở môi trường sandbox (và giả lập trong kiểm thử tự động) |
| 11 | Đổi lịch trình chuyến bay (`YCNV-10`, `C-11`) | 100% | Tìm chuyến thay thế cùng hãng/gói giá, tính phí đổi và chênh lệch, giữ chỗ tạm thời, cấp số vé mới và trả ghế chặng cũ sau thanh toán |
| 12 | Lập báo cáo dòng tiền, doanh số vé và tỉ lệ lấp đầy (`YCNV-11`, `A-10`) | 100% | Tổng hợp theo giờ Việt Nam, nhóm theo ngày/tháng/năm hoặc hãng/tuyến, lọc tỉ lệ lấp đầy theo hãng |
| 13 | Tra cứu booking cho khách hàng và nhân viên (`YCNV-12`, `C-08`, `C-09`, `S-01`, `S-02`) | 100% | Phân quyền chặt quyền sở hữu booking của khách; nhân viên tìm theo mã/email/SĐT, xem tài khoản đặt và gửi lại email vé |
| 14 | Hủy chuyến bay và xem manifest (`YCNV-13`, `A-06`, `S-05`, `S-06`) | 100% | Xác nhận 2 bước, xử lý đồng bộ toàn bộ 4 hệ quả hủy chuyến (hủy đơn chờ, hủy đổi chờ, tự tạo yêu cầu hoàn 100% phí 0, gửi email) và xuất danh sách hành khách |
| 15 | Thay đổi quy định qua 8 tham số hệ thống (`BM14`, `A-09`) | 100% | Cập nhật động không cần khởi động lại ứng dụng, kiểm tra khoảng `[min, max]` và ràng buộc chéo nối chuyến, chỉ áp dụng cho giao dịch mới |
| 16 | Kiểm soát đồng thời và tự hủy giữ chỗ quá hạn | 100% | Trừ ghế bằng câu lệnh nguyên tử, áp dụng thứ tự khóa chống deadlock, tự thử lại khi tranh chấp và tác vụ định kỳ mỗi 60 giây giải phóng đơn quá hạn |
| 17 | Thông báo email giao dịch bất đồng bộ | 100% | Gửi đủ 6 nhóm email (vé điện tử, hoàn vé, từ chối hoàn, đổi chuyến, đổi giờ/hủy chuyến, đặt lại mật khẩu) sau khi giao dịch commit; kiểm chứng trên Mailpit |
| 18 | Đóng gói triển khai đồng bộ và tích hợp liên tục (CI) | 100% | Chạy trọn bộ 4 container qua một lệnh Docker Compose; GitHub Actions tự động chạy toàn bộ kiểm thử backend, kiểm tra mã nguồn và biên dịch frontend |

---

## 6.3. Kết quả thử nghiệm và đo hiệu năng

### 6.3.1. Kiểm thử tự động phía máy chủ

Toàn bộ bộ kiểm thử backend được thực thi bằng lệnh Maven `verify` trên cơ sở dữ liệu PostgreSQL 18 thật (khởi chạy tự động qua Testcontainers), bao gồm kiểm thử đơn vị, kiểm thử tích hợp API, kiểm thử cơ sở dữ liệu Flyway migration, kiểm thử ranh giới kiến trúc module (`ModularityTest`) và kiểm thử tải đồng thời. Kết quả thực thi thực tế đạt **297/297 ca kiểm thử (100%)** trên **69 lớp kiểm thử**, không có ca thất bại hay bỏ qua (Bảng 6.3).

_Bảng 6.3: Kết quả thực thi bộ kiểm thử tự động phía máy chủ theo phân hệ_

| STT | Phân hệ / Module | Số lớp kiểm thử | Số ca kiểm thử | Kết quả | Nội dung kiểm chứng trọng tâm |
| :-: | --- | :-: | :-: | :-: | --- |
| 1 | Kiến trúc (`ModularityTest`) | 1 | 1 | 1/1 đạt | Ranh giới đóng gói giữa 10 module, không có phụ thuộc vòng |
| 2 | `common` | 7 | 36 | 36/36 đạt | Migration lược đồ, tham số hệ thống, phân quyền URL, chuẩn lỗi RFC 9457, thử lại khi deadlock |
| 3 | `identity` | 5 | 26 | 26/26 đạt | Đăng ký, đăng nhập, hồ sơ, đặt lại mật khẩu, quản trị khóa/mở khóa tài khoản |
| 4 | `catalog` | 5 | 30 | 30/30 đạt | Quản lý sân bay, hãng bay, gói giá, bảng giá hành lý và chặn xóa dữ liệu đang tham chiếu |
| 5 | `flight` | 11 | 50 | 50/50 đạt | Tạo chuyến đơn/hàng loạt, tìm chuyến thẳng và nối chuyến, kho ghế nguyên tử, sửa/hủy chuyến và manifest |
| 6 | `promotion` | 5 | 25 | 25/25 đạt | Quy tắc áp dụng voucher, giữ và trả lượt dùng nguyên tử |
| 7 | `booking` | 13 | 54 | 54/54 đạt | Báo giá, kiểm tra tuổi/hộ chiếu, vòng đời giữ chỗ, hết hạn và **kiểm thử 20 luồng giữ chỗ đồng thời không âm ghế** |
| 8 | `payment` | 4 | 17 | 17/17 đạt | Ký HMAC-SHA512, xử lý IPN/Return URL một lần, hoàn tiền phân bổ nhiều lượt thu |
| 9 | `aftersales` | 9 | 37 | 37/37 đạt | Báo giá hoàn/đổi, xử lý hoàn của Staff, **kiểm thử hoàn tiền đồng thời**, đổi chuyến và tự tạo yêu cầu hoàn khi hủy chuyến |
| 10 | `report` | 3 | 13 | 13/13 đạt | Tính chính xác báo cáo dòng tiền, doanh số vé và tỉ lệ lấp đầy theo giờ Việt Nam |
| 11 | `notification` | 6 | 8 | 8/8 đạt | Gửi email bất đồng bộ sau commit cho vé điện tử, hậu mãi, sự cố chuyến bay và đặt lại mật khẩu |
| | **Tổng cộng** | **69** | **297** | **297/297 đạt** | **0 thất bại, 0 lỗi, 0 bỏ qua (thời gian chạy ~2 phút)** |

### 6.3.2. Kiểm thử giao diện và quy trình tích hợp liên tục

- **Kiểm tra tĩnh và biên dịch frontend:** Chạy `eslint` đạt **0 lỗi, 0 cảnh báo**; biên dịch TypeScript và đóng gói sản xuất Next.js (`npm run build`) thành công trong quy trình CI GitHub Actions.
- **Kiểm thử đơn vị logic phía giao diện:** Chạy tự động bằng Playwright trên 5 tập kiểm thử logic thuần (lọc/sắp xếp hành trình và kiểm tra thứ tự chiều về, chuẩn hóa họ tên không dấu và tạo yêu cầu đặt vé, xử lý tham số tìm kiếm URL, phân trang/lọc nhân viên và kiểm tra khoảng tham số quản trị), kết quả đạt **34/34 ca (100%)**.
- **Kiểm thử đầu cuối (End-to-End) trên trình duyệt thật:** Hệ thống có bộ kịch bản Playwright chạy trên trình duyệt Chromium đối với toàn bộ stack Docker (`postgres`, `mailpit`, `backend`, `frontend`), kiểm chứng trực tiếp các hành trình cốt lõi: đăng ký và quản lý tài khoản, tìm kiếm chuyến bay khứ hồi và nối chuyến, đặt vé quốc tế có kiểm tra hộ chiếu, giữ chỗ và chuyển hướng VNPay, hoàn vé và đổi lịch trình, hủy chuyến bay, xử lý hàng đợi nhân viên, quản trị danh mục/lịch bay/tham số, kiểm tra số liệu báo cáo và ma trận phân quyền.
  - *Lưu ý môi trường thử nghiệm:* Các kịch bản thanh toán tự động sử dụng Return URL đã ký bằng khóa bí mật VNPay sandbox; khi chạy toàn bộ kịch bản nghiệp vụ cần khởi tạo dữ liệu mẫu mới (vì lịch bay mẫu chỉ sinh cho 60 ngày kể từ lúc khởi tạo cơ sở dữ liệu).

### 6.3.3. Kết quả đo hiệu năng đáp ứng

Thử nghiệm đo thời gian phản hồi được thực hiện trực tiếp trên hệ thống đang chạy trong Docker Compose với bộ dữ liệu mẫu (khoảng 30 sân bay, 1.200 chuyến bay), mỗi API chạy 5 lượt khởi động (warm-up) và đo liên tiếp **40 lượt** (`n = 40`). Kết quả ở Bảng 6.4 cho thấy toàn bộ thời gian đáp ứng phân vị 95 (`p95`) đều thấp hơn rất nhiều so với yêu cầu hiệu quả đặt ra ở mục 2.1.2.

_Bảng 6.4: Kết quả đo thời gian đáp ứng thực tế của các API chính (n = 40 lượt)_

| STT | Tác vụ đo | Trung vị (`p50`) | Phân vị 95 (`p95`) | Lớn nhất (`max`) | Ngưỡng yêu cầu (`p95`) | Đánh giá |
| :-: | --- | :-: | :-: | :-: | :-: | :-: |
| 1 | Tìm chuyến bay thẳng (`HAN → SGN`) | 15,5 ms | 25,5 ms | 31,6 ms | < 1.000 ms | Đạt |
| 2 | Tìm chuyến nối chuyến (`HAN → PQC`) | 14,0 ms | 17,6 ms | 21,0 ms | < 1.000 ms | Đạt |
| 3 | Gợi ý sân bay theo từ khóa | 7,2 ms | 10,3 ms | 98,7 ms | < 500 ms | Đạt |
| 4 | Đọc danh sách tham số công khai | 6,0 ms | 8,2 ms | 11,5 ms | < 500 ms | Đạt |
