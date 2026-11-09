package vn.chat.admin.bus;

import vn.chat.admin.dao.AdminGroupDAO;
import vn.chat.common.model.Conversation;

import java.util.List;

/**
 * AdminGroupBUS - Xử lý nghiệp vụ quản lý nhóm trò chuyện dành cho Admin (A03).
 * Phân công: [TV2] Phụ trách chính
 */
public class AdminGroupBUS {

    private final AdminGroupDAO adminGroupDAO = new AdminGroupDAO();

    public List<Conversation> getAllGroups() {
        // TODO: [TV2] Lấy danh sách toàn bộ nhóm chat (A03)
        return adminGroupDAO.findAllGroups();
    }
}
