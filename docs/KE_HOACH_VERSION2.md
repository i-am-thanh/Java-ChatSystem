# KẾ HOẠCH VÀ PHÂN CÔNG FINAL PROJECT LẦN 2 (V2)

**Hạn nộp (dự kiến):** 23h00, Thứ Bảy 12/12/2026. Nhóm nộp trước 20h00 để dự phòng. *Đề không ghi ngày, cần đối chiếu lại trên Moodle.*
**Thời gian thực hiện:** 27/11/2026 đến 12/12/2026 (15 ngày).
**Thành viên:** TV1 Vy (Cao Hải Vy, 24127598), TV2 Trang (Nguyễn Lâm Thảo Trang, 24127566), TV3 Thành (Lê Tấn Thành, 24127540, nhóm trưởng).

**Phạm vi V2:** chuyển toàn bộ hệ thống từ `MockDatabase` sang mô hình Client–Server chạy thật: **PostgreSQL**, **TCP Socket + TLS**. Hoàn thiện các phần V1 còn tĩnh hoặc giả lập (`U10`, `U12`, `A03`, LLM). Đóng gói **JAR + file cấu hình ngoài JAR**. Quay **video demo YouTube**. Hoàn thiện **Báo cáo V2** và **Báo cáo tự đánh giá**.

---

## 1. Yêu cầu nộp V2 (Final Project.pdf, trang 4–5)

| Thư mục / tập tin | Nội dung |
|---|---|
| `src/` | Mã nguồn **chạy được** của 2 phân hệ (`common`, `user`, `admin`, `server`). |
| `release/` | Ít nhất 2 JAR (quản lý, người dùng); nhóm có thêm `server.jar`. 1 file cấu hình: chỉ sửa thông tin trong file là chạy được JAR. |
| `script/` | Script tạo CSDL và dữ liệu mẫu, chạy sạch trên CSDL trống. |
| `git/` | Ảnh commit của từng thành viên. Thành viên không có commit bị 0 điểm. |
| Báo cáo | Thông tin nhóm; công việc từng thành viên; bảng đóng góp (tổng 100); chức năng và kỹ thuật nổi bật hoặc làm thêm; thiết kế hệ thống; thiết kế CSDL; hướng dẫn sử dụng (có hình); link YouTube demo; link GitHub. |
| Báo cáo tự đánh giá | **Theo mẫu của giảng viên. Không có là 0 điểm.** Cần lấy mẫu ngay. |

Sai cấu trúc file nén hoặc báo cáo thiếu nội dung: 0 điểm.

---

## 2. Hiện trạng sau V1 (commit `921d524`)

- Cả 11 DAO (`user/dao`, `admin/dao`) vẫn đọc và ghi `MockDatabase`; chưa có JDBC, driver PostgreSQL hay module `server`.
- `A03` còn số liệu gõ cứng (`"12 nhóm"`, `"Thành viên (4)"`). `LlmAssistBUS` còn giả lập. Chat chưa có realtime.
- Bảng `users` **chưa có cột vai trò** để phân biệt Admin. `AdminApp` mở thẳng `AdminFrame`, chưa có màn hình đăng nhập Admin.
- Thuận lợi: script `00` đến `90` đã có. Mật khẩu mẫu đã băm BCrypt bằng `pgcrypto` (`$2a$`), nên dùng jBCrypt ở server là đọc được ngay.

---

## 3. Quyết định phải chốt ở Mốc 0 (Chủ nhật 29/11)

