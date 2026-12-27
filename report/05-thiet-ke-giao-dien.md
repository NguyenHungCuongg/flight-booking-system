# Chương 5. Thiết kế giao diện

Chương này trình bày thiết kế giao diện người dùng của hệ thống SkyLine cho cả bốn nhóm đối tượng sử dụng (khách vãng lai, khách hàng `CUSTOMER`, nhân viên vận hành `STAFF` và quản trị viên `ADMIN`), gồm sơ đồ liên kết giữa các màn hình, danh sách tổng hợp 28 màn hình chức năng và đặc tả chi tiết đối tượng, biến cố xử lý của từng màn hình.

Giao diện được xây dựng theo thiết kế thích ứng (Responsive Web Design) với thanh điều hướng dùng chung theo từng phân khu vai trò, hỗ trợ chuyển đổi chế độ sáng/tối và hiển thị thông báo lỗi tiếng Việt theo từng trường dữ liệu. Các màn hình sử dụng mã định danh nhất quán: `C-01` đến `C-12` (công khai và khách hàng), `S-01` đến `S-06` (nhân viên vận hành) và `A-01` đến `A-10` (quản trị viên).

---

## 5.1. Sơ đồ liên kết các màn hình

Hình 5.1 mô tả luồng điều hướng giữa 28 màn hình trong hệ thống và cổng thanh toán ngoài VNPay. Màn hình `C-12` (Tài khoản) sử dụng chung cho mọi vai trò đã đăng nhập. Sau khi đăng nhập tại `C-03` (Đăng nhập), hệ thống tự động chuyển về trang mặc định theo vai trò (`C-08` Booking của tôi cho `CUSTOMER`, `S-01` Tra cứu booking cho `STAFF`, `A-04` Chuyến bay cho `ADMIN`) hoặc quay lại trang trước đó nếu có tham số điều hướng.

```mermaid
flowchart TB
    subgraph PUB["Phân khu Công khai"]
        C01["C-01 Trang chủ / Tìm chuyến"] --> C02["C-02 Kết quả tìm kiếm"]
        C03["C-03 Đăng nhập"]
        C04["C-04 Đăng ký"]
        C05["C-05 Quên mật khẩu"] -.->|"link email"| C06["C-06 Đặt lại mật khẩu"]
        C03 --> C04
        C03 --> C05
        C06 --> C03
    end

    subgraph CUS["Phân khu Khách hàng (CUSTOMER)"]
        C07["C-07 Đặt vé"]
        C08["C-08 Booking của tôi"]
        C09["C-09 Chi tiết booking"]
        C10["C-10 Hoàn vé"]
        C11["C-11 Đổi chuyến"]
        C12["C-12 Tài khoản"]
    end

    subgraph STF["Phân khu Nhân viên (STAFF / ADMIN)"]
        S01["S-01 Tra cứu booking"] --> S02["S-02 Chi tiết booking"]
        S03["S-03 Yêu cầu hoàn"] --> S04["S-04 Chi tiết yêu cầu hoàn"]
        S05["S-05 Danh sách chuyến"] --> S06["S-06 Hành khách theo chuyến"]
        S02 --> S04
        S04 --> S02
    end

    subgraph ADM["Phân khu Quản trị viên (ADMIN)"]
        A01["A-01 Sân bay"]
        A02["A-02 Hãng bay"] --> A03["A-03 Chi tiết hãng"]
        A04["A-04 Chuyến bay"] --> A05["A-05 Tạo chuyến"]
        A04 --> A06["A-06 Chi tiết chuyến"]
        A07["A-07 Voucher"]
        A08["A-08 Tài khoản người dùng"]
        A09["A-09 Tham số hệ thống"]
        A10["A-10 Báo cáo"]
    end

    VNP["Cổng thanh toán VNPay"]

    C02 -->|"chọn gói giá"| C07
    C02 -.->|"chưa đăng nhập"| C03
    C07 -->|"giữ chỗ"| C09
    C08 --> C09
    C09 --> C10
    C09 --> C11
    C09 -->|"thanh toán"| VNP
    C11 -->|"thanh toán đổi chuyến"| VNP
    VNP -->|"Return URL"| C09
    A06 --> S06
```

_Hình 5.1: Sơ đồ liên kết các màn hình của hệ thống SkyLine_

---

## 5.2. Danh sách các màn hình

Toàn bộ 28 màn hình chức năng của hệ thống được tổng hợp trong Bảng 5.1:

_Bảng 5.1: Danh sách các màn hình của hệ thống SkyLine_

| STT | Màn hình | Loại màn hình | Chức năng |
| :-: | --- | --- | --- |
| 1 | `C-01` — Trang chủ / Tìm chuyến | Màn hình chính | Giới thiệu dịch vụ và nhập điều kiện tìm chuyến bay (`YCNV-06`) |
| 2 | `C-02` — Kết quả tìm kiếm | Màn hình tra cứu | Hiển thị hành trình, lọc/sắp xếp và chọn gói giá cho 1 hoặc 2 chiều (`YCNV-06`) |
| 3 | `C-03` — Đăng nhập | Màn hình nhập liệu | Xác thực tài khoản bằng email và mật khẩu |
| 4 | `C-04` — Đăng ký | Màn hình nhập liệu | Tạo tài khoản khách hàng mới và đăng nhập tự động (`YCNV-01`) |
| 5 | `C-05` — Quên mật khẩu | Màn hình nhập liệu | Gửi yêu cầu nhận liên kết đặt lại mật khẩu qua email |
| 6 | `C-06` — Đặt lại mật khẩu | Màn hình nhập liệu | Đặt mật khẩu mới bằng token hợp lệ từ email |
| 7 | `C-07` — Đặt vé | Màn hình xử lý nghiệp vụ | Nhập hành khách, liên hệ, hành lý, voucher, xem báo giá và giữ chỗ (`YCNV-07`) |
| 8 | `C-08` — Booking của tôi | Màn hình tra cứu | Xem danh sách đặt chỗ cá nhân và lọc theo trạng thái (`YCNV-12`) |
| 9 | `C-09` — Chi tiết booking | Màn hình chi tiết | Xem hành trình, vé điện tử, thanh toán VNPay, hủy giữ chỗ, vào hoàn/đổi (`YCNV-08`, `YCNV-12`) |
| 10 | `C-10` — Hoàn vé | Màn hình xử lý nghiệp vụ | Xem báo giá tiền hoàn và gửi yêu cầu hoàn một chiều bay (`YCNV-09`) |
| 11 | `C-11` — Đổi chuyến | Màn hình xử lý nghiệp vụ | Tìm chuyến thay thế, xem báo giá chênh lệch và xác nhận đổi chuyến (`YCNV-10`) |
| 12 | `C-12` — Tài khoản | Màn hình nhập liệu | Cập nhật họ tên, số điện thoại cá nhân và đổi mật khẩu |
| 13 | `S-01` — Tra cứu booking | Màn hình tra cứu | Nhân viên tìm kiếm toàn bộ booking theo mã, email, điện thoại và trạng thái (`YCNV-12`) |
| 14 | `S-02` — Chi tiết booking (Staff) | Màn hình chi tiết | Xem đầy đủ booking, tài khoản đặt và gửi lại email vé điện tử (`YCNV-08`, `YCNV-12`) |
| 15 | `S-03` — Yêu cầu hoàn | Màn hình tra cứu | Xem hàng đợi yêu cầu hoàn vé theo thứ tự cũ nhất trước và lọc trạng thái/nguồn (`YCNV-09`) |
| 16 | `S-04` — Chi tiết yêu cầu hoàn | Màn hình xử lý nghiệp vụ | Nhân viên duyệt, từ chối, thử lại hoàn VNPay hoặc xác nhận hoàn thủ công (`YCNV-09`) |
| 17 | `S-05` — Danh sách chuyến | Màn hình tra cứu | Tra cứu chuyến bay, số ghế còn theo hạng và mở danh sách hành khách |
| 18 | `S-06` — Hành khách theo chuyến | Màn hình chi tiết | Hiển thị danh sách hành khách có vé hiệu lực trên chuyến bay (manifest) |
| 19 | `A-01` — Sân bay | Màn hình quản trị danh mục | Xem, thêm, sửa, ngừng kích hoạt hoặc xóa danh mục sân bay (`YCNV-02`) |
| 20 | `A-02` — Hãng bay | Màn hình quản trị danh mục | Xem, thêm, sửa, ngừng kích hoạt hoặc xóa danh mục hãng hàng không (`YCNV-03`) |
| 21 | `A-03` — Chi tiết hãng | Màn hình quản trị danh mục | Quản lý gói giá dịch vụ và bảng giá hành lý ký gửi của một hãng (`YCNV-03`) |
| 22 | `A-04` — Chuyến bay | Màn hình tra cứu | Quản trị viên lọc danh sách lịch bay, xem kho ghế và chuyển sang tạo/xem chi tiết |
| 23 | `A-05` — Tạo chuyến | Màn hình nhập liệu | Lập lịch chuyến bay đơn lẻ hoặc định kỳ hàng loạt kèm kho ghế và bảng giá (`YCNV-04`) |
| 24 | `A-06` — Chi tiết chuyến | Màn hình xử lý nghiệp vụ | Xem thông tin chuyến, sửa lịch/giá/ghế, hủy chuyến hoặc xóa chuyến (`YCNV-13`) |
| 25 | `A-07` — Voucher | Màn hình quản trị danh mục | Quản lý danh sách mã giảm giá, điều kiện áp dụng và số lượt đã dùng (`YCNV-05`) |
| 26 | `A-08` — Tài khoản người dùng | Màn hình quản trị danh mục | Tra cứu người dùng, tạo tài khoản `STAFF`/`ADMIN`, khóa hoặc mở khóa tài khoản |
| 27 | `A-09` — Tham số hệ thống | Màn hình nhập liệu | Xem và cập nhật 8 tham số nghiệp vụ động kèm lịch sử người sửa (`BM14`) |
| 28 | `A-10` — Báo cáo | Màn hình báo cáo | Xem báo cáo dòng tiền, doanh số vé và tỉ lệ lấp đầy chuyến bay (`YCNV-11`) |

