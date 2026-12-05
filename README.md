# 🚀 CHAT SYSTEM - V1 và V2 (PACKAGE-BY-LAYER ARCHITECTURE)

**Ghép Phase 1 (05/12/2026):** tài khoản/social của Vy, chat/nhóm của Trang và
Admin/spam/thống kê của Thành chạy chung qua TLS tới Hibernate/PostgreSQL.
Phần U12 mới thêm đã được hoàn tác theo yêu cầu người dùng; nối GUI báo spam và AI vào ô soạn
tiếp tục thuộc Phase 2 của Thành.
Hướng dẫn môi trường: [PHASE1_TV1.md](docs/PHASE1_TV1.md).
Kết quả rà ghép và kiểm thử: [PHASE1_TEAM_INTEGRATION.md](docs/review/tv1/PHASE1_TEAM_INTEGRATION.md).
SMTP, U10, A03 dữ liệu thật, E2EE, U12 và push trạng thái online/offline tiếp tục theo kế hoạch Phase 2.

```powershell
.\script\local-postgres.ps1 -Action Start
.\script\run-tls.ps1 -Mode Server
# Terminal khác:
.\script\run-tls.ps1 -Mode User
# Terminal khác, Admin (sau khi server đã build các JAR):
java -jar .\admin\target\admin-1.0.0-standalone.jar
# Toàn bộ kiểm thử, gồm PostgreSQL riêng:
.\script\test-phase1.ps1 -All
```

Các mục V1 bên dưới mô tả nền giao diện/mock. Dùng `--login-state=U01-01` để mở preview V1;
UserApp mặc định dùng server. AdminApp dùng server cho A01, A02, A04–A09;
A03 còn dùng dữ liệu mẫu trong lúc chờ phần Phase 2 của Trang.

**Đồ án môn học:** Lập trình ứng dụng Java  
**Khoa Công nghệ Thông tin - Trường ĐH Khoa học Tự nhiên, ĐHQG-HCM**  
**Kiến trúc:** Three-Layer Architecture (`gui` -> `bus` -> `dao` chia theo Package-by-Layer)  
**Công nghệ:** Java 17, Java Swing, FlatLaf 3.5.2, JFreeChart 1.5.5, Google Gson 2.11.0, PostgreSQL 14+ (In-Memory Mock Database cho Version 1).

---

## 1. Cấu trúc Multi-Module Maven của dự án

Dự án có 3 module V1 (`common`, `user`, `admin`) và module `server` cho nền TLS V2.
Hướng dẫn keystore, server và client mẫu `LOGIN`: [docs/TLS_LOGIN.md](docs/TLS_LOGIN.md).

