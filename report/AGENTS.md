# Quy tắc viết báo cáo đồ án (cho AI agent)

Thư mục `report/` chứa báo cáo đồ án môn **Nhập môn Công nghệ Phần mềm** cho hệ thống Flight Booking System (SkyLine, Nhóm 14, 5 thành viên, thời gian thực hiện 12 tuần). **Phạm vi báo cáo:** toàn bộ cuốn báo cáo theo cấu trúc của file `NOI DUNG CUON BAO CAO.docx`, gồm trang bìa, Chương 1–6, Kết luận, Tài liệu tham khảo và Bảng phân công công việc (PCCV).

**Phạm vi hệ thống trong báo cáo:** chỉ gồm frontend (`frontend/`), backend (`backend/`) và cơ sở dữ liệu. Trợ lý đặt vé AI (booking agent) là phần riêng của tác giả, nằm ngoài báo cáo: báo cáo không nhắc tới nó dưới bất kỳ hình thức nào (kể cả ở Chương 5–6, phần Hướng phát triển trong Kết luận, ghi chú loại trừ hay ghi chú `CẦN BỔ SUNG`), và mọi sơ đồ, bảng, danh sách thành phần/màn hình đều không có nó. Khi đọc nguồn, bỏ qua các phần sau:

- thư mục `agent/`, nhánh `feature/flight-agent`, `docs/ref/agentic-ai/`;
- các file có chữ `agent` trong `docs/superpowers/specs/` và `docs/superpowers/plans/`;
- các đoạn về booking agent trong `CLAUDE.md` gốc, rewrite `/agent/*` và biến `AGENT_URL` trong `frontend/`.

**Người đọc báo cáo** là giảng viên chấm: chưa biết gì về đồ án, không có codebase và không có tài liệu nội bộ (`docs/PRD.md`, `docs/TDD.md`, `docs/APP_FLOW.md`, `docs/BACKEND_SCHEMA.md`, `docs/DEMO.md`, `docs/E2E_TEST_SCENARIOS.md`, các plan) để đối chiếu. Mỗi câu phải hiểu được chỉ từ nội dung báo cáo:

- Không đưa mã của tài liệu nội bộ vào báo cáo: `FR-xx`, `BR-xx`, `NFR-xx`, `UF-xx`, `Q-xx`, `E2E-xx`, mã test `Tx`, kịch bản demo `D1`–`D11`. Báo cáo chỉ dùng mã của môn học (`YCNV-xx`, `BMx`, `QĐx.y`); ánh xạ sang mã nội bộ ghi ở `TRUY-VET.md`. Mã lỗi API (`RESOURCE_NOT_FOUND`...) chỉ được dùng khi kèm nghĩa ngay cạnh.
- Mã màn hình `C-xx`/`S-xx`/`A-xx` kèm tên màn hình ở lần đầu xuất hiện trong mỗi chương, ví dụ `C-09` (Chi tiết booking).
- Mã báo cáo tự đặt (`YCNV-xx`, `BMx`, `QĐx`...) và từ viết tắt (OTA, IPN, CSRF...) được giải thích trước hoặc ngay tại lần dùng đầu tiên.
- Không bảo người đọc tra tài liệu nội bộ ("xem PRD §5", "theo TDD §6", "xem APP_FLOW §2"). Thông tin cần thì chép hoặc tóm tắt trực tiếp vào báo cáo.
- **Cô đọng, tránh phình độ dài:** không lặp lại nguyên văn nội dung đã trình bày ở chương trước (chỉ dẫn chiếu `YCNV-xx`, `QĐx.y`, `BMx` hoặc mục tương ứng); không trộn chi tiết mã nguồn/lệnh CLI/tên index/thư viện cài đặt vào các chương phân tích tổng quan và yêu cầu (Chương 1–2).

**Đọc trước khi viết bất kỳ nội dung nào:** [`docs/guide/REPORT_GUIDELINE.md`](../docs/guide/REPORT_GUIDELINE.md). Phần 1 của file đó là quy tắc bắt buộc (giữ nguyên thuật ngữ tiếng Anh, văn phong kỹ thuật, zero hallucination, Mermaid, placeholder ảnh, giữ đúng cột bảng). Phần 2 là dàn ý đối chiếu từ `NOI DUNG CUON BAO CAO.docx`. File này chỉ bổ sung những gì guideline chưa nói.