| # | Vấn đề | Đề xuất |
|---|---|---|
| Q1 | **Framework cho NFR-02** ("Backend dùng Java Framework") | Dùng **Hibernate (JPA)** cho tầng DAO trong module `server`; nhóm đã làm seminar Hibernate. Giao tiếp mạng vẫn dùng TCP Socket thuần (NFR-03). Phương án dự phòng: JDBC thuần, nhưng phải nêu rõ trong báo cáo vì không đáp ứng NFR-02. |
| Q2 | **Giao thức Client–Server** | Mỗi gói tin là một dòng JSON (Gson) qua `SSLSocket`. Có 3 loại gói: `request` (client hỏi), `response` (server trả lời, cùng `id`), `event` (server tự đẩy: tin nhắn mới, bạn online...). Ghi đặc tả vào `docs/PROTOCOL_V2.md`. |
| Q3 | **File cấu hình** | `config.properties` đặt **cạnh file JAR**. Repo chỉ commit `config.example.properties`; file `config.properties` thật đưa vào `.gitignore` (không lộ mật khẩu DB, SMTP, API key). |
| Q4 | **Ai kết nối CSDL** | Chỉ `server.jar` kết nối PostgreSQL. `user.jar` và `admin.jar` đều đi qua server, để server kiểm tra quyền (NFR-11, NFR-12, NFR-13). |
| Q5 | **Phân biệt Admin** | Thêm cột `users.role` (`USER`/`ADMIN`, mặc định `USER`) vào `01_accounts_social.sql` và `90_seed.sql`; thêm màn hình đăng nhập cho `AdminApp`. |
| Q6 | Hạn nộp và mẫu tự đánh giá | Nhóm trưởng xác nhận trên Moodle và gửi mẫu cho cả nhóm trước 29/11. |

---

## 4. Phân công V2

### 4.1. Tổng quan

| | **Vy (TV1)** | **Trang (TV2)** | **Thành (TV3, nhóm trưởng)** |
|---|---|---|---|
| Server, mạng | TLS (NFR-14), phiên đăng nhập và token (NFR-11), heartbeat phát hiện mất kết nối trong 30 giây (NFR-16), lỗi một client không làm dừng server (NFR-19) | Định tuyến tin nhắn realtime (NFR-07), tin offline (NFR-17), chịu tải 20 client, gửi tin dưới 1 giây, tải 100 tin dưới 2 giây (NFR-06, NFR-08); lớp kết nối phía client `ServerConnection` | **Khung server và giao thức**: module `server`, `ServerApp`, bộ điều phối request, `common/protocol`, đọc `config.properties` (NFR-15), kết nối CSDL, kiểm tra quyền Admin (NFR-12) |
| Nghiệp vụ và DAO | Đăng ký, đăng nhập (BCrypt, NFR-10), quên mật khẩu gửi email thật, hồ sơ, đổi mật khẩu, bạn bè, lời mời, tìm người, hủy bạn, chặn, trạng thái online; ghi `login_history` và `app_open_events` | Chat 1-1, `message_receipts`, lịch sử, tìm kiếm, xóa phía tôi, thu hồi, xóa toàn bộ; nhóm: tạo, đổi tên, thêm, gán admin, xóa thành viên, rời nhóm, `group_events`, quyền Group Admin (NFR-13); mã hóa nhóm (E2EE) | Quản lý người dùng và nhật ký đăng nhập (A01, A02), báo cáo spam (người dùng và Admin), thống kê A05–A09 (NFR-09), LLM gọi API thật |
| Màn hình | U01–U08 dùng dữ liệu thật | U09–U11, A03 (bỏ số liệu gõ cứng) | Đăng nhập Admin (mới), U12, A01, A02, A04–A09 dùng dữ liệu thật |
| Báo cáo V2 | Tổng hợp báo cáo; thông tin nhóm, công việc từng người; **hướng dẫn sử dụng có hình** | **Thiết kế hệ thống** (kiến trúc, giao thức, luồng realtime, E2EE) | Thiết kế CSDL (cập nhật ERD); chức năng nổi bật; link YouTube, GitHub |
| Đóng gói, nộp | | | Build JAR, `release/`, ảnh `git/`, file nén, nộp bài |

Chung cho cả nhóm: mỗi người tự đảm bảo Transaction (NFR-18) trong phần nghiệp vụ của mình; mỗi người commit V2 bằng tài khoản riêng theo `GIT_COMMIT_CONVENTION.md`; cùng quay video demo; mỗi người làm phần tự đánh giá của mình theo mẫu.

### 4.2. Sở hữu mã nguồn ở module `server`