```text
ChatSystem/
├── pom.xml                                   (Parent POM: Java 17, FlatLaf 3.5.2, JFreeChart 1.5.5, Gson 2.11.0)
├── README.md                                 (Tài liệu hướng dẫn cài đặt, build và chạy ứng dụng)
├── .gitignore                                (Bỏ qua target/, .idea/, .vscode/, *.iml, v.v.)
│
├── common/                                   (Thư viện dùng chung giữa UserApp & AdminApp)
│   ├── pom.xml
│   └── src/main/java/vn/chat/common/
│       ├── model/                            (Entity / DTO dùng chung: User, Message, MessageReceipt, Conversation, v.v.)
│       ├── enums/                            (AccountStatus, Gender, ConversationType, GroupRole, v.v.)
│       ├── mock/                             (MockDatabase singleton & MockDataSeeder tiếng Việt phong phú)
│       └── ui/                               (AppTheme, AppFont tiếng Việt, FilterBar, DataTable tái sử dụng)
│
├── server/                                   (V2: TLS, SessionManager, tài khoản/social PostgreSQL)
│   ├── pom.xml
│   └── src/main/java/vn/chat/server/          (app, net, session, bus, dao)
│
├── user/                                     (Phân hệ dành cho Người Dùng Client)
│   ├── pom.xml                               (Phụ thuộc vn.chat:common)
│   └── src/main/java/vn/chat/user/
│       ├── app/UserApp.java                  (Entry point chính của UserApp)
│       ├── navigation/                       (MainFrame sidebar & Navigator chuyển màn hình)
│       ├── gui/                              (LAYER 1: PRESENTATION - Màn hình U01 đến U12)
│       │   ├── account/                      (U01: Login, U02: Register, U03: ForgotPass, U04: Profile)
│       │   ├── friend/                       (U05: FriendList, U06: FriendRequest, U07: UserSearch, U08: ConfirmBlock)
│       │   ├── chat/                         (U09: ChatPanel, U10: MessageSearchDelete, U12: LlmAssist, ReportSpam)
│       │   └── group/                        (U11: GroupDialog tạo & quản lý nhóm, phân quyền Admin, E2EE)
│       ├── bus/                              (LAYER 2: BUSINESS LOGIC - AccountBUS, FriendBUS, ChatBUS, GroupBUS,
│       │                                      SpamReportBUS, LlmAssistBUS)
│       └── dao/                              (LAYER 3: DATA ACCESS - AccountDAO, FriendDAO, ChatDAO, GroupDAO, SpamReportDAO)
│
├── admin/                                    (Phân hệ dành cho Quản Trị Viên)
│   ├── pom.xml                               (Phụ thuộc vn.chat:common, jfreechart)
│   └── src/main/java/vn/chat/admin/
│       ├── app/AdminApp.java                 (Entry point chính của AdminApp)
│       ├── navigation/AdminFrame.java        (Dashboard quản trị chính switching A01 đến A09)
│       ├── gui/                              (LAYER 1: PRESENTATION - Màn hình A01 đến A09)
│       │   ├── usermanagement/               (A01: Quản lý người dùng, CRUD, khóa/mở khóa, đổi pass, xem bạn bè)
│       │   ├── loginhistory/                 (A02: Lịch sử đăng nhập toàn hệ thống theo thời gian)
│       │   ├── groupmanagement/              (A03: Quản lý nhóm chat, xem thành viên & admin nhóm)
│       │   ├── spam/                         (A04: Danh sách báo cáo vi phạm, khóa tài khoản spammer)
│       │   └── statistics/                   (A05: Người dùng mới, A06: Biểu đồ đăng ký, A07: Thống kê bạn bè,
│       │                                      A08: Thống kê hoạt động, A09: Biểu đồ người dùng hoạt động)
│       ├── bus/                              (LAYER 2: BUSINESS LOGIC - AdminUserBUS, SpamBUS, StatisticsBUS, v.v.)
│       └── dao/                              (LAYER 3: DATA ACCESS - AdminUserDAO, SpamDAO, StatisticsDAO, v.v.)
│
├── script/                                   (Mã nguồn SQL PostgreSQL 14+)
│   ├── 00_create_database.sql
│   ├── 01_accounts_social.sql                (TV1: users, bạn bè, block, login_history)
│   ├── 02_chat_groups.sql                    (TV2: hội thoại, thành viên, tin nhắn, xóa tin)
│   ├── 03_activity_spam.sql                  (TV3: app_open_events, spam_reports)
│   ├── 90_seed.sql                           (Seed data đồng bộ MockDataSeeder)
│   └── README.md
│
├── ai-log/                                   (Nhật ký sử dụng AI của từng thành viên)
│   └── AI_USAGE_LOG.md                       (File nhật ký tự động ghi nhận đóng góp AI của từng bạn)
│
└── docs/                                     (Tài liệu đồ án, phân công, quy ước commit)
    ├── GIT_COMMIT_CONVENTION.md              (Quy chuẩn commit [Name] <type>(module): ...)
    ├── PHAN_CONG_CONG_VIEC.md                (Bảng phân công 14 module, 79 FR cho 3 thành viên)
    ├── KE_HOACH_V1.md                        (Lịch làm việc và mốc nộp Final project lần 1)
    ├── CHAT_DATA_CONTRACT.md                 (Contract điều hướng, lịch sử theo người xem, trạng thái receipt)
    ├── database/ERD.md
    └── screenshots/README.md
```

---

## 2. Hướng dẫn Biên dịch (Build) và Đóng gói

Yêu cầu môi trường:
- **JDK 17** hoặc mới hơn (JDK 17, 21, 25 LTS).
- **Apache Maven 3.8+**.

Tại thư mục gốc `ChatSystem/`, mở Terminal / PowerShell và chạy:

```bash
# Biên dịch và đóng gói toàn bộ các module:
mvn clean package
```

Lệnh trên sẽ tự động:
1. Compile và build thư viện `common-1.0.0.jar`.
2. Compile và build ứng dụng người dùng `user-1.0.0.jar`.
3. Compile và build ứng dụng quản trị `admin-1.0.0.jar`.

---

## 3. Hướng dẫn Khởi chạy Ứng dụng

### Cách 1: Khởi chạy bằng Maven Wrapper (Khuyên dùng nhất khi phát triển)

> 💡 **Khuyên dùng:** Luôn kèm theo pha `compile` để Maven tự động quét và biên dịch lại ngay lập tức mọi file `.java` mới nhất trước khi chạy.

**Trên Windows (PowerShell / Command Prompt):**
```powershell
# Khởi chạy Phân hệ Quản Trị (AdminApp):
.\mvnw.cmd -pl admin compile exec:java

# Khởi chạy Phân hệ Người Dùng (UserApp):
.\mvnw.cmd -pl user compile exec:java
```