---

## 5.3. Mô tả các màn hình

### 5.3.1. Màn hình C-01: Trang chủ / Tìm chuyến

#### a. Giao diện

![Hình 5.2: Màn hình C-01 Trang chủ / Tìm chuyến](images/ch5-c01-trang-chu.png)

_Hình 5.2: Màn hình C-01 Trang chủ / Tìm chuyến_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.2: Mô tả các đối tượng trên màn hình C-01_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Chế độ hành trình (`Một chiều` / `Khứ hồi`) | Toggle Button | Chọn 1 trong 2; mặc định `Một chiều` | Bật hoặc tắt ô chọn ngày về |
| 2 | Hành khách & hạng ghế | Dropdown Popover | ≥ 1 người lớn, em bé ≤ người lớn, khách chiếm ghế ≤ `booking.max_seated_passengers` (`QĐ6.5`) | Chọn số người lớn, trẻ em, em bé và hạng ghế |
| 3 | Điểm đi (`Từ`) | Autocomplete | Bắt buộc, mã IATA 3 ký tự đang hoạt động | Chọn sân bay khởi hành |
| 4 | Nút đổi chiều (`⇄`) | Button | Luôn hoạt động | Hoán đổi sân bay đi và sân bay đến |
| 5 | Điểm đến (`Đến`) | Autocomplete | Bắt buộc, khác điểm đi | Chọn sân bay hạ cánh |
| 6 | Ngày đi | Datepicker | Bắt buộc, không trước ngày hiện tại | Chọn ngày khởi hành chiều đi |
| 7 | Ngày về | Datepicker | Bắt buộc khi chọn `Khứ hồi`, ≥ ngày đi | Chọn ngày khởi hành chiều về |
| 8 | Nút `Tìm chuyến bay` | Button | Kiểm tra hợp lệ tuyến và ngày trước khi chuyển | Mở `C-02` (Kết quả tìm kiếm) kèm tham số tìm |
| 9 | Liên kết điều hướng (`Đăng nhập`, `Đăng ký`, `Đặt chỗ của tôi`) | Link | Ẩn/hiện theo trạng thái đăng nhập | Chuyển sang `C-03`, `C-04` hoặc `C-08` |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.3: Danh sách biến cố và xử lý trên màn hình C-01_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang (`OnLoad`) | Tải danh mục sân bay đang kích hoạt phục vụ gợi ý tìm kiếm và đồng bộ trạng thái tài khoản trên header. |
| 2 | Gõ vào ô `Từ` / `Đến` | Lọc gợi ý sân bay theo mã IATA, tên sân bay hoặc thành phố. |
| 3 | Bấm nút `⇄` | Đổi giá trị giữa sân bay đi và sân bay đến. |
| 4 | Bấm `Tìm chuyến bay` | Kiểm tra điểm đi khác điểm đến, ngày hợp lệ và số khách thỏa `QĐ6.5`; nếu đạt thì chuyển sang `C-02` kèm tham số trên URL, ngược lại báo lỗi tại form. |

---

### 5.3.2. Màn hình C-02: Kết quả tìm kiếm

#### a. Giao diện

![Hình 5.3: Màn hình C-02 Kết quả tìm kiếm](images/ch5-c02-ket-qua-tim-kiem.png)

_Hình 5.3: Màn hình C-02 Kết quả tìm kiếm_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.4: Mô tả các đối tượng trên màn hình C-02_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Thanh tóm tắt tìm kiếm & nút `Đổi tìm kiếm` | Bar / Button | Luôn hiển thị | Hiển thị tuyến, ngày, số khách, hạng ghế và mở lại form tìm chuyến |
| 2 | Bộ lọc bên trái (`Hãng bay`, `Số điểm dừng`, `Giờ cất cánh`, `Giá tối đa`) | Checkbox / Range Slider | Lọc trực tiếp ở phía client | Thu hẹp danh sách hành trình đang hiển thị |
| 3 | Sắp xếp (`Sắp xếp theo`) | Select | Giá thấp nhất / Giờ cất cánh / Thời lượng | Sắp xếp lại danh sách hành trình theo tiêu chí chọn |
| 4 | Thẻ hành trình & nút mở rộng gói giá | Card / Button | Mỗi hành trình hiển thị giờ bay, điểm dừng và giá thấp nhất | Mở danh sách gói giá và chi tiết các chặng của hành trình |
| 5 | Nút chọn gói giá trên từng gói | Button | Chỉ hiển thị gói mở bán trên mọi chặng còn đủ ghế (`QĐ6.4`) | Chọn hành trình cho chiều hiện tại; hoàn tất thì mở `C-07` (Đặt vé) |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.5: Danh sách biến cố và xử lý trên màn hình C-02_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang hoặc đổi tham số URL | Gọi dịch vụ tra cứu chuyến bay (`YCNV-06`); hiển thị danh sách hành trình hoặc thông báo không có chuyến phù hợp. |
| 2 | Thay đổi bộ lọc / tiêu chí sắp xếp | Lọc và sắp xếp lại danh sách ngay trên trình duyệt, không gọi lại máy chủ. |
| 3 | Bấm chọn một gói giá | Nếu một chiều (hoặc đã chọn xong chiều về của khứ hồi): lưu hành trình vào `sessionStorage` rồi chuyển sang `C-07` (nếu chưa đăng nhập thì chuyển qua `C-03` kèm tham số quay lại). Nếu khứ hồi bước 1: lưu chiều đi lên URL và tìm chiều về thỏa `QĐ6.3`. |

---

### 5.3.3. Màn hình C-03: Đăng nhập

#### a. Giao diện

![Hình 5.4: Màn hình C-03 Đăng nhập](images/ch5-c03-dang-nhap.png)

