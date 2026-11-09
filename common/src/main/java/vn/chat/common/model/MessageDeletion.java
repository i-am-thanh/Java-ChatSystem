package vn.chat.common.model;

import java.io.Serializable;
import java.time.LocalDateTime;

public class MessageDeletion implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long messageId;
    private Long userId;
    private LocalDateTime deletedAt;

    public MessageDeletion() {
        this.deletedAt = LocalDateTime.now();
    }

    public MessageDeletion(Long id, Long messageId, Long userId) {
        this.id = id;
        this.messageId = messageId;
        this.userId = userId;
        this.deletedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getMessageId() {
        return messageId;
    }

    public void setMessageId(Long messageId) {
        this.messageId = messageId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public LocalDateTime getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(LocalDateTime deletedAt) {
        this.deletedAt = deletedAt;
    }
}

