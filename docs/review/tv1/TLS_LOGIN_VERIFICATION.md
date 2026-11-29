# Kiểm tra TLS, LOGIN và SessionManager

Ngày: 29/11/2026 (UTC+7). Phạm vi: nền server TV1, client mẫu và role hệ thống.

Đã build sạch bằng Maven Wrapper 3.9.16 trên Windows/JDK 21, source/target Java 17:

```powershell
.\mvnw.cmd -o -B clean install
```

Kết quả: **BUILD SUCCESS, 111/111 JUnit qua**, không lỗi, không bỏ qua:

| Module | Số test | Kết quả |
|---|---:|---|
| common | 0 | Biên dịch và đóng gói thành công |
| server | 12 | Tất cả qua |
| user | 64 | Tất cả qua |
| admin | 35 | Tất cả qua |

Bằng chứng build: [tls-build-2026-11-29.txt](evidence/tls-build-2026-11-29.txt).
Chi tiết test TLS: [tls-tests-2026-11-29.txt](evidence/tls-tests-2026-11-29.txt).

Các kiểm tra TLS dùng socket thật trên cổng ephemeral, chứng chỉ sinh bằng keytool trong thư mục tạm:

- LOGIN/WHOAMI/LOGOUT; tài khoản đúng/sai/không tồn tại/LOCKED; dữ liệu thiếu; lệnh lạ.
- Chặn LOGIN lặp trên phiên đã xác thực, không ghi đè phiên cũ.
- WHOAMI chỉ đọc phiên gắn với kết nối đó; hai kết nối cùng tài khoản có ID phiên khác nhau.
- Disconnect xóa đúng một phiên; shutdown xóa cả các phiên có client đang kết nối.
- Role lấy từ dữ liệu tài khoản, kể cả khi đổi username; trường role/userId giả trong request không có tác dụng.
- Không trả password/hash trong phản hồi; JSON hỏng nhận lỗi; khung quá dài chỉ đóng client gây lỗi.
- Từ chối chứng chỉ không tin cậy, hostname sai và LOGIN qua TCP không mã hóa; server tiếp tục phục vụ client hợp lệ.
- **20 client TLS đồng thời** đăng nhập, giữ 20 phiên riêng, rồi disconnect và dọn hết phiên.

Đã chạy thêm server và client mẫu ở **hai JVM riêng**, dùng chính `.tls/server.p12` và
`.tls/client-truststore.p12` vừa tạo tại project. Cổng thử nghiệm 18443:

| Client | Địa chỉ | Kết quả |
|---|---|---|
| nguyenvana | localhost | TLSv1.3, LOGIN OK, role USER, WHOAMI OK, LOGOUT OK |
| admin | localhost | TLSv1.3, LOGIN OK, role ADMIN, WHOAMI OK, LOGOUT OK |
| admin | 127.0.0.1 | TLSv1.3, xác minh SAN IP thành công, LOGIN/WHOAMI/LOGOUT OK |

Bằng chứng: [server](evidence/tls-server-2026-11-29.txt),
[client](evidence/tls-client-2026-11-29.txt). Tiến trình thử đã được dừng sau kiểm tra.
Private key và truststore nằm trong `.tls/`, đã xác nhận Git bỏ qua chúng.

SQL được đối chiếu tĩnh: role có NOT NULL, mặc định USER, CHECK USER/ADMIN;
26 dòng seed có role tường minh (1 ADMIN + 25 USER). Có migration `04_users_role.sql` cho DB cũ.
**Chưa thực thi SQL/migration trên PostgreSQL thật** vì lượt này không kết nối database.
Server đang xác thực mock; chưa kiểm tra BCrypt, JDBC hay đăng nhập GUI qua mạng.

Trong quá trình kiểm tra đã chỉnh smoke test `AdminBusTest.testLockUser` để chọn người dùng
thường theo username, kiểm tra trạng thái LOCKED và reset mock trước mỗi test, tránh phụ thuộc
thứ tự. Khi ghép `origin/main`, giữ thay đổi nghiệp vụ khóa tài khoản của nhóm tại `76e13d7`;
không bổ sung ràng buộc khóa admin vào DAO hoặc test.

Lần chạy sandbox đầu bị chặn socket localhost; kết quả trên được kiểm tra lại ngoài sandbox.
Đã gặp class do IDE biên dịch từ dependency cũ khi thêm module; build sạch và `install` cập nhật
artifact common cục bộ đã giải quyết. Khi mở project trong IDE khác, cần reload Maven project;
nếu gặp `Unresolved compilation problems`, chạy lại `mvnw.cmd clean install`.

Không sửa giao diện Swing và không chạy lại bộ chụp ảnh U01–U08 trong lượt này.
Ghi chú tích hợp và hướng dẫn hai terminal: [TLS_LOGIN.md](../../TLS_LOGIN.md).

## Kiểm tra sau khi ghép origin/main trước khi push

Đã ghép sáu commit mới của nhóm, nền `origin/main` là `4199c2e`.
Chạy lại `mvnw.cmd -o -B clean test`: **BUILD SUCCESS, 116/116 test qua**
(server 12, user 64, admin 40; không lỗi, không bỏ qua).
Giữ các thay đổi giao diện, nghiệp vụ và tài liệu V2 từ upstream.
Bằng chứng: [tls-integration-2026-11-29.txt](evidence/tls-integration-2026-11-29.txt).
