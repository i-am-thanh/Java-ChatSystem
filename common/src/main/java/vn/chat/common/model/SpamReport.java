package vn.chat.common.model;

import vn.chat.common.enums.SpamReportStatus;

import java.io.Serializable;
import java.time.LocalDateTime;

public class SpamReport implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long reporterId;
    private Long reportedUserId;
    private Long messageId;
    private String reason;
    private SpamReportStatus status;
    private LocalDateTime reportedAt;

    public SpamReport() {
        this.status = SpamReportStatus.PENDING;
        this.reportedAt = LocalDateTime.now();
    }

    public SpamReport(Long id, Long reporterId, Long reportedUserId, Long messageId,
                      String reason, SpamReportStatus status) {
        this.id = id;
        this.reporterId = reporterId;
        this.reportedUserId = reportedUserId;
        this.messageId = messageId;
        this.reason = reason;
        this.status = status != null ? status : SpamReportStatus.PENDING;
        this.reportedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getReporterId() {
        return reporterId;
    }

    public void setReporterId(Long reporterId) {
        this.reporterId = reporterId;
    }

    public Long getReportedUserId() {
        return reportedUserId;
    }

    public void setReportedUserId(Long reportedUserId) {
        this.reportedUserId = reportedUserId;
    }

    public Long getMessageId() {
        return messageId;
    }

    public void setMessageId(Long messageId) {
        this.messageId = messageId;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public SpamReportStatus getStatus() {
        return status;
    }

    public void setStatus(SpamReportStatus status) {
        this.status = status;
    }

    public LocalDateTime getReportedAt() {
        return reportedAt;
    }

    public void setReportedAt(LocalDateTime reportedAt) {
        this.reportedAt = reportedAt;
    }
}

