# Nền TLS và LOGIN — TV1

Ngày triển khai: 29/11/2026. Đây là bước dựng lõi server V2 theo phân công TV1.

Module `server` phụ thuộc `common`, độc lập với Swing. Luồng xử lý là
`LoginClient → SSLSocket → SSLServerSocket → AuthBUS → AuthDAO → MockDatabase`.
Client và server là hai JVM riêng. `AuthDAO` hiện dùng tài khoản mock để kiểm tra đường truyền;
chưa nối PostgreSQL/BCrypt, chưa chuyển đăng nhập GUI U01 sang server.

## Chạy thử bằng PowerShell trong VS Code

Mở terminal tại thư mục gốc Web Chat. Cần JDK 17+ và Maven Wrapper có trong repo.
`java`, `javac`, `keytool` cần nằm trên PATH. Script chạy tự chọn JAVA_HOME từ `javac`.

Tạo bộ khóa dùng riêng cho máy phát triển (chỉ chạy lần đầu):

```powershell
$env:CHAT_TLS_STORE_PASSWORD = 'ChatMe-local-demo-2026'
.\script\create-dev-tls.ps1
```

Script tạo `.tls/server.p12` chứa private key + chứng chỉ, `.tls/server.cer` chỉ chứa chứng chỉ,
và `.tls/client-truststore.p12` chỉ chứa chứng chỉ tin cậy. Các file này đã được loại khỏi Git.
Mật khẩu trên là ví dụ cho demo local, có thể thay bằng giá trị khác khi tạo bộ khóa.
Script không ghi đè bộ khóa đã tồn tại. Nếu cần tạo lại, dùng `-OutputDirectory` trỏ thư mục mới
và cấu hình lại đường dẫn keystore/truststore. Chứng chỉ tự ký RSA 3072, thời hạn 365 ngày,
có SAN `localhost`, `127.0.0.1`, `::1`; chỉ dùng cho thử nghiệm trên máy phát triển.

Terminal 1 — chạy server:

```powershell
$env:CHAT_TLS_STORE_PASSWORD = 'ChatMe-local-demo-2026'
.\script\run-tls.ps1 -Mode Server
```

Khi hiện `ChatMe TLS server (MOCK) listening on 127.0.0.1:8443`, mở terminal 2:

```powershell
$env:CHAT_TLS_STORE_PASSWORD = 'ChatMe-local-demo-2026'
$env:CHAT_LOGIN_USERNAME = 'nguyenvana'
$env:CHAT_LOGIN_PASSWORD = 'Pass@123'
.\script\run-tls.ps1 -Mode Client
Remove-Item Env:CHAT_LOGIN_PASSWORD
```

Client gửi LOGIN, in kết quả, gửi WHOAMI, rồi LOGOUT và đóng kết nối.
Kết quả đăng nhập mẫu (sessionId thay đổi mỗi phiên):

```json
{"code":"OK","session":{"sessionId":"...","userId":2,"username":"nguyenvana","role":"USER"}}
```

Thử quyền quản trị bằng `admin` / `Admin@123`; thử bị khóa bằng `nguyenlocked` / `Pass@123`;
thử mật khẩu sai để nhận `INVALID_CREDENTIALS`. Nhấn Ctrl+C ở terminal 1 để dừng server.
`run-tls.ps1` biên dịch module tương ứng trước khi chạy; có thể thêm `-Offline` nếu dependencies
đã được tải, hoặc `-SkipCompile` sau khi đã biên dịch. Không cần `mvn install`.

## Giao thức và phiên đăng nhập

Mỗi khung là một JSON object, kết thúc bằng newline, mã hóa UTF-8, tối đa 8192 ký tự.
Ví dụ lệnh nằm bên trong kênh TLS:

```json
{"command":"LOGIN","username":"nguyenvana","password":"Pass@123"}
{"command":"WHOAMI"}
{"command":"LOGOUT"}
```

`LOGIN` trim username, so sánh không phân biệt hoa thường; mật khẩu giữ nguyên.
Thiếu dữ liệu trả `INVALID_REQUEST`; sai thông tin trả `INVALID_CREDENTIALS`;
tài khoản LOCKED với mật khẩu đúng trả `LOCKED_ACCOUNT`. Chỉ thành công mới tạo phiên.
Gửi LOGIN lần nữa trên kết nối đã đăng nhập trả `ALREADY_AUTHENTICATED` và giữ phiên cũ.
`WHOAMI` trước LOGIN/sau LOGOUT trả `UNAUTHENTICATED`; lệnh chưa hỗ trợ trả `UNKNOWN_COMMAND`.

