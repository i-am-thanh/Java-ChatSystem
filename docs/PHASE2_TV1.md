# Phase 2 — phần việc của Vy

Mốc bắt đầu: main `20700fd`, sau khi hoàn tác phần Phase 2 của Thành.
Phạm vi: U03 SMTP, U08 hủy bạn/block, presence online/offline U05/U09, rà U01–U07.
U10/A03/E2EE của Trang và U12/rà A05–A09 của Thành giữ nguyên để thành viên phụ trách làm.
Mỗi đầu việc có kiểm thử, một dòng AI log TV1 và commit `[Vy] type(module): ...` riêng.

## Điểm tích hợp cần chủ sở hữu rà soát

Ghi trước khi code: Phase1Application (Thành) chỉ đăng ký handler FORGOT_PASSWORD và callback presence của Vy.
config.example.properties bổ sung hướng dẫn SMTP trong phần U03 đã có; không sửa cấu hình LLM.
Presence dùng EventRouter và USER_STATUS_CHANGED đã có của Trang/Thành; ChatPanel (Trang)
chỉ bổ sung nhận sự kiện trạng thái để refresh dữ liệu U09. Không sửa nghiệp vụ chat/nhóm hoặc U12.
Không thay model/enum chung, POM cha, ServerConnection hoặc các handler/DAO Admin/LLM/spam/thống kê.
Đây là bàn giao kỹ thuật trong repo; không gửi tin nhắn ra ngoài cho các thành viên.

## SMTP Gmail

Người dùng chọn Gmail và sẽ tự cấu hình tài khoản gửi. Server đọc các khóa sẵn có trong
config.properties được Git bỏ qua: mail.smtp.host, mail.smtp.port, mail.smtp.username,
mail.smtp.password, mail.from. Dùng smtp.gmail.com:587 và STARTTLS bắt buộc, kiểm tra hostname/chứng chỉ.
Không ghi mật khẩu SMTP hoặc mật khẩu cấp lại vào log/response/client cache.

Điền trực tiếp trên máy, không gửi mật khẩu trong chat:

```properties
mail.smtp.host=smtp.gmail.com
mail.smtp.port=587
mail.smtp.username=dia-chi-gmail-gui
mail.smtp.password=app-password-cua-tai-khoan-gui
mail.from=dia-chi-gmail-gui
mail.smtp.timeoutMillis=5000
```

Khởi động lại server sau khi sửa cấu hình. Kiểm tra U03 bằng tài khoản thử có email nhận
do người dùng kiểm soát (có thể cập nhật email tại U04 rồi đăng xuất), xác nhận gửi và
xem Inbox/Spam; đăng nhập bằng mật khẩu mới và
đổi mật khẩu tại U04. Nếu gửi lỗi, giao diện báo lỗi và mật khẩu cũ vẫn dùng được
(trừ tình huống commit mất kết nối sau SMTP chấp nhận được nêu dưới đây).

Các giá trị trong Java `.properties` không dùng dấu ngoặc kép/ngoặc đơn bao quanh.
`mail.smtp.username` và `mail.from` là địa chỉ Gmail gửi, ghi trực tiếp sau dấu `=`.
`mail.smtp.password` là App Password 16 ký tự liền nhau, bỏ khoảng trắng phân nhóm khi sao chép;
không đặt dấu nháy bao quanh. Những ký tự này được Java giữ nguyên và có thể khiến Gmail từ chối xác thực.

Nếu nhận `MAIL_UNAVAILABLE`, cần kiểm tra SMTP phía server. Ngày 06/12/2026 đã xác minh một trường hợp
Gmail trả `535 5.7.8 BadCredentials`: username/from có dấu ngoặc và App Password có ngoặc/khoảng trắng.
Sửa định dạng trong cấu hình riêng, giữ nguyên App Password, xác thực Gmail STARTTLS thành công.
Server phải khởi động lại để đọc cấu hình mới; đóng/mở lại client để tạo lại kết nối.
Không bật debug SMTP hoặc ghi credential/mật khẩu cấp lại vào log. Nếu định dạng đúng mà Gmail
vẫn từ chối, kiểm tra đúng tài khoản gửi, App Password còn hiệu lực và chính sách tài khoản.
[Bằng chứng kiểm tra SMTP thực tế](review/tv1/evidence/smtp-2026-12-06/verification.txt).

