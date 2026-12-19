# ĐẶC TẢ GIAO THỨC CLIENT–SERVER (PROTOCOL V2)

**Áp dụng cho:** `common`, `server`, `user`, `admin` (Phiên bản 2 — TCP Socket + TLS 1.2/1.3).  
**Lớp cài đặt chuẩn:** `vn.chat.common.protocol.Packet`, `Commands`, `Events`, `ErrorCodes`.  
**Client dùng chung:** `vn.chat.common.net.ServerConnection`.  
**Điều phối phía Server:** `vn.chat.server.net.Dispatcher` + `TlsChatServer`.

---

## 1. Quy ước truyền tải (Framing)

- Kết nối TCP được mã hóa bằng **TLS 1.2 / TLS 1.3** (`SSLServerSocket` / `SSLSocket`).
- Mỗi gói tin là **1 chuỗi JSON trên 1 dòng**, mã hóa UTF-8, kết thúc bằng `\n`, độ dài tối đa **8192 ký tự** (`JsonLineChannel.MAX_LINE_CHARS`).
- **Bảo mật log:** Không bao giờ ghi `payload`, `password`, `sessionId` hoặc API key ra log.

---

## 2. Cấu trúc 3 loại gói tin (`Packet`)

### 2.1. Request (Client → Server)
```json
{
  "type": "request",
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "command": "LOGIN",
  "payload": {
    "username": "nguyenvana",
    "password": "Pass@123"
  }
}
```

### 2.2. Response thành công (Server → Client)
Khớp cùng trường `"id"` với request tương ứng. Không bao giờ chứa đồng thời `payload` và `error`.
```json
{
  "type": "response",
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "payload": {
    "session": {
      "sessionId": "...",
      "userId": 2,
      "username": "nguyenvana",
      "role": "USER"
    }
  }
}
```

### 2.3. Response lỗi (Server → Client)
```json
{
  "type": "response",
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "error": {
    "code": "FORBIDDEN",
    "message": "Chức năng yêu cầu quyền quản trị viên."
  }
}
```

### 2.4. Push Event (Server → Client, 1 chiều)
Server chủ động đẩy xuống các kết nối đang mở khi có tin nhắn mới, cập nhật nhóm, đổi trạng thái online hoặc khóa tài khoản. `ServerConnection` tự chuyển callback lên Swing EDT.
```json
{
  "type": "event",
  "event": "NEW_MESSAGE",
  "payload": {
    "conversationId": 5,
    "messageId": 102,
    "senderId": 2,
    "content": "Chào bạn!"
  }
}
```

---

## 3. Phân quyền tại `Dispatcher`

| Mức đăng ký | Phương thức | Kiểm tra ở Server |
|---|---|---|
| Công khai (Public) | `registerPublic(cmd, handler)` | Không yêu cầu đăng nhập (`PING`, `LOGIN`, `REGISTER`, `FORGOT_PASSWORD`) |
| Đã đăng nhập (Auth) | `registerAuthenticated(cmd, handler)` | Bắt buộc có phiên hợp lệ trong `SessionManager`; thiếu trả `UNAUTHENTICATED` |
| Quản trị (Admin) | `registerAdmin(cmd, handler)` | Bắt buộc có phiên **và** `role == UserRole.ADMIN` (`NFR-12`); sai quyền trả `FORBIDDEN` |

Server luôn lấy `userId` và `role` từ `SessionManager` theo `connectionId` của kết nối, **không bao giờ tin** `userId`/`role` do client tự gửi trong `payload`.

---

## 4. Danh sách mã lệnh đã đăng ký sẵn ở Mốc 0

| Mã lệnh | Quyền | Payload gửi lên | Payload trả về |
|---|---|---|---|
| `PING` | Public | `{}` | `{"pong": true, "serverTime": "..."}` |
| `LOGIN` | Public | `{"username": "...", "password": "..."}` | `{"session": {"sessionId", "userId", "username", "role"}}` |
| `WHOAMI` | Authenticated | `{}` | `{"session": {"sessionId", "userId", "username", "role"}}` |
| `LOGOUT` | Public/Auth | `{}` | `{"loggedOut": true}` |
| `ADMIN_PING` | Admin | `{}` | `{"ok": true, "role": "ADMIN"}` |

Các lệnh Giai đoạn 1–2 đã khai báo hằng số sẵn trong `vn.chat.common.protocol.Commands` và `vn.chat.common.protocol.Events` để 3 thành viên dùng thống nhất:
- **TV1 (Vy):** `REGISTER`, `FORGOT_PASSWORD`, `PROFILE_*`, `USERNAME_CHANGE`, `PASSWORD_CHANGE`, `FRIEND_*`, `USER_SEARCH`, `USER_BLOCK`, `USER_UNBLOCK`, `BLOCK_LIST`.
- **TV2 (Trang):** `CONVERSATION_*`, `MESSAGE_*`, `GROUP_*`, các push event `NEW_MESSAGE`, `MESSAGE_RECALLED`, `RECEIPT_UPDATED`, `GROUP_UPDATED`.
- **TV3 (Thành):** `SPAM_REPORT_CREATE`, `LLM_REWRITE`, toàn bộ nhóm `ADMIN_*`.

---

## 5. Mã lỗi chuẩn (`ErrorCodes`)

`INVALID_REQUEST`, `UNKNOWN_COMMAND`, `UNAUTHENTICATED`, `FORBIDDEN`, `INVALID_CREDENTIALS`, `LOCKED_ACCOUNT`, `ALREADY_AUTHENTICATED`, `NOT_FOUND`, `CONFLICT`, `INTERNAL_ERROR`.

---

## 6. Ghi chú tương thích ngược Mốc 0 → Mốc 1

- `TlsChatServer` tự nhận diện gói tin:
  - Nếu JSON có trường `"type"` → xử lý qua **`Dispatcher`** theo chuẩn V2 này.
  - Nếu JSON không có `"type"` → tạm giữ nhánh cũ (`AuthRequest` → `AuthBUS` → `AuthResponse`) để 12 test `TlsLoginTest` và `run-tls.ps1` của TV1 không bị gián đoạn.
- Khi TV1 chuyển hoàn toàn sang `ServerConnection` + `Packet` ở Giai đoạn 1, nhánh legacy này sẽ được gỡ bỏ.

## 7. TV1 Phase 1 — đăng nhập PostgreSQL

ServerApp Phase 1 dùng Hibernate/PostgreSQL, không khởi tạo mock. LOGIN nhận username/password
và trả `payload.session` như Mốc 0, bổ sung `payload.user` là hồ sơ an toàn, không có password/hash.
WHOAMI trả cùng cấu trúc từ dữ liệu tài khoản hiện tại. Role do server đọc từ database.
LOGOUT xóa đúng phiên của kết nối; chỉ chuyển offline khi không còn phiên nào của tài khoản.
Username được trim/so sánh không phân biệt hoa thường. BCrypt kiểm tra nguyên mật khẩu;
mật khẩu quá 72 byte UTF-8 bị từ chối để tránh cắt ngầm. Tài khoản LOCKED bị chặn.
Làn JSON phẳng chỉ còn phục vụ bộ kiểm tra mock Mốc 0; đường chạy server thật chỉ nhận Packet V2.

### REGISTER (Public)

Payload: username, password, confirmation, fullName, email, address (tùy chọn), birthDate
(`yyyy-MM-dd`, tùy chọn), gender (`MALE`/`FEMALE`/`OTHER`), acceptedTerms (boolean true).
Thành công trả `payload.user` an toàn, chưa tạo phiên đăng nhập. Role/status client gửi lên bị bỏ qua;
tài khoản mới luôn USER/ACTIVE/offline. Mật khẩu được băm BCrypt cost 12.
Lỗi: INVALID_REQUEST, DUPLICATE_USERNAME, DUPLICATE_EMAIL, CONFLICT (ghi đồng thời không hợp lệ).

### PROFILE_GET / PROFILE_UPDATE / USERNAME_CHANGE (Authenticated)

PROFILE_GET nhận `{}`; PROFILE_UPDATE nhận fullName/email/address/birthDate ISO/gender.
USERNAME_CHANGE nhận username/currentPassword, và `commit` boolean (mặc định true).
`commit=false` chỉ kiểm tra trước hộp xác nhận. Mọi thao tác lấy userId từ phiên, bỏ qua userId/role/status
do client gửi. Trả `payload.user`; cập nhật username sẽ cập nhật snapshot của các phiên hiện có.
Lỗi bổ sung: DUPLICATE_EMAIL, DUPLICATE_USERNAME, WRONG_PASSWORD, UNCHANGED.

### PASSWORD_CHANGE (Authenticated)

Payload: currentPassword, newPassword, confirmation. Kiểm tra mật khẩu hiện tại bằng BCrypt,
kiểm tra độ mạnh và giới hạn 72 byte UTF-8 của mật khẩu mới; ghi hash cost 12 trong transaction.
Trả `payload.user` không chứa mật khẩu/hash. Các phiên hiện có được giữ; những lần LOGIN tiếp theo
phải dùng mật khẩu mới. Không nhận userId hoặc password_hash từ client.

### Lịch sử đăng nhập và sự kiện mở app

Mỗi LOGIN thành công ghi đúng một login_history và một app_open_events trong cùng transaction
với cập nhật online. IP lấy từ socket, không lấy từ payload; deviceInfo được giới hạn 255 ký tự.
LOGIN sai/LOCKED/lặp trên phiên đã xác thực không tạo dòng mới. Nếu ghi một bảng lỗi thì rollback
cả hai bảng và trạng thái online, không tạo phiên. WHOAMI/PING/LOGOUT không tạo sự kiện mở app.

### TV1 Phase 1 — đọc social
`FRIEND_LIST`, `BLOCK_LIST` trả `{friends:Person[],blocked:Person[],incoming:number}` của phiên hiện tại. `USER_SEARCH {keyword}` trả `{results:[{person,relation,requestId}]}` (tối đa 50); Person gồm id/name/username/online, relation NONE/FRIEND/SENT/RECEIVED. Tìm username chứa chuỗi literal hoặc email chính xác, không phân biệt hoa thường; ẩn tài khoản khóa và block cả hai chiều. Không nhận actorId từ client.

