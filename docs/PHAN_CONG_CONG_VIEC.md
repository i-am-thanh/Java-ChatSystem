# BẢNG PHÂN CHIA CÔNG VIỆC THEO REQUIREMENTS ANALYSIS CHÍNH THỨC
**Dự án:** Hệ thống Chat Java Desktop (ChatSystem)  
**Môn học:** Lập trình ứng dụng Java - Khoa CNTT, ĐH Khoa học Tự nhiên, ĐHQG-HCM  
*(Đồng bộ hóa 100% theo tài liệu đặc tả yêu cầu: 14 Modules, 58 Functional Requirements, 23 Non-Functional Requirements)*

---

## 1. TỔNG QUAN PHÂN BỔ NHIỆM VỤ THEO 3 THÀNH VIÊN (TỔNG ĐÓNG GÓP: 100%)

| Mã TV | Phân hệ / Modules phụ trách chính | Số lượng FRs | Giao diện đảm nhiệm | File SQL & Code phụ trách | Tỷ lệ đóng góp |
|:---:|:---|:---:|:---|:---|:---:|
| **TV1** | **Module 1 (USR-01):** Authentication & Account<br>**Module 2 (USR-02):** Friendship Management<br>**Module 6 (ADM-01):** User Administration<br>**Module 7 (ADM-02):** Login Monitoring | **31 FRs** | `LoginFrame` (U01), `RegisterDialog` (U02), `ForgotPasswordDialog` (U03), `ProfilePanel` (U04), `FriendListPanel` (U05), `FriendRequestPanel` (U06), `UserSearchPanel` (U07), `ConfirmUnfriendBlockDialog` (U08), `UserManagementPanel` (A01), `LoginHistoryPanel` (A02) | `AccountBUS`, `FriendBUS`, `AccountDAO`, `FriendDAO`, `AdminUserBUS`, `LoginHistoryBUS`, `AdminUserDAO`, `LoginHistoryDAO`<br>SQL: `01_accounts_social.sql` | **33.33%** |
| **TV2** | **Module 3 (USR-03):** Private Chat<br>**Module 4 (USR-04):** Group Chat Management<br>**Module 8 (ADM-03):** Group Administration | **24 FRs** | `ChatPanel` (U09), `MessageSearchDeletePanel` (U10), `GroupDialog` (U11), `GroupListPanel` (A03) | `ChatBUS`, `GroupBUS`, `ChatDAO`, `GroupDAO`, `AdminGroupBUS`, `AdminGroupDAO`<br>SQL: `02_chat_groups.sql` | **33.33%** |
| **TV3** | **Module 5 (USR-05):** Spam Reporting<br>**Module 9 (ADM-04):** Spam Report Admin<br>**Module 10 (ADM-05):** New Registration Stats<br>**Module 11 (ADM-06):** Registration Chart (JFreeChart)<br>**Module 12 (ADM-07):** Friendship Statistics<br>**Module 13 (ADM-08):** Activity Statistics<br>**Module 14 (ADM-09):** Activity Chart (JFreeChart) | **24 FRs** | `LlmAssistDialog` (U12), `ReportSpamDialog` (U12), `SpamReportPanel` (A04), `NewRegistrationPanel` (A05), `RegistrationChartPanel` (A06), `FriendStatsPanel` (A07), `ActivityStatsPanel` (A08), `ActivityChartPanel` (A09) | `SpamBUS`, `StatisticsBUS`, `SpamDAO`, `StatisticsDAO`<br>SQL: `03_activity_spam.sql`, `90_seed.sql`<br>Báo cáo: `BAO_CAO_V1.md`, `AI_USAGE_REPORT.md` | **33.34%** |
| **TỔNG** | **14 Modules Nghiệp vụ** | **79 lượt FR** | **21 Màn hình hoàn chỉnh** | **Toàn bộ hệ thống Multi-Module** | **100%** |

---

## 2. MA TRẬN PHÂN CÔNG CHI TIẾT TỪNG FUNCTIONAL REQUIREMENT (FR)

