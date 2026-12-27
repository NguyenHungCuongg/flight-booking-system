# Kết luận

## 1. Đánh giá ưu điểm và khuyết điểm của phần mềm

### 1.1. Ưu điểm

Sau 12 tuần phân tích, thiết kế, cài đặt và thử nghiệm, hệ thống bán vé máy bay trực tuyến **SkyLine** đã đạt được toàn bộ 5 mục tiêu cốt lõi đặt ra ở Chương 1:

- **Đáp ứng đầy đủ nghiệp vụ OTA đa hãng:** Cài đặt hoàn chỉnh 13 yêu cầu nghiệp vụ (`YCNV-01` đến `YCNV-13`) cùng 28 màn hình chức năng phục vụ 4 nhóm vai trò (Khách vãng lai, Khách hàng, Nhân viên vận hành, Quản trị viên), khép kín từ tra cứu chuyến bay thẳng/nối chuyến, đặt vé, thanh toán VNPay, xuất vé điện tử 13 chữ số, gửi email xác nhận, đến hậu mãi hoàn vé, đổi chuyến, xử lý hủy chuyến và thống kê báo cáo.
- **Toàn vẹn dữ liệu dưới tải đồng thời:** Cơ chế trừ ghế bằng câu lệnh `UPDATE` nguyên tử, khóa dòng theo thứ tự cố định chống deadlock và ràng buộc toàn vẹn trực tiếp tại PostgreSQL bảo đảm ba bất biến trọng yếu: không bán vượt ghế khả dụng, không xuất trùng vé điện tử và không hoàn vượt số tiền đã thu.
- **Tính tiến hóa và bảo trì cao:** Hỗ trợ điều chỉnh động 8 tham số nghiệp vụ (`BM14`) không cần khởi động lại ứng dụng và lưu bản chụp (snapshot) giá cùng quy định gói giá trên từng đơn đặt chỗ, bảo đảm thay đổi danh mục không ảnh hưởng các booking đã tạo. Kiến trúc 3 lớp kết hợp modular monolith 10 module có ranh giới kiểm soát tự động bằng `ModularityTest`.
- **Hiệu năng và chất lượng kiểm chứng bằng số liệu thực tế:** Toàn bộ 297/297 ca kiểm thử backend trên PostgreSQL 18 và 34/34 ca kiểm thử đơn vị logic frontend đều đạt; thời gian phản hồi tìm kiếm phân vị 95 (`p95`) đạt 25,5 ms (bay thẳng) và 17,6 ms (nối chuyến), thấp hơn nhiều so với ngưỡng yêu cầu 1.000 ms; hệ thống đóng gói và khởi chạy đồng bộ qua Docker Compose.

### 1.2. Khuyết điểm và hạn chế

Bên cạnh các kết quả đạt được, hệ thống vẫn còn một số hạn chế xuất phát từ phạm vi học thuật của đồ án:

- **Dữ liệu chuyến bay mang tính mô phỏng:** Lịch bay, kho ghế và gói giá do Quản trị viên khởi tạo trực tiếp trong hệ thống, chưa kết nối với hệ thống phân phối toàn cầu (GDS) hay chuẩn NDC của các hãng hàng không thực tế.
- **Phụ thuộc môi trường thử nghiệm ở dịch vụ ngoài:** Thanh toán và hoàn tiền mới tích hợp VNPay Sandbox 2.1.0; gửi thư điện tử sử dụng Mailpit trong môi trường phát triển. Khi chạy cục bộ, thông báo IPN từ VNPay không gọi trực tiếp về `localhost` nên luồng hoàn tất dựa vào Return URL (cần địa chỉ công khai khi triển khai thực tế).
- **Giới hạn một số tính năng nâng cao:** Hệ thống chưa hỗ trợ chọn vị trí ghế trên sơ đồ tàu bay, đặt suất ăn/bảo hiểm, hành trình đa chặng (multi-city) hoặc nối chuyến liên hãng, hoàn/đổi lẻ từng hành khách, đa tiền tệ, thông báo SMS/Push và check-in trực tuyến.

---

## 2. Hướng phát triển để hoàn thiện phần mềm

Để nâng cấp hệ thống tiệm cận sản phẩm thương mại thực tế, các hướng mở rộng tiếp theo bao gồm:

1. **Kết nối dữ liệu hàng không thực tế:** Xây dựng lớp tích hợp chuẩn GDS/NDC hoặc cổng đối tác (B2B Portal) cho phép các hãng hàng không tự đồng bộ lịch bay, kho ghế và chính sách giá theo thời gian thực.
2. **Mở rộng thanh toán và tiền tệ:** Triển khai cổng thanh toán VNPay môi trường sản xuất có IPN qua tên miền HTTPS công khai, bổ sung thẻ thanh toán quốc tế, ví điện tử và hỗ trợ giao dịch đa tiền tệ kèm tỉ giá quy đổi.
3. **Nâng cao dịch vụ hành trình và hậu mãi:** Bổ sung chức năng chọn chỗ ngồi theo sơ đồ máy bay, mua suất ăn/bảo hiểm du lịch, hỗ trợ hành trình đa chặng (multi-city), nối chuyến liên hãng và cho phép hoàn hoặc đổi linh hoạt cho từng hành khách trong đơn đặt chỗ.
4. **Hoàn thiện trải nghiệm khách hàng sau xuất vé:** Tích hợp đăng nhập mạng xã hội (SSO), chương trình tích lũy điểm thưởng, gửi thông báo đa kênh qua SMS/Push Notification khi chuyến bay thay đổi và hỗ trợ làm thủ tục check-in trực tuyến để cấp thẻ lên máy bay (boarding pass).
