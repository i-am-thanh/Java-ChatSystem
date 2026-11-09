package vn.chat.common.enums;

public enum FriendRequestStatus {
    PENDING("Chờ chấp nhận"),
    ACCEPTED("Đã đồng ý"),
    REJECTED("Đã từ chối");

    private final String displayName;

    FriendRequestStatus(String displayName) {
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

