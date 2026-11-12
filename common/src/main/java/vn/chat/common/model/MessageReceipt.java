package vn.chat.common.model;

import vn.chat.common.enums.MessageStatus;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Trạng thái nhận/đọc của một tin nhắn đối với một người nhận cụ thể.
 * Một dòng tương ứng với cặp (messageId, recipientId); hai thời điểm null nghĩa là SENT.
 */
public class MessageReceipt implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long messageId;
    private Long recipientId;
    private LocalDateTime deliveredAt;
    private LocalDateTime readAt;

    public MessageReceipt() {
    }

    public MessageReceipt(Long messageId, Long recipientId) {
        this.messageId = messageId;
        this.recipientId = recipientId;
    }

    public Long getMessageId() {
        return messageId;
    }

    public void setMessageId(Long messageId) {
        this.messageId = messageId;
    }

    public Long getRecipientId() {
        return recipientId;
    }

    public void setRecipientId(Long recipientId) {
        this.recipientId = recipientId;
    }

    public LocalDateTime getDeliveredAt() {
        return deliveredAt;
    }

    public void setDeliveredAt(LocalDateTime deliveredAt) {
        this.deliveredAt = deliveredAt;
        if (deliveredAt == null) {
            this.readAt = null;
        } else if (readAt != null && readAt.isBefore(deliveredAt)) {
            this.readAt = null;
        }
    }

    public LocalDateTime getReadAt() {
        return readAt;
    }

    public void setReadAt(LocalDateTime readAt) {
        if (readAt != null && deliveredAt == null) {
            deliveredAt = readAt;
        } else if (readAt != null && deliveredAt.isAfter(readAt)) {
            readAt = deliveredAt;
        }
        this.readAt = readAt;
    }

    public MessageStatus getStatus() {
        if (readAt != null) {
            return MessageStatus.READ;
        }
        return deliveredAt != null ? MessageStatus.DELIVERED : MessageStatus.SENT;
    }

    public void markDelivered() {
        markDelivered(LocalDateTime.now());
    }

    public void markDelivered(LocalDateTime deliveredAt) {
        if (this.deliveredAt == null) {
            this.deliveredAt = deliveredAt != null ? deliveredAt : LocalDateTime.now();
        }
    }

    public void markRead() {
        markRead(LocalDateTime.now());
    }

    public void markRead(LocalDateTime readAt) {
        LocalDateTime timestamp = readAt != null ? readAt : LocalDateTime.now();
        if (deliveredAt != null && timestamp.isBefore(deliveredAt)) {
            timestamp = deliveredAt;
        }
        markDelivered(timestamp);
        if (this.readAt == null) {
            this.readAt = timestamp;
        }
    }
}
