# Chương 1. Giới thiệu tổng quan về đề tài

## 1.1. Giới thiệu tổng quan về đề tài

### 1.1.1. Bối cảnh đề tài

Trong lĩnh vực hàng không và du lịch trực tuyến, các đại lý bán vé máy bay trực tuyến (Online Travel Agency - OTA) như Traveloka, Expedia hay Skyscanner đóng vai trò trung gian phân phối vé đa hãng, giúp khách hàng tìm kiếm, so sánh giá, đặt chỗ và thanh toán trực tuyến trên một hệ thống thống nhất.

Đề tài **Hệ thống bán vé máy bay trực tuyến (SkyLine)** là đồ án môn Nhập môn Công nghệ Phần mềm tại Trường Đại học Công nghệ Thông tin (UIT), ĐHQG-HCM, do nhóm 5 sinh viên thực hiện trong 12 tuần. Hệ thống mô phỏng một OTA đa hãng với ba nhóm tác vụ chính: khách hàng tự tra cứu, đặt vé, thanh toán và thực hiện hậu mãi; nhân viên vận hành hỗ trợ tra cứu đặt chỗ (booking) và xử lý hoàn tiền; quản trị viên quản lý danh mục, lịch bay, kho ghế, bảng giá, khuyến mại và báo cáo doanh thu.

Do điều kiện học thuật không kết nối trực tiếp tới hệ thống phân phối toàn cầu (Global Distribution System - GDS) hay chuẩn NDC (New Distribution Capability) của các hãng hàng không thật, dữ liệu lịch bay, kho ghế và gói giá dịch vụ (fare family) được quản trị viên khởi tạo và quản lý trong cơ sở dữ liệu của hệ thống.

### 1.1.2. Mục tiêu của đề tài

Hệ thống được xây dựng nhằm đạt 5 mục tiêu chính:

1. **Khách hàng tự tìm kiếm và đặt vé:** Tra cứu chuyến bay thẳng hoặc nối chuyến (tối đa 1 điểm dừng) cho hành trình một chiều hoặc khứ hồi; chọn hạng ghế, gói giá, mua thêm hành lý ký gửi, áp dụng mã giảm giá (voucher); thanh toán qua cổng VNPay và nhận vé điện tử (e-ticket) qua email.
2. **Khách hàng tự quản lý booking:** Theo dõi đặt chỗ cá nhân, tiếp tục thanh toán trong thời hạn giữ chỗ, hủy giữ chỗ, gửi yêu cầu hoàn vé hoặc đổi lịch trình chuyến bay theo quy định gói giá.
3. **Vận hành và xử lý hậu mãi:** Hỗ trợ nhân viên vận hành (`STAFF`) tra cứu toàn bộ booking, phê duyệt hoặc từ chối yêu cầu hoàn tiền, gửi lại email vé điện tử và xem danh sách hành khách theo chuyến (manifest).
4. **Quản trị hệ thống:** Hỗ trợ quản trị viên (`ADMIN`) quản lý danh mục dùng chung (sân bay, hãng bay, gói giá, bảng giá hành lý), lập lịch bay đơn lẻ hoặc hàng loạt, quản lý kho ghế, voucher, tham số nghiệp vụ động và xem báo cáo thống kê.
5. **Toàn vẹn dữ liệu dưới tải đồng thời:** Bảo đảm không bán vượt số ghế khả dụng (overbooking), không xuất trùng vé điện tử và không hoàn vượt số tiền khách hàng đã thanh toán.

### 1.1.3. Đối tượng người dùng và phân quyền

Hệ thống gồm 4 nhóm người dùng (Bảng 1.1). Mỗi tài khoản chỉ đảm nhận đúng một vai trò; tài khoản `STAFF` và `ADMIN` phục vụ vận hành, không dùng để đặt vé.

_Bảng 1.1: Danh sách các vai trò người dùng trong hệ thống_

| Vai trò            | Mã vai trò | Mô tả                                                                                    | Phương thức khởi tạo tài khoản                       |
| ------------------ | ---------- | ---------------------------------------------------------------------------------------- | ---------------------------------------------------- |
| Khách vãng lai     | —          | Người dùng chưa đăng nhập, chỉ tra cứu chuyến bay, sân bay và hãng hàng không            | Không cần tài khoản                                  |
| Khách hàng         | `CUSTOMER` | Thực hiện đặt vé, thanh toán trực tuyến, quản lý booking, hoàn vé và đổi chuyến          | Tự đăng ký trên hệ thống                             |
| Nhân viên vận hành | `STAFF`    | Tra cứu toàn bộ booking, xử lý yêu cầu hoàn tiền, gửi lại email vé và xem manifest       | Do Quản trị viên (`ADMIN`) tạo                       |
| Quản trị viên      | `ADMIN`    | Toàn quyền vận hành, quản lý danh mục, lịch bay, voucher, tài khoản, tham số và báo cáo  | Do Quản trị viên tạo (tài khoản đầu khởi tạo sẵn)    |