### TV1 Phase 1 — lời mời
`FRIEND_REQUEST_LIST {}` trả `{received:Invite[],sent:Invite[]}`; Invite gồm id/person/createdAt ISO giờ Việt Nam. `FRIEND_REQUEST_SEND {targetId}`; `FRIEND_REQUEST_RESPOND {requestId,accept:boolean}` chỉ người nhận; `FRIEND_REQUEST_CANCEL {requestId}` chỉ người gửi. Mutation trả danh sách lời mời mới của actor. Sai quyền FORBIDDEN; lời mời cũ/quan hệ không phù hợp CONFLICT. Khóa hai account theo ID tăng dần; index pending vô hướng ngăn trùng. Sau commit gửi FRIEND_UPDATED/FRIEND_REQUEST_RECEIVED cho hai bên (payload rỗng để tải lại), lỗi gửi không rollback DB.

### TV1 Phase 1 — hủy bạn/chặn
`FRIEND_REMOVE`, `USER_BLOCK`, `USER_UNBLOCK` nhận `{targetId}` và trả Snapshot như FRIEND_LIST. USER_BLOCK lặp lại an toàn, xóa friendship và pending hai chiều trong cùng transaction. USER_UNBLOCK chỉ xóa block do actor tạo và không khôi phục bạn. FRIEND_REMOVE quan hệ không còn tồn tại trả CONFLICT. Khóa cặp account dùng chung với xử lý lời mời để ngăn accept đồng thời với block để lại friendship.

### TV1 Phase 1 — heartbeat
ClientHeartbeat gửi PING mỗi 10 giây, hết 30 giây không có pong thì đóng kết nối và báo lỗi một lần trên Swing EDT. Server đóng kết nối sau 30 giây không nhận frame hoàn chỉnh (watchdog độc lập chống gửi nhỏ giọt); handshake có 10 giây. Phiên được xóa, trạng thái offline sau kết nối cuối. Timeout rút ngắn chỉ dùng trong test.

### TV1 Phase 1 — phân trang social
Các lệnh đọc FRIEND_LIST/BLOCK_LIST/FRIEND_REQUEST_LIST/USER_SEARCH nhận thêm offset nguyên không âm (mặc định 0), mỗi mảng trả tối đa 3 phần tử để đảm bảo frame 8192 ký tự kể cả tên bị JSON escape. Response thêm nextOffset (-1 khi hết). Snapshot thêm totalFriends/totalBlocked. Hai mảng trong cùng response dùng chung offset. USER_SEARCH vẫn giới hạn tổng 50 kết quả. Mutation trả trang đầu của snapshot/lời mời; GUI gọi lại lệnh đọc và ghép các trang. Actor luôn lấy từ phiên. Client không tự gửi lại mutation.

## 8. TV2 Phase 1 — contract chat/nhóm PostgreSQL

**Chốt phạm vi TV2 ngày 04/12/2026 theo xác nhận của Trang.** Đây là đặc tả để triển khai,
không phải tuyên bố các handler/DAO/GUI đã chạy. Phần này cụ thể hóa envelope Mốc 0;
ưu tiên phần này khi khác với contract chat V1 hoặc ví dụ event tổng quát tại mục 2.4.
Đối chiếu nghiệp vụ: [CHAT_DATA_CONTRACT.md](CHAT_DATA_CONTRACT.md), mục 2–4, 6, 8–10;
schema: [02_chat_groups.sql](../script/02_chat_groups.sql). Chỉ server truy cập PostgreSQL.
U10, A03, thu hồi/xóa, E2EE và GROUP_SET_ENCRYPTION để Phase 2.

### 8.1. Quy ước, DTO và lỗi

- Mọi lệnh dưới đây là Authenticated. Actor lấy từ session; kiểm tra lại tài khoản ACTIVE
  trong nghiệp vụ. Không nhận actorId/senderId/recipientId/role để chọn người thao tác.
- ID nghiệp vụ là số nguyên dương; request ID vẫn là chuỗi riêng của envelope.
  Thời gian do server ghi, truyền ISO-8601 có offset, lưu TIMESTAMPTZ; GUI đổi sang giờ Việt Nam.
- Các bảng dưới chỉ mô tả `payload`, không lặp envelope. Thành công dùng Packet.ok cùng request ID;
  lỗi dùng Packet.error cùng ID, không trộn payload/error. Mutation không tự retry khi timeout:
  timeout không chứng minh transaction thất bại; request ID chưa là khóa chống gửi trùng nghiệp vụ.
- Lỗi chung: INVALID_REQUEST (kiểu/giá trị/cursor/frame budget sai), UNAUTHENTICATED,
  LOCKED_ACCOUNT, INTERNAL_ERROR. Lỗi riêng: NOT_FOUND (không tồn tại), FORBIDDEN
  (không có quyền/điều kiện gửi), CONFLICT (trạng thái hoặc dữ liệu xung đột).
- Mutation, receipt và group_events liên quan commit cùng transaction; event chỉ phát sau commit.
  Gửi event thất bại không rollback dữ liệu đã commit. Không log payload, nội dung tin, token/password.

| DTO | Trường |
|---|---|
| ConversationSummary (C) | id, type DIRECT/GROUP, title, peerId nullable, online, encrypted, memberCount, preview, lastActivity, unreadCount, sendPermission:{allowed,reason}, directState:READY/BLOCKED/BLOCKED_BY_PEER/NOT_FRIENDS/UNAVAILABLE (GROUP dùng READY; bổ sung tương thích để client hiển thị trạng thái, không thay kiểm quyền gửi) |
| Message (M) | id, conversationId, senderId, senderName, content, recalled, createdAt |
| Receipt (R) | messageId, recipientId, recipientName (tên hiển thị hiện tại, fallback username; trong response tra receipt đơn/batch), deliveredAt nullable, readAt nullable; SENT/DELIVERED/READ suy ra từ timestamp; event live có thể chỉ gửi ID/timestamp, không được ghi đè tên đã tải |
| GroupSummary (G) | id, name, encrypted, createdAt, updatedAt, memberCount, adminCount, myRole |
| Member | id (user ID), username, name, role MEMBER/ADMIN, status ACTIVE/LOCKED |
| GroupEvent | id, conversationId, actorId nullable, targetId nullable, eventType, content, createdAt |

Không serialize entity Hibernate hoặc model User có dữ liệu riêng. M không nhúng toàn bộ receipts.
Tin thu hồi trả placeholder an toàn, tuyệt đối không trả content gốc. Receipt nhiều người nhận
phân trang riêng; chỉ tác giả được đọc danh sách receipt của tin mình gửi. Người nhận được nhận
receipt của chính mình trong response ACK và event đồng bộ các phiên.

### 8.2. Phân trang và ngân sách frame (áp dụng mọi response/event TV2)

- Cursor opaque do server tạo, ràng buộc actor, chế độ, phạm vi hội thoại và bộ sắp xếp;
  kiểm tra tính hợp lệ, không dùng cursor làm quyền truy cập. Không tái dùng giữa hai chế độ MESSAGE_LIST.
- `limit` nguyên 1–50, mặc định 20, chỉ là trần số phần tử. Số trả thực tế phụ thuộc ngân sách JSON.
  `nextCursor:null` nghĩa là hết. Dùng keyset, không offset cho tập pending bị thay đổi bởi ACK.
- Lịch sử/group events: (created_at,id) giảm dần; pending: (created_at,id) tăng dần;
  members/receipt: user ID/recipient ID tăng dần. Cursor tiếp theo dựa trên phần tử cuối thực sự trả.
- CONVERSATION_LIST sắp (lastActivity,id) giảm dần. Cursor giữ một snapshot danh sách ID và khóa
  sắp xếp tại trang đầu, có hạn dùng; snapshot hết hạn trả CONFLICT và client tải lại từ đầu.
  Vẫn kiểm tra quyền từng trang; không coi snapshot là quyền xem. Snapshot chỉ giữ phía server/cursor,
  không cần đổi SQL. Event làm mới danh sách có thể khởi động một lượt đọc mới.
- Đo toàn bộ JSON đã serialize bằng cùng Gson và cấu trúc Packet như JsonLineChannel:
  `String.length() <= 8192` (đơn vị UTF-16 Java sau escape; không phải byte UTF-8/code point).
  Không tính newline kết thúc. Tính cả type/id/cursor/metadata/error, không chỉ content hay số item.
- Tích lũy từng DTO vừa ngân sách. Nếu item kế tiếp không vừa nhưng tự nó vừa một frame riêng,
  dừng trang hiện tại và để item đó cho trang sau; không tiến cursor qua item chưa trả.
- Nếu một item tự nó quá lớn: trả lỗi nhỏ CONFLICT, message ngắn có loại tài nguyên và ID
  (ví dụ `MESSAGE_TOO_LARGE messageId=123`), không kèm content. Đây là lỗi kết thúc lượt sync,
  phải báo rõ và cần xử lý dữ liệu/chunking được đặc tả sau; không tự retry vô hạn,
  không âm thầm bỏ qua, cắt content hay trả trang rỗng cùng cursor. Không phát event quá khổ.
- Trang không có item và còn cursor chỉ được dùng khi trả dữ liệu của mảng độc lập khác
  (GROUP_GET/receipt); cursor mảng rỗng không được lặp tiến giả. Nếu không còn dữ liệu hợp lệ,
  trả mảng rỗng và nextCursor:null. Các cursor độc lập phải được client theo dõi độc lập.
- Trước commit MESSAGE_SEND, kiểm tra DTO tin đơn trong request, response, NEW_MESSAGE,
  MESSAGE_LIST lịch sử và pending với envelope/metadata/cursor có độ dài được chặn trên.
  Không vừa thì INVALID_REQUEST, không lưu tin. Tên người gửi/tên hiển thị/preview là metadata
  có giới hạn; phải kiểm tra lại sau khi hồ sơ đổi tên. Dữ liệu cũ quá lớn xử lý theo lỗi CONFLICT trên.