_Hình 5.4: Màn hình C-03 Đăng nhập_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.6: Mô tả các đối tượng trên màn hình C-03_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | `Email` | Textbox (email) | Bắt buộc, đúng định dạng email | Nhập email đăng nhập |
| 2 | `Mật khẩu` | Password | Bắt buộc | Nhập mật khẩu tài khoản |
| 3 | Nút `Đăng nhập` | Button | Vô hiệu hóa khi đang gửi yêu cầu | Gửi thông tin xác thực |
| 4 | Liên kết `Quên mật khẩu?` / `Đăng ký` | Link | Luôn hiển thị | Chuyển sang `C-05` hoặc `C-04` (giữ nguyên tham số quay lại nếu có) |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.7: Danh sách biến cố và xử lý trên màn hình C-03_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang có tham số `reset=1` | Hiển thị thông báo đã đặt lại mật khẩu thành công. |
| 2 | Bấm `Đăng nhập` | Gửi email và mật khẩu lên máy chủ. Thành công thì tạo phiên đăng nhập và chuyển về trang `next` hợp lệ hoặc trang mặc định theo vai trò; thất bại (sai thông tin hoặc tài khoản bị khóa) thì hiển thị thông báo lỗi chung. |

---

### 5.3.4. Màn hình C-04: Đăng ký

#### a. Giao diện

![Hình 5.5: Màn hình C-04 Đăng ký](images/ch5-c04-dang-ky.png)

_Hình 5.5: Màn hình C-04 Đăng ký_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.8: Mô tả các đối tượng trên màn hình C-04_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | `Họ và tên` | Textbox | Bắt buộc, ≤ 100 ký tự | Nhập họ tên khách hàng |
| 2 | `Email` | Textbox (email) | Bắt buộc, ≤ 255 ký tự, duy nhất (`QĐ1.1`) | Nhập email đăng nhập |
| 3 | `Số điện thoại` | Textbox (tel) | Bắt buộc, ≤ 20 ký tự | Nhập số điện thoại liên hệ |
| 4 | `Mật khẩu` | Password | Bắt buộc, ≥ 8 ký tự gồm cả chữ và số (`QĐ1.1`) | Nhập mật khẩu mới |
| 5 | Nút `Tạo tài khoản` | Button | Vô hiệu hóa khi đang gửi | Gửi yêu cầu đăng ký tài khoản `CUSTOMER` (`YCNV-01`) |
| 6 | Liên kết `Đăng nhập` & trang chính sách | Link | Luôn hiển thị | Quay lại `C-03` hoặc xem Điều khoản / Quyền riêng tư |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.9: Danh sách biến cố và xử lý trên màn hình C-04_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Bấm `Tạo tài khoản` | Kiểm tra hợp lệ các trường và gửi yêu cầu đăng ký (`YCNV-01`). Nếu email đã dùng (`EMAIL_ALREADY_USED`) hoặc dữ liệu sai thì báo lỗi ngay dưới ô tương ứng; nếu thành công thì tự động đăng nhập và chuyển về `C-08` (hoặc trang `next`). |

---

### 5.3.5. Màn hình C-05: Quên mật khẩu

#### a. Giao diện

![Hình 5.6: Màn hình C-05 Quên mật khẩu](images/ch5-c05-quen-mat-khau.png)

_Hình 5.6: Màn hình C-05 Quên mật khẩu_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.10: Mô tả các đối tượng trên màn hình C-05_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | `Email` | Textbox (email) | Bắt buộc, đúng định dạng email | Nhập địa chỉ email cần khôi phục mật khẩu |
| 2 | Nút `Gửi link đặt lại` | Button | Vô hiệu hóa khi đang gửi | Gửi yêu cầu phát hành liên kết đặt lại mật khẩu |
| 3 | Liên kết `Về đăng nhập` | Link | Luôn hiển thị | Quay lại `C-03` |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.11: Danh sách biến cố và xử lý trên màn hình C-05_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Bấm `Gửi link đặt lại` | Gửi email lên máy chủ để sinh token hiệu lực 30 phút (nếu tài khoản tồn tại) và luôn hiển thị cùng một thông báo xác nhận nhằm không lộ sự tồn tại của email. |

---

### 5.3.6. Màn hình C-06: Đặt lại mật khẩu

#### a. Giao diện

![Hình 5.7: Màn hình C-06 Đặt lại mật khẩu](images/ch5-c06-dat-lai-mat-khau.png)

_Hình 5.7: Màn hình C-06 Đặt lại mật khẩu_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.12: Mô tả các đối tượng trên màn hình C-06_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | `Mật khẩu mới` | Password | Bắt buộc, ≥ 8 ký tự gồm cả chữ và số (`QĐ1.1`) | Nhập mật khẩu mới |
| 2 | `Nhập lại mật khẩu mới` | Password | Bắt buộc, trùng khớp với `Mật khẩu mới` | Xác nhận lại mật khẩu |
| 3 | Nút `Đặt mật khẩu mới` | Button | Ẩn form nếu thiếu hoặc sai token | Gửi token và mật khẩu mới lên máy chủ |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.13: Danh sách biến cố và xử lý trên màn hình C-06_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang thiếu `token` | Ẩn form, hiện thông báo liên kết không hợp lệ và liên kết quay lại `C-05`. |
| 2 | Bấm `Đặt mật khẩu mới` | Kiểm tra hai ô mật khẩu khớp nhau và gửi yêu cầu cập nhật. Nếu token hết hạn/đã dùng (`INVALID_TOKEN`) thì hiện thông báo kèm liên kết gửi lại; thành công thì chuyển về `C-03` kèm thông báo hoàn tất. |

---

### 5.3.7. Màn hình C-07: Đặt vé

#### a. Giao diện

![Hình 5.8: Màn hình C-07 Đặt vé](images/ch5-c07-dat-ve.png)

_Hình 5.8: Màn hình C-07 Đặt vé_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.14: Mô tả các đối tượng trên màn hình C-07_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Tóm tắt hành trình & liên kết `Đổi chuyến bay` | Card / Link | Đọc từ hành trình đã chọn ở `C-02` | Hiển thị chặng bay, gói giá và cho phép quay lại `C-02` |
| 2 | Khối nhập từng hành khách (`Họ`, `Tên đệm và tên`, `Giới tính`, `Ngày sinh`) | Textbox / Select / Datepicker | Bắt buộc; họ tên tự bỏ dấu in hoa; tuổi khớp loại khách (`QĐ7.1`, `QĐ7.2`) | Khai báo thông tin từng hành khách |
| 3 | Thông tin hộ chiếu (`Quốc tịch`, `Số hộ chiếu`, `Ngày hết hạn`) | Textbox / Datepicker | Chỉ hiện và bắt buộc khi có chặng quốc tế (`QĐ7.2`) | Khai báo giấy tờ xuất nhập cảnh |
| 4 | Khối `Liên hệ` (`Họ tên`, `Email`, `Số điện thoại`) | Textbox | Bắt buộc; điền sẵn từ tài khoản; SĐT 9–15 chữ số (`QĐ7.2`) | Nhận vé điện tử và thông báo giao dịch |
| 5 | Khối `Hành lý mua thêm` | Select | Tối đa 1 mức/khách/chiều; không hiện cho em bé (`QĐ7.3`) | Chọn gói hành lý ký gửi mua thêm theo từng hãng |
| 6 | Ô `Mã giảm giá`, nút `Áp dụng` & `Bỏ mã` | Textbox / Button | Tùy chọn; kiểm tra điều kiện theo `QĐ7.6` | Áp dụng hoặc gỡ bỏ voucher khuyến mại |
| 7 | Khối `Bảng giá` | Summary Table | Cập nhật trực tiếp mỗi khi dữ liệu thay đổi | Hiển thị chi tiết giá vé, hành lý, giảm giá và tổng thanh toán |
| 8 | Nút `Giữ chỗ` | Button | Khóa bấm đúp khi đang xử lý | Tạo đơn đặt chỗ giữ ghế (`YCNV-07`) |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.15: Danh sách biến cố và xử lý trên màn hình C-07_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang (`OnLoad`) | Đọc hành trình từ `sessionStorage`, tải hồ sơ người dùng và bảng giá hành lý của hãng; nếu chưa chọn chuyến thì hướng dẫn quay lại `C-02`. |
| 2 | Rời ô `Họ` / `Tên đệm và tên` / `Quốc tịch` / `Số hộ chiếu` (`OnBlur`) | Tự động chuyển không dấu, in hoa theo chuẩn `QĐ7.2`. |
| 3 | Thay đổi dữ liệu form hoặc bấm `Áp dụng` voucher | Gọi dịch vụ báo giá trực tiếp (sau độ trễ ngắn 400 ms) để cập nhật `Bảng giá`; nếu voucher lỗi (`VOUCHER_INVALID`) thì báo lý do dưới ô và tính lại giá không có mã. |
| 4 | Bấm `Giữ chỗ` | Gửi yêu cầu giữ chỗ (`YCNV-07`). Thành công thì xóa lựa chọn tạm và mở `C-09` (Chi tiết booking); nếu hết ghế (`SEATS_UNAVAILABLE`) hoặc chuyến không còn bán (`FLIGHT_NOT_BOOKABLE`) thì quay lại `C-02` kèm thông báo; nếu lỗi trường dữ liệu thì hiển thị lỗi tại từng ô. |

