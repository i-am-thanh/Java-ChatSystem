# HỢP ĐỒNG DỮ LIỆU CHAT V1

Các quyết định dưới đây chốt contract cho khung chat V1 và được áp dụng trong code/SQL.

**Đối chiếu V2 (04/12/2026):** Phase 1 Client–Server tuân theo
[PROTOCOL_V2.md, mục 8](PROTOCOL_V2.md#8-tv2-phase-1--contract-chatnhóm-postgresql).
Các mục V1 bên dưới giữ làm căn cứ nghiệp vụ. Khi khác biệt, ưu tiên contract V2:
offline tự sync pendingDelivery sau LOGIN, không đợi mở chat; delivered_at chỉ ghi sau
MESSAGE_MARK_DELIVERED hoặc ACK MESSAGE_MARK_READ rõ ràng sau khi hiển thị/đọc.
Theo cập nhật mốc 3 của Trang, READ điền delivered nếu thiếu trong cùng transaction;
socket push/LOGIN/đọc lịch sử không tự ghi receipt. Lịch sử/pending là hai chế độ MESSAGE_LIST
loại trừ nhau; cursor và ngân sách 8192 ký tự theo V2. PostgreSQL hiện có left_at,
group_events và receipt theo người nhận trong script 02, nhưng chưa có unique cặp DIRECT
hay constraint đếm tối đa ba admin: cơ chế khóa transaction và phương án migration dự kiến
được ghi ở mục 8.7 của PROTOCOL_V2.md. Bổ sung này chỉ sửa tài liệu, chưa triển khai code/SQL.

## 1. Điều hướng sau đăng nhập

`LoginFrame` chuyển sang `MainFrame` qua `Navigator.navigateToMain(current, user)`. `Navigator` là điểm tập trung tạo màn hình đích và đóng màn hình hiện tại. `MainFrame` gắn `ChatPanel`; `ChatPanel` mở U10, U11 và U12 gợi ý LLM. `AdminFrame` mở A03 qua card `GROUP`.

## 2. Lịch sử tin nhắn theo người xem

BUS dùng chữ ký `getMessages(conversationId, viewerUserId)`. DAO chỉ trả lịch sử khi `viewerUserId` là thành viên của hội thoại, đồng thời ẩn:

- Tin có dòng `message_deletions` của chính người xem.
- Tin có `createdAt <= clearedBefore` của thành viên đó.

Tin đã thu hồi vẫn nằm trong lịch sử để giao diện có thể hiển thị trạng thái/placeholder thu hồi. Thu hồi khác với xóa riêng của người xem.

## 3. Trạng thái nhận/đọc theo từng người nhận

Một tin nhóm có thể đã đọc với thành viên này nhưng chưa nhận với thành viên khác. Vì vậy không lưu một `status` chung trên `messages`. Mỗi cặp `(messageId, recipientId)` có một `MessageReceipt`:

| Dữ liệu receipt | Trạng thái suy ra |
|---|---|
| `deliveredAt = null`, `readAt = null` | `SENT` |
| `deliveredAt != null`, `readAt = null` | `DELIVERED` |
| `readAt != null` (luôn có `deliveredAt`) | `READ` |

Khi gửi tin, tạo receipt `SENT` cho mỗi thành viên khác người gửi. `markAsDelivered` và `markAsRead` chỉ cập nhật receipt của người nhận tương ứng; đọc tin tự bảo đảm đã giao. BUS chỉ trả danh sách receipt cho người gửi của tin đó. UI người gửi hiển thị trạng thái theo từng thành viên, không gom thành một trạng thái nhóm.

## 4. Tương thích database

`script/02_chat_groups.sql` và `script/90_seed.sql` mô tả schema/seed mới. Với database được tạo theo schema cũ có `messages.status`, hãy tạo lại database theo thứ tự `00` đến `90` hoặc viết migration riêng trước khi dùng phiên bản code này.

## 5. Phạm vi và trạng thái các quyết định bổ sung

Các mục 6 đến 13 ghi nhận các lựa chọn D1 đến D11 (gồm D7a và D7b) đã được Trang chốt cho V1. Đây là contract cho việc triển khai tiếp theo; việc bổ sung tài liệu này chưa triển khai các thay đổi tương ứng trong GUI/BUS/DAO/model hoặc SQL. Các mục 1 đến 4 được giữ nguyên; các mục dưới đây làm rõ thêm phạm vi áp dụng.

V1 dùng `MockDatabase` và dữ liệu mẫu hiện có. Các quyết định này không bổ sung server realtime, kết nối PostgreSQL hoặc nghiệp vụ V2. Một chi tiết Figma chỉ trở thành quy tắc trong phần bổ sung này khi được ghi rõ dưới đây.

Căn cứ repo: `docs/PHAN_CONG_CONG_VIEC.md`, `docs/KE_HOACH_VERSION1.md`, `README.md`, các lớp GUI/BUS/DAO/model liên quan và `script/02_chat_groups.sql`. Nghiệp vụ bạn bè thuộc TV1; nghiệp vụ LLM và báo spam thuộc TV3. TV2 chỉ đọc dữ liệu xã hội phục vụ chat và tích hợp U12 qua BUS của TV3.

## 6. U09: mở/tạo chat riêng và điều kiện gửi (D1)

### 6.1. Tách quyền xem lịch sử và quyền gửi

- Hội thoại DIRECT đã có vẫn mở được nếu người xem là thành viên. Mất quan hệ bạn bè, có block hoặc người nhận bị LOCKED thì khóa ô soạn; vẫn giữ quyền xem, tìm và xóa riêng theo các quy tắc của contract.
- Tạo hội thoại DIRECT mới yêu cầu hai tài khoản tồn tại, khác nhau, đều ACTIVE, đã là bạn và không có block ở cả hai chiều.
- Mỗi cặp người dùng tái sử dụng một hội thoại DIRECT. Xóa lịch sử không tạo hội thoại khác.
- DIRECT chưa từng có message chỉ mở tạm trên client, không xuất hiện trong danh sách của cả hai bên. Chuyển đi đóng khung tạm, giữ bản nháp trong phiên; mở lại dùng cùng ID. Tin đầu tiên làm hội thoại xuất hiện trong danh sách. Kiểm tra sự tồn tại message trong DB, không dựa vào tin actor còn nhìn thấy: xóa riêng/clear/thu hồi không làm hội thoại cũ biến mất. GROUP mới tạo vẫn hiển thị dù chưa có tin; không cần migration hoặc xóa DIRECT rỗng trong DB.
- Mỗi lần gửi, BUS kiểm tra lại điều kiện hiện tại: người gửi là thành viên, hai tài khoản tồn tại và ACTIVE, đã là bạn, không có block ở cả hai chiều; nội dung không trống. Nút Gửi đang bật không thay thế việc kiểm tra ở BUS.
- Người nhận offline không cản tạo/gửi. Receipt mới vẫn bắt đầu bằng SENT theo mục 3.
- Khi tài khoản thao tác bị LOCKED, BUS từ chối thao tác mới; phần này không thay đổi nghiệp vụ đăng nhập của TV1.

### 6.2. Ranh giới với nghiệp vụ bạn bè của TV1

DAO TV2 đọc `User`, `Friendship`, `BlockRelation` hiện có qua một đầu mối truy vấn điều kiện chat. GUI không trực tiếp truy vấn mock. TV2 không ghi quan hệ xã hội và không triển khai lại gửi lời mời, hủy bạn hoặc block. Khi TV1 có API đọc phù hợp, có thể thay đầu mối truy vấn mà không đổi luồng chat.

GUI cần thể hiện lý do không gửi được; BUS chịu trách nhiệm kiểm tra; DAO bổ sung truy vấn cặp DIRECT và dữ liệu điều kiện. Quyết định này không yêu cầu đổi các entity hiện có.

## 7. U10: phạm vi, bộ lọc và kết quả tìm kiếm (D2, D3)

### 7.1. Bộ lọc chung

- Dùng cùng bộ tiêu chí cho một hội thoại hoặc tất cả hội thoại DIRECT/GROUP mà người xem hiện có quyền truy cập.
- Có thể chọn một người gửi và một khoảng ngày; các điều kiện được kết hợp bằng AND.
- Từ khóa được trim, tìm chuỗi con, không phân biệt hoa/thường và có phân biệt dấu.
- Ngày được hiểu theo quy ước `Asia/Ho_Chi_Minh`; ngày kết thúc bao gồm cả ngày đó. Chọn một ngày tương đương khoảng có ngày bắt đầu và kết thúc giống nhau.
- Có bộ lọc thì được tìm dù từ khóa trống. Khi mọi điều kiện đều trống, GUI hiển thị hướng dẫn nhập/chọn tiêu chí.
- Danh sách người gửi lấy từ tác giả của các tin trong phạm vi được phép xem, kể cả người đã rời nhóm hoặc hiện LOCKED.
- Kết quả mới nhất trước; cùng thời gian thì ID giảm dần. Mỗi kết quả giữ `messageId` và `conversationId` để mở đúng hội thoại và nhảy tới đúng tin.

GUI dùng chung bộ điều khiển; BUS/DAO nhận bộ tiêu chí hoặc overload phù hợp. Không cần đổi entity chỉ để bổ sung bộ lọc.

### 7.2. Quy tắc loại tin và kiểm tra lại kết quả

- Kết quả tìm kiếm áp dụng tư cách thành viên và các bộ lọc lịch sử ở mục 2, đồng thời loại tin đã thu hồi, đúng yêu cầu đã ghi tại API tìm kiếm của `ChatBUS`.
- Không trả tin bị xóa riêng của người xem, tin có `createdAt <= clearedBefore` hoặc tin đã thu hồi. Không dùng nội dung gốc hay chữ placeholder thu hồi làm kết quả tìm kiếm.
- Placeholder thu hồi vẫn được hiển thị trong lịch sử theo mục 2.
- Xóa riêng của người khác không làm mất kết quả của mình. Block hoặc mất bạn không tự xóa lịch sử; quyền tìm theo mục 6 và các quy tắc lịch sử.
- Sau thao tác xóa tin, thu hồi hoặc xóa lịch sử từ GUI, tải lại kết quả tìm kiếm.
- Khi chọn một kết quả, BUS/DAO kiểm tra lại quyền xem và khả năng hiển thị trước khi trả tin để nhảy tới. GUI loại kết quả không còn hợp lệ và thông báo ngắn.

## 8. U11: quyền quản lý và rời nhóm (D4, D5, D6)

### 8.1. Tên nhóm, thành viên và quyền gửi

- Nhóm mới có ít nhất một thành viên khác ngoài người tạo; người tạo là ADMIN.
- Chỉ ADMIN được đổi tên, thêm và xóa thành viên. GUI thể hiện đúng quyền; BUS luôn kiểm tra lại quyền trước khi DAO ghi dữ liệu.
- Người được thêm phải tồn tại, ACTIVE, chưa là thành viên hiện tại và không có block ở cả hai chiều với người thêm. Không bắt buộc hai người là bạn.
- Block giữa hai người đang cùng nhóm không tự loại thành viên, không ẩn tin nhóm và không chặn gửi nhóm.
- Người gửi nhóm phải là thành viên hiện tại và tài khoản ACTIVE. Receipt được tạo cho các thành viên khác theo mục 3.
- Tên nhóm được trim, không trống và tối đa 150 ký tự theo schema hiện có. Không bắt buộc tên nhóm duy nhất.
- DAO lưu thay đổi tên/thành viên và cập nhật thời điểm sửa nhóm.

### 8.2. Gán, tự gỡ và chuyển ADMIN

- Không bổ sung vai trò chủ nhóm cao hơn ADMIN.
- ADMIN được gán một MEMBER hiện tại, ACTIVE thành ADMIN. Gán thêm làm tăng số admin và bị chặn khi đã đủ ba admin.
- ADMIN được tự gỡ quyền nếu vẫn còn admin khác trong nhóm.
- Chuyển quyền của mình cho một MEMBER hiện tại, ACTIVE là một thao tác đồng thời: người chuyển xuống MEMBER, người nhận lên ADMIN. Tổng số admin không tăng.
- Không được trực tiếp gỡ quyền hoặc xóa một admin khác. Muốn xóa người đó khỏi nhóm, người đó phải tự hạ quyền trước; admin cũng có thể tự rời theo mục 8.3.
- Thao tác chuyển quyền phải thành công cùng nhau hoặc không thay đổi dữ liệu.

GUI phân biệt menu của bản thân và người khác. BUS bổ sung thao tác chuyển/tự gỡ; DAO cập nhật vai trò; không cần thêm giá trị `GroupRole`.

### 8.3. Rời nhóm, admin cuối cùng và nhóm một người

- MEMBER được rời nhóm. ADMIN được rời nếu vẫn còn admin khác.
- Admin cuối cùng phải chọn một người tiếp quản hợp lệ theo mục 8.2 trước khi rời. Gán người tiếp quản và rời nhóm phải thành công cùng nhau hoặc không thay đổi dữ liệu.
- Nếu không có người tiếp quản ACTIVE hợp lệ, giữ nguyên nhóm và thông báo lý do; không tự chọn ngẫu nhiên người tiếp quản.
- Nhóm còn một người vẫn tồn tại và người đó là ADMIN. Chặn người cuối cùng rời nhóm hoặc tự gỡ quyền; không bổ sung trạng thái đóng nhóm hay xóa nhóm vật lý cho luồng này.

## 9. U11: tư cách thành viên và lịch sử khi tham gia lại (D7a, D7b)

### 9.1. Giữ trạng thái thành viên sau khi rời

- Giữ dòng `ConversationMember`, bổ sung `leftAt` nullable: `leftAt = null` nghĩa là thành viên hiện tại.
- Khi rời hoặc bị xóa khỏi nhóm, ghi thời điểm vào `leftAt`. Khi được thêm lại, kích hoạt dòng cũ và giữ nguyên `clearedBefore`.
- Trong các API chat/nhóm, "thành viên" được hiểu là thành viên hiện tại. Đây là phần làm rõ đã được chốt cho quy tắc tư cách thành viên ở mục 2 và 3.
- Người đã rời không được xem, tìm hoặc gửi trong nhóm và không nhận receipt mới. Không xóa receipt cũ.
- A03 đếm thành viên hiện tại.

GUI dùng trạng thái thành viên hiện tại; BUS/DAO lọc theo trạng thái đó; model và SQL cần bổ sung trường tương ứng khi triển khai. Thay đổi model dùng chung phải được các thành viên rà soát ảnh hưởng trước khi ghép theo phân công; phần này không bao gồm tự sửa các lớp thống kê của TV3.

### 9.2. Lịch sử sau khi được thêm lại

- Khi được thêm lại, người dùng xem lịch sử theo đúng bộ lọc hiện có ở mục 2: cả tin trước khi rời và tin trong thời gian vắng mặt đều có thể hiển thị, trừ tin đã xóa riêng hoặc trước mốc xóa lịch sử; tin thu hồi vẫn là placeholder.
- Không bổ sung điều kiện giới hạn lịch sử từ lần tham gia gần nhất theo `joinedAt`.
- Không tạo receipt ngược thời gian cho các tin đã gửi khi người đó không thuộc nhóm.

## 10. U11: thông báo hệ thống bằng GroupEvent (D8)

- Lưu `GroupEvent` riêng cho các sự kiện tạo nhóm, đổi tên, thêm/xóa/rời nhóm và đổi quyền. Chỉ ghi sự kiện khi thao tác thành công; BUS/DAO TV2 ghi sự kiện cùng thao tác nhóm.
- GUI ghép sự kiện với tin nhắn theo thời gian để hiển thị trong dòng lịch sử.
- Sự kiện không có receipt, không được tìm như tin nhắn, không thu hồi và không báo spam.
- Khi xóa toàn bộ lịch sử, GUI cũng ẩn sự kiện trước hoặc bằng mốc `clearedBefore`.
- `getMessages(conversationId, viewerUserId)` vẫn chỉ trả tin nhắn theo contract hiện có; sự kiện được lấy qua API riêng, cùng tuân thủ quyền truy cập nhóm hiện tại ở mục 9.
- Khi triển khai cần bổ sung model, kho mock và mô tả SQL tương ứng. Không dùng `Message` loại SYSTEM và không tạo ngoại lệ mới cho receipt của tin nhắn.

## 11. A03: dữ liệu, lọc/sắp xếp và phạm vi chỉ đọc (D9)

- Chỉ hiển thị hội thoại GROUP. Danh sách gồm tên nhóm, ngày tạo, số thành viên hiện tại và số admin hiện tại.
- Số thành viên/admin được tính từ membership hiện tại, kể cả thành viên có tài khoản LOCKED; admin là tập con của thành viên. Không thêm trường đếm vào entity chỉ để hiển thị.
- Tìm chuỗi con theo tên nhóm. Sắp xếp tên A-Z/Z-A hoặc ngày tạo mới nhất/cũ nhất; mặc định ngày tạo mới nhất; dùng ID làm tiêu chí phụ khi bằng nhau.
- Chi tiết gồm họ tên, username và vai trò; tìm theo tên/username. Tab Admin chỉ lọc vai trò ADMIN.
- GUI dùng danh sách/chi tiết hiện hữu; BUS/DAO cung cấp dữ liệu tổng hợp và làm mới dữ liệu theo thao tác GUI.
- A03 chỉ đọc: không đổi tên, xóa nhóm, sửa thành viên/quyền hoặc xem nội dung chat.
- Không suy quyền quản trị hệ thống từ `GroupRole.ADMIN`.
- Không bổ sung bộ lọc ngày/số thành viên/số admin hoặc sắp xếp theo số lượng trong phạm vi đã chốt này.

## 12. U12: giao diện tích hợp LLM (D10)

- Giữ nguyên `LlmAssistBUS.rewrite(draft, tone)` và ba văn phong hiện có của TV3. V1 dùng kết quả giả lập; nội dung gợi ý lấy nguyên từ BUS, không sửa nghiệp vụ để giống câu mẫu Figma.
- Dialog nhận bản nháp hiện tại. Chỉ bấm tạo/tạo lại gợi ý mới gọi BUS; giao diện hiển thị lỗi bản nháp trống do BUS trả về.
- "Dùng gợi ý" trả gợi ý được chọn về `ChatPanel` để thay ô soạn qua dữ liệu kết quả hoặc callback. Hủy không đổi bản nháp; không tự gửi tin.
- Khi đổi bản nháp hoặc văn phong, vô hiệu hóa kết quả cũ đến khi tạo lại. Không cho áp dụng khi chưa có kết quả hợp lệ.
- Nhãn thông tin ghi đúng "giả lập V1", không nói đã gửi dữ liệu đến dịch vụ AI.
- Chỉ bổ sung giao diện và luồng dữ liệu đầu vào/kết quả; không đổi BUS/DAO/model của TV3.

## 13. U12: giao diện báo spam (D11)

- Giữ nguyên `SpamReportBUS.hasPendingReport(...)` và `report(reporterId, reportedUserId, messageId, reason)` của TV3: lý do bắt buộc, không tự báo cáo, chống trùng PENDING theo cặp người, thời gian do hệ thống ghi và không tự khóa tài khoản.
- Từ menu tin nhắn, truyền đúng người gửi và ID tin. Từ menu hội thoại, truyền người bị báo và `messageId = null`.
- Luồng gồm form nhập lý do rồi bước xác nhận. Chỉ nút gửi ở bước cuối gọi `report(...)`.
- GUI có thể gọi `hasPendingReport(...)` để báo sớm, nhưng vẫn phải xử lý lỗi từ `report(...)`.
- Chỉ hiện thành công/PENDING khi BUS trả thành công. Khi lỗi, giữ lý do đã nhập; tránh gửi lặp khi đang xử lý.
- GUI gọi qua BUS, không gọi DAO trực tiếp; không thêm thao tác block/khóa và không thay đổi nghiệp vụ BUS/DAO/model của TV3.

## 14. Ngoại lệ lịch sử cho GROUP_EPOCH_V1 (TV2, 09/12/2026)

- Chỉ nhóm mới có e2ee_groups/manifest hợp lệ dùng GROUP_EPOCH_V1; encrypted=true
  của seed/legacy không đủ để gắn nhãn E2EE. Không chuyển đổi hoặc xóa plaintext cũ.
- Quy tắc mục 9.2 giữ nguyên cho plaintext. Với E2EE, thêm/thêm lại chỉ cấp khóa
  epoch mới, không cấp epoch vắng mặt hoặc lịch sử trước lần đầu được cấp khóa.
  Các khóa cũ mà thiết bị đã giữ không thể bị thu hồi từ xa.
- Mỗi tài khoản một thiết bị; mặc định TOFU lưu khóa lần đầu vào vault mã hóa,
  trạng thái Chưa đối chiếu. Xác minh fingerprint ngoài ứng dụng là tùy chọn trong
  Bảo mật; khóa đã pin thay đổi phải chặn (kể cả retry), không tự thay pin. TOFU
  không chống server tráo khóa ngay lần đầu. Không
  khôi phục tự động trên máy khác/mất kho khóa. ADD/REMOVE phải đổi khóa và cập nhật
  membership nguyên tử; LEAVE E2EE chờ thiết bị còn lại duyệt và tạo khóa mới, người
  rời không sinh/nhận khóa mới. Nếu là Admin cuối, chuyển quyền trong transaction đó.
- Server/DB giữ ciphertext, wrapped keys và metadata; không giữ khóa giải mã.
  Client Windows tự mở kho AES-GCM v2 bằng DPAPI CurrentUser sau LOGIN, tách theo
  deployment ID và account; không hỏi mật khẩu kho/fingerprint cho thiết bị mới.
  Có device server nhưng thiếu/hỏng kho thì chặn E2EE, không tự thay khóa. Kho v1
  chỉ chuyển một lần có mật khẩu đúng và device khớp, giữ nguyên source/state.
  UI mặc định chỉ có trạng thái thiết bị trong Cài đặt → Bảo mật; chi tiết nằm ở
  Nâng cao. Xác nhận rời nhóm đặt tại Quản lý nhóm, dùng đúng approver từ server;
  không suy diễn quyền duyệt chỉ từ role ADMIN, vì người tiếp quản có thể là MEMBER.
  Preview là placeholder; client không gửi draft/plaintext E2EE tới LLM/spam.
  Tìm nội dung chỉ ở client trên lịch sử đã giải mã, không index plaintext server.
- Giao tin chỉ ACK sau khi client đã kiểm tra/giải mã/lưu kho; lỗi khóa hoặc lưu
  kho không fallback plaintext/mock. Contract chi tiết ở PROTOCOL_V2 mục 14.
