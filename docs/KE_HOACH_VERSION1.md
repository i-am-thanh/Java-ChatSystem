# KẾ HOẠCH FINAL PROJECT LẦN 1 (V1)

**Hạn nộp:** 23h00, Chủ nhật 22/11/2026
**Phạm vi V1** (theo [`PHAN_CONG_CONG_VIEC.md`](PHAN_CONG_CONG_VIEC.md), mục 3): giao diện 21 màn hình chạy trên dữ liệu mẫu (`MockDatabase`), script SQL PostgreSQL, báo cáo.


---

## 1. Tổng quan mốc

| Mốc | Thời hạn | Kết quả phải có |
|---|---|---|
| 0. Chốt nền | 21h, Thứ Năm 12/11 | Cả nhóm chạy được app; chốt model, enum, chữ ký hàm BUS; khung điều hướng sẵn sàng |
| 1. Đợt 1 | 21h, Chủ nhật 15/11 | Các màn hình lõi chạy trên dữ liệu mẫu; họp demo nội bộ 30 phút |
| 2. Đóng băng tính năng | 21h, Thứ Tư 18/11 | Đủ 21 màn hình; sau mốc này chỉ sửa lỗi |
| 3. Hoàn thiện | 21h, Thứ Sáu 20/11 | Build sạch, ảnh chụp màn hình, phần báo cáo của từng người gửi Vy |
| 4. Bản nộp | 21h, Thứ Bảy 21/11 | Báo cáo hoàn chỉnh, gói nộp đã đóng; cả nhóm duyệt |
| Nộp | 20h, Chủ nhật 22/11 | Nộp bài (hạn chót 23h) |

---

## 2. Chi tiết theo giai đoạn

### Giai đoạn 0: Chốt nền (Thứ Tư 11/11 đến Thứ Năm 12/11)

| Người | Việc |
|---|---|
| Cả nhóm | Lấy bản mới nhất, chạy `mvn clean package`, mở `UserApp` và `AdminApp`. Đăng nhập thử bằng `nguyenvana` / `Pass@123`. |
| Cả nhóm | Duyệt model và enum dùng chung (`Message`, `MessageStatus`, `ConversationMember`, `SpamReport`, `User`...). Nếu cần đổi trường, báo người sở hữu trước 21h 12/11. |
| Vy | Liệt kê dữ liệu mẫu còn thiếu cho U01 đến U08, A01, A02, gửi Thành. |
| Trang | Xác nhận cách gắn màn hình vào `MainFrame`, `AdminFrame`, `Navigator`; thêm chỗ mở U10, U11, U12 từ `ChatPanel`. Liệt kê dữ liệu mẫu còn thiếu cho chat và nhóm, gửi Thành. |
| Thành | Gửi bảng phân công và kế hoạch này cho nhóm. Bổ sung `MockDataSeeder` theo yêu cầu của Vy và Trang, đồng bộ `90_seed.sql`. |

### Giai đoạn 1: Màn hình lõi (Chủ nhật 15/11)

| Người | Việc | FR chính |
|---|---|---|
| Vy | U01 Đăng nhập (chặn tài khoản LOCKED, ghi `LoginHistory`), U02 Đăng ký (kiểm tra chính sách mật khẩu, username và email trùng), U03 Quên mật khẩu, U04 Hồ sơ và đổi mật khẩu | USR-01.01 đến .05 |
| Vy | A01 Quản lý người dùng: bảng, lọc, sắp xếp | ADM-01.01 đến .03 |
| Trang | U09 Khung chat: danh sách hội thoại, lịch sử, gửi tin (chỉ khi đã là bạn), hiển thị trạng thái đã gửi/đã nhận/đã đọc, hiển thị tin đã thu hồi | USR-03.01 đến .05 |
| Trang | U10 Tìm, xóa, thu hồi: xóa phía tôi, thu hồi, xóa toàn bộ (`cleared_before`), tìm trong một chat và mọi chat | USR-03.06 đến .11 |
| Thành | A04 Báo cáo spam (lọc theo ngày và username, khóa người bị báo cáo), A05 Đăng ký mới, A07 Thống kê bạn bè (cột 2 gồm cả bạn trực tiếp, không trùng) | ADM-04, ADM-05, ADM-07 |
| Thành | Hoàn chỉnh `SpamReportBUS` và viết unit test | USR-05.01 |


### Giai đoạn 2: Phần còn lại (Thứ Tư 18/11)

