# Phase 1 — phần việc của Vy

Phạm vi Phase 1: đăng nhập/đăng ký/hồ sơ/đổi mật khẩu (U01/U02/U04); login_history/app_open_events; bạn bè, lời mời, tìm người,
hủy bạn/block; heartbeat 30 giây và cô lập lỗi client. Chỉ server kết nối PostgreSQL.
Giao thức Packet/Dispatcher và cấu hình của Thành được tái sử dụng; client dùng ServerConnection của Trang.

Kết quả riêng TV1 ngày 30/11: **166/166 test qua**, gồm **35 test Phase 1 dùng PostgreSQL thật**.
Báo cáo: [PHASE1_VERIFICATION.md](review/tv1/PHASE1_VERIFICATION.md).
Code Phase 1 Trang/Thành đã được ghép ngày 05/12; xem kết quả mới nhất và các điểm nối
tại [PHASE1_TEAM_INTEGRATION.md](review/tv1/PHASE1_TEAM_INTEGRATION.md).

## PostgreSQL cục bộ riêng

Runtime/data/password nằm trong `.local/`, được Git bỏ qua. Đây là cluster riêng, chỉ lắng nghe
`127.0.0.1:55432`; không cài Windows service và không sửa PostgreSQL khác trên máy.
Database ứng dụng: `chat_system_db`. Database kiểm thử tách biệt: `chatme_phase1_test`.
Script kiểm thử chỉ được phép xóa/reset dữ liệu của database có đúng tên kiểm thử này.

