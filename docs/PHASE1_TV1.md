# Phase 1 — phần việc của Vy

Phạm vi: tài khoản U01–U04; login_history/app_open_events; bạn bè, lời mời, tìm người,
hủy bạn/block; heartbeat 30 giây và cô lập lỗi client. Chỉ server kết nối PostgreSQL.
Giao thức Packet/Dispatcher và cấu hình của Thành được tái sử dụng; client dùng ServerConnection của Trang.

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

Khi DB chưa tồn tại, script tạo và chạy 01, 02, 03, 90 rồi migration 05.
Không gọi script 00 vì script đó xóa database có sẵn. Nếu DB đã có, giữ dữ liệu và chỉ áp dụng
migration unique username/email (không phân biệt hoa thường). `config.properties` được tạo nếu
chưa có; không ghi đè cấu hình hiện hữu. Mật khẩu local được sinh ngẫu nhiên, không in ra log.

## Quy ước tích hợp

- TV1 không chuyển DAO của chat/nhóm, Admin, spam hay thống kê của các thành viên khác.
- Mỗi lệnh TV1 được bổ sung vào `docs/PROTOCOL_V2.md` trước khi thêm handler.
- Các sửa đổi ở ServerApp/Dispatcher/common/navigation phục vụ ghép TV1 được ghi rõ trong tài liệu này.
- Mỗi đầu việc có một dòng AI log riêng và commit `[Vy] <type>(module): ...` sau kiểm tra.
- Mẫu UI V1 và kiểm thử mock cũ dùng riêng cho preview/test; đường chạy Phase 1 của TV1 dùng server.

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
