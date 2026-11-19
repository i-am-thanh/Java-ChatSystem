# Tích hợp U07 cho TV2

19/11/2026: U07 thuộc TV1 theo `docs/PHAN_CONG_CONG_VIEC.md`. `MainFrame` ẩn sidebar icon chung khi chọn SEARCH, dùng sidebar riêng 272 px của `UserSearchPanel`; constructor preview nhận `SearchState` và mở thẳng SEARCH. `UserApp` nhận `--search-state=U07-xx` để xem bộ ảnh, không sửa seed. Đây là ghi chú ghép code trong repo để TV2 xem khi tích hợp; chưa có xác nhận TV2 đã đọc.

GUI U07 chỉ gọi `FriendBUS`; BUS truy cập `FriendDAO` và dữ liệu mock V1. Tìm kiếm theo một phần username hoặc email chính xác, bỏ qua tài khoản của chính mình, bị khóa và các quan hệ chặn hai chiều. Hàng kết quả phản ánh bạn bè, lời mời đã gửi/đã nhận; thao tác gửi, nhận, từ chối, hủy, trò chuyện và menu bạn bè dùng BUS/điểm điều hướng hiện có. Không sửa common, model, enum, SQL hoặc seed. Chibi trong sidebar U05–U07 vẫn dùng ảnh 1536×864 của project, đổi cách vẽ trực tiếp bằng nội suy bicubic và crop giữ tỉ lệ để rõ hơn ở 60×56 px; ảnh người dùng cung cấp 1092×533 được so sánh nhưng không thay ảnh gốc.

Đã kiểm tra toàn bộ reactor 80/80 JUnit (61 User, 19 Admin); driver Swing 51/51 ở mức 100% và 150% gồm 14 ảnh, kích thước cửa sổ, sidebar và thao tác thật. Chi tiết trong [U07_SWING.md](U07_SWING.md).
