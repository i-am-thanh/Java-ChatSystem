package vn.chat.user.dao;

import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.Conversation;
import vn.chat.common.model.ConversationMember;
import vn.chat.common.model.Message;
import vn.chat.common.model.MessageDeletion;
import vn.chat.common.model.MessageReceipt;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.Collections;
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
        // TODO: [TV2] Truy vấn cuộc trò chuyện của userId
        return Collections.emptyList();
    }

    public List<Message> findVisibleMessagesByConversationId(long conversationId, long viewerUserId) {
        ConversationMember viewerMembership = db.getConversationMembers().stream()
                .filter(member -> Objects.equals(member.getConversationId(), conversationId)
                        && Objects.equals(member.getUserId(), viewerUserId))
                .findFirst()
                .orElse(null);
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
                        || message.getCreatedAt() == null
                        || message.getCreatedAt().isAfter(clearedBefore))
                .sorted(Comparator.comparing(Message::getCreatedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    public List<MessageReceipt> findMessageReceiptsByMessageId(long messageId, long senderUserId) {
        Message message = db.getMessages().stream()
                .filter(candidate -> Objects.equals(candidate.getId(), messageId))
                .findFirst()
                .orElse(null);
        if (message == null || !Objects.equals(message.getSenderId(), senderUserId)) {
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
        List<ConversationMember> members = db.getConversationMembers().stream()
                .filter(member -> Objects.equals(member.getConversationId(), conversationId))
                .toList();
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
                        && Objects.equals(member.getUserId(), userId))
                .findFirst()
                .orElse(null);
    }
}
