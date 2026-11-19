# U06 Lời mời kết bạn V1

U06 có hai tab lời mời đã nhận/đã gửi. Tìm theo tên không phân biệt dấu; badge và sidebar cập nhật khi nhận, từ chối hoặc hủy. Danh sách dài cuộn bên trong; trạng thái rỗng, không có kết quả, đang tải, lỗi tải, dữ liệu cũ khi mất kết nối và kết nối lại đều có giao diện riêng. Từ chối và hủy cần xác nhận; chấp nhận cập nhật ngay. GUI gọi BUS, BUS gọi DAO; dữ liệu dùng `MockDatabase` của V1.

Mở ứng dụng bình thường rồi chọn **Lời mời kết bạn**. Để xem một ảnh riêng, chạy `UserApp` với đối số `--request-state=U06-01` (đổi mã tới các mã ảnh trong `docs/screenshots/U06-*.png`). Preview không sửa dữ liệu mock. Ví dụ PowerShell tại gốc repo:

```powershell
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac).Source)
.\mvnw.cmd -pl user -am package
java -cp "common\target\classes;user\target\classes;$env:USERPROFILE\.m2\repository\com\formdev\flatlaf\3.5.2\flatlaf-3.5.2.jar" vn.chat.user.app.UserApp --request-state=U06-01
```

Đã lưu 23 ảnh theo các mã được cung cấp: 01–12, 14, 16, 18, 20, 22, 24–27, 29–30. Ảnh được chụp từ `MainFrame` thật ở vùng làm việc màn hình hiện tại (1024×648), cửa sổ không maximize; cửa sổ tham chiếu cao 720 px. Bố cục giữ tọa độ ngang 1024 px và tự giảm chiều cao để vừa màn hình.

Kiểm tra: `mvnw -o -B test` đạt 75/75 JUnit (56 User, 19 Admin); `U06Verification` đạt 76/76 ở mức 100% và 150% gồm mở 23 trạng thái, kiểm tra cửa sổ thường/sidebar, preview không thay seed, thao tác chấp nhận/từ chối/hủy từ giao diện. Hồi quy U05 đạt 111/111 sau khi driver chờ nút xuất hiện lúc tải lại dữ liệu. Log ở `evidence/u06-swing-checks-2026-11-19.txt`, `evidence/u06-scale150-checks-2026-11-19.txt` và `evidence/u05-after-u06-run/verification.txt`.
