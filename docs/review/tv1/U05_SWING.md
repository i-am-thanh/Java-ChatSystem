# U05 – Bạn bè (V1 Swing)

Ngày: 19/11/2026. TV1 (Vy). Bộ 27 trạng thái theo ảnh U05 của người dùng; không triển khai bộ ảnh A05 gửi nhầm trước đó.

## Chạy

Từ thư mục gốc project, dùng JDK 17 trở lên:

```powershell
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac).Source)
.\mvnw.cmd install
.\mvnw.cmd -pl user exec:java
```

Đăng nhập `nguyenvana` / `Pass@123`, chọn Bạn bè trên sidebar. MainFrame chỉ chứa một U05; sidebar icon chung được ẩn khi vào U05 vì màn này có sidebar riêng. Các mục Trò chuyện, Lời mời, Tìm bạn mới và tài khoản nối với điều hướng hiện có. Các màn U06/U07 giữ phần triển khai hiện tại.

Cửa sổ mong muốn 1024×720, mở ở chế độ thường. Nếu vùng làm việc nhỏ hơn (ví dụ Windows 150%), giảm kích thước cửa sổ để nằm trong vùng màn hình và tránh taskbar. Không ép UI scale hoặc tự maximize. Nội dung dùng LayoutManager; danh sách dài có cuộn, sidebar có cuộn khi cửa sổ quá thấp. Sidebar thu từ 272 xuống 232 px khi cửa sổ hẹp.

Mở riêng một ảnh mẫu:

```powershell
.\mvnw.cmd -pl user exec:java "-Dexec.args=--friend-state=U05-23"
```

Preview dùng snapshot minh họa riêng, không thay dữ liệu quan hệ mock để khớp tên/số đếm trong ảnh. Luồng đăng nhập thật lấy bạn bè, online, người bị chặn và số lời mời từ tài khoản thực tế; số đếm có thể khác ảnh mẫu. Các thao tác quan hệ trong preview chỉ tác động snapshot của preview.

## Phạm vi và hành vi

- GUI `FriendListPanel` → `FriendBUS` → `FriendDAO` → `MockDatabase`. Snapshot GUI chỉ có ID, tên, username và trạng thái online, không chứa mật khẩu.
- Danh sách bạn bè xử lý cả hai chiều quan hệ, loại trùng ID và người bị chặn ở một trong hai chiều. Danh sách Đã chặn chỉ gồm lượt chặn do chính tài khoản hiện tại tạo.
- Tìm theo họ tên trong tab đang chọn, không phân biệt hoa/thường và dấu tiếng Việt. Số trên tab là tổng của danh sách tương ứng, dòng tóm tắt là số kết quả lọc. Avatar giữ màu theo ID khi lọc hay chuyển tab.
- Online đọc mock trong cùng JVM, tự làm mới mỗi 2,5 giây khi U05 đang hiển thị và không có thao tác/hộp xác nhận. Không có socket hay kiểm tra kết nối mạng thật ở V1.
- Tải bằng SwingWorker, Timer minh họa 350 ms cho thao tác chủ động, không chặn EDT. Tải lỗi lần đầu có nút thử lại; lỗi khi đã có dữ liệu giữ danh sách và chuyển hiện diện thành “Chờ cập nhật”, không coi mất kết nối là offline. Lỗi/đang kết nối lại có preview và được thử bằng BUS giả lập lỗi.
- Bỏ chặn yêu cầu xác nhận, mặc định Enter là Hủy; Escape và nút X hủy. Overlay chặn chuột và giữ Tab bên trong. Làm mới nền không thay trạng thái xác nhận. Khi đang bỏ chặn, khóa gửi lại; lỗi giữ người dùng trong danh sách, thành công cập nhật số đếm và thông báo, xử lý riêng khi không còn ai bị chặn.
- DAO chỉ xóa block đúng chiều người thao tác → người bị chặn. Không thêm friendship, không xóa block chiều ngược hay lịch sử chat. Kiểm tra lại tài khoản/người đích tại BUS; lượt bỏ chặn đã bị xóa trước đó được xử lý idempotent.
- Trò chuyện mở hội thoại trực tiếp qua ChatPanel/ChatBUS hiện có, được BUS TV2 kiểm tra lại điều kiện. Tạo nhóm mở form U11 hiện có; người dùng chọn thành viên và xác nhận trong form, không tự tạo nhóm.
- Menu Hủy kết bạn/Chặn mở xác nhận ngay trên U05. Chặn gỡ quan hệ bạn bè và các lời mời PENDING giữa hai người; giữ lịch sử tin nhắn. Hộp U08 placeholder cũ không được dùng cho luồng này.
- Đóng cửa sổ dừng polling, Timer và hủy worker. Thao tác còn chờ Timer chưa được gọi BUS sẽ không ghi dữ liệu; thao tác đã ghi thành công tại BUS không được coi là rollback chỉ vì đóng cửa sổ.

## Tích hợp nhóm

[Ghi chú ghép TV2](U05_INTEGRATION.md) được tạo trước khi sửa navigation. Giữ nguyên constructor `FriendListPanel(User)`; thêm constructor cho preview và BUS giả lập kiểm tra lỗi. MainFrame bổ sung đường mở chat/nhóm và chuyển tới U04 xác nhận đăng xuất. Không sửa model, enum chung, common, SQL, seed hay phần Admin.

## Kiểm tra

```powershell
.\docs\review\tv1\tools\run-u05-checks.ps1
.\docs\review\tv1\tools\run-u05-checks.ps1 -SkipBuild -UiScale 1.5
```

