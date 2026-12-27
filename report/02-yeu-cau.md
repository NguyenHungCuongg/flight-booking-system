# Chương 2. Xác định và mô hình hóa yêu cầu phần mềm

## 2.1. Danh sách yêu cầu phần mềm

Các yêu cầu phần mềm của hệ thống SkyLine được phân thành ba nhóm:

1. **Yêu cầu nghiệp vụ:** các yêu cầu lưu trữ, tra cứu, tính toán và kết xuất, gắn với biểu mẫu (`BMx`) và quy định (`QĐx.y`), bảo đảm **tính đúng đắn** của hệ thống.
2. **Yêu cầu chất lượng:** tính tiến hóa, tính tiện dụng, tính hiệu quả và tính tương thích.
3. **Yêu cầu hệ thống:** tính an toàn và tính bảo mật.

**Quy ước ký hiệu trong chương:**

- `YCNV-xx`: mã yêu cầu nghiệp vụ; `BMx`: biểu mẫu thứ x; `QĐx.y`: quy định thứ y của yêu cầu thứ x.
- Mã màn hình: `C-xx` (Khách hàng), `S-xx` (Nhân viên), `A-xx` (Quản trị viên).
- Tên dạng `booking.hold_minutes` là tham số nghiệp vụ Admin cấu hình được (mục 2.1.2). Mã lỗi in hoa (ví dụ `SEATS_UNAVAILABLE`) đi kèm nghĩa tiếng Việt ngay cạnh.
- Trạng thái chính giữ nguyên tên hệ thống: Booking (`PENDING_PAYMENT` chờ thanh toán, `ISSUED` đã xuất vé, `EXPIRED` quá hạn, `CANCELLED` đã hủy, `REFUNDED` đã hoàn toàn bộ); Chiều bay (`ACTIVE`, `REFUNDED`); Chặng bay (`ACTIVE`, `PENDING_CHANGE` chờ thanh toán đổi, `CANCELLED`, `REPLACED` đã thay thế); Yêu cầu hoàn (`PENDING`, `APPROVED`, `REJECTED`, `COMPLETED`, nguồn `CUSTOMER`, `FLIGHT_CANCELLED`, `INVALID_PAYMENT`); Yêu cầu đổi (`PENDING_PAYMENT`, `COMPLETED`, `EXPIRED`, `CANCELLED`); Lượt thanh toán (`PENDING`, `SUCCESS`, `FAILED`); Chuyến bay (`SCHEDULED`, `CANCELLED`); Tài khoản (`ACTIVE`, `LOCKED`).

---

### 2.1.1. Yêu cầu nghiệp vụ

Hệ thống gồm 13 yêu cầu nghiệp vụ, tóm tắt trong Bảng 2.1:

_Bảng 2.1: Danh sách các yêu cầu nghiệp vụ của hệ thống_

| Mã YCNV     | Tên yêu cầu nghiệp vụ                                            | Phân loại          | Biểu mẫu liên quan                                | Quy định liên quan                       |
| :---------- | :--------------------------------------------------------------- | :----------------- | :------------------------------------------------ | :--------------------------------------- |
| **YCNV-01** | Tiếp nhận đăng ký tài khoản khách hàng                           | Lưu trữ            | BM1 (`C-04 Đăng ký`)                              | QĐ1.1, QĐ1.2                             |
| **YCNV-02** | Tiếp nhận thông tin sân bay                                      | Lưu trữ            | BM2 (`A-01 Sân bay`)                              | QĐ2.1, QĐ2.2                             |
| **YCNV-03** | Tiếp nhận thông tin hãng hàng không, gói giá và bảng giá hành lý | Lưu trữ            | BM3 (`A-02 Hãng bay`, `A-03 Chi tiết hãng`)       | QĐ3.1, QĐ3.2, QĐ3.3                      |
| **YCNV-04** | Lập lịch chuyến bay                                              | Lưu trữ            | BM4 (`A-05 Tạo chuyến`)                           | QĐ4.1, QĐ4.2, QĐ4.3, QĐ4.4               |
| **YCNV-05** | Tiếp nhận mã giảm giá (voucher)                                  | Lưu trữ            | BM5 (`A-07 Voucher`)                              | QĐ5.1, QĐ5.2, QĐ5.3                      |
| **YCNV-06** | Tra cứu chuyến bay                                               | Tra cứu            | BM6 (`C-01 Tìm chuyến`, `C-02 Kết quả tìm kiếm`)  | QĐ6.1, QĐ6.2, QĐ6.3, QĐ6.4, QĐ6.5        |
| **YCNV-07** | Tiếp nhận đặt vé và giữ chỗ                                      | Lưu trữ, Tính toán | BM7 (`C-07 Đặt vé`)                               | QĐ7.1, QĐ7.2, QĐ7.3, QĐ7.4, QĐ7.5, QĐ7.6 |
| **YCNV-08** | Thanh toán và xuất vé điện tử                                    | Lưu trữ, Tính toán | BM8 (`C-09 Chi tiết booking`)                     | QĐ8.1, QĐ8.2, QĐ8.3, QĐ8.4               |
| **YCNV-09** | Tiếp nhận và xử lý yêu cầu hoàn vé                               | Lưu trữ, Tính toán | BM9 (`C-10 Hoàn vé`, `S-04 Chi tiết yêu cầu hoàn`) | QĐ9.1, QĐ9.2, QĐ9.3, QĐ9.4, QĐ9.5, QĐ9.6 |
| **YCNV-10** | Đổi lịch trình chuyến bay                                        | Lưu trữ, Tính toán | BM10 (`C-11 Đổi chuyến`)                          | QĐ10.1, QĐ10.2, QĐ10.3, QĐ10.4, QĐ10.5   |
| **YCNV-11** | Lập báo cáo doanh thu và dòng tiền                               | Kết xuất           | BM11 (`A-10 Báo cáo`)                             | QĐ11.1, QĐ11.2, QĐ11.3                   |
| **YCNV-12** | Tra cứu booking                                                  | Tra cứu            | BM12 (`C-08 Booking của tôi`, `S-01 Tra cứu booking`) | QĐ12.1, QĐ12.2                       |
| **YCNV-13** | Hủy chuyến bay                                                   | Lưu trữ            | BM13 (`A-06 Chi tiết chuyến`)                     | QĐ13.1, QĐ13.2                           |

Dưới đây là đặc tả ngắn gọn người thực hiện, thời điểm, cách thức và các quy định chi tiết (`QĐx.y`) của từng yêu cầu; biểu mẫu và luồng xử lý chi tiết được mô hình hóa ở mục 2.2.

#### 1. YCNV-01: Tiếp nhận đăng ký tài khoản khách hàng

- **Biểu mẫu, tác nhân & thời điểm:** BM1 (`C-04 Đăng ký`); do khách chưa có tài khoản thực hiện trước khi đặt vé. Hệ thống kiểm tra hợp lệ, băm mật khẩu một chiều, lưu tài khoản và đăng nhập tự động.
- **Quy định liên quan:**
  - `QĐ1.1`: Email là định danh đăng nhập, duy nhất, không phân biệt hoa thường; mật khẩu tối thiểu 8 ký tự, gồm cả chữ và số.
  - `QĐ1.2`: Tài khoản tự đăng ký mặc định vai trò `CUSTOMER` và trạng thái `ACTIVE`; tài khoản `STAFF` và `ADMIN` do Admin tạo.

#### 2. YCNV-02: Tiếp nhận thông tin sân bay

- **Biểu mẫu, tác nhân & thời điểm:** BM2 (`A-01 Sân bay`); do `ADMIN` thực hiện ở bước đầu chuẩn bị dữ liệu danh mục trước khi lập lịch bay.
- **Quy định liên quan:**
  - `QĐ2.1`: Mã sân bay là mã IATA gồm 3 chữ cái in hoa, duy nhất (ví dụ `SGN`, `HAN`); mã quốc gia chuẩn ISO 3166-1 alpha-2 gồm 2 chữ cái (ví dụ `VN`); múi giờ theo chuẩn IANA (ví dụ `Asia/Ho_Chi_Minh`).
  - `QĐ2.2`: Sân bay đã được chuyến bay tham chiếu không thể xóa mà chỉ ngừng kích hoạt; sân bay ngừng kích hoạt không chọn được khi tạo chuyến mới, các chuyến cũ vẫn hoạt động bình thường.

#### 3. YCNV-03: Tiếp nhận thông tin hãng hàng không, gói giá và bảng giá hành lý

- **Biểu mẫu, tác nhân & thời điểm:** BM3 (`A-02 Hãng bay`, `A-03 Chi tiết hãng`); do `ADMIN` thực hiện sau khi có sân bay và trước khi lập lịch bay, gồm khai báo hãng bay, gói giá dịch vụ và các mức hành lý ký gửi mua thêm.
- **Quy định liên quan:**
  - `QĐ3.1`: Mã hãng bay là mã IATA 2 ký tự, duy nhất (ví dụ `VN`, `VJ`); mã tiền tố số vé gồm đúng 3 chữ số, duy nhất (ví dụ `738`).
  - `QĐ3.2`: Trong cùng một hãng, tên gói giá không trùng nhau và mức kg hành lý không trùng nhau.
  - `QĐ3.3`: Gói giá và mức hành lý đã tham chiếu chỉ ngừng kích hoạt, không xóa được; cập nhật gói giá không ảnh hưởng booking cũ nhờ lưu bản chụp (snapshot) tại lúc giữ chỗ.

#### 4. YCNV-04: Lập lịch chuyến bay

- **Biểu mẫu, tác nhân & thời điểm:** BM4 (`A-05 Tạo chuyến`); do `ADMIN` thực hiện (tạo chuyến đơn lẻ hoặc hàng loạt theo khoảng ngày và thứ trong tuần) sau khi đã có danh mục sân bay, hãng bay và gói giá.
- **Quy định liên quan:**
  - `QĐ4.1`: Số hiệu chuyến gồm mã hãng và 1–4 chữ số (ví dụ `VN213`); giờ cất cánh/hạ cánh nhập theo giờ địa phương sân bay, lưu dạng thời điểm tuyệt đối; giờ hạ cánh sau giờ cất cánh; sân bay đi khác sân bay đến; không trùng tổ hợp (hãng, số hiệu, giờ cất cánh).
  - `QĐ4.2`: Mỗi chuyến có ít nhất một hạng ghế; mỗi giá bán thuộc một gói giá của đúng hãng khai thác và hạng ghế của gói giá có mặt trên chuyến.
  - `QĐ4.3`: Tạo hàng loạt tối đa trong khoảng 180 ngày; mỗi ngày rơi vào các thứ đã chọn tạo một chuyến (ngày trùng theo `QĐ4.1` thì bỏ qua); giờ hạ cánh = giờ cất cánh + thời lượng bay.
  - `QĐ4.4`: Không cho phép chọn sân bay hoặc hãng đã ngừng kích hoạt khi tạo chuyến mới.

#### 5. YCNV-05: Tiếp nhận mã giảm giá (voucher)