Ma trận phân quyền giữa các vai trò được thể hiện ở Bảng 1.2:

_Bảng 1.2: Ma trận phân quyền chức năng theo vai trò_

| Chức năng                                                                     | Chưa đăng nhập | Customer | Staff | Admin |
| ----------------------------------------------------------------------------- | :------------: | :------: | :---: | :---: |
| Tìm kiếm chuyến bay, tra cứu thông tin sân bay và hãng hàng không             |       ✓        |    ✓     |   ✓   |   ✓   |
| Đặt vé, thanh toán trực tuyến qua VNPay, hủy giữ chỗ                          |                |    ✓     |       |       |
| Xem lịch sử đặt chỗ cá nhân, gửi yêu cầu hoàn vé, đổi chuyến bay              |                |    ✓     |       |       |
| Tra cứu toàn bộ booking trong hệ thống, gửi lại email vé điện tử              |                |          |   ✓   |   ✓   |
| Xử lý và phê duyệt yêu cầu hoàn tiền của khách hàng                           |                |          |   ✓   |   ✓   |
| Xem danh sách chuyến bay và danh sách hành khách theo chuyến (manifest)       |                |          |   ✓   |   ✓   |
| Quản lý danh mục sân bay, hãng hàng không, gói giá, bảng giá hành lý          |                |          |       |   ✓   |
| Quản lý chuyến bay (tạo đơn lẻ, tạo hàng loạt, sửa, hủy, xóa)                 |                |          |       |   ✓   |
| Quản lý mã giảm giá (voucher), quản lý tài khoản, điều chỉnh tham số hệ thống |                |          |       |   ✓   |
| Xem báo cáo thống kê doanh thu và chuyến bay                                  |                |          |       |   ✓   |

### 1.1.4. Phạm vi của đề tài

#### Phạm vi thực hiện (In-Scope)

- **Tuyến bay và tiền tệ:** Áp dụng cho tuyến bay nội địa Việt Nam và quốc tế; đơn vị tiền tệ duy nhất là Việt Nam Đồng (VND).
- **Hành trình:** Hỗ trợ một chiều (one-way) và khứ hồi (round-trip); mỗi chiều bay thẳng hoặc nối chuyến tối đa 1 điểm dừng (hai chặng nối chuyến cùng một hãng khai thác).
- **Hạng ghế, gói giá và hành khách:** Quản lý kho ghế theo 4 hạng (`ECONOMY`, `PREMIUM_ECONOMY`, `BUSINESS`, `FIRST`), gói giá (`Fare Family`) quy định quyền lợi hành lý và hoàn/đổi; hỗ trợ 3 nhóm hành khách (`ADULT`, `CHILD`, `INFANT`).
- **Dịch vụ bổ trợ và khuyến mãi:** Mua thêm hành lý ký gửi theo từng chặng và áp dụng mã giảm giá (voucher) theo điều kiện đơn hàng.
- **Giữ chỗ, thanh toán và xuất vé:** Giữ chỗ tạm thời có thời hạn; thanh toán qua cổng VNPay môi trường thử nghiệm (sandbox); cấp số vé điện tử 13 chữ số và gửi email xác nhận tự động.
- **Hậu mãi và sự cố lịch bay:** Hoàn vé (khách gửi yêu cầu, nhân viên duyệt, hoàn tiền qua VNPay), đổi chuyến bay (tính phí đổi và chênh lệch giá vé); đổi giờ hoặc hủy chuyến kèm email thông báo và tự động tạo yêu cầu hoàn 100% cho các booking bị ảnh hưởng.
- **Quản trị và báo cáo:** Quản lý danh mục, lịch bay, kho ghế, voucher, tham số hệ thống động và báo cáo dòng tiền, doanh số vé, tỉ lệ lấp đầy.

#### Giới hạn hệ thống (Out-of-Scope)

_Bảng 1.3: Danh mục các hạng mục nằm ngoài phạm vi hệ thống_

