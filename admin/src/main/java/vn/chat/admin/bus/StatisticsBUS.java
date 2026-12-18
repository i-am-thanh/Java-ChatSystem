package vn.chat.admin.bus;

import vn.chat.admin.dao.StatisticsDAO;
import vn.chat.admin.net.AdminRuntime;
import vn.chat.common.enums.ConversationType;
import vn.chat.common.model.AppOpenEvent;
import vn.chat.common.model.Conversation;
import vn.chat.common.model.ConversationMember;
import vn.chat.common.model.Friendship;
import vn.chat.common.model.Message;
import vn.chat.common.model.User;

import java.text.Collator;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * StatisticsBUS - Nghiệp vụ thống kê: đăng ký mới (A05, A06), bạn bè (A07), hoạt động (A08, A09).
 * Phân công: [TV3]
 */
public class StatisticsBUS {

    // ===================== Kiểu dùng chung =====================

    /** Khoảng thời gian chọn nhanh (A05, A08). */
    public enum RangePreset {
        THIS_MONTH("Tháng này"),
        TODAY("Hôm nay"),
        LAST_7_DAYS("7 ngày qua"),
        CUSTOM("Tùy chọn"),
        ALL_TIME("Tất cả thời gian");

        private final String label;

        RangePreset(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Sắp xếp danh sách người dùng (A05, A07). */
    public enum UserSort {
        CREATED_NEWEST("Ngày tạo · Mới nhất"),
        CREATED_OLDEST("Ngày tạo · Cũ nhất"),
        NAME_AZ("Họ tên · A–Z"),
        NAME_ZA("Họ tên · Z–A"),
        EMAIL_AZ("Email · A–Z"),
        EMAIL_ZA("Email · Z–A");

        private final String label;

        UserSort(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Sắp xếp thống kê hoạt động (A08). */
    public enum ActivitySort {
        OPENS_DESC("Mở app · Nhiều nhất"),
        OPENS_ASC("Mở app · Ít nhất"),
        NAME_AZ("Họ tên · A–Z"),
        NAME_ZA("Họ tên · Z–A"),
        CREATED_NEWEST("Ngày tạo · Mới nhất"),
        CREATED_OLDEST("Ngày tạo · Cũ nhất");

        private final String label;

        ActivitySort(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Phép so sánh số lượng: bằng, nhỏ hơn, lớn hơn (ADM-07.04, ADM-08.06). */
    public enum CountOperator {
        ALL("Tất cả"),
        EQUAL("Bằng (=)"),
        LESS("Nhỏ hơn (<)"),
        GREATER("Lớn hơn (>)");

        private final String label;

        CountOperator(String label) {
            this.label = label;
        }

        public boolean test(int actual, int value) {
            switch (this) {
                case EQUAL:
                    return actual == value;
                case LESS:
                    return actual < value;
                case GREATER:
                    return actual > value;
                case ALL:
                default:
                    return true;
            }
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Một dòng thống kê bạn bè (A07). */
    public static final class FriendStat {
        private final User user;
        private final int directFriends;
        private final int friendsWithinTwoSteps;

        public FriendStat(User user, int directFriends, int friendsWithinTwoSteps) {
            this.user = user;
            this.directFriends = directFriends;
            this.friendsWithinTwoSteps = friendsWithinTwoSteps;
        }

        public User getUser() {
            return user;
        }

        public int getDirectFriends() {
            return directFriends;
        }

        public int getFriendsWithinTwoSteps() {
            return friendsWithinTwoSteps;
        }
    }

    /** Một dòng thống kê hoạt động (A08). */
    public static final class ActivityStat {
        private final User user;
        private final int appOpens;
        private final int chattedPeople;
        private final int chattedGroups;

        public ActivityStat(User user, int appOpens, int chattedPeople, int chattedGroups) {
            this.user = user;
            this.appOpens = appOpens;
            this.chattedPeople = chattedPeople;
            this.chattedGroups = chattedGroups;
        }

        public User getUser() {
            return user;
        }

        public int getAppOpens() {
            return appOpens;
        }

        public int getChattedPeople() {
            return chattedPeople;
        }

        public int getChattedGroups() {
            return chattedGroups;
        }
    }

    private final StatisticsDAO statisticsDAO = new StatisticsDAO();
    private final Collator collator = Collator.getInstance(new Locale("vi", "VN"));

    // ===================== Khoảng thời gian =====================

    /**
     * Quy đổi lựa chọn nhanh thành [từ ngày, đến ngày] (bao gồm hai đầu); null nghĩa là không giới hạn.
     * Với CUSTOM trả về null: màn hình dùng ngày người dùng nhập.
     */
    public static LocalDate[] resolveRange(RangePreset preset, LocalDate today) {
        switch (preset) {
            case THIS_MONTH:
                return new LocalDate[]{today.withDayOfMonth(1), today};
            case TODAY:
                return new LocalDate[]{today, today};
            case LAST_7_DAYS:
                return new LocalDate[]{today.minusDays(6), today};
            case ALL_TIME:
                return new LocalDate[]{null, null};
            case CUSTOM:
            default:
                return null;
        }
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("\"Từ ngày\" phải trước hoặc bằng \"Đến ngày\".");
        }
    }

    private static boolean inRange(LocalDateTime t, LocalDate from, LocalDate to) {
        if (t == null) {
            return from == null && to == null;
        }
        LocalDate d = t.toLocalDate();
        return (from == null || !d.isBefore(from)) && (to == null || !d.isAfter(to));
    }

    // ===================== A05: Đăng ký mới =====================

    /**
     * ADM-05.01 đến ADM-05.04: người dùng đăng ký trong khoảng [from, to], lọc theo họ tên hoặc username
     * (không phân biệt hoa thường, dấu), sắp xếp. Chế độ server cho cùng kết quả.
     *
     * @throws IllegalArgumentException khi from sau to
     */
    public List<User> getNewRegistrations(LocalDate from, LocalDate to, String nameKeyword, UserSort sort) {
        validateRange(from, to);
        if (AdminRuntime.enabled()) {
            return RemoteStatistics.newRegistrations(from, to, nameKeyword, sort);
        }
        String kw = normalize(nameKeyword);
        return statisticsDAO.findAllUsers().stream()
                .filter(u -> inRange(u.getCreatedAt(), from, to))
                .filter(u -> kw.isEmpty() || normalize(u.getFullName()).contains(kw)
                        || normalize(u.getUsername()).contains(kw) || normalize(u.getEmail()).contains(kw))
                .sorted(userComparator(sort == null ? UserSort.CREATED_NEWEST : sort))
                .collect(Collectors.toList());
    }

    // ===================== A06: Biểu đồ đăng ký =====================

    /** ADM-06.02: số người đăng ký mới theo 12 tháng của năm (tháng không có ai vẫn là 0). */
    public int[] getMonthlyRegistrations(int year) {
        if (AdminRuntime.enabled()) {
            return RemoteStatistics.monthlyRegistrations(year);
        }
        int[] months = new int[12];
        for (User u : statisticsDAO.findAllUsers()) {
            LocalDateTime t = u.getCreatedAt();
            if (t != null && t.getYear() == year) {
                months[t.getMonthValue() - 1]++;
            }
        }
        return months;
    }

    /** ADM-06.01: các năm có dữ liệu đăng ký, luôn gồm năm hiện tại; tăng dần. */
    public List<Integer> getRegistrationYears() {
        if (AdminRuntime.enabled()) {
            return RemoteStatistics.registrationYears();
        }
        Set<Integer> years = new TreeSet<>();
        years.add(LocalDate.now().getYear());
        statisticsDAO.findAllUsers().stream()
                .map(User::getCreatedAt)
                .filter(Objects::nonNull)
                .forEach(t -> years.add(t.getYear()));
        return new ArrayList<>(years);
    }

    // ===================== A07: Thống kê bạn bè =====================

    /**
     * ADM-07.01 đến ADM-07.04.
     * Cột "Bạn bè": số bạn trực tiếp. Cột "Bạn của bạn": số người khác nhau trong phạm vi 2 bước,
     * gồm cả bạn trực tiếp, không tính trùng và không tính chính mình.
     *
     * @param value giá trị so sánh; bắt buộc khi operator khác ALL
     */
    public List<FriendStat> getFriendStats(String nameKeyword, CountOperator operator, Integer value, UserSort sort) {
        CountOperator op = operator == null ? CountOperator.ALL : operator;
        if (op != CountOperator.ALL && value == null) {
            throw new IllegalArgumentException("Nhập số bạn để lọc theo \"" + op + "\".");
        }
        if (AdminRuntime.enabled()) {
            return RemoteStatistics.friendStats(nameKeyword, op, value, sort);
        }
        Map<Long, Set<Long>> adjacency = buildFriendGraph();
        String kw = normalize(nameKeyword);
        Comparator<User> cmp = userComparator(sort == null ? UserSort.CREATED_NEWEST : sort);

        return statisticsDAO.findAllUsers().stream()
                .filter(u -> kw.isEmpty() || normalize(u.getFullName()).contains(kw))
                .map(u -> {
                    Set<Long> direct = adjacency.getOrDefault(u.getId(), Set.of());
                    Set<Long> reach = new HashSet<>(direct);
                    for (Long f : direct) {
                        reach.addAll(adjacency.getOrDefault(f, Set.of()));
                    }
                    reach.remove(u.getId());
                    return new FriendStat(u, direct.size(), reach.size());
                })
                .filter(s -> op.test(s.getDirectFriends(), value == null ? 0 : value))
                .sorted((a, b) -> cmp.compare(a.getUser(), b.getUser()))
                .collect(Collectors.toList());
    }

    private Map<Long, Set<Long>> buildFriendGraph() {
        Map<Long, Set<Long>> adj = new HashMap<>();
        for (Friendship f : statisticsDAO.findAllFriendships()) {
            if (f.getUser1Id() == null || f.getUser2Id() == null || f.getUser1Id().equals(f.getUser2Id())) {
                continue;
            }
            adj.computeIfAbsent(f.getUser1Id(), k -> new HashSet<>()).add(f.getUser2Id());
            adj.computeIfAbsent(f.getUser2Id(), k -> new HashSet<>()).add(f.getUser1Id());
        }
        return adj;
    }

    // ===================== A08: Thống kê hoạt động =====================

    /**
     * ADM-08.01 đến ADM-08.06: người dùng có hoạt động trong khoảng thời gian.
     * Số lần mở app = số lần đăng nhập (mỗi lần mở ứng dụng phải đăng nhập).
     * Số người đã chat = số người khác nhau trong các cuộc chat riêng mà người dùng đã gửi tin.
     * Số nhóm đã chat = số nhóm mà người dùng đã gửi ít nhất một tin.
     * Người dùng "có hoạt động" khi ít nhất một chỉ số lớn hơn 0.
     *
     * @param value số lần mở app dùng để lọc; bắt buộc khi operator khác ALL
     */
    public List<ActivityStat> getActivityStats(LocalDate from, LocalDate to, String nameKeyword,
                                               CountOperator operator, Integer value, ActivitySort sort) {
        validateRange(from, to);
        CountOperator op = operator == null ? CountOperator.ALL : operator;
        if (op != CountOperator.ALL && value == null) {
            throw new IllegalArgumentException("Nhập số lần mở app để lọc theo \"" + op + "\".");
        }

        if (AdminRuntime.enabled()) {
            return RemoteStatistics.activityStats(from, to, nameKeyword, op, value, sort);
        }
        Map<Long, Integer> opens = new HashMap<>();
        for (AppOpenEvent e : statisticsDAO.findAllAppOpenEvents()) {
            if (e.getUserId() != null && inRange(e.getOpenedAt(), from, to)) {
                opens.merge(e.getUserId(), 1, Integer::sum);
            }
        }

        Map<Long, Conversation> conversations = statisticsDAO.findAllConversations().stream()
                .collect(Collectors.toMap(Conversation::getId, c -> c, (a, b) -> a));
        Map<Long, List<Long>> membersByConversation = new HashMap<>();
        for (ConversationMember m : statisticsDAO.findAllConversationMembers()) {
            membersByConversation.computeIfAbsent(m.getConversationId(), k -> new ArrayList<>()).add(m.getUserId());
        }
        Map<Long, Set<Long>> people = new HashMap<>();
        Map<Long, Set<Long>> groups = new HashMap<>();
        for (Message msg : statisticsDAO.findAllMessages()) {
            if (msg.getSenderId() == null || !inRange(msg.getCreatedAt(), from, to)) {
                continue;
            }
            Conversation c = conversations.get(msg.getConversationId());
            if (c == null) {
                continue;
            }
            if (c.getType() == ConversationType.GROUP) {
                groups.computeIfAbsent(msg.getSenderId(), k -> new HashSet<>()).add(c.getId());
            } else {
                for (Long other : membersByConversation.getOrDefault(c.getId(), List.of())) {
                    if (!other.equals(msg.getSenderId())) {
                        people.computeIfAbsent(msg.getSenderId(), k -> new HashSet<>()).add(other);
                    }
                }
            }
        }

        String kw = normalize(nameKeyword);
        return statisticsDAO.findAllUsers().stream()
                .filter(u -> kw.isEmpty() || normalize(u.getFullName()).contains(kw))
                .map(u -> new ActivityStat(u,
                        opens.getOrDefault(u.getId(), 0),
                        people.getOrDefault(u.getId(), Set.of()).size(),
                        groups.getOrDefault(u.getId(), Set.of()).size()))
                .filter(s -> s.getAppOpens() + s.getChattedPeople() + s.getChattedGroups() > 0)
                .filter(s -> op.test(s.getAppOpens(), value == null ? 0 : value))
                .sorted(activityComparator(sort == null ? ActivitySort.OPENS_DESC : sort))
                .collect(Collectors.toList());
    }

    // ===================== A09: Biểu đồ hoạt động =====================

    /** ADM-09.02: số người dùng khác nhau có mở ứng dụng trong từng tháng của năm. */
    public int[] getMonthlyActiveUsers(int year) {
        if (AdminRuntime.enabled()) {
            return RemoteStatistics.monthlyActiveUsers(year);
        }
        List<Set<Long>> perMonth = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            perMonth.add(new HashSet<>());
        }
        for (AppOpenEvent e : statisticsDAO.findAllAppOpenEvents()) {
            LocalDateTime t = e.getOpenedAt();
            if (t != null && t.getYear() == year && e.getUserId() != null) {
                perMonth.get(t.getMonthValue() - 1).add(e.getUserId());
            }
        }
        int[] result = new int[12];
        for (int i = 0; i < 12; i++) {
            result[i] = perMonth.get(i).size();
        }
        return result;
    }

    /** Số người dùng khác nhau có mở ứng dụng ít nhất một lần trong năm (dòng "Trong năm" của A09). */
    public int getYearlyActiveUsers(int year) {
        if (AdminRuntime.enabled()) {
            return RemoteStatistics.yearlyActiveUsers(year);
        }
        Set<Long> users = new HashSet<>();
        for (AppOpenEvent e : statisticsDAO.findAllAppOpenEvents()) {
            LocalDateTime t = e.getOpenedAt();
            if (t != null && t.getYear() == year && e.getUserId() != null) {
                users.add(e.getUserId());
            }
        }
        return users.size();
    }

    /** Tổng số lần mở app theo tháng của năm (thông tin phụ cho A09). */
    public int[] getMonthlyAppOpens(int year) {
        if (AdminRuntime.enabled()) {
            return RemoteStatistics.monthlyAppOpens(year);
        }
        int[] result = new int[12];
        for (AppOpenEvent e : statisticsDAO.findAllAppOpenEvents()) {
            LocalDateTime t = e.getOpenedAt();
            if (t != null && t.getYear() == year) {
                result[t.getMonthValue() - 1]++;
            }
        }
        return result;
    }

    /** ADM-09.01: các năm có sự kiện mở app, luôn gồm năm hiện tại; tăng dần. */
    public List<Integer> getActivityYears() {
        if (AdminRuntime.enabled()) {
            return RemoteStatistics.activityYears();
        }
        Set<Integer> years = new TreeSet<>();
        years.add(LocalDate.now().getYear());
        statisticsDAO.findAllAppOpenEvents().stream()
                .map(AppOpenEvent::getOpenedAt)
                .filter(Objects::nonNull)
                .forEach(t -> years.add(t.getYear()));
        return new ArrayList<>(years);
    }

    // ===================== Tiện ích =====================

    private Comparator<User> userComparator(UserSort sort) {
        Comparator<User> byCreated = Comparator.comparing(User::getCreatedAt,
                Comparator.nullsLast(Comparator.naturalOrder()));
        Comparator<User> byName = (a, b) -> collator.compare(nullToEmpty(a.getFullName()), nullToEmpty(b.getFullName()));
        Comparator<User> byUsername = Comparator.comparing(u -> nullToEmpty(u.getUsername()));
        Comparator<User> byEmail = Comparator.comparing(u -> nullToEmpty(u.getEmail()).toLowerCase(Locale.ROOT));
        switch (sort) {
            case EMAIL_AZ:
                return byEmail.thenComparing(byUsername);
            case EMAIL_ZA:
                return byEmail.reversed().thenComparing(byUsername);
            case CREATED_OLDEST:
                return byCreated.thenComparing(byName).thenComparing(byUsername);
            case NAME_AZ:
                return byName.thenComparing(byUsername);
            case NAME_ZA:
                return byName.reversed().thenComparing(byUsername);
            case CREATED_NEWEST:
            default:
                return byCreated.reversed().thenComparing(byName).thenComparing(byUsername);
        }
    }

    private Comparator<ActivityStat> activityComparator(ActivitySort sort) {
        Comparator<ActivityStat> byOpens = Comparator.comparingInt(ActivityStat::getAppOpens);
        Comparator<ActivityStat> byName = (a, b) -> collator.compare(nullToEmpty(a.getUser().getFullName()),
                nullToEmpty(b.getUser().getFullName()));
        Comparator<ActivityStat> byCreated = Comparator.comparing(s -> s.getUser().getCreatedAt(),
                Comparator.nullsLast(Comparator.naturalOrder()));
        switch (sort) {
            case OPENS_ASC:
                return byOpens.thenComparing(byName);
            case NAME_AZ:
                return byName;
            case NAME_ZA:
                return byName.reversed();
            case CREATED_NEWEST:
                return byCreated.reversed().thenComparing(byName);
            case CREATED_OLDEST:
                return byCreated.thenComparing(byName);
            case OPENS_DESC:
            default:
                return byOpens.reversed().thenComparing(byName);
        }
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT).trim();
    }
}