---

### 5.3.8. Màn hình C-08: Booking của tôi

#### a. Giao diện

![Hình 5.9: Màn hình C-08 Booking của tôi](images/ch5-c08-booking-cua-toi.png)

_Hình 5.9: Màn hình C-08 Booking của tôi_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.16: Mô tả các đối tượng trên màn hình C-08_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Thanh lọc trạng thái (`Tất cả`, `Chờ thanh toán`, `Đã xuất vé`, `Hết hạn giữ chỗ`, `Đã huỷ`, `Đã hoàn vé`) | Filter Pills | Chọn 1 trạng thái; mặc định `Tất cả` | Lọc danh sách đặt chỗ cá nhân theo trạng thái (`QĐ12.2`) |
| 2 | Danh sách thẻ booking | List / Card Link | Sắp xếp mới nhất trước, 20 đơn/trang | Hiển thị mã đặt chỗ, badge trạng thái, tuyến/giờ bay, hạn giữ chỗ và tổng tiền |
| 3 | Thanh phân trang (`Trang trước` / `Trang sau`) | Pagination | Chỉ hiển thị khi tổng số trang > 1 | Chuyển trang danh sách booking |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.17: Danh sách biến cố và xử lý trên màn hình C-08_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang hoặc bấm bộ lọc / phân trang | Tải danh sách booking của khách đang đăng nhập (`YCNV-12`); nếu phiên hết hạn (401) thì chuyển về `C-03`. |
| 2 | Bấm vào một thẻ booking | Chuyển sang `C-09` (Chi tiết booking) của mã đặt chỗ đó. |

---

### 5.3.9. Màn hình C-09: Chi tiết booking

#### a. Giao diện

![Hình 5.10: Màn hình C-09 Chi tiết booking](images/ch5-c09-chi-tiet-booking.png)

_Hình 5.10: Màn hình C-09 Chi tiết booking_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.18: Mô tả các đối tượng trên màn hình C-09_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Thẻ trạng thái & đồng hồ đếm ngược | Status Card | Đếm ngược chỉ hiện khi `PENDING_PAYMENT` và còn hạn giữ chỗ | Hiển thị trạng thái booking và thời gian còn lại để thanh toán |
| 2 | Nút `Thanh toán` & `Huỷ giữ chỗ` | Button | Chỉ hiện khi `PENDING_PAYMENT` (nút `Thanh toán` ẩn khi quá hạn) | Mở trang thanh toán VNPay (`YCNV-08`) hoặc hủy giữ chỗ |
| 3 | Khối `Hành trình` & liên kết `Hoàn chiều này` / `Đổi chiều này` | Card / Link | Liên kết chỉ hiện khi chiều thỏa điều kiện hoàn/đổi (`QĐ9.1`, `QĐ10.1`) | Xem chặng bay, điều kiện gói giá và chuyển sang `C-10` hoặc `C-11` |
| 4 | Khối `Hành khách` | List Card | Hiển thị số vé 13 chữ số sau khi xuất vé | Xem thông tin khách, số vé từng chặng và hành lý mua thêm |
| 5 | Khối `Bảng giá`, `Liên hệ`, `Lịch sử thanh toán`, `Yêu cầu hoàn`, `Đổi chuyến` | Summary Panel | Hiển thị có điều kiện khi có phát sinh thanh toán / hậu mãi | Theo dõi đầy đủ giá, giao dịch thu–hoàn, yêu cầu hoàn/đổi và nút thanh toán đổi chuyến đang chờ |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.19: Danh sách biến cố và xử lý trên màn hình C-09_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang (`OnLoad`) | Tải chi tiết booking (`YCNV-12`); nếu không thuộc chủ sở hữu báo không tìm thấy (`QĐ12.1`). Hiển thị banner kết quả khi quay về từ VNPay, `C-10` hoặc `C-11`. |
| 2 | Bấm `Thanh toán` (hoặc thanh toán đổi chuyến) | Gọi máy chủ tạo lượt thu VNPay ký HMAC-SHA512 (`QĐ8.1`) và chuyển hướng trình duyệt sang cổng VNPay. |
| 3 | Bấm `Huỷ giữ chỗ` | Xác nhận hủy đơn `PENDING_PAYMENT`, trả ghế và lượt voucher, sau đó tải lại trạng thái `CANCELLED`. |
| 4 | Bấm `Hoàn chiều này` / `Đổi chiều này` | Điều hướng sang `C-10` (Hoàn vé) hoặc `C-11` (Đổi chuyến) của chiều tương ứng. |

---

### 5.3.10. Màn hình C-10: Hoàn vé

#### a. Giao diện

![Hình 5.11: Màn hình C-10 Hoàn vé](images/ch5-c10-hoan-ve.png)

_Hình 5.11: Màn hình C-10 Hoàn vé_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.20: Mô tả các đối tượng trên màn hình C-10_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Liên kết quay lại `Đặt chỗ [Mã]` | Link | Luôn hiển thị | Quay về `C-09` |
| 2 | Bảng `Số tiền hoàn` | Price Table | Chỉ hiện khi chiều đủ điều kiện hoàn (`QĐ9.1`) | Hiển thị giá trị chiều, phí hoàn và số tiền được hoàn (`QĐ9.2`) |
| 3 | `Lý do hoàn vé` | Textbox | Bắt buộc, ≤ 500 ký tự | Nhập lý do gửi yêu cầu hoàn |
| 4 | Nút `Gửi yêu cầu hoàn` & `Quay lại` | Button / Link | Khóa bấm đúp khi đang gửi | Gửi yêu cầu hoàn trạng thái `PENDING` (`YCNV-09`) hoặc hủy bỏ |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.21: Danh sách biến cố và xử lý trên màn hình C-10_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang (`OnLoad`) | Gọi báo giá hoàn vé cho chiều đã chọn. Nếu không đủ điều kiện (`QĐ9.1`) thì ẩn form và hiển thị lý do từ chối từ máy chủ. |
| 2 | Bấm `Gửi yêu cầu hoàn` | Kiểm tra đã nhập lý do và gửi yêu cầu (`YCNV-09`); thành công thì quay về `C-09` kèm thông báo đã gửi và hiển thị yêu cầu mới trong danh sách. |

---

### 5.3.11. Màn hình C-11: Đổi chuyến

#### a. Giao diện

![Hình 5.12: Màn hình C-11 Đổi chuyến](images/ch5-c11-doi-chuyen.png)

