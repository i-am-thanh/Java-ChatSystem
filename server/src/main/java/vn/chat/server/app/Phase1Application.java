package vn.chat.server.app;

import com.google.gson.JsonObject;
import vn.chat.common.enums.UserRole;
import vn.chat.common.protocol.*;
import vn.chat.server.config.AppConfig;
import vn.chat.server.dao.account.AccountRepository;
import vn.chat.server.handler.admin.AdminUserService;
import vn.chat.server.handler.auth.*;
import vn.chat.server.handler.llm.LlmService;
import vn.chat.server.handler.spam.SpamService;
import vn.chat.server.handler.stats.StatisticsService;
import vn.chat.server.net.*;
import vn.chat.server.session.SessionManager;

import java.time.Instant;
import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * Điểm ghép tập trung các handler Phase 1 (TV1 tài khoản/social + TV2 chat/receipt + TV3 Admin/Spam/Thống kê/LLM)
 * vào Dispatcher của Server V2.
 */
public final class Phase1Application {
    private final SessionManager sessions = new SessionManager();
    private final AccountRepository accounts = new AccountRepository();
    private final LoginService login = new LoginService(accounts, sessions);
    private final Dispatcher dispatcher = new Dispatcher();
    private final EventRouter chatEvents = new EventRouter();
    private final AdminUserService adminUsers;
    private final SpamService spamService;
    private final PasswordResetService passwordReset;
    private BiConsumer<Long, Packet> eventSink = (id, event) -> { };

    public void chatEventSink(EventRouter.Delivery sink) {
        chatEvents.delivery(sink);
    }

    public void eventSink(BiConsumer<Long, Packet> sink) {
        eventSink = Objects.requireNonNull(sink);
        adminUsers.eventSink(eventSink);
        spamService.eventSink(eventSink);
        passwordReset.events(eventSink);
    }

    public Phase1Application() {
        this(null);
    }