- **Biểu mẫu, tác nhân & thời điểm:** BM5 (`A-07 Voucher`); do `ADMIN` thực hiện trước các chương trình khuyến mại.
- **Quy định liên quan:**
  - `QĐ5.1`: Mã voucher duy nhất, không sửa sau khi tạo; hiệu lực theo nửa khoảng `[thời điểm bắt đầu, thời điểm kết thúc)`, kết thúc phải sau bắt đầu.
  - `QĐ5.2`: Loại `PERCENT` giảm theo % tạm tính (làm tròn xuống đến đồng, chặn bởi mức giảm tối đa nếu có); loại `FIXED` giảm số tiền cố định; mức giảm không vượt quá tạm tính.
  - `QĐ5.3`: Voucher chỉ hợp lệ khi đang kích hoạt, trong thời hạn, còn lượt dùng, tạm tính đạt mức tối thiểu và tài khoản chưa có booking nào dùng voucher đó ở trạng thái `PENDING_PAYMENT`, `ISSUED` hoặc `REFUNDED`; mỗi booking dùng tối đa một voucher (kiểm tra khi đặt vé ở `YCNV-07`).

#### 6. YCNV-06: Tra cứu chuyến bay

- **Biểu mẫu, tác nhân & thời điểm:** BM6 (`C-01 Tìm chuyến`, `C-02 Kết quả tìm kiếm`); mọi người dùng (kể cả chưa đăng nhập) thực hiện bất kỳ lúc nào. Hành trình khứ hồi chọn chiều đi trước rồi tìm chiều về; lọc và sắp xếp thực hiện phía giao diện.
- **Quy định liên quan:**
  - `QĐ6.1`: Chỉ mở bán chuyến `SCHEDULED` cất cánh sau hiện tại ít nhất `booking.min_hours_before_departure` giờ (mặc định 3), áp dụng cho chặng đầu mỗi chiều.
  - `QĐ6.2`: Mỗi chiều gồm 1 chặng (bay thẳng) hoặc 2 chặng (nối chuyến, 1 điểm dừng); hai chặng nối cùng hãng, sân bay đến chặng 1 là sân bay đi chặng 2, thời gian nối trong `[search.min_connection_minutes, search.max_connection_minutes]` phút (mặc định 60–720).
  - `QĐ6.3`: Chiều về đi ngược tuyến chiều đi và cất cánh sau giờ hạ cánh chặng cuối chiều đi; hai chiều độc lập về hãng và gói giá.
  - `QĐ6.4`: Mỗi chiều chọn đúng một gói giá đang kích hoạt của hãng và có mở bán trên mọi chặng; mỗi chặng còn tối thiểu `(người lớn + trẻ em)` ghế ở hạng ghế của gói giá.
  - `QĐ6.5`: Tối thiểu 1 người lớn; số em bé ≤ số người lớn; số khách chiếm ghế ≤ `booking.max_seated_passengers` (mặc định 9). Giá trẻ em và em bé bằng `pricing.child_percent` (90%) và `pricing.infant_percent` (10%) giá người lớn, làm tròn đến đồng (half-up).

#### 7. YCNV-07: Tiếp nhận đặt vé và giữ chỗ

- **Biểu mẫu, tác nhân & thời điểm:** BM7 (`C-07 Đặt vé`); do `CUSTOMER` thực hiện sau khi chọn hành trình ở `C-02`. Khi thay đổi dữ liệu, hệ thống báo giá trực tiếp mà chưa giữ ghế; khi khách xác nhận giữ chỗ, hệ thống trừ ghế và tạo booking.
- **Quy định liên quan:**
  - `QĐ7.1`: Loại khách xác định theo tuổi tròn năm tại ngày cất cánh chặng đầu chiều đi: `ADULT` (≥ 12 tuổi), `CHILD` (2 đến < 12 tuổi), `INFANT` (< 2 tuổi), khớp khai báo và giới hạn số khách ở `QĐ6.5`.
  - `QĐ7.2`: Họ và tên đệm + tên in hoa không dấu (`A–Z`, mỗi phần 1–50 ký tự). Nếu có chặng quốc tế, bắt buộc khai quốc tịch, số hộ chiếu (6–20 ký tự in hoa/số) và ngày hết hạn còn tối thiểu 6 tháng từ ngày cất cánh chặng cuối. Thông tin liên hệ gồm họ tên, email và điện thoại (9–15 chữ số, có thể có `+` ở đầu).
  - `QĐ7.3`: Giá người lớn của chiều = tổng giá người lớn các chặng; giá từng khách tính theo `QĐ6.5`. Hành lý mua thêm chọn tối đa một mức mỗi khách trên mỗi chiều (chỉ `ADULT` và `CHILD`). Tạm tính = tổng giá vé + tổng hành lý; Tổng thanh toán = tạm tính − mức giảm voucher.
  - `QĐ7.4`: Khi giữ chỗ, chốt bản chụp (snapshot) giá người lớn từng chặng, giá từng vé, giá hành lý và quy định gói giá; thay đổi danh mục sau đó không ảnh hưởng booking đã tạo.
  - `QĐ7.5`: Giữ chỗ trừ ghế ngay; booking trạng thái `PENDING_PAYMENT`, hạn giữ chỗ = thời điểm tạo + `booking.hold_minutes` phút (mặc định 15). Mã đặt chỗ 6 ký tự in hoa/số (bỏ `0`, `O`, `1`, `I`), duy nhất. Tổng thanh toán bằng 0 thì xuất vé ngay.
  - `QĐ7.6`: Voucher thỏa `QĐ5.3`, giảm theo `QĐ5.2`, trừ lượt ngay khi giữ chỗ; mức giảm phân bổ theo tỉ lệ tạm tính từng chiều (làm tròn xuống, chiều cuối nhận phần dư).

#### 8. YCNV-08: Thanh toán và xuất vé điện tử

- **Biểu mẫu, tác nhân & thời điểm:** BM8 (`C-09 Chi tiết booking`, cổng thanh toán VNPay); do `CUSTOMER` thực hiện trong hạn giữ chỗ và VNPay phản hồi qua IPN (gọi thẳng máy chủ) cùng Return URL (chuyển trình duyệt về).
- **Quy định liên quan:**
  - `QĐ8.1`: Chỉ tạo lượt thu khi booking đang `PENDING_PAYMENT` và còn hạn giữ chỗ; liên kết thanh toán hết hạn cùng lúc hạn giữ chỗ; khách được thử lại nhiều lần trong thời hạn.
  - `QĐ8.2`: Thanh toán thành công khi chữ ký VNPay hợp lệ, số tiền khớp, `vnp_ResponseCode` và `vnp_TransactionStatus` đều bằng `00`; mỗi lượt thu chỉ xử lý kết quả một lần.
  - `QĐ8.3`: Booking `PENDING_PAYMENT` thanh toán thành công chuyển `ISSUED`; mỗi hành khách trên mỗi chặng nhận số vé 13 chữ số (3 chữ số tiền tố hãng + 10 chữ số tăng dần toàn hệ thống); gửi email vé điện tử tới email liên hệ.
  - `QĐ8.4`: Thanh toán thành công nhưng booking (hoặc yêu cầu đổi) không còn chờ thanh toán thì hệ thống tự tạo yêu cầu hoàn 100% nguồn `INVALID_PAYMENT`.

#### 9. YCNV-09: Tiếp nhận và xử lý yêu cầu hoàn vé

- **Biểu mẫu, tác nhân & thời điểm:** BM9 (`C-10 Hoàn vé`, `S-03 Yêu cầu hoàn`, `S-04 Chi tiết yêu cầu hoàn`); `CUSTOMER` gửi yêu cầu trước giờ cất cánh tối thiểu `aftersales.min_hours_before_departure` giờ, `STAFF`/`ADMIN` xử lý theo hàng đợi cũ nhất trước.
- **Quy định liên quan:**
  - `QĐ9.1`: Hoàn theo đơn vị chiều cho toàn bộ hành khách; điều kiện: booking `ISSUED`, chiều `ACTIVE`, chặng đầu cất cánh sau hiện tại ≥ `aftersales.min_hours_before_departure` giờ (mặc định 24), không có yêu cầu hoàn/đổi đang mở trên chiều và gói giá cho phép hoàn.
  - `QĐ9.2`: Giá trị chiều = tổng giá vé chặng `ACTIVE` + hành lý chiều − mức giảm phân bổ (tối thiểu 0). Phí hoàn = phí gói giá (snapshot) × số khách chiếm ghế (em bé miễn phí). Số tiền hoàn = $\max(0, \text{giá trị chiều} - \text{phí hoàn})$, chốt lúc gửi yêu cầu.
  - `QĐ9.3`: Khi Staff duyệt: chiều chuyển `REFUNDED`, các chặng chuyển `CANCELLED` và trả ghế ngay; hoàn tiền qua VNPay phân bổ vào các lượt thu thành công (mới nhất trước, không vượt phần chưa hoàn); hoàn đủ thì yêu cầu chuyển `COMPLETED`; mọi chiều đều `REFUNDED` thì booking chuyển `REFUNDED`.
  - `QĐ9.4`: Staff từ chối bắt buộc nhập lý do; yêu cầu chuyển `REJECTED`, booking giữ nguyên.
  - `QĐ9.5`: Lỗi cổng thanh toán thì yêu cầu giữ `APPROVED` kèm lỗi gần nhất; Staff thử lại phần còn thiếu hoặc xác nhận hoàn thủ công (bắt buộc ghi chú).
  - `QĐ9.6`: Yêu cầu hệ thống tạo (`FLIGHT_CANCELLED`, `INVALID_PAYMENT`) có phí bằng 0, không bị ràng buộc bởi `QĐ9.1` và không thể từ chối; nguồn `INVALID_PAYMENT` hoàn phần chưa hoàn của đúng lượt thu đó và không đổi trạng thái booking.

#### 10. YCNV-10: Đổi lịch trình chuyến bay

- **Biểu mẫu, tác nhân & thời điểm:** BM10 (`C-11 Đổi chuyến`); do `CUSTOMER` thực hiện trước giờ cất cánh tối thiểu `aftersales.min_hours_before_departure` giờ.
- **Quy định liên quan:**
  - `QĐ10.1`: Đổi theo đơn vị chiều, điều kiện như `QĐ9.1` nhưng yêu cầu gói giá cho phép đổi.
  - `QĐ10.2`: Hành trình mới cùng sân bay đi/đến, cùng hãng, cùng gói giá, thỏa `QĐ6.1`, `QĐ6.2`, đủ ghế `QĐ6.4` và giữ đúng thứ tự `QĐ6.3` với chiều còn lại (nếu `ACTIVE`).
  - `QĐ10.3`: Số tiền phải trả = phí đổi (mức phí snapshot × số khách chiếm ghế, em bé miễn phí) + $\max(0, \text{tổng giá vé mới} - \text{tổng giá vé hiện tại})$; chuyến mới rẻ hơn không hoàn chênh lệch.
  - `QĐ10.4`: Khi xác nhận đổi, giữ ghế chuyến mới ở trạng thái `PENDING_CHANGE`, hạn thanh toán = thời điểm xác nhận + `booking.hold_minutes` phút; số tiền bằng 0 thì hoàn tất ngay.
  - `QĐ10.5`: Thanh toán xong thì chặng cũ chuyển `REPLACED` (trả ghế), chặng mới chuyển `ACTIVE` và cấp số vé mới; giữ nguyên hành lý và mức giảm phân bổ. Quá hạn thanh toán (kèm 5 phút chờ) thì yêu cầu đổi chuyển `EXPIRED`, chặng mới chuyển `CANCELLED` và trả ghế.

#### 11. YCNV-11: Lập báo cáo doanh thu và dòng tiền

