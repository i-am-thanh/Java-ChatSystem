# Kiểm tra nền V1 cho phần việc TV1

Ngày kiểm tra: 12/11/2026. Phạm vi: chạy thử UserApp và AdminApp, duyệt 11 model và 7 enum dùng chung, xác định dữ liệu mẫu cho U01-U08, A01, A02.

Build thành công, 4 test hiện có đều qua, hai entry point mở được giao diện khi cung cấp đầy đủ classpath. Đã thao tác đăng nhập đúng/sai, mở U02/U03/U08 qua nút của ứng dụng, chuyển các tab U04-U07 và mở A01/A02.

## 1. Môi trường và cách kiểm tra

- Windows 11; Eclipse Temurin JDK 21.0.12.1; project biên dịch với source/target 17.
- Maven 3.9.16 thông qua Maven Wrapper; thư viện tải vào kho riêng dùng cho lần kiểm tra.
- Build bằng `mvnw.cmd -B -Dmaven.repo.local=<kho kiểm tra> clean package`. Đã thiết lập JAVA_HOME tới JDK thực tế vì giá trị có sẵn của môi trường không dùng được.
- Đã sinh `common/target/common-1.0.0.jar`, `user/target/user-1.0.0.jar`, `admin/target/admin-1.0.0.jar`.
- UserBusTest: 2 test qua; AdminBusTest: 2 test qua; không có test bị bỏ qua.
- Dùng driver Java riêng gọi entry point thật, thực hiện thao tác Swing trên EDT và chụp vùng nội dung cửa sổ. Ảnh không gồm thanh tiêu đề của hệ điều hành. Không thay đổi mã nghiệp vụ hoặc model/enum.
- Kiểm tra nghiệp vụ chạy trên mock trong JVM riêng; dữ liệu thay đổi trong lần kiểm tra không được lưu ra SQL hay ảnh hưởng lần mở app tiếp theo.
- Chưa kiểm tra trên JDK 17 thực tế hoặc Windows 10; chưa chạy lại script PostgreSQL, email hay server.

Bằng chứng: [môi trường](evidence/environment.txt), [build](evidence/build-summary.txt), [UserApp](evidence/user-ui-checks.txt), [AdminApp](evidence/admin-ui-checks.txt), [kiểm tra nghiệp vụ](evidence/behavior-checks.txt).

Chạy lại kiểm tra từ thư mục gốc bằng PowerShell:

```powershell
.\docs\review\tv1\tools\run-checks.ps1
```

Script tải Maven/thư viện vào thư mục tạm nếu chưa có, build lại, mở và đóng các cửa sổ kiểm tra rồi ghi lại bằng chứng. Các dòng FAIL trong `behavior-checks.txt` là kỳ vọng nghiệp vụ chưa đạt của sản phẩm, không phải lỗi của công cụ. Driver hoàn thành kiểm tra audit với exit code 0 và ghi riêng số kỳ vọng không đạt. Bản kiểm tra này ghi nhận 6 kỳ vọng không đạt. Script chạy lại không bao gồm hai phép thử `java -jar` đã ghi ở mục 2.

## 2. Kết quả chạy thử

| Hạng mục | Quan sát thực tế | Kết luận |
|---|---|---|
| Build và test có sẵn | BUILD SUCCESS; 4/4 test qua | Đạt kiểm tra build cơ bản; chưa chứng minh đầy đủ nghiệp vụ |
| UserApp.main | Mở U01; đăng nhập đúng chuyển sang MainFrame với 5 tab | Mở được |
| U01 sai mật khẩu | Hiện thông báo sai tên đăng nhập hoặc mật khẩu | Đạt trường hợp đã thử |
| U02, U03, U08 | Mở được bằng các nút trên giao diện và đóng được | Đạt điều hướng; chưa đầy đủ chức năng |
| U04-U07 | Chuyển tab và render được | U04 còn thiếu trường/đổi mật khẩu; U05-U07 phần lớn là TODO |
| AdminApp.main | Mở thẳng dashboard; chuyển A01/A02 được | Mở được, chưa có bước xác thực quản trị |
| A01 | Nút thêm và khóa/mở khóa đều có 0 ActionListener | Chưa thao tác được từ giao diện |
| A02 | Màn hình hiển thị nhãn TODO, chưa có bảng dữ liệu | Chưa hoàn thiện giao diện |
| Chạy user JAR độc lập | `NoClassDefFoundError: vn/chat/common/ui/AppTheme` | Chưa chạy được bằng `java -jar user/target/user-1.0.0.jar` |
| Chạy admin JAR độc lập | Cùng lỗi thiếu AppTheme | Chưa chạy được bằng `java -jar admin/target/admin-1.0.0.jar` |