_Hình 5.12: Màn hình C-11 Đổi chuyến_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.22: Mô tả các đối tượng trên màn hình C-11_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Khối `Chuyến hiện tại` | Info Block | Đọc từ booking hiện tại | Hiển thị số hiệu, tuyến, giờ bay và điều kiện gói giá của chiều cần đổi |
| 2 | `Ngày bay mới` | Datepicker | Mặc định là ngày bay hiện tại của chiều | Chọn ngày mới để tìm các hành trình thay thế thỏa `QĐ10.2` |
| 3 | Danh sách `Chuyến thay thế` & nút `Chọn` | List Card / Button | Cùng tuyến, cùng hãng, cùng gói giá, còn đủ ghế | Hiển thị các chuyến thay thế kèm số tiền phải trả và chọn một hành trình |
| 4 | Khối `Báo giá đổi chuyến` & nút `Xác nhận đổi` | Price Table / Button | Chỉ hiện báo giá và nút khi đã chọn 1 chuyến thay thế | Hiển thị phí đổi, chênh lệch giá vé, tổng phải trả (`QĐ10.3`) và xác nhận đổi |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.23: Danh sách biến cố và xử lý trên màn hình C-11_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang hoặc thay đổi `Ngày bay mới` | Tải danh sách hành trình thay thế theo `QĐ10.2` (bỏ qua kết quả về muộn của ngày cũ). |
| 2 | Bấm `Chọn` trên một chuyến thay thế | Gọi báo giá đổi chuyến (`QĐ10.3`) và hiển thị chi tiết phí đổi + chênh lệch bên cột phải. |
| 3 | Bấm `Xác nhận đổi` | Gửi yêu cầu giữ chỗ chuyến mới (`QĐ10.4`). Nếu số tiền phải trả = 0 thì hoàn tất ngay và quay về `C-09`; nếu > 0 thì tạo lượt thu và chuyển sang cổng thanh toán VNPay. |

---

### 5.3.12. Màn hình C-12: Tài khoản

#### a. Giao diện

![Hình 5.13: Màn hình C-12 Tài khoản](images/ch5-c12-tai-khoan.png)

_Hình 5.13: Màn hình C-12 Tài khoản_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.24: Mô tả các đối tượng trên màn hình C-12_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Khối `Hồ sơ`: `Email`, `Họ và tên`, `Số điện thoại`, nút `Lưu hồ sơ` | Textbox / Button | `Email` chỉ đọc; họ tên ≤ 100 ký tự, SĐT ≤ 20 ký tự, bắt buộc | Xem và cập nhật thông tin liên hệ tài khoản |
| 2 | Khối `Đổi mật khẩu`: `Mật khẩu hiện tại`, `Mật khẩu mới`, `Nhập lại mật khẩu mới`, nút `Đổi mật khẩu` | Password / Button | Bắt buộc; mật khẩu mới thỏa `QĐ1.1` và khớp ô nhập lại | Thay đổi mật khẩu tài khoản hiện hành |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.25: Danh sách biến cố và xử lý trên màn hình C-12_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang (`OnLoad`) | Tải thông tin tài khoản hiện hành; nếu phiên hết hạn hoặc tài khoản bị khóa thì chuyển về `C-03`. |
| 2 | Bấm `Lưu hồ sơ` | Cập nhật họ tên và số điện thoại, hiển thị trạng thái đã lưu. |
| 3 | Bấm `Đổi mật khẩu` | Kiểm tra khớp mật khẩu mới, xác thực mật khẩu hiện tại ở máy chủ (sai thì báo lỗi dưới ô tương ứng), cập nhật thành công thì làm trắng form. |

---

### 5.3.13. Màn hình S-01: Tra cứu booking

#### a. Giao diện

![Hình 5.14: Màn hình S-01 Tra cứu booking](images/ch5-s01-tra-cuu-booking.png)

_Hình 5.14: Màn hình S-01 Tra cứu booking_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.26: Mô tả các đối tượng trên màn hình S-01_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Ô tìm kiếm (`Mã đặt chỗ, email hoặc số điện thoại`) | Search Input | Tùy chọn, so khớp chính xác (`QĐ12.2`) | Tìm booking theo yêu cầu hỗ trợ của khách |
| 2 | Bộ lọc `Trạng thái` & nút `Tìm` | Select / Button | Tất cả hoặc 1 trong 5 trạng thái booking | Lọc danh sách booking toàn hệ thống |
| 3 | Bảng kết quả tra cứu & phân trang | Table / Pagination | Mới nhất trước, 20 dòng/trang; mã booking là liên kết | Hiển thị mã, trạng thái, liên hệ, hành trình, tổng tiền, thời điểm đặt |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.27: Danh sách biến cố và xử lý trên màn hình S-01_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang hoặc bấm `Tìm` / chuyển trang | Truy vấn toàn bộ booking theo từ khóa, trạng thái và trang (`YCNV-12`). |
| 2 | Bấm vào `Mã đặt chỗ` | Chuyển sang `S-02` (Chi tiết booking dành cho nhân viên). |

---

### 5.3.14. Màn hình S-02: Chi tiết booking (Staff)

#### a. Giao diện

![Hình 5.15: Màn hình S-02 Chi tiết booking (Staff)](images/ch5-s02-chi-tiet-booking.png)

_Hình 5.15: Màn hình S-02 Chi tiết booking (Staff)_

#### b. Mô tả các đối tượng trên màn hình

Màn hình `S-02` tái sử dụng toàn bộ khối hiển thị chỉ đọc của `C-09` (hành trình, hành khách, số vé, bảng giá, liên hệ, lịch sử thanh toán, yêu cầu hoàn/đổi) và bổ sung các đối tượng vận hành cho nhân viên ở Bảng 5.28:

_Bảng 5.28: Mô tả các đối tượng bổ sung trên màn hình S-02_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Khối `Tài khoản đặt chỗ` | Info Block | Chỉ hiển thị ở khu nhân viên (`QĐ12.2`) | Hiển thị họ tên và email tài khoản khách đã đặt đơn |
| 2 | Nút `Gửi lại email vé` | Button | Chỉ hiển thị khi booking ở trạng thái `ISSUED` | Gửi lại email vé điện tử tới email liên hệ của booking |
| 3 | Liên kết `Xử lý yêu cầu` (trong khối Yêu cầu hoàn) | Link | Hiển thị khi booking có yêu cầu hoàn | Chuyển thẳng sang `S-04` (Chi tiết yêu cầu hoàn) tương ứng |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.29: Danh sách biến cố và xử lý trên màn hình S-02_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang (`OnLoad`) | Tải chi tiết booking cùng thông tin tài khoản đặt (`YCNV-12`); nếu không tồn tại thì báo không tìm thấy. |
| 2 | Bấm `Gửi lại email vé` | Yêu cầu máy chủ gửi lại email vé điện tử (`YCNV-08`) và hiển thị thông báo kết quả gửi. |
| 3 | Bấm `Xử lý yêu cầu` | Điều hướng sang `S-04` để xử lý yêu cầu hoàn liên quan. |

---

### 5.3.15. Màn hình S-03: Yêu cầu hoàn

#### a. Giao diện

![Hình 5.16: Màn hình S-03 Yêu cầu hoàn](images/ch5-s03-yeu-cau-hoan.png)

_Hình 5.16: Màn hình S-03 Yêu cầu hoàn_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.30: Mô tả các đối tượng trên màn hình S-03_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Bộ lọc `Trạng thái` và `Nguồn` & nút `Lọc` | Select / Button | Trạng thái (`PENDING`/`APPROVED`/`REJECTED`/`COMPLETED`), nguồn (`CUSTOMER`/`FLIGHT_CANCELLED`/`INVALID_PAYMENT`) | Lọc hàng đợi yêu cầu hoàn |
| 2 | Bảng `Hàng đợi yêu cầu hoàn` & phân trang | Table / Pagination | Sắp xếp cũ nhất trước, 20 dòng/trang; mã yêu cầu và mã booking là liên kết | Theo dõi danh sách yêu cầu hoàn chờ xử lý (`YCNV-09`) |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.31: Danh sách biến cố và xử lý trên màn hình S-03_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang hoặc bấm `Lọc` / chuyển trang | Tải danh sách yêu cầu hoàn theo trạng thái và nguồn. |
| 2 | Bấm mã yêu cầu (`#id`) hoặc `Mã đặt chỗ` | Chuyển sang `S-04` (Chi tiết yêu cầu hoàn) hoặc `S-02` (Chi tiết booking). |

---

### 5.3.16. Màn hình S-04: Chi tiết yêu cầu hoàn

#### a. Giao diện

