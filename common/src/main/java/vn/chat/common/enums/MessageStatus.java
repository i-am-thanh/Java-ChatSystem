package vn.chat.common.enums;

/**
 * Trạng thái tin nhắn (USR-03: đã gửi, đã nhận, đã đọc).
 * Phân công: [TV2]
 */
public enum MessageStatus {
    SENT("Đã gửi"),
    DELIVERED("Đã nhận"),
    READ("Đã đọc");

    private final String displayName;

    MessageStatus(String displayName) {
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