- GROUP_GET chia ngân sách cho hai mảng, phục vụ luân phiên để mảng members/events không bị đói;
  mọi cursor tiếp tục đều phải có tiến triển sau hữu hạn trang. Mutation nhóm chỉ trả metadata G,
  không trả toàn bộ members. Event receipt chia nhiều packet nhỏ. Error cũng phải vừa frame.

### 8.3. Hội thoại, gửi tin và ACK

| Command | Payload request | Payload response | Event | Quyền/lỗi riêng; phân trang |
|---|---|---|---|---|
| CONVERSATION_LIST | {cursor?,limit?} | {items:C[],nextCursor} | Không | Chỉ membership hiện tại; snapshot theo 8.2. DIRECT chưa từng có message không nằm trong danh sách của cả hai bên. DIRECT từng có message vẫn được giữ dù actor đã xóa/clear hoặc tin đã thu hồi; GROUP mới chưa có tin vẫn được giữ |
| CONVERSATION_OPEN_DIRECT | {targetId} | {conversation:C,created:boolean,temporary:boolean} | Không bắt buộc | temporary=true khi DIRECT chưa từng có message: client mở khung tạm, chuyển đi thì ẩn, gửi/nhận tin đầu tiên mới đưa vào danh sách. DB vẫn giữ cặp DIRECT để mở lại cùng ID. Actor khác target; hội thoại cũ mở theo membership, không đòi còn bạn/không block/peer ACTIVE. Tạo mới cần hai account ACTIVE, là bạn, không block hai chiều. NOT_FOUND/FORBIDDEN; dữ liệu cặp DIRECT trùng/hỏng: CONFLICT. Không phân trang |
| MESSAGE_SEND | {conversationId,content} | {message:M} | NEW_MESSAGE {message:M} | Actor ACTIVE, membership hiện tại. DIRECT kiểm tra lại hai account ACTIVE, là bạn, không block hai chiều; GROUP không cấm gửi chỉ vì block giữa thành viên. Content không trắng, vừa frame. NOT_FOUND/FORBIDDEN/INVALID_REQUEST. Không phân trang |
| MESSAGE_MARK_DELIVERED | {conversationId,messageIds:[...]} | {receipts:R[]} | RECEIPT_UPDATED {receipts:R[]} | Chỉ receipt actor, đúng hội thoại, tin đủ quyền tiếp nhận; tối đa 20 ID khác nhau, vẫn kiểm tra ngân sách frame. NOT_FOUND/FORBIDDEN. Không phân trang; batch atomic |
| MESSAGE_MARK_READ | {conversationId,messageIds:[...]} | {receipts:R[]} | RECEIPT_UPDATED {receipts:R[]} | Chỉ tin thực sự hiển thị/được đọc; ACK read cũng xác nhận tiếp nhận, điền delivered_at nếu thiếu trong cùng transaction. Tối đa 20 ID, batch atomic; không phân trang |

MESSAGE_SEND ghi message, receipts SENT cho từng thành viên hiện tại khác tác giả và cập nhật
hội thoại trong một transaction. Người nhận offline không cản gửi. NEW_MESSAGE gửi tới mọi phiên
người nhận và các phiên khác của người gửi; phiên gửi dùng response để cập nhật. Deduplicate theo messageId.

**Cập nhật mốc 3 theo Trang (04/12/2026): delivered_at chỉ ghi sau ACK rõ ràng của client (DELIVERED hoặc READ).**
Socket write, NEW_MESSAGE, LOGIN, đọc MESSAGE_LIST, heartbeat hoặc sự kiện online không ghi delivered_at.
MARK_READ chỉ do controller/UI gọi khi tin thực sự được hiển thị/đọc; nếu delivered_at còn null,
server điền delivered_at trước/cùng read_at trong cùng transaction, giữ SQL read_requires_delivery.
Đây là thay đổi được Trang yêu cầu tại mốc 3, thay quy tắc trước đó bắt buộc hai request ACK nối tiếp.
ACK lặp an toàn, giữ timestamp đầu, không đổi READ về DELIVERED; không tạo receipt nếu trước đó không có.
Validate toàn batch rồi mới ghi, dùng thời gian server. Khi không có thay đổi không bắt buộc phát event lặp.

RECEIPT_UPDATED chỉ chứa receipt của tác giả đích (tới mọi phiên tác giả), hoặc receipt của chính
người ACK (tới các phiên người nhận để cập nhật unread). Không broadcast receipt của mọi người cho nhóm.

### 8.4. MESSAGE_LIST — hai chế độ loại trừ nhau

#### A. Lịch sử của một hội thoại

Payload:

```json
{"conversationId":5,"beforeCursor":null,"limit":20}
```

Response payload (ví dụ trang cuối):

```json
{"messages":[],"nextCursor":null,"receipts":[],"receiptsNextCursor":null}
```

- Bắt buộc conversationId; pendingDelivery phải vắng mặt hoặc false. Chỉ thành viên hiện tại.
  Lọc message_deletions của actor, created_at <= cleared_before; giữ placeholder thu hồi.
  Không giới hạn theo joined_at sau khi được thêm lại. NOT_FOUND/FORBIDDEN khi không có quyền.
- messages sắp mới nhất trước theo 8.2; không trả group_events trong mảng này. Không tự ghi receipt.
- Đọc receipt riêng bằng cùng lệnh với `{conversationId,receiptsMessageId,receiptsCursor?,limit?}`;
  không kèm beforeCursor, không trả messages (mảng rỗng, nextCursor:null). Tác giả tin mới có quyền;
  receiptsMessageId phải thuộc conversationId. Phân trang R theo recipientId, receiptsNextCursor độc lập.
  Lượt lịch sử thường không kèm receiptsMessageId trả receipts:[],receiptsNextCursor:null.

#### B. Tin pending trên mọi hội thoại của actor

Payload:

```json
{"pendingDelivery":true,"cursor":null,"limit":20}
```

Response payload (ví dụ trang cuối):

```json
{"pendingDelivery":true,"messages":[],"nextCursor":null}
```

- Không có conversationId, beforeCursor, receiptsMessageId hoặc receiptsCursor. Trộn hai chế độ
  trả INVALID_REQUEST; thiếu conversationId khi pendingDelivery không true cũng INVALID_REQUEST.
- Join receipt có recipient_id=actor và delivered_at IS NULL với messages, membership hiện tại;
  áp dụng cùng bộ lọc hiển thị/xóa riêng/cleared_before/placeholder như lịch sử. Không phát nội dung gốc
  đã thu hồi. Mỗi M mang conversationId nên một trang có thể chứa nhiều hội thoại.
- Chỉ trả receipt đã tồn tại, không tạo hồi tố cho tin gửi lúc actor không thuộc nhóm.
  Sắp cũ nhất trước; keyset bảo đảm ACK xóa item khỏi pending không làm lệch trang kế tiếp.
  Cursor không được tái dùng qua logout/login. Mỗi trang kiểm tra lại quyền/trạng thái hiện tại.
- Không event do chính lệnh đọc; client tự xử lý các M nhận được giống NEW_MESSAGE rồi ACK.
  Lỗi chung theo 8.1 và lỗi item quá lớn theo 8.2.

### 8.5. Tự động sync offline sau LOGIN và nhiều phiên

1. Runtime đăng ký listener nhận đầy đủ payload trước LOGIN. LOGIN thành công và snapshot user
   đã được lưu thì **tự khởi chạy worker sync pendingDelivery**; không đợi MainFrame/ChatPanel được mở,
   không đợi người dùng chọn hội thoại, không chạy vòng mạng trên Swing EDT. WHOAMI không tự tạo lượt LOGIN mới.
2. Worker đọc trang pending, tiếp nhận vào trạng thái ứng dụng theo messageId, gửi MARK_DELIVERED
   theo từng conversationId/batch <=20, rồi đọc nextCursor đến hết. Chỉ nhận raw socket chưa đủ để ACK.
   Nếu UI chưa tạo, runtime giữ dữ liệu để UI nhận sau. Nếu tiếp nhận thất bại thì không ACK.
3. NEW_MESSAGE live có thể xen response/backlog; dùng cùng đầu tiếp nhận/dedup và ACK. Đã có tin trong
   cache vẫn có thể ACK lặp an toàn. Không đánh dấu read chỉ vì sync chạy nền hoặc cửa sổ đang đóng.
4. Sau lượt keyset, tự kiểm tra lại pending từ cursor:null; nếu có tin commit muộn thì tiếp tục xử lý.
   Duy trì kiểm tra pending nền định kỳ 10 giây khi phiên còn hợp lệ, chỉ một lượt sync mỗi phiên tại một thời điểm,
   để bù event gửi lỗi/race đăng nhập. Đây là đọc/ACK lặp an toàn, không phải retry MESSAGE_SEND/GROUP mutation.
   Lỗi dữ liệu CONFLICT quá lớn dừng vòng tự retry của lượt sync, hiện lỗi; không âm thầm bỏ qua tin.
5. Mỗi LOGIN/mỗi phiên mới có lượt sync riêng. Receipt theo tài khoản, không theo connection:
   một phiên ACK làm tài khoản DELIVERED/READ; mọi phiên đang online vẫn nhận live event.
   Phiên mới tải lịch sử/unread riêng, không coi pending là bản sao đầy đủ mọi tin đã giao cho phiên khác.
6. Mất kết nối/logout/thay State hủy sync/timer, bỏ callback của phiên cũ; login lại bắt đầu cursor:null.
   Đóng một phiên không làm tài khoản offline nếu còn phiên khác; giữ cơ chế SessionManager của Vy.
7. Đây là mô hình giao ít nhất một lần trong phạm vi tin còn quyền xem, không hứa event đúng một lần.
   Không tự gửi lại mutation khi response mất. Server không tự replay backlog trong LoginService,
   không đưa backlog vào response LOGIN, không thêm hook TLS sau response chỉ để sync offline.