| Hạng mục                                                   | Diễn giải                                                                                     |
| ---------------------------------------------------------- | --------------------------------------------------------------------------------------------- |
| Kết nối GDS/NDC thật và cổng đối tác hãng bay (B2B Portal) | Dữ liệu lịch bay, kho ghế và gói giá do Quản trị viên SkyLine khởi tạo trực tiếp              |
| Chọn chỗ ngồi, suất ăn, bảo hiểm du lịch                   | Chỉ chọn hạng ghế và gói giá, không chọn vị trí ghế cụ thể hay dịch vụ bổ sung khác           |
| Hành trình đa chặng (multi-city)                           | Không hỗ trợ hơn 1 điểm dừng hoặc nối chuyến khác hãng                                        |
| Đặt vé không cần tài khoản và đăng nhập mạng xã hội (SSO)  | Khách hàng đăng ký/đăng nhập bằng email và mật khẩu nội bộ để đặt vé                          |
| Định giá động, đa tiền tệ, tích lũy điểm thưởng            | Áp dụng bảng giá cố định theo chuyến/gói giá bằng đơn vị VND                                  |
| Hoàn/đổi lẻ từng hành khách hoặc đổi tên sau khi xuất vé   | Hoàn/đổi áp dụng cho toàn bộ hành khách trong một chiều bay; không sửa thông tin sau xuất vé  |
| Thông báo SMS, Push Notification và check-in trực tuyến    | Chỉ gửi thông báo qua email; nghiệp vụ dừng ở bước phát hành vé điện tử (e-ticket)            |

### 1.1.5. Tiêu chí thành công và nghiệm thu

- **Khả năng triển khai:** Hệ thống đóng gói và khởi chạy trọn bộ đồng bộ cùng cơ sở dữ liệu, dịch vụ email thử nghiệm và cổng thanh toán VNPay sandbox.
- **Đúng đắn nghiệp vụ:** Thực thi đạt toàn bộ 11 kịch bản nghiệm thu cốt lõi (tìm kiếm, giữ chỗ, thanh toán VNPay, hủy/hết hạn giữ chỗ, hoàn vé, đổi chuyến, xử lý sự cố chuyến bay và báo cáo thống kê).
- **Kiểm soát đồng thời:** Chứng minh hệ thống xử lý chính xác khi nhiều người dùng đặt vé đồng thời trên cùng một chuyến bay, không bán vượt số ghế khả dụng.
- **Bao phủ kiểm thử:** Toàn bộ yêu cầu nghiệp vụ và quy định ở Chương 2 được cài đặt và xác minh bằng các bộ kiểm thử tự động.

---

## 1.2. Mô tả quy trình thực hiện các công việc chính của đề tài

### 1.2.1. Mô hình và phương pháp phát triển

Nhóm áp dụng mô hình **phát triển lặp tăng dần (Iterative & Incremental)** kết hợp **phát triển hướng kiểm thử (Test-Driven Development - TDD)** và **tích hợp liên tục (Continuous Integration - CI)**:

- **Phát triển lặp tăng dần:** Khối lượng công việc được chia thành các mốc phát triển (Milestones) và các gói công việc theo từng lát cắt tính năng (từ cơ sở dữ liệu, xử lý nghiệp vụ đến giao diện người dùng), giúp kiểm chứng sớm từng phần.
- **Phát triển hướng kiểm thử (TDD):** Viết kịch bản kiểm thử trước khi cài đặt nghiệp vụ, chạy kiểm thử xác nhận lỗi ban đầu, cài đặt mã nguồn cho đến khi đạt toàn bộ ca kiểm thử.
- **Tích hợp liên tục (CI):** Tự động biên dịch và chạy toàn bộ bộ kiểm thử mỗi khi mã nguồn có thay đổi mới trên kho lưu trữ.

### 1.2.2. Các mốc phát triển chính (Milestones)

Lộ trình thực hiện đồ án trong 12 tuần được chia thành 6 mốc phát triển chính (Bảng 1.4):

_Bảng 1.4: Lộ trình các mốc phát triển chính của đề tài trong 12 tuần_

