# Hồ sơ cá nhân U04 bằng Swing

Ngày thực hiện: 18/11/2026. Phụ trách: TV1 (Vy). Phạm vi: V1 mock theo 18 ảnh ChatMe.

## Chạy và mở U04

Mở PowerShell ở thư mục gốc project:

```powershell
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac).Source)
.\mvnw.cmd install
.\mvnw.cmd -pl user exec:java
```

Đăng nhập `nguyenvana` / `Pass@123`, rồi chọn **Cá nhân**. U04 hiển thị trực tiếp qua `new ProfilePanel(currentUser)` trong MainFrame. Thanh tiêu đề trắng ChatMe cao 44 px, phần còn lại dành toàn bộ cho U04, không có header xanh hoặc tab skeleton. Quay lại trò chuyện gọi `Navigator` để dựng lại MainFrame với thông tin người dùng mới nhất. Xác nhận đăng xuất đóng khung đã đăng nhập và mở U01.

`ProfilePanel` giữ nguyên constructor mà MainFrame đang sử dụng. Sau phản hồi về header sai thiết kế, MainFrame chuyển từ JTabbedPane sang CardLayout; lớp `ChatMeWindowChrome` trong `user/gui/account` dựng thanh tiêu đề và các nút cửa sổ. [Thông báo tích hợp cho TV2](U04_MAINFRAME_INTEGRATION.md) ghi rõ thay đổi ở file navigation. Không sửa Navigator, common, model/enum chung, parent POM hoặc SQL. UserApp có tham số preview tương tự U01–U03.

## Duyệt 18 trạng thái

```powershell
.\mvnw.cmd -pl user exec:java "-Dexec.args=--profile-state=U04-01"
```

| Mã | Trạng thái | Ảnh chụp Swing |
|---|---|---|
| U04-01 | Hồ sơ cá nhân, trường chỉ đọc | [Hồ sơ](../../screenshots/U04-01-ho-so-ca-nhan.png) |
| U04-02 | Chỉnh sửa hồ sơ | [Chỉnh sửa](../../screenshots/U04-02-chinh-sua-ho-so.png) |
| U04-03 | Hồ sơ không hợp lệ | [Lỗi dữ liệu](../../screenshots/U04-03-ho-so-khong-hop-le.png) |
| U04-04 | Đang lưu hồ sơ | [Đang lưu](../../screenshots/U04-04-dang-luu-ho-so.png) |
| U04-05 | Lưu hồ sơ thành công | [Đã lưu](../../screenshots/U04-05-luu-ho-so-thanh-cong.png) |
| U04-06 | Đổi username | [Username](../../screenshots/U04-06-doi-username.png) |
| U04-07 | Username mới trống/không hợp lệ | [Username không hợp lệ](../../screenshots/U04-07-username-khong-hop-le.png) |
| U04-08 | Username đã tồn tại | [Trùng username](../../screenshots/U04-08-username-da-ton-tai.png) |
| U04-09 | Sai mật khẩu xác nhận đổi username | [Sai mật khẩu](../../screenshots/U04-09-sai-mat-khau-xac-nhan.png) |
| U04-10 | Xác nhận đổi username | [Xác nhận](../../screenshots/U04-10-xac-nhan-doi-username.png) |
| U04-11 | Lỗi kết nối khi đổi username | [Lỗi username](../../screenshots/U04-11-loi-ket-noi-username.png) |
| U04-12 | Đổi mật khẩu | [Mật khẩu](../../screenshots/U04-12-doi-mat-khau.png) |
| U04-13 | Sai mật khẩu hiện tại | [Sai mật khẩu hiện tại](../../screenshots/U04-13-sai-mat-khau-hien-tai.png) |
| U04-14 | Mật khẩu mới yếu | [Mật khẩu yếu](../../screenshots/U04-14-mat-khau-moi-yeu.png) |
| U04-15 | Xác nhận mật khẩu không khớp | [Không khớp](../../screenshots/U04-15-xac-nhan-khong-khop.png) |
| U04-16 | Đổi mật khẩu thành công | [Đã đổi mật khẩu](../../screenshots/U04-16-doi-mat-khau-thanh-cong.png) |
| U04-17 | Lỗi kết nối khi đổi mật khẩu | [Lỗi mật khẩu](../../screenshots/U04-17-loi-ket-noi.png) |
| U04-18 | Hộp xác nhận đăng xuất | [Đăng xuất](../../screenshots/U04-18-xac-nhan-dang-xuat.png) |

