package vn.chat.server.net;

import vn.chat.common.protocol.Packet;
import java.util.*;
import java.util.function.Supplier;

/** TV2: best-effort fan-out after commit; socket delivery is never a receipt ACK. */
public final class EventRouter {
    @FunctionalInterface public interface Delivery {
        int send(long userId, Packet event, UUID excludedConnection);
    }
    private volatile Delivery delivery = (user, event, excluded) -> 0;
    private final Object[] conversations=java.util.stream.IntStream.range(0,128).mapToObj(i->new Object()).toArray();
    /** Per-server ordering through fan-out: a removal cannot overtake an already committed send.
     * DB row locks still enforce permissions/admin counts; no DB transaction is kept open for socket I/O. */
    public <T> T inConversation(long conversation,Supplier<T> operation){
        synchronized(conversations[Math.floorMod(Long.hashCode(conversation),conversations.length)]){return operation.get();}
    }
    public void delivery(Delivery delivery) { this.delivery = Objects.requireNonNull(delivery); }

    public void publish(Collection<Long> members, long sender, UUID source, Packet event) {
        for (long member : new LinkedHashSet<>(members)) {
            try { delivery.send(member, event, member == sender ? source : null); }
            catch (RuntimeException e) {
                // Do not leak content, session or raw SQL; continue routing to other users.
                System.err.println("Chat event delivery failed: " + e.getClass().getSimpleName());
            }
        }
    }
}
