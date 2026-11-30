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