Mở preview không ghi hồ sơ, username hay mật khẩu. Dữ liệu hiển thị của preview giữ theo ảnh tham chiếu; khi vào U04 từ mục Cá nhân, dữ liệu lấy từ tài khoản đang đăng nhập. U04-04 giữ trạng thái tải khi mở bằng tham số. Trong thao tác lưu thực tế, Timer minh họa 650 ms rồi SwingWorker gọi BUS, không chặn EDT.

Preview mở một `ProfileDialog` 1024×720 riêng, không tạo MainFrame phía sau. Ảnh 18 trạng thái trong bảng là ảnh preview. [Ảnh U04 trong luồng đăng nhập thật](evidence/U04-ChatMe-MainFrame.png) dùng cùng bố cục và lấy dữ liệu seed của tài khoản đang đăng nhập.

## Hành vi đã thực hiện

- Hồ sơ hiển thị username, họ tên, email, ngày sinh, giới tính, địa chỉ, ID, ngày tham gia và trạng thái. Trường chỉ đọc không thể sửa trực tiếp. Tài khoản thiếu thông tin tùy chọn hiển thị “Chưa cung cấp”.
- Chỉnh sửa lưu họ tên/email/địa chỉ/ngày sinh/giới tính. Username và mật khẩu được quản lý riêng. Hủy không ghi bản nháp vào dữ liệu mock.
- Họ tên và email bắt buộc; họ tên/email tối đa 100 ký tự, địa chỉ tối đa 255. Email kiểm tra định dạng và trùng với tài khoản khác, không phân biệt hoa/thường. Không thêm chuẩn hóa dấu chấm Gmail.
- Địa chỉ, ngày sinh và giới tính tùy chọn. Ngày sinh theo `dd/mm/yyyy`, kiểm tra ngày lịch thật và không ở tương lai, dùng chung hàm với U02. Có thể xóa thông tin tùy chọn.
- Username mới bắt buộc, tối đa 50 ký tự, không trùng tài khoản khác theo so sánh không phân biệt hoa/thường; đổi chỉ khác hoa/thường được coi là chưa thay đổi. Không thêm quy tắc ký tự ngoài chính sách username hiện có của U02.
- Đổi username yêu cầu mật khẩu hiện tại. **Tiếp tục** chỉ kiểm tra; bước **Xác nhận thay đổi** mới lưu. Ở bước lưu, DAO kiểm tra lại mật khẩu và tính duy nhất để xử lý trường hợp dữ liệu thay đổi trong lúc đang xác nhận. Quay lại chỉnh sửa giữ bản nháp.
- Đổi username giữ nguyên ID, mật khẩu, bạn bè, thành viên nhóm và tin nhắn. Sau thành công màn hồ sơ hiển thị username mới; lần đăng nhập sau dùng tên mới. Username cũ không còn đăng nhập được khi đổi sang tên khác.
- Đổi mật khẩu kiểm tra mật khẩu hiện tại, chính sách mạnh chung của nhóm và hai ô mật khẩu mới giống nhau. Mật khẩu không bị trim. Sau thành công mật khẩu cũ không còn dùng được; tài khoản vẫn ở trong phiên V1.
- Bốn ô mật khẩu (một ở đổi username, ba ở đổi mật khẩu) có nút hiện/ẩn riêng. Xóa nội dung các ô khi rời form hoặc đóng U04. Snapshot `ProfileInfo` trả cho GUI không có mật khẩu.
- Trong khi xử lý, khóa chỉnh sửa/gửi lại và điều hướng sidebar. Đóng cửa sổ trong thời gian Timer chờ sẽ hủy thao tác chưa bắt đầu. Lỗi thực thi giữ dữ liệu nhập để người dùng thử lại.
- Đăng xuất có lớp nền tối và hộp xác nhận theo thiết kế. Hủy hoặc nút X trong hộp giữ nguyên phiên. Chỉ nút xác nhận mới gọi `Navigator.navigateToLogin` và đóng MainFrame cũ. Nút mặc định Enter trong hộp là **Hủy**.
- Form và sidebar có cuộn dọc khi cửa sổ thấp; nội dung có cuộn ngang khi cửa sổ hẹp. Chỉ dùng LayoutManager cho bố cục, các nút/ô nhập có tên để kiểm tra tự động.

