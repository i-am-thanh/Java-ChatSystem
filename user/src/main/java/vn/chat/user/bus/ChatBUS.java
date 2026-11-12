package vn.chat.user.bus;

import vn.chat.common.model.Conversation;
import vn.chat.common.model.Message;
import vn.chat.common.model.MessageReceipt;
import vn.chat.user.dao.ChatDAO;

import java.util.Collections;
import java.util.List;

/**
 * ChatBUS - Xử lý nghiệp vụ trò chuyện 1-1 và gửi nhận tin nhắn.
 * Phân công: [TV2] Phụ trách chính (U09, U10)
 */
public class ChatBUS {

    private final ChatDAO chatDAO = new ChatDAO();

    /**
     * TODO: [TV2] Lấy danh sách cuộc trò chuyện của người dùng (U09)
     */
    public List<Conversation> getConversations(long userId) {
        // TODO: [TV2] Truy xuất danh sách cuộc trò chuyện
        return chatDAO.findConversationsByUserId(userId);
    }

    /** Lấy lịch sử hiển thị cho một thành viên, áp dụng xóa riêng và mốc clearedBefore. */
    public List<Message> getMessages(long conversationId, long viewerUserId) {
        return chatDAO.findVisibleMessagesByConversationId(conversationId, viewerUserId);
    }

    /** Trả receipt theo từng người nhận; chỉ người gửi của tin nhắn được xem các receipt này. */
    public List<MessageReceipt> getMessageReceipts(long messageId, long senderUserId) {
        return chatDAO.findMessageReceiptsByMessageId(messageId, senderUserId);
    }

    /** Gửi tin mới tới hội thoại và tạo receipt SENT cho từng thành viên còn lại. */
    public boolean sendMessage(long conversationId, long senderId, String content) {
        return chatDAO.insertMessage(conversationId, senderId, content);
    }

    /**
     * TODO: [TV2] Tìm chuỗi trong lịch sử chat với một người (USR-03.08, U10).
     * Không trả về tin đã xóa phía userId, tin đã thu hồi, hoặc tin trước mốc cleared_before.
     */
    public List<Message> searchMessages(long userId, long conversationId, String keyword) {
        // TODO: [TV2] Lọc tin nhắn theo từ khóa
        return Collections.emptyList();
    }

    /**
     * TODO: [TV2] Tìm chuỗi trong lịch sử chat với tất cả mọi người (USR-03.10, U10).
     * Kết quả mang conversationId để nhảy tới cuộc trò chuyện (USR-03.11).
     */
    public List<Message> searchAllConversations(long userId, String keyword) {
        // TODO: [TV2] Lọc tin nhắn theo từ khóa trên mọi cuộc trò chuyện của userId
        return Collections.emptyList();
    }

    /** Xóa lịch sử chỉ cho thành viên này, không xóa dữ liệu của thành viên khác. */
    public boolean clearHistory(long conversationId, long userId) {
        return chatDAO.clearHistory(conversationId, userId);
    }

    /** Đánh dấu đã đọc các tin còn hiển thị cho thành viên này trong cuộc trò chuyện. */
    public void markAsRead(long conversationId, long readerId) {
        chatDAO.markMessagesRead(conversationId, readerId);
    }

    /** Đánh dấu các tin chưa giao là đã nhận cho một thành viên cụ thể. */
    public void markAsDelivered(long conversationId, long recipientId) {
        chatDAO.markMessagesDelivered(conversationId, recipientId);
    }

    /**
     * TODO: [TV2] Xóa tin nhắn (xóa phía tôi hoặc thu hồi) (U10)
     */
    public boolean deleteMessage(long messageId, long userId, boolean forEveryone) {
        // TODO: [TV2] Đánh dấu xóa tin nhắn
        return chatDAO.deleteMessage(messageId, userId, forEveryone);
    }
}
