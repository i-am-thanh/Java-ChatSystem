# TLS và LOGIN — TV1 Phase 1

Ngày cập nhật: 30/11/2026. Luồng hiện tại:
`Swing/LOGIN sample → ServerConnection/SSLSocket → SSLServerSocket → Dispatcher → service → Hibernate/PostgreSQL`.
Chi tiết phạm vi và kiểm thử: [PHASE1_TV1.md](PHASE1_TV1.md).

## Chuẩn bị và chạy trên Windows

Cần Java 17+, Maven Wrapper của repo. PostgreSQL riêng tại `.local/` chỉ lắng nghe
`127.0.0.1:55432`; cách đặt runtime portable ở [PHASE1_TV1.md](PHASE1_TV1.md).

```powershell
# Lần đầu, tạo keystore/truststore phát triển (không ghi đè khóa đã có):
$env:CHAT_TLS_STORE_PASSWORD = 'ChatMe-local-demo-2026'
.\script\create-dev-tls.ps1
.\script\local-postgres.ps1 -Action Start

# Terminal 1:
.\script\run-tls.ps1 -Mode Server
# Terminal 2, ứng dụng Swing:
.\script\run-tls.ps1 -Mode User
```

`config.properties` nằm ngoài JAR, được Git bỏ qua. Client chỉ đọc server/TLS,
server đọc thêm cấu hình DB. Có thể dùng `--config=<path>` khi chạy Java trực tiếp.
Đường dẫn tương đối tính từ thư mục đang chạy; script đặt thư mục đó về project root.
Tệp mẫu là `config.example.properties`. Trên máy hiện tại local-postgres tạo cấu hình nếu chưa có,
không ghi đè tệp hiện hữu. Mật khẩu DB được sinh ngẫu nhiên trong `.local/`.

Client lệnh mẫu:

```powershell
$env:CHAT_LOGIN_USERNAME = 'nguyenvana'
$env:CHAT_LOGIN_PASSWORD = 'Pass@123'
try { .\script\run-tls.ps1 -Mode Client } finally { Remove-Item Env:CHAT_LOGIN_PASSWORD }
```

Kết quả đã kiểm tra với hai JVM và JAR độc lập:

```text
LOGIN: OK; username=nguyenvana; role=USER
WHOAMI: userId=2
LOGOUT: true
```

Admin seed dùng `admin` / `Admin@123`; tài khoản khóa mẫu `nguyenlocked` / `Pass@123`.
Script đóng gói JAR kèm dependencies trước khi chạy; thêm `-Offline` nếu cache đã đủ,
`-SkipCompile` nếu JAR hiện tại đã được build. Dừng server bằng Ctrl+C.

## Packet và phiên

Mỗi frame là một dòng JSON UTF-8, tối đa 8192 ký tự; đặc tả:
[PROTOCOL_V2.md](PROTOCOL_V2.md). Ví dụ bên trong kênh TLS:

```json
{"type":"request","id":"login-1","command":"LOGIN","payload":{"username":"nguyenvana","password":"Pass@123"}}
{"type":"request","id":"who-1","command":"WHOAMI","payload":{}}
{"type":"request","id":"logout-1","command":"LOGOUT","payload":{}}
```

LOGIN trim username và tìm không phân biệt hoa thường; giữ nguyên mật khẩu và kiểm tra BCrypt.
Server lấy userId/role từ DB, không tin actor/role do client gửi. Phiên gắn với kết nối;
`sessionId` không dùng để đăng nhập lại trên socket khác. Nhiều kết nối cùng tài khoản được phép.
Chỉ kết nối cuối logout/ngắt mới đặt offline. Lịch sử đăng nhập, sự kiện mở app và online ghi trong
cùng transaction; không có phiên thành công khi DB rollback. Response user không chứa password/hash.

ClientHeartbeat gửi PING mỗi 10 giây; deadline 30 giây. Server watchdog giới hạn 30 giây
không có frame hoàn chỉnh và 10 giây handshake. Lỗi một client không dừng accept loop;
server tối đa 32 worker. Mỗi request GUI chạy trong SwingWorker; event/lỗi mất kết nối báo trên EDT.

Chỉ bật TLS 1.2/1.3, kiểm tra truststore và hostname. Chứng chỉ local do create-dev-tls tạo
có SAN localhost/127.0.0.1/::1; keystore, private key và cấu hình thật không commit.
Các lớp AuthBUS/TlsAuthClient mock cũ phục vụ regression Phase 0; ServerApp production dùng Packet V2.

## Database và kiểm thử

DB mới: chạy 01, 02, 03, 90. DB đã có từ V1: áp dụng migration 04 (role),
05 (unique username/email không phân biệt hoa thường), 06 (pending pair hai chiều).
Không dùng 00 với dữ liệu cần giữ. Chỉ server có PostgreSQL driver.

```powershell
.\script\test-phase1.ps1 -All
# Một nhóm kiểm tra:
.\script\test-phase1.ps1 -Test PostgresLoginTest
# JAR độc lập:
.\mvnw.cmd -B package -DskipTests
```

Các test thật chỉ reset database có đúng tên `chatme_phase1_test`; không reset DB ứng dụng.
Có kiểm thử TLS, BCrypt, quyền phiên, đăng ký đồng thời, rollback audit/block, lời mời đối chiều,
heartbeat/frame lỗi, BUS client và thao tác Swing từ login đến logout. Test Phase 0 và GUI V1 được giữ.
