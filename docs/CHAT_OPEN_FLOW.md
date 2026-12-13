# Mở hội thoại V2 và tải receipt theo lô

Khi chọn hội thoại đã có trong danh sách, ChatPanel dùng metadata hiện tại rồi
tải lịch sử. Nội dung được render trên EDT trước khi tải receipt và sự kiện nhóm.
Lịch sử/context không tự gọi một request receipt cho từng tin. `ChatBUS.getThread`
vẫn cung cấp snapshot đầy đủ cho caller cần đợi receipt; GUI dùng API trang.
Event/mutation vẫn làm mới metadata và kiểm quyền từ server. Kết quả tải cũ bị
loại theo lifecycle, request, revision và hội thoại đang chọn.

## Bổ sung tương thích MESSAGE_LIST

Server và UserApp phải được cập nhật cùng phiên bản. Không cần migration SQL.
Chế độ receipt một tin hiện tại được giữ nguyên. Chế độ batch mới:

```json
{"conversationId":123,"receiptsMessageIds":[901,902],"limit":50}
```

- ID là số nguyên dương, khác nhau, từ 1 đến 20 ID/lô. `limit`: 1–50 dòng receipt.
- Response giữ cấu trúc hiện có: `messages: []`, `nextCursor: null`, `receipts`
  gồm `messageId`, `recipientId`, `deliveredAt`, `readAt`; `receiptsNextCursor`.
- Trang sau gửi cùng conversationId, cùng tập ID và `receiptsCursor` đã nhận.
  Thứ tự phân trang tăng theo `(messageId, recipientId)`, không dùng offset.
- Cursor gắn actor/session/hội thoại/tập ID, TTL 5 phút, tối đa 1024 cursor server.
- Không trộn pending/history/receipt một tin với batch. Payload sai trả
  INVALID_REQUEST; cursor hết hạn trả CONFLICT; mất membership trả FORBIDDEN.
- Chỉ trả receipt của tin do actor gửi, còn hiển thị theo membership,
  cleared_before và message_deletions. ID của người khác hoặc tin đã ẩn bị loại,
  không tiết lộ trạng thái của chúng. Actor lấy từ session, kiểm ACTIVE như cũ.
- Một query lấy receipt theo lô; response vẫn chịu giới hạn 8192 ký tự. Khi đầy
  frame, trả cursor tiếp; không bỏ qua dòng. Không ghi delivered/read khi đọc.

Một trang 20 tin của actor trước đây cần ít nhất 20 request receipt. Nay thường
chỉ cần một request batch sau khi tin đã hiện; nhóm đông/frame nhỏ có phân trang.
Lỗi tải receipt được báo riêng; không thay tin bằng dữ liệu mock hoặc plaintext.
Callback live được hợp nhất để không hạ READ/DELIVERED về trạng thái cũ.

Review: Thành xem phần batch trong ChatReadService/ChatReadRepository. Phần thay
đổi A03 local có sẵn trong PROTOCOL_V2.md không được chỉnh trong lượt tối ưu này.