### 8.6. Nhóm Phase 1

| Command | Payload | Response | GroupEvent lưu cùng transaction | Quyền/lỗi riêng |
|---|---|---|---|---|
| GROUP_CREATE | {name,memberIds:[...]} | {group:G} | CREATED | Actor ACTIVE; ít nhất một người khác, ID không trùng; target tồn tại ACTIVE, không block hai chiều với creator. Creator ADMIN. INVALID_REQUEST/NOT_FOUND/FORBIDDEN |
| GROUP_GET | {conversationId,membersCursor?,eventsCursor?,limit?} | {group:G,members:Member[],membersNextCursor,events:GroupEvent[],eventsNextCursor} | Không | Thành viên hiện tại, GROUP; NOT_FOUND/FORBIDDEN; hai mảng phân trang độc lập theo 8.2 |
| GROUP_RENAME | {conversationId,name} | {group:G} | RENAMED | ADMIN nhóm; tên trim không trắng, <=150 code point; NOT_FOUND/FORBIDDEN/INVALID_REQUEST |
| GROUP_ADD_MEMBER | {conversationId,targetId} | {group:G} | MEMBER_ADDED | ADMIN; target ACTIVE, chưa là thành viên hiện tại, không block hai chiều với người thêm; không cần là bạn. NOT_FOUND/FORBIDDEN/CONFLICT |
| GROUP_REMOVE_MEMBER | {conversationId,targetId} | {group:G} | MEMBER_REMOVED | ADMIN chỉ xóa MEMBER khác mình; không xóa admin khác. NOT_FOUND/FORBIDDEN/CONFLICT |
| GROUP_ASSIGN_ADMIN | {conversationId,targetId} | {group:G} | ADMIN_ASSIGNED | ADMIN; target MEMBER hiện tại ACTIVE; tổng admin sau ghi <=3. NOT_FOUND/FORBIDDEN/CONFLICT |
| GROUP_REMOVE_ADMIN | {conversationId} | {group:G} | ADMIN_REMOVED | Chỉ tự hạ quyền, phải còn admin khác. FORBIDDEN/CONFLICT |
| GROUP_TRANSFER_ADMIN | {conversationId,targetId} | {group:G} | ADMIN_TRANSFERRED | Actor ADMIN, target MEMBER hiện tại ACTIVE; hạ/nâng đồng thời, tổng admin không tăng. NOT_FOUND/FORBIDDEN/CONFLICT |
| GROUP_LEAVE | {conversationId,successorId?} | {conversationId,left:true} | MEMBER_LEFT; thêm ADMIN_TRANSFERRED nếu chuyển quyền | MEMBER được rời; admin cuối cần successor hợp lệ; chặn người cuối rời. Chuyển quyền/rời atomic. NOT_FOUND/FORBIDDEN/CONFLICT |

Mọi mutation nhóm không phân trang, input/response vẫn phải vừa frame. Dùng left_at để rời/xóa;
thêm lại kích hoạt dòng cũ và giữ cleared_before, không tạo receipt ngược thời gian. Nhóm một người
vẫn tồn tại với ADMIN, không tự xóa nhóm. Đếm admin/member theo left_at IS NULL, kể cả account LOCKED.

GROUP_GET: lần đầu bỏ hai trường cursor để bắt đầu cả hai mảng. Trang tiếp theo gửi từng
cursor đã trả; trường cursor được gửi rõ `null` nghĩa là không đọc tiếp mảng đó (đã hết).
Nhờ vậy một mảng đã hết không khởi động lại trong lúc mảng còn lại tiếp tục. Cursor ràng buộc
phiên, nhóm, loại mảng; hết hạn sau 5 phút thì tải lại từ đầu. Hai mảng dùng chung ngân sách
frame và được phục vụ luân phiên, không nhúng toàn bộ thành viên vào response mutation.

Sau commit phát GROUP_UPDATED `{conversationId,eventId,eventType,targetId}` (targetId có thể null)
tới hợp của các thành viên trước/sau thay đổi, gồm người bị xóa/rời để đóng màn hình và hủy truy cập.
Nếu một thao tác tạo nhiều GroupEvent, phát thông báo tương ứng từng event. Đây là tín hiệu tải lại,
không chứa toàn bộ thành viên/lịch sử. GroupEvent không có receipt, không tìm/thu hồi/báo spam như message;
lọc cleared_before khi đọc bằng GROUP_GET.

### 8.7. Transaction, khóa cạnh tranh và đối chiếu SQL

**DIRECT — cơ chế Phase 1 trên schema hiện có:** trong một transaction PostgreSQL READ COMMITTED,
khóa hai dòng users bằng SELECT ... FOR UPDATE theo ID tăng dần (min rồi max), sau khi đã khóa
mới tìm lại DIRECT của cặp. Có một thì tái sử dụng; chưa có mới kiểm tra social/ACTIVE và tạo
conversation + hai memberships. Mọi đường tạo DIRECT phải đi cùng giao thức khóa; không dùng
khóa Java/kiểm tra trước transaction để bảo đảm duy nhất. Hai request A→B/B→A được tuần tự hóa.
Nếu có nhiều DIRECT cũ cho cặp, trả CONFLICT và báo cần xử lý dữ liệu, không tự gộp/xóa.

SQL hiện chỉ có UNIQUE(conversation_id,user_id), **chưa có unique cho cặp DIRECT**. Lớp bảo vệ
bổ sung dự kiến khi làm migration TV2 là bảng ánh xạ `direct_conversation_pairs` có
PRIMARY KEY(user_low,user_high), CHECK(user_low<user_high), UNIQUE(conversation_id), FK tới users
và conversations; backfill sau khi kiểm tra trùng. Khi có migration, insert mapping cùng transaction;
vi phạm unique phải rollback rồi đọc lại cặp trong transaction mới, không tiếp tục transaction đã lỗi.
Mapping không tự bảo đảm type DIRECT/đúng hai membership, service vẫn kiểm tra invariant này.
Đây là phương án migration để Thành review, chưa tồn tại trong script 02 và chưa được áp dụng lượt tài liệu này.
Khóa users là cơ chế bắt buộc triển khai trước, không chờ migration mới làm các handler TV2 khác.

**Giới hạn ba Group Admin:** mọi mutation membership/quyền, leave/transfer và gửi tin nhóm khóa
dòng conversations tương ứng FOR UPDATE trước khi đọc lại membership/count rồi ghi. Sau khóa,
ASSIGN đếm admin hiện tại; nếu đã 3 trả CONFLICT. Hai ASSIGN khi đang có 2 admin chỉ một request
thành công; request sau đọc count=3. REMOVE/LEAVE giữ >=1 admin; TRANSFER hạ/nâng trong cùng
transaction và không tăng count. Ghi GroupEvent cùng transaction. Không dùng COUNT trước khóa.
UNIQUE membership không bảo đảm giới hạn đếm, và PostgreSQL CHECK thường không kiểm tra tổng các dòng;
không tuyên bố SQL hiện đã cưỡng chế giới hạn này. Trigger khóa parent là lớp bảo vệ bổ sung nếu sau này
có writer ngoài service; không cần thêm vai trò chủ nhóm hay tự tạo trigger trong lượt này.

Trong cùng ServerApp, EventRouter còn tuần tự hóa mutation nhóm và MESSAGE_SEND theo hội thoại
tới hết fan-out sau commit: xóa/rời không vượt lên trước việc phát một tin đã commit trước đó.
Khóa này chỉ giữ thứ tự gửi event trong server, không thay khóa PostgreSQL bảo vệ số Admin/quyền;
không giữ transaction DB trong lúc ghi socket. GROUP_UPDATED gửi cho người vừa mất quyền chỉ là
tín hiệu ID/loại thay đổi, không mang tên nhóm, danh sách thành viên hay nội dung lịch sử.

**Thứ tự khóa chung:** nếu cần users, khóa toàn bộ các account liên quan theo ID tăng dần trước,
rồi conversations theo ID tăng dần, rồi membership/receipt. Không giữ khóa conversation rồi mới
xin khóa users. DIRECT send cũng dùng khóa cặp account để tránh race với block/hủy bạn; group
mutation kiểm tra target ACTIVE/block trong cùng transaction. Cần dùng cùng giao thức khóa account
với FriendService của Vy. Dữ liệu quyền được kiểm tra lại sau khóa; không giữ transaction khi ghi socket.

| Schema/contract hiện có | Áp dụng V2 / việc cần làm khi triển khai |
|---|---|
| messages + message_receipts PK(message_id,recipient_id), read_requires_delivery | Giữ schema; chỉ ACK client ghi timestamp, READ điền delivered nếu thiếu; socket push không ghi receipt |
| Index receipt undelivered/unread | Dùng cho pending/đếm unread; quyền xem vẫn lọc membership/deletion/cleared_before |
| left_at, cleared_before, UNIQUE membership | Giữ dòng sau rời, kích hoạt lại; không lọc lịch sử theo joined_at; không tạo receipt hồi tố |
| group_events tách messages, event_type đã có | Dùng các loại hiện hữu, ghi cùng transaction nhóm, không tạo SYSTEM message |
| name VARCHAR(150), content TEXT | Giữ giới hạn tên; TEXT không bảo đảm vừa JSON, service phải kiểm tra frame trước commit |
| Không unique cặp DIRECT/không giới hạn count admin trong SQL | Khóa DB theo mô tả trên; migration cặp DIRECT là review riêng, không nói đã có constraint |

### 8.8. Điểm phối hợp review và thứ tự tiếp tục TV2

