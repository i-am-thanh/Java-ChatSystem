package vn.chat.common.model;

import vn.chat.common.enums.MessageStatus;

import java.io.Serializable;
import java.time.LocalDateTime;

public class Message implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long conversationId;
    private Long senderId;
    private String content;
    private MessageStatus status;
    private LocalDateTime recalledAt;   // null = chưa thu hồi
    private Long recalledBy;
    private LocalDateTime createdAt;

    public Message() {
        this.status = MessageStatus.SENT;
        this.createdAt = LocalDateTime.now();
    }

    public Message(Long id, Long conversationId, Long senderId, String content) {
        this.id = id;
        this.conversationId = conversationId;
        this.senderId = senderId;
        this.content = content;
        this.status = MessageStatus.SENT;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getConversationId() {
        return conversationId;
    }

    public void setConversationId(Long conversationId) {
        this.conversationId = conversationId;
    }

    public Long getSenderId() {
        return senderId;
    }

    public void setSenderId(Long senderId) {
        this.senderId = senderId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public MessageStatus getStatus() {
        return status;
    }

    public void setStatus(MessageStatus status) {
        this.status = status;
    }

    /** Tin đã bị thu hồi (với mọi người) hay chưa. */
    public boolean isRecalled() {
        return recalledAt != null;
    }

    /** Thu hồi tin nhắn với mọi người (USR-03.07). */
    public void recall(Long userId) {
        this.recalledBy = userId;
        this.recalledAt = LocalDateTime.now();
    }

    public LocalDateTime getRecalledAt() {
        return recalledAt;
    }

    public void setRecalledAt(LocalDateTime recalledAt) {
        this.recalledAt = recalledAt;
    }

    public Long getRecalledBy() {
        return recalledBy;
    }

    public void setRecalledBy(Long recalledBy) {
        this.recalledBy = recalledBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}

