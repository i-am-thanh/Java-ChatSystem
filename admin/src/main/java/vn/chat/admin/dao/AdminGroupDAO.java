package vn.chat.admin.dao;

import vn.chat.common.enums.ConversationType;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.Conversation;

import java.util.List;
import java.util.stream.Collectors;

public class AdminGroupDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public List<Conversation> findAllGroups() {
        return db.getConversations().stream()
                .filter(c -> c.getType() == ConversationType.GROUP)
                .collect(Collectors.toList());
    }
}