| Chủ sở hữu / file | Review tích hợp tối thiểu dự kiến; lượt này chưa sửa code |
|---|---|
| Thành — common/protocol, docs/PROTOCOL_V2.md | DTO/cursor, hai chế độ MESSAGE_LIST, phân trang receipt, event cụ thể TV2; chưa cần mã lệnh mới |
| Thành/Vy — server/app/Phase1Application.java | Gọi hàm đăng ký handler TV2 bằng registerAuthenticated, truyền event sink và account validator; giữ auth/social |
| Thành — server/app/ServerApp.java | Đăng ký entity TV2 trước HibernateUtil.init; tái sử dụng eventSink(server::sendEventToUser) |
| Vy — user/net/ClientRuntime.java | Thêm listener có payload và worker tự sync sau LOGIN, định kỳ/hủy theo State; giữ listener tên event, heartbeat, helper offset social hiện tại; chat dùng helper cursor riêng |
| Vy — user/bus/AccountBUS.java, user/gui/account/LoginFrame.java | Bảo đảm LOGIN thành công kích hoạt sync runtime, kể cả chưa mở chat; ưu tiên hook runtime, giữ SwingWorker/Navigator, không chờ sync trên EDT |
| Vy — FriendService và DAO social | Thống nhất khóa users tăng dần với mở/gửi DIRECT và thêm nhóm; TV2 chỉ đọc social, không ghi quan hệ thay Vy |
| Thành/Vy — TlsChatServer, RequestContext, SessionManager | Tái sử dụng API event hiện có, không cần hook replay LOGIN hoặc đổi heartbeat; không ghi đè onRemoval đang cập nhật offline |
| Thành — review migration SQL TV2 dự kiến | Mapping unique cặp DIRECT/backfill/trùng dữ liệu; SQL chưa sửa, không tự gộp dữ liệu |

Các điểm review là ranh giới tích hợp, không phải yêu cầu dừng toàn bộ TV2 để chờ phản hồi.
Tiếp tục phần TV2 độc lập theo thứ tự: entity/repository + transaction/khóa → đọc/mở hội thoại,
MESSAGE_LIST hai chế độ → gửi/receipt/EventRouter → sync runtime/ACK → nhóm và group_events →
GUI nền → kiểm tra PostgreSQL + TLS hai client, offline tự sync, nhiều phiên, cạnh tranh DIRECT/admin,
phân trang/frame có escape và lỗi dữ liệu quá lớn. Không commit/push hoặc sửa DAO client thành truy cập DB.

---

## 9. TV3 Phase 1 — Admin (A01, A02, A04–A09), Spam & LLM

Tất cả lệnh `ADMIN_*` đều đăng ký mức `ADMIN` trong `Dispatcher` và kiểm tra lại vai trò `UserRole.ADMIN` + `ACTIVE` trực tiếp từ PostgreSQL (`NFR-12`). Các lệnh danh sách đều hỗ trợ `offset` / `limit` và trả `nextOffset` (`-1` khi hết trang) để giữ frame dưới 8192 ký tự.

### A01 — Quản lý người dùng (`AdminUserService`)
- `ADMIN_USER_LIST`: `{query?, field?: ALL|FULL_NAME|USERNAME, status?: ALL|ACTIVE|LOCKED, sort?: CREATED_DESC|CREATED_ASC|NAME_ASC|NAME_DESC|USERNAME_ASC, offset?, limit?}` → `{users, total, activeCount, lockedCount, offset, nextOffset}`.
- `ADMIN_USER_CREATE`: `{username, fullName, email, password, address?, birthDate?, gender?, role?}` → `{user}` (mật khẩu băm BCrypt cost 12; trùng username/email trả `DUPLICATE_USERNAME` / `DUPLICATE_EMAIL`).
- `ADMIN_USER_UPDATE`: `{userId, fullName, email, address?, birthDate?, gender?}` → `{user}`.
- `ADMIN_USER_DELETE`: `{userId}` → `{deleted:true, userId}` (chặn tự xóa hoặc xóa admin cuối; đẩy `ACCOUNT_LOCKED` và thu hồi phiên).
- `ADMIN_USER_SET_STATUS`: `{userId, status: ACTIVE|LOCKED}` → `{user}` (khi `LOCKED`, đặt `is_online=false`, đẩy `ACCOUNT_LOCKED` và thu hồi phiên).
- `ADMIN_USER_RESET_PASSWORD`: `{userId, newPassword}` → `{updated:true, user}` (kiểm tra độ mạnh, băm BCrypt cost 12).
- `ADMIN_USER_FRIENDS`: `{userId, offset?, limit?}` → `{friends, total, nextOffset}`.
- `ADMIN_USER_LOGIN_HISTORY`: `{userId, offset?, limit?}` → `{histories, total, nextOffset}`.

### A02 — Nhật ký đăng nhập (`AdminUserService`)
- `ADMIN_LOGIN_HISTORY_LIST`: `{query?, fromDate?, toDate?, sort?: TIME_DESC|TIME_ASC, offset?, limit?}` → `{histories, total, offset, nextOffset}`.

### U12 & A04 — Báo cáo Spam (`SpamService`)
- `SPAM_REPORT_CREATE` *(Authenticated)*: `{reportedUserId, messageId?, reason}` → `{report}`. `reporterId` luôn lấy từ phiên; chặn tự báo cáo (`INVALID_REQUEST`) và báo trùng khi đang `PENDING` (`CONFLICT`); không tự động khóa.
  Phase 2 (16/12/2026): nếu có `messageId`, server kiểm tra trong cùng transaction với lệnh ghi báo cáo. Tin nhắn chỉ được nhận khi nằm trong cuộc trò chuyện mà người báo cáo đang là thành viên (`left_at IS NULL`) và do chính `reportedUserId` gửi.
  Tin nhắn không tồn tại hoặc nằm ngoài các cuộc trò chuyện của người báo cáo đều trả cùng lỗi `NOT_FOUND` "Không tìm thấy tin nhắn đính kèm." để không lộ cuộc trò chuyện khác.
  Tin nhắn người báo cáo xem được nhưng do người khác gửi trả `INVALID_REQUEST` "Tin nhắn đính kèm không phải của người bị báo cáo.". Hộp thoại báo cáo của app User hiển thị nguyên văn các thông báo này.
- `ADMIN_SPAM_LIST`: `{userField?: REPORTED|REPORTER, username?, fromDate?, toDate?, status?: ALL|PENDING|RESOLVED, sort?: NEWEST|OLDEST|REPORTED_AZ|REPORTED_ZA|REPORTER_AZ|REPORTER_ZA, offset?, limit?}` → `{reports, total, pendingCount, resolvedCount, offset, nextOffset}`.
- `ADMIN_SPAM_DETAIL`: `{reportId}` → `{detail}` (kèm `reporter`, `reportedUser`, `evidenceMessage?`).
  `evidenceMessage`: `{id, content, createdAt, senderId, senderUsername, senderFullName}`. Người gửi là người gửi thật của tin nhắn (dữ liệu cũ có thể khác `reportedUser`); A04 hiển thị người gửi này thay vì mặc định là người bị báo cáo.
- `ADMIN_SPAM_LOCK_USER`: `{reportId}` → `{reportId, lockedUserId, status:"RESOLVED", userLocked:true}` (chạy nguyên tử trong 1 transaction: khóa user + đóng báo cáo, rồi đẩy `ACCOUNT_LOCKED` và thu hồi phiên).
- `ADMIN_SPAM_DISMISS`: `{reportId}` → `{reportId, status:"RESOLVED", userLocked:false}`.

### A05–A09 — Thống kê & Biểu đồ (`StatisticsService`)
- `ADMIN_STATS_NEW_REGISTRATIONS`: `{fromDate?, toDate?, name?, sort?: CREATED_NEWEST|CREATED_OLDEST|NAME_AZ|NAME_ZA, offset?, limit?}` → `{users, total, offset, nextOffset}`.
  Phase 2 (09/12/2026): `fromDate`/`toDate` dạng `yyyy-MM-dd`, tính trọn ngày theo giờ Việt Nam và lọc bằng index `created_at`.
  `name` tối đa 200 ký tự, khớp chuỗi con literal trên họ tên hoặc username, bỏ dấu/hoa thường (đ/Đ thành d).
  Lọc và sắp xếp toàn bộ trước khi phân trang (tên theo Collator vi-VN, ID làm tiêu chí phụ) nên `total` giống nhau ở mọi trang.
  Sai `sort`, `name` quá dài, ngày sai định dạng hoặc `fromDate > toDate` trả `INVALID_REQUEST`.
- `ADMIN_STATS_MONTHLY_REGISTRATIONS`: `{year?}` → `{year, months[12], total, availableYears}`.
  Năm 2000–2100; tháng tính theo giờ Việt Nam bằng khoảng `[01/01, 01/01 năm sau)`, tháng không có ai trả 0.
  `availableYears` là dải năm liên tục từ năm đăng ký sớm nhất tới muộn nhất, luôn có năm hiện tại.
  App Admin gọi hai lệnh này ngoài EDT, khóa nút khi đang tải, chỉ áp dụng kết quả lần tải mới nhất và báo lỗi thay vì treo giao diện.
- `ADMIN_STATS_FRIENDS`: `{name?, operator?: ALL|EQUAL|LESS|GREATER, value?, sort?, offset?, limit?}` → `{items:[{userId, username, fullName, createdAt, directFriends, friendsOfFriends}], total, offset, nextOffset}`.
- `ADMIN_STATS_ACTIVITY`: `{fromDate?, toDate?, name?, operator?, value?, sort?, offset?, limit?}` → `{items:[{userId, username, fullName, createdAt, appOpens, directChatPartners, groupsChatted}], total, offset, nextOffset}`.
- `ADMIN_STATS_MONTHLY_ACTIVITY`: `{year?}` → `{year, months[12], monthlyOpens[12], yearlyActiveUsers, availableYears}`.

### U12 — Gợi ý tin nhắn AI (`LlmService`)
- `LLM_REWRITE` *(Authenticated)*: `{draft, tone?: POLITE|FRIENDLY|CONCISE}` → `{suggestion, tone, mode: LIVE_API|FALLBACK_NO_API_KEY, provider}`. API key đọc từ `config.properties` (`llm.apiKey`).

## 10. TV2 Phase 2 — A03 chỉ đọc (08/12/2026)

