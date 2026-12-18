package vn.chat.server.handler.stats;

import com.google.gson.JsonObject;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.stats.StatisticsRepository;
import vn.chat.server.handler.admin.AdminJson;
import vn.chat.server.handler.auth.BusinessError;
import vn.chat.server.handler.auth.LoginService;
import vn.chat.server.net.RequestContext;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/**
 * Handler phía Server cho toàn bộ thống kê & biểu đồ Quản trị (A05 - A09, NFR-09, NFR-12).
 * Phân công: [TV3].
 */
public final class StatisticsService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_KEYWORD = 200;

    private final LoginService login;
    private final StatisticsRepository repository = new StatisticsRepository();

    public StatisticsService(LoginService login) {
        this.login = Objects.requireNonNull(login, "login");
    }

    /** A05 (ADM-05.01..04): Người dùng đăng ký mới theo khoảng thời gian, lọc họ tên, sắp xếp. */
    public JsonObject newRegistrations(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        LocalDate from = AdminJson.optionalDate(payload, "fromDate");
        LocalDate to = AdminJson.optionalDate(payload, "toDate");
        AdminJson.validateDateRange(from, to);
        String name = AdminJson.optionalString(payload, "name");
        if (name != null && name.trim().length() > MAX_KEYWORD) {
            throw new BusinessError("INVALID_REQUEST", "Từ khóa tên/email tối đa " + MAX_KEYWORD + " ký tự.");
        }
        String sort = AdminJson.optionalString(payload, "sort");
        if (sort != null && !sort.isBlank()
                && !StatisticsRepository.REGISTRATION_SORTS.contains(sort.trim().toUpperCase(java.util.Locale.ROOT))) {
            throw new BusinessError("INVALID_REQUEST",
                    "Kiểu sắp xếp không hợp lệ (CREATED_NEWEST, CREATED_OLDEST, NAME_AZ, NAME_ZA, EMAIL_AZ, EMAIL_ZA).");
        }
        int offset = AdminJson.optionalInt(payload, "offset", 0);
        int limit = AdminJson.optionalInt(payload, "limit", StatisticsRepository.DEFAULT_PAGE_SIZE);

        return HibernateUtil.inTransaction(
                s -> repository.newRegistrations(s, from, to, name, sort, offset, limit));
    }

    /** A06 (ADM-06.01..02): Biểu đồ đăng ký mới theo 12 tháng của năm được chọn. */
    public JsonObject monthlyRegistrations(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        int year = AdminJson.optionalInt(payload, "year", LocalDate.now(VN_ZONE).getYear());
        validateYear(year);
        return HibernateUtil.inTransaction(s -> repository.monthlyRegistrations(s, year));
    }

    /** A07 (ADM-07.01..04): Thống kê bạn bè trực tiếp & bạn của bạn (phạm vi 2 bước, không trùng). */
    public JsonObject friendStats(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        String name = AdminJson.optionalString(payload, "name");
        String operator = AdminJson.optionalString(payload, "operator");
        Integer value = AdminJson.optionalInteger(payload, "value");
        validateOperator(operator, value);
        String sort = AdminJson.optionalString(payload, "sort");
        int offset = AdminJson.optionalInt(payload, "offset", 0);
        int limit = AdminJson.optionalInt(payload, "limit", StatisticsRepository.DEFAULT_PAGE_SIZE);

        return HibernateUtil.inTransaction(
                s -> repository.friendStats(s, name, operator, value, sort, offset, limit));
    }

    /** A08 (ADM-08.01..06): Thống kê hoạt động (mở app, số người chat, số nhóm chat) theo khoảng ngày. */
    public JsonObject activityStats(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        LocalDate from = AdminJson.optionalDate(payload, "fromDate");
        LocalDate to = AdminJson.optionalDate(payload, "toDate");
        AdminJson.validateDateRange(from, to);
        String name = AdminJson.optionalString(payload, "name");
        String operator = AdminJson.optionalString(payload, "operator");
        Integer value = AdminJson.optionalInteger(payload, "value");
        validateOperator(operator, value);
        String sort = AdminJson.optionalString(payload, "sort");
        int offset = AdminJson.optionalInt(payload, "offset", 0);
        int limit = AdminJson.optionalInt(payload, "limit", StatisticsRepository.DEFAULT_PAGE_SIZE);

        return HibernateUtil.inTransaction(
                s -> repository.activityStats(s, from, to, name, operator, value, sort, offset, limit));
    }

    /** A09 (ADM-09.01..02): Biểu đồ số người dùng hoạt động (mở app) theo 12 tháng của năm. */
    public JsonObject monthlyActivity(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        int year = AdminJson.optionalInt(payload, "year", LocalDate.now(VN_ZONE).getYear());
        validateYear(year);
        return HibernateUtil.inTransaction(s -> repository.monthlyActivity(s, year));
    }

    private static void validateYear(int year) {
        if (year < 2000 || year > 2100) {
            throw new BusinessError("INVALID_REQUEST", "Năm thống kê không hợp lệ: " + year);
        }
    }

    private static void validateOperator(String operator, Integer value) {
        if (operator == null || operator.isBlank() || "ALL".equalsIgnoreCase(operator)) {
            return;
        }
        String op = operator.trim().toUpperCase();
        if (!op.equals("EQUAL") && !op.equals("LESS") && !op.equals("GREATER")) {
            throw new BusinessError("INVALID_REQUEST", "Toán tử lọc không hợp lệ (ALL, EQUAL, LESS, GREATER).");
        }
        if (value == null || value < 0) {
            throw new BusinessError("INVALID_REQUEST", "Giá trị lọc phải là số nguyên không âm.");
        }
    }
}
