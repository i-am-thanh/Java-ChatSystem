# BẢNG PHÂN CÔNG CÔNG VIỆC (PHIÊN BẢN ĐIỀU CHỈNH)

**Dự án:** Hệ thống Chat Java Desktop (ChatSystem)
**Căn cứ:** Requirement Analysis (14 module, 79 FR, 23 NFR) và `project_java.docx`.
**Kiến trúc:** Maven 3 module (`common`, `user`, `admin`), ba lớp `gui` / `bus` / `dao`, PostgreSQL.
**Thành viên:** TV1 = Vy, TV2 = Trang, TV3 = Thành (nhóm trưởng).
**Hạn nộp Final project lần 1:** 23h00 Chủ nhật 22/11/2026. Lịch chi tiết: [`KE_HOACH_V1.md`](KE_HOACH_V1.md).


---

## 1. Tổng quan

| | TV1 (Vy) | TV2 (Trang) | TV3 (Thành) |
|---|---|---|---|
| Phạm vi nghiệp vụ | Tài khoản, bạn bè, quản trị người dùng, nhật ký đăng nhập | Chat riêng, nhóm chat, quản trị nhóm | Spam, LLM, thống kê, biểu đồ |
| Module | 1, 2, 6, 7 | 3 (trừ USR-03.12), 4, 8 | 5, 9, 10, 11, 12, 13, 14, và USR-03.12 |
| Số FR | 31 | 23 | 25 |
| Màn hình V1 | U01 đến U08, A01, A02 (10) | U09 đến U12, A03 (5) | A04 đến A09 (6) |
| Vai trò chung | Tổng hợp báo cáo; lõi server ở V2 | Khung ứng dụng và tích hợp ở V1; chat realtime ở V2 | Ghép ERD/SQL, đóng gói; dữ liệu mẫu tổng hợp |
| SQL | `01_accounts_social.sql` | `02_chat_groups.sql` | `03_activity_spam.sql`, `90_seed.sql`, ghép `00` |

Lý do cân đối: TV1 có nhiều FR nhất nhưng phần lớn là form và bảng quen thuộc. TV2 có ít FR nhất nhưng gánh phần khó nhất (chat realtime, tin offline, trạng thái tin, E2EE) nên ở V1 chỉ nhận thêm khung ứng dụng, không nhận báo cáo. TV3 có nhiều truy vấn thống kê và hai biểu đồ, nên nhận thêm ghép SQL và đóng gói thay vì báo cáo.

Tỷ lệ đóng góp trong báo cáo: điền theo việc thực tế khi kết thúc. Kế hoạch ban đầu xấp xỉ 1/3 mỗi người.

---

## 2. Ma trận FR

### TV1 (Vy): tài khoản, bạn bè, quản trị người dùng (31 FR)
- **USR-01.01 đến .05**: đăng ký, cập nhật hồ sơ, quên mật khẩu, đổi mật khẩu, đăng nhập. Mật khẩu: tối thiểu 8 ký tự, có chữ hoa, chữ thường, số và ký tự đặc biệt. Khóa tài khoản chặn đăng nhập (xem mục 6, điểm 2).
- **USR-02.01 đến .13**: xem và lọc bạn bè, trạng thái online, tìm người, gửi và xử lý lời mời, hủy bạn, block (BR-02.01 đến BR-02.05).
- **ADM-01.01 đến .11**: danh sách, lọc, sắp xếp, thêm, sửa, xóa, khóa, mở khóa, đặt lại mật khẩu, xem lịch sử đăng nhập và bạn bè của một người dùng.
- **ADM-02.01 và .02**: nhật ký đăng nhập toàn hệ thống (thời gian, username, họ tên), sắp xếp theo thời gian.

### TV2 (Trang): chat riêng, nhóm, quản trị nhóm (23 FR)
- **USR-03.01 đến .11**: mở chat, gửi tin (bắt buộc đã là bạn), realtime, tin offline, lịch sử, xóa toàn bộ, xóa hoặc thu hồi tin chọn, tìm và nhảy tới kết quả trong một chat hoặc mọi chat. Tin có trạng thái đã gửi, đã nhận, đã đọc. Không tìm được tin đã xóa.
- **USR-04.01 đến .07**: tạo nhóm (BR-04.01 đến BR-04.05, tối đa 3 admin), đổi tên, thêm thành viên, gán admin, xóa thành viên, nhắn nhóm, mã hóa nhóm.
- **ADM-03.01 đến .05**: danh sách nhóm, sắp xếp, lọc, xem thành viên và admin.