### 🧑‍💻 THÀNH VIÊN 1 (TV1): Quản lý Tài khoản, Mối quan hệ Bạn bè & Quản trị User

#### Module 1. Authentication & Account Management (USR-01)
- `USR-01.01`: **Register** - Đăng ký tài khoản (validate mật khẩu >= 8 ký tự, chữ hoa, thường, số, ký tự đặc biệt).
- `USR-01.02`: **Update Profile** - Cập nhật thông tin cá nhân (Họ tên, địa chỉ, ngày sinh, giới tính, email).
- `USR-01.03`: **Reset Password** - Khởi tạo lại mật khẩu ngẫu nhiên, vô hiệu hóa mật khẩu cũ, hiển thị thông báo gửi email.
- `USR-01.04`: **Change Password** - Người dùng đổi mật khẩu khi đã đăng nhập (kiểm tra mật khẩu cũ).
- `USR-01.05`: **Login** - Đăng nhập hệ thống (chặn tài khoản LOCKED, ghi log lịch sử đăng nhập).

#### Module 2. Friendship Management (USR-02)
- `USR-02.01`: **View Friends** - Xem danh sách bạn bè hiện tại.
- `USR-02.02`: **Filter Friends** - Lọc danh sách bạn bè theo tên.
- `USR-02.03`: **View Online Status** - Hiển thị trạng thái Online/Offline thời gian thực của bạn bè.
- `USR-02.04`: **Search Users** - Tìm kiếm người dùng theo tên hoặc username (không hiển thị người đã block mình).
- `USR-02.05`: **Send Friend Request** - Gửi lời mời kết bạn (BR-02.01: không gửi cho chính mình, BR-02.02: không gửi trùng).
- `USR-02.06`: **Cancel Friendship** - Hủy kết bạn (unfriend) hai chiều.
- `USR-02.07`: **Block User** - Chặn người dùng, tự động hủy bạn bè và cấm gửi lại lời mời (BR-02.04, BR-02.05).
- `USR-02.08`: **View Friend Requests** - Xem danh sách lời mời kết bạn nhận được & đã gửi.
- `USR-02.09`: **Filter Friend Requests** - Lọc yêu cầu kết bạn theo tên.
- `USR-02.10`: **Accept Friend Request** - Chấp nhận kết bạn (BR-02.03: thiết lập quan hệ bạn bè 2 chiều).
- `USR-02.11`: **Reject Friend Request** - Từ chối yêu cầu kết bạn.
- `USR-02.12`: **View Online Friends** - Danh sách lọc nhanh bạn bè đang online.
- `USR-02.13`: **Filter Online Friends** - Lọc bạn bè online theo tên.

#### Module 6. User Administration (ADM-01)
- `ADM-01.01` đến `ADM-01.03`: Xem danh sách người dùng, lọc (tên/username/trạng thái), sắp xếp (tên/thời gian tạo).
- `ADM-01.04` đến `ADM-01.06`: Thêm người dùng mới, Cập nhật thông tin, Xóa tài khoản người dùng.
- `ADM-01.07` & `ADM-01.08`: Khóa tài khoản (`LOCKED`) & Mở khóa tài khoản (`ACTIVE`).
- `ADM-01.09`: Cập nhật / Đặt lại mật khẩu người dùng từ Admin.
- `ADM-01.10`: Xem lịch sử các lần đăng nhập của một người dùng cụ thể.
- `ADM-01.11`: Xem danh sách bạn bè của một người dùng cụ thể.

#### Module 7. Login Monitoring (ADM-02)
- `ADM-02.01`: Xem danh sách các lần đăng nhập toàn hệ thống (Thời gian, Username, Họ tên, IP, Thiết bị).
- `ADM-02.02`: Sắp xếp danh sách đăng nhập theo thứ tự thời gian giảm dần/tăng dần.

---

### 👨‍💻 THÀNH VIÊN 2 (TV2): Trò chuyện Trực tiếp, Nhóm chat & Bảo mật E2EE