**Không áp dụng [`docs/guide/REPORT_FORMAT.md`](../docs/guide/REPORT_FORMAT.md) cho bố cục trang của các file trong `report/`.** File đó quy định hình thức khi dàn trang trên Word/Google Docs (font Times New Roman 13, giãn dòng 1.5, lề, đánh số tiểu mục tối đa 4 cấp, mục lục). Tuy nhiên, riêng phần **Tài liệu tham khảo** (Phụ lục 4–5 của `REPORT_FORMAT.md`) và **cách dẫn chiếu hình/bảng** ("xem Hình 5.1", "Bảng 6.1", không viết "hình dưới đây") nên tuân thủ ngay từ Markdown để khi chuyển sang Word không phải sửa lại.

## 1. Cấu trúc file

Mỗi chương hoặc phần cuối là một file Markdown riêng, đặt trực tiếp trong `report/`:

| File                           | Nội dung                                                                             |
| ------------------------------ | ------------------------------------------------------------------------------------ |
| `00-trang-bia.md`              | Trang bìa                                                                            |
| `01-gioi-thieu.md`             | Chương 1. Giới thiệu tổng quan về đề tài                                             |
| `02-yeu-cau.md`                | Chương 2. Xác định và mô hình hóa yêu cầu phần mềm                                   |
| `03-thiet-ke-he-thong.md`      | Chương 3. Thiết kế hệ thống                                                          |
| `04-thiet-ke-du-lieu.md`       | Chương 4. Thiết kế dữ liệu                                                           |
| `05-thiet-ke-giao-dien.md`     | Chương 5. Thiết kế giao diện                                                         |
| `06-cai-dat-va-thu-nghiem.md`  | Chương 6. Cài đặt và thử nghiệm                                                      |
| `07-ket-luan.md`               | Kết luận                                                                             |
| `08-tai-lieu-tham-khao.md`     | Tài liệu tham khảo                                                                   |
| `09-phan-cong-cong-viec.md`    | Bảng phân công công việc (PCCV)                                                      |
| `SCREENSHOTS.md`               | Danh sách ảnh chụp màn hình người dùng cần chụp                                      |
| `images/`                      | Ảnh chụp màn hình do người dùng thêm vào                                             |
| `TRUY-VET.md`                  | Ánh xạ `YCNV`/`QĐ` sang `FR`/`BR`/`NFR` của PRD; dùng nội bộ, không đưa vào báo cáo  |

- Mỗi file bắt đầu bằng một heading `#` là tên chương/phần. Mục con đánh số theo dàn ý: `## 5.1`, `### 5.3.1` (tối đa 4 cấp khi dàn trang).
- Hình và bảng đánh số theo chương: `Hình 5.1`, `Bảng 5.1`, ghi chú thích ngay dưới hình, ngay trên bảng.
- Không gộp nhiều chương vào một file.

## 2. Nguồn dữ liệu

Mọi nội dung về hệ thống phải lấy từ các nguồn dưới đây. Khi nêu yêu cầu hoặc quy định, viết nội dung bằng lời và dùng mã của môn học, không chép mã `FR-xx`/`BR-xx`/`NFR-xx`/`D1`–`D11`/`E2E-xx` của nguồn (quy tắc "Người đọc báo cáo" ở đầu file). Mỗi khi thêm hoặc sửa một quy định, cập nhật ánh xạ của nó trong `TRUY-VET.md`; khi viết chương 3–6 hoặc đối chiếu với code, tra file đó để biết `QĐx.y` ứng với `BR-xx` nào.

