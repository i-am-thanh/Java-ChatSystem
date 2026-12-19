package vn.chat.server.dao.stats;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.hibernate.Session;
import vn.chat.server.entity.AccountEntity;
import vn.chat.server.handler.auth.AccountJson;

import java.text.Collator;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * DAO PostgreSQL/Hibernate tối ưu cho toàn bộ thống kê & biểu đồ (A05 - A09, NFR-09).
 * Tất cả truy vấn thống kê gom bằng SQL tổng hợp hoặc đọc bảng cạnh 1 lượt, tránh N+1 query.
 * Phân công: [TV3].
 */
public final class StatisticsRepository {

    public static final int DEFAULT_PAGE_SIZE = 10;
    public static final int MAX_PAGE_SIZE = 20;
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    // ===================== A05: Người dùng đăng ký mới =====================

    /** Các kiểu sắp xếp A05 mà giao diện hỗ trợ (ADM-05.03). */
    public static final Set<String> REGISTRATION_SORTS = Set.of("CREATED_NEWEST", "CREATED_OLDEST", "NAME_AZ", "NAME_ZA", "EMAIL_AZ", "EMAIL_ZA");

    /**
     * ADM-05.01..04. Khoảng ngày [from, to] tính theo giờ Việt Nam, lọc ở SQL bằng index created_at.
     * Từ khóa tên lọc chuỗi con không phân biệt hoa thường và dấu tiếng Việt (đ/Đ = d) trên họ tên hoặc username;
     * sắp xếp tên bằng Collator vi-VN; lọc và sắp xếp toàn bộ rồi mới phân trang để mọi trang nhất quán.
     */
    public JsonObject newRegistrations(Session session, LocalDate fromDate, LocalDate toDate,
                                       String nameKeyword, String sort, int offset, int limit) {
        int safeOffset = Math.max(0, offset);
        int safeLimit = Math.max(1, Math.min(limit <= 0 ? DEFAULT_PAGE_SIZE : limit, MAX_PAGE_SIZE));

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        Map<String, Object> params = new LinkedHashMap<>();
        if (fromDate != null) {
            where.append(" AND u.created_at >= :fromTime ");
            params.put("fromTime", fromDate.atStartOfDay(VN_ZONE).toInstant());
        }
        if (toDate != null) {
            where.append(" AND u.created_at < :toTime ");
            params.put("toTime", toDate.plusDays(1).atStartOfDay(VN_ZONE).toInstant());
        }
        var query = session.createNativeQuery("SELECT u.* FROM users u " + where, AccountEntity.class);
        params.forEach(query::setParameter);
        List<AccountEntity> inRange = query.getResultList();

        String keyword = fold(nameKeyword);
        List<AccountEntity> matched = new ArrayList<>();
        for (AccountEntity u : inRange) {
            if (keyword.isEmpty() || fold(u.fullName).contains(keyword) || fold(u.username).contains(keyword)
                    || fold(u.email).contains(keyword)) {
                matched.add(u);
            }
        }
        matched.sort(registrationOrder(sort));

        int total = matched.size();
        int start = Math.min(safeOffset, total);
        int end = Math.min(total, start + safeLimit);
        JsonArray items = new JsonArray();
        for (AccountEntity entity : matched.subList(start, end)) {
            items.add(AccountJson.user(entity));
        }

        JsonObject result = new JsonObject();
        result.add("users", items);
        result.addProperty("total", total);
        result.addProperty("offset", safeOffset);
        result.addProperty("nextOffset", end < total ? end : -1);
        return result;
    }

    private static Comparator<AccountEntity> registrationOrder(String sort) {
        Collator collator = Collator.getInstance(new Locale("vi", "VN"));
        Comparator<AccountEntity> byCreated = Comparator.comparing((AccountEntity u) -> u.createdAt)
                .thenComparingLong(u -> u.id);
        Comparator<AccountEntity> byName = Comparator.comparing((AccountEntity u) -> u.fullName, collator);
        Comparator<AccountEntity> byEmail = Comparator.comparing(
                (AccountEntity u) -> u.email == null ? "" : u.email.toLowerCase(Locale.ROOT));
        return switch (sort == null ? "CREATED_NEWEST" : sort.trim().toUpperCase(Locale.ROOT)) {
            case "EMAIL_AZ" -> byEmail.thenComparingLong(u -> u.id);
            case "EMAIL_ZA" -> byEmail.reversed().thenComparingLong(u -> u.id);
            case "CREATED_OLDEST" -> byCreated;
            case "NAME_AZ" -> byName.thenComparingLong(u -> u.id);
            case "NAME_ZA" -> byName.reversed().thenComparingLong(u -> u.id);
            default -> byCreated.reversed();
        };
    }

