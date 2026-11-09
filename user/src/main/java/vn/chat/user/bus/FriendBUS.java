package vn.chat.user.bus;

import vn.chat.common.model.FriendRequest;
import vn.chat.common.model.User;
import vn.chat.user.dao.FriendDAO;

import java.util.Collections;
import java.util.List;

/**
 * FriendBUS - Xử lý nghiệp vụ quản lý bạn bè và kết bạn.
 * Phân công: [TV1] Phụ trách chính (U05, U06, U07, U08)
 */
public class FriendBUS {

    private final FriendDAO friendDAO = new FriendDAO();

    /**
     * TODO: [TV1] Lấy danh sách bạn bè của người dùng (U05)
     */
    public List<User> getFriends(long userId) {
        // TODO: [TV1] Hoàn thiện truy vấn danh sách bạn bè
        return friendDAO.findFriendsByUserId(userId);
    }

    /**
     * TODO: [TV1] Gửi lời mời kết bạn (U06)
     */
    public boolean sendFriendRequest(long senderId, long receiverId) {
        // TODO: [TV1] Kiểm tra đã là bạn chưa, đã gửi lời mời chưa, có bị chặn không
        return friendDAO.insertFriendRequest(senderId, receiverId);
    }

    /**
     * TODO: [TV1] Chấp nhận hoặc từ chối lời mời kết bạn (U06)
     */
    public boolean respondFriendRequest(long requestId, boolean accept) {
        // TODO: [TV1] Cập nhật trạng thái ACCEPTED / REJECTED
        return friendDAO.updateFriendRequest(requestId, accept);
    }

    /**
     * TODO: [TV1] Hủy kết bạn hoặc chặn người dùng (U08)
     */
    public boolean unfriendOrBlock(long userId, long targetId, boolean block) {
        // TODO: [TV1] Xóa quan hệ bạn bè hoặc thêm vào danh sách block
        return friendDAO.removeFriendshipOrBlock(userId, targetId, block);
    }
}
