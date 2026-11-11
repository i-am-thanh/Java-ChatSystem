package vn.chat.user.dao;

import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.Conversation;
import vn.chat.common.model.Message;

import java.util.Collections;
import java.util.List;

/**
 * ChatDAO - Tầng truy xuất dữ liệu tin nhắn và cuộc trò chuyện.
 * Phân công: [TV2] Phụ trách chính
 */
public class ChatDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public List<Conversation> findConversationsByUserId(long userId) {
        // TODO: [TV2] Truy vấn cuộc trò chuyện của userId
        return Collections.emptyList();
    }

    public List<Message> findMessagesByConversationId(long conversationId) {
        // TODO: [TV2] Truy vấn tin nhắn theo conversationId
        return Collections.emptyList();
    }

    public boolean insertMessage(long conversationId, long senderId, String content) {
        // TODO: [TV2] Lưu tin nhắn mới vào database
        return true;
    }

    public boolean clearHistory(long conversationId, long userId) {
        // TODO: [TV2] Đặt cleared_before cho (conversationId, userId)
        return true;
    }

    public boolean deleteMessage(long messageId, long userId, boolean forEveryone) {
        // TODO: [TV2] Cập nhật xóa tin nhắn
        return true;
    }
}
