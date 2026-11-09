package vn.chat.common.enums;

public enum AccountStatus {
    ACTIVE("Đang hoạt động"),
    LOCKED("Bị khóa");

    private final String displayName;

    AccountStatus(String displayName) {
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