| Gói | Chủ trì |
|---|---|
| `vn.chat.server.app` (`ServerApp`), `vn.chat.server.config` (`AppConfig`, kết nối CSDL), `vn.chat.server.net.Dispatcher` | Thành |
| `vn.chat.server.net` (`TlsFactory`, `SessionManager`, `ClientHandler` phần heartbeat và đóng kết nối) | Vy |
| `vn.chat.server.handler.auth`, `...handler.friend`, DAO tài khoản, bạn bè, chặn | Vy |
| `vn.chat.server.handler.chat`, `...handler.group`, DAO hội thoại, tin nhắn, nhóm; `vn.chat.server.net.EventRouter` (đẩy sự kiện tới client) | Trang |
| `vn.chat.server.handler.admin`, `...handler.spam`, `...handler.stats`, `...handler.llm` và DAO tương ứng | Thành |
| `common/protocol` (`Packet`, danh sách mã lệnh) | Thành viết, Vy và Trang duyệt |
| `common/net/ServerConnection` (client dùng chung cho `user` và `admin`) | Trang |

Quy tắc phối hợp giữ như V1: sửa `pom.xml` cha, `common` hoặc `navigation` thì báo người sở hữu trước; mỗi mã lệnh mới phải được thêm vào `docs/PROTOCOL_V2.md` trước khi code.

### 4.3. Phụ thuộc giữa các phần

- Mọi người phụ thuộc vào **khung server và giao thức** của Thành: phải xong ở Mốc 0.
- Thống kê A02, A05, A06, A08, A09 của Thành cần Vy ghi `login_history`, `app_open_events` khi đăng nhập thành công.
- Cột "chat với bao nhiêu người, bao nhiêu nhóm" ở A08 đọc dữ liệu tin nhắn của Trang.
- Đẩy trạng thái online (Vy) dùng `EventRouter` của Trang.
- U12 (Thành) chèn gợi ý vào ô soạn tin của `ChatPanel` (Trang).

---

## 5. Mốc thời gian

| Mốc | Thời hạn | Kết quả phải có |
|---|---|---|
| **0. Chốt nền** | 21h, CN 29/11 | Chốt Q1–Q6. Module `server` build được; client kết nối được server qua TLS; một lệnh mẫu chạy từ đầu đến cuối (đăng nhập). Cả 3 máy chạy được PostgreSQL từ `script/`. |
| **1. Server và CSDL** | 21h, T6 04/12 | Mỗi người chuyển xong DAO và handler phần mình sang PostgreSQL; chat realtime và tin offline chạy được giữa 2 client. |
| **2. Hoàn thiện tính năng** | 21h, T3 08/12 | U10, A03, E2EE, U12, đẩy trạng thái online, email thật, LLM thật. |
| **Đóng băng tính năng** | 21h, T4 09/12 | Từ đây chỉ sửa lỗi, không thêm tính năng. |
| **3. Đóng gói và kiểm thử** | 21h, T5 10/12 | 3 JAR + `config.properties` chạy bằng `java -jar` trên Windows; kiểm thử nhiều client; chụp ảnh cho hướng dẫn sử dụng. |
| **4. Video và báo cáo** | 21h, T6 11/12 | Video lên YouTube; ảnh git; Báo cáo V2; Báo cáo tự đánh giá. |
| **Nộp bài** | 20h, T7 12/12 | Giải nén thử ở thư mục sạch, chỉ sửa `config.properties` rồi chạy; nộp. |

---

## 6. Chi tiết từng giai đoạn

### Giai đoạn 0: Chốt nền (T6 27/11 đến CN 29/11)

