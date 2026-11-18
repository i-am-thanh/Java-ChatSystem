# Giao diện đăng nhập U01 bằng Swing

Ngày thực hiện: 18/11/2026. Phụ trách: TV1 (Vy). Phạm vi: giao diện V1 theo sáu ảnh tham chiếu ChatMe.

## Chạy ứng dụng

Mở PowerShell tại thư mục gốc project. Khi terminal đang trỏ tới JAVA_HOME không tồn tại, lấy JDK từ lệnh javac đang dùng:

```powershell
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac).Source)
.\mvnw.cmd install
.\mvnw.cmd -pl user exec:java
```

`install` cập nhật các module vào kho Maven cục bộ. Cần chạy lại khi thay đổi code trước khi mở app bằng `exec:java`, đặc biệt để tránh dùng JAR `common` cũ.

Màn hình mặc định để trống hai ô. Với mock V1, nhập `nguyenvana` / `Pass@123` để chuyển tới `MainFrame` qua `Navigator`. Nhập sai thông tin để xem U01-03; dùng `nguyenlocked` / `Pass@123` để xem U01-04. Nút Quên mật khẩu và Đăng ký mở các dialog U03/U02 hiện có của project.

## Mở trực tiếp từng trạng thái V1

```powershell
.\mvnw.cmd -pl user exec:java "-Dexec.args=--login-state=U01-06"
```

Thay mã sau `--login-state=` theo bảng:

| Mã | Trạng thái | Ảnh chụp app |
|---|---|---|
| U01-01 | Mặc định, ô nhập trống | [Đăng nhập](../../screenshots/U01-01-dang-nhap.png) |
| U01-02 | Thiếu thông tin, cảnh báo và viền lỗi từng ô | [Thiếu thông tin](../../screenshots/U01-02-thieu-thong-tin.png) |
| U01-03 | Sai tên đăng nhập hoặc mật khẩu | [Sai thông tin](../../screenshots/U01-03-sai-thong-tin.png) |
| U01-04 | Tài khoản bị khóa | [Tài khoản bị khóa](../../screenshots/U01-04-tai-khoan-bi-khoa.png) |
| U01-05 | Đang đăng nhập, biểu tượng quay, khóa thao tác gửi lại | [Đang đăng nhập](../../screenshots/U01-05-dang-dang-nhap.png) |
| U01-06 | Lỗi kết nối, cho phép thử lại | [Lỗi kết nối](../../screenshots/U01-06-loi-ket-noi.png) |

Tham số chỉ chọn trạng thái giao diện để demo/chụp ảnh, không thay đổi dữ liệu tài khoản. U01-05 mở trực tiếp sẽ giữ trạng thái đang tải cho đến khi đóng cửa sổ. Trong luồng bấm đăng nhập thông thường, độ trễ minh họa là 650 ms bằng Swing Timer, sau đó xác thực mock trong SwingWorker. U01-06 có thể mở bằng tham số vì V1 chưa có server hoặc kết nối mạng thật.

## Cấu trúc và quy ước

- `user/gui/account/LoginFrame`: bố cục, hiển thị trạng thái và tương tác Swing; dùng GridBagLayout, BoxLayout, BorderLayout và FlowLayout.
- `LoginState`: sáu trạng thái U01, không đặt trong enum nghiệp vụ dùng chung.
- `LoginIcon`, `LoginResizeOverlay`: icon nét vẽ và kéo cạnh cửa sổ theo thanh tiêu đề thiết kế.
- `AccountBUS.authenticate`: trả kết quả xác thực mock và chặn tài khoản LOCKED; BUS không import Swing. `login` giữ chữ ký cũ và chỉ trả user khi xác thực thành công.
- `AccountDAO`: vẫn truy xuất `MockDatabase` theo contract hiện có. Chưa có JDBC, email, TLS hay phiên server trong thay đổi này.
- Giữ các module Maven và package `gui → bus → dao`; không đổi model, SQL, theme dùng chung hoặc màn hình của thành viên khác.
- Dùng `AppFont` của nhóm. Màu cam đào, nút, viền và cảnh báo giới hạn trong U01.
- Ảnh chibi gốc của bộ thiết kế được đóng gói tại `user/src/main/resources/vn/chat/user/images/chatme-chibi.png`, nạp bằng classpath để chạy trên máy khác. Các icon UI được vẽ bằng Java2D, không dùng ký tự emoji phụ thuộc font.
- Cửa sổ mặc định 1024 × 720, tối thiểu 860 × 480. Khi cửa sổ thấp, form cuộn dọc; ô nhập và nút giữ chiều cao. Có kéo thanh tiêu đề, kéo cạnh, thu nhỏ, phóng to/khôi phục và đóng.
- Có Enter để đăng nhập, nhãn truy cập cho ô nhập/nút icon, hiện/ẩn mật khẩu. Khi đóng cửa sổ, timer và tác vụ chờ được hủy.

## Kiểm tra

Đã build toàn bộ reactor bằng Maven Wrapper với JDK 21, source/target 17: thành công; 4 test User và 2 test Admin đều qua. Hai test User mới kiểm tra tài khoản bị khóa và kết quả đăng nhập không hợp lệ.

Driver Swing kiểm tra 34 điều kiện: mở đủ sáu trạng thái, chiều cao ô nhập, nhãn không bị cắt ở kích thước thiết kế, dữ liệu mặc định, nút Enter, thiếu một/hai trường, đang tải, ngăn bấm lặp, sai thông tin, tài khoản khóa, hiện/ẩn mật khẩu, cuộn cửa sổ thấp, điều hướng thành công và hủy đăng nhập khi đóng. Đã xem đủ sáu ảnh chụp app. Kiểm tra bổ sung xác nhận kéo cạnh tăng kích thước và giữ kích thước tối thiểu; đóng cửa sổ giải phóng giao diện. Driver TV1 cũ cũng chạy lại thành công ở chế độ User sau khi cập nhật cách chờ đăng nhập bất đồng bộ.

Chạy lại kiểm tra U01 và xuất ảnh vào thư mục tạm:

```powershell
.\docs\review\tv1\tools\run-u01-checks.ps1
```

Có thể truyền `-SkipBuild` nếu đã build bản mới nhất, `-Repository` nếu dùng kho Maven khác hoặc `-OutputDirectory` để chọn nơi lưu ảnh/log. Bộ kiểm tra này mở và đóng các cửa sổ Swing; không tự cập nhật ảnh báo cáo đã lưu trong `docs/screenshots`.

Chưa kiểm tra trên JDK 17 thực tế, máy Windows 10 hoặc server thật. Các bằng chứng ngày 12/11 trong báo cáo kiểm tra nền được giữ nguyên để thể hiện đúng lịch sử.
