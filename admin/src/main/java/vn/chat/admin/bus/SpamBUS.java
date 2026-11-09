package vn.chat.admin.bus;

import vn.chat.admin.dao.SpamDAO;
import vn.chat.common.model.SpamReport;

import java.util.List;

/**
 * SpamBUS - Xử lý nghiệp vụ danh sách báo cáo spam và khóa tài khoản (A04).
 * Phân công: [TV3] Phụ trách chính
 */
public class SpamBUS {

    private final SpamDAO spamDAO = new SpamDAO();

    public List<SpamReport> getAllReports() {
        // TODO: [TV3] Lấy danh sách toàn bộ báo cáo spam (A04)
        return spamDAO.findAllReports();
    }

    public boolean resolveReport(long reportId, boolean lockSpammer) {
        // TODO: [TV3] Xử lý báo cáo và khóa người dùng nếu vi phạm (A04)
        return spamDAO.resolveReport(reportId, lockSpammer);
    }
}