| Người | Việc |
|---|---|
| Cả nhóm | Cài PostgreSQL, chạy `script/00` đến `90`; chốt Q1–Q6 ở mục 3. |
| Thành | Thêm module `server` vào `pom.xml` cha; khai báo PostgreSQL JDBC, Hibernate (nếu chốt Q1), jBCrypt, Jakarta Mail; cấu hình `maven-shade-plugin` cho `server`, `user`, `admin`. Viết `common/protocol`, `ServerApp`, `Dispatcher`, `AppConfig`, `config.example.properties`, `docs/PROTOCOL_V2.md`. |
| Vy | Tạo keystore tự ký (`keytool`), dựng `SSLServerSocket` / `SSLSocket`, `SessionManager`; viết lệnh mẫu `LOGIN` chạy từ đầu đến cuối để cả nhóm làm theo. Bổ sung cột `users.role` vào script (Q5). |
| Trang | Viết `ServerConnection` phía client: luồng nền đọc gói tin, ghép `response` theo `id`, chuyển `event` lên Swing EDT bằng `SwingUtilities.invokeLater`. |

### Giai đoạn 1: Server và CSDL (T2 30/11 đến T6 04/12)

| Người | Việc | FR / NFR |
|---|---|---|
| Vy | Đăng ký, đăng nhập BCrypt, đăng xuất, đổi mật khẩu, cập nhật hồ sơ; ghi `login_history`, `app_open_events`; nghiệp vụ bạn bè, lời mời, tìm người, hủy bạn, chặn; heartbeat 30 giây, cô lập lỗi client. | USR-01, USR-02, NFR-10, 11, 16, 19 |
| Trang | Mở hội thoại, gửi tin (bắt buộc là bạn), đẩy tin cho người đang online, giao tin offline khi đăng nhập lại, cập nhật `delivered_at` / `read_at`, tải lịch sử theo trang; nhóm: tạo (ít nhất 1 thành viên), đổi tên, thêm, gán admin (tối đa 3), xóa thành viên (chỉ admin), rời nhóm, ghi `group_events`, kiểm tra Group Admin ở server. | USR-03.01–.05, USR-04, NFR-06–08, 13, 17 |
| Thành | Đăng nhập Admin và kiểm tra quyền; A01 (CRUD, khóa, mở khóa, đặt lại mật khẩu, lịch sử đăng nhập, bạn bè), A02; báo cáo spam phía người dùng và A04; truy vấn thống kê A05–A09 (bạn 2 bước, hoạt động), thêm index cần thiết; `LlmAssistBUS` gọi API thật, key đọc từ file cấu hình. | ADM-01–09, USR-05.01, USR-03.12, NFR-09, 12 |

### Giai đoạn 2: Hoàn thiện tính năng (T7 05/12 đến T3 08/12)

| Người | Việc |
|---|---|
| Vy | U03 gửi mật khẩu mới qua SMTP thật; U08 hủy bạn, chặn; đẩy trạng thái online/offline realtime sang U05 và danh sách chat U09; rà lỗi và thông báo U01–U07. |
| Trang | U10: tìm trong 1 hội thoại và mọi hội thoại, nhảy tới tin; xóa phía tôi, thu hồi, xóa toàn bộ. A03: lọc, sắp xếp, xem thành viên và admin bằng dữ liệu thật. Mã hóa nhóm khi `is_encrypted = true`. |
| Thành | U12: `LlmAssistDialog` gọi API thật và chèn gợi ý vào ô soạn tin; `ReportSpamDialog` ghi CSDL. Rà A05–A09 và biểu đồ A06, A09 với dữ liệu thật. |

### Giai đoạn 3: Đóng băng và kiểm thử (T4 09/12 đến T5 10/12)

| Thời điểm | Người | Việc |
|---|---|---|
| 21h T4 09/12 | Cả nhóm | Đóng băng tính năng. |
| T5 10/12 | Thành | Build `server.jar`, `user.jar`, `admin.jar` + `config.properties`; chạy thử bằng `java -jar` từ thư mục ngoài repo. |
| T5 10/12 | Trang | Kiểm thử tải: nhiều client cùng chat, đo độ trễ tin nhắn và thời gian tải 100 tin. |
| T5 10/12 | Cả nhóm | Kiểm thử đầu cuối trên Windows (NFR-01): tin offline, khóa tài khoản, email, LLM, quyền Admin và Group Admin. Mỗi người chụp ảnh màn hình phần mình cho hướng dẫn sử dụng. |