    public Phase1Application(AppConfig config) {
        login.presence(new vn.chat.server.handler.friend.PresenceService(chatEvents)::changed);
        passwordReset=new PasswordResetService(accounts,sessions,new vn.chat.server.mail.SmtpPasswordMailer(config));
        dispatcher.registerPublic(Commands.FORGOT_PASSWORD,safe((ctx,req)->Packet.ok(req.id(),passwordReset.reset(ctx,req.payload()))));
        // --- TV2: Hội thoại, lịch sử tin nhắn, gửi tin realtime, receipt nhận/đọc ---
        vn.chat.server.handler.chat.ChatReadService.register(dispatcher);
        vn.chat.server.handler.chat.MessageSearchService.register(dispatcher);
        vn.chat.server.handler.chat.MessageMutationService.register(dispatcher, chatEvents);
        vn.chat.server.handler.group.AdminGroupService.register(dispatcher, login);
        var messages = new vn.chat.server.handler.chat.MessageSendService(chatEvents);
        dispatcher.registerAuthenticated(Commands.MESSAGE_SEND, messages::handle);
        var receipts = new vn.chat.server.handler.chat.ReceiptService(chatEvents);
        dispatcher.registerAuthenticated(Commands.MESSAGE_MARK_DELIVERED, receipts::handle);
        dispatcher.registerAuthenticated(Commands.MESSAGE_MARK_READ, receipts::handle);

        vn.chat.server.handler.group.GroupService.register(dispatcher, chatEvents);
        // TV2: deliberately opt-in until isolated E2EE acceptance gates all pass.
        if (config==null?Boolean.getBoolean("chat.e2ee.enabled"):config.e2eeEnabled())
            vn.chat.server.handler.group.EpochGroupService.register(dispatcher, chatEvents);

        // --- TV1: Tài khoản, Hồ sơ, Bạn bè, Lời mời, Chặn ---
        RegistrationService registration = new RegistrationService();
        ProfileService profile = new ProfileService(accounts, login, sessions);
        var friends = new vn.chat.server.handler.friend.FriendService(login);
        friends.events((id, name) -> {
            try {
                eventSink.accept(id, Packet.event(name, new JsonObject()));
            } catch (RuntimeException e) {
                System.err.println("Social event delivery failed: " + e.getClass().getSimpleName());
            }
        });
        dispatcher.registerAuthenticated(Commands.FRIEND_REQUEST_LIST, safe((ctx, req) -> Packet.ok(req.id(), friends.requests(ctx, req.payload()))));
        dispatcher.registerAuthenticated(Commands.FRIEND_REQUEST_SEND, safe((ctx, req) -> Packet.ok(req.id(), friends.send(ctx, req.payload()))));
        dispatcher.registerAuthenticated(Commands.FRIEND_REQUEST_RESPOND, safe((ctx, req) -> Packet.ok(req.id(), friends.respond(ctx, req.payload(), false))));
        dispatcher.registerAuthenticated(Commands.FRIEND_REQUEST_CANCEL, safe((ctx, req) -> Packet.ok(req.id(), friends.respond(ctx, req.payload(), true))));
        for (String command : new String[]{Commands.FRIEND_REMOVE, Commands.USER_BLOCK, Commands.USER_UNBLOCK}) {
            dispatcher.registerAuthenticated(command, safe((ctx, req) -> Packet.ok(req.id(), friends.relationship(ctx, req.payload(), command))));
        }
        dispatcher.registerAuthenticated(Commands.FRIEND_LIST, safe((ctx, req) -> Packet.ok(req.id(), friends.list(ctx, req.payload()))));
        dispatcher.registerAuthenticated(Commands.BLOCK_LIST, safe((ctx, req) -> Packet.ok(req.id(), friends.list(ctx, req.payload()))));
        dispatcher.registerAuthenticated(Commands.USER_SEARCH, safe((ctx, req) -> Packet.ok(req.id(), friends.search(ctx, req.payload()))));
        dispatcher.registerAuthenticated(Commands.PROFILE_GET, safe((ctx, req) -> Packet.ok(req.id(), profile.get(ctx))));
        dispatcher.registerAuthenticated(Commands.PROFILE_UPDATE, safe((ctx, req) -> Packet.ok(req.id(), profile.update(ctx, req.payload()))));
        dispatcher.registerAuthenticated(Commands.USERNAME_CHANGE, safe((ctx, req) -> Packet.ok(req.id(), profile.username(ctx, req.payload()))));
        dispatcher.registerAuthenticated(Commands.PASSWORD_CHANGE, safe((ctx, req) -> Packet.ok(req.id(), profile.password(ctx, req.payload()))));
        dispatcher.registerPublic(Commands.REGISTER, safe((ctx, request) -> Packet.ok(request.id(), registration.register(request.payload()))));
        dispatcher.registerPublic(Commands.PING, (ctx, request) -> {
            JsonObject result = new JsonObject();
            result.addProperty("pong", true);
            result.addProperty("serverTime", Instant.now().toString());
            return Packet.ok(request.id(), result);
        });
        dispatcher.registerPublic(Commands.LOGIN, safe((ctx, request) -> Packet.ok(request.id(), login.login(ctx, request.payload()))));
        dispatcher.registerAuthenticated(Commands.WHOAMI, safe((ctx, request) -> Packet.ok(request.id(), AccountJson.session(ctx.requireSession(), login.current(ctx)))));
        dispatcher.registerPublic(Commands.LOGOUT, (ctx, request) -> {
            sessions.remove(ctx.connectionId());
            JsonObject result = new JsonObject();
            result.addProperty("loggedOut", true);
            return Packet.ok(request.id(), result);
        });
        dispatcher.registerAdmin(Commands.ADMIN_PING, safe((ctx, request) -> {
            var account = login.current(ctx);
            if (account.role != UserRole.ADMIN) {
                throw new BusinessError("FORBIDDEN", "Yêu cầu quyền quản trị.");
            }
            JsonObject result = new JsonObject();
            result.addProperty("ok", true);
            result.addProperty("role", account.role.name());
            return Packet.ok(request.id(), result);
        }));

        // --- TV3: A01–A02 (Admin Users & Login History), Spam (U12 + A04), Thống kê (A05–A09), LLM (U12) ---
        adminUsers = new AdminUserService(login, accounts);
        adminUsers.sessionRevoker(sessions::removeUserSessions);
        spamService = new SpamService(login);
        spamService.sessionRevoker(sessions::removeUserSessions);
        StatisticsService stats = new StatisticsService(login);
        LlmService llm = new LlmService(login, config);

        // A01 & A02 (Admin)
        dispatcher.registerAdmin(Commands.ADMIN_USER_LIST, safe((ctx, req) -> Packet.ok(req.id(), adminUsers.listUsers(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_USER_CREATE, safe((ctx, req) -> Packet.ok(req.id(), adminUsers.createUser(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_USER_UPDATE, safe((ctx, req) -> Packet.ok(req.id(), adminUsers.updateUser(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_USER_DELETE, safe((ctx, req) -> Packet.ok(req.id(), adminUsers.deleteUser(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_USER_SET_STATUS, safe((ctx, req) -> Packet.ok(req.id(), adminUsers.setUserStatus(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_USER_RESET_PASSWORD, safe((ctx, req) -> Packet.ok(req.id(), adminUsers.resetPassword(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_USER_FRIENDS, safe((ctx, req) -> Packet.ok(req.id(), adminUsers.userFriends(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_USER_LOGIN_HISTORY, safe((ctx, req) -> Packet.ok(req.id(), adminUsers.userLoginHistory(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_LOGIN_HISTORY_LIST, safe((ctx, req) -> Packet.ok(req.id(), adminUsers.listLoginHistories(ctx, req.payload()))));

        // Spam (User U12 + Admin A04)
        dispatcher.registerAuthenticated(Commands.SPAM_REPORT_CREATE, safe((ctx, req) -> Packet.ok(req.id(), spamService.createReport(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_SPAM_LIST, safe((ctx, req) -> Packet.ok(req.id(), spamService.listReports(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_SPAM_DETAIL, safe((ctx, req) -> Packet.ok(req.id(), spamService.reportDetail(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_SPAM_LOCK_USER, safe((ctx, req) -> Packet.ok(req.id(), spamService.lockReportedUser(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_SPAM_DISMISS, safe((ctx, req) -> Packet.ok(req.id(), spamService.dismissReport(ctx, req.payload()))));

        // Thống kê & Biểu đồ (Admin A05–A09)
        dispatcher.registerAdmin(Commands.ADMIN_STATS_NEW_REGISTRATIONS, safe((ctx, req) -> Packet.ok(req.id(), stats.newRegistrations(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_STATS_MONTHLY_REGISTRATIONS, safe((ctx, req) -> Packet.ok(req.id(), stats.monthlyRegistrations(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_STATS_FRIENDS, safe((ctx, req) -> Packet.ok(req.id(), stats.friendStats(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_STATS_ACTIVITY, safe((ctx, req) -> Packet.ok(req.id(), stats.activityStats(ctx, req.payload()))));
        dispatcher.registerAdmin(Commands.ADMIN_STATS_MONTHLY_ACTIVITY, safe((ctx, req) -> Packet.ok(req.id(), stats.monthlyActivity(ctx, req.payload()))));

        // LLM API (User U12)
        dispatcher.registerAuthenticated(Commands.LLM_REWRITE, safe((ctx, req) -> Packet.ok(req.id(), llm.rewrite(ctx, req.payload()))));
    }

    public static RequestHandler safe(RequestHandler handler) {
        return (context, request) -> {
            try {
                return handler.handle(context, request);
            } catch (BusinessError error) {
                return Packet.error(request.id(), error.code(), error.getMessage());
            }
        };
    }

    public Dispatcher dispatcher() {
        return dispatcher;
    }

    public SessionManager sessions() {
        return sessions;
    }
}
