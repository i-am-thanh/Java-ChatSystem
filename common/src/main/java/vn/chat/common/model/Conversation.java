package vn.chat.common.model;

import vn.chat.common.enums.ConversationType;

import java.io.Serializable;
import java.time.LocalDateTime;

public class Conversation implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private String name; // Name for group chat, or null/empty for direct chat
    private ConversationType type;
    private boolean encrypted; // E2EE flag
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Conversation() {
        this.type = ConversationType.DIRECT;
        this.encrypted = false;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public Conversation(Long id, String name, ConversationType type, boolean encrypted) {
        this.id = id;
        this.name = name;
        this.type = type != null ? type : ConversationType.DIRECT;
        this.encrypted = encrypted;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public ConversationType getType() {
        return type;
    }

    public void setType(ConversationType type) {
        this.type = type;
    }

    public boolean isEncrypted() {
        return encrypted;
    }

    public void setEncrypted(boolean encrypted) {
        this.encrypted = encrypted;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}

