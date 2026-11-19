# Tích hợp U06 cho TV2

19/11/2026: U06 thuộc TV1 theo `docs/PHAN_CONG_CONG_VIEC.md`. Để hiển thị đúng bộ ảnh tham chiếu, `MainFrame` ẩn sidebar icon chung ở trang REQUESTS, dùng sidebar riêng 272 px của `FriendRequestPanel`; constructor preview nhận `RequestState` và mở thẳng REQUESTS. Những trang khác giữ cách điều hướng hiện có. `UserApp` nhận `--request-state=U06-xx` để xem ảnh trạng thái, không ghi seed.

Đây là ghi chú ghép code trong repo để TV2 xem khi tích hợp; chưa có xác nhận TV2 đã đọc. Giao diện U06 chỉ gọi `FriendBUS`; BUS truy cập `FriendDAO` và dữ liệu mock V1, không sửa common, enum, SQL hoặc seed. Cửa sổ giữ chế độ thường và giới hạn theo vùng làm việc của màn hình.

Đã kiểm tra toàn bộ reactor 75/75 JUnit (56 User, 19 Admin), trong đó 6 ca U06 BUS/DAO; driver Swing 76/76 ở mức 100% và 150% gồm 23 ảnh, kích thước cửa sổ, sidebar và thao tác thật. Chi tiết trong [U06_SWING.md](U06_SWING.md).
