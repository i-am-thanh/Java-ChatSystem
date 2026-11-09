package vn.chat.common.enums;

public enum ConversationType {
    DIRECT("Trực tiếp 1-1"),
    GROUP("Nhóm chat");

    private final String displayName;

    ConversationType(String displayName) {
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