| Chương / Phần           | Nguồn trong repo                                                                                                                                               | Slide / tài liệu môn học                                                                                                                              |
| ----------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1                       | `docs/PRD.md` §1–3; quy trình thực hiện: `docs/superpowers/plans/2026-10-09-00-roadmap.md`                                                                      | `NOI DUNG CUON BAO CAO.docx`                                                                                                                          |
| 2.1                     | `docs/PRD.md` §5 (FR), §6 (BR), §7 (tham số hệ thống), §8 (NFR)                                                                                                | `docs/ref/software/CHUONG 2 - XAC DINH YEU CAU.pdf`                                                                                                   |
| 2.2                     | `docs/PRD.md` §5–7; màn hình và form: `docs/APP_FLOW.md`; luồng xử lý: `docs/TDD.md` §6 và source code `backend/`                                              | `CHUONG 3 - PHAN TICH YEU CAU.pdf`, `CHUONG 3 - PHAN TICH YEU CAU (tiep theo).pdf`, `CHUONG 3 - HUONG DAN MO HINH HOA YEU CAU THAY DOI QUI DINH.pdf`  |
| 3                       | `docs/TDD.md` §1–3; `docker-compose.yml`; mục "Backend architecture" trong `CLAUDE.md` gốc                                                                     | `CHUONG 4 - THIET KE HE THONG.pdf`, `CHUONG 4 - Vi du Kien truc 3 lop.pdf`                                                                            |
| 4                       | `docs/BACKEND_SCHEMA.md` (DDL §5, quan hệ §3, enum §4, ràng buộc §6); migration `backend/src/main/resources/db/migration/`                                     | `CHUONG 6 - THIET KE DU LIEU.pdf`, `CHUONG 6 - THIET KE DU LIEU (tiep theo).pdf`                                                                      |
| 5 (Thiết kế giao diện)  | `docs/APP_FLOW.md` (§1 sơ đồ điều hướng, §2 danh sách 28 màn hình `C-01`–`C-12`, `S-01`–`S-06`, `A-01`–`A-10`); `DESIGN.md`; source code thực tế `frontend/src/app/` và `frontend/src/components/` (gồm cả 3 trang chính sách `/chinh-sach/*` nếu đưa vào); `report/02-yeu-cau.md` (`BM1`–`BM14`) | `NOI DUNG CUON BAO CAO.docx` (mục 5)                                                                                                                  |
| 6 (Cài đặt & thử nghiệm) | `report/02-yeu-cau.md` & `report/TRUY-VET.md` (đối chiếu 13 `YCNV` và NFR); `docs/superpowers/plans/2026-10-09-00-roadmap.md` (§2 trạng thái hoàn thành); `docs/DEMO.md` (11 kịch bản nghiệm thu); `docs/E2E_TEST_SCENARIOS.md`; bộ kiểm thử thực tế trong `backend/src/test/`, `frontend/e2e/`, `scripts/perf.mjs`, `.github/workflows/ci.yml` | `NOI DUNG CUON BAO CAO.docx` (mục 6)                                                                                                                  |
| Kết luận                | `report/01-gioi-thieu.md` (mục tiêu 1.1.2, Bảng 1.3 Out-of-Scope); `docs/PRD.md` §3; kết quả thực tế từ Chương 6                                               | `NOI DUNG CUON BAO CAO.docx` (Kết luận)                                                                                                               |
| Tài liệu tham khảo      | Tài liệu, chuẩn và công nghệ thực sự có nhắc/trích dẫn trong Chương 1–6 (`docs/ref/software/`, VNPay 2.1.0, RFC 9457, ISO 3166-1, IATA, IANA, Spring Boot, Next.js, PostgreSQL) | `docs/guide/REPORT_FORMAT.md` (Phụ lục 4–5)                                                                                                           |
| Bảng PCCV               | Danh sách 5 thành viên và MSSV Nhóm 14 (trang bìa / Bảng 1.6 Chương 1); xác nhận bài tập và tỉ lệ % đóng góp chờ người dùng cung cấp                           | `NOI DUNG CUON BAO CAO.docx` (Bảng PCCV)                                                                                                              |

- Khi tài liệu và source code mâu thuẫn, source code là hiện trạng thật; ghi mâu thuẫn vào ghi chú `CẦN BỔ SUNG` (mục 5) để người dùng quyết định.
- Đọc slide bằng cách mở trực tiếp file PDF (không dùng `pdftotext` vì làm mất dấu tiếng Việt và bỏ qua hình vẽ).
- Thắc mắc về phương pháp của môn học (cách phân loại yêu cầu, ký hiệu DFD, thuật toán thiết kế dữ liệu...) thì tra slide, không dựa vào kiến thức chung.

## 3. Phương pháp của môn học theo từng chương

Báo cáo trình bày theo đúng phương pháp trong slide và khung `NOI DUNG CUON BAO CAO.docx`, kể cả khi hệ thống thật được xây dựng theo cách khác.

### Chương 2.1. Phân loại yêu cầu

- **Yêu cầu nghiệp vụ:** lưu trữ, tra cứu, tính toán, kết xuất. Mỗi yêu cầu gắn với biểu mẫu (`BMx`) và quy định (`QĐx.y`) liên quan.
- **Yêu cầu chất lượng:** tính tiến hóa, tính tiện dụng, tính hiệu quả, tính tương thích.
- **Yêu cầu hệ thống:** tính an toàn, tính bảo mật.
- Tham số hệ thống mà Admin thay đổi được (PRD §7) là căn cứ cho tính tiến hóa ("thay đổi quy định").

