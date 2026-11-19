# Tích hợp U08 cho TV2

U08 thuộc TV1 theo `docs/PHAN_CONG_CONG_VIEC.md`. Để xem bảy trạng thái mà không sửa seed, `MainFrame` có thêm constructor nhận `U08State`, còn `UserApp` nhận `--u08-state=U08-xx`. Đây là hai file khung do TV2 phụ trách, nên ghi chú này dành cho TV2 khi ghép code; chưa có xác nhận TV2 đã đọc.

Giao diện thực nằm trong `FriendListPanel` và `ConfirmUnfriendBlockDialog`; dữ liệu đi qua `FriendBUS`/`FriendDAO` thuộc TV1. Cửa sổ dùng `ChatMeWindowChrome.fitToWorkArea`, giữ chế độ thường. Không thay common, model, enum, SQL hay seed.
