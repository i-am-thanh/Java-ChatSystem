package vn.chat.admin.dao;

import vn.chat.common.enums.SpamReportStatus;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.SpamReport;

import java.util.List;

public class SpamDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public List<SpamReport> findAllReports() {
        return db.getSpamReports();
    }

    public boolean resolveReport(long reportId, boolean lockSpammer) {
        return db.getSpamReports().stream()
                .filter(r -> r.getId() == reportId)
                .findFirst()
                .map(r -> {
                    r.setStatus(SpamReportStatus.RESOLVED);
                    return true;
                }).orElse(false);
    }
}
