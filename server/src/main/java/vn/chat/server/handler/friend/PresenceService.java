package vn.chat.server.handler.friend;

import com.google.gson.JsonObject;
import vn.chat.common.protocol.Packet;
import vn.chat.server.dao.friend.PresenceRepository;
import vn.chat.server.net.EventRouter;

/** Chạy sau commit trạng thái; lỗi fan-out không làm thất bại đăng nhập/thu hồi phiên. */
public final class PresenceService {
    private final PresenceRepository repository=new PresenceRepository();
    private final EventRouter events;
    public PresenceService(EventRouter events){this.events=java.util.Objects.requireNonNull(events);}
    public void changed(long userId,boolean online){
        JsonObject payload=new JsonObject();payload.addProperty("userId",userId);payload.addProperty("online",online);
        events.publish(repository.recipients(userId),userId,null,Packet.event("USER_STATUS_CHANGED",payload));
    }
}