### Chương 2.2. Sơ đồ luồng dữ liệu (DFD)

Mỗi yêu cầu nghiệp vụ có một mục gồm 4 phần theo thứ tự:

1. **Biểu mẫu và quy định liên quan:** bảng các trường của biểu mẫu (`BMx`, lấy từ `APP_FLOW.md` và request DTO) và liệt kê mã `QĐx.y` áp dụng (không chép lại toàn bộ lời quy định đã nêu ở 2.1.1).
2. **Sơ đồ:** vẽ đủ 4 tác nhân (Người dùng, Thiết bị nhập, Thiết bị xuất, Bộ nhớ phụ) và 6 luồng D1–D6 theo mẫu ở mục 4.
3. **Mô tả các luồng dữ liệu:** D1 từ người dùng; D2 từ thiết bị nhập khác chuẩn; D3 đọc từ bộ nhớ phụ; D4 ghi xuống bộ nhớ phụ; D5 xuất ra thiết bị xuất khác chuẩn; D6 trả về người dùng. Luồng không có ghi `Không có` (có thể gom trên một dòng như `D2, D5: Không có` để gọn). D là dữ liệu, không phải hành động.
4. **Thuật toán:** các bước `B1, B2, ...` theo khung của slide, dẫn chiếu mã `QĐx.y` gọn gàng và khớp logic thật trong source code.

Với yêu cầu **thay đổi quy định** (2.2.14): các tham số dùng chung biểu mẫu `BM14` (`A-09 Tham số hệ thống`) và cùng luồng cập nhật được **gộp thành 1 DFD chung** kèm bảng tổng hợp toàn bộ 8 tham số (mặc định, khoảng `[min, max]`, ràng buộc chéo, `QĐx.y` bị tác động), theo đúng tinh thần gộp tham số ở trang 6 của slide `HUONG DAN MO HINH HOA YEU CAU THAY DOI QUI DINH`.

### Chương 3. Thiết kế hệ thống

- Trình bày theo 3 bước thiết kế kiến trúc trong slide: phân rã hệ thống thành các thành phần, bố trí các thành phần, thiết lập quan hệ giữa chúng.
- Xác định kiểu kiến trúc theo slide (3 lớp Presentation/Business/Data, Client–Server) rồi ánh xạ vào công nghệ thật (Next.js, Spring Boot modular monolith, PostgreSQL, VNPay, SMTP).
- Mục 3.2 dùng đúng bảng 3 cột `STT | Thành phần | Diễn giải`, theo cách trình bày của slide `Vi du Kien truc 3 lop`.

### Chương 4. Thiết kế dữ liệu

Dàn ý 4.1–4.4 nằm trong guideline. Nội dung từng bước ở 4.1 theo thuật toán trong slide chương 6:

- **Bước 1..13:** lần lượt xét từng yêu cầu nghiệp vụ của chương 2 theo đúng thứ tự ở 2.1. Với mỗi yêu cầu:
  - _Tính đúng đắn:_ biểu mẫu (`BMx`), sơ đồ luồng dữ liệu (`Hình 2.x`), thuộc tính mới, bảng mới/bổ sung, thuộc tính trừu tượng (khóa chính) và sơ đồ logic tăng dần.
  - _Tính tiến hóa:_ quy định (`QĐx.y`), dẫn chiếu `Hình 2.15` (`Bảng 2.15`) nếu có tham số động mới, bảng `system_settings` (bảng `THAMSO`), cột snapshot và cơ chế đáp ứng. Không lặp lại chi tiết kiểu dữ liệu hay biểu thức SQL `CHECK` đã có ở mục 4.4.
- **4.1.14 và 4.1.15:** bổ sung bảng cho yêu cầu bảo mật (`password_reset_tokens`) và xét ngắn gọn yêu cầu hiệu quả (thuộc tính tính toán, chỉ mục, tách bảng, mức chuẩn hóa, kiểu mã hóa).
- Sơ đồ logic hoàn chỉnh (4.2) khớp toàn bộ `BACKEND_SCHEMA.md` (20 bảng, 35 khóa ngoại).
- 4.3 liệt kê mọi bảng (3 cột `STT | Tên bảng dữ liệu | Diễn giải`). 4.4 mô tả từng bảng (5 cột `STT | Thuộc tính | Kiểu dữ liệu | Ràng buộc | Diễn giải`) khớp DDL; dùng tên bảng và cột thật (`snake_case`).

### Chương 5. Thiết kế giao diện