- **Biểu mẫu, tác nhân & thời điểm:** BM11 (`A-10 Báo cáo`); do `ADMIN` thực hiện định kỳ cuối ngày/tháng/quý/năm hoặc đột xuất để đối soát và đánh giá hiệu quả khai thác.
- **Quy định liên quan:**
  - `QĐ11.1`: Dòng tiền tính theo thời điểm hoàn tất giao dịch (giờ Việt Nam), nhóm theo ngày/tháng/năm: Tổng thu (lượt thu thành công), Tổng hoàn (lượt hoàn thành công kể cả thủ công), Doanh thu ròng = Tổng thu − Tổng hoàn.
  - `QĐ11.2`: Doanh số vé tính số vé và tổng giá vé của các vé đã xuất trong kỳ thuộc chặng `ACTIVE`, nhóm theo hãng hoặc theo tuyến bay.
  - `QĐ11.3`: Tỉ lệ lấp đầy của chuyến `SCHEDULED` cất cánh trong kỳ = $(\text{tổng ghế} - \text{ghế còn}) / \text{tổng ghế}$ (tính cả ghế đang giữ chỗ), lọc được theo hãng.

#### 12. YCNV-12: Tra cứu booking

- **Biểu mẫu, tác nhân & thời điểm:** BM12 (`C-08 Booking của tôi`, `C-09 Chi tiết booking`, `S-01 Tra cứu booking`, `S-02 Chi tiết booking`); khách tra cứu booking cá nhân, nhân viên và quản trị viên tra cứu mọi booking khi hỗ trợ.
- **Quy định liên quan:**
  - `QĐ12.1`: `CUSTOMER` chỉ xem/thao tác booking của mình (mở mã của người khác báo không tìm thấy `RESOURCE_NOT_FOUND`); `STAFF` và `ADMIN` xem được mọi booking.
  - `QĐ12.2`: Danh sách sắp xếp mới nhất trước, lọc theo trạng thái, phân trang; Staff tìm theo mã đặt chỗ, email hoặc số điện thoại liên hệ; chi tiết hiển thị đầy đủ hành trình, hành khách, vé, hành lý, thanh toán và hậu mãi (Staff xem thêm tài khoản đặt).

#### 13. YCNV-13: Hủy chuyến bay

- **Biểu mẫu, tác nhân & thời điểm:** BM13 (`A-06 Chi tiết chuyến`); do `ADMIN` thực hiện khi hãng hủy chuyến trước giờ cất cánh.
- **Quy định liên quan:**
  - `QĐ13.1`: Chỉ hủy chuyến chưa cất cánh và chưa hủy; yêu cầu xác nhận hai bước và không đảo ngược được.
  - `QĐ13.2`: Hủy chuyến đồng thời thực hiện 4 việc: **(a)** hủy booking `PENDING_PAYMENT` có chặng trên chuyến, trả ghế và lượt voucher; **(b)** hủy yêu cầu đổi `PENDING_PAYMENT` liên quan và trả ghế chặng mới; **(c)** tạo yêu cầu hoàn 100% nguồn `FLIGHT_CANCELLED` (phí 0) cho mỗi chiều `ACTIVE` của booking `ISSUED` bị ảnh hưởng (nếu đã có yêu cầu `PENDING` của khách thì chuyển nguồn sang `FLIGHT_CANCELLED`, phí 0 và tính lại tiền); **(d)** gửi email thông báo cho các booking ở (c).

---

### 2.1.2. Yêu cầu chất lượng

#### 1. Tính tiến hóa

- **Thay đổi quy định qua tham số động:** Admin điều chỉnh trực tiếp 8 tham số nghiệp vụ tại màn hình `A-09 Tham số hệ thống` (trong khoảng hợp lệ, không cần sửa mã nguồn; chi tiết tại Bảng 2.15): `booking.hold_minutes` (5–60 phút, mặc định 15), `booking.min_hours_before_departure` (0–72 giờ, mặc định 3), `booking.max_seated_passengers` (1–9, mặc định 9), `pricing.child_percent` (0–100%, mặc định 90), `pricing.infant_percent` (0–100%, mặc định 10), `aftersales.min_hours_before_departure` (0–168 giờ, mặc định 24), `search.min_connection_minutes` (30–600 phút, mặc định 60) và `search.max_connection_minutes` (60–1440 phút, mặc định 720, luôn lớn hơn mức tối thiểu).
- **Nguyên tắc hiệu lực:** Giá trị tham số mới chỉ áp dụng cho giao dịch phát sinh sau thời điểm cập nhật; booking cũ giữ nguyên giá và quy định đã snapshot (`QĐ7.4`).
- **Quản trị danh mục và khả năng bảo trì:** Admin tự thêm/sửa/ngừng kích hoạt sân bay, hãng bay, gói giá, hành lý và voucher qua giao diện; hệ thống tổ chức phân tách theo module rõ ranh giới và quản lý phiên bản thay đổi lược đồ cơ sở dữ liệu nhất quán.

#### 2. Tính tiện dụng

- **Tìm kiếm và đặt vé thuận tiện:** Gợi ý sân bay theo mã IATA, tên hoặc thành phố; đặt vé khứ hồi 2 bước có tóm tắt chiều đi; lọc và sắp xếp kết quả trực tiếp trên trình duyệt; báo giá và kiểm tra hợp lệ tức thời ở `C-07`, báo lỗi chi tiết theo từng trường.
- **Hiển thị theo ngữ cảnh và ngôn ngữ:** `C-09` chỉ bật các thao tác hợp lệ với trạng thái hiện tại và đếm ngược hạn giữ chỗ; toàn bộ giao diện và email sử dụng tiếng Việt.
- **Thiết kế thích ứng (Responsive Web Design):** Hiển thị và thao tác tối ưu trên ba nhóm kích thước màn hình: máy tính để bàn (≥ 1024px), máy tính bảng (768–1023px) và điện thoại (375–767px).

#### 3. Tính hiệu quả

- **Thời gian đáp ứng:** Với tập dữ liệu mẫu (khoảng 30 sân bay, 1.200 chuyến bay), 95% lượt tìm kiếm phản hồi dưới 1 giây (p95) và 95% các tác vụ khác phản hồi dưới 500 ms.
- **Tối ưu thao tác dữ liệu và tác vụ nền:** Trừ và trả ghế thực hiện nguyên tử trực tiếp ở cơ sở dữ liệu; đánh chỉ mục cho các truy vấn tra cứu chuyến bay, giải phóng giữ chỗ quá hạn và tổng hợp báo cáo; gửi email bất đồng bộ không làm chậm hay hỏng giao dịch nghiệp vụ; lưu đệm (cache) các tham số hệ thống và làm mới ngay khi Admin cập nhật.

#### 4. Tính tương thích

- **Dịch vụ bên ngoài:** Tích hợp cổng thanh toán VNPay phiên bản 2.1.0 (sandbox) hỗ trợ tạo liên kết thanh toán, nhận phản hồi IPN/Return URL và gọi hoàn tiền qua Refund API với chữ ký HMAC-SHA512; gửi thư điện tử qua chuẩn SMTP.
- **Chuẩn thời gian và tiền tệ:** Thời điểm lưu chuẩn UTC, hiển thị giờ địa phương sân bay, báo cáo tính theo giờ Việt Nam; tiền tệ dùng duy nhất VND kiểu số nguyên.
- **Môi trường triển khai và thiết bị:** Đóng gói triển khai đồng bộ toàn hệ thống có cơ chế kiểm tra trạng thái sẵn sàng; tương thích các trình duyệt phổ biến (Chrome, Edge, Firefox 120+, Safari 17+) trên Windows 10/11, macOS, iOS 17+ và Android 13+.

---

### 2.1.3. Yêu cầu hệ thống

#### 1. Tính an toàn

- **Đúng đắn dưới tải đồng thời:** Bảo đảm ba bất biến cốt lõi ngay cả khi nhiều yêu cầu chạy song song: (1) không bán vượt số ghế khả dụng (thiếu ghế ở bất kỳ chặng nào sẽ hủy giao dịch và báo `SEATS_UNAVAILABLE`); (2) không xuất trùng số vé điện tử (mỗi lượt thu chỉ xử lý một lần, số vé duy nhất); (3) không hoàn vượt tổng số tiền đã thu.
- **Toàn vẹn dữ liệu và chống khóa chết:** Thực thi các ràng buộc khóa ngoại, miền giá trị và tính duy nhất ngay tại cơ sở dữ liệu; áp dụng thứ tự khóa nhất quán giữa các bảng để tránh khóa chết (deadlock) và tự thử lại tối đa 3 lần khi phát sinh tranh chấp.
- **Tự động giải phóng giữ chỗ quá hạn:** Tiến trình định kỳ tự chuyển các booking và yêu cầu đổi quá hạn thanh toán (sau 5 phút chờ) sang `EXPIRED`, đồng thời trả ghế và lượt voucher.

#### 2. Tính bảo mật

- **Xác thực và phiên đăng nhập:** Mật khẩu băm một chiều, không ghi thông tin nhạy cảm vào nhật ký hệ thống; phiên lưu phía máy chủ kèm cookie `HttpOnly`, `SameSite=Lax` (bật `Secure` trên HTTPS), hết hạn sau 30 phút không hoạt động; đăng nhập sai chỉ trả thông báo chung không tiết lộ sự tồn tại của email.
- **Chống giả mạo và phân quyền:** Áp dụng cơ chế chống CSRF cho mọi thao tác thay đổi dữ liệu; kiểm tra vai trò (`ADMIN` kế thừa quyền `STAFF`) và quyền sở hữu booking ở phía máy chủ (`CUSTOMER` truy cập booking người khác nhận `RESOURCE_NOT_FOUND`).
- **Quản lý tài khoản và tích hợp an toàn:** Khóa tài khoản có hiệu lực ngay ở yêu cầu kế tiếp (Admin không tự khóa mình); liên kết đặt lại mật khẩu dùng một lần và hết hạn sau 30 phút; xác thực chữ ký HMAC-SHA512 cho mọi phản hồi từ VNPay; mọi khóa bí mật và thông tin kết nối quản lý qua biến môi trường.

---

## 2.2. Mô hình hóa các yêu cầu phần mềm

Phần này mô hình hóa 13 yêu cầu nghiệp vụ và yêu cầu thay đổi quy định bằng sơ đồ luồng dữ liệu (Data Flow Diagram - DFD).

### Sơ đồ phối hợp tổng quát giữa các yêu cầu nghiệp vụ

Hình 2.1 thể hiện các vai trò người dùng, 14 xử lý chính và các hệ thống bên ngoài trao đổi dữ liệu (`ADMIN` kế thừa toàn bộ quyền của `STAFF` nên không vẽ lặp lại).