    /** Bỏ dấu tiếng Việt, đ/Đ thành d, chữ thường, trim (khớp cách lọc A03 và chế độ V1). */
    static String fold(String s) {
        if (s == null) {
            return "";
        }
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT).trim();
    }

    // ===================== A06: Biểu đồ đăng ký theo năm =====================

    /**
     * ADM-06.01..02: số người đăng ký theo 12 tháng của năm (giờ Việt Nam), tháng không có ai vẫn bằng 0.
     * Lọc năm bằng khoảng [01/01, 01/01 năm sau) để dùng index created_at; danh sách năm là dải liên tục
     * từ năm đăng ký sớm nhất tới muộn nhất, luôn có năm hiện tại.
     */
    public JsonObject monthlyRegistrations(Session session, int year) {
        int[] counts = new int[12];
        List<Object[]> rows = session.createNativeQuery(
                        "SELECT CAST(EXTRACT(MONTH FROM created_at AT TIME ZONE 'Asia/Ho_Chi_Minh') AS INTEGER) AS m, count(*) "
                                + "FROM users WHERE created_at >= :yearStart AND created_at < :yearEnd "
                                + "GROUP BY m ORDER BY m",
                        Object[].class)
                .setParameter("yearStart", LocalDate.of(year, 1, 1).atStartOfDay(VN_ZONE).toInstant())
                .setParameter("yearEnd", LocalDate.of(year + 1, 1, 1).atStartOfDay(VN_ZONE).toInstant())
                .getResultList();
        int total = 0;
        for (Object[] r : rows) {
            int month = ((Number) r[0]).intValue();
            int cnt = ((Number) r[1]).intValue();
            if (month >= 1 && month <= 12) {
                counts[month - 1] = cnt;
                total += cnt;
            }
        }

        Object[] bounds = session.createNativeQuery(
                        "SELECT CAST(EXTRACT(YEAR FROM min(created_at) AT TIME ZONE 'Asia/Ho_Chi_Minh') AS INTEGER), "
                                + "CAST(EXTRACT(YEAR FROM max(created_at) AT TIME ZONE 'Asia/Ho_Chi_Minh') AS INTEGER) FROM users",
                        Object[].class)
                .getSingleResult();
        int thisYear = LocalDate.now(VN_ZONE).getYear();
        int firstYear = bounds[0] instanceof Number n ? Math.min(n.intValue(), thisYear) : thisYear;
        int lastYear = bounds[1] instanceof Number n ? Math.max(n.intValue(), thisYear) : thisYear;

        JsonArray months = new JsonArray();
        for (int c : counts) {
            months.add(c);
        }
        JsonArray years = new JsonArray();
        for (int y = firstYear; y <= lastYear; y++) {
            years.add(y);
        }

        JsonObject result = new JsonObject();
        result.addProperty("year", year);
        result.add("months", months);
        result.addProperty("total", total);
        result.add("availableYears", years);
        return result;
    }

    // ===================== A07: Thống kê bạn bè (trực tiếp + phạm vi 2 bước) =====================

    public JsonObject friendStats(Session session, String nameKeyword, String operator, Integer filterValue,
                                  String sort, int offset, int limit) {
        int safeOffset = Math.max(0, offset);
        int safeLimit = Math.max(1, Math.min(limit <= 0 ? DEFAULT_PAGE_SIZE : limit, MAX_PAGE_SIZE));

        // Đọc toàn bộ đồ thị bạn bè trong 1 truy vấn nhẹ (2 cột bigint) để tính 1-step & 2-step chính xác không trùng
        List<Object[]> edges = session.createNativeQuery("SELECT user1_id, user2_id FROM friendships", Object[].class)
                .getResultList();
        Map<Long, Set<Long>> adj = new HashMap<>();
        for (Object[] e : edges) {
            long u1 = ((Number) e[0]).longValue();
            long u2 = ((Number) e[1]).longValue();
            adj.computeIfAbsent(u1, k -> new HashSet<>()).add(u2);
            adj.computeIfAbsent(u2, k -> new HashSet<>()).add(u1);
        }

        List<AccountEntity> users = session.createNativeQuery("SELECT u.* FROM users u", AccountEntity.class)
                .getResultList();

        record StatRow(AccountEntity user, int direct, int twoStep) { }
        List<StatRow> matched = new ArrayList<>();
        String op = operator == null ? "ALL" : operator.trim().toUpperCase(Locale.ROOT);
        // Lọc tên không phân biệt hoa thường và dấu tiếng Việt trên họ tên hoặc username, giống A05
        String keyword = fold(nameKeyword);

        for (AccountEntity u : users) {
            if (!keyword.isEmpty() && !fold(u.fullName).contains(keyword) && !fold(u.username).contains(keyword)) {
                continue;
            }
            Set<Long> directSet = adj.getOrDefault(u.id, Collections.emptySet());
            int directCount = directSet.size();
            if (!matchesOperator(op, directCount, filterValue)) {
                continue;
            }
            // ADM-07: Cột 2 gồm cả bạn trực tiếp và bạn của bạn trong 2 bước, không tính trùng, không tính chính mình
            Set<Long> withinTwoSteps = new HashSet<>(directSet);
            for (Long friendId : directSet) {
                withinTwoSteps.addAll(adj.getOrDefault(friendId, Collections.emptySet()));
            }
            withinTwoSteps.remove(u.id);
            matched.add(new StatRow(u, directCount, withinTwoSteps.size()));
        }

        Collator collator = Collator.getInstance(new Locale("vi", "VN"));
        Comparator<StatRow> cmp = switch (sort == null ? "CREATED_NEWEST" : sort.trim().toUpperCase(Locale.ROOT)) {
            case "CREATED_OLDEST" -> Comparator.comparing((StatRow r) -> r.user.createdAt).thenComparingLong(r -> r.user.id);
            case "NAME_AZ" -> Comparator.comparing((StatRow r) -> r.user.fullName, collator).thenComparingLong(r -> r.user.id);
            case "NAME_ZA" -> Comparator.comparing((StatRow r) -> r.user.fullName, collator).reversed().thenComparingLong(r -> r.user.id);
            default -> Comparator.comparing((StatRow r) -> r.user.createdAt).reversed().thenComparingLong(r -> -r.user.id);
        };
        matched.sort(cmp);

        int total = matched.size();
        int end = Math.min(total, safeOffset + safeLimit);
        JsonArray items = new JsonArray();
        for (int i = Math.min(safeOffset, total); i < end; i++) {
            StatRow r = matched.get(i);
            JsonObject item = new JsonObject();
            item.addProperty("userId", r.user.id);
            item.addProperty("username", r.user.username);
            item.addProperty("fullName", r.user.fullName);
            item.addProperty("createdAt", r.user.createdAt.atZone(VN_ZONE).toLocalDateTime().toString());
            item.addProperty("directFriends", r.direct);
            item.addProperty("friendsOfFriends", r.twoStep);
            items.add(item);
        }

        JsonObject result = new JsonObject();
        result.add("items", items);
        result.addProperty("total", total);
        result.addProperty("offset", safeOffset);
        result.addProperty("nextOffset", end < total ? end : -1);
        return result;
    }

    // ===================== A08: Thống kê người dùng hoạt động =====================

    public JsonObject activityStats(Session session, LocalDate fromDate, LocalDate toDate,
                                    String nameKeyword, String operator, Integer filterValue,
                                    String sort, int offset, int limit) {
        int safeOffset = Math.max(0, offset);
        int safeLimit = Math.max(1, Math.min(limit <= 0 ? DEFAULT_PAGE_SIZE : limit, MAX_PAGE_SIZE));

        StringBuilder openRange = new StringBuilder(" WHERE 1=1 ");
        StringBuilder msgRange = new StringBuilder(" WHERE m.recalled_at IS NULL ");
        Map<String, Object> params = new LinkedHashMap<>();

        if (fromDate != null) {
            Instant fromInstant = fromDate.atStartOfDay(VN_ZONE).toInstant();
            openRange.append(" AND e.opened_at >= :fromTime ");
            msgRange.append(" AND m.created_at >= :fromTime ");
            params.put("fromTime", fromInstant);
        }
        if (toDate != null) {
            Instant toExclusive = toDate.plusDays(1).atStartOfDay(VN_ZONE).toInstant();
            openRange.append(" AND e.opened_at < :toTime ");
            msgRange.append(" AND m.created_at < :toTime ");
            params.put("toTime", toExclusive);
        }

        StringBuilder userFilter = new StringBuilder(" WHERE (coalesce(ao.opens, 0) > 0 OR coalesce(dc.partners, 0) > 0 OR coalesce(gc.groups_cnt, 0) > 0) ");
        String op = operator == null ? "ALL" : operator.trim().toUpperCase(Locale.ROOT);
        if (!"ALL".equals(op) && filterValue != null) {
            String sqlOp = switch (op) {
                case "EQUAL" -> "=";
                case "LESS" -> "<";
                case "GREATER" -> ">";
                default -> null;
            };
            if (sqlOp != null) {
                userFilter.append(" AND coalesce(ao.opens, 0) ").append(sqlOp).append(" :opVal ");
                params.put("opVal", filterValue);
            }
        }

        String cte = "WITH ao AS (SELECT e.user_id, count(*) AS opens FROM app_open_events e " + openRange + " GROUP BY e.user_id), "
                + "dc AS (SELECT m.sender_id AS user_id, count(DISTINCT cm.user_id) AS partners "
                + "  FROM messages m "
                + "  JOIN conversations c ON c.id = m.conversation_id AND c.type = 'DIRECT' "
                + "  JOIN conversation_members cm ON cm.conversation_id = c.id AND cm.user_id <> m.sender_id "
                + msgRange + " GROUP BY m.sender_id), "
                + "gc AS (SELECT m.sender_id AS user_id, count(DISTINCT m.conversation_id) AS groups_cnt "
                + "  FROM messages m "
                + "  JOIN conversations c ON c.id = m.conversation_id AND c.type = 'GROUP' "
                + msgRange + " GROUP BY m.sender_id) ";

        String fromClause = " FROM users u "
                + "LEFT JOIN ao ON ao.user_id = u.id "
                + "LEFT JOIN dc ON dc.user_id = u.id "
                + "LEFT JOIN gc ON gc.user_id = u.id "
                + userFilter;

        // Ngày tạo sắp ở SQL (đủ độ chính xác của created_at); tên và số lần mở app sắp lại bằng Collator vi-VN như A07
        String sortKey = sort == null ? "CREATED_NEWEST" : sort.trim().toUpperCase(Locale.ROOT);
        String orderBy = "CREATED_OLDEST".equals(sortKey)
                ? " ORDER BY u.created_at ASC, u.id ASC "
                : " ORDER BY u.created_at DESC, u.id DESC ";

        var listQuery = session.createNativeQuery(
                cte + "SELECT u.id, u.username, u.full_name, "
                        + "to_char(u.created_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD\"T\"HH24:MI:SS'), "
                        + "coalesce(ao.opens, 0), coalesce(dc.partners, 0), coalesce(gc.groups_cnt, 0) "
                        + fromClause + orderBy,
                Object[].class);
        params.forEach(listQuery::setParameter);
        List<Object[]> rows = listQuery.getResultList();

        // Lọc tên không phân biệt hoa thường và dấu tiếng Việt trên họ tên hoặc username, giống A05;
        // lọc và sắp xếp toàn bộ rồi mới phân trang để mọi trang nhất quán.
        String keyword = fold(nameKeyword);
        List<Object[]> matched = new ArrayList<>();
        for (Object[] r : rows) {
            if (keyword.isEmpty() || fold((String) r[2]).contains(keyword) || fold((String) r[1]).contains(keyword)) {
                matched.add(r);
            }
        }
        Comparator<Object[]> order = activityOrder(sortKey);
        if (order != null) {
            matched.sort(order);
        }

        int total = matched.size();
        int start = Math.min(safeOffset, total);
        int end = Math.min(total, start + safeLimit);

        JsonArray items = new JsonArray();
        for (Object[] r : matched.subList(start, end)) {
            JsonObject item = new JsonObject();
            item.addProperty("userId", ((Number) r[0]).longValue());
            item.addProperty("username", r[1].toString());
            item.addProperty("fullName", r[2].toString());
            item.addProperty("createdAt", r[3].toString());
            item.addProperty("appOpens", ((Number) r[4]).intValue());
            item.addProperty("directChatPartners", ((Number) r[5]).intValue());
            item.addProperty("groupsChatted", ((Number) r[6]).intValue());
            items.add(item);
        }

        JsonObject result = new JsonObject();
        result.add("items", items);
        result.addProperty("total", total);
        result.addProperty("offset", safeOffset);
        result.addProperty("nextOffset", end < total ? end : -1);
        return result;
    }

    /** Thứ tự A08 theo tên/số lần mở app (hàng: id, username, full_name, created_at, opens, ...); null = giữ thứ tự SQL. */
    private static Comparator<Object[]> activityOrder(String sortKey) {
        Collator collator = Collator.getInstance(new Locale("vi", "VN"));
        Comparator<Object[]> byName = Comparator.comparing((Object[] r) -> (String) r[2], collator);
        Comparator<Object[]> byOpens = Comparator.comparingInt((Object[] r) -> ((Number) r[4]).intValue());
        Comparator<Object[]> byId = Comparator.comparingLong((Object[] r) -> ((Number) r[0]).longValue());
        return switch (sortKey) {
            case "OPENS_DESC" -> byOpens.reversed().thenComparing(byName).thenComparing(byId);
            case "OPENS_ASC" -> byOpens.thenComparing(byName).thenComparing(byId);
            case "NAME_AZ" -> byName.thenComparing(byId);
            case "NAME_ZA" -> byName.reversed().thenComparing(byId);
            default -> null;
        };
    }

    // ===================== A09: Biểu đồ hoạt động theo năm =====================

    public JsonObject monthlyActivity(Session session, int year) {
        int[] activeUsers = new int[12];
        int[] totalOpens = new int[12];

        List<Object[]> rows = session.createNativeQuery(
                        "SELECT CAST(EXTRACT(MONTH FROM opened_at AT TIME ZONE 'Asia/Ho_Chi_Minh') AS INTEGER) AS m, "
                                + "count(DISTINCT user_id), count(*) "
                                + "FROM app_open_events "
                                + "WHERE EXTRACT(YEAR FROM opened_at AT TIME ZONE 'Asia/Ho_Chi_Minh') = :yr "
                                + "GROUP BY m ORDER BY m",
                        Object[].class)
                .setParameter("yr", year)
                .getResultList();

        for (Object[] r : rows) {
            int month = ((Number) r[0]).intValue();
            if (month >= 1 && month <= 12) {
                activeUsers[month - 1] = ((Number) r[1]).intValue();
                totalOpens[month - 1] = ((Number) r[2]).intValue();
            }
        }

        long yearlyUniqueUsers = ((Number) session.createNativeQuery(
                        "SELECT count(DISTINCT user_id) FROM app_open_events "
                                + "WHERE EXTRACT(YEAR FROM opened_at AT TIME ZONE 'Asia/Ho_Chi_Minh') = :yr",
                        Object.class)
                .setParameter("yr", year)
                .getSingleResult()).longValue();

        List<Object> yearRows = session.createNativeQuery(
                        "SELECT DISTINCT CAST(EXTRACT(YEAR FROM opened_at AT TIME ZONE 'Asia/Ho_Chi_Minh') AS INTEGER) AS y "
                                + "FROM app_open_events ORDER BY y",
                        Object.class)
                .getResultList();

        JsonArray monthsArr = new JsonArray();
        JsonArray opensArr = new JsonArray();
        for (int i = 0; i < 12; i++) {
            monthsArr.add(activeUsers[i]);
            opensArr.add(totalOpens[i]);
        }

        Set<Integer> yearSet = new TreeSet<>();
        yearSet.add(LocalDate.now(VN_ZONE).getYear());
        for (Object y : yearRows) {
            if (y instanceof Number n) {
                yearSet.add(n.intValue());
            }
        }
        JsonArray yearsArr = new JsonArray();
        for (Integer y : yearSet) {
            yearsArr.add(y);
        }

        JsonObject result = new JsonObject();
        result.addProperty("year", year);
        result.add("months", monthsArr);
        result.add("monthlyOpens", opensArr);
        result.addProperty("yearlyActiveUsers", yearlyUniqueUsers);
        result.add("availableYears", yearsArr);
        return result;
    }

    private static boolean matchesOperator(String op, int actual, Integer target) {
        if ("ALL".equals(op) || target == null) {
            return true;
        }
        return switch (op) {
            case "EQUAL" -> actual == target;
            case "LESS" -> actual < target;
            case "GREATER" -> actual > target;
            default -> true;
        };
    }
}