![Hình 5.17: Màn hình S-04 Chi tiết yêu cầu hoàn](images/ch5-s04-chi-tiet-yeu-cau-hoan.png)

_Hình 5.17: Màn hình S-04 Chi tiết yêu cầu hoàn_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.32: Mô tả các đối tượng trên màn hình S-04_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Thẻ trạng thái, khối `Xử lý`, `Các lượt hoàn`, `Số tiền hoàn`, `Đặt chỗ` | Info / Price Table | Hiển thị lỗi gần nhất nếu hoàn VNPay thất bại | Xem chi tiết yêu cầu hoàn, số tiền đã hoàn và liên kết sang `S-02` |
| 2 | Nút `Duyệt` | Button | Chỉ hiện khi `PENDING`; yêu cầu xác nhận hộp thoại | Trả ghế, hoàn tiền qua VNPay Refund API (`QĐ9.3`) |
| 3 | Ô `Lý do từ chối` & nút `Từ chối` | Textbox / Button | Chỉ hiện khi `PENDING` và nguồn `CUSTOMER` (`QĐ9.6`); lý do bắt buộc, ≤ 500 ký tự (`QĐ9.4`) | Từ chối yêu cầu hoàn và gửi email thông báo |
| 4 | Nút `Thử lại`, ô `Ghi chú hoàn thủ công` & nút `Xác nhận hoàn thủ công` | Button / Textbox | Chỉ hiện khi `APPROVED` còn thiếu tiền hoàn (`QĐ9.5`); ghi chú bắt buộc, ≤ 500 ký tự | Gọi lại VNPay Refund API phần còn thiếu hoặc xác nhận đã hoàn ngoài hệ thống |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.33: Danh sách biến cố và xử lý trên màn hình S-04_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Bấm `Duyệt` (hoặc `Thử lại`) | Hiện hộp thoại xác nhận; nếu đồng ý thì gọi máy chủ hoàn tiền qua VNPay (`YCNV-09`), sau đó tải lại chi tiết (chuyển `COMPLETED` hoặc giữ `APPROVED` kèm lỗi cổng). |
| 2 | Bấm `Từ chối` | Kiểm tra lý do không trống, chuyển yêu cầu sang `REJECTED`, gửi email kèm lý do và tải lại chi tiết. |
| 3 | Bấm `Xác nhận hoàn thủ công` | Kiểm tra ghi chú không trống, ghi nhận lượt hoàn thủ công, chuyển yêu cầu sang `COMPLETED` và gửi email xác nhận. |

---

### 5.3.17. Màn hình S-05: Danh sách chuyến

#### a. Giao diện

![Hình 5.18: Màn hình S-05 Danh sách chuyến](images/ch5-s05-danh-sach-chuyen.png)

_Hình 5.18: Màn hình S-05 Danh sách chuyến_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.34: Mô tả các đối tượng trên màn hình S-05_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Bộ lọc (`Điểm đi`, `Điểm đến`, `Ngày bay`, `Hãng bay`, `Trạng thái`) & nút `Lọc` | Select / Datepicker / Button | Mọi tiêu chí tùy chọn | Lọc danh sách chuyến bay cần theo dõi |
| 2 | Bảng `Danh sách chuyến` & phân trang | Table / Pagination | Hiển thị số hiệu, tuyến, giờ địa phương, loại tàu bay, trạng thái, ghế còn/tổng | Xem tình trạng khai thác và mở manifest qua liên kết `Hành khách` |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.35: Danh sách biến cố và xử lý trên màn hình S-05_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang hoặc bấm `Lọc` / chuyển trang | Nạp danh mục sân bay, hãng bay và danh sách chuyến khớp bộ lọc. |
| 2 | Bấm liên kết `Hành khách` trên một dòng | Chuyển sang `S-06` (Hành khách theo chuyến) của chuyến bay đó. |

---

### 5.3.18. Màn hình S-06: Hành khách theo chuyến

#### a. Giao diện

![Hình 5.19: Màn hình S-06 Hành khách theo chuyến](images/ch5-s06-hanh-khach-theo-chuyen.png)

_Hình 5.19: Màn hình S-06 Hành khách theo chuyến_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.36: Mô tả các đối tượng trên màn hình S-06_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Khối tóm tắt chuyến bay & liên kết `Danh sách chuyến` | Info Block / Link | Hiển thị số hiệu, tuyến, giờ cất cánh, trạng thái và tổng số khách có vé | Xác định chuyến bay đang xem và quay lại `S-05` |
| 2 | Bảng `Hành khách` (Manifest) | Table | Chỉ liệt kê hành khách thuộc vé đã xuất còn hiệu lực | Hiển thị họ tên, loại khách, hạng ghế, số vé 13 chữ số, mã booking và thông tin liên hệ |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.37: Danh sách biến cố và xử lý trên màn hình S-06_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang (`OnLoad`) | Tải danh sách hành khách có vé hiệu lực của chuyến bay; nếu không tìm thấy chuyến thì báo lỗi. |
| 2 | Bấm vào `Mã đặt chỗ` trong bảng | Chuyển sang `S-02` (Chi tiết booking) của hành khách tương ứng. |

---

### 5.3.19. Màn hình A-01: Sân bay

#### a. Giao diện

![Hình 5.20: Màn hình A-01 Sân bay](images/ch5-a01-san-bay.png)

_Hình 5.20: Màn hình A-01 Sân bay_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.38: Mô tả các đối tượng trên màn hình A-01_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Nút `+ Thêm sân bay` | Button | Chỉ `ADMIN` truy cập | Mở modal khai báo sân bay mới (`BM2`, `YCNV-02`) |
| 2 | Bảng `Bảng sân bay` (`Mã`, `Tên sân bay`, `Thành phố`, `Quốc gia`, `Múi giờ`, `Trạng thái`, `Thao tác`) | Table | Hiển thị cả sân bay đang hoạt động và ngừng kích hoạt | Xem danh mục sân bay, mở modal `Sửa` hoặc hộp thoại `Xoá` |
| 3 | Modal Thêm / Sửa sân bay (`Mã`, `Tên`, `Thành phố`, `Mã quốc gia`, `Múi giờ`, checkbox `Hoạt động`) | Modal Form | Mã IATA 3 chữ cái in hoa (không sửa khi cập nhật), mã quốc gia ISO 3166-1 alpha-2, múi giờ IANA (`QĐ2.1`) | Lưu sân bay mới hoặc cập nhật thông tin / trạng thái kích hoạt |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.39: Danh sách biến cố và xử lý trên màn hình A-01_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Bấm `+ Thêm sân bay` hoặc `Sửa` → gửi form | Kiểm tra hợp lệ theo `QĐ2.1`, lưu sân bay và tải lại bảng; báo lỗi ngay trong modal nếu sai định dạng hoặc trùng mã. |
| 2 | Bấm `Xoá` → xác nhận | Gửi yêu cầu xóa; nếu sân bay đã được chuyến bay tham chiếu (`RESOURCE_IN_USE`, `QĐ2.2`) thì từ chối xóa và hướng dẫn tắt trạng thái hoạt động. |

---

### 5.3.20. Màn hình A-02: Hãng bay

#### a. Giao diện

![Hình 5.21: Màn hình A-02 Hãng bay](images/ch5-a02-hang-bay.png)

