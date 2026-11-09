package vn.chat.common.enums;

public enum GroupRole {
    MEMBER("Thành viên"),
    ADMIN("Trưởng nhóm");

    private final String displayName;

    GroupRole(String displayName) {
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