## Tổ chức code và phạm vi V1

`ProfilePanel`/`ProfileDialog` → `ProfileBUS` → `AccountDAO` → `MockDatabase`. GUI không truy cập DAO; BUS không phụ thuộc Swing. `ProfileBUS` gắn với ID tài khoản khi khởi tạo, form không chứa ID để thay đổi đích cập nhật. DAO chỉ cập nhật nhóm trường được phép, kiểm tra trùng và ghi trong cùng khóa mock.

`AuthUi`, `AuthDialog`, `ProfileUi`, `LoginIcon` dùng lại thành phần auth và màu cam đào. Giữ chữ ký `AccountBUS.updateProfile(User)` cho lời gọi cũ, nhưng kiểm tra dữ liệu và bỏ qua username/mật khẩu/trạng thái trong payload hồ sơ.

V1 lưu trong bộ nhớ, khởi động lại sẽ nạp lại seed. Chưa triển khai server, SQL runtime, BCrypt hay quản lý phiên mạng; các lỗi kết nối có preview và được kiểm tra bằng DAO giả lập ném lỗi. Không tự sửa dữ liệu seed theo nội dung ảnh minh họa.

## Kiểm tra

```powershell
.\docs\review\tv1\tools\run-u04-checks.ps1
```

Cần desktop có giao diện và JDK trong PATH. Script build reactor, chạy driver Swing và lưu ảnh/báo cáo vào `%TEMP%\ChatMe-U04-checks`. Có thể dùng `-OutputDirectory <đường-dẫn>`; chỉ dùng `-SkipBuild` khi code hiện tại đã được build.

Kết quả ngày 18/11/2026:

- Build reactor thành công; **36/36 JUnit test** qua, gồm 12 test U04 mới.
- **92/92 kiểm tra Swing U04** qua sau sửa khung MainFrame: 18 preview không ghi dữ liệu; kiểm tra chữ hiển thị; hủy/lưu hồ sơ; validation; đổi username qua xác nhận; đổi mật khẩu; các nút hiện/ẩn; xử lý lỗi và thử lại; hủy thao tác đang chờ khi đóng; cuộn; vào U04; quay về trò chuyện; hủy và xác nhận đăng xuất. Kiểm tra bổ sung xác nhận U04 bắt đầu ngay dưới thanh tiêu đề 44 px, không có header/tab skeleton; các module khác vẫn truy cập được; nút phóng to/đóng hoạt động. Robot xác nhận overlay chặn click phía sau và giữ Tab trong hộp xác nhận.
- Hồi quy U01 **34/34**, U02 **54/54**, U03 **42/42** qua sau khi bổ sung U04 và dùng chung kiểm tra ngày sinh.
- Đã xem đủ 18 ảnh chụp 1024×720. Nhãn dài có tooltip đầy đủ ở các vị trí cho phép rút gọn.
- Driver User TV1 mở được các màn hiện có và điều hướng đăng nhập sang MainFrame, không có kỳ vọng thất bại: [log tích hợp sau sửa khung](evidence/user-ui-after-u04-chrome-fix-2026-11-18.txt).