Hai lỗi JAR được lưu tại [user-jar-check.txt](evidence/user-jar-check.txt) và [admin-jar-check.txt](evidence/admin-jar-check.txt). Việc mở bằng classpath và việc chạy JAR độc lập là hai kết quả khác nhau. Đóng gói dependency là việc cần làm trước khi phát hành JAR độc lập; chưa cần đổi kiến trúc cho nhiệm vụ duyệt nền này.

Đã xem đủ 10 ảnh: [U01](evidence/U01.png), [U02](evidence/U02.png), [U03](evidence/U03.png), [U04](evidence/U04.png), [U05](evidence/U05.png), [U06](evidence/U06.png), [U07](evidence/U07.png), [U08](evidence/U08.png), [A01](evidence/A01.png), [A02](evidence/A02.png). Chữ tiếng Việt đọc được; nhiều biểu tượng emoji hiển thị ô vuông. Đây là ảnh hiện trạng kiểm tra, chưa phải bộ ảnh minh chứng giao diện hoàn chỉnh để nộp bài.

### Các lỗi đã tái hiện bằng lời gọi nghiệp vụ

| Mã kiểm tra | Kỳ vọng | Thực tế |
|---|---|---|
| U01.locked-login-rejected | `nguyenlocked / Pass@123` bị từ chối | AccountBUS.login trả về người dùng |
| U01.login-record-created | Đăng nhập thành công tạo thêm lịch sử | Số bản ghi giữ nguyên 6 |
| U02.duplicate-user-rejected | Tài khoản trùng username/email bị từ chối | Đăng ký vẫn được chấp nhận; mẫu thử đồng thời trùng cả hai trường |
| U04.profile-update-persists | Cập nhật đối tượng hồ sơ mới cùng id thay đổi dữ liệu trong mock | Hàm trả true, hồ sơ gốc không đổi |
| U06.send-request-persists | Gửi lời mời thành công thêm bản ghi | Hàm trả true, số bản ghi không đổi |
| A02.date-filter | Khoảng 01/01/2000-02/01/2000 trả về rỗng | Vẫn trả về cả 6 bản ghi |

Quan sát bổ sung:

- U05: dữ liệu gốc có 4 bạn của nguyenvana, FriendBUS.getFriends trả về 0 người. Đây là lỗi truy xuất chưa làm, không phải thiếu seed.
- U03: email tồn tại trả true, email không tồn tại trả false; mật khẩu sau reset là chuỗi cố định `Reset@123`, chưa ngẫu nhiên và chưa gửi email.
- A01: khóa người dùng qua BUS làm đổi trạng thái trong mock; giao diện chưa nối với BUS và đăng nhập chưa tôn trọng trạng thái LOCKED.
- Màn hình đăng ký chỉ nhập username, họ tên, email, mật khẩu; địa chỉ/ngày sinh/giới tính đang gán cố định. U04 chưa có điều khiển ngày sinh, giới tính hoặc đổi mật khẩu; nút lưu chỉ thông báo thành công.
- Bộ test hiện có không bao phủ các trường hợp lỗi ở trên. Không dùng kết quả 4/4 test qua để kết luận đã hoàn thành phần tài khoản/bạn bè.

## 3. Duyệt model và enum

### Phần thuộc TV1