Runtime PostgreSQL portable tải từ
[EDB](https://www.enterprisedb.com/download-postgresql-binaries),
file `postgresql-16.16-2-windows-x64-binaries.zip`, SHA256
`add1de261b150e6923266abee293f05050795e73f5356158aee4221a2170c073`.
Giải nén vào `.local/` để có `.local/pgsql/bin/pg_ctl.exe`.

```powershell
.\script\local-postgres.ps1 -Action Start
# Khi không dùng:
.\script\local-postgres.ps1 -Action Stop
# Chạy kiểm tra PostgreSQL + TLS:
.\script\test-phase1.ps1
```

Khi DB chưa tồn tại, script tạo và chạy 01, 02, 03, 90 rồi migration 05, 06.
Không gọi script 00 vì script đó xóa database có sẵn. Nếu DB đã có, giữ dữ liệu và chỉ áp dụng
migration 05 unique username/email (không phân biệt hoa thường) và 06 unique pending hai chiều. `config.properties` được tạo nếu
chưa có; không ghi đè cấu hình hiện hữu. Mật khẩu local được sinh ngẫu nhiên, không in ra log.

## Quy ước tích hợp

- Phần TV1 ngày 30/11 không chuyển DAO của chat/nhóm, Admin, spam hay thống kê.
  Lượt rà ghép 05/12 giữ các handler/DAO do Trang/Thành cung cấp và xử lý thu hồi phiên.
  Phần nối GUI/BUS U12 và kiểm thử rà Admin mới thêm đã được hoàn tác theo yêu cầu người dùng;
  U12 và rà A05–A09 tiếp tục do Thành làm trong Phase 2. Xem phạm vi còn giữ trong báo cáo tích hợp.
- Mỗi lệnh TV1 được bổ sung vào `docs/PROTOCOL_V2.md` trước khi thêm handler.
- Các sửa đổi ở ServerApp/Dispatcher/common/navigation phục vụ ghép TV1 được ghi rõ trong tài liệu này.
- Mỗi đầu việc có một dòng AI log riêng và commit `[Vy] <type>(module): ...` sau kiểm tra.
- Mẫu UI V1 và kiểm thử mock cũ dùng riêng cho preview/test; đường chạy Phase 1 của TV1 dùng server.

## Bằng chứng theo đầu việc

- **Đăng nhập BCrypt và phiên PostgreSQL**: 4/4 test TLS + PostgreSQL qua: đúng/sai/khóa, giả role/userId, nhiều phiên và dữ liệu không phụ thuộc mock. Bằng chứng: [02-login.txt](review/tv1/evidence/phase1/02-login.txt).

- **Đăng ký tài khoản PostgreSQL**: 3/3 test TLS + PostgreSQL qua: đăng ký/đăng nhập lại, password hash không lộ, validation/đồng ý điều khoản, duplicate và đăng ký đồng thời chỉ tạo một tài khoản. Bằng chứng: [03-registration.txt](review/tv1/evidence/phase1/03-registration.txt).

- **Hồ sơ cá nhân và đổi username trên server**: 3/3 test TLS + PostgreSQL qua: sửa hồ sơ không nâng role/đổi tài khoản khác, validation/duplicate không ghi dở, đổi username và đăng nhập lại bằng tên mới. Bằng chứng: [04-profile.txt](review/tv1/evidence/phase1/04-profile.txt).

- **Đổi mật khẩu BCrypt trên PostgreSQL**: 2/2 test TLS + PostgreSQL qua: hash mới lưu thật, mật khẩu cũ không đăng nhập được, không đổi tài khoản khác; sai mật khẩu/yếu/không khớp/quá byte không ghi dữ liệu. Bằng chứng: [05-password.txt](review/tv1/evidence/phase1/05-password.txt).

- **Ghi lịch sử đăng nhập và sự kiện mở ứng dụng**: 2/2 test PostgreSQL + TLS qua: mỗi đăng nhập thành công đúng một cặp bản ghi; sai/khóa không ghi; trigger giả lỗi app_open xác nhận rollback lịch sử, online và không tạo phiên. Bằng chứng: [06-login-audit.txt](review/tv1/evidence/phase1/06-login-audit.txt).

- **Danh sách bạn bè và tìm người trên PostgreSQL**: 2/2 test PostgreSQL + TLS qua: dữ liệu thật, chống giả userId, quan hệ, block, email và wildcard/SQL injection. Bằng chứng: [07-friends.txt](review/tv1/evidence/phase1/07-friends.txt).

- **Vòng đời lời mời kết bạn trên PostgreSQL**: 2/2 test PostgreSQL + TLS qua: quyền sở hữu, request cũ, accept/reject/cancel, validation và gửi ngược chiều đồng thời chỉ có một pending. Bằng chứng: [08-requests.txt](review/tv1/evidence/phase1/08-requests.txt).

- **Hủy kết bạn, chặn và bỏ chặn nguyên tử**: 3/3 test PostgreSQL + TLS qua: chặn hai chiều, lặp lại, bỏ chặn không khôi phục; trigger lỗi rollback friendship; accept/block đồng thời không để lại bạn. Bằng chứng: [09-block.txt](review/tv1/evidence/phase1/09-block.txt).

- **Heartbeat 30 giây và cô lập lỗi client**: 3/3 test PostgreSQL + TLS qua: giữ phiên khi idle, mất heartbeat xóa phiên/offline; server treo báo EDT một lần; frame dở/quá dài/JSON lỗi/plaintext không ảnh hưởng client tốt. Bằng chứng: [10-heartbeat.txt](review/tv1/evidence/phase1/10-heartbeat.txt).

- **Nối giao diện tài khoản Swing với TLS và PostgreSQL**: 3/3 test PostgreSQL + TLS qua với BUS GUI thật: đăng ký/duplicate/login, sửa hồ sơ, đổi username/mật khẩu, actor từ phiên và ProfilePanel dùng cache trên EDT. Bằng chứng: [11-user-account.txt](review/tv1/evidence/phase1/11-user-account.txt).

- **Nối giao diện bạn bè, lời mời và chặn với server thật**: 2/2 test PostgreSQL + TLS qua với FriendBUS thật: dữ liệu/DTO thời gian, vòng đời lời mời, block/unblock, giả actor không tác dụng, event trên EDT và online/offline hai client. Bằng chứng: [12-user-friend.txt](review/tv1/evidence/phase1/12-user-friend.txt).

- **Xác minh luồng Swing thật và ổn định phiên client**: 1/1 test Swing đầu cuối qua trên Windows: UI còn phản hồi, hồ sơ lưu DB, gửi/nhận lời mời hai client, danh sách bạn cập nhật và đăng xuất offline; đã xem hai ảnh render. Bằng chứng: [13-swing.txt](review/tv1/evidence/phase1/13-swing.txt).

- **Sửa pool PostgreSQL khi đăng nhập đồng thời**: 20/20 đăng nhập đồng thời thành công, đúng 20 cặp audit và cleanup; toàn reactor 164 test qua, 0 lỗi và 0 skip. Bằng chứng: [15-concurrent.txt](review/tv1/evidence/phase1/15-concurrent.txt).

- **Phân trang social để bảo đảm giới hạn frame TLS**: 2/2 test PostgreSQL + TLS qua với 100 user tên dài bị JSON escape, 45 bạn/21 block/22 lời mời nhận/21 gửi; từng frame dưới 8192; toàn reactor 166 test qua, 0 lỗi/skip. Bằng chứng: [17-pagination.txt](review/tv1/evidence/phase1/17-pagination.txt).

- **Cập nhật lệnh chạy V2 và kiểm tra JAR độc lập**: Package 4 module qua; JAR server khởi động PostgreSQL/Hikari, LOGIN-WHOAMI-LOGOUT qua JAR client, UserApp mở/đóng đúng; SQL mới 26 user/1 ADMIN/26 BCrypt và PG restart qua. Bằng chứng: [14-packaged.txt](review/tv1/evidence/phase1/14-packaged.txt).

- **Tổng hợp hướng dẫn, bàn giao và bằng chứng Phase 1 TV1**: 166/166 test qua, 35 test Phase 1 dùng PostgreSQL thật; JAR/SQL/20 client/Swing và dữ liệu dài đã kiểm tra; git diff check và kiểm tra secret qua. Bằng chứng: [16-full-suite.txt](review/tv1/evidence/phase1/16-full-suite.txt).

## Ghi chú ghép cấu hình DB với Thành
Test 20 LOGIN đồng thời phát hiện pool tích hợp Hibernate trả HibernateException khi hết 10 connection. TV1 bổ sung hibernate-hikaricp cùng phiên bản ORM vào server/pom.xml và cấu hình Hikari trong HibernateUtil, tiếp tục dùng db.poolSize hiện có. Không thay POM cha, schema hay API inTransaction. Đây là thông báo kỹ thuật trong repo cho phần cấu hình dùng chung; chưa gửi tin nhắn hay có xác nhận thành viên khác.

Hikari giữ tối đa `db.poolSize` kết nối và chờ tối đa 5 giây khi pool đang bận. Tích hợp theo
[Hibernate ORM 6.6 — HikariCP](https://docs.hibernate.org/orm/6.6/userguide/html_single/#database-connectionprovider-hikari).

## Khởi chạy và bàn giao

```powershell
# Terminal 1:
.\script\local-postgres.ps1 -Action Start
.\script\run-tls.ps1 -Mode Server
# Terminal 2:
.\script\run-tls.ps1 -Mode User
# Toàn bộ kiểm thử V1/Phase 0/Phase 1:
.\script\test-phase1.ps1 -All
```

`run-tls.ps1` build standalone JAR cùng dependencies; `-SkipCompile` dùng JAR hiện tại,
`-Offline` dùng cache Maven. Client mẫu `LOGIN` chạy bằng `-Mode Client`; xem [TLS_LOGIN.md](TLS_LOGIN.md).
Đã kiểm tra stop/start PostgreSQL giữ dữ liệu; schema/migration/seed trên database trống và JAR hai JVM.

UserApp mặc định dùng TLS và không seed MockDatabase. Preview dùng rõ tham số `--*-state=...`;
các bộ test V1 còn dùng mock riêng. Chỉ server có PostgreSQL driver. GUI gọi AccountBUS/ProfileBUS/
FriendBUS trên SwingWorker; ProfilePanel trên EDT đọc snapshot login, refresh chạy nền.
ClientRuntime bọc ServerConnection mà không sửa lớp kết nối của Trang; ClientHeartbeat là lớp bổ sung ở common/net.
Đăng xuất/mất kết nối dọn socket/phiên. Không tự gửi lại request ghi khi kết nối đã mất.

Các điểm ghép để Thành/Trang rà soát: ServerApp khởi tạo Hibernate và Phase1Application, đăng ký
AccountEntity; Phase1Application đăng ký handler TV1 và nối eventSink tới sendEventToUser;
HibernateUtil dùng Hikari; MainFrame/Navigator xử lý kết thúc phiên; UserApp bật runtime.
Không sửa model/enum hay POM cha trong phần Phase 1 này. Social event sau commit có payload rỗng,
client tải lại snapshot. U05/U06 dùng polling có sẵn; online/offline được đọc từ PostgreSQL.

SMTP U03 và push trạng thái online/offline thuộc Phase 2 theo kế hoạch nhóm. U03 ở chế độ thật
thông báo chức năng email chưa được tích hợp, không gửi mail giả hay đổi mật khẩu trong mock.
Lượt 05/12 đã ghép U09/U11 và Admin/LLM/thống kê của Trang/Thành. Kiểm thử ngày 30/11 trong tài liệu này
xác minh tài khoản/social; kiểm thử chat realtime hai UserApp riêng và kết quả mới nằm trong báo cáo tích hợp.

Social đọc theo trang 3 phần tử/mảng để bảo đảm frame 8192 ký tự với tên dài bị JSON escape.
FriendBUS ghép các trang trước khi trả snapshot cho GUI; totalFriends/totalBlocked và nextOffset
được đặc tả trong PROTOCOL_V2. Mutation không được tự gửi lại khi mất kết nối.