### TV3 (Thành): spam, LLM, thống kê, biểu đồ (25 FR)
- **USR-03.12**: hỗ trợ chỉnh sửa tin bằng LLM (gọi API).
- **USR-05.01**: báo cáo spam (có lý do, có thời gian, không báo trùng khi đang chờ xử lý, không tự động khóa).
- **ADM-04.01 đến .05**: danh sách báo cáo (Pending, Resolved), sắp xếp, lọc theo ngày và username, khóa người bị báo cáo.
- **ADM-05.01 đến .04**: người dùng đăng ký mới theo khoảng thời gian, sắp xếp, lọc.
- **ADM-06.01 và .02**: biểu đồ đăng ký theo tháng (12 tháng, kể cả tháng bằng 0).
- **ADM-07.01 đến .04**: thống kê bạn bè. Cột 2 là số người duy nhất trong phạm vi hai bước, **gồm cả bạn trực tiếp**, không tính trùng. Lọc số bạn trực tiếp bằng, nhỏ hơn, lớn hơn.
- **ADM-08.01 đến .06**: thống kê hoạt động (số lần mở app, số người đã chat, số nhóm đã chat), sắp xếp, lọc, lọc theo số lần mở app.
- **ADM-09.01 và .02**: biểu đồ số người mở app theo tháng.

---

## 3. Phân công V1 (giao diện, dữ liệu mẫu, SQL, báo cáo)

### Màn hình

| Mã | Màn hình | Lớp | Chủ trì |
|---|---|---|---|
| U01 | Đăng nhập | `LoginFrame` | TV1 |
| U02 | Đăng ký | `RegisterDialog` | TV1 |
| U03 | Quên mật khẩu | `ForgotPasswordDialog` | TV1 |
| U04 | Hồ sơ và đổi mật khẩu | `ProfilePanel` | TV1 |
| U05 | Bạn bè và bạn online | `FriendListPanel` | TV1 |
| U06 | Lời mời kết bạn | `FriendRequestPanel` | TV1 |
| U07 | Tìm người | `UserSearchPanel` | TV1 |
| U08 | Xác nhận hủy bạn và block | `ConfirmUnfriendBlockDialog` | TV1 |
| U09 | Khung chat | `ChatPanel` | TV2 |
| U10 | Tìm kiếm, xóa, thu hồi | `MessageSearchDeletePanel` | TV2 |
| U11 | Tạo và quản lý nhóm | `GroupDialog` | TV2 |
| U12 | LLM và báo spam | `LlmAssistDialog`, `ReportSpamDialog` | TV2 (giao diện) |
| A01 | Quản lý người dùng | `UserManagementPanel` | TV1 |
| A02 | Nhật ký đăng nhập | `LoginHistoryPanel` | TV1 |
| A03 | Danh sách nhóm | `GroupListPanel` | TV2 |
| A04 | Báo cáo spam | `SpamReportPanel` | TV3 |
| A05 | Đăng ký mới | `NewRegistrationPanel` | TV3 |
| A06 | Biểu đồ đăng ký | `RegistrationChartPanel` | TV3 |
| A07 | Thống kê bạn bè | `FriendStatsPanel` | TV3 |
| A08 | Thống kê hoạt động | `ActivityStatsPanel` | TV3 |
| A09 | Biểu đồ hoạt động | `ActivityChartPanel` | TV3 |

### File và thư mục theo người

**TV1 (Vy)**
- `user/gui/account`, `user/gui/friend`; `AccountBUS`, `FriendBUS`, `AccountDAO`, `FriendDAO`.
- `admin/gui/usermanagement`, `admin/gui/loginhistory`; `AdminUserBUS`, `LoginHistoryBUS`, `AdminUserDAO`, `LoginHistoryDAO`.
- Model: `User`, `FriendRequest`, `Friendship`, `BlockRelation`, `LoginHistory`. Enum: `AccountStatus`, `Gender`, `FriendRequestStatus`.
- SQL `01_accounts_social.sql` (gồm `login_history`). Tổng hợp `docs/report` (báo cáo V1, `AI_USAGE_REPORT.md` nếu môn yêu cầu).

**TV2 (Trang)**
- `user/gui/chat`, `user/gui/group`; `ChatBUS`, `GroupBUS`, `ChatDAO`, `GroupDAO`.
- `admin/gui/groupmanagement`; `AdminGroupBUS`, `AdminGroupDAO`.
- Model: `Conversation`, `ConversationMember`, `Message`, `MessageReceipt`, `MessageDeletion`. Enum: `ConversationType`, `GroupRole` (MEMBER, ADMIN), `MessageStatus` (SENT, DELIVERED, READ; trạng thái theo từng người nhận).
- SQL `02_chat_groups.sql` (gồm `message_receipts`, `message_deletions`, `messages.recalled_at`, `messages.recalled_by`, `conversation_members.cleared_before`).
- **Khung ứng dụng**: `pom.xml` cha, `mvnw`, `common/ui` (`AppTheme`, `AppFont`, `FilterBar`, `DataTable`), khung `MockDatabase`, `UserApp`, `AdminApp`, `MainFrame`, `Navigator`, `AdminFrame`, `README.md`.

