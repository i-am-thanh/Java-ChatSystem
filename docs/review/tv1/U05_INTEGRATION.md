# Tích hợp U05 cho TV2

19/11/2026: người dùng yêu cầu 27 trạng thái U05, kích thước thường vừa màn hình, không tự phóng to.

Trước khi sửa navigation: MainFrame sẽ ẩn sidebar icon chung khi chọn FRIENDS (tương tự PROFILE), vì U05 có sidebar 272 px riêng. Giữ nguyên các màn TV2. Bổ sung đường mở chat trực tiếp và tạo nhóm từ U05 bằng API GUI nhỏ trong MainFrame/ChatPanel; nghiệp vụ chat/nhóm vẫn thuộc BUS hiện có của TV2. Cửa sổ ban đầu được giới hạn theo vùng làm việc của màn hình, không đổi UI scale toàn ứng dụng.

Đây là ghi chú ghép code trong repo, chưa có xác nhận TV2 đã đọc. Không thay common, model/enum dùng chung, SQL hoặc seed để khớp số đếm ảnh mẫu.

Đã tích hợp: MainFrame ẩn sidebar chung ở FRIENDS/PROFILE, bổ sung openFriendChat/openFriendGroup và chuyển tới U04 xác nhận đăng xuất. ChatPanel chỉ thêm điểm vào openDirectChat và công khai openGroupCreation; giữ BUS/DAO chat/nhóm. ProfilePanel công khai requestLogout để tái sử dụng hộp xác nhận U04. Cửa sổ thường lấy vùng làm việc từ GraphicsConfiguration và screen insets; giữ UI scale hệ điều hành.

Kiểm tra: build 69/69 JUnit; U05 111/111 ở cả mức 100% và 150%; tích hợp U04 25/25; driver User không có kỳ vọng thất bại. Chi tiết, ảnh và log ở [U05_SWING.md](U05_SWING.md).
