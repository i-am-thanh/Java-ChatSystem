# U08 — hủy kết bạn và chặn người dùng

Bảy trạng thái trong `evidence/u08-swing/U08-01.png` đến `U08-07.png` được chụp từ `MainFrame` Swing ở cửa sổ thường. Chạy từng ảnh bằng `UserApp --u08-state=U08-01` đến `U08-07`; preview không thay dữ liệu mock. Ở giao diện thực, mở **Bạn bè**, chọn dấu ba chấm của một người rồi chọn **Hủy kết bạn** hoặc **Chặn người dùng**.

Hộp xác nhận hiển thị người được chọn và tác động của thao tác. **Quay lại**, nút đóng và Esc hủy mà không ghi dữ liệu. Xác nhận gọi `FriendBUS.changeRelationship` trên luồng nền; thành công cập nhật số lượng, hàng người dùng và thông báo. Lỗi ghi giữ nguyên hộp thoại, hiện **Thử lại**. Nếu quan hệ đã bị chặn trong dữ liệu mới nhất, trang chuyển sang **Đã chặn** và báo người đó đã có trong danh sách. Chặn đồng thời hủy kết bạn và xóa lời mời còn chờ.

Chạy kiểm tra bằng PowerShell ở thư mục gốc:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File docs/review/tv1/tools/run-u08-checks.ps1 -OutputDirectory docs/review/tv1/evidence/u08-swing
```

Driver kiểm tra bảy trạng thái, cửa sổ vừa màn hình, không phóng to, một sidebar và preview không sửa mock. Kiểm tra nghiệp vụ bổ sung trong `FriendListTest`; hồi quy U05 dùng `run-u05-checks.ps1`.