| Mốc | Tên mốc                                    | Gói công việc | Kết quả kiểm chứng đạt được                                                                           | Thời gian   |
| :-: | ------------------------------------------ | :-----------: | ----------------------------------------------------------------------------------------------------- | ----------- |
| M0  | Nền móng và Tài khoản                      |    G1 – G2    | Khởi tạo khung ứng dụng, cơ sở dữ liệu; hoàn thiện đăng ký, đăng nhập, phân quyền và gửi email        | Tuần 1      |
| M1  | Danh mục và Tìm kiếm chuyến bay            |      G3       | Quản lý danh mục, lịch bay, kho ghế; cài đặt tìm kiếm chuyến bay thẳng và nối chuyến                  | Tuần 2 – 3  |
| M2  | Đặt vé và Thanh toán                       |    G4 – G5    | Voucher, báo giá, giữ chỗ chống bán vượt ghế; thanh toán VNPay sandbox, xuất vé điện tử và gửi email  | Tuần 4 – 5  |
| M3  | Hậu mãi và Vận hành nhân viên              |      G6       | Quy trình hoàn vé, đổi chuyến, xử lý sự cố chuyến bay, manifest và các màn hình nhân viên (`STAFF`)   | Tuần 6 – 7  |
| M4  | Quản trị, Báo cáo và Tích hợp hệ thống     |      G7       | Báo cáo doanh thu, tỉ lệ lấp đầy; bộ màn hình quản trị (`ADMIN`); tích hợp và đóng gói toàn hệ thống  | Tuần 8 – 9  |
| M5  | Kiểm thử nghiệm thu, báo cáo và bảo vệ     |      G8       | Chạy kiểm thử toàn hệ thống theo 11 kịch bản nghiệm thu, sửa lỗi, hoàn thiện báo cáo và chuẩn bị demo | Tuần 10 – 12 |

### 1.2.3. Danh sách các gói công việc chính

Từ các mốc phát triển trên, toàn bộ công việc được gom thành 8 gói công việc chính (Bảng 1.5), với mức ưu tiên **P0** (bắt buộc cho luồng nghiệp vụ cốt lõi) và **P1** (mở rộng, hậu mãi và quản trị nâng cao):

_Bảng 1.5: Danh sách các gói công việc triển khai hệ thống_

| Mã  | Gói công việc                        | Nghiệp vụ phụ trách                                                                           | Kết quả kiểm chứng chính                                                                | Ưu tiên |
| :-: | ------------------------------------ | --------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- | :-----: |
| G1  | Nền móng hệ thống                    | Thiết lập khung máy chủ ứng dụng, giao diện web, cơ sở dữ liệu, bảo mật phiên và quy trình CI | Hệ thống khởi động ổn định; chuyển hướng đúng khi truy cập màn hình yêu cầu đăng nhập   |   P0    |
| G2  | Tài khoản, tham số và email          | Đăng ký, đăng nhập, đặt lại mật khẩu, hồ sơ cá nhân; quản lý tài khoản, tham số động và email | Tạo/khóa tài khoản hoạt động đúng quyền; email giao dịch gửi thành công                 | P0 / P1 |
| G3  | Danh mục, lịch bay và tìm kiếm       | Quản lý sân bay, hãng bay, gói giá, hành lý; tạo chuyến đơn lẻ/hàng loạt; tìm chuyến bay      | Tìm đúng chuyến thẳng và nối chuyến một chiều/khứ hồi; chặn xóa danh mục đang tham chiếu |   P0    |
| G4  | Voucher, báo giá và giữ chỗ          | Quản lý voucher; nhập hành khách, chọn hành lý, báo giá trực tiếp và giữ chỗ có thời hạn      | Tính đúng tổng tiền và chiết khấu; không bán vượt ghế dưới tải đồng thời; tự hủy quá hạn | P0 / P1 |
| G5  | Thanh toán VNPay và xuất vé điện tử  | Tạo giao dịch VNPay, xử lý kết quả thanh toán, cấp số vé 13 chữ số, quản lý booking cá nhân   | Thanh toán thành công trên VNPay sandbox, xuất vé điện tử không trùng và gửi email vé   |   P0    |
| G6  | Hậu mãi, sự cố chuyến bay và Staff   | Hoàn vé, đổi lịch trình, đổi giờ/hủy chuyến, xem manifest; các màn hình vận hành cho Staff    | Duyệt/từ chối/hoàn thủ công đúng quy định; đổi chuyến và hủy chuyến tự tạo yêu cầu hoàn |   P1    |
| G7  | Báo cáo và giao diện Quản trị Admin  | Báo cáo dòng tiền, doanh số vé, tỉ lệ lấp đầy; 10 màn hình quản trị cho Admin                 | Số liệu báo cáo khớp giao dịch thực tế; Admin cấu hình lịch bay và tham số động         | P0 / P1 |
| G8  | Tích hợp, kiểm thử nghiệm thu và báo cáo | Đóng gói triển khai, chạy 11 kịch bản nghiệm thu, kiểm tra hiệu năng và hoàn thiện báo cáo    | Toàn hệ thống chạy đồng bộ; vượt qua 11 kịch bản nghiệm thu và hoàn thiện tài liệu      |   P0    |