```mermaid
flowchart TB
    subgraph USERS["Vai trò người dùng"]
        U_GUEST["Khách chưa đăng nhập"]
        U_CUST["Khách hàng (CUSTOMER)"]
        U_STAFF["Nhân viên (STAFF)"]
        U_ADMIN["Quản trị viên (ADMIN)"]
    end

    subgraph PROCESSES["Các xử lý nghiệp vụ"]
        P1(("1. Đăng ký tài khoản"))
        P2(("2. Tiếp nhận sân bay"))
        P3(("3. Tiếp nhận hãng và gói giá"))
        P4(("4. Lập lịch chuyến bay"))
        P5(("5. Tiếp nhận voucher"))
        P6(("6. Tra cứu chuyến bay"))
        P7(("7. Đặt vé và giữ chỗ"))
        P8(("8. Thanh toán và xuất vé"))
        P9(("9. Hoàn vé"))
        P10(("10. Đổi lịch trình"))
        P11(("11. Lập báo cáo"))
        P12(("12. Tra cứu booking"))
        P13(("13. Hủy chuyến bay"))
        P14(("14. Thay đổi quy định"))
    end

    DB[("Cơ sở dữ liệu")]
    VNP["Cổng thanh toán VNPay"]
    SMTP["Máy chủ email (SMTP)"]

    U_GUEST --> P1
    U_GUEST --> P6
    U_CUST --> P6
    U_CUST --> P7
    U_CUST --> P8
    U_CUST --> P9
    U_CUST --> P10
    U_CUST --> P12
    U_STAFF --> P6
    U_STAFF --> P9
    U_STAFF --> P12
    U_ADMIN --> P2
    U_ADMIN --> P3
    U_ADMIN --> P4
    U_ADMIN --> P5
    U_ADMIN --> P11
    U_ADMIN --> P13
    U_ADMIN --> P14

    P1 <--> DB
    P2 <--> DB
    P3 <--> DB
    P4 <--> DB
    P5 <--> DB
    P6 <--> DB
    P7 <--> DB
    P8 <--> DB
    P9 <--> DB
    P10 <--> DB
    P11 <--> DB
    P12 <--> DB
    P13 <--> DB
    P14 <--> DB

    P8 <--> VNP
    P9 <--> VNP
    P10 <--> VNP
    P8 --> SMTP
    P9 --> SMTP
    P10 --> SMTP
    P13 --> SMTP
```

_Hình 2.1: Sơ đồ phối hợp tổng quát giữa các yêu cầu nghiệp vụ_

---

### 2.2.1. Yêu cầu 1: Tiếp nhận đăng ký tài khoản khách hàng

#### 1. Biểu mẫu và quy định liên quan

- **Biểu mẫu:** BM1 - Phiếu đăng ký tài khoản (`C-04 Đăng ký`). **Quy định:** `QĐ1.1`, `QĐ1.2` (mục 2.1.1).

_Bảng 2.2: Các trường dữ liệu của biểu mẫu BM1 (Đăng ký tài khoản)_

| STT | Tên trường | Kiểu dữ liệu  | Bắt buộc | Ràng buộc / Ý nghĩa                                 |
| :-: | :--------- | :------------ | :------: | :-------------------------------------------------- |
|  1  | `email`    | Chuỗi (≤ 255) |    Có    | Định dạng email, lưu chữ thường, duy nhất           |
|  2  | `password` | Chuỗi         |    Có    | ≥ 8 ký tự (≤ 72 byte), có cả chữ và số              |
|  3  | `fullName` | Chuỗi (≤ 100) |    Có    | Họ và tên khách hàng                                |
|  4  | `phone`    | Chuỗi (≤ 20)  |    Có    | Số điện thoại liên hệ                               |

#### 2. Sơ đồ luồng dữ liệu

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Tiếp nhận đăng ký tài khoản"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

_Hình 2.2: Sơ đồ luồng dữ liệu cho yêu cầu Tiếp nhận đăng ký tài khoản khách hàng_

#### 3. Mô tả các luồng dữ liệu

- **D1:** Email, mật khẩu, họ tên, số điện thoại. | **D2, D5:** Không có.
- **D3:** Danh sách email đã đăng ký.
- **D4:** Email (chữ thường), mật khẩu đã băm, họ tên, số điện thoại, vai trò `CUSTOMER`, trạng thái `ACTIVE`.
- **D6:** Thông tin tài khoản vừa tạo kèm phiên đăng nhập, hoặc thông báo lỗi (trường không hợp lệ / `EMAIL_ALREADY_USED`).

#### 4. Thuật toán

- **B1:** Nhận D1 từ người dùng; kết nối CSDL và đọc D3.
- **B2:** Kiểm tra định dạng, quy tắc mật khẩu và tính duy nhất của email (chữ thường) so với D3 theo `QĐ1.1`; vi phạm thì đến B5.
- **B3:** Băm mật khẩu một chiều, gán `CUSTOMER` và `ACTIVE` theo `QĐ1.2`; lưu D4 xuống CSDL.
- **B4:** Khởi tạo phiên đăng nhập, trả D6 thành công. Đến B6.
- **B5:** Trả D6 thông báo lỗi.
- **B6:** Đóng kết nối CSDL và kết thúc.

---

### 2.2.2. Yêu cầu 2: Tiếp nhận thông tin sân bay

#### 1. Biểu mẫu và quy định liên quan

- **Biểu mẫu:** BM2 - Phiếu thông tin sân bay (`A-01 Sân bay`). **Quy định:** `QĐ2.1`, `QĐ2.2` (mục 2.1.1; `QĐ2.2` áp dụng khi xóa/ngừng kích hoạt sân bay).

_Bảng 2.3: Các trường dữ liệu của biểu mẫu BM2 (Thông tin sân bay)_

| STT | Tên trường    | Kiểu dữ liệu  | Bắt buộc | Ràng buộc / Ý nghĩa                                    |
| :-: | :------------ | :------------ | :------: | :----------------------------------------------------- |
|  1  | `code`        | Chuỗi 3 ký tự |    Có    | Mã IATA (3 chữ in hoa), duy nhất, không sửa sau tạo    |
|  2  | `name`        | Chuỗi (≤ 100) |    Có    | Tên sân bay                                            |
|  3  | `city`        | Chuỗi (≤ 100) |    Có    | Thành phố                                              |
|  4  | `countryCode` | Chuỗi 2 ký tự |    Có    | Mã quốc gia chuẩn ISO 3166-1 alpha-2 (ví dụ `VN`)      |
|  5  | `timezone`    | Chuỗi (≤ 50)  |    Có    | Múi giờ IANA theo vùng (ví dụ `Asia/Ho_Chi_Minh`)      |
|  6  | `active`      | Boolean       |    Có    | Trạng thái kích hoạt                                   |

#### 2. Sơ đồ luồng dữ liệu

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Tiếp nhận thông tin sân bay"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

_Hình 2.3: Sơ đồ luồng dữ liệu cho yêu cầu Tiếp nhận thông tin sân bay_

#### 3. Mô tả các luồng dữ liệu

- **D1:** Mã IATA, tên sân bay, thành phố, mã quốc gia, múi giờ, trạng thái kích hoạt. | **D2, D5:** Không có.
- **D3:** Danh sách mã sân bay hiện có. | **D4:** D1.
- **D6:** Thông tin sân bay vừa tạo, hoặc thông báo lỗi định dạng / trùng mã sân bay.

#### 4. Thuật toán

- **B1:** Nhận D1; kết nối CSDL và đọc D3.
- **B2:** Kiểm tra mã IATA, mã quốc gia, múi giờ và tính duy nhất so với D3 theo `QĐ2.1`; vi phạm thì đến B5.
- **B3:** Lưu D4 xuống CSDL.
- **B4:** Trả D6 thông tin sân bay vừa tạo. Đến B6.
- **B5:** Trả D6 thông báo lỗi.
- **B6:** Đóng kết nối CSDL và kết thúc.

---

### 2.2.3. Yêu cầu 3: Tiếp nhận thông tin hãng hàng không, gói giá và bảng giá hành lý

#### 1. Biểu mẫu và quy định liên quan

- **Biểu mẫu:** BM3 - Phiếu thông tin hãng hàng không và dịch vụ (`A-02 Hãng bay`, `A-03 Chi tiết hãng`, gồm 3 nhóm trường theo tiền tố). **Quy định:** `QĐ3.1`, `QĐ3.2`, `QĐ3.3` (mục 2.1.1).

_Bảng 2.4: Các trường dữ liệu của biểu mẫu BM3 (Hãng bay, gói giá và hành lý)_

| STT | Tên trường                    | Kiểu dữ liệu    | Bắt buộc | Ràng buộc / Ý nghĩa                                       |
| :-: | :---------------------------- | :-------------- | :------: | :-------------------------------------------------------- |
|  1  | `airline.code`                | Chuỗi 2 ký tự   |    Có    | Mã IATA hãng (chữ in hoa/số), duy nhất                    |
|  2  | `airline.name`                | Chuỗi (≤ 100)   |    Có    | Tên hãng hàng không                                       |
|  3  | `airline.ticketPrefix`        | Chuỗi 3 chữ số  |    Có    | Mã tiền tố số vé, duy nhất (ví dụ `738`)                  |
|  4  | `airline.active`              | Boolean         |    Có    | Trạng thái kích hoạt hãng                                 |
|  5  | `fareFamily.cabinClass`       | Enum            |    Có    | `ECONOMY`, `PREMIUM_ECONOMY`, `BUSINESS`, `FIRST`         |
|  6  | `fareFamily.name`             | Chuỗi (≤ 50)    |    Có    | Tên gói giá, không trùng trong cùng hãng                  |
|  7  | `fareFamily.carryOnKg`        | Số nguyên (≥ 0) |    Có    | Hành lý xách tay miễn cước (kg)                           |
|  8  | `fareFamily.checkedBaggageKg` | Số nguyên (≥ 0) |    Có    | Hành lý ký gửi miễn cước (kg)                             |
|  9  | `fareFamily.refundable`       | Boolean         |    Có    | Cho phép hoàn vé                                          |
| 10  | `fareFamily.refundFee`        | Số nguyên (≥ 0) |    Có    | Phí hoàn mỗi khách chiếm ghế (VND)                        |
| 11  | `fareFamily.changeable`       | Boolean         |    Có    | Cho phép đổi chuyến                                       |
| 12  | `fareFamily.changeFee`        | Số nguyên (≥ 0) |    Có    | Phí đổi mỗi khách chiếm ghế (VND)                         |
| 13  | `fareFamily.active`           | Boolean         |    Có    | Trạng thái kích hoạt gói giá                              |
| 14  | `baggageOption.weightKg`      | Số nguyên (≥ 1) |    Có    | Mức hành lý mua thêm (kg), không trùng trong hãng         |
| 15  | `baggageOption.price`         | Số nguyên (≥ 1) |    Có    | Giá mức hành lý (VND)                                     |
| 16  | `baggageOption.active`        | Boolean         |    Có    | Trạng thái kích hoạt mức hành lý                          |

#### 2. Sơ đồ luồng dữ liệu

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Tiếp nhận hãng bay và dịch vụ"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

_Hình 2.4: Sơ đồ luồng dữ liệu cho yêu cầu Tiếp nhận hãng hàng không, gói giá và bảng giá hành lý_

#### 3. Mô tả các luồng dữ liệu

- **D1:** Thông tin hãng bay, gói giá hoặc mức hành lý mua thêm. | **D2, D5:** Không có.
- **D3:** Mã hãng và tiền tố vé đã có; tên gói giá và mức kg hiện có của hãng.
- **D4:** D1 (kèm mã hãng đối với gói giá và mức hành lý).
- **D6:** Thông tin vừa tạo, hoặc thông báo lỗi định dạng / trùng dữ liệu.

#### 4. Thuật toán

- **B1:** Nhận D1; kết nối CSDL và đọc D3.
- **B2:** Kiểm tra định dạng các trường theo Bảng 2.4 và `QĐ3.1`; vi phạm thì đến B6.
- **B3:** Kiểm tra trùng mã hãng/tiền tố vé (`QĐ3.1`) hoặc trùng tên gói giá/mức kg trong cùng hãng (`QĐ3.2`) so với D3; trùng thì đến B6.
- **B4:** Lưu D4 xuống CSDL.
- **B5:** Trả D6 thông tin vừa tạo. Đến B7.
- **B6:** Trả D6 thông báo lỗi.
- **B7:** Đóng kết nối CSDL và kết thúc.

