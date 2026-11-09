package vn.chat.common.model;

import java.io.Serializable;
import java.time.LocalDateTime;

public class Friendship implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long user1Id;
    private Long user2Id;
    private LocalDateTime createdAt;

    public Friendship() {
        this.createdAt = LocalDateTime.now();
    }

    public Friendship(Long id, Long user1Id, Long user2Id) {
        this.id = id;
        this.user1Id = user1Id;
        this.user2Id = user2Id;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUser1Id() {
        return user1Id;
    }

    public void setUser1Id(Long user1Id) {
        this.user1Id = user1Id;
    }

    public Long getUser2Id() {
        return user2Id;
    }

    public void setUser2Id(Long user2Id) {
        this.user2Id = user2Id;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public boolean contains(Long userId) {
        return (user1Id != null && user1Id.equals(userId)) || (user2Id != null && user2Id.equals(userId));
    }

    public Long getOtherUserId(Long currentUserId) {
        if (user1Id != null && user1Id.equals(currentUserId)) {
            return user2Id;
        } else if (user2Id != null && user2Id.equals(currentUserId)) {
            return user1Id;
        }
        return null;
    }
}

