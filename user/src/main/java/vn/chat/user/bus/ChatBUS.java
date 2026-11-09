package vn.chat.user.bus;

import vn.chat.common.model.Conversation;
import vn.chat.common.model.Message;
import vn.chat.user.dao.ChatDAO;

import java.time.LocalDateTime;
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
     * TODO: [TV2] Tìm kiếm tin nhắn theo từ khóa hoặc ngày (U10)
     */
    public List<Message> searchMessages(long conversationId, String keyword, LocalDateTime from, LocalDateTime to) {
        // TODO: [TV2] Lọc tin nhắn theo điều kiện tìm kiếm
        return Collections.emptyList();
    }

    /**
     * TODO: [TV2] Xóa tin nhắn (xóa phía tôi hoặc thu hồi) (U10)
     */
    public boolean deleteMessage(long messageId, long userId, boolean forEveryone) {
        // TODO: [TV2] Đánh dấu xóa tin nhắn
        return chatDAO.deleteMessage(messageId, userId, forEveryone);
    }
}