---

### 2.2.4. Yêu cầu 4: Lập lịch chuyến bay

#### 1. Biểu mẫu và quy định liên quan

- **Biểu mẫu:** BM4 - Phiếu lập lịch chuyến bay (`A-05 Tạo chuyến`). **Quy định:** `QĐ4.1`–`QĐ4.4` (mục 2.1.1).

_Bảng 2.5: Các trường dữ liệu của biểu mẫu BM4 (Lập lịch chuyến bay)_

| STT | Tên trường         | Kiểu dữ liệu                         | Bắt buộc | Ràng buộc / Ý nghĩa                                       |
| :-: | :----------------- | :----------------------------------- | :------: | :-------------------------------------------------------- |
|  1  | `airlineCode`      | Chuỗi 2 ký tự                        |    Có    | Hãng khai thác đang hoạt động                             |
|  2  | `flightNumber`     | Chuỗi                                |    Có    | Mã hãng + 1–4 chữ số (ví dụ `VN213`)                      |
|  3  | `departureAirport` | Chuỗi 3 ký tự                        |    Có    | Sân bay đi đang hoạt động                                 |
|  4  | `arrivalAirport`   | Chuỗi 3 ký tự                        |    Có    | Sân bay đến đang hoạt động, khác sân bay đi               |
|  5  | `departureTime`    | Giờ (giờ:phút)                       |    Có    | Giờ cất cánh địa phương sân bay đi                        |
|  6  | `durationMinutes`  | Số nguyên (1–1440)                   |    Có    | Thời lượng bay (phút)                                     |
|  7  | `fromDate`         | Ngày                                 |    Có    | Ngày bắt đầu                                              |
|  8  | `toDate`           | Ngày                                 |    Có    | Ngày kết thúc (≥ `fromDate`, tối đa 180 ngày)             |
|  9  | `daysOfWeek`       | Danh sách thứ                        |    Có    | Các thứ khai thác trong tuần (≥ 1 thứ)                    |
| 10  | `aircraftModel`    | Chuỗi (≤ 50)                         |    Có    | Loại tàu bay (ví dụ `Airbus A321`)                        |
| 11  | `cabins`           | Danh sách `{cabinClass, totalSeats}` |    Có    | ≥ 1 hạng ghế không lặp; số ghế 1–999                      |
| 12  | `fares`            | Danh sách `{fareFamilyId, price}`    |    Có    | Giá người lớn (VND, ≥ 1) theo gói giá không lặp           |

#### 2. Sơ đồ luồng dữ liệu

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Lập lịch chuyến bay"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

_Hình 2.5: Sơ đồ luồng dữ liệu cho yêu cầu Lập lịch chuyến bay_

#### 3. Mô tả các luồng dữ liệu

- **D1:** Thông tin chuyến bay, khoảng ngày, các thứ, danh sách hạng ghế và bảng giá gói. | **D2, D5:** Không có.
- **D3:** Hãng và sân bay (trạng thái, múi giờ); gói giá của hãng; các chuyến hiện có để kiểm tra trùng.
- **D4:** Các chuyến bay mới (`SCHEDULED`), kho ghế từng hạng (số ghế còn = tổng ghế) và giá bán từng gói.
- **D6:** Số chuyến được tạo và số ngày bỏ qua do trùng, hoặc thông báo lỗi.

#### 4. Thuật toán

- **B1:** Nhận D1; kết nối CSDL và đọc D3.
- **B2:** Kiểm tra điều kiện hãng/sân bay (`QĐ4.4`), tuyến/số hiệu (`QĐ4.1`), khoảng ngày (`QĐ4.3`) và hạng ghế/gói giá (`QĐ4.2`); vi phạm thì đến B6.
- **B3:** Duyệt từng ngày khớp `daysOfWeek` trong `[fromDate, toDate]`: tính giờ cất cánh/hạ cánh tuyệt đối theo `QĐ4.3` (nếu không sau hiện tại thì đến B6); nếu trùng chuyến theo `QĐ4.1` thì tăng biến bỏ qua, ngược lại thêm vào D4.
- **B4:** Lưu D4 xuống CSDL.
- **B5:** Trả D6 số chuyến tạo mới và số ngày bỏ qua. Đến B7.
- **B6:** Trả D6 thông báo lỗi.
- **B7:** Đóng kết nối CSDL và kết thúc.

---

### 2.2.5. Yêu cầu 5: Tiếp nhận mã giảm giá (voucher)

#### 1. Biểu mẫu và quy định liên quan

- **Biểu mẫu:** BM5 - Phiếu tạo mã giảm giá (`A-07 Voucher`). **Quy định:** `QĐ5.1`–`QĐ5.3` (mục 2.1.1).

_Bảng 2.6: Các trường dữ liệu của biểu mẫu BM5 (Mã giảm giá)_

| STT | Tên trường       | Kiểu dữ liệu    | Bắt buộc | Ràng buộc / Ý nghĩa                                       |
| :-: | :--------------- | :-------------- | :------: | :-------------------------------------------------------- |
|  1  | `code`           | Chuỗi (3–30)    |    Có    | Chữ in hoa/số, duy nhất, không sửa sau tạo                |
|  2  | `description`    | Chuỗi (≤ 255)   |    Có    | Mô tả chương trình                                        |
|  3  | `discountType`   | Enum            |    Có    | `PERCENT` hoặc `FIXED`                                    |
|  4  | `discountValue`  | Số nguyên (≥ 1) |    Có    | Phần trăm (1–100) hoặc số tiền cố định (VND)              |
|  5  | `maxDiscount`    | Số nguyên (≥ 1) |  Không   | Mức giảm tối đa (chỉ dùng cho `PERCENT`)                  |
|  6  | `minOrderAmount` | Số nguyên (≥ 0) |    Có    | Tạm tính đơn hàng tối thiểu (VND)                         |
|  7  | `validFrom`      | Thời điểm       |    Có    | Thời điểm bắt đầu hiệu lực                                |
|  8  | `validTo`        | Thời điểm       |    Có    | Thời điểm kết thúc (sau `validFrom`)                      |
|  9  | `usageLimit`     | Số nguyên (≥ 1) |  Không   | Giới hạn tổng lượt dùng (trống = không giới hạn)          |
| 10  | `active`         | Boolean         |    Có    | Trạng thái kích hoạt                                      |

#### 2. Sơ đồ luồng dữ liệu

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Tiếp nhận mã giảm giá"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

_Hình 2.6: Sơ đồ luồng dữ liệu cho yêu cầu Tiếp nhận mã giảm giá_

#### 3. Mô tả các luồng dữ liệu

- **D1:** Thông tin cấu hình mã giảm giá theo Bảng 2.6. | **D2, D5:** Không có.
- **D3:** Danh sách mã voucher hiện có. | **D4:** D1 kèm số lượt đã dùng bằng 0.
- **D6:** Thông tin voucher vừa tạo, hoặc thông báo lỗi theo trường.

#### 4. Thuật toán

- **B1:** Nhận D1; kết nối CSDL và đọc D3.
- **B2:** Kiểm tra định dạng, thời hạn và tính duy nhất mã so với D3 (`QĐ5.1`), kiểm tra mức giảm theo loại (`QĐ5.2`); vi phạm thì đến B5.
- **B3:** Lưu D4 xuống CSDL.
- **B4:** Trả D6 thông tin voucher vừa tạo. Đến B6.
- **B5:** Trả D6 thông báo lỗi.
- **B6:** Đóng kết nối CSDL và kết thúc.

---

### 2.2.6. Yêu cầu 6: Tra cứu chuyến bay

#### 1. Biểu mẫu và quy định liên quan

- **Biểu mẫu:** BM6 - Phiếu tra cứu chuyến bay (`C-01 Tìm chuyến`, `C-02 Kết quả tìm kiếm`). **Quy định:** `QĐ6.1`–`QĐ6.5` (mục 2.1.1).

_Bảng 2.7: Các trường dữ liệu của biểu mẫu BM6 (Tra cứu chuyến bay)_

| STT | Tên trường   | Kiểu dữ liệu    | Bắt buộc | Ràng buộc / Ý nghĩa                                     |
| :-: | :----------- | :-------------- | :------: | :------------------------------------------------------ |
|  1  | `from`       | Chuỗi 3 ký tự   |    Có    | Mã IATA sân bay đi                                      |
|  2  | `to`         | Chuỗi 3 ký tự   |    Có    | Mã IATA sân bay đến, khác `from`                        |
|  3  | `date`       | Ngày            |    Có    | Ngày đi (giờ địa phương sân bay đi)                     |
|  4  | `returnDate` | Ngày            |  Không   | Ngày về (≥ `date`), có thì tìm thêm chiều về ngược tuyến |
|  5  | `adults`     | Số nguyên (≥ 1) |    Có    | Số người lớn                                            |
|  6  | `children`   | Số nguyên (≥ 0) |  Không   | Số trẻ em (mặc định 0)                                  |
|  7  | `infants`    | Số nguyên (≥ 0) |  Không   | Số em bé (mặc định 0, ≤ `adults`)                       |
|  8  | `cabin`      | Enum            |    Có    | `ECONOMY`, `PREMIUM_ECONOMY`, `BUSINESS`, `FIRST`       |

#### 2. Sơ đồ luồng dữ liệu

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Tra cứu chuyến bay"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

_Hình 2.7: Sơ đồ luồng dữ liệu cho yêu cầu Tra cứu chuyến bay_

#### 3. Mô tả các luồng dữ liệu

- **D1:** Tuyến bay, ngày đi (và ngày về nếu khứ hồi), số lượng khách từng loại, hạng ghế. | **D2, D4, D5:** Không có.
- **D3:** Chuyến bay `SCHEDULED`, kho ghế còn trống, gói giá và giá bán tương ứng; 6 tham số tìm kiếm và định giá trong `Bảng 2.15`.
- **D6:** Danh sách hành trình bay thẳng/nối chuyến kèm gói giá, tổng giá cho đúng số khách và số ghế còn (rỗng nếu không có chuyến phù hợp), hoặc thông báo lỗi đầu vào.

#### 4. Thuật toán

- **B1:** Nhận D1; kết nối CSDL và đọc D3.
- **B2:** Kiểm tra số lượng hành khách theo `QĐ6.5`; vi phạm thì đến B6.
- **B3:** Lọc các hành trình bay thẳng và nối chuyến 1 điểm dừng thỏa điều kiện thời điểm mở bán (`QĐ6.1`), nối chuyến (`QĐ6.2`) và đủ ghế ở mọi chặng (`QĐ6.4`).
- **B4:** Với mỗi hành trình, giữ các gói giá mở bán trên mọi chặng (`QĐ6.4`), tính tổng giá cho toàn bộ hành khách (`QĐ6.5`), bỏ hành trình không còn gói giá và sắp xếp tăng dần theo giá thấp nhất.
- **B5:** Trả D6 cho người dùng (với khứ hồi, lặp lại xử lý cho chiều về và lọc thứ tự theo `QĐ6.3`). Đến B7.
- **B6:** Trả D6 thông báo lỗi.
- **B7:** Đóng kết nối CSDL và kết thúc.

---

### 2.2.7. Yêu cầu 7: Tiếp nhận đặt vé và giữ chỗ