| Thành phần | Đã có | Kết luận cho V1 |
|---|---|---|
| User | id, username, password, họ tên, địa chỉ, ngày sinh, giới tính, email, trạng thái, online, thời điểm tạo/cập nhật | Đủ trường hồ sơ và demo trạng thái; cần chốt mapping password/password_hash trước V2 |
| FriendRequest | id, senderId, receiverId, status, createdAt | Đủ dữ liệu lời mời nhận/gửi và trạng thái; kiểm tra trùng/tự gửi/block thuộc BUS |
| Friendship | Hai user id và createdAt; có contains/getOtherUserId | Đủ biểu diễn quan hệ hai chiều; DAO phải chuẩn hóa user1Id < user2Id theo SQL |
| BlockRelation | blockerId, blockedId, createdAt | Phân biệt được người chặn và người bị chặn; cần dữ liệu thử đủ cả hai hướng |
| LoginHistory | userId, bản chụp username/họ tên, IP, thiết bị, loginTime | Đủ cho A01/A02; phải bổ sung ghi lịch sử, lọc và sắp xếp trong xử lý |
| AccountStatus | ACTIVE, LOCKED | Khớp CHECK của SQL |
| Gender | MALE, FEMALE, OTHER | Khớp CHECK của SQL |
| FriendRequestStatus | PENDING, ACCEPTED, REJECTED | Khớp CHECK của SQL; seed mới có PENDING |

### Các model và enum dùng chung còn lại

| Thành phần | Kết quả duyệt |
|---|---|
| Conversation, ConversationType | Có DIRECT/GROUP, tên, cờ encrypted và thời điểm; phù hợp khung mock |
| ConversationMember, GroupRole | Có thành viên, MEMBER/ADMIN, joinedAt, clearedBefore; phù hợp xóa lịch sử theo người |
| Message, MessageStatus | Có SENT/DELIVERED/READ, recalledAt/recalledBy; đủ biểu diễn tin mẫu và thu hồi |
| MessageDeletion | Có messageId, userId, deletedAt; biểu diễn xóa phía tôi |
| SpamReport, SpamReportStatus | Có lý do, người báo/người bị báo, messageId tùy chọn, PENDING/RESOLVED, reportedAt |
| AppOpenEvent | Có userId và openedAt cho thống kê mở ứng dụng |

Các điểm cần nhóm thống nhất, chưa tự sửa model dùng chung:

1. Quyền System Admin chưa có trong User hoặc bảng users. GroupRole.ADMIN chỉ là quyền nhóm. V2 cần chọn nơi lưu quyền hệ thống, không suy quyền bằng username `admin`.
2. User.password hiện chứa mật khẩu rõ trong mock; SQL dùng password_hash. Trước V2, chốt đối tượng yêu cầu đăng nhập/đăng ký riêng và dữ liệu tài khoản không đưa password/hash ra giao diện hoặc response chung.
3. Java dùng LocalDateTime trong khi SQL dùng TIMESTAMP WITH TIME ZONE. Chốt quy ước múi giờ và mapping sang Instant/OffsetDateTime hoặc chuyển đổi rõ ràng tại DAO khi nối DB.
4. SQL có unique username/email phân biệt hoa thường, trong khi đăng nhập dùng equalsIgnoreCase. Chốt quy tắc chuẩn hóa và unique theo cùng một cách.
5. Ràng buộc tự kết bạn, gửi trùng, block và thứ tự cặp bạn không tự được bảo đảm bởi DTO. Giữ kiểm tra ở BUS/DAO; không cần thêm enum chỉ để thay các xử lý này.
6. MessageStatus đang là một trạng thái chung cho cả tin. Khi làm trạng thái nhận/đọc trong nhóm nhiều người, cần chốt có theo từng thành viên hay không. Cờ encrypted không thay thế thiết kế khóa và mã hóa đầu cuối; đây là phần V2, chưa chặn việc chốt model mock V1.

Kết luận duyệt: có thể dùng bộ trường và 7 enum hiện tại để tiếp tục giao diện mock V1. Các enum hiện khớp giá trị CHECK tương ứng trong SQL. Chưa xác nhận thiết kế model đủ cho toàn bộ bảo mật/giao tiếp V2.

## 4. Dữ liệu mẫu hiện có

Đối chiếu trên một lần seed sạch, trước khi thực hiện các thao tác làm thay đổi mock:

- 14 người dùng: 12 ACTIVE, 2 LOCKED; 6 online, 8 offline. Có hồ sơ tiếng Việt, nam/nữ/khác, ngày sinh và địa chỉ.
- 8 quan hệ bạn bè; nguyenvana có 4 bạn: tranthib và phamthid online, lequangc và hoangvane offline.
- 3 lời mời, đều PENDING: donamk → nguyenvana, maihoal → nguyenvana, nguyenvana → dinhvanm.
- 1 block: nguyenvana → spammer01. Không có ai chặn nguyenvana.
- 6 bản ghi đăng nhập của 6 người khác nhau; nguyenvana chỉ có một bản ghi. Có IP và thiết bị khác nhau, thời điểm từ vài giờ đến ba ngày trước lúc seed.
- ID, username, email của người dùng trong seed hiện duy nhất; các khóa tham chiếu xã hội kiểm tra hợp lệ; 8 cặp bạn tuân thủ thứ tự id của SQL.

## 5. Ma trận dữ liệu mẫu cho từng màn hình

| Mã | Dữ liệu đã đủ dùng | Cần bổ sung hoặc chuẩn bị | Phần xử lý riêng đang thiếu |
|---|---|---|---|
| U01 | Tài khoản ACTIVE, LOCKED và thông tin đăng nhập mẫu | Không cần thêm account chỉ để thử đúng/sai; chuẩn bị đầu vào trống, sai mật khẩu, username không tồn tại | Chặn LOCKED, validate đầu vào, ghi login_history và cập nhật trạng thái |
| U02 | Có username/email hiện hữu để thử trùng | Bộ đầu vào đăng ký hợp lệ, trùng từng trường độc lập, email sai, mật khẩu yếu; không seed tài khoản sai vào DB | Validation, kiểm tra trùng, nhập đủ ngày sinh/giới tính/địa chỉ |
| U03 | Email tồn tại, tài khoản đã có mật khẩu | Dùng email không tồn tại làm đầu vào âm; không cần thêm bản ghi; dùng hộp thư thử do nhóm kiểm soát khi kiểm tra gửi thật ở V2 | Sinh mật khẩu ngẫu nhiên và gửi email; hiện chỉ reset cố định |
| U04 | Hồ sơ nguyenvana và tranthib có dữ liệu đầy đủ | Khuyến nghị thêm 1 ACTIVE có Gender.OTHER, hồ sơ có trường tùy chọn để trống và tên/địa chỉ dài để kiểm tra bố cục | Bổ sung ngày sinh, giới tính, đổi mật khẩu và lưu thật vào mock |
| U05 | Nguyenvana có 2 bạn online + 2 bạn offline; có user không có bạn | Không cần thêm quan hệ cho demo cơ bản. Chuẩn bị trường hợp lọc không có kết quả; nhiều dòng để thử cuộn là bổ sung tùy chọn | Bảng, lọc theo tên/online, truy xuất đúng bạn, nút chat/hủy/chặn |
| U06 | 2 lời mời nhận và 1 lời mời gửi đang PENDING | Thêm lịch sử ACCEPTED/REJECTED hợp lệ và thời gian khác nhau; ACCEPTED phải có friendship tương ứng. Chuẩn bị thử gửi trùng bằng thao tác, không seed PENDING trùng | Hiển thị/lọc danh sách, accept/reject và lưu thay đổi |
| U07 | Có bạn hiện hữu, người lạ, người đã được gửi lời mời, người mình chặn | Cần thêm 1 ACTIVE đã chặn nguyenvana để thử quy tắc không tìm thấy người chặn mình. Tên gần giống/trùng tên để kiểm tra tìm nhiều kết quả là bổ sung tùy chọn | Tìm theo tên/username, loại bản thân/người chặn theo quy tắc đã chốt, kết nối nút tìm |
| U08 | Có 4 bạn để hủy/chặn; có block nguyenvana → spammer01 | Không thiếu seed cơ bản. Chạy thao tác trên bản seed riêng; thử chặn bạn hiện hữu để xác nhận friendship bị gỡ | Truyền targetUser thật; nút xác nhận/hủy; xóa friendship và ghi block |
| A01 | Có người dùng ACTIVE/LOCKED, hồ sơ khác nhau, user có bạn và không có bạn | Dùng chung bộ hồ sơ biên của U04; tên gần giống/ngày tạo trùng nhau có ích cho demo lọc/sắp xếp nhưng không bắt buộc | Bảng và form CRUD, lọc/sắp xếp, xử lý nút, chi tiết lịch sử/bạn bè |
| A02 | Có 6 bản ghi, username/họ tên/IP/thiết bị/thời gian | Cần nhiều lần đăng nhập của cùng một người; ngày cố định để kiểm tra thứ tự và khoảng thời gian; khoảng không có kết quả. Trường hợp không có lịch sử đã có ở các user khác | Bảng lịch sử, lọc user/thời gian và sắp xếp; DAO hiện bỏ qua tham số |