Theo đúng cấu trúc mục 5 của `NOI DUNG CUON BAO CAO.docx`:

- **5.1. Sơ đồ liên kết các màn hình:** vẽ bằng Mermaid (mục 4), thể hiện luồng điều hướng giữa các nhóm màn hình Công khai, Khách hàng (`C-01`–`C-12`), Nhân viên (`S-01`–`S-06`), Quản trị viên (`A-01`–`A-10`) và cổng thanh toán ngoài VNPay; đối chiếu với `docs/APP_FLOW.md` §1 và thực tế route trong `frontend/src/app/`.
- **5.2. Danh sách các màn hình:** dùng đúng bảng 4 cột:
  `STT | Màn hình | Loại màn hình | Chức năng`
  - Cột `Màn hình` ghi cả mã và tên màn hình (ví dụ `C-01 — Trang chủ / Tìm chuyến`).
  - Cột `Loại màn hình` phân loại nhất quán theo môn học: *Màn hình chính*, *Màn hình tra cứu*, *Màn hình nhập liệu*, *Màn hình xử lý nghiệp vụ*, *Màn hình chi tiết / hiển thị*, *Màn hình quản trị danh mục*, *Màn hình báo cáo*.
  - Cột `Chức năng` tóm gọn 1 câu rõ ràng, nêu rõ vai trò sử dụng và dẫn chiếu `YCNV-xx` nếu tương ứng.
- **5.3. Mô tả các màn hình:** mỗi màn hình được mô tả gồm đúng 3 tiểu mục (`5.3.x`):
  - **a. Giao diện:** Agent chủ động khởi chạy ứng dụng và tự chụp màn hình bằng `playwright-cli` theo quy trình ở [`SCREENSHOTS.md`](SCREENSHOTS.md), kiểm tra ảnh trực quan rồi chèn trực tiếp vào báo cáo (và đánh dấu `x` trong `SCREENSHOTS.md`). Chỉ dùng placeholder khi không thể chạy ứng dụng cục bộ. Không tự bịa bố cục khác với `frontend/src/app/`.
  - **b. Mô tả các đối tượng trên màn hình:** giữ đúng bảng 5 cột `STT | Tên | Kiểu | Ràng buộc | Chức năng`.
    - Cột `Kiểu` ghi đúng loại control giao diện thật trong code (`Textbox`, `Password`, `Dropdown / Select`, `Datepicker`, `Checkbox`, `Radio`, `Button`, `Table / List`, `Tab`, `Badge`, `Modal / Dialog`, `Link`...).
    - Cột `Ràng buộc` ghi ngắn gọn điều kiện nhập/hiển thị thực tế từ code frontend (bắt buộc, độ dài, định dạng, điều kiện hiện/ẩn; dẫn chiếu `QĐx.y` thay vì chép dài dòng).
    - Không liệt kê các phần tử trang trí tĩnh (icon, tiêu đề phụ không tương tác) để tránh làm bảng dài thừa.
  - **c. Danh sách biến cố và xử lý tương ứng trên màn hình:** giữ đúng bảng 3 cột `STT | Biến cố | Xử lý`.
    - Ghi các biến cố thật trong code frontend (tải trang / `OnLoad`, thay đổi trường / `OnChange`, bấm nút / `OnClick`, lọc/sắp xếp, xác nhận modal...).
    - Cột `Xử lý` mô tả rõ luồng kiểm tra hợp lệ, gọi nghiệp vụ phía máy chủ (bằng lời, không cần chép toàn bộ URL API nếu không cần thiết), cập nhật giao diện hoặc điều hướng sang màn hình kế tiếp (kèm mã + tên màn hình) và thông báo lỗi.
- **Kiểm soát độ dài Chương 5:** Hệ thống có 28 màn hình chức năng (chưa tính 3 trang chính sách tĩnh). Trước khi viết chi tiết 5.3, cần đọc trực tiếp code `frontend/src/app/` để bảo đảm đúng 100% thực tế; trình bày súc tích từng bảng (mỗi ô 1 dòng ngắn gọn) để Chương 5 rõ ràng mà không bị phình trang. Các màn hình có chung thành phần dùng lại (ví dụ `S-02 Chi tiết booking` dùng lại phần hiển thị của `C-09`, hay các trang chính sách `/chinh-sach/*`) nêu rõ phần kế thừa và chỉ liệt kê các đối tượng/biến cố khác biệt.

### Chương 6. Cài đặt và thử nghiệm