_Hình 5.21: Màn hình A-02 Hãng bay_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.40: Mô tả các đối tượng trên màn hình A-02_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Nút `+ Thêm hãng bay` | Button | Chỉ `ADMIN` truy cập | Mở modal khai báo hãng bay mới (`BM3`, `YCNV-03`) |
| 2 | Bảng `Bảng hãng bay` (`Mã`, `Tên hãng`, `Mã vé`, `Trạng thái`, `Cấu hình dịch vụ`, `Thao tác`) | Table | Liên kết ở cột `Cấu hình dịch vụ` dẫn tới `A-03` | Xem danh mục hãng, chuyển sang quản lý gói giá/hành lý, sửa hoặc xóa hãng |
| 3 | Modal Thêm / Sửa hãng bay (`Mã IATA`, `Tên hãng`, `Mã số vé`, `Hoạt động`) | Modal Form | Mã 2 ký tự duy nhất (không sửa sau tạo), mã số vé 3 chữ số duy nhất (`QĐ3.1`) | Lưu hãng bay mới hoặc cập nhật thông tin hãng |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.41: Danh sách biến cố và xử lý trên màn hình A-02_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Bấm `+ Thêm hãng bay` hoặc `Sửa` → lưu | Kiểm tra quy định `QĐ3.1`, lưu hãng bay và tải lại danh sách. |
| 2 | Bấm `Xoá` → xác nhận | Xóa hãng chưa tham chiếu; nếu đã có dữ liệu liên quan (`RESOURCE_IN_USE`) thì thông báo chuyển sang tắt trạng thái hoạt động. |
| 3 | Bấm liên kết cấu hình dịch vụ của một hãng | Mở `A-03` (Chi tiết hãng) của mã hãng tương ứng. |

---

### 5.3.21. Màn hình A-03: Chi tiết hãng

#### a. Giao diện

![Hình 5.22: Màn hình A-03 Chi tiết hãng](images/ch5-a03-chi-tiet-hang.png)

_Hình 5.22: Màn hình A-03 Chi tiết hãng_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.42: Mô tả các đối tượng trên màn hình A-03_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Thanh tab (`Gói giá (Fare Families)` / `Bảng giá hành lý (Baggage Options)`) | Tabs | Chuyển đổi giữa 2 bảng danh mục con của hãng | Quản lý riêng gói giá và mức hành lý ký gửi mua thêm (`YCNV-03`) |
| 2 | Nút `+ Thêm gói giá` / `+ Thêm mức hành lý` | Button | Thay đổi nhãn theo tab đang mở | Mở modal thêm mới tương ứng |
| 3 | Bảng Gói giá / Bảng Hành lý & Modal Thêm/Sửa | Table / Modal Form | Tên gói giá và mức kg không trùng trong cùng hãng (`QĐ3.2`); hạng ghế của gói không đổi sau tạo | Xem, thêm, sửa, tắt kích hoạt hoặc xóa gói giá / mức hành lý |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.43: Danh sách biến cố và xử lý trên màn hình A-03_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Chuyển tab `Gói giá` / `Bảng giá hành lý` | Hiển thị bảng và nút thêm tương ứng với tab chọn. |
| 2 | Lưu modal Gói giá hoặc Mức hành lý | Kiểm tra định dạng, không trùng tên/mức kg (`QĐ3.2`), lưu dữ liệu và tải lại bảng. |
| 3 | Bấm `Xoá` → xác nhận | Xóa mục chưa tham chiếu; nếu đã tham chiếu (`QĐ3.3`) thì chặn xóa và hướng dẫn tắt kích hoạt. |

---

### 5.3.22. Màn hình A-04: Chuyến bay

#### a. Giao diện

![Hình 5.23: Màn hình A-04 Chuyến bay](images/ch5-a04-chuyen-bay.png)

_Hình 5.23: Màn hình A-04 Chuyến bay_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.44: Mô tả các đối tượng trên màn hình A-04_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Nút `+ Tạo chuyến bay` | Link Button | Chỉ `ADMIN` truy cập | Chuyển sang `A-05` (Tạo chuyến) |
| 2 | Bộ lọc (`Điểm đi`, `Điểm đến`, `Ngày bay`, `Hãng bay`, `Trạng thái`) & nút `Lọc` | Select / Datepicker / Button | Tương tự bộ lọc của `S-05` | Lọc danh sách lịch bay toàn hệ thống |
| 3 | Bảng `Danh sách chuyến bay` & phân trang | Table / Pagination | Mỗi dòng có liên kết mở chi tiết chuyến | Xem thông tin chuyến, ghế trống và mở `A-06` (Chi tiết chuyến) |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.45: Danh sách biến cố và xử lý trên màn hình A-04_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang hoặc bấm `Lọc` / chuyển trang | Tải danh sách chuyến bay theo tiêu chí lọc và phân trang. |
| 2 | Bấm `+ Tạo chuyến bay` hoặc liên kết chi tiết trên dòng | Điều hướng sang `A-05` hoặc `A-06` tương ứng. |

---

### 5.3.23. Màn hình A-05: Tạo chuyến

#### a. Giao diện

![Hình 5.24: Màn hình A-05 Tạo chuyến](images/ch5-a05-tao-chuyen.png)

_Hình 5.24: Màn hình A-05 Tạo chuyến_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.46: Mô tả các đối tượng trên màn hình A-05_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Thông tin chuyến (`Hãng hàng không`, `Số hiệu`, `Sân bay đi`, `Sân bay đến`, `Giờ cất cánh`, `Thời lượng bay`, `Loại máy bay`) | Select / Textbox / Time / Number | Hãng và sân bay đang hoạt động (`QĐ4.4`); sân bay đi khác đến; số hiệu khớp mã hãng (`QĐ4.1`) | Khai báo thông số khai thác chung của chuyến (`BM4`) |
| 2 | Chế độ lịch (`Tạo 1 chuyến lẻ` / `Tạo lịch định kỳ hàng loạt`), `Ngày bay` / `Từ ngày–Đến ngày`, chọn thứ trong tuần | Radio / Datepicker / Checkbox | Tạo hàng loạt tối đa 180 ngày, chọn ≥ 1 thứ (`QĐ4.3`) | Thiết lập ngày bay đơn lẻ hoặc lịch bay định kỳ |
| 3 | Khối `Số ghế từng hạng` (`Phổ thông`, `Phổ thông ĐB`, `Thương gia`, `Hạng nhất`) | Number Input | ≥ 1 hạng có số ghế > 0 (`QĐ4.2`) | Khởi tạo kho ghế mở bán cho từng hạng |
| 4 | Khối `Giá vé cơ sở từng gói giá` & nút tạo chuyến | Number Input / Button | Tự động nạp danh sách gói giá đang hoạt động của hãng đã chọn; giá > 0 (`QĐ4.2`) | Nhập giá bán người lớn theo gói và gửi yêu cầu tạo chuyến (`YCNV-04`) |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.47: Danh sách biến cố và xử lý trên màn hình A-05_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Thay đổi `Hãng hàng không` | Tải lại danh sách gói giá đang kích hoạt của hãng mới chọn để nhập giá bán. |
| 2 | Chuyển chế độ `1 chuyến lẻ` / `định kỳ hàng loạt` | Ẩn hoặc hiện ô `Đến ngày` và nhóm chọn thứ trong tuần. |
| 3 | Bấm nút tạo chuyến | Kiểm tra điều kiện tuyến, thứ, số ghế và giá gói (`QĐ4.1`–`QĐ4.4`); gửi yêu cầu tạo (`YCNV-04`) và hiển thị số chuyến tạo thành công cùng số ngày bỏ qua do trùng. |

---

### 5.3.24. Màn hình A-06: Chi tiết chuyến

#### a. Giao diện

![Hình 5.25: Màn hình A-06 Chi tiết chuyến](images/ch5-a06-chi-tiet-chuyen.png)

_Hình 5.25: Màn hình A-06 Chi tiết chuyến_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.48: Mô tả các đối tượng trên màn hình A-06_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Khối tổng quan, bảng `Kho ghế theo hạng` và bảng `Giá vé theo gói` | Info / Table | Hiển thị trạng thái, giờ cất/hạ cánh, số đơn đặt chỗ, tỉ lệ lấp đầy | Theo dõi tình trạng khai thác chi tiết của chuyến bay |
| 2 | Liên kết `Danh sách hành khách (Manifest)` | Link Button | Luôn hiển thị | Chuyển sang `S-06` xem hành khách có vé trên chuyến |
| 3 | Nút `Sửa chuyến bay`, `Huỷ chuyến`, `Xoá chuyến` & các modal xác nhận | Button / Modal | `Sửa` và `Huỷ` chỉ hiện khi chuyến `SCHEDULED` và chưa cất cánh (`QĐ13.1`); `Xoá` chỉ hiện khi chưa có booking | Cập nhật giờ/ghế/giá (kèm gửi email khi đổi giờ), hủy chuyến xác nhận 2 bước (`YCNV-13`) hoặc xóa chuyến trống |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.49: Danh sách biến cố và xử lý trên màn hình A-06_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Bấm `Sửa chuyến bay` → lưu modal | Kiểm tra không giảm tổng ghế xuống dưới số ghế đã bán và giờ hợp lệ; cập nhật chuyến, tải lại chi tiết (gửi email thông báo cho khách nếu đổi giờ). |
| 2 | Bấm `Huỷ chuyến` → xác nhận 2 bước | Gọi nghiệp vụ hủy chuyến (`YCNV-13`): chuyển chuyến `CANCELLED`, hủy đơn chờ, tự tạo yêu cầu hoàn 100% (`QĐ13.2`), gửi email và tải lại trạng thái. |
| 3 | Bấm `Xoá chuyến` → xác nhận | Xóa chuyến chưa có booking và chuyển về `A-04`. |