Hai lệnh dưới đây chỉ đăng ký bằng `registerAdmin`; service kiểm tra lại tài khoản
ACTIVE và vai trò hệ thống ADMIN trong PostgreSQL mỗi request. GroupRole.ADMIN không
cấp quyền này. Không nhận actorId/role từ payload và không trả nội dung chat.

| Command | Payload | Response |
|---|---|---|
| ADMIN_GROUP_LIST | `{query?:string,fromDate?:YYYY-MM-DD,toDate?:YYYY-MM-DD,sort?:CREATED_NEWEST|CREATED_OLDEST|NAME_AZ|NAME_ZA,cursor?:string,limit?:number}` | `{groups:AG[],total:number,nextCursor:string|null}` |
| ADMIN_GROUP_DETAIL | `{groupId:number,query?:string,adminsOnly?:boolean,cursor?:string,limit?:number}` | `{group:AG,members:AM[],total:number,nextCursor:string|null}` |

`ADMIN_GROUP_LIST` lọc ngày tạo nhóm theo `Asia/Ho_Chi_Minh`: từ đầu `fromDate`
đến trước đầu ngày kế tiếp `toDate` (bao gồm cả hai ngày trên GUI). Có thể bỏ một
hoặc cả hai đầu. Ngày kết hợp AND với tên nhóm, áp dụng trước sort/phân trang trên
toàn bộ kết quả. Ngày sai hoặc từ ngày sau đến ngày trả `INVALID_REQUEST`.
Cursor gắn cả hai bộ lọc ngày; đổi ngày phải tải lại từ trang đầu.

AG = `{id,name,createdAt,encrypted,memberCount,adminCount}`; AM =
`{id,fullName,username,role:ADMIN|MEMBER,status:ACTIVE|LOCKED}`. Ngày giờ ISO có múi giờ.
Chỉ truy vấn GROUP; count lấy membership `left_at IS NULL`, kể cả account LOCKED.
Count trong AG luôn là tổng hiện tại, không bị bộ lọc tên/tab thu hẹp; total là số
kết quả sau lọc. A03 không có mutation hoặc quyền đọc tin nhắn.

Query tối đa 200 ký tự, trim, tìm chuỗi con literal, bỏ dấu/hoa thường (đ/Đ thành d), tương thích GUI V1.
Danh sách lọc/sắp xếp toàn bộ tại server trước phân trang: tên dùng Collator vi-VN;
ngày tạo mặc định mới nhất hoặc cũ nhất; mọi kiểu đều dùng ID tăng dần làm tiêu chí phụ.
Thành viên lọc theo fullName/username, tab adminsOnly chỉ ADMIN; ADMIN trước MEMBER,
sau đó tên vi-VN và ID tăng dần. Không có bộ lọc hoặc kiểu sort mới ngoài GUI hiện có.

Trang đầu tạo snapshot metadata trong transaction REPEATABLE READ; cursor opaque có
TTL 5 phút, ràng buộc user/connection/command và toàn bộ query/sort/groupId/adminsOnly.
Trang tiếp theo giữ bộ lọc, có thể đổi limit. Mỗi request vẫn kiểm tra lại System Admin.
Refresh bắt đầu snapshot mới; snapshot cũ không biểu diễn thay đổi DB sau trang đầu.
limit mặc định 15, từ 1 đến 50. Ngân sách tính cả envelope response 8192 ký tự: giảm số
item khi cần, không cắt dữ liệu. Một item không vừa trả CONFLICT; không tạo trang rỗng
còn cursor hoặc âm thầm bỏ item. Cursor hết hạn/bị thu hồi cache trả CONFLICT để tải lại.

Lỗi: UNAUTHENTICATED/FORBIDDEN/LOCKED_ACCOUNT theo phiên và tài khoản; INVALID_REQUEST
cho field sai kiểu/giới hạn/sort/cursor sai phạm vi; NOT_FOUND cho groupId không tồn tại
hoặc không phải GROUP; CONFLICT cho cursor hết hạn hoặc metadata không vừa frame.
Không phát event mới. GUI refresh theo thao tác hiện có; mạng ngoài EDT, kết quả chỉ
áp dụng cho request/màn hình/phiên hiện hành. V2 không fallback mock khi lỗi.

## 11. TV2 Phase 2 — U10 xóa/thu hồi/lịch sử (08/12/2026)

Chỉ registerAuthenticated; actor từ session, ACTIVE và membership hiện tại mỗi lần gọi.
Group Admin không được thu hồi tin của người khác; không cần còn bạn/không block để xóa.

| Command | Payload | Response | Event sau commit |
|---|---|---|---|
| MESSAGE_DELETE_FOR_ME | `{conversationId,messageIds:[1..20 ID khác nhau]}` | `{conversationId,messageIds}` | MESSAGES_DELETED cùng payload, chỉ các phiên actor |
| MESSAGE_RECALL | `{conversationId,messageIds:[1..20 ID khác nhau]}` | `{conversationId,messageIds}` | MESSAGE_RECALLED cùng payload, các phiên thành viên hiện tại |
| CONVERSATION_CLEAR_HISTORY | `{conversationId,operationId:UUID}` | `{conversationId,operationId,clearedBefore:ISO-offset}` | HISTORY_CLEARED cùng payload, chỉ các phiên actor |

Mỗi batch atomic: xác thực tất cả ID thuộc hội thoại và quyền tác giả (recall) rồi mới ghi;
một ID lỗi hoặc response/event vượt frame 8192 ký tự làm rollback toàn batch. Xóa riêng
INSERT message_deletions ON CONFLICT DO NOTHING; recall giữ recalled_at/recalled_by đầu tiên.
Cho phép xóa/recall lại tin đã bị actor ẩn để retry an toàn; recall không có giới hạn tuổi tin.
Lỗi INVALID_REQUEST (kiểu/ID/batch/UUID), NOT_FOUND (hội thoại/tin không tồn tại trong scope),
FORBIDDEN (không là thành viên/không là tác giả), LOCKED_ACCOUNT/UNAUTHENTICATED;
CONFLICT khi cùng operationId được dùng cho hội thoại khác. Không tự retry mutation.

Clear yêu cầu migration cộng thêm `script/07_chat_clear_operations.sql` trên DB đã có,
không chạy lại seed hay 00–90. Biên nhận PK(actor_id,operation_id) giữ bền qua reconnect/restart;
không tự hết hạn. Trong transaction: khóa actor, conversation, membership; kiểm biên nhận.
Nếu đã có, trả nguyên cutoff đầu tiên; nếu chưa, ghi clock_timestamp() vào biên nhận và
nâng cleared_before bằng greatest. Gọi lại cùng operationId tuyệt đối không nâng cutoff.
Client giữ operationId của lần xác nhận bị timeout để nút thử lại dùng lại; một lần xóa mới
sau khi đã biết thành công dùng UUID mới. Sau khi đóng app, muốn retry request cũ phải giữ
UUID cũ; không coi một thao tác mới với UUID mới là retry của thao tác cũ.

Gửi tin và ghi group_event dùng thời gian lớn hơn mọi cleared_before của hội thoại ít nhất
1 microsecond, cùng khóa conversation, để tin/sự kiện được tạo sau clear không bị ẩn kể cả
đồng hồ trả cùng timestamp. Thứ tự khóa users tăng dần → conversation → membership/messages.
Clear chỉ ẩn message/group_events trước hoặc bằng cutoff của actor, giữ receipts/dữ liệu bên khác.

Giữ content gốc trong DB: SpamRepository của Thành đang đọc content làm evidenceMessage.
Không đổi nghiệp vụ/quyền spam. Ngoại lệ evidence Admin này không phải API lịch sử chat.
Lịch sử/pending/preview dùng placeholder khi recalled_at khác null; event recall không có
content. Packet đã đọc/ghi trước commit có thể đang trên đường truyền: client dùng event
để hủy snapshot đang tải, xóa toàn bộ lịch sử RAM của scope và tải lại, không ghép trang cũ.
Inbox runtime cũng loại tin bị xóa/clear và thay tin recall bằng placeholder; không tự đánh READ.
Khi mất event, mở lại/refresh hội thoại phải đọc lại toàn bộ phần lịch sử đã tải, không chỉ trang mới nhất.
U10 tìm kiếm chưa triển khai; đóng/vô hiệu kết quả UI cũ khi mutation, không giữ kết quả mẫu.

## 12. TV2 Phase 2 — tìm kiếm và nhảy tới tin (08/12/2026)

Tất cả registerAuthenticated, actor ACTIVE từ session. Bộ lọc F =
`{keyword?:string<=200,senderId?:positive,fromDate?:YYYY-MM-DD,toDate?:YYYY-MM-DD}`.
Keyword trim, chuỗi con literal (%, _ không là wildcard), so khớp Unicode lower(Locale.ROOT)
ở server Java để không phụ thuộc locale PostgreSQL (không tạo index nội dung), không phân biệt hoa thường,
phân biệt dấu. Các tiêu chí AND; ngày Asia/Ho_Chi_Minh, đầu ngày fromDate bao gồm,
đầu ngày sau toDate loại trừ. Sai ngày/from>to trả INVALID_REQUEST. Keyword trống
được phép nếu có sender/date; mọi tiêu chí trống không gửi search, GUI hướng dẫn nhập/chọn.

| Command | Payload | Response |
|---|---|---|
| MESSAGE_SEARCH | `{conversationId,...F,cursor?,limit?}` | `{messages:S[],nextCursor,encryptedExcluded:true}` |
| MESSAGE_SEARCH_ALL | `{...F,cursor?,limit?}` (không conversationId) | như trên |
| MESSAGE_SEARCH_SENDERS | `{conversationId?:positive,keyword?,fromDate?,toDate?,cursor?,limit?}` | `{senders:[{id,name,username,status}],nextCursor,encryptedExcluded:true}` |
| MESSAGE_CONTEXT | `{conversationId,messageId,beforeCursor?,afterCursor?,limit?}` | `{messages:M[],focusId,beforeCursor,afterCursor}` |

