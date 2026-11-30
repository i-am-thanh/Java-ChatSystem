# Kiểm chứng Phase 1 của Vy — 30/11/2026

Đã hoàn thành phần tài khoản/social, audit, heartbeat và cô lập lỗi client trên PostgreSQL.
Hướng dẫn chạy và bàn giao: [PHASE1_TV1.md](../../PHASE1_TV1.md).

## Kết quả cuối

Môi trường: Windows, OpenJDK 21 (target Java 17), PostgreSQL 16.16 cục bộ riêng.

| Nhóm | Tests | Failures / Errors / Skipped |
|---|---:|---|
| User V1 | 64 | 0 / 0 / 0 |
| Server + transport + Phase 1 | 62 | 0 / 0 / 0 |
| Admin V1 | 40 | 0 / 0 / 0 |
| Tổng | **166** | **0 / 0 / 0** |

Trong server có **35 test Phase 1** dùng database thật; 27 test nền TLS/transport/Phase 0.
Chạy bằng `script/test-phase1.ps1 -All -Offline`; script bật env DB kiểm thử để test không bị skip.
Database chỉ được reset khi đúng tên `chatme_phase1_test`; DB ứng dụng được giữ riêng.
[Tổng hợp Surefire](evidence/phase1/16-full-suite.txt).

## Những luồng đã kiểm tra

- Đăng ký BCrypt, validation, duplicate không phân biệt hoa thường, đăng ký đồng thời.
- Đăng nhập đúng/sai/khóa; actor và role lấy từ DB; nhiều phiên; logout/disconnect đặt offline đúng.
- Hồ sơ/username/mật khẩu ghi DB; không đổi tài khoản khác; password/hash không xuất hiện trong response.
- login_history và app_open_events cùng giao dịch; trigger giả lỗi xác nhận rollback và không tạo phiên.
- Bạn bè, tìm username/email, block hai chiều, lời mời theo quyền sở hữu; gửi ngược chiều đồng thời.
- Hủy bạn/block/unblock; rollback khi insert block lỗi; accept đồng thời với block không để lại friendship.
- Heartbeat với timeout rút ngắn trong test: giữ phiên idle, hết hạn dọn offline; báo mất kết nối một lần trên EDT.
- Frame dở/quá dài/JSON lỗi/TLS lỗi/plaintext không dừng client tốt hay server.
- 20 đăng nhập đồng thời với pool DB 10 connection: đủ 20 phiên và 20 cặp audit, cleanup thành công.
- 100 user tên dài có ký tự bị JSON escape: tải đủ 45 bạn, 21 block, 22 lời mời nhận, 21 gửi;
  search giới hạn tổng 50; phân trang giữ từng frame dưới 8192 ký tự.
- BUS client và Swing thật: login, lưu hồ sơ, tìm người/gửi lời mời, peer chấp nhận, cập nhật bạn và logout;
  EDT vẫn phản hồi. [Ảnh hồ sơ](evidence/phase1/13-profile.png), [ảnh bạn bè](evidence/phase1/13-friends.png).

## JAR và SQL

`mvnw.cmd -B -o package -DskipTests` build đủ common/user/server/admin.
Server standalone khởi động Hibernate/Hikari và PostgreSQL bằng config ngoài JAR; client standalone
chạy LOGIN → WHOAMI → LOGOUT qua TLS. `java -jar user-1.0.0-standalone.jar` mở màn hình đăng nhập
ChatMe và đóng bình thường. Server JAR không chứa test dependency user; user JAR không chứa PostgreSQL driver.

SQL 01/02/03/04/05/06/90 chạy trên database mới: 26 users, 1 ADMIN, 26 BCrypt hashes.
Database tạm đó được dọn sau kiểm tra. Cluster local đã stop/start thành công, giữ dữ liệu.
[Bằng chứng đóng gói/SQL](evidence/phase1/14-packaged.txt).

## Phạm vi bàn giao

U03 SMTP và push trạng thái online/offline thuộc Phase 2. Chat/nhóm, Admin/LLM/thống kê thuộc
Trang/Thành; bộ test hai client ở đây xác nhận tài khoản/social. Tài liệu này không xác nhận
chat realtime hoặc toàn bộ Phase 1 của cả nhóm đã hoàn tất.

AI log tách theo đầu việc ở phần TV1. Mỗi đầu việc có commit riêng theo `[Vy] type(module): ...`.
Config thật, mật khẩu, keystore và runtime PostgreSQL không được đưa vào Git.