#### 1. Biểu mẫu và quy định liên quan

- **Biểu mẫu:** BM7 - Phiếu đặt vé máy bay (`C-07 Đặt vé`). **Quy định:** `QĐ7.1`–`QĐ7.6` và kiểm tra lại hành trình theo `QĐ6.1`–`QĐ6.4` (mục 2.1.1).

_Bảng 2.8: Các trường dữ liệu của biểu mẫu BM7 (Đặt vé máy bay)_

| STT | Tên trường                    | Kiểu dữ liệu                                             |    Bắt buộc     | Ràng buộc / Ý nghĩa                                       |
| :-: | :---------------------------- | :------------------------------------------------------- | :-------------: | :-------------------------------------------------------- |
|  1  | `journeys[].direction`        | Enum                                                     |       Có        | `OUTBOUND` hoặc `RETURN`                                  |
|  2  | `journeys[].flightIds`        | Danh sách số nguyên (1–2)                                |       Có        | Chuyến bay của chiều (thẳng hoặc nối chuyến)              |
|  3  | `journeys[].fareFamilyId`     | Số nguyên                                                |       Có        | Gói giá đã chọn cho chiều                                 |
|  4  | `passengers[].type`           | Enum                                                     |       Có        | `ADULT`, `CHILD`, `INFANT` (khớp tuổi)                    |
|  5  | `passengers[].lastName`       | Chuỗi (≤ 50)                                             |       Có        | Họ in hoa không dấu (`A–Z`)                               |
|  6  | `passengers[].firstName`      | Chuỗi (≤ 50)                                             |       Có        | Tên đệm và tên in hoa không dấu (`A–Z`)                   |
|  7  | `passengers[].gender`         | Enum                                                     |       Có        | `MALE`, `FEMALE`                                          |
|  8  | `passengers[].dateOfBirth`    | Ngày                                                     |       Có        | Ngày sinh (≤ ngày cất cánh chặng đầu)                     |
|  9  | `passengers[].nationality`    | Chuỗi 2 ký tự                                            | Khi bay quốc tế | Mã quốc gia 2 chữ in hoa                                  |
| 10  | `passengers[].passportNumber` | Chuỗi (6–20)                                             | Khi bay quốc tế | Số hộ chiếu (chữ in hoa/số)                               |
| 11  | `passengers[].passportExpiry` | Ngày                                                     | Khi bay quốc tế | Còn hạn ≥ 6 tháng tính từ ngày cất cánh chặng cuối        |
| 12  | `baggage[]`                   | Danh sách `{passengerIndex, direction, baggageOptionId}` |      Không      | Tối đa 1 mức/khách/chiều; không áp dụng cho `INFANT`      |
| 13  | `contact`                     | `{name, email, phone}`                                   |       Có        | Thông tin liên hệ (điền sẵn từ tài khoản)                 |
| 14  | `voucherCode`                 | Chuỗi                                                    |      Không      | Mã giảm giá áp dụng                                       |

#### 2. Sơ đồ luồng dữ liệu

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Tiếp nhận đặt vé và giữ chỗ"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

_Hình 2.8: Sơ đồ luồng dữ liệu cho yêu cầu Tiếp nhận đặt vé và giữ chỗ_

#### 3. Mô tả các luồng dữ liệu

- **D1:** Hành trình từng chiều, danh sách hành khách, hành lý mua thêm, liên hệ, mã voucher. | **D2, D5:** Không có.
- **D3:** Chuyến bay, sân bay, kho ghế, giá bán, gói giá, bảng giá hành lý, voucher, lịch sử dùng voucher của tài khoản, mã đặt chỗ hiện có và các tham số đặt vé (`Bảng 2.15`).
- **D4:** Đơn booking (`PENDING_PAYMENT` kèm hạn giữ chỗ), các chiều (snapshot gói giá và mức giảm), chặng (`ACTIVE` kèm giá người lớn), hành khách, vé (chưa có số vé), hành lý mua thêm; kho ghế giảm và lượt dùng voucher tăng.
- **D6:** Mã đặt chỗ, hạn giữ chỗ và bảng giá; hoặc thông báo lỗi (`SEATS_UNAVAILABLE`, `FLIGHT_NOT_BOOKABLE`, `PASSENGER_RULES_VIOLATED`, `VOUCHER_INVALID`).

#### 4. Thuật toán

- **B1:** Nhận D1; kết nối CSDL và đọc D3.
- **B2:** Kiểm tra hành trình (`QĐ6.1`–`QĐ6.4`), hành khách và liên hệ (`QĐ7.1`, `QĐ7.2`); vi phạm thì đến B8.
- **B3:** Tính tổng giá vé, hành lý và chiết khấu voucher (`QĐ7.3`, `QĐ7.6`); voucher không hợp lệ thì đến B8. *(Nếu chỉ xem báo giá, trả bảng giá tại đây và đến B9.)*
- **B4:** Mở giao dịch: khóa chia sẻ các chuyến và xác nhận `SCHEDULED`, trừ ghế nguyên tử từng chặng theo thứ tự mã chuyến tăng dần, tăng lượt dùng voucher (nếu có); lỗi hoặc thiếu ghế thì rollback và đến B8.
- **B5:** Sinh mã đặt chỗ duy nhất (`QĐ7.5`), lưu D4 kèm snapshot giá/gói giá (`QĐ7.4`) và hạn giữ chỗ (`booking.hold_minutes`). Nếu tổng thanh toán = 0 thì cấp số vé và chuyển `ISSUED` ngay (`QĐ7.5`).
- **B6:** Commit giao dịch.
- **B7:** Trả D6 mã đặt chỗ, hạn giữ chỗ và bảng giá. Đến B9.
- **B8:** Trả D6 thông báo lỗi.
- **B9:** Đóng kết nối CSDL và kết thúc.

---

### 2.2.8. Yêu cầu 8: Thanh toán và xuất vé điện tử

#### 1. Biểu mẫu và quy định liên quan

- **Biểu mẫu:** BM8 - Phiếu thanh toán và vé điện tử (`C-09 Chi tiết booking`, cổng VNPay; dòng 1 từ khách, dòng 2–8 từ VNPay, dòng 9 hệ thống cấp). **Quy định:** `QĐ8.1`–`QĐ8.4` (mục 2.1.1).

_Bảng 2.9: Các trường dữ liệu của biểu mẫu BM8 (Thanh toán và vé điện tử)_

| STT | Tên trường              | Kiểu dữ liệu    | Bắt buộc | Ràng buộc / Ý nghĩa                       |
| :-: | :---------------------- | :-------------- | :------: | :---------------------------------------- |
|  1  | `code`                  | Chuỗi 6 ký tự   |    Có    | Mã đặt chỗ cần thanh toán                 |
|  2  | `vnp_TxnRef`            | Chuỗi           |    Có    | Mã lượt thu do hệ thống tạo               |
|  3  | `vnp_Amount`            | Số nguyên       |    Có    | Số tiền × 100, khớp số tiền lượt thu      |
|  4  | `vnp_ResponseCode`      | Chuỗi 2 ký tự   |    Có    | Mã phản hồi (`00` = thành công)           |
|  5  | `vnp_TransactionStatus` | Chuỗi 2 ký tự   |    Có    | Trạng thái giao dịch (`00` = thành công)  |
|  6  | `vnp_TransactionNo`     | Chuỗi           |    Có    | Mã giao dịch VNPay                        |
|  7  | `vnp_PayDate`           | Chuỗi           |    Có    | Thời điểm thanh toán VNPay                |
|  8  | `vnp_SecureHash`        | Chuỗi           |    Có    | Chữ ký HMAC-SHA512                        |
|  9  | `ticketNumber`          | Chuỗi 13 chữ số | Hệ thống | Số vé điện tử của mỗi khách trên mỗi chặng |

#### 2. Sơ đồ luồng dữ liệu

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Thanh toán và xuất vé điện tử"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

_Hình 2.9: Sơ đồ luồng dữ liệu cho yêu cầu Thanh toán và xuất vé điện tử_

#### 3. Mô tả các luồng dữ liệu

- **D1:** Mã đặt chỗ cần thanh toán. | **D2:** Kết quả giao dịch VNPay qua IPN / Return URL (dòng 2–8 Bảng 2.9).
- **D3:** Thông tin booking, lượt thu, danh sách vé, mã tiền tố hãng và giá trị số vé tăng dần kế tiếp.
- **D4:** Lượt thu mới (`PENDING`), cập nhật kết quả (`SUCCESS`/`FAILED`), số vé 13 chữ số và trạng thái `ISSUED`, hoặc yêu cầu hoàn nguồn `INVALID_PAYMENT`.
- **D5:** URL thanh toán đã ký gửi VNPay, mã xác nhận IPN, email vé điện tử qua SMTP.
- **D6:** Kết quả thanh toán trên `C-09`, hoặc lỗi quá hạn giữ chỗ (`HOLD_EXPIRED`) / trạng thái không hợp lệ (`INVALID_STATE`).

#### 4. Thuật toán

- **B1:** Nhận D1; kết nối CSDL, đọc D3 và kiểm tra điều kiện tạo lượt thu (`QĐ8.1`); vi phạm thì đến B8.
- **B2:** Lưu lượt thu `PENDING`, xuất D5 URL thanh toán có chữ ký và chuyển khách sang VNPay.
- **B3:** Nhận D2 từ VNPay; kiểm tra chữ ký, khóa lượt thu theo `vnp_TxnRef` và kiểm tra khớp số tiền (`QĐ8.2`); sai thì đến B8. Nếu lượt thu đã xử lý trước đó thì bỏ qua và đến B7.
- **B4:** Nếu mã phản hồi hoặc trạng thái khác `00`, cập nhật lượt thu `FAILED` (booking giữ nguyên `PENDING_PAYMENT` để thử lại) và đến B7.
- **B5:** Cập nhật lượt thu `SUCCESS`, khóa và kiểm tra booking: nếu đang `PENDING_PAYMENT` thì cấp số vé 13 chữ số và chuyển `ISSUED` (`QĐ8.3`); ngược lại tạo yêu cầu hoàn 100% nguồn `INVALID_PAYMENT` (`QĐ8.4`). Lưu D4 và commit.
- **B6:** Nếu vừa xuất vé, xuất D5 email vé điện tử tới email liên hệ.
- **B7:** Trả D6 kết quả thanh toán cho người dùng. Đến B9.
- **B8:** Trả D6 thông báo lỗi.
- **B9:** Đóng kết nối CSDL và kết thúc.

---

### 2.2.9. Yêu cầu 9: Tiếp nhận và xử lý yêu cầu hoàn vé

#### 1. Biểu mẫu và quy định liên quan

- **Biểu mẫu:** BM9 - Phiếu yêu cầu và xử lý hoàn vé (`C-10 Hoàn vé` dòng 1–6; `S-04 Chi tiết yêu cầu hoàn` dòng 7–9). **Quy định:** `QĐ9.1`–`QĐ9.6` (mục 2.1.1).

_Bảng 2.10: Các trường dữ liệu của biểu mẫu BM9 (Hoàn vé)_