#### Module 3. Private Chat (USR-03)
- `USR-03.01`: **Open Private Chat** - Mở cuộc trò chuyện 1-1 với một người bạn.
- `USR-03.02`: **Send Message** - Gửi tin nhắn (quy tắc nghiệp vụ: bắt buộc đã là bạn bè mới được chat).
- `USR-03.03`: **Real-time Messaging** - Hiển thị tin nhắn tức thời nếu người nhận đang online.
- `USR-03.04`: **Offline Messaging** - Lưu trữ tin nhắn để người nhận xem sau khi online trở lại.
- `USR-03.05`: **View Chat History** - Xem lịch sử trò chuyện bong bóng trực quan.
- `USR-03.06`: **Delete All Chat History** - Xóa toàn bộ lịch sử đoạn chat chỉ ở phía người xóa (không ảnh hưởng người còn lại).
- `USR-03.07`: **Delete Selected Messages** - Hỗ trợ cả 2 chế độ:
  - *Xóa với tôi (Delete for me):* Ẩn tin nhắn trên giao diện của mình.
  - *Thu hồi với mọi người (Recall for both):* Thu hồi tin nhắn cho cả hai bên (hiển thị "Tin nhắn đã bị thu hồi").
- `USR-03.08` & `USR-03.09`: Tìm kiếm chuỗi ký tự trong 1 cuộc trò chuyện và di chuyển (jump) đến vị trí tin nhắn.
- `USR-03.10` & `USR-03.11`: Tìm kiếm chuỗi ký tự trong tất cả các cuộc trò chuyện và chuyển đến tin nhắn tìm thấy.

#### Module 4. Group Chat Management (USR-04)
- `USR-04.01`: **Create Group** - Tạo nhóm chat với tối thiểu 1 người khác (BR-04.01: tổng ít nhất 2 thành viên).
- `USR-04.02`: **Rename Group** - Đổi tên nhóm trò chuyện.
- `USR-04.03`: **Add Member** - Thêm bạn bè vào nhóm chat.
- `USR-04.04`: **Assign Group Admin** - Phân quyền Admin nhóm cho thành viên (BR-04.05: tối đa 3 Admin/nhóm).
- `USR-04.05`: **Remove Member** - Xóa thành viên khỏi nhóm (BR-04.03: chỉ Admin mới có quyền thực hiện).
- `USR-04.06`: **Group Messaging** - Gửi và nhận tin nhắn trong nhóm chat (BR-04.04: chỉ thành viên nhóm mới được gửi).
- `USR-04.07`: **Encrypt Group Chat** - Tùy chọn kích hoạt huy hiệu và cơ chế mã hóa đầu cuối E2EE cho nhóm.

#### Module 8. Group Administration (ADM-03)
- `ADM-03.01` đến `ADM-03.03`: Xem danh sách tất cả các nhóm chat trong hệ thống, sắp xếp theo tên/ngày tạo, lọc theo tên nhóm.
- `ADM-03.04`: Xem danh sách chi tiết các thành viên trong một nhóm chat.
- `ADM-03.05`: Xem danh sách các Admin của một nhóm chat.

---

### THÀNH VIÊN 3 (TV3): Trợ lý AI, Báo cáo Spam & Thống kê Biểu đồ JFreeChart (TẠM THỜI ĐỪNG QUAN TÂM)

#### Module 5. Spam Reporting (USR-05) & USR-03.12 (LLM Assistance)
- `USR-03.12`: **LLM Chat Assistance** - Gọi AI LLM để gợi ý hoặc chỉnh sửa câu chat (văn phong lịch sự, thân thiện, ngắn gọn, dịch tiếng Anh, tóm tắt) và dán trực tiếp vào khung chat.
- `USR-05.01`: **Report Spam** - Báo cáo vi phạm khi người khác chat quấy rối (chọn lý do, mô tả chi tiết, lưu thời gian, không cho báo cáo trùng lặp khi đang chờ xử lý).