Hai lời mời PENDING nhận được hiện đã đủ để thử một lần đồng ý và một lần từ chối sau khi xử lý được triển khai. Bổ sung bản ghi ACCEPTED/REJECTED từ đầu giúp kiểm tra danh sách chờ chỉ hiển thị PENDING và không cho xử lý lại lời mời đã kết thúc. Không bắt buộc bổ sung màn hình lịch sử lời mời ngoài phạm vi.

## 6. Danh sách có thể gửi TV3

Ưu tiên P1 là dữ liệu để kiểm tra quy tắc hiện chưa có trong seed. P2 là dữ liệu mở rộng để xem bố cục và trường hợp biên. TV1 tự chuẩn bị đầu vào sai ở các form; không yêu cầu TV3 lưu dữ liệu không hợp lệ vào DB.

| Ưu tiên | Đề nghị bổ sung | Ví dụ và điều kiện nhất quán |
|---|---|---|
| P1 | Người khác đã chặn tài khoản demo | Thêm ACTIVE `chanan_demo`, rồi block `chanan_demo → nguyenvana`; không có friendship hoặc lời mời PENDING giữa hai người |
| P1 | Lời mời đã xử lý | Thêm 2 tài khoản thử riêng `accepted_demo`, `rejected_demo`; lịch sử `accepted_demo → nguyenvana: ACCEPTED` kèm friendship, `rejected_demo → nguyenvana: REJECTED` không có friendship. Lưu ý demo này làm số bạn của nguyenvana tăng từ 4 lên 5 |
| P1 | Nhiều lần đăng nhập một người | Thêm tối thiểu 3 dòng cho nguyenvana, ví dụ 10/11/2026 08:00, 11/11/2026 20:30, 12/11/2026 09:00 theo Asia/Ho_Chi_Minh; không mặc định seed đang được chạy sau tất cả các mốc này |
| P2 | Hồ sơ ACTIVE với giới tính OTHER và dữ liệu biên | Thêm user riêng có ngày sinh hợp lệ; trường tùy chọn có thể NULL theo SQL. Thêm tên/địa chỉ dài trong giới hạn schema. Không sửa các tài khoản demo đã thống nhất nếu không cần |
| P2 | Nhiều kết quả tìm kiếm/sắp xếp | Hai user khác username/email nhưng họ tên giống hoặc gần giống; có ngày tạo giống nhau để chốt quy tắc sắp xếp phụ |

Khi bổ sung, cập nhật đồng thời `MockDataSeeder` và `90_seed.sql`, dùng username/email duy nhất, ID không đụng dữ liệu cũ, chuẩn hóa cặp friendship theo id và không tạo PENDING trùng. Các ngày cố định chỉ phục vụ bộ demo ngày 12/11/2026; nếu dùng lại bộ demo vào thời điểm khác cần xem lại mốc thời gian. Không tự thêm dữ liệu invalid như email sai, username trùng hay mật khẩu yếu vào bộ seed hợp lệ.

### Nội dung gửi nhóm

> TV1 đã build thành công, 4 test có sẵn đều qua; đã mở UserApp/AdminApp và kiểm tra U01-U08, A01-A02. Model/enum hiện đủ để làm giao diện mock V1, các enum khớp SQL. Nhờ TV3 bổ sung đồng bộ mock và SQL: (1) một user ACTIVE đã chặn nguyenvana, (2) lời mời ACCEPTED/REJECTED nhất quán với friendship, (3) nhiều lần đăng nhập của nguyenvana với thời gian cố định. Nếu còn thời gian, bổ sung hồ sơ ACTIVE Gender.OTHER, trường tùy chọn trống và tên/địa chỉ dài. Seed hiện đã có user bị khóa và 4 bạn online/offline; các màn hình chưa hiển thị dữ liệu này do GUI/BUS/DAO còn TODO, TV1 sẽ xử lý trong phần của mình.

Đây là nội dung soạn sẵn để người dùng gửi nhóm; chưa gửi tin nhắn đến thành viên nào.
