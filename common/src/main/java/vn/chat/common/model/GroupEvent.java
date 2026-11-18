package vn.chat.common.model;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;

/** Sự kiện nhóm riêng với Message: không receipt, thu hồi, tìm tin hoặc báo spam. */
public final class GroupEvent implements Serializable {
    private static final long serialVersionUID = 1L;

    public enum Type {
        CREATED, RENAMED, MEMBER_ADDED, MEMBER_REMOVED, MEMBER_LEFT,
        ADMIN_ASSIGNED, ADMIN_REMOVED, ADMIN_TRANSFERRED
    }

    private final Long id;
    private final Long conversationId;
    private final Long actorId;
    private final Long targetId;
    private final Type type;
    /** Bản chụp nội dung/tên tại thời điểm thao tác, không phụ thuộc hồ sơ đổi tên sau đó. */
    private final String content;
    private final LocalDateTime createdAt;

    public GroupEvent(Long id, Long conversationId, Long actorId, Long targetId,
                      Type type, String content, LocalDateTime createdAt) {
        this.id = Objects.requireNonNull(id);
        this.conversationId = Objects.requireNonNull(conversationId);
        this.actorId = actorId;
        this.targetId = targetId;
        this.type = Objects.requireNonNull(type);
        if (content == null || content.isBlank()) throw new IllegalArgumentException("Nội dung sự kiện trống.");
        this.content = content;
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public Long getId() { return id; }
    public Long getConversationId() { return conversationId; }
    public Long getActorId() { return actorId; }
    public Long getTargetId() { return targetId; }
    public Type getType() { return type; }
    public String getContent() { return content; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
