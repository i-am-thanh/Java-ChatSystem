# Giao diện quên mật khẩu U03 bằng Swing

Ngày thực hiện: 18/11/2026. Phụ trách: TV1 (Vy). Phạm vi: V1 dùng dữ liệu và hộp thư mô phỏng, theo 7 ảnh ChatMe.

## Chạy ứng dụng

Mở PowerShell ở thư mục gốc project:

```powershell
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac).Source)
.\mvnw.cmd install
.\mvnw.cmd -pl user exec:java
```

Chọn **Quên mật khẩu?** trên U01. Nhập email mẫu `nguyenvana@gmail.com` hoặc email tài khoản vừa đăng ký trong cùng phiên chạy. Bấm **Tiếp tục** → kiểm tra email và mở xác nhận → **Xác nhận và gửi email** → đang gửi → thành công. **Hủy** quay lại form, giữ email và mật khẩu cũ.

`install` cập nhật module trước khi chạy `exec:java`, tránh dùng JAR `common` cũ.

## Mở trực tiếp từng trạng thái

```powershell
.\mvnw.cmd -pl user exec:java "-Dexec.args=--forgot-state=U03-01"
```

| Mã | Trạng thái | Ảnh chụp Swing |
|---|---|---|
| U03-01 | Form email trống | [Quên mật khẩu](../../screenshots/U03-01-quen-mat-khau.png) |
| U03-02 | Email sai định dạng hoặc bỏ trống | [Email không hợp lệ](../../screenshots/U03-02-email-khong-hop-le.png) |
| U03-03 | Không tìm thấy email | [Không tìm thấy](../../screenshots/U03-03-khong-tim-thay-email.png) |
| U03-04 | Xác nhận trước khi cấp lại | [Xác nhận](../../screenshots/U03-04-xac-nhan-cap-lai.png) |
| U03-05 | Đang gửi, khóa thao tác gửi lại | [Đang gửi](../../screenshots/U03-05-dang-gui.png) |
| U03-06 | Gửi thành công, quay về đăng nhập | [Đã gửi](../../screenshots/U03-06-da-gui-email.png) |
| U03-07 | Gửi thất bại, giữ email và cho thử lại | [Gửi lỗi](../../screenshots/U03-07-gui-email-that-bai.png) |

Preview chỉ hiển thị trạng thái, không đổi mật khẩu và không tạo thư. U03-05 mở bằng tham số sẽ giữ trạng thái đang gửi. Email `an.nguyen@gmail.com` trong preview giữ đúng ảnh thiết kế; email seed thật để thử luồng là `nguyenvana@gmail.com`.

## Phạm vi V1 và cách lấy mật khẩu mô phỏng

Theo `PHAN_CONG_CONG_VIEC.md`, gửi email thật thuộc V2. V1 sử dụng `PasswordMailDAO` làm hộp thư trong bộ nhớ: không cấu hình SMTP, không gửi thư tới Gmail thật. Mật khẩu mới được sinh ngẫu nhiên 12 ký tự, có hoa/thường/số/ký tự đặc biệt, thay cho chuỗi cố định `Reset@123` trước đây.

Để thử đăng nhập với mật khẩu mới bằng tay, chạy app trong debugger IDE và đánh giá biểu thức sau trong **cùng JVM của app**, sau khi U03 báo thành công:

```java
new vn.chat.user.dao.PasswordMailDAO()
    .findLastDelivery("nguyenvana@gmail.com")
    .orElseThrow()
    .password()
```

Nhập kết quả đó cùng username `nguyenvana` trên U01. Mật khẩu cũ `Pass@123` không còn dùng được trong phiên này. Kiểm tra tự động cũng đọc hộp thư mock và xác thực lại bằng mật khẩu mới, không in mật khẩu ra log. Khởi động lại app sẽ nạp lại seed V1; dữ liệu tự tạo và hộp thư mock không được lưu ra đĩa.

U03-07 có thể xem qua preview. Driver kiểm tra còn tiêm `PasswordMailDAO` trả về thất bại để chạy thật nhánh lỗi và thử lại thành công; không dùng email đặc biệt hay cờ lỗi toàn cục trong luồng người dùng.

## Tổ chức và hành vi