Theo mục 6 của `NOI DUNG CUON BAO CAO.docx`:

- **Bảng đánh giá mức độ hoàn thành chức năng (bắt buộc):** giữ đúng bảng 4 cột:
  `STT | Chức năng | Mức độ hoàn thành (%) | Ghi chú`
  - Liệt kê đầy đủ các chức năng bám sát 13 yêu cầu nghiệp vụ (`YCNV-01`–`YCNV-13`) cùng các nhóm yêu cầu bổ trợ/chất lượng/hệ thống đã cam kết ở Chương 1–2 (quản lý tài khoản và đặt lại mật khẩu, quản trị danh mục/người dùng/tham số động, kiểm soát đồng thời, tự hủy giữ chỗ quá hạn, bảo mật phiên và phân quyền, triển khai đồng bộ).
  - Mức độ hoàn thành (%) phải trung thực theo hiện trạng source code và kết quả chạy thử nghiệm thực tế; nếu chức năng nào chỉ chạy ở môi trường sandbox (ví dụ VNPay Sandbox, Mailpit SMTP) hoặc có giới hạn đã biết thì ghi rõ ở cột `Ghi chú`.
- **Môi trường cài đặt và kết quả thử nghiệm (ngắn gọn, bổ trợ cho bảng trên):**
  - Tóm tắt công cụ và môi trường cài đặt thực tế (Java 21 / Spring Boot 4, Node.js 24 / Next.js 16, PostgreSQL 18, Docker Compose, VNPay Sandbox, Mailpit).
  - Trình bày kết quả kiểm thử tự động (Unit Test, Integration Test gồm kiểm thử tải đồng thời 20 luồng giữ chỗ, End-to-End Test theo các kịch bản nghiệp vụ, đo hiệu năng tìm kiếm) và quy trình CI. **Tuyệt đối không bịa số lượng ca kiểm thử hay thời gian phản hồi:** chỉ ghi số liệu đã chạy thực tế trong phiên làm việc hoặc đặt `[❓ CẦN BỔ SUNG: ...]` để người dùng chạy và điền.
  - Không đưa mã nội bộ (`D1`–`D11`, `E2E-xx`, `FR-xx`) vào báo cáo; diễn đạt bằng tên kịch bản tiếng Việt dễ hiểu.

### Kết luận

Theo `NOI DUNG CUON BAO CAO.docx`, gồm 2 phần rõ ràng, khách quan, không dùng văn phong quảng cáo:

1. **Đánh giá ưu điểm và khuyết điểm của phần mềm:**
   - _Ưu điểm:_ đối chiếu trực tiếp với 5 mục tiêu ở Chương 1 (1.1.2) và kết quả đạt được ở Chương 6 (đáp ứng trọn luồng đặt vé – thanh toán VNPay – hoàn/đổi – hủy chuyến – báo cáo; kiểm soát đồng thời không bán vượt ghế; tham số nghiệp vụ động và snapshot chống ảnh hưởng booking cũ; kiến trúc modular monolith rõ ranh giới; kiểm thử tự động đa tầng và đóng gói triển khai đồng bộ).
   - _Khuyết điểm / hạn chế hiện tại:_ nêu thẳng thắn dựa trên thực tế hệ thống và Bảng 1.3 (dữ liệu lịch bay/kho ghế mô phỏng do Admin nhập, chưa kết nối GDS/NDC thật; thanh toán mới dừng ở VNPay Sandbox và email thử nghiệm Mailpit; chưa hỗ trợ chọn ghế trên sơ đồ tàu bay, hoàn/đổi lẻ từng hành khách, đa tiền tệ hay check-in trực tuyến).
2. **Hướng phát triển để hoàn thiện phần mềm:** đề xuất thực tế, xuất phát trực tiếp từ các giới hạn ở Bảng 1.3 (kết nối API hãng bay / GDS-NDC, tích hợp thêm cổng thanh toán và hỗ trợ đa tiền tệ, chọn chỗ ngồi và suất ăn, hoàn/đổi linh hoạt từng hành khách hoặc từng chặng, hành trình đa chặng multi-city, thông báo SMS/Push và check-in trực tuyến). **Không nhắc tới trợ lý đặt vé AI.**

### Tài liệu tham khảo

