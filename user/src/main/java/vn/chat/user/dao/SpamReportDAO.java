package vn.chat.user.dao;

import vn.chat.common.enums.SpamReportStatus;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.SpamReport;

/**
 * SpamReportDAO - Lưu báo cáo spam phía người dùng (USR-05.01).
 * Phân công: [TV3] Phụ trách chính. U12 (giao diện của TV2) gọi qua SpamReportBUS.
 */
public class SpamReportDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    /** Đã có báo cáo PENDING của reporter đối với reportedUser chưa. */
    public boolean existsPending(long reporterId, long reportedUserId) {
        return db.getSpamReports().stream().anyMatch(r ->
                r.getReporterId() == reporterId
                        && r.getReportedUserId() == reportedUserId
                        && r.getStatus() == SpamReportStatus.PENDING);
    }

    public SpamReport insert(long reporterId, long reportedUserId, Long messageId, String reason) {
        SpamReport report = new SpamReport(db.nextSpamReportId(), reporterId, reportedUserId,
                messageId, reason, SpamReportStatus.PENDING);
        db.getSpamReports().add(report);
        return report;
    }
}
