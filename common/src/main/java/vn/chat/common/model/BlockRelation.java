package vn.chat.common.model;

import java.io.Serializable;
import java.time.LocalDateTime;

public class BlockRelation implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long blockerId;
    private Long blockedId;
    private LocalDateTime createdAt;

    public BlockRelation() {
        this.createdAt = LocalDateTime.now();
    }

    public BlockRelation(Long id, Long blockerId, Long blockedId) {
        this.id = id;
        this.blockerId = blockerId;
        this.blockedId = blockedId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getBlockerId() {
        return blockerId;
    }

    public void setBlockerId(Long blockerId) {
        this.blockerId = blockerId;
    }

    public Long getBlockedId() {
        return blockedId;
    }

    public void setBlockedId(Long blockedId) {
        this.blockedId = blockedId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}

