package vn.chat.common.enums;

public enum SpamReportStatus {
    PENDING("Chờ xử lý"),
    RESOLVED("Đã xử lý (Khóa TK)"),
    DISMISSED("Bác bỏ / Bỏ qua");

    private final String displayName;

    SpamReportStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}