---

### 5.3.25. Màn hình A-07: Voucher

#### a. Giao diện

![Hình 5.26: Màn hình A-07 Voucher](images/ch5-a07-voucher.png)

_Hình 5.26: Màn hình A-07 Voucher_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.50: Mô tả các đối tượng trên màn hình A-07_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Nút `+ Thêm voucher` | Button | Chỉ `ADMIN` truy cập | Mở modal tạo mã giảm giá mới (`BM5`, `YCNV-05`) |
| 2 | Bảng `Bảng voucher` | Table | Hiển thị mã, mức giảm, đơn tối thiểu, giảm tối đa, lượt đã dùng/giới hạn, thời hạn, trạng thái | Theo dõi tình trạng sử dụng và mở modal `Sửa` cho từng voucher |
| 3 | Modal Thêm / Sửa voucher | Modal Form | Mã 3–30 ký tự in hoa/số duy nhất (không sửa sau tạo); `validTo > validFrom`; `PERCENT` ≤ 100% (`QĐ5.1`, `QĐ5.2`) | Khai báo mới hoặc cập nhật cấu hình mã giảm giá |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.51: Danh sách biến cố và xử lý trên màn hình A-07_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Bấm `+ Thêm voucher` hoặc `Sửa` → lưu | Chuyển đổi thời điểm sang múi giờ Việt Nam, kiểm tra `QĐ5.1`–`QĐ5.2`, lưu voucher (`YCNV-05`) và tải lại bảng. |

---

### 5.3.26. Màn hình A-08: Tài khoản người dùng

#### a. Giao diện

![Hình 5.27: Màn hình A-08 Tài khoản người dùng](images/ch5-a08-tai-khoan-nguoi-dung.png)

_Hình 5.27: Màn hình A-08 Tài khoản người dùng_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.52: Mô tả các đối tượng trên màn hình A-08_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Nút `+ Tạo tài khoản Staff / Admin` & modal tạo tài khoản | Button / Modal Form | Vai trò chỉ chọn `STAFF` hoặc `ADMIN` (`QĐ1.2`); mật khẩu thỏa `QĐ1.1` | Khởi tạo tài khoản vận hành và quản trị |
| 2 | Bộ lọc (`Tìm kiếm theo Email hoặc Họ tên`, `Vai trò`) & nút `Tìm kiếm` | Textbox / Select / Button | Tùy chọn | Tìm kiếm và lọc người dùng theo vai trò |
| 3 | Bảng người dùng & nút `Khoá` / `Mở khoá` (kèm modal xác nhận) | Table / Button / Modal | Admin không thể tự khóa tài khoản của chính mình | Theo dõi tài khoản và khóa/mở khóa quyền truy cập |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.53: Danh sách biến cố và xử lý trên màn hình A-08_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Bấm `Tìm kiếm` hoặc chuyển trang | Truy vấn danh sách tài khoản khớp từ khóa và vai trò. |
| 2 | Lưu modal `+ Tạo tài khoản Staff / Admin` | Tạo tài khoản vận hành mới và tải lại bảng; báo lỗi nếu trùng email hoặc sai quy định mật khẩu. |
| 3 | Bấm `Khoá` / `Mở khoá` → xác nhận | Đổi trạng thái `ACTIVE` ↔ `LOCKED` (nếu khóa thì vô hiệu hóa phiên đang mở của tài khoản đó ở yêu cầu kế tiếp) và tải lại bảng. |

---

### 5.3.27. Màn hình A-09: Tham số hệ thống

#### a. Giao diện

![Hình 5.28: Màn hình A-09 Tham số hệ thống](images/ch5-a09-tham-so-he-thong.png)

_Hình 5.28: Màn hình A-09 Tham số hệ thống_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.54: Mô tả các đối tượng trên màn hình A-09_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Bảng `Bảng tham số hệ thống` | Table | Cố định 8 tham số (`BM14`, Bảng 2.15); chỉ cho phép sửa giá trị, không thêm/xóa khóa | Hiển thị tên, giá trị hiện tại, khoảng hợp lệ, mô tả, người sửa và thời điểm sửa gần nhất |
| 2 | Modal `Sửa tham số` (`Giá trị mới`, nút `Lưu giá trị mới`, `Huỷ`) | Modal Form | Bắt buộc nằm trong `[min, max]` của tham số và thỏa điều kiện nối chuyến tối thiểu < tối đa | Cập nhật động tham số quy định mà không khởi động lại ứng dụng |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.55: Danh sách biến cố và xử lý trên màn hình A-09_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Bấm `Sửa` trên một dòng tham số | Mở modal điền sẵn giá trị hiện tại kèm giới hạn `[min, max]` tương ứng. |
| 2 | Bấm `Lưu giá trị mới` | Kiểm tra khoảng hợp lệ tại client và máy chủ (mục 2.2.14); nếu hợp lệ thì lưu, làm mới bộ nhớ đệm tham số và tải lại bảng; nếu vi phạm (`SETTING_OUT_OF_RANGE`) thì báo lỗi trong modal. |

---

### 5.3.28. Màn hình A-10: Báo cáo

#### a. Giao diện

![Hình 5.29: Màn hình A-10 Báo cáo](images/ch5-a10-bao-cao.png)

_Hình 5.29: Màn hình A-10 Báo cáo_

#### b. Mô tả các đối tượng trên màn hình

_Bảng 5.56: Mô tả các đối tượng trên màn hình A-10_

| STT | Tên | Kiểu | Ràng buộc | Chức năng |
| :-: | --- | --- | --- | --- |
| 1 | Thanh tab (`Dòng tiền`, `Doanh số vé`, `Tỉ lệ lấp đầy`) | Tabs | Chọn 1 trong 3 loại báo cáo (`BM11`, `YCNV-11`) | Chuyển đổi góc nhìn thống kê kinh doanh |
| 2 | Bộ lọc `Từ ngày`, `Đến ngày` và `Nhóm theo` / `Lọc theo hãng bay` | Datepicker / Select | Mặc định 30 ngày gần nhất theo giờ Việt Nam; `Đến ngày ≥ Từ ngày` | Xác định kỳ báo cáo và cách gom nhóm (`DAY`/`MONTH`/`YEAR`, `AIRLINE`/`ROUTE` hoặc lọc hãng) |
| 3 | Thẻ tổng hợp & bảng số liệu chi tiết | KPI Cards / Table | Số liệu tính theo `QĐ11.1`–`QĐ11.3` | Hiển thị tổng thu, tổng hoàn, doanh thu ròng, số vé hoặc tỉ lệ lấp đầy từng chuyến |

#### c. Danh sách biến cố và xử lý tương ứng trên màn hình

_Bảng 5.57: Danh sách biến cố và xử lý trên màn hình A-10_

| STT | Biến cố | Xử lý |
| :-: | --- | --- |
| 1 | Tải trang, chuyển tab hoặc thay đổi bộ lọc ngày/nhóm/hãng | Tự động gọi truy vấn báo cáo tương ứng (`YCNV-11`) theo giờ Việt Nam và cập nhật các thẻ tổng hợp cùng bảng kết quả; báo lỗi nếu khoảng ngày không hợp lệ. |
