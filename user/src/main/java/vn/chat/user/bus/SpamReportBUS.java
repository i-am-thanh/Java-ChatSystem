package vn.chat.user.bus;

import vn.chat.common.model.SpamReport;
import vn.chat.user.dao.SpamReportDAO;
import vn.chat.user.net.ClientRuntime;

/**
 * SpamReportBUS - Nghiệp vụ báo cáo spam phía người dùng (USR-05.01).
 * Phân công: [TV3] Phụ trách chính. ReportSpamDialog (U12) gọi lớp này.
 *
 * Quy tắc (theo Requirement Analysis, Module 5):
 * - Bắt buộc có lý do (tối đa 1000 ký tự); thời gian báo cáo do hệ thống ghi.
 * - Không báo cáo chính mình.
 * - Không báo trùng khi đã có báo cáo đang chờ xử lý (server kiểm tra nguyên tử ở chế độ V2).
 * - Không tự động khóa người bị báo cáo; Admin xử lý ở A04.
 */
public class SpamReportBUS {

    public static final int MAX_REASON_LENGTH = 1000;

    private final SpamReportDAO spamReportDAO = new SpamReportDAO();
    private final Object session = ClientRuntime.sessionToken();

    public boolean isRemote() {
        return session != null;
    }

    public boolean hasPendingReport(long reporterId, long reportedUserId) {
        if (session != null) {
            return false; // Ở chế độ server, SPAM_REPORT_CREATE kiểm tra trùng PENDING nguyên tử.
        }
        return spamReportDAO.existsPending(reporterId, reportedUserId);
    }

    /**
     * @throws IllegalArgumentException khi lý do trống, quá dài hoặc tự báo cáo chính mình
     * @throws IllegalStateException    khi đã có báo cáo đang chờ xử lý hoặc lỗi từ server
     */
    public SpamReport report(long reporterId, long reportedUserId, Long messageId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập lý do báo cáo.");
        }
        String trimmed = reason.trim();
        if (trimmed.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("Lý do báo cáo tối đa " + MAX_REASON_LENGTH + " ký tự.");
        }
        if (reporterId == reportedUserId) {
            throw new IllegalArgumentException("Không thể báo cáo chính mình.");
        }
        if (session != null) {
            try {
                return spamReportDAO.insertRemote(session, reportedUserId, messageId, trimmed);
            } catch (ClientRuntime.RemoteFailure e) {
                if ("INVALID_REQUEST".equals(e.code())) {
                    throw new IllegalArgumentException(e.getMessage(), e);
                }
                if ("CONFLICT".equals(e.code())) {
                    throw new IllegalStateException(e.getMessage(), e);
                }
                throw e;
            }
        }
        if (hasPendingReport(reporterId, reportedUserId)) {
            throw new IllegalStateException("Bạn đã báo cáo người này và báo cáo đang chờ xử lý.");
        }
        return spamReportDAO.insert(reporterId, reportedUserId, messageId, trimmed);
    }
}