#### Module 9. Spam Report Administration (ADM-04)
- `ADM-04.01` đến `ADM-04.04`: Xem danh sách báo cáo spam (Pending / Resolved / Dismissed), lọc theo ngày, lọc theo username, sắp xếp thời gian.
- `ADM-04.05`: **Lock Reported User** - Một click khóa tài khoản người dùng vi phạm và cập nhật trạng thái báo cáo thành RESOLVED.

#### Module 10. New User Registration Statistics (ADM-05)
- `ADM-05.01` đến `ADM-05.04`: Chọn khoảng thời gian (Từ ngày - Đến ngày), xem danh sách người dùng đăng ký mới, sắp xếp (tên/ngày tạo), lọc theo tên.

#### Module 11. Registration Chart (ADM-06)
- `ADM-06.01` & `ADM-06.02`: Chọn năm (2024, 2025, 2026), vẽ **biểu đồ cột JFreeChart** với trục X là 12 tháng (kể cả tháng có 0 đăng ký), trục Y là số lượng người đăng ký mới; tích hợp thẻ KPI tháng đỉnh điểm.

#### Module 12. Friendship Statistics (ADM-07)
- `ADM-07.01`: Bảng thống kê 2 cột: Cột 1 là số bạn bè trực tiếp (1-step), Cột 2 là số lượng tính luôn bạn của bạn (2-step friends, không tính trùng, loại trừ chính mình và bạn trực tiếp).
- `ADM-07.02` & `ADM-07.03`: Sắp xếp theo tên / ngày tạo, lọc theo tên.
- `ADM-07.04`: Lọc theo số lượng bạn bè trực tiếp bằng toán tử `=`, `<`, `>` với số nhập vào.

#### Module 13. User Activity Statistics (ADM-08)
- `ADM-08.01` đến `ADM-08.03`: Chọn khoảng thời gian, hiển thị số lần mở app, số người đã chat (1-1), số nhóm đã chat.
- `ADM-08.04` đến `ADM-08.06`: Sắp xếp theo tên/ngày tạo, lọc theo tên, lọc theo số lần mở app bằng toán tử `=`, `<`, `>`.

#### Module 14. Activity Chart (ADM-09)
- `ADM-09.01` & `ADM-09.02`: Chọn năm, vẽ **biểu đồ đường JFreeChart** thể hiện số lượng người dùng có kích hoạt / mở app theo từng tháng trong năm.

---

## 3. PHÂN BỔ TRÁCH NHIỆM NON-FUNCTIONAL REQUIREMENTS (NFR)

| Nhóm NFR | Yêu cầu kỹ thuật | Thành viên chịu trách nhiệm kiểm định |
|:---|:---|:---:|
| **NFR-01 -> NFR-05 (Compatibility)** | Chạy mượt trên Windows 10/11, Backend Java 17 chuẩn Three-Layer, Multi-Module JARs, cấu hình DB ngoài JAR | **Cả 3 thành viên** |
| **NFR-06 -> NFR-09 (Performance)** | Xử lý tải đồng thời, độ trễ gửi tin nhắn < 1s, tải lịch sử chat < 2s, truy vấn thống kê không làm nghẽn chat | **TV2 & TV3** |
| **NFR-10 -> NFR-15 (Security)** | Mật khẩu hash an toàn (BCrypt), kiểm tra quyền Group Admin (tối đa 3 admin), chặn truy cập trái phép, bảo mật E2EE | **TV1 & TV2** |
| **NFR-16 -> NFR-19 (Reliability)** | Phát hiện mất kết nối trong 30s, tin nhắn offline lưu trữ đầy đủ, tính toàn vẹn Transaction không lỗi chéo giữa các client | **TV2** |
| **NFR-20 -> NFR-23 (Maintainability)** | Tổ chức code theo Layer rạch ròi, Business Logic không dính JavaFX/Swing, quản lý Git commit minh bạch (`[TV1]`, `[TV2]`, `[TV3]`) | **Cả 3 thành viên** |