- Trình bày đúng quy định Phụ lục 4 và Phụ lục 5 của [`docs/guide/REPORT_FORMAT.md`](../docs/guide/REPORT_FORMAT.md):
  - Phân tách hai nhóm **Tiếng Việt** và **Tiếng Anh**, đánh số liên tục `[1]`, `[2]`, ...
  - Xếp thứ tự ABC theo tên tác giả (người Việt theo tên, giữ nguyên thứ tự họ tên; người nước ngoài theo họ; cơ quan/tổ chức theo chữ đầu tên cơ quan).
  - Đủ thông tin: tác giả/cơ quan, (năm), *tên tài liệu/sách in nghiêng*, nhà xuất bản/nguồn (kèm URL và ngày truy cập nếu là tài liệu kỹ thuật trực tuyến).
- **Zero hallucination:** chỉ liệt kê tài liệu có thật và thực sự được sử dụng/trích dẫn trong báo cáo (slide môn Nhập môn Công nghệ Phần mềm — Khoa CNPM, Trường ĐH CNTT; tài liệu kỹ thuật VNPay 2.1.0, RFC 9457, chuẩn IATA/ISO 3166-1/IANA, tài liệu chính thức Spring Boot, Spring Modulith, Next.js, PostgreSQL). Không tự bịa sách hay bài báo không tồn tại.

### Bảng phân công công việc (PCCV)

- Giữ đúng cấu trúc hàng và ý nghĩa của mẫu bảng trong `NOI DUNG CUON BAO CAO.docx`, điều chỉnh số cột thành viên theo đúng **5 sinh viên Nhóm 14** (dùng MSSV thực tế từ trang bìa):
  - Cột: `Công việc | 23520246 | 23520201 | 23520537 | 23521411 | 23521253` (kèm chú thích họ tên tương ứng từng MSSV ngay trên hoặc dưới bảng để giảng viên dễ tra cứu).
  - Các dòng **Bài tập trên lớp** (`Bài tập Xác định yêu cầu`, `Bài tập Phân tích qui định`): đánh dấu `x` xác nhận tham gia.
  - Các dòng **Đồ án** (`1. Giới thiệu tổng quan về đề tài, mô tả qui trình thực hiện các công việc chính của đề tài`, `2. Xác định và mô hình hóa yêu cầu phần mềm`, `3. Thiết kế hệ thống`, `4. Thiết kế dữ liệu`, `5. Thiết kế giao diện`, `6. Cài đặt`, `7. Kiểm thử`): đánh dấu `x`.
  - Dòng cuối: `Mức độ đóng góp cho kết quả của đồ án (%)` — tổng bằng `100%`.
  - Dòng ghi chú dưới bảng: thời gian thực hiện (`12 tuần`, khớp Chương 1).
- **Bắt buộc không tự bịa số liệu đóng góp:** mọi ô đánh dấu tham gia bài tập và tỉ lệ `%` đóng góp của từng thành viên phải đặt ghi chú `[❓ CẦN BỔ SUNG: Nhóm xác nhận dấu x và điền tỉ lệ % đóng góp của 5 thành viên (tổng = 100%)]` để nhóm tự điền chính xác.

## 4. Sơ đồ Mermaid

Mọi sơ đồ dùng block ` ```mermaid `. Bọc nhãn có dấu ngoặc, dấu `/` hoặc dấu `:` trong nháy kép (`P(("Đặt vé"))`, `A["Next.js (frontend)"]`) để Mermaid không lỗi cú pháp.

- **DFD (chương 2.2):** giữ nguyên bố cục và tên tác nhân, chỉ đổi tên xử lý:

```mermaid
flowchart LR
    U["Người dùng"]
    IN["Thiết bị nhập"]
    OUT["Thiết bị xuất"]
    P(("Tên xử lý"))
    DB[("Bộ nhớ phụ")]
    U -- D1 --> P
    P -- D6 --> U
    IN -- D2 --> P
    P -- D5 --> OUT
    DB -- D3 --> P
    P -- D4 --> DB
