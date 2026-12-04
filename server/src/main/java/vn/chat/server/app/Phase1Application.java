package vn.chat.server.app;

import com.google.gson.JsonObject;
import vn.chat.common.enums.UserRole;
import vn.chat.common.protocol.*;
import vn.chat.server.dao.account.AccountRepository;
import vn.chat.server.handler.auth.*;
import vn.chat.server.net.*;
import vn.chat.server.session.SessionManager;
import java.time.Instant;

/** Điểm ghép TV1 vào Dispatcher của Thành; không đăng ký nghiệp vụ chat/Admin của thành viên khác. */
public final class Phase1Application {
    private final SessionManager sessions = new SessionManager();
    private final AccountRepository accounts = new AccountRepository();
    private final LoginService login = new LoginService(accounts, sessions);
    private final Dispatcher dispatcher = new Dispatcher();
    private final EventRouter chatEvents = new EventRouter();
    public void chatEventSink(EventRouter.Delivery sink){chatEvents.delivery(sink);}
    private java.util.function.BiConsumer<Long,Packet> eventSink=(id,event)->{};
    public void eventSink(java.util.function.BiConsumer<Long,Packet> sink){eventSink=java.util.Objects.requireNonNull(sink);}

    public Phase1Application() {
        vn.chat.server.handler.chat.ChatReadService.register(dispatcher);
        var messages=new vn.chat.server.handler.chat.MessageSendService(chatEvents);
        dispatcher.registerAuthenticated(Commands.MESSAGE_SEND,messages::handle);
        var receipts=new vn.chat.server.handler.chat.ReceiptService(chatEvents);
        dispatcher.registerAuthenticated(Commands.MESSAGE_MARK_DELIVERED,receipts::handle);
        dispatcher.registerAuthenticated(Commands.MESSAGE_MARK_READ,receipts::handle);
        vn.chat.server.handler.group.GroupService.register(dispatcher,chatEvents);
        RegistrationService registration = new RegistrationService();
        ProfileService profile = new ProfileService(accounts, login, sessions);
        var friends = new vn.chat.server.handler.friend.FriendService(login);
        friends.events((id,name)->{
            try{eventSink.accept(id,Packet.event(name,new JsonObject()));}
            catch(RuntimeException e){System.err.println("Social event delivery failed: "+e.getClass().getSimpleName());}
        });
        dispatcher.registerAuthenticated(Commands.FRIEND_REQUEST_LIST, safe((ctx, req) -> Packet.ok(req.id(), friends.requests(ctx,req.payload()))));
        dispatcher.registerAuthenticated(Commands.FRIEND_REQUEST_SEND, safe((ctx, req) -> Packet.ok(req.id(), friends.send(ctx,req.payload()))));
        dispatcher.registerAuthenticated(Commands.FRIEND_REQUEST_RESPOND, safe((ctx, req) -> Packet.ok(req.id(), friends.respond(ctx,req.payload(),false))));
        dispatcher.registerAuthenticated(Commands.FRIEND_REQUEST_CANCEL, safe((ctx, req) -> Packet.ok(req.id(), friends.respond(ctx,req.payload(),true))));
        for(String command:new String[]{Commands.FRIEND_REMOVE,Commands.USER_BLOCK,Commands.USER_UNBLOCK})
            dispatcher.registerAuthenticated(command,safe((ctx,req)->Packet.ok(req.id(),friends.relationship(ctx,req.payload(),command))));
        dispatcher.registerAuthenticated(Commands.FRIEND_LIST, safe((ctx, req) -> Packet.ok(req.id(), friends.list(ctx,req.payload()))));
        dispatcher.registerAuthenticated(Commands.BLOCK_LIST, safe((ctx, req) -> Packet.ok(req.id(), friends.list(ctx,req.payload()))));
        dispatcher.registerAuthenticated(Commands.USER_SEARCH, safe((ctx, req) -> Packet.ok(req.id(), friends.search(ctx, req.payload()))));
        dispatcher.registerAuthenticated(Commands.PROFILE_GET, safe((ctx, req) -> Packet.ok(req.id(), profile.get(ctx))));
        dispatcher.registerAuthenticated(Commands.PROFILE_UPDATE, safe((ctx, req) -> Packet.ok(req.id(), profile.update(ctx, req.payload()))));
        dispatcher.registerAuthenticated(Commands.USERNAME_CHANGE, safe((ctx, req) -> Packet.ok(req.id(), profile.username(ctx, req.payload()))));
        dispatcher.registerAuthenticated(Commands.PASSWORD_CHANGE, safe((ctx, req) -> Packet.ok(req.id(), profile.password(ctx, req.payload()))));
        dispatcher.registerPublic(Commands.REGISTER, safe((ctx, request) ->
                Packet.ok(request.id(), registration.register(request.payload()))));
        dispatcher.registerPublic(Commands.PING, (ctx, request) -> {
            JsonObject result = new JsonObject(); result.addProperty("pong", true);
            result.addProperty("serverTime", Instant.now().toString()); return Packet.ok(request.id(), result);
        });
        dispatcher.registerPublic(Commands.LOGIN, safe((ctx, request) -> Packet.ok(request.id(), login.login(ctx, request.payload()))));
        dispatcher.registerAuthenticated(Commands.WHOAMI, safe((ctx, request) ->
                Packet.ok(request.id(), AccountJson.session(ctx.requireSession(), login.current(ctx)))));
        dispatcher.registerPublic(Commands.LOGOUT, (ctx, request) -> {
            sessions.remove(ctx.connectionId()); JsonObject result = new JsonObject(); result.addProperty("loggedOut", true);
            return Packet.ok(request.id(), result);
        });
        dispatcher.registerAdmin(Commands.ADMIN_PING, safe((ctx, request) -> {
            var account = login.current(ctx);
            if (account.role != UserRole.ADMIN) throw new BusinessError("FORBIDDEN", "Yêu cầu quyền quản trị.");
            JsonObject result = new JsonObject(); result.addProperty("ok", true); result.addProperty("role", account.role.name());
            return Packet.ok(request.id(), result);
        }));
    }

    public static RequestHandler safe(RequestHandler handler) {
        return (context, request) -> {
            try { return handler.handle(context, request); }
            catch (BusinessError error) { return Packet.error(request.id(), error.code(), error.getMessage()); }
        };
    }
    public Dispatcher dispatcher() { return dispatcher; }
    public SessionManager sessions() { return sessions; }
}