Gmail cần tài khoản có 2-Step Verification và App Password nếu dùng kiểu xác thực này;
tùy chính sách tài khoản, tùy chọn App Password có thể không xuất hiện.
[Hướng dẫn Google](https://support.google.com/mail/answer/185833?hl=en),
[Gmail SMTP](https://developers.google.com/workspace/gmail/imap/imap-smtp).
Các thuộc tính TLS/timeout theo [Angus Mail SMTP](https://eclipse-ee4j.github.io/angus-mail/docs/api/org.eclipse.angus.mail/org/eclipse/angus/mail/smtp/package-summary.html).

Kiểm thử tự động dùng SMTP fixture STARTTLS cục bộ cùng Jakarta Mail thật. Khi triển khai Phase 2
ban đầu chưa có cấu hình Gmail thật. Ngày 06/12 đã kiểm tra kết nối STARTTLS và đăng nhập Gmail thành công
sau khi sửa định dạng cấu hình; phép kiểm tra chỉ AUTH/QUIT, không gửi thư hoặc đặt lại mật khẩu.
Việc nhận thư khôi phục ở Inbox/Spam cần xác nhận bằng thao tác của người dùng trên giao diện.
SMTP chấp nhận thư không bảo đảm thư đã vào Inbox; phải kiểm tra Spam và có thể yêu cầu cấp lại
nếu DB mất kết nối đúng thời điểm commit sau khi SMTP đã chấp nhận.

## U08 và presence U05/U09

U08 dùng handler/transaction Phase 1 hiện có. FriendBUS giữ đúng phiên tạo màn hình,
kể cả phân trang; BUS cũ không thể ghi bằng lần đăng nhập tiếp theo hoặc rơi về mock.
Test Swing thực hiện hủy/xác nhận hủy bạn, block, unblock, kiểm tra PostgreSQL và event tới peer.

LoginService phát USER_STATUS_CHANGED sau commit online và mở phiên đầu; đóng phiên cuối
commit offline rồi mới phát. Nhiều phiên không phát offline sớm. Người nhận là bạn bè hoặc
thành viên còn tham gia DIRECT, loại chặn hai chiều và tài khoản không ACTIVE, gộp trùng.
Callback dùng EventRouter hiện có; lỗi một người nhận không làm hỏng đăng nhập.
U05 gom sự kiện khi đang tải/xác nhận để đọc lại sau; U09 chỉ thêm tên event vào listener hiện có.
Test GUI tắt cả hai timer polling và xác nhận online/offline tự cập nhật qua event.
Test heartbeat dùng deadline ngắn riêng trong test, cấu hình sản phẩm vẫn 30 giây.
Hai test tích hợp Phase 1 (PostgresDeliveryTest, ServerAppRealtimeTest) chỉ được chỉnh bộ đọc
để phân biệt receipt/response với event presence xen kẽ; vẫn giữ nguyên các assertion nghiệp vụ chat.
ServerAppRealtimeTest thu log qua pipe và đợi thread đọc kết thúc, tránh handle file log bị
Windows giữ khi JUnit dọn thư mục tạm; không thay vòng đời server sản phẩm.

## Rà U01–U07

AccountBUS/ProfileBUS giữ phiên như PasswordResetBUS/FriendBUS; màn cũ không đọc cache
hoặc sửa tài khoản ở lần đăng nhập kế tiếp, và không quay về mock sau khi tắt runtime.
U03 hiển thị thông báo nghiệp vụ tài khoản khóa/quá số lần từ server, có xuống dòng và
accessible name; lỗi kết nối vẫn cho nhập lại. Tra cứu email của tài khoản khóa không kết thúc
phiên kết nối đang dùng màn đăng nhập. Test Phase 1 từng mong U03 chưa hỗ trợ được cập nhật
thành kiểm tra readonly READY, không tự gửi mail.

| Màn | Kiểm tra tự động |
| --- | --- |
| U01 | BCrypt, sai/khóa/đăng nhập lặp, audit, nhiều phiên, lỗi kết nối |
| U02 | Validation, trùng username/email, transaction, không tự đăng nhập, không lưu mock |
| U03 | Xác nhận/hủy, SMTP STARTTLS, lỗi auth/DATA/timeout/TLS/SQL, giới hạn gửi, thu hồi phiên |
| U04 | Đọc/lưu hồ sơ, trùng email/username, đổi mật khẩu, check username không ghi, ID lấy từ phiên |
| U05 | Phân trang, lọc block hai chiều, online/offline qua event khi tắt polling |
| U06 | Tìm username/email, escape wildcard, ẩn người khóa/chặn, phiên cũ không gọi bằng user mới |
| U07 | Nhận/gửi/chấp nhận/từ chối/hủy lời mời, quyền actor, tránh lời mời trùng, event trên EDT |

Chạy test (chỉ reset database riêng chatme_phase1_test):
`./script/test-phase1.ps1 -All -Offline`.
Evidence từng đầu việc ở `docs/review/tv1/evidence/phase2-2026-12-05/`.

## Kết quả kiểm tra cuối ngày 05/12/2026

- Sau build sạch và sửa test giao thức/cleanup Windows, chạy lại toàn bộ reactor: **242 test pass**
  (User 64, Admin 40, Server 138), gồm **105 test tích hợp PostgreSQL**, 0 failure/error/skipped.
- Build 3 JAR standalone; chạy server với Hibernate/PostgreSQL, client mẫu LOGIN → WHOAMI → LOGOUT
  qua TLS, mở/đóng sạch cửa sổ đăng nhập User và Admin. Server JAR không chứa test dependency
  User/Admin; client JAR không chứa PostgreSQL driver. Không thay file release của thành viên khác.
- Thêm 19 test tích hợp Phase 2; Swing U03 được chụp và kiểm tra ảnh, U05/U09 kiểm tra khi tắt polling.
  Kết quả lưu tại `full-suite.txt`, `packaged-smoke.txt`, `event-protocol-regression.txt` cùng thư mục evidence.
- Chưa gửi thử tới Gmail bên ngoài; người dùng tự điền tài khoản gửi và App Password ngoài Git,
  rồi kiểm tra Inbox/Spam bằng địa chỉ nhận do mình kiểm soát. Test SMTP/TLS tự động chạy cục bộ.

Đối chiếu diff với 20700fd: không thay lớp common/protocol, ServerConnection, POM hay nghiệp vụ
Admin/chat/nhóm/LLM/spam/thống kê. Phase1Application chỉ nối U03/presence;
ChatPanel chỉ thêm nhận USER_STATUS_CHANGED theo phân công của Vy.