### 1.2.4. Sơ đồ phụ thuộc giữa các gói công việc

Quan hệ phụ thuộc giữa 8 gói công việc được trình bày trong Hình 1.1:

```mermaid
flowchart TB
    G1["G1. Nền móng hệ thống"] --> G2["G2. Tài khoản, tham số, email"]
    G2 --> G3["G3. Danh mục, lịch bay, tìm kiếm"]
    G3 --> G4["G4. Voucher, báo giá, giữ chỗ"]
    G4 --> G5["G5. Thanh toán VNPay, xuất vé"]
    G5 --> G6["G6. Hậu mãi, sự cố, UI Staff"]
    G2 --> G7["G7. Báo cáo, UI Admin"]
    G6 --> G7
    G6 --> G8["G8. Tích hợp, nghiệm thu, báo cáo"]
    G7 --> G8
```

_Hình 1.1: Sơ đồ quan hệ phụ thuộc giữa các gói công việc triển khai hệ thống_

**Đường găng (Critical Path):** $G1 \rightarrow G2 \rightarrow G3 \rightarrow G4 \rightarrow G5 \rightarrow G6 \rightarrow G7 \rightarrow G8$. Phần quản trị danh mục và khung báo cáo ở `G7` có thể phát triển song song ngay sau `G2` để giảm áp lực tiến độ ở giai đoạn cuối.

### 1.2.5. Phân công công việc trong nhóm

Mỗi thành viên chịu trách nhiệm xuyên suốt (cơ sở dữ liệu, nghiệp vụ phía máy chủ và giao diện người dùng) cho phân hệ được giao (Bảng 1.6):

_Bảng 1.6: Bảng phân công trách nhiệm các thành viên trong nhóm_

| STT | Thành viên phụ trách    | Vai trò & phân hệ đảm nhiệm                                                                          | Gói công việc chính |
| :-: | ----------------------- | ---------------------------------------------------------------------------------------------------- | :-----------------: |
|  1  | Nguyễn Hùng Cường       | Trưởng nhóm — Kiến trúc tổng thể, CSDL, tích hợp hệ thống và phân hệ đặt vé, báo giá, giữ chỗ        |   G1, G4, G8        |
|  2  | Hồ Minh Đạt             | Phân hệ thanh toán VNPay, xuất vé điện tử và hậu mãi (hoàn vé, đổi lịch trình chuyến bay)            |   G5, G6            |
|  3  | Phạm Duy Hoàng          | Phân hệ lập lịch chuyến bay, kho ghế, tìm kiếm chuyến bay, xử lý sự cố lịch bay và manifest          |   G3, G6            |
|  4  | Đặng Nguyễn Hoàng Thạch | Nền tảng bảo mật phiên/phân quyền, tham số hệ thống động, quản lý tài khoản và dịch vụ thông báo email |   G1, G2, G7        |
|  5  | Huỳnh Quang Minh Quân   | Phân hệ danh mục (sân bay, hãng bay, gói giá, hành lý), khuyến mại voucher và báo cáo thống kê       |   G3, G4, G7        |

### 1.2.6. Quy trình kiểm thử và đảm bảo chất lượng

Chất lượng hệ thống được kiểm soát qua 4 lớp kiểm thử chính:

1. **Kiểm thử đơn vị và tích hợp:** Kiểm thử từng hàm tính giá, kiểm tra quy định nghiệp vụ và luồng xử lý API trên cơ sở dữ liệu thực với dữ liệu kiểm thử cô lập.
2. **Kiểm thử tải đồng thời:** Giả lập nhiều yêu cầu đặt vé đồng thời trên chuyến bay có số ghế giới hạn để xác nhận hệ thống không bán vượt ghế khả dụng.
3. **Kiểm thử đầu cuối (End-to-End):** Tự động hóa kiểm thử theo các hành trình người dùng hoàn chỉnh trên giao diện web (đăng ký, tìm kiếm, đặt vé, thanh toán, hoàn/đổi vé và thao tác của Staff/Admin).
4. **Kiểm soát kiến trúc và lược đồ dữ liệu:** Kiểm tra tự động ranh giới phụ thuộc giữa các phân hệ nghiệp vụ và quản lý phiên bản thay đổi cơ sở dữ liệu nhất quán giữa các môi trường.
