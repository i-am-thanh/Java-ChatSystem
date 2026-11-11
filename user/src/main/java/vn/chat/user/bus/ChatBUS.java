package vn.chat.user.bus;

import vn.chat.common.model.Conversation;
import vn.chat.common.model.Message;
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

    /**
     * TODO: [TV2] Lấy lịch sử tin nhắn trong cuộc trò chuyện (U09)
     */
    public List<Message> getMessages(long conversationId) {
        // TODO: [TV2] Lấy tin nhắn và lọc các tin nhắn đã bị xóa
        return chatDAO.findMessagesByConversationId(conversationId);
    }

    /**
     * TODO: [TV2] Gửi tin nhắn mới (U09)
     */
    public boolean sendMessage(long conversationId, long senderId, String content) {
        // TODO: [TV2] Kiểm tra người dùng có trong cuộc trò chuyện không, tạo và lưu tin nhắn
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

    /**
     * TODO: [TV2] Xóa toàn bộ lịch sử chat phía userId (USR-03.06).
     * Chỉ đặt cleared_before cho thành viên này, không xóa dữ liệu của người còn lại.
     */
    public boolean clearHistory(long conversationId, long userId) {
        // TODO: [TV2] Cập nhật ConversationMember.clearedBefore = now
        return chatDAO.clearHistory(conversationId, userId);
    }

    /**
     * TODO: [TV2] Đánh dấu đã đọc các tin trong cuộc trò chuyện (MessageStatus.READ).
     */
    public void markAsRead(long conversationId, long readerId) {
        // TODO: [TV2] Cập nhật trạng thái tin nhắn
    }

    /**
     * TODO: [TV2] Xóa tin nhắn (xóa phía tôi hoặc thu hồi) (U10)
     */
    public boolean deleteMessage(long messageId, long userId, boolean forEveryone) {
        // TODO: [TV2] Đánh dấu xóa tin nhắn
        return chatDAO.deleteMessage(messageId, userId, forEveryone);
    }
}
