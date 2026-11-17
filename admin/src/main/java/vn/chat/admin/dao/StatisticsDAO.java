package vn.chat.admin.dao;

import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.AppOpenEvent;
import vn.chat.common.model.Conversation;
import vn.chat.common.model.ConversationMember;
import vn.chat.common.model.Friendship;
import vn.chat.common.model.Message;
import vn.chat.common.model.User;

import java.util.ArrayList;
import java.util.List;

/**
 * StatisticsDAO - Đọc dữ liệu thô phục vụ thống kê A05 - A09.
 * Tầng BUS tự tổng hợp; V2 thay bằng truy vấn GROUP BY trên PostgreSQL (chạy ở server, NFR-09).
 * Phân công: [TV3]
 */
public class StatisticsDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public List<User> findAllUsers() {
        return new ArrayList<>(db.getUsers());
    }

    public List<Friendship> findAllFriendships() {
        return new ArrayList<>(db.getFriendships());
    }

    public List<AppOpenEvent> findAllAppOpenEvents() {
        return new ArrayList<>(db.getAppOpenEvents());
    }

    public List<Message> findAllMessages() {
        return new ArrayList<>(db.getMessages());
    }

    public List<Conversation> findAllConversations() {
        return new ArrayList<>(db.getConversations());
    }

    public List<ConversationMember> findAllConversationMembers() {
        return new ArrayList<>(db.getConversationMembers());
    }
}
