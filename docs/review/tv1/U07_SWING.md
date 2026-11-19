# U07 Tìm bạn mới V1

U07 tìm theo username (khớp một phần, không phân biệt hoa thường) hoặc email chính xác. Giao diện có kiểm tra ô trống và định dạng email, trạng thái đang tìm, không có kết quả, lỗi tải, kết quả không còn khả dụng, quan hệ đã gửi/đã nhận lời mời, đã là bạn bè, menu thao tác và xác nhận hủy/từ chối. GUI gọi BUS, BUS gọi DAO; dữ liệu dùng `MockDatabase` của V1.

Mở ứng dụng bình thường rồi chọn **Tìm bạn mới**. Để xem một trạng thái riêng, chạy `UserApp` với đối số `--search-state=U07-01` (đổi mã từ 01 đến 14). Preview không sửa dữ liệu mock. Ví dụ PowerShell tại gốc repo:

```powershell
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac).Source)
.\mvnw.cmd -pl user -am package
java -cp "common\target\classes;user\target\classes;$env:USERPROFILE\.m2\repository\com\formdev\flatlaf\3.5.2\flatlaf-3.5.2.jar" vn.chat.user.app.UserApp --search-state=U07-01
```

Đã lưu 14 ảnh `docs/screenshots/U07-01.png` đến `U07-14.png`, chụp từ `MainFrame` thật ở vùng làm việc hiện tại (1024×648), cửa sổ thường không maximize. Ảnh tham chiếu cao 720 px; cửa sổ tự giảm chiều cao để vừa màn hình.

Kiểm tra: `mvnw -o -B test` đạt 80/80 JUnit (61 User, 19 Admin); `U07Verification` đạt 51/51 ở mức 100% và 150% gồm 14 trạng thái, cửa sổ thường/sidebar, preview không sửa seed, và thao tác gửi/hủy/từ chối/hủy bạn từ giao diện. Hồi quy U06 đạt 76/76, U05 đạt 111/111 sau thay đổi logo và điều hướng. Log ở `evidence/u07-swing-checks-2026-11-19.txt`, `evidence/u07-scale150-checks-2026-11-19.txt` và `evidence/u05-after-u07-2026-11-19.txt`.