- GUI `ForgotPasswordDialog` → `PasswordResetBUS` → `AccountDAO`/`PasswordMailDAO` → dữ liệu mock. BUS không phụ thuộc Swing; GUI không truy cập DAO.
- Dùng chung ảnh chibi, palette, icon, layout trong `AuthUi`; U02/U03 dùng `AuthDialog` cho thanh tiêu đề và kéo/đổi kích thước. Không sửa `common`, model/enum chung, navigation, SQL, parent POM hoặc theme chung.
- `Tiếp tục` chỉ tra cứu email, chưa gửi thư hay đổi mật khẩu. Xác nhận hiển thị địa chỉ lưu trên tài khoản. Hủy không tạo thư và không đổi mật khẩu.
- Sau xác nhận, Swing Timer minh họa 650 ms rồi SwingWorker thực hiện BUS để giao diện vẫn phản hồi. Khóa gửi lại và chỉnh email trong lúc gửi. Đóng trong thời gian Timer chờ sẽ hủy lần gửi chưa bắt đầu.
- Chỉ cập nhật mật khẩu sau khi mock mail báo thành công. Gửi thất bại hoặc phát sinh lỗi từ mock mail giữ mật khẩu đang hoạt động. Lần gửi lại dùng email đã xác nhận; nếu người dùng sửa email thì phải kiểm tra và xác nhận địa chỉ mới.
- Các lần cấp lại V1 được thực hiện trong cùng khóa mock để mật khẩu lưu và thư gửi cuối cùng nhất quán. Cơ chế này chỉ dành cho mail mock trong bộ nhớ; chưa triển khai giao dịch DB hay SMTP của V2.
- Trạng thái tài khoản khóa vẫn giữ nguyên sau cấp lại; không tự mở khóa tài khoản.
- Email bỏ khoảng trắng đầu/cuối, so sánh không phân biệt hoa/thường như U02; dùng cùng kiểm tra định dạng và giới hạn 100 ký tự. Không bổ sung xử lý bỏ dấu chấm Gmail.
- Có mặc định nút Enter theo từng bước, thông tin accessibility và cuộn dọc khi cửa sổ thấp. Mật khẩu mới không hiển thị trên U03, theo ảnh thiết kế.
- Giữ chữ ký `AccountBUS.forgotPassword(String)` cho lời gọi cũ, chuyển thực hiện sang luồng mật khẩu ngẫu nhiên/mail mock. Báo cáo kiểm tra cũ vẫn giữ nguyên để thể hiện lịch sử.

## Kiểm tra

```powershell
.\docs\review\tv1\tools\run-u03-checks.ps1
```

Cần desktop có giao diện và JDK trong PATH. Script build project, biên dịch driver, chụp ảnh và ghi `verification.txt` trong `%TEMP%\ChatMe-U03-checks`. Có thể truyền `-OutputDirectory <đường-dẫn>`; dùng `-SkipBuild` khi đã build code hiện tại.

Kết quả ngày 18/11/2026:

- Build toàn bộ reactor thành công; **24/24 JUnit test** qua, gồm 9 test cấp lại mật khẩu mới và 15 test có sẵn.
- **42/42 kiểm tra Swing U03** qua: 7 preview không gửi/đổi mật khẩu; email trống/sai/không tồn tại; tiếp tục và hủy không đổi mật khẩu; xác nhận đúng địa chỉ; đang gửi và chặn gửi lại; thành công đăng nhập được bằng mật khẩu mới; gửi lỗi giữ mật khẩu cũ; thử lại thành công; đóng trước khi gửi; cửa sổ thấp có cuộn.
- Hồi quy **54/54 kiểm tra U02**, **34/34 kiểm tra U01** qua sau khi dùng chung khung dialog và kiểm tra email.
- Driver User TV1 mở U03 từ U01, đóng về đăng nhập và kiểm tra điều hướng MainFrame thành công, không có kỳ vọng thất bại: [log tích hợp](evidence/user-ui-after-u03-2026-11-18.txt).
- Đã xem đủ 7 ảnh chụp ở 1024×720; các nhãn hiển thị không bị cắt.

Log: [U03](evidence/u03-swing-checks-2026-11-18.txt), [U02](evidence/u02-regression-after-u03-2026-11-18.txt), [U01](evidence/u01-regression-after-u03-2026-11-18.txt).
