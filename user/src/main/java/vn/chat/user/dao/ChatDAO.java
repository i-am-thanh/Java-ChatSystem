package vn.chat.user.dao;

import vn.chat.common.mock.MockDatabase;
import vn.chat.common.enums.ConversationType;
import vn.chat.common.enums.GroupRole;
import vn.chat.common.model.Conversation;
import vn.chat.common.model.ConversationMember;
import vn.chat.common.model.Message;
import vn.chat.common.model.MessageDeletion;
import vn.chat.common.model.MessageReceipt;
import vn.chat.common.model.User;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * ChatDAO - Tầng truy xuất dữ liệu tin nhắn và cuộc trò chuyện.
 * Phân công: [TV2] Phụ trách chính
 */
public class ChatDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public List<Conversation> findConversationsByUserId(long userId) {
        Set<Long> ids = db.getConversationMembers().stream()
                .filter(member -> Objects.equals(member.getUserId(), userId) && member.getLeftAt() == null)
                .map(ConversationMember::getConversationId)
                .collect(Collectors.toSet());
        return db.getConversations().stream().filter(conversation -> ids.contains(conversation.getId())).toList();
    }

    public Conversation findConversation(long conversationId) {
        return db.getConversations().stream()
                .filter(conversation -> Objects.equals(conversation.getId(), conversationId))
                .findFirst().orElse(null);
    }

    public List<ConversationMember> findCurrentMembers(long conversationId) {
        return db.getConversationMembers().stream()
                .filter(member -> Objects.equals(member.getConversationId(), conversationId)
                        && member.getLeftAt() == null)
                .toList();
    }

    /** Đầu mối chỉ đọc dữ liệu xã hội cho U09; không ghi nghiệp vụ bạn bè của TV1. */
    public User findUser(long userId) {
        return db.getUsers().stream().filter(user -> Objects.equals(user.getId(), userId))
                .findFirst().orElse(null);
    }

    public User findUserByUsername(String username) {
        if (username == null) return null;
        return db.getUsers().stream()
                .filter(user -> user.getUsername() != null && user.getUsername().equalsIgnoreCase(username.trim()))
                .findFirst().orElse(null);
    }

    public boolean areFriends(long firstId, long secondId) {
        return db.getFriendships().stream().anyMatch(friendship ->
                Objects.equals(friendship.getOtherUserId(firstId), secondId));
    }

    public boolean hasBlock(long firstId, long secondId) {
        return db.getBlockRelations().stream().anyMatch(block ->
                (Objects.equals(block.getBlockerId(), firstId) && Objects.equals(block.getBlockedId(), secondId))
                        || (Objects.equals(block.getBlockerId(), secondId) && Objects.equals(block.getBlockedId(), firstId)));
    }

    /** Chỉ đọc chiều chặn để GUI không gợi ý bỏ chặn thay cho người khác. */
    public boolean isBlockedBy(long blockerId, long blockedId) {
        return db.getBlockRelations().stream().anyMatch(block ->
                Objects.equals(block.getBlockerId(), blockerId) && Objects.equals(block.getBlockedId(), blockedId));
    }

    public List<User> findFriendsForChat(long userId) {
        Set<Long> ids = db.getFriendships().stream()
                .map(friendship -> friendship.getOtherUserId(userId))
                .filter(Objects::nonNull).collect(Collectors.toSet());
        return db.getUsers().stream().filter(user -> ids.contains(user.getId())).toList();
    }

    public List<Conversation> findDirectConversations(long firstId, long secondId) {
        return db.getConversations().stream().filter(conversation -> conversation.getType() == ConversationType.DIRECT)
                .filter(conversation -> {
                    Set<Long> members = findCurrentMembers(conversation.getId()).stream()
                            .map(ConversationMember::getUserId).collect(Collectors.toSet());
                    return members.size() == 2 && members.contains(firstId) && members.contains(secondId);
                }).toList();
    }

    /** BUS kiểm tra điều kiện xã hội và giữ khóa ghi U09 trước khi gọi. */
    public Conversation insertDirectConversation(long firstId, long secondId) {
        Conversation conversation = new Conversation(db.nextConversationId(), null, ConversationType.DIRECT, false);
        ConversationMember first = new ConversationMember(db.nextConversationMemberId(), conversation.getId(), firstId, GroupRole.MEMBER);
        ConversationMember second = new ConversationMember(db.nextConversationMemberId(), conversation.getId(), secondId, GroupRole.MEMBER);
        db.getConversationMembers().addAll(List.of(first, second));
        db.getConversations().add(conversation);
        return conversation;
    }

    public int countUnreadMessages(long conversationId, long viewerId) {
        return (int) findVisibleMessagesByConversationId(conversationId, viewerId).stream()
                .filter(message -> !Objects.equals(message.getSenderId(), viewerId))
                .filter(message -> {
                    MessageReceipt receipt = findReceipt(message.getId(), viewerId);
                    return receipt != null && receipt.getReadAt() == null;
                }).count();
    }

    public List<Message> findVisibleMessagesByConversationId(long conversationId, long viewerUserId) {
        ConversationMember viewerMembership = findMember(conversationId, viewerUserId);
        if (viewerMembership == null) {
            return List.of();
        }

        LocalDateTime clearedBefore = viewerMembership.getClearedBefore();
        Set<Long> deletedMessageIds = db.getMessageDeletions().stream()
                .filter(deletion -> Objects.equals(deletion.getUserId(), viewerUserId))
                .map(MessageDeletion::getMessageId)
                .collect(Collectors.toSet());

        return db.getMessages().stream()
                .filter(message -> Objects.equals(message.getConversationId(), conversationId))
                .filter(message -> !deletedMessageIds.contains(message.getId()))
                .filter(message -> clearedBefore == null
                        || (message.getCreatedAt() != null && message.getCreatedAt().isAfter(clearedBefore)))
                .sorted(Comparator.comparing(Message::getCreatedAt,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Message::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    public List<MessageReceipt> findMessageReceiptsByMessageId(long messageId, long senderUserId) {
        Message message = db.getMessages().stream()
                .filter(candidate -> Objects.equals(candidate.getId(), messageId))
                .findFirst()
                .orElse(null);
        if (message == null || !Objects.equals(message.getSenderId(), senderUserId)
                || !isMember(message.getConversationId(), senderUserId)
                || findVisibleMessagesByConversationId(message.getConversationId(), senderUserId).stream()
                        .noneMatch(visible -> Objects.equals(visible.getId(), messageId))) {
            return List.of();
        }

        return db.getMessageReceipts().stream()
                .filter(receipt -> Objects.equals(receipt.getMessageId(), messageId))
                .sorted(Comparator.comparing(MessageReceipt::getRecipientId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    public boolean insertMessage(long conversationId, long senderId, String content) {
        if (content == null || content.isBlank()) {
            return false;
        }

        boolean conversationExists = db.getConversations().stream()
                .anyMatch(conversation -> Objects.equals(conversation.getId(), conversationId));
        List<ConversationMember> members = findCurrentMembers(conversationId);
        boolean senderIsMember = members.stream()
                .anyMatch(member -> Objects.equals(member.getUserId(), senderId));
        if (!conversationExists || !senderIsMember) {
            return false;
        }

        Message message = new Message(db.nextMessageId(), conversationId, senderId, content.trim());
        db.getMessages().add(message);
        members.stream()
                .map(ConversationMember::getUserId)
                .filter(Objects::nonNull)
                .filter(recipientId -> recipientId != senderId)
                .distinct()
                .map(recipientId -> new MessageReceipt(message.getId(), recipientId))
                .forEach(db.getMessageReceipts()::add);
        Conversation conversation = findConversation(conversationId);
        if (conversation != null) conversation.setUpdatedAt(message.getCreatedAt());
        return true;
    }

    public int markMessagesDelivered(long conversationId, long recipientId) {
        if (!isMember(conversationId, recipientId)) {
            return 0;
        }

        int updated = 0;
        for (Message message : db.getMessages()) {
            if (!Objects.equals(message.getConversationId(), conversationId)
                    || Objects.equals(message.getSenderId(), recipientId)) {
                continue;
            }
            MessageReceipt receipt = findReceipt(message.getId(), recipientId);
            if (receipt != null && receipt.getDeliveredAt() == null) {
                receipt.markDelivered();
                updated++;
            }
        }
        return updated;
    }

    public int markMessagesRead(long conversationId, long readerId) {
        if (!isMember(conversationId, readerId)) {
            return 0;
        }

        int updated = 0;
        for (Message message : findVisibleMessagesByConversationId(conversationId, readerId)) {
            if (Objects.equals(message.getSenderId(), readerId)) {
                continue;
            }
            MessageReceipt receipt = findReceipt(message.getId(), readerId);
            if (receipt != null && receipt.getReadAt() == null) {
                receipt.markRead();
                updated++;
            }
        }
        return updated;
    }

    public boolean clearHistory(long conversationId, long userId) {
        ConversationMember member = findMember(conversationId, userId);
        if (member == null) {
            return false;
        }
        member.setClearedBefore(LocalDateTime.now());
        return true;
    }

    public boolean deleteMessage(long messageId, long userId, boolean forEveryone) {
        // TODO: [TV2] Lưu xóa riêng hoặc thu hồi sau khi hoàn thiện U10.
        return true;
    }

    private MessageReceipt findReceipt(Long messageId, long recipientId) {
        return db.getMessageReceipts().stream()
                .filter(receipt -> Objects.equals(receipt.getMessageId(), messageId)
                        && Objects.equals(receipt.getRecipientId(), recipientId))
                .findFirst()
                .orElse(null);
    }

    private boolean isMember(long conversationId, long userId) {
        return findMember(conversationId, userId) != null;
    }

    private ConversationMember findMember(long conversationId, long userId) {
        return db.getConversationMembers().stream()
                .filter(member -> Objects.equals(member.getConversationId(), conversationId)
                        && Objects.equals(member.getUserId(), userId) && member.getLeftAt() == null)
                .findFirst()
                .orElse(null);
    }
}