| STT | Tên trường         | Kiểu dữ liệu  |     Bắt buộc      | Ràng buộc / Ý nghĩa                                       |
| :-: | :----------------- | :------------ | :---------------: | :-------------------------------------------------------- |
|  1  | `code`             | Chuỗi 6 ký tự |        Có         | Mã đặt chỗ                                                |
|  2  | `direction`        | Enum          |        Có         | `OUTBOUND` hoặc `RETURN`                                  |
|  3  | `journeyValue`     | Số nguyên     |     Hệ thống      | Giá trị chiều (VND)                                       |
|  4  | `fee`              | Số nguyên     |     Hệ thống      | Phí hoàn (VND)                                            |
|  5  | `refundAmount`     | Số nguyên     |     Hệ thống      | Số tiền được hoàn (VND), chốt lúc gửi                     |
|  6  | `reason`           | Chuỗi (≤ 500) |        Có         | Lý do hoàn vé của khách                                   |
|  7  | Thao tác           | Lựa chọn      |        Có         | Duyệt / Từ chối / Thử lại / Xác nhận hoàn thủ công        |
|  8  | `reason` (từ chối) | Chuỗi (≤ 500) |    Khi từ chối    | Lý do Staff từ chối                                       |
|  9  | `note`             | Chuỗi (≤ 500) | Khi hoàn thủ công | Ghi chú của Staff                                         |

#### 2. Sơ đồ luồng dữ liệu

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Tiếp nhận và xử lý hoàn vé"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

_Hình 2.10: Sơ đồ luồng dữ liệu cho yêu cầu Tiếp nhận và xử lý yêu cầu hoàn vé_

#### 3. Mô tả các luồng dữ liệu

- **D1:** Khách gửi (mã đặt chỗ, chiều, lý do); Staff gửi (yêu cầu hoàn, thao tác, lý do/ghi chú). | **D2:** Kết quả từng lượt hoàn từ VNPay Refund API.
- **D3:** Booking, chiều, chặng, snapshot gói giá, tham số `aftersales.min_hours_before_departure`, yêu cầu hoàn/đổi đang mở và các lượt thu còn số dư hoàn.
- **D4:** Yêu cầu hoàn (`PENDING`/`APPROVED`/`REJECTED`/`COMPLETED`), cập nhật chặng `CANCELLED`, trả ghế, chiều/booking `REFUNDED`, các lượt hoàn (`VNPAY` hoặc `MANUAL`).
- **D5:** Yêu cầu hoàn tiền gửi VNPay Refund API; email kết quả hoàn/từ chối qua SMTP.
- **D6:** Kết quả báo giá/gửi yêu cầu (khách) hoặc chi tiết sau xử lý (Staff); hoặc mã lỗi (`FARE_RULE_NOT_ALLOWED`, `DEADLINE_PASSED`, `REQUEST_IN_PROGRESS`, `INVALID_STATE`, `PAYMENT_GATEWAY_ERROR`).

#### 4. Thuật toán

- **B1:** Nhận D1; kết nối CSDL, đọc D3 và khóa booking/yêu cầu hoàn liên quan.
- **B2:** *Khách gửi yêu cầu:* kiểm tra `QĐ9.1` (vi phạm → B8), tính tiền hoàn theo `QĐ9.2`, lưu yêu cầu `PENDING` nguồn `CUSTOMER` và đến B7.
- **B3:** *Staff từ chối:* kiểm tra yêu cầu `PENDING`, nguồn `CUSTOMER` (`QĐ9.6`) và có lý do (`QĐ9.4`); lưu `REJECTED`, đến B6.
- **B4:** *Staff hoàn thủ công:* kiểm tra yêu cầu `APPROVED` và có ghi chú (`QĐ9.5`); ghi lượt hoàn `MANUAL` cho phần còn thiếu, chuyển `COMPLETED`, đến B6.
- **B5:** *Staff duyệt hoặc thử lại:* nếu duyệt (từ `PENDING`), hủy các chặng `ACTIVE`, trả ghế, chuyển chiều (và booking nếu hết chiều `ACTIVE`) sang `REFUNDED`, chuyển yêu cầu `APPROVED` và commit (`QĐ9.3`). Tiếp theo (cả khi thử lại từ `APPROVED`), phân bổ số tiền còn thiếu vào các lượt thu thành công mới nhất trước (nguồn `INVALID_PAYMENT` chỉ hoàn đúng lượt thu đó), gọi D5 VNPay Refund API, nhận D2 và ghi lượt hoàn: đủ tiền thì chuyển `COMPLETED` và đến B6; gặp lỗi cổng thì giữ `APPROVED` kèm lỗi (`QĐ9.5`) và đến B8.
- **B6:** Sau commit, xuất D5 email "Từ chối hoàn" hoặc "Đã hoàn tiền".
- **B7:** Trả D6 kết quả cho người dùng. Đến B9.
- **B8:** Trả D6 thông báo lỗi.
- **B9:** Đóng kết nối CSDL và kết thúc.

---

### 2.2.10. Yêu cầu 10: Đổi lịch trình chuyến bay

#### 1. Biểu mẫu và quy định liên quan

- **Biểu mẫu:** BM10 - Phiếu đổi lịch trình chuyến bay (`C-11 Đổi chuyến`). **Quy định:** `QĐ10.1`–`QĐ10.5` (mục 2.1.1).

_Bảng 2.11: Các trường dữ liệu của biểu mẫu BM10 (Đổi lịch trình)_

| STT | Tên trường       | Kiểu dữ liệu              | Bắt buộc | Ràng buộc / Ý nghĩa                                  |
| :-: | :--------------- | :------------------------ | :------: | :--------------------------------------------------- |
|  1  | `code`           | Chuỗi 6 ký tự             |    Có    | Mã đặt chỗ                                           |
|  2  | `direction`      | Enum                      |    Có    | `OUTBOUND` hoặc `RETURN`                             |
|  3  | `date`           | Ngày                      |    Có    | Ngày bay mới cần tìm hành trình thay thế             |
|  4  | `flightIds`      | Danh sách số nguyên (1–2) |    Có    | Các chuyến của hành trình thay thế đã chọn           |
|  5  | `oldFareTotal`   | Số nguyên                 | Hệ thống | Tổng giá vé hiện tại của chiều (VND)                 |
|  6  | `newFareTotal`   | Số nguyên                 | Hệ thống | Tổng giá vé mới (VND)                                |
|  7  | `changeFeeTotal` | Số nguyên                 | Hệ thống | Phí đổi chuyến (VND)                                 |
|  8  | `amountDue`      | Số nguyên                 | Hệ thống | Số tiền phải trả theo `QĐ10.3` (VND)                 |

#### 2. Sơ đồ luồng dữ liệu

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Đổi lịch trình chuyến bay"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

_Hình 2.11: Sơ đồ luồng dữ liệu cho yêu cầu Đổi lịch trình chuyến bay_

#### 3. Mô tả các luồng dữ liệu

- **D1:** Mã đặt chỗ, chiều, ngày mới, hành trình thay thế chọn đổi, yêu cầu thanh toán. | **D2:** Kết quả thanh toán từ VNPay (như YCNV-08).
- **D3:** Booking, chiều cần đổi và chiều còn lại, snapshot gói giá, yêu cầu đang mở, chuyến bay thay thế và các tham số liên quan (`Bảng 2.15`).
- **D4:** Yêu cầu đổi (`PENDING_PAYMENT` → `COMPLETED`), chặng mới (`PENDING_CHANGE` → `ACTIVE`), chặng cũ (`REPLACED`), vé mới, cập nhật kho ghế và lượt thu phí đổi.
- **D5:** URL thanh toán gửi VNPay; email xác nhận đổi chuyến qua SMTP.
- **D6:** Danh sách hành trình thay thế kèm số tiền phải trả, báo giá, kết quả đổi hoặc thông báo lỗi.

#### 4. Thuật toán

- **B1:** Nhận D1; kết nối CSDL và đọc D3.
- **B2:** Kiểm tra điều kiện đổi của chiều (`QĐ10.1`), tìm hành trình thay thế thỏa `QĐ10.2` và tính số tiền phải trả (`QĐ10.3`); vi phạm thì đến B8. Trả D6 danh sách/báo giá.
- **B3:** Khi khách xác nhận, mở giao dịch: khóa chuyến mới và booking, trừ ghế chuyến mới, tạo chặng `PENDING_CHANGE`, vé mới và yêu cầu đổi `PENDING_PAYMENT` có hạn thanh toán `booking.hold_minutes` (`QĐ10.4`). Nếu `amountDue = 0` thì đến B6 trong cùng giao dịch; ngược lại commit.
- **B4:** Khi khách thanh toán, lưu lượt thu và chuyển sang VNPay (D5); nhận D2 và kiểm tra tương tự `YCNV-08` (thất bại thì giữ `PENDING_PAYMENT` để thử lại và đến B7).
- **B5:** Thanh toán thành công nhưng yêu cầu đổi không còn `PENDING_PAYMENT` thì tạo yêu cầu hoàn `INVALID_PAYMENT` (`QĐ8.4`) và đến B7.
- **B6:** Hoàn tất đổi (`QĐ10.5`): chuyển chặng cũ sang `REPLACED` (trả ghế), chặng mới sang `ACTIVE`, cấp số vé mới, chuyển yêu cầu đổi sang `COMPLETED`, commit và xuất D5 email đổi chuyến.
- **B7:** Trả D6 kết quả cho người dùng. Đến B9.
- **B8:** Trả D6 thông báo lỗi.
- **B9:** Đóng kết nối CSDL và kết thúc. *(Yêu cầu đổi quá hạn thanh toán 5 phút do tiến trình định kỳ chuyển `EXPIRED`, hủy chặng mới và trả ghế theo `QĐ10.5`.)*

---

### 2.2.11. Yêu cầu 11: Lập báo cáo doanh thu và dòng tiền

#### 1. Biểu mẫu và quy định liên quan

- **Biểu mẫu:** BM11 - Báo cáo kinh doanh (`A-10 Báo cáo`, 3 tab: dòng tiền, doanh số vé, tỉ lệ lấp đầy). **Quy định:** `QĐ11.1`–`QĐ11.3` (mục 2.1.1).

_Bảng 2.12: Các trường dữ liệu của biểu mẫu BM11 (Báo cáo kinh doanh)_

| STT | Tên trường                                         | Kiểu dữ liệu       |           Bắt buộc           | Ràng buộc / Ý nghĩa                                       |
| :-: | :------------------------------------------------- | :----------------- | :--------------------------: | :-------------------------------------------------------- |
|  1  | Loại báo cáo                                       | Lựa chọn           |              Có              | Dòng tiền, doanh số vé hoặc tỉ lệ lấp đầy                 |
|  2  | `from`                                             | Ngày               |              Có              | Ngày đầu kỳ (giờ Việt Nam)                                |
|  3  | `to`                                               | Ngày               |              Có              | Ngày cuối kỳ (≥ `from`, giờ Việt Nam)                     |
|  4  | `groupBy`                                          | Enum               | Có (dòng tiền / doanh số)    | `DAY`/`MONTH`/`YEAR` hoặc `AIRLINE`/`ROUTE`               |
|  5  | `airline`                                          | Chuỗi 2 ký tự      |            Không             | Lọc theo hãng (tỉ lệ lấp đầy)                             |
|  6  | `charged`, `refunded`, `net`                       | Số nguyên          |           Hệ thống           | Tổng thu, tổng hoàn, doanh thu ròng (VND)                 |
|  7  | `ticketCount`, `revenue`                           | Số nguyên          |           Hệ thống           | Số vé và tổng giá vé theo nhóm (VND)                      |
|  8  | `totalSeats`, `occupiedSeats`, `loadFactorPercent` | Số nguyên, số thực |           Hệ thống           | Tổng ghế, ghế đã lấp và tỉ lệ lấp đầy (%)                 |

