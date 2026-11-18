# Giao diện đăng ký U02 bằng Swing

Ngày thực hiện: 18/11/2026. Phụ trách: TV1 (Vy). Phạm vi: V1 mock theo 12 ảnh ChatMe, mở từ nút **Đăng ký** trên U01.

## Chạy ứng dụng

Mở PowerShell ở thư mục gốc project:

```powershell
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac).Source)
.\mvnw.cmd install
.\mvnw.cmd -pl user exec:java
```

`install` cập nhật các module, tránh chạy với JAR `common` cũ trong kho Maven. Chọn **Đăng ký** ở màn đăng nhập. Form mặc định để trống và chưa tích đồng ý.

Có thể mở trực tiếp từng trạng thái để duyệt giao diện:

```powershell
.\mvnw.cmd -pl user exec:java "-Dexec.args=--register-state=U02-01"
```

| Mã | Trạng thái | Ảnh chụp từ Swing |
|---|---|---|
| U02-01 | Form đăng ký mặc định | [Đăng ký](../../screenshots/U02-01-dang-ky.png) |
| U02-02 | Thiếu trường bắt buộc hoặc chưa đồng ý | [Thiếu thông tin](../../screenshots/U02-02-thieu-thong-tin.png) |
| U02-03 | Trùng tên đăng nhập | [Trùng username](../../screenshots/U02-03-trung-username.png) |
| U02-04 | Trùng email | [Trùng email](../../screenshots/U02-04-trung-email.png) |
| U02-05 | Email/ngày sinh không hợp lệ | [Sai định dạng](../../screenshots/U02-05-email-ngay-sinh-khong-hop-le.png) |
| U02-06 | Mật khẩu yếu | [Mật khẩu yếu](../../screenshots/U02-06-mat-khau-yeu.png) |
| U02-07 | Mật khẩu xác nhận không khớp | [Không khớp](../../screenshots/U02-07-mat-khau-khong-khop.png) |
| U02-08 | Đang tạo tài khoản | [Đang đăng ký](../../screenshots/U02-08-dang-dang-ky.png) |
| U02-09 | Tạo tài khoản thành công | [Thành công](../../screenshots/U02-09-thanh-cong.png) |
| U02-10 | Lỗi kết nối, giữ dữ liệu và cho thử lại | [Lỗi kết nối](../../screenshots/U02-10-loi-ket-noi.png) |
| U02-11 | Điều khoản sử dụng, bản dự thảo | [Điều khoản](../../screenshots/U02-11-dieu-khoan-su-dung.png) |
| U02-12 | Chính sách bảo mật, bản dự thảo | [Bảo mật](../../screenshots/U02-12-chinh-sach-bao-mat.png) |

Mở preview không ghi tài khoản vào dữ liệu mock. U02-08 giữ trạng thái tải khi mở bằng tham số; trong thao tác đăng ký thực tế, Swing Timer minh họa 650 ms rồi SwingWorker gọi BUS. U02-10 có preview vì V1 chưa có server; khi lời gọi BUS phát sinh lỗi, giao diện cũng chuyển về trạng thái này và giữ dữ liệu nhập.

## Ràng buộc và tổ chức code

- `RegisterDialog` hiển thị form, lỗi, tải và thành công; `AccountDocumentsPanel` hiển thị hai tài liệu theo ảnh. Đọc tài liệu giữ nguyên dữ liệu, trạng thái lỗi và lựa chọn đồng ý; không tự tích checkbox.
- Dữ liệu theo luồng GUI → `AccountBUS` → `AccountDAO` → `MockDatabase`. GUI không truy cập database. `AuthUi`, `LoginIcon`, `LoginResizeOverlay` dùng chung với U01, giữ màu riêng của khu vực tài khoản.
- Bắt buộc: username, họ tên, email, mật khẩu, xác nhận và đồng ý. Địa chỉ, ngày sinh, giới tính tùy chọn. Không gán ngày sinh/giới tính giả khi bỏ trống.
- Username tối đa 50 ký tự; họ tên/email tối đa 100; địa chỉ tối đa 255, theo schema. Username/email bỏ khoảng trắng đầu cuối, kiểm tra trùng không phân biệt hoa thường như cách đăng nhập hiện có; kiểm tra trùng và ghi mock trong cùng khóa.
- Mật khẩu ít nhất 8 ký tự, có chữ hoa, chữ thường, chữ số và ký tự đặc biệt. Không cắt khoảng trắng của mật khẩu. Xác nhận phải giống hoàn toàn.
- Ngày sinh theo `dd/mm/yyyy`, kiểm tra lịch nghiêm ngặt, không chấp nhận ngày tương lai. Không đặt thêm tuổi tối thiểu ngoài yêu cầu nhóm.
- Chặn gửi lại khi đang tải; hai nút hiện/ẩn mật khẩu hoạt động riêng. Đóng trước khi Timer gọi BUS sẽ hủy lần đăng ký đang chờ. Form và tài liệu có thanh cuộn khi cửa sổ thấp; tài liệu có cuộn ngang nếu cửa sổ hẹp.
- Thành công quay về U01 qua **Đăng nhập ngay**. Tài khoản vừa tạo đăng nhập được trong cùng phiên chạy. V1 lưu trong bộ nhớ, khởi động lại sẽ mất tài khoản tự tạo; chưa có server/SQL hay băm mật khẩu thực tế. Không sửa model/common, SQL hoặc theme chung trong phần U02 này.

## Kiểm tra

```powershell
.\docs\review\tv1\tools\run-u02-checks.ps1
.\docs\review\tv1\tools\run-u01-checks.ps1 -SkipBuild
```

Script dùng JDK trong PATH, build project, biên dịch driver kiểm tra Swing và lưu ảnh/báo cáo trong thư mục tạm. Dùng `-OutputDirectory <đường-dẫn>` để chọn nơi lưu; `-SkipBuild` chỉ dùng khi đã build code hiện tại. Cần desktop có giao diện.

Kết quả ngày 18/11/2026:

- Build toàn bộ reactor thành công, **15/15** JUnit test qua (9 test đăng ký mới, 4 test user và 2 test admin).
- **54/54** kiểm tra U02 qua: 12 preview không ghi dữ liệu; chữ không bị cắt ở 1024×720; validation; trùng username/email từ DAO; tải và chặn gửi lại; hiện/ẩn mật khẩu; đọc tài liệu giữ dữ liệu/consent; đăng ký rồi xác thực thành công; quay về đăng nhập; cuộn cửa sổ thấp; hủy lần đăng ký chưa gửi khi đóng.
- **34/34** kiểm tra hồi quy U01 qua sau khi tách thành phần dùng chung.
- Driver User TV1 mở U02 từ U01, đóng về đăng nhập và kiểm tra điều hướng sang MainFrame thành công, không có kỳ vọng thất bại.
- Đã xem ảnh chụp 12 trạng thái. Các nội dung pháp lý hiển thị là bản dự thảo theo thiết kế, không phải tài liệu pháp lý đã được nhóm duyệt.

Log kiểm tra giao diện: [U02](evidence/u02-swing-checks-2026-11-18.txt), [hồi quy U01](evidence/u01-regression-after-u02-2026-11-18.txt).

Kiểm tra tay: dùng username/email mới và mật khẩu `Pass@123`, tích đồng ý rồi đăng ký. Sau thành công chọn **Đăng nhập ngay** và dùng tài khoản vừa tạo. Dùng `nguyenvana` để thử trùng username; dùng username mới với email `nguyenvana@gmail.com` để thử trùng email.
