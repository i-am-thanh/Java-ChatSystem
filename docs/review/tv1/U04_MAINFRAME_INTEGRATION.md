# Thông báo thay đổi khung chung cho TV2

Ngày: 18/11/2026. Người dùng yêu cầu sửa phần header xanh và tab kỹ thuật vì không thuộc thiết kế U04.

Phạm vi sửa trong `user/navigation/MainFrame.java`: thay khung skeleton bằng thanh tiêu đề ChatMe 44 px; dùng CardLayout để chuyển các module trong một JFrame. Khi vào U04, ẩn điều hướng module để ProfilePanel chiếm toàn bộ phần dưới thanh tiêu đề. Các màn skeleton khác vẫn có lối vào trò chuyện, bạn bè, lời mời, tìm kiếm và hồ sơ.

Giữ contract LoginFrame → Navigator → MainFrame, các constructor panel và luồng đăng xuất hiện có. Không mở thêm cửa sổ hồ sơ, không sửa BUS/DAO/model/common/SQL. MainFrame cung cấp `showScreen(Screen)` để chọn màn, thay cho truy cập JTabbedPane của bản skeleton; các driver kiểm tra đã chuyển sang API này. `ChatMeWindowChrome.install(JFrame)` trong account dựng thanh tiêu đề, các nút thu nhỏ/phóng to/đóng, kéo và đổi kích thước.

Thông báo kỹ thuật được ghi trước khi sửa file navigation theo quy tắc phối hợp. Đây là bản ghi trong repo để TV2 đối chiếu, chưa có xác nhận TV2 đã đọc hoặc duyệt.

Khi chuẩn bị push main, remote đã có thêm 11 commit của TV2/TV3. Bản ghép giữ CardLayout, sidebar icon và các màn U09–U12 mới của TV2; chỉ ẩn sidebar 80 px đó khi vào PROFILE để không xuất hiện thêm bên cạnh sidebar riêng U04. Dùng thanh tiêu đề ChatMe 44 px và cơ chế kéo/đổi kích thước chung của phần tài khoản. Các nút sidebar vẫn gọi đường chuyển trang của TV2; API `showScreen(Screen)` được giữ để tích hợp/kiểm tra.

Kết quả: build thành công, 36/36 JUnit, U04 92/92, tích hợp 150% 25/25, hồi quy U01 34/34 và driver User không có kỳ vọng thất bại. Ảnh và log: [U04_SWING.md](U04_SWING.md).

Sau ghép remote main đến `3de7f87`: build thành công 57/57 JUnit; U04 92/92, 150% 25/25, U01 34/34 và driver User qua. Kết quả mới và ảnh tích hợp ở mục cuối của [U04_SWING.md](U04_SWING.md).
