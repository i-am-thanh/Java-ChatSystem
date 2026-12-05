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

Gmail cần tài khoản có 2-Step Verification và App Password nếu dùng kiểu xác thực này;
tùy chính sách tài khoản, tùy chọn App Password có thể không xuất hiện.
[Hướng dẫn Google](https://support.google.com/mail/answer/185833?hl=en),
[Gmail SMTP](https://developers.google.com/workspace/gmail/imap/imap-smtp).
Các thuộc tính TLS/timeout theo [Angus Mail SMTP](https://eclipse-ee4j.github.io/angus-mail/docs/api/org.eclipse.angus.mail/org/eclipse/angus/mail/smtp/package-summary.html).

Kiểm thử tự động dùng SMTP fixture STARTTLS cục bộ cùng Jakarta Mail thật. Chưa có cấu hình
tài khoản Gmail và người nhận thử nên chưa gửi thư tới nhà cung cấp bên ngoài.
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
