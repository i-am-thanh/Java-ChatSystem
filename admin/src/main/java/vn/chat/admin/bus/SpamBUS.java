package vn.chat.admin.bus;

import vn.chat.admin.dao.SpamDAO;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.SpamReportStatus;
import vn.chat.common.model.Message;
import vn.chat.common.model.SpamReport;
import vn.chat.common.model.User;

import java.text.Collator;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * SpamBUS - Nghiệp vụ quản lý báo cáo spam (A04, ADM-04.01 đến ADM-04.05).
 * Phân công: [TV3]
 */
public class SpamBUS {

    /** Ô "Lọc người dùng": tìm theo người bị báo cáo hay người báo cáo. */
    public enum UserField {
        REPORTED("Người bị báo cáo"),
        REPORTER("Người báo cáo");

        private final String label;

        UserField(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Các kiểu sắp xếp theo Figma (ADM-04.02: theo thời gian hoặc username). */
    public enum SortOption {
        NEWEST("Mới nhất trước"),
        OLDEST("Cũ nhất trước"),
        REPORTED_AZ("Người bị báo · A–Z"),
        REPORTED_ZA("Người bị báo · Z–A"),
        REPORTER_AZ("Người báo · A–Z"),
        REPORTER_ZA("Người báo · Z–A");

        private final String label;

        SortOption(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final SpamDAO spamDAO = new SpamDAO();
    private final Collator collator = Collator.getInstance(new Locale("vi", "VN"));

    public List<SpamReport> getAllReports() {
        return spamDAO.findAllReports();
    }

    /**
     * Lọc theo username, khoảng ngày và sắp xếp. Trả về mọi trạng thái;
     * màn hình tự chia theo tab "Tất cả / Chờ xử lý / Đã xử lý".
     *
     * @throws IllegalArgumentException khi "Từ ngày" sau "Đến ngày"
     */
    public List<SpamReport> searchReports(UserField field, String usernameKeyword,
                                          LocalDate fromDate, LocalDate toDate, SortOption sort) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException("\"Từ ngày\" phải trước hoặc bằng \"Đến ngày\".");
        }
        String keyword = normalize(usernameKeyword);
        UserField f = field == null ? UserField.REPORTED : field;
        SortOption s = sort == null ? SortOption.NEWEST : sort;

        return spamDAO.findAllReports().stream()
                .filter(r -> inRange(r, fromDate, toDate))
                .filter(r -> keyword.isEmpty() || matchesUser(
                        f == UserField.REPORTER ? r.getReporterId() : r.getReportedUserId(), keyword))
                .sorted(comparator(s))
                .collect(Collectors.toList());
    }

    public static List<SpamReport> filterByStatus(List<SpamReport> reports, SpamReportStatus status) {
        if (status == null) {
            return reports;
        }
        return reports.stream().filter(r -> r.getStatus() == status).collect(Collectors.toList());
    }

    public static long count(List<SpamReport> reports, SpamReportStatus status) {
        return filterByStatus(reports, status).size();
    }

    /**
     * ADM-04.05: khóa tài khoản người bị báo cáo và đánh dấu báo cáo đã xử lý.
     *
     * @throws IllegalStateException nếu báo cáo không còn ở trạng thái chờ xử lý
     */
    public void lockReportedUser(long reportId) {
        if (SpamDAO.isRemote()) {
            // Server kiểm tra trạng thái chờ xử lý, khóa tài khoản, đóng báo cáo và thu hồi phiên trong một giao dịch.
            spamDAO.lockReportedUserRemote(reportId);
            return;
        }
        SpamReport report = requirePending(reportId);
        spamDAO.lockUser(report.getReportedUserId());
        spamDAO.updateReportStatus(reportId, SpamReportStatus.RESOLVED);
    }

    /** Bỏ qua báo cáo: không khóa ai, chỉ đánh dấu đã xử lý. */
    public void dismissReport(long reportId) {
        if (SpamDAO.isRemote()) {
            spamDAO.dismissReportRemote(reportId);
            return;
        }
        requirePending(reportId);
        spamDAO.updateReportStatus(reportId, SpamReportStatus.RESOLVED);
    }

    private SpamReport requirePending(long reportId) {
        SpamReport report = spamDAO.findReportById(reportId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy báo cáo " + code(reportId) + "."));
        if (report.getStatus() != SpamReportStatus.PENDING) {
            throw new IllegalStateException("Báo cáo " + code(reportId) + " đã được xử lý trước đó.");
        }
        return report;
    }

    public SpamReport getReport(long reportId) {
        return spamDAO.findReportById(reportId).orElse(null);
    }

    public User getUser(Long userId) {
        return userId == null ? null : spamDAO.findUserById(userId).orElse(null);
    }

    public Message getMessage(Long messageId) {
        return messageId == null ? null : spamDAO.findMessageById(messageId).orElse(null);
    }

    public boolean isLocked(Long userId) {
        User u = getUser(userId);
        return u != null && u.getStatus() == AccountStatus.LOCKED;
    }

    public long countReportsAgainst(long userId) {
        return spamDAO.countReportsAgainst(userId);
    }

    /** Mã hiển thị của báo cáo, ví dụ SR018. */
    public static String code(long reportId) {
        return String.format("SR%03d", reportId);
    }

    public String usernameOf(Long userId) {
        User u = getUser(userId);
        return u == null ? ("user#" + userId) : u.getUsername();
    }

    private boolean matchesUser(Long userId, String keyword) {
        User user = getUser(userId);
        return user != null && (normalize(user.getUsername()).contains(keyword)
                || normalize(user.getEmail()).contains(keyword));
    }

    private static boolean inRange(SpamReport r, LocalDate from, LocalDate to) {
        if (r.getReportedAt() == null) {
            return from == null && to == null;
        }
        LocalDate d = r.getReportedAt().toLocalDate();
        return (from == null || !d.isBefore(from)) && (to == null || !d.isAfter(to));
    }

    private Comparator<SpamReport> comparator(SortOption sort) {
        // Hai báo cáo cùng thời điểm (cùng giây) xếp theo mã: cũ nhất trước thì SR011 trước SR012, mới nhất trước thì ngược lại
        Comparator<SpamReport> byTime = Comparator.comparing(SpamReport::getReportedAt,
                        Comparator.nullsLast(Comparator.<java.time.LocalDateTime>naturalOrder()))
                .thenComparing(SpamReport::getId, Comparator.nullsLast(Comparator.<Long>naturalOrder()));
        Comparator<SpamReport> byReported = (a, b) -> collator.compare(usernameOf(a.getReportedUserId()),
                usernameOf(b.getReportedUserId()));
        Comparator<SpamReport> byReporter = (a, b) -> collator.compare(usernameOf(a.getReporterId()),
                usernameOf(b.getReporterId()));
        switch (sort) {
            case OLDEST:
                return byTime;
            case REPORTED_AZ:
                return byReported.thenComparing(byTime.reversed());
            case REPORTED_ZA:
                return byReported.reversed().thenComparing(byTime.reversed());
            case REPORTER_AZ:
                return byReporter.thenComparing(byTime.reversed());
            case REPORTER_ZA:
                return byReporter.reversed().thenComparing(byTime.reversed());
            case NEWEST:
            default:
                return byTime.reversed();
        }
    }

    private static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT).trim();
    }
}