**Trên Linux / macOS (Bash / Zsh):**
```bash
# Khởi chạy Phân hệ Quản Trị (AdminApp):
./mvnw -pl admin compile exec:java

# Khởi chạy Phân hệ Người Dùng (UserApp):
./mvnw -pl user compile exec:java
```

### Cách 2: Khởi chạy trực tiếp từ file JAR đã build

```bash
# Chạy User Client:
java -jar user/target/user-1.0.0.jar

# Chạy Admin Management:
java -jar admin/target/admin-1.0.0.jar
```

*(Lưu ý: Nếu chạy bằng lệnh `java -jar`, đảm bảo classpath chứa các thư viện dependency hoặc chạy qua Maven exec/IDE).*

### Cách 3: Mở trong IDE (IntelliJ IDEA, NetBeans, VS Code, Eclipse)
1. Chọn **Open Project** -> Chọn thư mục `ChatSystem` (nơi có file `pom.xml` gốc).
2. IDE sẽ tự động nhận diện mô hình Maven Multi-Module và tải dependencies.
3. Chạy trực tiếp `vn.chat.user.app.UserApp.main()` hoặc `vn.chat.admin.app.AdminApp.main()`.

---

## 4. Tài khoản Mẫu Thử nghiệm (Mock Accounts)

Hệ thống đã nạp sẵn bộ dữ liệu mẫu tiếng Việt để demo Version 1. Mật khẩu mẫu đáp ứng chính sách mật khẩu (tối thiểu 8 ký tự, có chữ hoa, chữ thường, số, ký tự đặc biệt); trong `90_seed.sql` mật khẩu được lưu dạng BCrypt.

| Tên đăng nhập | Mật khẩu | Họ và tên | Vai trò / Trạng thái |
|---|---|---|---|
| `admin` | `Admin@123` | Quản Trị Viên Hệ Thống | Quản trị viên (Đăng nhập AdminApp) |
| `nguyenvana` | `Pass@123` | Nguyễn Văn An | User (Có nhiều bạn bè, nhóm chat Đồ án) |
| `tranthib` | `Pass@123` | Trần Thị Bích | User (Admin nhóm Hội bạn cấp 3) |
| `lequangc` | `Pass@123` | Lê Quang Cường | User (Admin CLB Tin học HCMUS) |
| `phamthid` | `Pass@123` | Phạm Thị Dung | User (Thành viên nhóm đồ án) |
| `hoangvane` | `Pass@123` | Hoàng Văn Em | User |
| `nguyenlocked` | `Pass@123` | Nguyễn Văn Bị Khóa | Tài khoản bị khóa (Test thông báo lỗi khi login) |
| `spammer01` | `Pass@123` | Trần Quảng Cáo Rác | Tài khoản vi phạm (Được tạo để test A04/U12) |
| `chanan_demo` | `Pass@123` | Châu Ngọc Ân | Đã chặn `nguyenvana` (test U07) |
| `accepted_demo` | `Pass@123` | Lý Minh Đạt | Lời mời gửi `nguyenvana` đã đồng ý, là bạn (test U06) |
| `rejected_demo` | `Pass@123` | Tô Thanh Hà | Lời mời gửi `nguyenvana` đã từ chối (test U06) |
| `khac_demo` | `Pass@123` | Lâm Gia Khả | Giới tính Khác, không có địa chỉ (test U04, A01) |
| `tendai_demo` | `Pass@123` | (họ tên dài) | Họ tên và địa chỉ dài (test bố cục) |
| `nguyenvanan2`, `nguyenvananh` | `Pass@123` | Nguyễn Văn An / Nguyễn Văn Anh | Trùng/gần giống tên, cùng ngày tạo (test tìm kiếm, sắp xếp) |

> 💡 **Tính năng tiện lợi tại màn hình Đăng nhập (U01):** Có sẵn menu thả xuống **"⚡ Chọn nhanh tài khoản thử nghiệm"** giúp chuyển đổi nhanh chóng giữa các tài khoản người dùng mà không cần gõ lại mật khẩu!

---

## 5. Phạm vi chức năng Version 1 (mục tiêu, đang triển khai)