Log: [U04](evidence/u04-swing-checks-2026-11-18.txt), [U01](evidence/u01-regression-after-u04-2026-11-18.txt), [U02](evidence/u02-regression-after-u04-2026-11-18.txt), [U03](evidence/u03-regression-after-u04-2026-11-18.txt).

## Sửa lỗi U04 chồng hai cửa sổ (18/11/2026)

Nguyên nhân: ProfilePanel đã được nhúng trong MainFrame nhưng listener `SHOWING_CHANGED` lại mở thêm ProfileDialog chứa một ProfilePanel khác. Đã bỏ việc mở dialog tự động và hàm `openFor` không còn dùng; tham số preview chỉ mở dialog riêng. Listener hiện chỉ đồng bộ nút Enter khi hiện/ẩn panel để chuyển sang tab khác không gửi nhầm form hồ sơ.

Bản sửa trước đã qua build (36/36 JUnit), [U04 80/80](evidence/u04-integration-fix-2026-11-18.txt), [13/13 kiểm tra tích hợp ở mức 150%](evidence/u04-integration-fix-scale150-2026-11-18.txt) và [U01 34/34](evidence/u01-regression-after-u04-integration-fix-2026-11-18.txt). Bản này hết lỗi chồng cửa sổ nhưng còn khung skeleton; được thay bằng bản sửa thiết kế bên dưới.

## Bỏ header và tab skeleton khỏi U04 (18/11/2026)

MainFrame bỏ header xanh “ChatSystem V1”/“Xin chào”, thay thanh tiêu đề hệ điều hành bằng thanh trắng ChatMe đồng bộ U01–U04. CardLayout chuyển các panel trong một cửa sổ. Khi ghép main mới nhất, giữ sidebar icon 80 px và các màn chat mới của TV2; sidebar chung chỉ xuất hiện ngoài U04. Các nút quay về trò chuyện ở U04 vẫn hoạt động qua Navigator. Nội dung các màn bạn bè, lời mời, tìm người và chat vẫn là phần triển khai hiện có của từng thành viên.

API cho khung tích hợp: `MainFrame.showScreen(MainFrame.Screen.PROFILE)` để vào hồ sơ; các giá trị khác là `CHAT`, `FRIENDS`, `REQUESTS`, `SEARCH`. `getCurrentScreen()` trả màn hiện tại.

Đã build thành công, 36/36 JUnit; [U04 92/92](evidence/u04-chrome-fix-2026-11-18.txt); [tích hợp mức 150% 25/25](evidence/u04-chrome-fix-scale150-2026-11-18.txt); [U01 34/34](evidence/u01-regression-after-u04-chrome-fix-2026-11-18.txt); driver User không có kỳ vọng thất bại. Đã xem [ảnh đăng nhập thật 1024×720](evidence/U04-ChatMe-MainFrame.png) và [ảnh phóng to ở mức 150%](evidence/U04-ChatMe-MainFrame-scale150.png).

Chạy riêng kiểm tra lỗi chồng cửa sổ ở mức 150%:

```powershell
.\docs\review\tv1\tools\run-u04-checks.ps1 -UiScale 1.5 -EmbeddingOnly
```

## Ghép main trước khi push GitHub

Đã ghép 11 commit mới của nhóm đến `3de7f87`, giữ các màn và sidebar chat của TV2; sidebar chung ẩn khi vào PROFILE. Build reactor [57/57 JUnit](evidence/main-integration-build-2026-11-18.txt) qua; [U04 92/92](evidence/main-integration-u04-2026-11-18.txt), [tích hợp 150% 25/25](evidence/main-integration-scale150-2026-11-18.txt), [U01 34/34](evidence/main-integration-u01-2026-11-18.txt) và [driver User](evidence/main-integration-user-2026-11-18.txt) đều qua sau ghép. Đã xem [U09](evidence/main-integration-U09.png) và [U04](evidence/main-integration-U04.png) trong cùng bản build.