#### 2. Sơ đồ luồng dữ liệu

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Lập báo cáo doanh thu và dòng tiền"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

_Hình 2.12: Sơ đồ luồng dữ liệu cho yêu cầu Lập báo cáo doanh thu và dòng tiền_

#### 3. Mô tả các luồng dữ liệu

- **D1:** Loại báo cáo, khoảng ngày, cách nhóm hoặc mã hãng lọc. | **D2, D4, D5:** Không có.
- **D3:** Giao dịch thu/hoàn thành công; vé đã xuất kèm chặng/chuyến; chuyến `SCHEDULED` và kho ghế trong kỳ.
- **D6:** Bảng tổng hợp số liệu theo loại báo cáo đã chọn (dòng 6–8 Bảng 2.12) hoặc thông báo lỗi.

#### 4. Thuật toán

- **B1:** Nhận D1; kết nối CSDL và đọc D3.
- **B2:** Kiểm tra `from` ≤ `to` (quy đổi khoảng kỳ theo giờ Việt Nam); vi phạm thì đến B5.
- **B3:** Tổng hợp dữ liệu tương ứng loại báo cáo: dòng tiền (`QĐ11.1`), doanh số vé (`QĐ11.2`) hoặc tỉ lệ lấp đầy (`QĐ11.3`).
- **B4:** Trả D6 bảng số liệu. Đến B6.
- **B5:** Trả D6 thông báo lỗi.
- **B6:** Đóng kết nối CSDL và kết thúc.

---

### 2.2.12. Yêu cầu 12: Tra cứu booking

#### 1. Biểu mẫu và quy định liên quan

- **Biểu mẫu:** BM12 - Phiếu tra cứu booking (`C-08 Booking của tôi`, `C-09 Chi tiết booking`, `S-01 Tra cứu booking`, `S-02 Chi tiết booking`). **Quy định:** `QĐ12.1`, `QĐ12.2` (mục 2.1.1).

_Bảng 2.13: Các trường dữ liệu của biểu mẫu BM12 (Tra cứu booking)_

| STT | Tên trường | Kiểu dữ liệu  |     Bắt buộc     | Ràng buộc / Ý nghĩa                                       |
| :-: | :--------- | :------------ | :--------------: | :-------------------------------------------------------- |
|  1  | `q`        | Chuỗi         |      Không       | Chỉ ở `S-01`: mã đặt chỗ, email hoặc số điện thoại liên hệ |
|  2  | `status`   | Enum          |      Không       | Lọc theo trạng thái booking                               |
|  3  | Trang      | Số nguyên     |      Không       | Phân trang (20 booking/trang)                             |
|  4  | `code`     | Chuỗi 6 ký tự | Khi xem chi tiết | Mã đặt chỗ cần xem                                        |

#### 2. Sơ đồ luồng dữ liệu

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Tra cứu booking"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

_Hình 2.13: Sơ đồ luồng dữ liệu cho yêu cầu Tra cứu booking_

#### 3. Mô tả các luồng dữ liệu

- **D1:** Tiêu chí lọc/từ khóa hoặc mã đặt chỗ cần xem, kèm tài khoản đăng nhập. | **D2, D4, D5:** Không có.
- **D3:** Dữ liệu booking cùng hành trình, hành khách, vé, hành lý, thanh toán, hậu mãi và tài khoản đặt (với Staff).
- **D6:** Danh sách booking phân trang hoặc chi tiết booking (`QĐ12.2`), hoặc lỗi `RESOURCE_NOT_FOUND`.

#### 4. Thuật toán

- **B1:** Nhận D1; kết nối CSDL và đọc D3 theo phạm vi quyền (`QĐ12.1`: Customer chỉ đọc booking của mình; Staff/Admin đọc mọi booking theo từ khóa/trạng thái ở `QĐ12.2`).
- **B2:** Nếu xem chi tiết mà không tìm thấy (gồm cả trường hợp Customer mở mã của người khác) thì đến B4.
- **B3:** Sắp xếp danh sách mới nhất trước và phân trang (`QĐ12.2`), trả D6 cho người dùng. Đến B5.
- **B4:** Trả D6 lỗi không tìm thấy (`RESOURCE_NOT_FOUND`).
- **B5:** Đóng kết nối CSDL và kết thúc.

---

### 2.2.13. Yêu cầu 13: Hủy chuyến bay

#### 1. Biểu mẫu và quy định liên quan

- **Biểu mẫu:** BM13 - Phiếu hủy chuyến bay (`A-06 Chi tiết chuyến`). **Quy định:** `QĐ13.1`, `QĐ13.2` (mục 2.1.1).

_Bảng 2.14: Các trường dữ liệu của biểu mẫu BM13 (Hủy chuyến bay)_

| STT | Tên trường   | Kiểu dữ liệu    | Bắt buộc | Ràng buộc / Ý nghĩa                          |
| :-: | :----------- | :-------------- | :------: | :------------------------------------------- |
|  1  | `id`         | Số nguyên       |    Có    | Mã chuyến bay cần hủy                        |
|  2  | Xác nhận hủy | Thao tác 2 bước |    Có    | Admin xác nhận hai lần trước khi gửi         |
|  3  | `status`     | Enum            | Hệ thống | Trạng thái sau hủy: `CANCELLED`              |

#### 2. Sơ đồ luồng dữ liệu

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Hủy chuyến bay"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

_Hình 2.14: Sơ đồ luồng dữ liệu cho yêu cầu Hủy chuyến bay_

#### 3. Mô tả các luồng dữ liệu

- **D1:** Mã chuyến cần hủy và xác nhận 2 bước của Admin. | **D2:** Không có.
- **D3:** Thông tin chuyến bay; các booking `PENDING_PAYMENT`, yêu cầu đổi `PENDING_PAYMENT` và chiều `ACTIVE` của booking `ISSUED` có chặng trên chuyến.
- **D4:** Chuyến `CANCELLED`; hủy booking/yêu cầu đổi đang chờ kèm trả ghế và lượt voucher; tạo/chuyển yêu cầu hoàn nguồn `FLIGHT_CANCELLED` phí 0.
- **D5:** Email "Chuyến bay bị hủy" gửi qua SMTP tới các booking `ISSUED` bị ảnh hưởng.
- **D6:** Thông tin chuyến trạng thái `CANCELLED`, hoặc lỗi `INVALID_STATE` / `DEADLINE_PASSED`.

#### 4. Thuật toán

- **B1:** Nhận D1; kết nối CSDL, mở giao dịch, khóa chuyến và đọc D3.
- **B2:** Kiểm tra điều kiện hủy (`QĐ13.1`: chưa cất cánh, chưa hủy); vi phạm thì rollback và đến B6.
- **B3:** Chuyển chuyến sang `CANCELLED` và thực thi đồng bộ các hệ quả (a), (b), (c) của `QĐ13.2` (khóa booking theo thứ tự tăng dần; tự thử lại tối đa 3 lần nếu gặp deadlock). Lưu D4 và commit.
- **B4:** Xuất D5 email "Chuyến bay bị hủy" theo `QĐ13.2` (d).
- **B5:** Trả D6 thông tin chuyến đã hủy. Đến B7.
- **B6:** Trả D6 thông báo lỗi.
- **B7:** Đóng kết nối CSDL và kết thúc.

---

### 2.2.14. Mô hình hóa yêu cầu thay đổi quy định

Toàn bộ 8 tham số nghiệp vụ mà Admin được phép thay đổi đều sử dụng chung biểu mẫu **BM14** (`A-09 Tham số hệ thống`) và cùng một luồng xử lý cập nhật tham số; giá trị mới chỉ áp dụng cho giao dịch tạo sau thời điểm thay đổi. Danh sách tham số, miền giá trị hợp lệ và quy định chịu tác động được tổng hợp trong Bảng 2.15.

_Bảng 2.15: Danh sách tham số và điều kiện kiểm tra của biểu mẫu BM14 (Tham số hệ thống)_

| STT | Khóa tham số (`key`)                    | Mặc định | Khoảng hợp lệ | Điều kiện bổ sung / Diễn giải                                    | Quy định bị thay đổi       |
| :-: | :-------------------------------------- | :------: | :-----------: | :--------------------------------------------------------------- | :------------------------- |
|  1  | `booking.hold_minutes`                  |    15    |     5–60      | Thời gian giữ chỗ và hạn thanh toán đổi chuyến (phút)            | `QĐ7.5`, `QĐ8.1`, `QĐ10.4` |
|  2  | `booking.min_hours_before_departure`    |    3     |     0–72      | Số giờ tối thiểu trước giờ cất cánh để mở bán                    | `QĐ6.1`                    |
|  3  | `booking.max_seated_passengers`         |    9     |      1–9      | Số khách chiếm ghế tối đa trong một booking                      | `QĐ6.5`, `QĐ7.1`           |
|  4  | `pricing.child_percent`                 |    90    |     0–100     | Tỉ lệ giá vé trẻ em theo % giá người lớn                         | `QĐ6.5`, `QĐ7.3`           |
|  5  | `pricing.infant_percent`                |    10    |     0–100     | Tỉ lệ giá vé em bé theo % giá người lớn                          | `QĐ6.5`, `QĐ7.3`           |
|  6  | `aftersales.min_hours_before_departure` |    24    |     0–168     | Hạn chót hoàn hoặc đổi trước giờ cất cánh (giờ)                  | `QĐ9.1`, `QĐ10.1`          |
|  7  | `search.min_connection_minutes`         |    60    |    30–600     | Thời gian nối chuyến tối thiểu (phút); phải nhỏ hơn mức tối đa   | `QĐ6.2`                    |
|  8  | `search.max_connection_minutes`         |   720    |    60–1440    | Thời gian nối chuyến tối đa (phút); phải lớn hơn mức tối thiểu   | `QĐ6.2`                    |

#### 1. Sơ đồ luồng dữ liệu

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Thay đổi tham số quy định hệ thống"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

_Hình 2.15: Sơ đồ luồng dữ liệu cho yêu cầu Thay đổi tham số quy định hệ thống_

#### 2. Mô tả các luồng dữ liệu

- **D1:** Khóa tham số (`key`) và giá trị mới. | **D2, D5:** Không có.
- **D3:** Giá trị hiện tại của tham số cần sửa (với hai tham số thời gian nối chuyến đọc thêm tham số đối ứng còn lại).
- **D4:** Giá trị mới, mã tài khoản Admin cập nhật (`updated_by`) và thời điểm cập nhật (`updated_at`).
- **D6:** Thông báo cập nhật thành công, hoặc thông báo lỗi giá trị ngoài khoảng hợp lệ (`SETTING_OUT_OF_RANGE`).

#### 3. Thuật toán

- **B1:** Nhận D1 từ quản trị viên; kết nối CSDL và đọc D3.
- **B2:** Kiểm tra giá trị mới thuộc khoảng hợp lệ `[min, max]` của tham số tương ứng trong Bảng 2.15; nếu là tham số nối chuyến thì kiểm tra thêm `search.min_connection_minutes < search.max_connection_minutes`. Vi phạm thì đến B5.
- **B3:** Lưu D4 xuống CSDL và làm mới bộ nhớ đệm tham số.
- **B4:** Trả D6 thông báo cập nhật thành công. Đến B6.
- **B5:** Trả D6 thông báo lỗi `SETTING_OUT_OF_RANGE`.
- **B6:** Đóng kết nối CSDL và kết thúc.
