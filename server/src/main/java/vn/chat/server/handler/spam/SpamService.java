package vn.chat.server.handler.spam;

import com.google.gson.JsonObject;
import vn.chat.common.protocol.Events;
import vn.chat.common.protocol.Packet;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.spam.SpamRepository;
import vn.chat.server.entity.AccountEntity;
import vn.chat.server.handler.admin.AdminJson;
import vn.chat.server.handler.auth.AccountRules;
import vn.chat.server.handler.auth.LoginService;
import vn.chat.server.net.RequestContext;

import java.time.LocalDate;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.LongConsumer;

/**
 * Handler phía Server cho báo cáo spam:
 * - User (U12 - USR-05.01): SPAM_REPORT_CREATE (lấy reporterId từ phiên, không tin payload).
 * - Admin (A04 - ADM-04.01..05): ADMIN_SPAM_LIST, ADMIN_SPAM_DETAIL, ADMIN_SPAM_LOCK_USER, ADMIN_SPAM_DISMISS.
 * Phân công: [TV3].
 */
public final class SpamService {

    private final LoginService login;
    private final SpamRepository repository = new SpamRepository();
    private BiConsumer<Long, Packet> eventSink = (id, event) -> { };
    private LongConsumer sessionRevoker = id -> { };

    public SpamService(LoginService login) {
        this.login = Objects.requireNonNull(login, "login");
    }

    public void eventSink(BiConsumer<Long, Packet> sink) {
        this.eventSink = Objects.requireNonNull(sink, "sink");
    }

    public void sessionRevoker(LongConsumer revoker) {
        this.sessionRevoker = Objects.requireNonNull(revoker, "revoker");
    }

    /** USR-05.01: Người dùng báo cáo spam (không tự động khóa người bị báo). */
    public JsonObject createReport(RequestContext ctx, JsonObject payload) {
        AccountEntity actor = login.current(ctx);
        long reportedUserId = AdminJson.requireLong(payload, "reportedUserId");
        if(payload.has("checkOnly")){
            var check=payload.get("checkOnly");
            if(!check.isJsonPrimitive()||!check.getAsJsonPrimitive().isBoolean())
                throw new vn.chat.server.handler.auth.BusinessError("INVALID_REQUEST","checkOnly phải là boolean.");
            if(check.getAsBoolean())return HibernateUtil.inTransaction(s->{
                long count=((Number)s.createNativeQuery("SELECT count(*) FROM spam_reports WHERE reporter_id=:actor AND reported_user_id=:target AND status='PENDING'",Object.class)
                        .setParameter("actor",actor.id).setParameter("target",reportedUserId).getSingleResult()).longValue();
                JsonObject result=new JsonObject();result.addProperty("pending",count>0);return result;
            });
        }
        Long messageId = AdminJson.optionalLong(payload, "messageId");
        String reason = AccountRules.required(payload, "reason", 1000);

        try {
            JsonObject report = HibernateUtil.inTransaction(
                    s -> repository.createReport(s, actor.id, reportedUserId, messageId, reason));
            JsonObject result = new JsonObject();
            result.add("report", report);
            return result;
        } catch (RuntimeException e) {
            throw AdminJson.translateConstraint(e);
        }
    }

    /** ADM-04.01..04: Danh sách báo cáo spam, lọc theo người báo/bị báo, ngày, trạng thái và sắp xếp. */
    public JsonObject listReports(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        String userField = AdminJson.optionalString(payload, "userField");
        String keyword = AdminJson.optionalString(payload, "username");
        LocalDate from = AdminJson.optionalDate(payload, "fromDate");
        LocalDate to = AdminJson.optionalDate(payload, "toDate");
        AdminJson.validateDateRange(from, to);
        String status = AdminJson.optionalString(payload, "status");
        String sort = AdminJson.optionalString(payload, "sort");
        int offset = AdminJson.optionalInt(payload, "offset", 0);
        int limit = AdminJson.optionalInt(payload, "limit", SpamRepository.DEFAULT_PAGE_SIZE);

        return HibernateUtil.inTransaction(
                s -> repository.searchReports(s, userField, keyword, from, to, status, sort, offset, limit));
    }

    public JsonObject reportDetail(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        long reportId = AdminJson.requireLong(payload, "reportId");
        JsonObject detail = HibernateUtil.inTransaction(s -> repository.findDetail(s, reportId));
        JsonObject result = new JsonObject();
        result.add("detail", detail);
        return result;
    }

    /** ADM-04.05: Khóa người bị báo cáo & đánh dấu RESOLVED trong cùng Transaction, sau đó ngắt phiên người bị khóa. */
    public JsonObject lockReportedUser(RequestContext ctx, JsonObject payload) {
        AccountEntity admin = AdminJson.requireAdmin(login, ctx);
        long reportId = AdminJson.requireLong(payload, "reportId");

        long lockedUserId = HibernateUtil.inTransaction(s -> repository.lockReportedUser(s, reportId, admin.id));

        try {
            JsonObject ev = new JsonObject();
            ev.addProperty("userId", lockedUserId);
            ev.addProperty("reason", "Tài khoản của bạn đã bị khóa do vi phạm báo cáo spam #" + reportId);
            eventSink.accept(lockedUserId, Packet.event(Events.ACCOUNT_LOCKED, ev));
        } catch (RuntimeException ignored) {
        }
        try {
            sessionRevoker.accept(lockedUserId);
        } catch (RuntimeException ignored) {
        }

        JsonObject result = new JsonObject();
        result.addProperty("reportId", reportId);
        result.addProperty("lockedUserId", lockedUserId);
        result.addProperty("status", "RESOLVED");
        result.addProperty("userLocked", true);
        return result;
    }

    public JsonObject dismissReport(RequestContext ctx, JsonObject payload) {
        AdminJson.requireAdmin(login, ctx);
        long reportId = AdminJson.requireLong(payload, "reportId");
        HibernateUtil.inTransactionVoid(s -> repository.dismissReport(s, reportId));

        JsonObject result = new JsonObject();
        result.addProperty("reportId", reportId);
        result.addProperty("status", "RESOLVED");
        result.addProperty("userLocked", false);
        return result;
    }
}