**TV3 (Thành)**
- `admin/gui/spam`, `admin/gui/statistics`; `SpamBUS`, `StatisticsBUS`, `SpamDAO`, `StatisticsDAO`.
- Model: `SpamReport`, `AppOpenEvent`. Enum: `SpamReportStatus` (PENDING, RESOLVED).
- SQL `03_activity_spam.sql` (`app_open_events`, `spam_reports`), `90_seed.sql`, `00_create_database.sql`; ghép ERD, chạy thử SQL trên CSDL trống, `docs/database`.
- `MockDataSeeder`: tổng hợp dữ liệu mẫu mà TV1 và TV2 cung cấp, đối chiếu với `90_seed.sql`.
- Đóng gói gói nộp V1.
- Phía user: `SpamReportBUS`, `SpamReportDAO`, `LlmAssistBUS` (đã có khung; U12 gọi các lớp này; `admin/SpamBUS` không dùng được ở `user`).

### Quy tắc phối hợp
- Mỗi người commit bằng tài khoản của mình. Sửa `pom.xml` cha, `common`, `navigation` thì báo TV2 trước.
- Model và enum dùng chung: người sở hữu viết, hai người còn lại duyệt trước khi ghép.

---

## 4. Phân công V2 (server, chạy thật)

Mốc thời gian và việc từng giai đoạn: [`KE_HOACH_VERSION2.md`](KE_HOACH_VERSION2.md). Truy vấn và nghiệp vụ CSDL đặt ở module `server`; `dao` hiện ở `user` và `admin` chuyển sang server, client gọi qua TCP Socket + TLS. Chỉ `server.jar` kết nối PostgreSQL.

| Phần | Chủ trì |
|---|---|
| Khung server và giao thức: module `server`, `ServerApp`, điều phối request, `common/protocol`, đọc cấu hình ngoài JAR (NFR-15), kết nối CSDL, kiểm tra quyền Admin (NFR-12) | TV3 (Thành) |
| TLS (NFR-14), phiên đăng nhập (NFR-11), phát hiện mất kết nối trong 30 giây (NFR-16), lỗi một client không làm dừng server (NFR-19) | TV1 (Vy) |
| Xác thực BCrypt (NFR-10), gửi mật khẩu qua email, hồ sơ, trạng thái online, nghiệp vụ bạn bè và chặn (U01–U08) | TV1 (Vy) |
| Chat realtime (NFR-07), tin offline (NFR-17), trạng thái tin, tìm kiếm, xóa và thu hồi, nhóm, kiểm tra Group Admin (NFR-13), E2EE, A03; lớp kết nối phía client `ServerConnection` | TV2 (Trang) |
| Đăng nhập Admin, quản lý người dùng và nhật ký đăng nhập (A01, A02), báo cáo spam, LLM qua API, toàn bộ thống kê và biểu đồ (A04–A09), hiệu năng truy vấn thống kê (NFR-09) | TV3 (Thành) |
| Đóng gói JAR (`user.jar`, `admin.jar`, `server.jar`), file cấu hình (NFR-05), file nén nộp bài | TV3 (Thành) |
| Báo cáo V2: tổng hợp, thông tin nhóm, hướng dẫn sử dụng (TV1); thiết kế hệ thống (TV2); thiết kế CSDL, chức năng nổi bật, link YouTube và GitHub (TV3) | Theo phần |
| Transaction (NFR-18) | Mỗi người trong phần nghiệp vụ của mình |

Thay đổi so với kế hoạch ban đầu: A01, A02 chuyển từ TV1 sang TV3 (Thành đã làm ở V1); khung server, cấu hình ngoài JAR và quyền Admin chuyển sang TV3 để giảm tải cho TV1, người đang giữ TLS, phiên đăng nhập và toàn bộ nghiệp vụ tài khoản, bạn bè.

---

## 5. Phân bổ NFR (áp dụng từ V2)

| NFR | Nội dung | Phụ trách |
|---|---|---|
| NFR-01 | Chạy trên Windows 10/11 | Cả nhóm (mỗi người kiểm tra màn hình của mình) |
| NFR-02 | Backend dùng Java Framework | Cả nhóm chốt ở Mốc 0 (đề xuất Hibernate/JPA); TV3 dựng khung server |
| NFR-03 | TCP Socket, không dùng WebSocket | TV3 (khung, giao thức), TV1 (TLS, phiên), TV2 (chat) |
| NFR-04 | PostgreSQL | TV3 (script), mỗi người cho bảng của mình |
| NFR-05 | Đóng gói JAR | TV3 |
| NFR-06 đến NFR-08 | 20 client đồng thời, tin nhắn dưới 1 giây, tải 100 tin dưới 2 giây | TV2 |
| NFR-09 | Truy vấn thống kê không làm chậm chat | TV3 |
| NFR-10, 11, 14 | BCrypt, xác thực, TLS | TV1 |
| NFR-12, 15 | Quyền Admin, cấu hình DB ngoài JAR | TV3 |
| NFR-13 | Quyền Group Admin | TV2 |
| NFR-16, 19 | Mất kết nối, lỗi client | TV1 |
| NFR-17 | Tin offline | TV2 |
| NFR-18 | Transaction | Mỗi người trong phần của mình |
| NFR-20, 21, 22 | Module rõ ràng, BUS không phụ thuộc giao diện, tích hợp theo contract | Cả nhóm |
| NFR-23 | Git, mỗi người có commit hợp lệ | Cả nhóm |

---
