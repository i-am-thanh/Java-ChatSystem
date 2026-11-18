package vn.chat.user.dao;

import vn.chat.common.enums.ConversationType;
import vn.chat.common.enums.GroupRole;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.Conversation;
import vn.chat.common.model.ConversationMember;
import vn.chat.common.model.GroupEvent;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** DAO U11. Các lệnh ghi được GroupBUS kiểm tra và thực hiện trong khóa ghi chung với chat. */
public class GroupDAO {
    private final MockDatabase db = MockDatabase.getInstance();
    private final ChatDAO chatDAO = new ChatDAO();

    public Conversation findGroup(long groupId) {
        Conversation conversation = chatDAO.findConversation(groupId);
        return conversation != null && conversation.getType() == ConversationType.GROUP ? conversation : null;
    }

    public ConversationMember findMembership(long groupId, long userId) {
        return db.getConversationMembers().stream()
                .filter(member -> Objects.equals(member.getConversationId(), groupId) && Objects.equals(member.getUserId(), userId))
                .findFirst().orElse(null);
    }

    public List<ConversationMember> findCurrentMembers(long groupId) {
        return chatDAO.findCurrentMembers(groupId);
    }

    public Conversation newGroup(String name, boolean encrypted) {
        return new Conversation(db.nextConversationId(), name, ConversationType.GROUP, encrypted);
    }

    public GroupEvent newEvent(long groupId, GroupEvent.Type type, long actorId, Long targetId, String content) {
        return new GroupEvent(db.nextGroupEventId(), groupId, actorId, targetId, type, content,
                LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")));
    }

    public void insertGroup(Conversation group, long creatorId, List<Long> others, GroupEvent event) {
        List<ConversationMember> members = new java.util.ArrayList<>();
        members.add(new ConversationMember(db.nextConversationMemberId(), group.getId(), creatorId, GroupRole.ADMIN));
        for (Long userId : others) {
            members.add(new ConversationMember(db.nextConversationMemberId(), group.getId(), userId, GroupRole.MEMBER));
        }
        group.setCreatedAt(event.getCreatedAt());
        db.getConversationMembers().addAll(members);
        db.getConversations().add(group);
        record(group, List.of(event));
    }

    public void rename(Conversation group, String name, GroupEvent event) {
        group.setName(name);
        record(group, List.of(event));
    }

    public void addMember(Conversation group, long userId, GroupEvent event) {
        ConversationMember member = findMembership(group.getId(), userId);
        if (member == null) {
            member = new ConversationMember(db.nextConversationMemberId(), group.getId(), userId, GroupRole.MEMBER);
            db.getConversationMembers().add(member);
        } else {
            // Thêm lại dưới vai trò MEMBER; giữ joinedAt/clearedBefore và các tin đã xóa riêng.
            member.setRole(GroupRole.MEMBER);
            member.setLeftAt(null);
        }
        record(group, List.of(event));
    }

    public void removeMember(Conversation group, ConversationMember member, GroupEvent event) {
        member.setLeftAt(event.getCreatedAt());
        record(group, List.of(event));
    }

    public void setRole(Conversation group, ConversationMember member, GroupRole role, GroupEvent event) {
        member.setRole(role);
        record(group, List.of(event));
    }

    public void transferAdmin(Conversation group, ConversationMember actor, ConversationMember target, GroupEvent event) {
        actor.setRole(GroupRole.MEMBER);
        target.setRole(GroupRole.ADMIN);
        record(group, List.of(event));
    }

    public void leaveGroup(Conversation group, ConversationMember actor,
                           ConversationMember successor, List<GroupEvent> events) {
        LocalDateTime leftAt = events.get(events.size() - 1).getCreatedAt();
        actor.setLeftAt(leftAt);
        actor.setRole(GroupRole.MEMBER);
        if (successor != null) successor.setRole(GroupRole.ADMIN);
        record(group, events);
    }

    private void record(Conversation group, List<GroupEvent> events) {
        db.getGroupEvents().addAll(events);
        group.setUpdatedAt(events.get(events.size() - 1).getCreatedAt());
    }

    public List<GroupEvent> findVisibleEvents(long groupId, long viewerId) {
        ConversationMember viewer = findMembership(groupId, viewerId);
        if (findGroup(groupId) == null || viewer == null || viewer.getLeftAt() != null) return List.of();
        LocalDateTime clearedBefore = viewer.getClearedBefore();
        return db.getGroupEvents().stream()
                .filter(event -> Objects.equals(event.getConversationId(), groupId))
                .filter(event -> clearedBefore == null || event.getCreatedAt().isAfter(clearedBefore))
                .sorted(Comparator.comparing(GroupEvent::getCreatedAt).thenComparing(GroupEvent::getId)).toList();
    }
}