```

- **Kiến trúc (chương 3):** `flowchart TB` với mỗi lớp là một `subgraph`.
- **Sơ đồ logic (chương 4):** `erDiagram`, ghi `PK`/`FK` và quan hệ 1-n đúng với khóa ngoại trong DDL. Khi giữa 2 bảng có 2 liên kết song song, dùng nhãn ngắn gọn để tránh chồng chữ khi xuất ảnh.
- **Sơ đồ liên kết màn hình (chương 5.1):** `flowchart LR` hoặc `flowchart TB` chia `subgraph` theo vai trò (`Công khai`, `Khách hàng`, `Nhân viên`, `Quản trị viên`) và nút ngoài `VNPay`, gắn mã + tên ngắn màn hình (VD `C07["C-07 Đặt vé"]`) để dễ đọc trên khổ A4.

## 5. Ảnh chụp màn hình và thông tin còn thiếu

**Ảnh chụp màn hình.** Ảnh giao diện chỉ đặt ở mục 5.3 "Mô tả các màn hình" của Chương 5 (Thiết kế giao diện). Chương 1–4 không chèn ảnh màn hình, để các chương không trùng nhau: biểu mẫu ở Chương 2 là phiếu nghiệp vụ, trình bày bằng bảng các trường dữ liệu, không phải màn hình đã cài đặt.

Agent **chủ động khởi chạy hệ thống (chỉ 4 service `postgres`, `mailpit`, `backend`, `frontend` — không chạy `agent`) và tự chụp màn hình bằng `playwright-cli`** theo đúng quy trình trong [`SCREENSHOTS.md`](SCREENSHOTS.md) (đọc thêm `.claude/skills/playwright-cli/SKILL.md`), ẩn mục `a[href="/assistant"]` khỏi header trước khi chụp màn hình khách hàng, kiểm tra trực quan từng ảnh để bảo đảm không có lỗi/trạng thái trống/chữ "Trợ lý đặt vé", lưu vào `report/images/` theo mẫu `ch<số chương>-<mã màn hình>-<mô-tả-ngắn>.png`, chèn trực tiếp vào báo cáo và đánh dấu `x` trong `SCREENSHOTS.md`:

```markdown
![Hình 5.3: Màn hình C-07 Đặt vé](images/ch5-c07-dat-ve.png)
```

Chỉ đặt placeholder dự phòng khi môi trường không thể khởi chạy Docker/ứng dụng hoặc bị chặn bởi tác nhân ngoài (như CAPTCHA):

```markdown
[👉 CHÚ Ý: Người dùng chèn ảnh chụp màn hình C-07 Đặt vé tại đây]

<!-- ![Hình 5.3: Màn hình C-07 Đặt vé](images/ch5-c07-dat-ve.png) -->
```

**Thông tin còn thiếu.** Khi nguồn ở mục 2 không có thông tin cần cho nội dung hoặc bảng biểu (ví dụ: tỉ lệ % đóng góp trong PCCV, số liệu test chưa chạy), đặt ghi chú sau tại đúng vị trí, rồi viết tiếp phần còn lại:

```markdown
[❓ CẦN BỔ SUNG: <thông tin cần người dùng cung cấp hoặc quyết định>]
```

## 6. Hoàn thành một chương

Một chương hoặc phần cuối chỉ được coi là xong khi:

- Mọi mục trong dàn ý của guideline và `NOI DUNG CUON BAO CAO.docx` đều có nội dung hoặc ghi chú `CẦN BỔ SUNG`.
- Mọi yêu cầu nghiệp vụ ở 2.1 đều có mục DFD ở 2.2 (Chương 2), bước tương ứng ở 4.1 (Chương 4) và dòng đánh giá hoàn thành ở Chương 6.
- Ở Chương 5: mọi màn hình liệt kê trong `5.2` đều có trong sơ đồ `5.1` và có mục mô tả tương ứng ở `5.3` (hoặc ghi rõ kế thừa nếu dùng lại màn hình); ảnh chụp màn hình đã được Agent tự chụp, kiểm tra trực quan, lưu trong `report/images/`, chèn trực tiếp vào `05-thiet-ke-giao-dien.md` và đánh dấu `x` trong `SCREENSHOTS.md` (trừ trường hợp có lý do kỹ thuật không chạy được app thì mới để placeholder).
- Ở Chương 6: không có số liệu kiểm thử bịa đặt; mọi trạng thái hoàn thành khớp hiện trạng source code.
- Ở Kết luận, Tài liệu tham khảo và PCCV: không nhắc AI booking agent, không bịa nguồn trích dẫn, không tự điền % đóng góp của thành viên.
- Mọi bảng giữ đúng số cột và tên cột của guideline; hình/bảng đánh số liên tục không khuyết số.
- Không còn mã nội bộ (`FR-xx`, `BR-xx`, `NFR-xx`, `D1`–`D11`, `E2E-xx`), mã màn hình hay từ viết tắt nào mà người đọc ở đầu file không hiểu được.

Cuối lượt làm việc, báo lại cho người dùng danh sách các ghi chú `CẦN BỔ SUNG`, danh sách ảnh đã tự chụp (và các ảnh còn thiếu cần người dùng hỗ trợ, nếu có).