S là M (mục 8.1) cộng conversationTitle. Chỉ tìm tin actor hiện có quyền xem, không
xóa riêng, không trước/bằng cleared_before, chưa recall; không yêu cầu còn bạn/không block.
Sender facet dùng cùng keyword/date/scope nhưng không senderId; lấy tác giả có tin hợp lệ,
kể cả tác giả đã rời hoặc LOCKED. Sender sắp ID tăng dần; search (created_at,id) giảm dần.
Trang đầu chụp danh sách ID có thứ tự tại server; cursor opaque TTL 5 phút, ràng buộc
phiên/actor/command/toàn bộ bộ lọc; trang sau không thêm ID mới và kiểm lại visibility mỗi ID.
Không cache plaintext trong cursor. Refresh bắt đầu snapshot mới. Cursor hết hạn/thu hồi
cache trả CONFLICT; sai scope/phiên trả INVALID_REQUEST. limit mặc định 20, từ 1 đến 50.

Context kiểm lại focus mỗi request: bị xóa/clear/recall trả NOT_FOUND, mất membership
FORBIDDEN. Lần đầu trả focus và vùng lân cận, messages ASC; hai cursor là lịch sử trước/sau
vùng đã trả. Gửi tối đa một cursor mỗi request để mở rộng phía đó; trang mở rộng không bắt
buộc chứa focus nhưng focus vẫn phải hợp lệ. Cursor gắn cả focusId và direction. Tin lân cận
recall chỉ trả placeholder như lịch sử. GUI giữ chế độ context khi refresh, không thay bằng
trang mới nhất; cuộn/highlight đúng focus, không tự nhảy tới một tin thay thế.

Mỗi response <=8192 ký tự cả envelope/cursor/escape; bớt số item, không cắt nội dung,
không bỏ qua một item quá lớn: CONFLICT kèm messageId. Không có trang rỗng còn cursor.
NOT_FOUND/FORBIDDEN/LOCKED_ACCOUNT/UNAUTHENTICATED theo quyền; INVALID_REQUEST cho sai
kiểu/limit/tiêu chí; không mutation/event/ACK tự động từ search/context.

Đường này chỉ SERVER_PLAINTEXT: mọi nhóm encrypted bị loại khỏi search/facet, context
encrypted bị FORBIDDEN, kể cả seed legacy đang chứa plaintext. Mốc E2EE sẽ có tìm client
trên lịch sử đã giải mã, ghi rõ độ phủ; không tạo index plaintext hoặc gửi nội dung đã giải mã
lên server. Một kết quả cũ không còn hợp lệ phải báo ngắn và refresh kết quả.

## TV1 Phase 2 — U03 và trạng thái online/offline (05/12/2026)

Đặc tả trước khi triển khai; phạm vi Vy, không thay contract chat/nhóm/U12.

- `FORGOT_PASSWORD` (Public): `{email, checkOnly?: boolean}`. Với checkOnly=true, kiểm tra email
  tồn tại/ACTIVE và trả `{ready:true,email}`, không gửi thư/đổi mật khẩu. Mặc định checkOnly=false:
  gửi mật khẩu ngẫu nhiên mạnh qua SMTP STARTTLS, lưu BCrypt sau khi SMTP chấp nhận, trả `{sent:true,email}`.
  Không tin userId/role/password trong payload; không trả mật khẩu/hash. Chỉ gửi khi người dùng xác nhận.
  Email không hợp lệ → INVALID_REQUEST; không tồn tại → NOT_FOUND; bị khóa → LOCKED_ACCOUNT;
  SMTP lỗi/thiếu cấu hình → MAIL_UNAVAILABLE; quá số lần hoặc gửi lại quá nhanh → CONFLICT.
  Mỗi email có tối đa 3 lần thử/60s, sau gửi thành công chờ 60s; các request cùng tài khoản được tuần tự hóa.
  Lỗi SQL trước gửi hoặc SMTP từ chối/timeout giữ mật khẩu cũ. SMTP và DB không có transaction phân tán;
  nếu DB lỗi khi commit sau SMTP chấp nhận thì người dùng cần cấp lại. Sau thành công thu hồi phiên cũ.
- `USER_STATUS_CHANGED` (Event đã có): `{userId:number, online:boolean}`. Phát sau khi commit trạng thái
  khi mở phiên đầu tiên hoặc đóng phiên cuối cùng (logout, mất kết nối/heartbeat, thu hồi phiên).
  Người nhận là bạn bè hoặc peer DIRECT còn membership; loại cặp block hai chiều. Client refresh snapshot
  trên worker, không thực hiện mạng trên EDT; nhiều phiên cùng tài khoản không làm offline sớm.

## 14. TV2 — E2EE giới hạn GROUP_EPOCH_V1 (09/12/2026)

Đây không phải MLS, không có forward secrecy/PCS. Chỉ nhóm tạo mới qua API dưới đây;
không đổi nhãn/migrate nhóm legacy. Tối đa 6 tài khoản, một thiết bị/tài khoản;
không tự khôi phục khi mất kho khóa hoặc đăng nhập máy khác. Mặc định tắt điểm nối
server (`-Dchat.e2ee.enabled=true` chỉ dùng ở DB nghiệm thu cho tới khi đạt đủ tiêu chí).
Không dùng boolean `encrypted` làm bằng chứng nghiệm thu.

### 14.1. Thiết bị, trust và kho cục bộ

Device = `{userId,deviceId,signKey,wrapKey}`: UUID canonical; Ed25519 X.509 SPKI và
RSA-3072 X.509 SPKI dạng Base64 chuẩn. Fingerprint SHA-256 của encoding có domain
và độ dài cố định (EpochCrypto.deviceBytes). Mặc định client dùng TOFU: khóa hợp lệ
gặp lần đầu được ghi pin bền vững trong vault mã hóa trước khi trao/nhận khóa hoặc ACK.
Pin TOFU có trạng thái Chưa đối chiếu; không coi là đã xác minh danh tính. Người dùng
có thể đối chiếu fingerprint đầy đủ ngoài ứng dụng trong tab Bảo mật để nâng đúng
pin hiện có thành Đã xác minh. TOFU không chống server tráo khóa ở lần gặp đầu tiên.
Kho cũ chỉ có pins được giữ là đã xác minh thủ công; pins mới lưu riêng verifiedPins.
Thay khóa/thiết bị trả KEY_CHANGED, không tự thay pin. Đăng ký lặp cùng bộ khóa an toàn;
không có API thay khóa trong V2. Actor luôn lấy từ session ACTIVE.

Kho client mặc định Windows v2: JSON chỉ tồn tại trong RAM; AES-256-GCM với khóa
ngẫu nhiên 32 byte được bọc bởi DPAPI CurrentUser (JNA Platform 5.18.0), không dùng
machine scope, mật khẩu đăng nhập hoặc secret cố định trong code/config. File gồm
`v:2,protection:DPAPI_CURRENT_USER,binding,protectedKey,nonce,ciphertext`; binding
gắn deployment và account qua entropy DPAPI + AAD AES. `e2ee.server.id` là ID công
khai, ổn định, duy nhất cho một deployment; namespace thư mục là SHA-256 ID này,
tên file user-ID. Không đổi ID khi đã provision, không dùng chung ID giữa hai DB.
Ghi temp đã hạn chế ACL, force rồi ATOMIC_MOVE; khóa file ngăn hai process cùng mở.
Lỗi DPAPI/unlock/save dừng E2EE, không tái tạo kho hoặc fallback plaintext.
Kho v1 mật khẩu (PBKDF2-HMAC-SHA256 600000 vòng, salt 16 byte) chỉ dùng chuyển kho
cũ có xác nhận một lần: đối chiếu đúng device đã đăng ký rồi copy toàn bộ state
sang v2 chưa tồn tại; giữ nguyên file cũ, không đổi key/epoch/pin/counter/outbox/inbox.
Không lưu mật khẩu hoặc khóa mở kho dạng thường ở config/log/DB.
Chống đọc file không chống được malware/admin, swap/crash dump hoặc rollback toàn bộ
backup hợp lệ. Không hỗ trợ phục hồi tự động từ backup cũ để tiếp tục gửi.

### 14.2. Manifest và ciphertext

Manifest = `{groupId,epoch,previousHash,actorId,action,targetId,members,signature}`;
groupId UUID client sinh, CREATE epoch=1/previousHash rỗng; epoch sau tăng đúng 1,
previousHash là SHA-256 encoding manifest trước gồm chữ ký. action CREATE/ADD/REMOVE;
members tăng dần userId, mỗi phần tử `{userId,deviceId,fingerprint,wrappedKey}`.
CREATE cần 2–6 người; sau rời/xóa có thể còn một người, không được rời về 0.
wrappedKey là RSA-OAEP SHA-256/MGF1-SHA256 của khóa AES-256 ngẫu nhiên mới.
Client ký Ed25519 toàn manifest theo encoding domain/length-prefix EpochCrypto.
Action bổ sung LEAVE: actor là thiết bị CÒN LẠI, targetId là người xin rời.
Server kiểm chữ ký actor, registry snapshot, roster, quyền Admin và expected epoch.
Client kiểm chữ ký, fingerprint đã pin của các thiết bị và liên kết manifest trước
(thành viên mới bắt đầu từ manifest đầu tiên được cấp). Không cấp khóa epoch cũ hồi tố.

Cipher = `{v:1,groupId,epoch,messageId,senderId,deviceId,nonce,ciphertext,signature}`.
messageId UUID idempotency bền vững, nonce SecureRandom 12 byte; AES-256-GCM tag 128 bit.
AAD là encoding header domain/length-prefix; chữ ký Ed25519 bao trùm header, nonce và
ciphertext/tag. Giới hạn 100000 tin/epoch, plaintext UTF-8 tối đa 2048 byte; trước hết
phải đo packet JSON thực tế. Không tự cắt nội dung. Server lưu `E2EE1:` + JSON cipher
trong messages.content, chỉ xác minh header/chữ ký; không nhận plaintext hoặc khóa nhóm.
Retry cùng messageId phải gửi đúng cipher đã lưu; khác bytes trả CONFLICT.

