package vn.chat.common.model;

import java.io.Serializable;
import java.time.LocalDateTime;

public class AppOpenEvent implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long userId;
    private LocalDateTime openedAt;

    public AppOpenEvent() {
        this.openedAt = LocalDateTime.now();
    }

    public AppOpenEvent(Long id, Long userId, LocalDateTime openedAt) {
        this.id = id;
        this.userId = userId;
        this.openedAt = openedAt != null ? openedAt : LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public LocalDateTime getOpenedAt() {
        return openedAt;
    }

    public void setOpenedAt(LocalDateTime openedAt) {
        this.openedAt = openedAt;
    }
}

