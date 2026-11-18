package vn.chat.common.model;

import vn.chat.common.enums.GroupRole;

import java.io.Serializable;
import java.time.LocalDateTime;

public class ConversationMember implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long conversationId;
    private Long userId;
    private GroupRole role;
    private LocalDateTime joinedAt;
    /** Mốc "xóa toàn bộ lịch sử" phía thành viên này (USR-03.06); null = chưa xóa. */
    private LocalDateTime clearedBefore;
    /** null = thành viên hiện tại; giữ mốc xóa lịch sử khi rời nhóm (contract V1). */
    private LocalDateTime leftAt;

    public ConversationMember() {
        this.role = GroupRole.MEMBER;
        this.joinedAt = LocalDateTime.now();
    }

    public ConversationMember(Long id, Long conversationId, Long userId, GroupRole role) {
        this.id = id;
        this.conversationId = conversationId;
        this.userId = userId;
        this.role = role != null ? role : GroupRole.MEMBER;
        this.joinedAt = LocalDateTime.now();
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

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public GroupRole getRole() {
        return role;
    }

    public void setRole(GroupRole role) {
        this.role = role;
    }

    public LocalDateTime getJoinedAt() {
        return joinedAt;
    }

    public void setJoinedAt(LocalDateTime joinedAt) {
        this.joinedAt = joinedAt;
    }

    public LocalDateTime getClearedBefore() {
        return clearedBefore;
    }

    public void setClearedBefore(LocalDateTime clearedBefore) {
        this.clearedBefore = clearedBefore;
    }

    public LocalDateTime getLeftAt() {
        return leftAt;
    }

    public void setLeftAt(LocalDateTime leftAt) {
        this.leftAt = leftAt;
    }
}