Khi chạm 100000 tin/epoch, V2 **chặn gửi an toàn**, không tự xoay khóa giữ nguyên
roster (chưa có action đó), không tăng giới hạn và không gửi plaintext. Counter
client được lưu cùng kho; server kiểm count bền vững trước insert và trả
EPOCH_CONFLICT khi epoch đã đầy. Draft/outbox không bị tự mã hóa/gửi lại bằng khóa
mới. Đối chiếu candidate không xóa/reset giới hạn. Chỉ tiếp tục sau một thay đổi
membership hợp lệ có rotation theo contract, hoặc tạo nhóm mới theo quyết định
của người dùng/Admin; không tự thêm/xóa người để lách giới hạn.

### 14.3. Lệnh và transaction

| Lệnh | Payload | Response |
|---|---|---|
| E2EE_DEVICE_REGISTER | `{device,proof}` (proof Ed25519 trên deviceBytes) | `{device}` |
| E2EE_DEVICE_GET | `{userId}` | `{device}` |
| E2EE_GROUP_CREATE | `{name,manifest}` | `{conversationId,manifest}` |
| E2EE_GROUP_GET | `{groupId,epoch?}` | `{conversationId,manifest}` |
| E2EE_GROUP_ROTATE | `{manifest}` | `{conversationId,manifest}` |
| E2EE_MESSAGE_SEND | `{cipher}` | `{message:M}` (content là E2EE1 envelope) |

CREATE/ROTATE/SEND khóa users theo ID tăng dần trước conversation; PostgreSQL transaction
lưu membership + manifest + key capsules + group_events nguyên tử. Concurrent epoch dùng
row lock và UNIQUE(group,epoch); GROUP_ADD/REMOVE/LEAVE thường không được sửa membership
nhóm E2EE. Khi REMOVE: không xóa bản thân/Admin khác. GROUP_LEAVE của adapter GUI
chuyển thành yêu cầu E2EE_GROUP_LEAVE; không dùng GROUP_LEAVE thường để bỏ qua rotation.
Vẫn bảo vệ Admin cuối, xem luồng hai bước bên dưới.
UUID groupId unique giúp CREATE retry cùng manifest; khác nội dung trả CONFLICT.
Event sau commit: NEW_MESSAGE như hiện có nhưng chỉ chứa ciphertext;
E2EE_GROUP_UPDATED chỉ `{groupId,conversationId}` tới roster cũ/mới, kể cả người bị xóa.
GET yêu cầu current membership và actor có capsule của epoch được hỏi. Người mất quyền
không được lấy manifest/history mới; không thể xóa khóa/tin họ đã giữ trước đó.

MESSAGE_LIST history/pending giữ phân trang hiện có, trả envelope thay plaintext. Sau
LOGIN và unlock kho, E2EE client tự sync pending trên worker, kiểm chữ ký/giải mã/lưu
durable inbox trước ACK delivered; thiếu khóa/KEY_CHANGED/INVALID_CIPHERTEXT/KEYSTORE_ERROR
không ACK, không hiện plaintext thay thế. Inbox durable theo messageId khử trùng lặp
live/backlog. ACK read chỉ sau hiển thị. Client thường phải bỏ qua E2EE1, không ACK hộ.

### 14.4. Frame, U10, legacy và lỗi

Toàn request/response/event <=8192 Java chars sau serialize, kể cả Base64/envelope;
server kiểm cả SEND response/event/history/pending trước commit. Một item không vừa
trả lỗi FRAME_TOO_LARGE, không trả trang rỗng mãi hoặc bỏ qua item. Tối đa 6 capsule
trong một manifest; vượt giới hạn bị từ chối, V2 không có chunking khóa.
Preview server của nhóm E2EE là placeholder; client giải mã ở máy. U10 server tiếp tục
loại encrypted; tìm E2EE cục bộ chỉ trên history đã giải mã, hiển thị phạm vi đã tải,
không gửi plaintext/index lên server. Recall/delete/clear phải xóa cache/index client.
Không tự gửi plaintext tới spam/LLM; chưa hỗ trợ bằng chứng nội dung E2EE của TV3.

Lỗi thêm: KEY_CHANGED, KEY_NOT_FOUND, EPOCH_CONFLICT, E2EE_ROTATION_REQUIRED,
INVALID_CIPHERTEXT, FRAME_TOO_LARGE; kho client có KEYSTORE_ERROR/KEY_MISSING.
Không retry mutation bằng cipher/khóa mới khi timeout. Không fallback plaintext/mock.
Legacy encrypted=true vẫn là LEGACY_PLAINTEXT, không cấp E2EE1 manifest/khóa; chỉ
nhóm có record e2ee_groups mới mang cryptoMode GROUP_EPOCH_V1. Hạn chế lịch sử E2EE
ở đây ưu tiên quy tắc thêm lại của V1: chỉ những epoch thực sự được cấp khóa mới đọc được.

### 14.5. GUI, LEAVE và candidate (hoàn thiện 09/12/2026)

- Client opt-in bằng `e2ee.gui.enabled=true`; server mặc định không đăng ký API,
  bật bằng `e2ee.server.enabled=true` trong config hoặc JVM `-Dchat.e2ee.enabled=true`.
  JVM override nếu có được ưu tiên, kể cả false. Không tự bật trên cấu hình mẫu.
  `e2ee.vault.dir` chọn thư mục kho client, giữ cùng đường dẫn/deployment ID khi
  chuyển từ file pilot; JVM `chat.e2ee.vaultDir` nếu có vẫn ưu tiên.
- Sau LOGIN client tự chuẩn bị kho Windows trên worker, không mở dialog hoặc chặn EDT.
  Chỉ tạo kho khi local chưa có file và server xác nhận chưa đăng ký thiết bị; lưu
  bền vững trước DEVICE_REGISTER. Nếu server có device mà thiếu kho, file hỏng/sai
  binding/DPAPI lỗi: báo rõ, chặn E2EE, không tạo/thay device; chat thường vẫn dùng được.
  Vào Cài đặt → Bảo mật → Nâng cao để chuyển kho v1 một lần hoặc đối chiếu tùy chọn.
  Mặc định chỉ hiển thị trạng thái thiết bị, không hiện path/password/fingerprint.
  Yêu cầu rời nhóm nằm trong Quản lý nhóm; chỉ người được server chỉ định mới thấy
  nút xác nhận. Gửi yêu cầu pending hiển thị thông báo đã gửi, chưa coi là đã rời.
  Sẵn sàng mới sync
  pending, không đợi mở chat. Không bắt nhập fingerprint: first-use TOFU tự lưu pin; tab Bảo mật
  giữ đối chiếu qua kênh độc lập tùy chọn. Cả gửi mới và retry outbox đều kiểm pin;
  khóa đổi báo KEY_CHANGED, không tự thay pin và không fallback plaintext.
- `E2EE_GROUP_LEAVE {groupId,successorId?}` → `{pending:true,groupId,leavingId,approverId}`.
  Admin cuối phải chọn successor ACTIVE khác mình. Người thường/non-last-admin
  được chỉ định một Admin ACTIVE còn lại. Lưu e2ee_leave_requests; membership CHƯA đổi.
  Event E2EE_LEAVE_REQUESTED tới approver, không chứa khóa hoặc nội dung tin.
- `E2EE_LEAVE_LIST {cursor?}` → `{requests:[{groupId,leavingId,epoch,name}],nextCursor}`:
  chỉ approver/current member xem được, keyset (leavingId,groupId), tối đa 5 item/frame.
  Cursor opaque, null là hết; không dựa riêng leavingId vì một người có thể xin rời nhiều nhóm.
- Approver xác nhận trên GUI, tạo khóa mới và gửi E2EE_GROUP_ROTATE với action LEAVE,
  actorId=approver, targetId=leavingId, roster không có người rời. Server khóa users
  tăng dần → advisory group → conversation → request; kiểm request còn đúng epoch.
  Cùng transaction: chuyển Admin nếu người rời là Admin cuối, ghi left_at, epoch,
  manifest, group_events, xóa request. Chỉ sau commit mới phát refresh tới roster cũ/mới.
  Leaver không sinh/nhận khóa mới. Pending stale trả EPOCH_CONFLICT, phải yêu cầu lại;
  offline approver không làm mất request. Script 09 chỉ thêm bảng, không sửa legacy.
- EpochClient lưu candidate=true trước mutation; manifest đã xác nhận thành candidate=false.
  Mismatch chặn gửi. Nút đối chiếu chỉ thay candidate CHƯA commit sau khi kiểm chữ ký,
  fingerprint, previousHash và unwrap thành công; archive candidate/outbox thua trong
  cùng kho mã hóa, không tự gửi lại chúng. Không thay pin hoặc epoch đã commit bị fork.
- U10 có phạm vi riêng “Mọi nhóm E2EE đã giải mã (máy này)”. Scope E2EE hiện tại
  và scope local-all không gửi keyword/sender/date lên server. Chỉ revalidate ciphertext
  qua MESSAGE_LIST, lọc AND cục bộ, timezone Asia/Ho_Chi_Minh; snapshot trang trong RAM
  tối đa 3 phút, 20 kết quả/trang. Facet gồm người có tin hợp lệ đã giải mã, kể cả đã rời/LOCKED.
  Scope “Mọi chat plaintext (server)” là đường tìm server tách biệt, không trộn query E2EE.
  Bấm kết quả tải lại history, kiểm quyền/deletion/clear/recall/key rồi cuộn/đánh dấu ID;
  tin mất quyền hoặc thiếu khóa không được nhảy/ACK read. Placeholder không thay plaintext.
- DTO A03/C/G có cryptoMode: nhóm legacy giữ nguyên DB flag nhưng GUI không gắn nhãn
  E2EE đang bật. Không có migration tự đổi plaintext thành ciphertext.