Script lưu ảnh và log vào `%TEMP%\ChatMe-U05-checks`; dùng `-OutputDirectory` để giữ riêng từng lần chạy. Nếu IDE để lại class lỗi dù Maven báo up-to-date, chạy `mvnw clean package` trước khi dùng `-SkipBuild`.

Build reactor có 69 JUnit test, gồm 12 test U05 mới về quan hệ hai chiều, block chiều ngược, lọc tên, snapshot, quyền thao tác, lỗi ghi, idempotency và lời mời PENDING. Driver Swing duyệt 27 ảnh, kiểm tra cửa sổ thường nằm trong vùng làm việc, không lặp sidebar, lọc/rỗng/cuộn, retry, dữ liệu cũ khi lỗi, xác nhận/khóa gửi lặp/bỏ chặn cuối cùng và ghép chat/nhóm.

Kết quả ngày 19/11/2026: [build 69/69](evidence/u05-build-2026-11-19.txt), [U05 111/111 ở mức 100%](evidence/u05-swing-checks-2026-11-19.txt), [U05 111/111 ở mức 150%](evidence/u05-scale150-checks-2026-11-19.txt), [hồi quy tích hợp U04 25/25](evidence/u04-integration-after-u05-2026-11-19.txt), [driver User không có kỳ vọng thất bại](evidence/user-ui-after-u05-2026-11-19.txt). Đã xem đủ 27 ảnh và đối chiếu [cửa sổ thường ở mức 150%](evidence/U05-window-fit-scale150.png), [cửa sổ nhỏ](evidence/U05-small-window.png), [tài khoản thật](evidence/U05-real-account.png). Cửa sổ nhỏ cuộn danh sách; phần tài khoản vẫn truy cập được.

## 27 ảnh Swing

| Mã | Trạng thái | Ảnh |
|---|---|---|
| U05-01 | Tất cả bạn bè | [Ảnh](../../screenshots/U05-01-tat-ca-ban-be.png) |
| U05-02 | Lọc bạn bè có kết quả | [Ảnh](../../screenshots/U05-02-loc-ban-be-co-ket-qua.png) |
| U05-03 | Lọc bạn bè không có kết quả | [Ảnh](../../screenshots/U05-03-loc-ban-be-khong-co-ket-qua.png) |
| U05-04 | Chưa có bạn bè | [Ảnh](../../screenshots/U05-04-chua-co-ban-be.png) |
| U05-05 | Đang tải bạn bè | [Ảnh](../../screenshots/U05-05-dang-tai-ban-be.png) |
| U05-06 | Lỗi tải bạn bè | [Ảnh](../../screenshots/U05-06-loi-tai-ban-be.png) |
| U05-07 | Bạn bè online | [Ảnh](../../screenshots/U05-07-ban-be-online.png) |
| U05-08 | Lọc online có kết quả | [Ảnh](../../screenshots/U05-08-loc-online-co-ket-qua.png) |
| U05-09 | Lọc online không có kết quả | [Ảnh](../../screenshots/U05-09-loc-online-khong-co-ket-qua.png) |
| U05-10 | Không có ai online | [Ảnh](../../screenshots/U05-10-khong-co-ai-online.png) |
| U05-11 | Đang tải online | [Ảnh](../../screenshots/U05-11-dang-tai-online.png) |
| U05-12 | Lỗi tải online | [Ảnh](../../screenshots/U05-12-loi-tai-online.png) |
| U05-13 | Menu thao tác | [Ảnh](../../screenshots/U05-13-menu-thao-tac-ban-be.png) |
| U05-14 | Mất kết nối có dữ liệu | [Ảnh](../../screenshots/U05-14-mat-ket-noi-co-du-lieu.png) |
| U05-15 | Đang kết nối lại | [Ảnh](../../screenshots/U05-15-dang-ket-noi-lai.png) |
| U05-16 | Danh sách dài cần cuộn | [Ảnh](../../screenshots/U05-16-danh-sach-dai-can-cuon.png) |
| U05-17 | Danh sách đã chặn | [Ảnh](../../screenshots/U05-17-danh-sach-da-chan.png) |
| U05-18 | Lọc đã chặn có kết quả | [Ảnh](../../screenshots/U05-18-loc-da-chan-co-ket-qua.png) |
| U05-19 | Lọc đã chặn không có kết quả | [Ảnh](../../screenshots/U05-19-loc-da-chan-khong-co-ket-qua.png) |
| U05-20 | Chưa có người bị chặn | [Ảnh](../../screenshots/U05-20-chua-co-nguoi-bi-chan.png) |
| U05-21 | Đang tải đã chặn | [Ảnh](../../screenshots/U05-21-dang-tai-da-chan.png) |
| U05-22 | Lỗi tải đã chặn | [Ảnh](../../screenshots/U05-22-loi-tai-da-chan.png) |
| U05-23 | Xác nhận bỏ chặn | [Ảnh](../../screenshots/U05-23-xac-nhan-bo-chan.png) |
| U05-24 | Đang bỏ chặn | [Ảnh](../../screenshots/U05-24-dang-bo-chan.png) |
| U05-25 | Bỏ chặn thành công | [Ảnh](../../screenshots/U05-25-bo-chan-thanh-cong.png) |
| U05-26 | Bỏ chặn thất bại | [Ảnh](../../screenshots/U05-26-bo-chan-that-bai.png) |
| U05-27 | Bỏ chặn người cuối cùng | [Ảnh](../../screenshots/U05-27-bo-chan-nguoi-cuoi-cung.png) |
