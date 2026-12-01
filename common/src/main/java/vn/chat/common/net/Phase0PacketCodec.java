package vn.chat.common.net;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import vn.chat.common.protocol.Packet;

import java.io.IOException;

/** Wire adapter nối ServerConnection với lớp Packet chuẩn trong common/protocol. */
final class Phase0PacketCodec {
    private final Gson framingJson = new Gson();

    /** Match JsonLineChannel's serializer, including HTML escaping, before touching the socket. */
    void validateRequest(JsonObject packet) throws IOException {
        if (framingJson.toJson(packet).length() > JsonLineChannel.MAX_LINE_CHARS) {
            throw new IOException("Protocol frame too large");
        }
    }

    JsonObject request(String id, String command, JsonObject payload) {
        return Packet.request(id, command, payload).toJsonObject();
    }

    record Incoming(ServerConnection.Response response, ServerConnection.Event event) { }

    Incoming read(String line) throws IOException {
        try {
            Packet packet = Packet.fromJson(line);
            return switch (packet.type()) {
                case RESPONSE -> {
                    if (packet.error() != null) {
                        yield new Incoming(new ServerConnection.Response(packet.id(), null,
                                new ServerConnection.RemoteError(packet.error().code(), packet.error().message())), null);
                    }
                    yield new Incoming(new ServerConnection.Response(packet.id(), packet.payload(), null), null);
                }
                case EVENT -> new Incoming(null, new ServerConnection.Event(packet.event(), packet.payload()));
                case REQUEST -> throw new IllegalArgumentException("Unexpected request packet on client");
            };
        } catch (RuntimeException e) {
            // Không lộ raw JSON, credentials hay sessionId trong thông báo lỗi.
            throw new IOException("Invalid protocol server packet");
        }
    }
}
