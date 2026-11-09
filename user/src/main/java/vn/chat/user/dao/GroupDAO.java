package vn.chat.user.dao;

import vn.chat.common.enums.ConversationType;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.Conversation;

import java.util.List;

/**
 * GroupDAO - Tầng truy xuất dữ liệu nhóm trò chuyện.
 * Phân công: [TV2] Phụ trách chính
 */
public class GroupDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public Conversation createGroup(String groupName, long creatorId, List<Long> memberIds) {
        // TODO: [TV2] Lưu thông tin nhóm và danh sách thành viên
        Conversation group = new Conversation(db.nextConversationId(), groupName, ConversationType.GROUP, false);
        db.getConversations().add(group);
        return group;
    }

    public boolean addMember(long groupId, long newMemberId) {
        // TODO: [TV2] Thêm member vào bảng ConversationMember
        return true;
    }

    public boolean removeMember(long groupId, long targetId) {
        // TODO: [TV2] Xóa member khỏi nhóm
        return true;
    }

    public boolean assignAdmin(long groupId, long targetId) {
        // TODO: [TV2] Cập nhật vai trò ADMIN
        return true;
    }
}