### Giai đoạn 4: Video, báo cáo, nộp bài (T6 11/12 đến T7 12/12)

| Ngày | Người | Việc |
|---|---|---|
| T6 11/12 | Cả nhóm | Quay video demo cả 2 phân hệ chạy bằng JAR và PostgreSQL thật; Thành upload YouTube. |
| T6 11/12 | Vy | Tổng hợp Báo cáo V2; viết thông tin nhóm, công việc từng người, hướng dẫn sử dụng. |
| T6 11/12 | Trang | Viết phần thiết kế hệ thống. |
| T6 11/12 | Thành | Viết thiết kế CSDL, chức năng nổi bật, chèn link YouTube và GitHub; xuất ảnh commit vào `git/`; chạy lại `script/` trên CSDL trống. |
| T6 11/12 | Cả nhóm | Chốt bảng đóng góp; làm Báo cáo tự đánh giá theo mẫu. |
| T7 12/12 | Thành | Đóng gói file nén; giải nén thử ở thư mục sạch, chỉ sửa `config.properties` rồi chạy; nộp trước 20h00. |

---

## 7. Danh sách kiểm tra trước khi nộp

### Cấu trúc file nén
- [ ] `src/`: mã nguồn chạy được (`common`, `user`, `admin`, `server`), không có `target/`, `.idea/`, `config.properties` thật.
- [ ] `release/`: `user.jar`, `admin.jar`, `server.jar`, `config.properties` (giá trị mẫu), hướng dẫn chạy ngắn.
- [ ] `script/`: chạy sạch từ `00` đến `90` trên CSDL trống.
- [ ] `git/`: ảnh commit của cả 3 thành viên, có commit trong giai đoạn V2.
- [ ] Báo cáo (Word + PDF xuất từ Word) đủ 9 nội dung ở mục 1.
- [ ] Báo cáo tự đánh giá đúng mẫu.

### Kỹ thuật
- [ ] `UserApp`, `AdminApp` không còn dùng `MockDatabase` khi chạy thật (chỉ giữ cho unit test).
- [ ] Đổi host, port, tên CSDL, user, mật khẩu chỉ bằng `config.properties`, không build lại.
- [ ] Không còn mật khẩu DB, SMTP hay API key trong mã nguồn và lịch sử Git.
- [ ] Mật khẩu mới đều băm BCrypt.
- [ ] Thao tác nhiều bước chạy trong Transaction: kết bạn, tạo nhóm, xóa hoặc thu hồi tin, đặt lại mật khẩu, khóa người bị báo cáo spam.
- [ ] Người dùng thường gửi lệnh Admin trực tiếp tới server bị từ chối; thành viên thường không xóa được thành viên nhóm.

---

## 8. Rủi ro và cách xử lý

| Rủi ro | Cách xử lý |
|---|---|
| Khung server trễ làm cả nhóm phải chờ | Mốc 0 chỉ cần khung tối thiểu và 1 lệnh mẫu; các phần khác vẫn viết DAO và test với PostgreSQL trước khi nối mạng. |
| Ghép code sát hạn bị xung đột | Chốt `docs/PROTOCOL_V2.md` ở Mốc 0; giữ nguyên tên hàm ở tầng BUS để giao diện ít thay đổi; mỗi người làm trong gói của mình (mục 4.2). |
| TLS lỗi chứng chỉ trên máy khác | Dùng keystore tự ký đi kèm `release/`, client tin chứng chỉ này qua truststore khai báo trong `config.properties`. |
| `java -jar` báo `NoClassDefFoundError` | Dùng `maven-shade-plugin` tạo fat JAR; thử chạy từ thư mục ngoài repo ngay từ Mốc 3. |
| SMTP Gmail hoặc LLM API bị chặn, lộ key | Dùng App Password của Gmail; key đặt trong `config.properties` (không commit); có thông báo lỗi rõ ràng khi dịch vụ không phản hồi. |
| Trạng thái lệch giữa các client | Mọi thay đổi đi qua server và được đẩy `event` tới người liên quan đang online; client kết nối lại thì tải lại dữ liệu từ server. |
