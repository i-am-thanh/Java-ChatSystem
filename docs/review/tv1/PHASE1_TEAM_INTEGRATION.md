# Rà tích hợp Phase 1 — 05/12/2026

> Yêu cầu hoàn tác ngày 05/12: gỡ phần mới thuộc U12 và rà Admin Phase 2 của Thành.
> Các số 230/93 bên dưới là kết quả trước hoàn tác, không phải nghiệm thu trạng thái sau hoàn tác.

Mốc bắt đầu: main 56bdb88 (code Trang/Thành kéo về). TV1 kiểm tra và nối các phần đang có,
không tự mở rộng SMTP/E2EE/U10/A03 của Phase 2. Giữ các DAO/handler và giao thức hiện hữu.

Các điểm cần sửa đã thấy trước khi chỉnh: LlmService khởi tạo HttpClient làm ServerApp lỗi
trên Windows khi selector/UnixDomainSockets không hoạt động; U12 còn GUI trình bày chưa nối BUS;
ACCOUNT_LOCKED cần đóng runtime/worker theo đúng phiên. Những thay đổi ghép ở ClientRuntime,
ChatPanel và dialog U12 được ghi tại đây để Trang/Thành rà soát; không gửi thông báo bên ngoài.
Mỗi đầu việc được kiểm thử, ghi AI log TV1 và commit riêng theo quy tắc [Vy].

- **Khôi phục khởi động server và HTTP LLM sau ghép Phase 1**: 18 test PostgreSQL/TLS qua: LLM HTTP local, lỗi HTTP, escape output; login/chat và server TV3 hồi quy qua; không gọi dịch vụ AI ngoài. [Bằng chứng](evidence/integration-2026-12-05/01-llm-transport.txt).

- **Nối thu hồi phiên Admin với runtime User/chat**: 4/4 test PostgreSQL/TLS mới qua: Admin khóa User/Admin, notification cũ không ảnh hưởng login mới, shutdown dọn online; hồi quy login/delivery/DTO chat 14 test qua. [Bằng chứng](evidence/integration-2026-12-05/02-sessions.txt).

- **Nối báo cáo spam từ Chat tới Admin A04**: 7/7 test PostgreSQL/TLS qua: GUI xác nhận gửi, BUS tới Admin, chống trùng và minh chứng riêng tư/xóa/clear; 4 test TV3 hồi quy qua trong cùng lượt. [Bằng chứng](evidence/integration-2026-12-05/03-spam-integration.txt).

- **Nối trợ lý AI với bản nháp ChatPanel**: 6/6 test PostgreSQL/TLS/HTTP qua và 4 test BUS User hồi quy qua; HTTP fixture chậm 11 giây vẫn nhận gợi ý, EDT hoạt động; GUI LIVE_API/fallback đã xem ảnh; áp dụng không thêm tin nhắn, BUS cũ không dùng phiên mới; không gọi API ngoài. [Bằng chứng](evidence/integration-2026-12-05/04-llm-gui.txt).

- **ĐÃ HOÀN TÁC kiểm thử GUI Admin mới thêm (`fc3225c`)** theo yêu cầu người dùng vì thuộc phần rà Phase 2 của Thành; giữ nguyên các màn/DAO/handler Admin do thành viên cung cấp.

- **Sửa bộ chạy thử hai UserApp tương thích JDK hiện tại**: 2/2 test ba JVM/PostgreSQL/TLS qua: ServerApp production, hai UserApp online/offline/READ, lịch sử 27 tin không trùng, vòng đời listener, nhóm và quyền admin, mất kết nối; không dùng mock relay. [Bằng chứng](evidence/integration-2026-12-05/06-two-user-apps.txt).

- **Tổng hợp kiểm thử và hướng dẫn chạy sau ghép Phase 1**: 230/230 test qua, 0 lỗi/0 skip; 93 test Phase 1 PostgreSQL thật; build cả ba standalone JAR và 5 kiểm tra đóng gói qua; User/Admin mở và đóng sạch; không đưa dependency test vào server JAR hoặc driver DB vào client. [Bằng chứng](evidence/integration-2026-12-05/07-final-verification.txt).

## Kết quả cuối

Lệnh `.\script\test-phase1.ps1 -All -Offline` hoàn tất trên Windows, JDK 21 và PostgreSQL 16.16:

| Module | Số test | Lỗi / bỏ qua |
|---|---:|---:|
| user | 64 | 0 / 0 |
| admin | 40 | 0 / 0 |
| server (gồm kiểm thử common/net) | 126 | 0 / 0 |
| **Tổng** | **230** | **0 / 0** |