`SessionManager` lưu phiên trong bộ nhớ bằng ConcurrentHashMap. Mỗi kết nối có ID do server
tạo; client không được cung cấp ID kết nối để chọn phiên. `sessionId` trong phản hồi dùng để
nhận diện phiên, chưa phải token đăng nhập lại trên kết nối khác. Cho phép cùng tài khoản mở
nhiều kết nối; mỗi kết nối có một phiên riêng. LOGOUT hoặc mất kết nối chỉ xóa phiên tương ứng.
Server dọn toàn bộ kết nối/phiên khi tắt. Chưa đồng bộ trạng thái online, login_history hoặc
app_open_events với luồng GUI V1.

Chỉ bật TLS 1.2/1.3. Client dùng truststore, kiểm tra chứng chỉ và hostname trước khi gửi LOGIN,
theo [hướng dẫn JSSE của Oracle](https://docs.oracle.com/en/java/javase/17/security/java-secure-socket-extension-jsse-reference-guide.html).
Không dùng trust-all. Server dùng tối đa 32 worker, không xếp hàng kết nối vượt giới hạn;
handshake timeout 10 giây và read timeout 30 giây. Hết 30 giây không nhận thêm dữ liệu thì đóng
kết nối và xóa phiên. Đây là timeout đọc, chưa phải heartbeat cho kết nối chat dài hạn.
JSON lỗi nhận phản hồi lỗi; khung quá dài/bị cắt, lỗi TLS hoặc lỗi socket chỉ đóng client đó.
Không ghi nội dung request/mật khẩu/sessionId vào log server. Phản hồi không serialize model User.

## Cấu hình ngoài mã nguồn

| Biến môi trường | Mặc định | Ý nghĩa |
|---|---|---|
| `CHAT_TLS_STORE_PASSWORD` | Bắt buộc, tối thiểu 6 ký tự | Mật khẩu bộ khóa/truststore local |
| `CHAT_TLS_KEYSTORE` | `.tls/server.p12` | Keystore của server |
| `CHAT_TLS_TRUSTSTORE` | `.tls/client-truststore.p12` | Truststore của client |
| `CHAT_SERVER_HOST` | Server: `127.0.0.1`; client: `localhost` | Địa chỉ bind hoặc tên máy chủ |
| `CHAT_SERVER_PORT` | `8443` | Cổng TLS |
| `CHAT_LOGIN_USERNAME` | `nguyenvana` | Tài khoản client mẫu |
| `CHAT_LOGIN_PASSWORD` | Đọc ẩn từ console nếu có | Mật khẩu client mẫu |

Các đường dẫn tương đối tính từ project root khi chạy bằng `run-tls.ps1`.
Server mặc định chỉ lắng nghe loopback. Khi triển khai máy khác cần chứng chỉ có SAN phù hợp.

## users.role và ghi chú ghép code

`UserRole` gồm `USER`, `ADMIN`, độc lập với `GroupRole`. Model User mặc định USER;
MockDataSeeder gán ADMIN tường minh cho admin mẫu. Server lấy quyền từ dữ liệu tài khoản,
không dựa vào username và không tin trường role/userId trong request của client.

`01_accounts_social.sql` thêm `role VARCHAR(10) NOT NULL DEFAULT 'USER'` với CHECK hai giá trị.
`90_seed.sql` ghi rõ role cho cả 26 user: tài khoản admin là ADMIN, 25 tài khoản còn lại là USER.
SQL tiếp tục lưu mật khẩu BCrypt như trước. Với DB mới, chạy các script tạo schema rồi seed như
hướng dẫn hiện có. Với DB đã tạo, chạy `script/04_users_role.sql` để bổ sung cột và gán quyền
cho tài khoản admin demo (id/username/email khớp seed); migration không xóa dữ liệu và có thể chạy lại.
`CREATE TABLE IF NOT EXISTS` trong script 01 không tự thêm cột vào bảng cũ.

Theo yêu cầu lần này đã sửa POM cha, model/enum/protocol/transport trong common và role của seed;
TV2/TV3 cần rà soát các phần dùng chung khi ghép. Đây là ghi chú trong repo, chưa gửi thông báo
cho thành viên khác. Các constructor User hiện có vẫn dùng được. Đăng ký tài khoản hiện có
nhận mặc định USER; các luồng GUI mock tiếp tục chạy theo cơ chế V1.

## Kiểm tra lại

```powershell
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac).Source)
.\mvnw.cmd -B test
# Chỉ kiểm tra lõi TLS (sinh certificate tạm bằng keytool, không dùng .tls của bạn):
.\mvnw.cmd -B -pl server -am test
```

Test dùng cổng ephemeral và thư mục tạm, gồm LOGIN/LOGOUT/WHOAMI, mật khẩu sai, tài khoản khóa,
phiên độc lập/dọn khi disconnect, chống ghi đè phiên, role từ dữ liệu, JSON lỗi, khung quá dài,
chứng chỉ không tin cậy, hostname sai, và 20 kết nối TLS đồng thời.
Kết quả thực tế của lần triển khai được ghi tại `docs/review/tv1/TLS_LOGIN_VERIFICATION.md`.
