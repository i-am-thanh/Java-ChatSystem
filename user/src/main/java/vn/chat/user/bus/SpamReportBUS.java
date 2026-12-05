package vn.chat.user.bus;

import vn.chat.common.model.SpamReport;
import vn.chat.user.dao.SpamReportDAO;

/**
 * SpamReportBUS - Nghiệp vụ báo cáo spam phía người dùng (USR-05.01).
 * Phân công: [TV3] Phụ trách chính. ReportSpamDialog (U12, giao diện của TV2) gọi lớp này.
 *
 * Quy tắc (theo Requirement Analysis, Module 5):
 * - Bắt buộc có lý do; thời gian báo cáo do hệ thống ghi.
 * - Không báo cáo chính mình.
 * - Không báo trùng khi đã có báo cáo đang chờ xử lý (giống cơ chế lời mời kết bạn).
 * - Không tự động khóa người bị báo cáo; Admin xử lý ở A04.
 */
public class SpamReportBUS {
    private final Object session=vn.chat.user.net.ClientRuntime.sessionToken();

    private final SpamReportDAO spamReportDAO = new SpamReportDAO();

    public boolean hasPendingReport(long reporterId, long reportedUserId) {
        if(session!=null){
            var payload=vn.chat.user.net.RemoteChatData.data("reportedUserId",reportedUserId,"checkOnly",true);
            return vn.chat.user.net.ClientRuntime.callForSession(session,"SPAM_REPORT_CREATE",payload).get("pending").getAsBoolean();
        }
        return spamReportDAO.existsPending(reporterId, reportedUserId);
    }

    /**
     * @throws IllegalArgumentException khi lý do trống hoặc tự báo cáo chính mình
     * @throws IllegalStateException    khi đã có báo cáo đang chờ xử lý
     */
    public SpamReport report(long reporterId, long reportedUserId, Long messageId, String reason) {
        reason=validateReason(reason);
        if (reporterId == reportedUserId) {
            throw new IllegalArgumentException("Không thể báo cáo chính mình.");
        }
        if(session!=null){
            var payload=vn.chat.user.net.RemoteChatData.data("reportedUserId",reportedUserId,"messageId",messageId,"reason",reason);
            return vn.chat.user.net.ClientRuntime.JSON.fromJson(vn.chat.user.net.ClientRuntime.callForSession(session,"SPAM_REPORT_CREATE",payload).get("report"),SpamReport.class);
        }
        if (hasPendingReport(reporterId, reportedUserId)) {
            throw new IllegalStateException("Bạn đã báo cáo người này và báo cáo đang chờ xử lý.");
        }
        return spamReportDAO.insert(reporterId, reportedUserId, messageId, reason.trim());
    }
    public static String validateReason(String reason){
        if(reason==null||reason.isBlank())throw new IllegalArgumentException("Vui lòng nhập lý do báo cáo.");
        if(reason.trim().length()>1000)throw new IllegalArgumentException("Lý do tối đa 1000 ký tự.");return reason.trim();
    }
}