### Phân hệ Người Dùng (U01 - U12):
- **U01 - Đăng nhập:** Đăng nhập an toàn, bắt lỗi trạng thái tài khoản bị khóa, chuyển hướng đến MainFrame.
- **U02 - Đăng ký:** Form tạo tài khoản đầy đủ thông tin (Họ tên, ngày sinh, địa chỉ, giới tính, email), kiểm tra trùng lặp.
- **U03 - Khởi tạo lại mật khẩu:** Tạo mật khẩu ngẫu nhiên mới và thông báo gửi về email.
- **U04 - Cập nhật thông tin & Đổi mật khẩu:** Xem và sửa hồ sơ cá nhân, đổi mật khẩu bảo mật.
- **U05 - Danh sách bạn bè:** Lọc theo tên & trạng thái Online/Offline, nút tắt chat nhanh, tạo nhóm, hủy kết bạn, chặn tài khoản.
- **U06 - Danh sách lời mời kết bạn:** Quản lý lời mời đã nhận & đã gửi, chấp nhận, từ chối hoặc thu hồi lời mời.
- **U07 - Tìm kiếm người dùng:** Tìm kiếm theo tên / username (tự động loại trừ người đã block mình), gửi yêu cầu kết bạn.
- **U08 - Modal xác nhận hủy kết bạn & chặn:** Giải thích chi tiết hệ quả quy tắc chặn tài khoản.
- **U09 - Đoạn chat:** Danh sách cuộc trò chuyện, khung chat tin nhắn bong bóng theo thời gian thực, huy hiệu trực tuyến và bảo mật.
- **U10 - Tìm kiếm & Xóa tin nhắn:** Tìm kiếm tin nhắn theo từ khóa trong 1 cuộc trò chuyện hoặc toàn bộ, tính năng "Xóa đối với tôi" vs "Thu hồi với mọi người".
- **U11 - Nhóm chat:** Tạo nhóm (ít nhất 1 thành viên khác ngoài người tạo, tối đa 3 admin), đổi tên nhóm, thêm/xóa thành viên (chỉ Admin được xóa), gán quyền Admin, huy hiệu và cài đặt mã hóa đầu cuối E2EE.
- **U12 - Trợ lý AI (LLM Assist) & Báo cáo Spam:** Gợi ý/viết lại tin nhắn theo nhiều văn phong bằng AI mock, modal báo cáo vi phạm người dùng.

### Phân hệ Quản Trị Viên (A01 - A09):
- **A01 - Quản lý người dùng:** Lọc theo tên/username/trạng thái, sắp xếp theo tên/ngày tạo, CRUD đầy đủ, Khóa/Mở khóa tài khoản, Đổi mật khẩu, xem lịch sử đăng nhập & danh sách bạn bè của từng người.
- **A02 - Lịch sử đăng nhập:** Bảng nhật ký đăng nhập toàn hệ thống sắp xếp theo thứ tự thời gian.
- **A03 - Quản lý nhóm chat:** Xem danh sách nhóm, sắp xếp/lọc, xem chi tiết danh sách thành viên và admin của từng nhóm.
- **A04 - Quản lý báo cáo Spam:** Xem danh sách vi phạm, lọc theo trạng thái/thời gian, một click khóa tài khoản người vi phạm và đóng báo cáo.
- **A05 - Thống kê người dùng đăng ký mới:** Chọn khoảng thời gian ngày bắt đầu - ngày kết thúc, tìm kiếm theo tên, sắp xếp linh hoạt.
- **A06 - Biểu đồ đăng ký mới:** Bộ chọn năm (2024, 2025, 2026), biểu đồ cột JFreeChart thể hiện số lượng người đăng ký mới trên cả 12 tháng (kể cả tháng có giá trị 0), thẻ KPI thống kê tháng đỉnh điểm.
- **A07 - Thống kê bạn bè:** Hiển thị số lượng bạn bè trực tiếp (1-step) và số lượng bạn của bạn (2-step friends) bằng giải thuật duyệt đồ thị xã hội, hỗ trợ lọc theo toán tử `=`, `<`, `>`.
- **A08 - Thống kê người dùng hoạt động:** Lọc theo khoảng thời gian, thống kê số lần mở app, số người chat trực tiếp, số nhóm tham gia, hỗ trợ lọc theo toán tử `=`, `<`, `>`.
- **A09 - Biểu đồ người dùng hoạt động:** Biểu đồ đường JFreeChart trực quan hóa số lượng người dùng kích hoạt/mở ứng dụng theo 12 tháng của năm được chọn.

---

## 6. Thành viên và phân công

| Mã | Thành viên | Phạm vi chính |
|---|---|---|
| TV1 | Vy | Tài khoản, bạn bè, quản trị người dùng, nhật ký đăng nhập (U01-U08, A01, A02); tổng hợp báo cáo |
| TV2 | Trang | Chat riêng, nhóm, quản trị nhóm (U09-U12, A03); khung ứng dụng |
| TV3 | Thành (nhóm trưởng) | Spam, LLM, thống kê, biểu đồ (A04-A09); ghép SQL, dữ liệu mẫu, đóng gói |

Chi tiết: [`docs/PHAN_CONG_CONG_VIEC.md`](docs/PHAN_CONG_CONG_VIEC.md). Lịch và mốc nộp: [`docs/KE_HOACH_V1.md`](docs/KE_HOACH_V1.md).
