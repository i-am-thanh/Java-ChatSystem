# Tích hợp Phase 1 — trạng thái sau hoàn tác phần Phase 2

Ngày 05/12/2026, người dùng yêu cầu gỡ phần mới thuộc công việc Phase 2 của Thành,
giữ code gốc của các thành viên và các sửa lỗi tích hợp Phase 0/1. Nhánh làm việc: `main`.
Mốc code nhóm trước lượt tích hợp: `56bdb88`; mốc trước hoàn tác: `3c800d6`.

## Phần đã hoàn tác

| Phần mới thêm | Commit gốc | Commit hoàn tác |
|---|---|---|
| Kiểm thử GUI Admin A01/A02/A04–A09 phục vụ rà Phase 2 | `fc3225c` | [53e7aed](https://github.com/i-am-thanh/Java-ChatSystem/commit/53e7aed) |
| AI chèn gợi ý vào bản nháp U12, timeout riêng và test GUI | `02f66e8` | [afe3a51](https://github.com/i-am-thanh/Java-ChatSystem/commit/afe3a51) |
| Báo spam từ GUI U12 tới DB/Admin, kiểm tra minh chứng và checkOnly mới thêm | `bec39fa` | [1342679](https://github.com/i-am-thanh/Java-ChatSystem/commit/1342679) |

Đã xóa ba test mới: PostgresAdminGuiIntegrationTest, PostgresLlmGuiIntegrationTest,
PostgresSpamIntegrationTest và ba file bằng chứng riêng 03/04/05 của phần này.
Các GUI/BUS/DAO/handler đã có của Trang/Thành được khôi phục, không xóa nguyên file gốc.
U12 hiện trở lại trạng thái trước lượt làm này; nối GUI AI/báo spam và rà A05–A09 do Thành làm ở Phase 2.

Mỗi phần hoàn tác có một dòng AI log và một commit riêng theo mẫu `[Vy] type(module): ...`.
Các dòng AI log 33–35 giữ lịch sử nhưng được đánh dấu ĐÃ HOÀN TÁC theo yêu cầu người dùng.

## Phần Phase 0/1 được giữ

- `9c20e98`: sửa LlmService để không làm server lỗi khi khởi động trên Windows;
  HTTP có timeout/giới hạn phản hồi và kiểm thử transport cục bộ.
- `f304f46`: thu hồi phiên User/Admin, bỏ thông báo phiên cũ, cleanup online khi server đóng;
  dependency Admin chỉ ở scope test và test support nối event giống production.
- `1df4a69`: sửa classpath bộ chạy hai UserApp cho JDK hiện tại.
- Toàn bộ code tài khoản/social, chat/nhóm, Admin/spam/thống kê đã có từ các thành viên.

Đối chiếu Git xác nhận 10 file production/giao thức U12 khớp `56bdb88`:
PROTOCOL_V2, SpamRepository, SpamService, ChatBUS, SpamReportBUS, LlmAssistBUS,
ChatPanel, ReportSpamDialog, LlmAssistDialog, RemoteChatData.
ClientRuntime khớp `f304f46`; PostgresLlmTransportTest khớp `9c20e98`.
Các file của sửa lỗi Phase 0/1 còn lại khớp `3c800d6`.

## Kiểm tra sau hoàn tác

- [Hoàn tác rà Admin](evidence/rollback-2026-12-05/01-admin-rollback.txt): 4 test TV3 PostgreSQL/TLS qua.
- [Hoàn tác AI U12](evidence/rollback-2026-12-05/02-ai-rollback.txt): 7 test HTTP/phiên PostgreSQL/TLS qua; 4 test BUS User hồi quy qua.
- [Hoàn tác báo spam U12](evidence/rollback-2026-12-05/03-spam-rollback.txt): 7 test TV3/DTO chat PostgreSQL/TLS qua; 4 test BUS User hồi quy qua; đối chiếu source qua.

Đã chạy `mvnw.cmd -B -o clean` để bỏ cả class/JAR cũ, rồi chạy toàn bộ
`.\script\test-phase1.ps1 -All -Offline` và đóng gói lại ba standalone JAR.
Kết quả cuối được lưu tại [04-final-verification.txt](evidence/rollback-2026-12-05/04-final-verification.txt).
Lượt đầu gặp lỗi dọn log tạm của JUnit do Windows giữ file sau khi các kiểm tra nghiệp vụ đã qua;
đã chạy lại nguyên bộ test với cùng code để xác nhận kết quả cuối.

| Module | Số test | Lỗi / bỏ qua |
|---|---:|---:|
| user | 64 | 0 / 0 |
| admin | 40 | 0 / 0 |
| server (gồm kiểm thử common/net) | 119 | 0 / 0 |
| **Tổng** | **223** | **0 / 0** |

Trong đó 86 test Phase 1 dùng PostgreSQL thật. Số test giảm 7 do xóa đúng ba test class
Phase 2 vừa thêm (1 Admin + 3 AI GUI + 3 spam), không bỏ qua test còn lại.
Hai UserApp và ServerApp chạy ba JVM riêng vẫn kiểm tra online/offline, DELIVERED/READ,
lịch sử phân trang, nhóm và mất kết nối. Không còn ba test class đã xóa trong bản build mới.
Năm kiểm tra JAR đều qua: server khởi động với PostgreSQL, LOGIN mẫu qua TLS,
User/Admin mở và đóng sạch; dependency test và driver DB nằm đúng module.

Kết quả 230/93 trong [bằng chứng cũ](evidence/integration-2026-12-05/07-final-verification.txt)
là lịch sử trước hoàn tác, không phải số kiểm thử của trạng thái hiện tại.

## Chạy trên môi trường cục bộ

```powershell
.\script\local-postgres.ps1 -Action Start
.\mvnw.cmd -B -o package -DskipTests
# Terminal 1:
.\script\run-tls.ps1 -Mode Server -SkipCompile
# Terminal khác, User:
.\script\run-tls.ps1 -Mode User -SkipCompile
# Terminal khác, Admin:
java -jar .\admin\target\admin-1.0.0-standalone.jar
```

User seed: `nguyenvana` / `tranthib`, mật khẩu `Pass@123`; Admin: `admin` / `Admin@123`.
DB kiểm thử riêng: `chatme_phase1_test`, loopback 55432; không reset DB ứng dụng.
Cấu hình DB/TLS nằm ngoài Git. Xem [PHASE1_TV1.md](../../PHASE1_TV1.md), [TLS_LOGIN.md](../../TLS_LOGIN.md).
SMTP, U10, A03 dữ liệu thật, E2EE, U12 và push online/offline tiếp tục theo phân công Phase 2.