| Người | Việc | FR chính |
|---|---|---|
| Vy | U05 Bạn bè và bạn online, U06 Lời mời, U07 Tìm người, U08 Hủy bạn và block (BR-02.01 đến .05) | USR-02.01 đến .13 |
| Vy | A01 phần thêm, sửa, xóa, khóa, mở khóa, đặt lại mật khẩu, xem lịch sử đăng nhập và bạn bè; A02 Nhật ký đăng nhập | ADM-01.04 đến .11, ADM-02 |
| Trang | U11 Nhóm: tạo (BR-04.01, .02), đổi tên, thêm thành viên, gán admin (tối đa 3), xóa thành viên (chỉ admin), nhắn nhóm, cờ mã hóa | USR-04.01 đến .07 |
| Trang | U12 giao diện: `LlmAssistDialog` gọi `LlmAssistBUS.rewrite()`, `ReportSpamDialog` gọi `SpamReportBUS.report()` | USR-03.12, USR-05.01 |
| Trang | A03 Danh sách nhóm, thành viên và admin | ADM-03 |
| Thành | A06 Biểu đồ đăng ký, A09 Biểu đồ hoạt động (đủ 12 tháng, kể cả tháng bằng 0), A08 Thống kê hoạt động (lọc theo số lần mở app) | ADM-06, ADM-08, ADM-09 |
| Thành | `LlmAssistBUS` (V1 giả lập); đối chiếu `MockDataSeeder` với `90_seed.sql` | USR-03.12 |

### Giai đoạn 3: Hoàn thiện (Thứ Sáu 20/11)

| Người | Việc |
|---|---|
| Cả nhóm | Ghép, `mvn clean package` không lỗi, chạy hai app trên Windows và bấm qua mọi màn hình của mình. |
| Cả nhóm | Chụp ảnh màn hình của mình vào `docs/screenshots/` (đặt tên theo mã, ví dụ `U09_chat.png`). |
| Cả nhóm | Gửi Vy phần báo cáo của mình: màn hình, FR đã làm, ảnh, khó khăn. Điền `ai-log/AI_USAGE_LOG.md` phần của mình. |
| Thành | Chạy lại SQL 00 → 90 trên CSDL trống; cập nhật `docs/database/ERD.md` nếu schema đổi. |


### Giai đoạn 4: Báo cáo và đóng gói (Thứ Bảy 21/11)

| Người | Việc |
|---|---|
| Vy | Tổng hợp báo cáo V1 trong `docs/report/`, điền tỷ lệ đóng góp theo việc thực tế. |
| Thành | Đóng gói gói nộp theo danh sách kiểm tra bên dưới. |
| Cả nhóm | 21h: duyệt bản nộp cuối (báo cáo, chạy thử gói nộp trên một máy khác). |

### Chủ nhật 22/11: Dự phòng và nộp

- Sáng và chiều: chỉ sửa lỗi chặn (không chạy được, thiếu file).
- **20h00:** Nộp bài. Hạn chót 23h00.

---

## 3. Danh sách kiểm tra trước khi nộp

- [ ] `mvn clean package` thành công từ bản sạch
- [ ] `UserApp` và `AdminApp` chạy được; đủ 21 màn hình mở được, không lỗi
- [ ] Tài khoản mẫu trong `README.md` đăng nhập được
- [ ] `script/` chạy được 00 → 90 trên CSDL trống
- [ ] `docs/database/ERD.md` khớp với SQL
- [ ] `docs/screenshots/` có ảnh đủ màn hình
- [ ] Báo cáo V1 hoàn chỉnh, có tỷ lệ đóng góp
- [ ] `ai-log/AI_USAGE_LOG.md` mỗi người đã điền
- [ ] Đã đối chiếu yêu cầu nộp trong `project_java.docx`

---

## 4. Rủi ro và cách xử lý

| Rủi ro | Cách xử lý |
|---|---|
| U09 và U10 nặng nhất, dễ trễ | Kiểm tra tại M1; nếu trễ, Thành nhận bớt U10 hoặc A03 |
| Sửa model dùng chung làm hỏng code người khác | Báo người sở hữu và Trang (khung) trước khi sửa `common`, `pom.xml`, `navigation` |
| Ghép code sát hạn | Ghép thử sau mỗi mốc M1, M2, không dồn tới cuối |
| Máy thành viên khác JDK | Thống nhất JDK 17 trở lên; build thử trên Windows của cả ba người ở Mốc 0 |
