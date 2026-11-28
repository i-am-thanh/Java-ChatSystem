package vn.chat.admin.dao;

import vn.chat.common.enums.ConversationType;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.Conversation;
import vn.chat.common.model.ConversationMember;
import vn.chat.common.model.User;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class AdminGroupDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public List<Conversation> findAllGroups() {
        return db.getConversations().stream()
                .filter(c -> c.getType() == ConversationType.GROUP)
                .collect(Collectors.toList());
    }

    public Optional<Conversation> findGroupById(long groupId) {
        return findAllGroups().stream().filter(c -> c.getId() != null && c.getId() == groupId).findFirst();
    }

    /** Thành viên còn trong nhóm (chưa rời nhóm). */
    public List<ConversationMember> findActiveMembers(long groupId) {
        return db.getConversationMembers().stream()
                .filter(m -> m.getConversationId() != null && m.getConversationId() == groupId)
                .filter(m -> m.getLeftAt() == null)
                .collect(Collectors.toList());
    }

    public Optional<User> findUserById(long userId) {
        return db.getUsers().stream().filter(u -> u.getId() != null && u.getId() == userId).findFirst();
    }
}
