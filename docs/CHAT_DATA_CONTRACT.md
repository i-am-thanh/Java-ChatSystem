# HỢP ĐỒNG DỮ LIỆU CHAT V1

Các quyết định dưới đây chốt contract cho khung chat V1 và được áp dụng trong code/SQL.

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
