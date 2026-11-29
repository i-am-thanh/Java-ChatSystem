package vn.chat.common.net;

import com.google.gson.*;
import java.io.IOException;

/** Temporary wire adapter; replace here when TV3 publishes common/protocol/Packet. */
final class Phase0PacketCodec {
    private final Gson gson = new GsonBuilder().setStrictness(Strictness.STRICT).create();

    JsonObject request(String id, String command, JsonObject payload) {
        JsonObject packet = new JsonObject();
        packet.addProperty("type", "request");
        packet.addProperty("id", id);
        packet.addProperty("command", command);
        packet.add("payload", payload);
        return packet;
    }

    record Incoming(ServerConnection.Response response, ServerConnection.Event event) { }

    Incoming read(String line) throws IOException {
        try {
            JsonObject packet = gson.fromJson(line, JsonObject.class);
            if (packet == null) throw new IllegalArgumentException();
            return switch (string(packet, "type")) {
                case "response" -> {
                    String id = string(packet, "id");
                    JsonElement error = packet.get("error");
                    JsonElement payload = packet.get("payload");
                    if (error != null && !error.isJsonNull()) {
                        JsonObject detail = error.getAsJsonObject();
                        if (payload != null && !payload.isJsonNull()) throw new IllegalArgumentException();
                        yield new Incoming(new ServerConnection.Response(id, null,
                                new ServerConnection.RemoteError(string(detail, "code"), string(detail, "message"))), null);
                    }
                    if (payload == null || !payload.isJsonObject()) throw new IllegalArgumentException();
                    yield new Incoming(new ServerConnection.Response(id, payload.getAsJsonObject(), null), null);
                }
                case "event" -> {
                    String name = string(packet, "event");
                    JsonElement payload = packet.get("payload");
                    if (payload == null || !payload.isJsonObject()) throw new IllegalArgumentException();
                    yield new Incoming(null, new ServerConnection.Event(name, payload.getAsJsonObject()));
                }
                default -> throw new IllegalArgumentException();
            };
        } catch (RuntimeException e) {
            // Do not expose raw JSON, credentials or session identifiers in errors.
            throw new IOException("Invalid Phase 0 server packet");
        }
    }

    private static String string(JsonObject packet, String key) {
        JsonElement value = packet.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()
                || value.getAsString().isBlank()) throw new IllegalArgumentException();
        return value.getAsString();
    }
}