Trong đó 93 test Phase 1 chạy với PostgreSQL/TLS thật. `common` cũng build thành công.
Test ba JVM xác nhận online/offline, DELIVERED/READ, lịch sử 27 tin không trùng,
vòng đời listener, tạo/thêm thành viên/gán admin nhóm và mất kết nối.
Test AdminFrame dùng MockDatabase rỗng và mở đủ A01, A02, A04–A09.
Các test U12 xác nhận gửi báo cáo tới A04, chống minh chứng không hợp lệ, hủy giữ bản nháp,
áp dụng AI không gửi tin và HTTP chậm 11 giây không chặn Swing EDT.

`mvnw.cmd -B -o package -DskipTests` build đủ server/user/admin standalone.
Đã chạy server JAR với PostgreSQL và cấu hình ngoài; client mẫu LOGIN → WHOAMI → LOGOUT qua TLS;
User JAR và Admin JAR mở màn đăng nhập rồi đóng với exit code 0.
Đã kiểm tra server JAR không kéo theo User/Admin test dependency, client JAR không có driver PostgreSQL.

## Các điểm bàn giao

- Giữ các handler chat/nhóm của Trang và Admin/spam/thống kê của Thành trong Phase1Application;
  ServerApp tiếp tục nối cả eventSink và chatEventSink. Test support nay nối giống production.
- ClientRuntime/User và AdminRuntime cùng nhận thu hồi phiên; notification/logout cũ chỉ tác động phiên cũ.
  Server shutdown chờ các worker dọn trạng thái online trước khi đóng Hibernate.
- ChatPanel lấy người bị báo cáo từ peer/người gửi thực; dialog U12 gọi BUS trong nền.
  SPAM_REPORT_CREATE có `checkOnly=true` để đọc pending của actor; đặc tả trong PROTOCOL_V2.
- LlmAssistBUS gọi handler server; chỉ server giữ API key. Giao diện phân biệt LIVE_API và fallback;
  timeout riêng cho LLM và gợi ý chỉ đưa vào ô soạn của đúng hội thoại/phiên.
- Thay đổi server/pom chỉ thêm dependency Admin ở scope test. Không thay model/enum chung hoặc POM cha.

Các commit theo đầu việc:

| Việc | Commit |
|---|---|
| Khởi động server và HTTP LLM | [9c20e98](https://github.com/i-am-thanh/Java-ChatSystem/commit/9c20e98) |
| Thu hồi phiên User/Admin | [f304f46](https://github.com/i-am-thanh/Java-ChatSystem/commit/f304f46) |
| Báo cáo spam Chat → Admin | [bec39fa](https://github.com/i-am-thanh/Java-ChatSystem/commit/bec39fa) |
| AI → bản nháp chat | [02f66e8](https://github.com/i-am-thanh/Java-ChatSystem/commit/02f66e8) |
| Kiểm thử GUI Admin thật | [fc3225c](https://github.com/i-am-thanh/Java-ChatSystem/commit/fc3225c) |
| Bộ chạy hai UserApp trên JDK hiện tại | [1df4a69](https://github.com/i-am-thanh/Java-ChatSystem/commit/1df4a69) |

## Chạy trên môi trường cục bộ hiện tại

```powershell
.\script\local-postgres.ps1 -Action Start
.\mvnw.cmd -B -o package -DskipTests
# Terminal 1:
.\script\run-tls.ps1 -Mode Server -SkipCompile
# Terminal 2 và 3: mở hai UserApp, đăng nhập hai tài khoản khác nhau
.\script\run-tls.ps1 -Mode User -SkipCompile
# Terminal khác: Admin
java -jar .\admin\target\admin-1.0.0-standalone.jar
```

Seed local: User `nguyenvana` và `tranthib`, mật khẩu `Pass@123`; Admin `admin` / `Admin@123`.
Cấu hình DB/TLS và khóa thật nằm ngoài Git; chỉ server truy cập DB. Hướng dẫn thiết lập máy khác:
[PHASE1_TV1.md](../../PHASE1_TV1.md), [TLS_LOGIN.md](../../TLS_LOGIN.md).

Chưa kiểm thử API của nhà cung cấp bên ngoài bằng khóa thật; LIVE_API được xác minh bằng HTTP fixture cục bộ.
Muốn dùng AI thật cần cấu hình `llm.apiKey` và provider/model trong config.properties của server.
SMTP U03, U10, A03 dữ liệu thật, E2EE và push online/offline vẫn theo Phase 2.
Đây là kiểm thử nhiều JVM trên cùng máy, chưa thay thế kiểm thử LAN nhiều máy hoặc kiểm thử tải của nhóm.
