package vn.chat.common.protocol;

import com.google.gson.*;

import java.util.Objects;

/**
 * Khung gói tin chuẩn giao thức V2 (Q2) truyền qua TLS + JsonLineChannel.
 * Gồm 3 loại:
 * - request:  {"type":"request",  "id":"...", "command":"...", "payload":{...}}
 * - response: {"type":"response", "id":"...", "payload":{...}}
 *        hoặc {"type":"response", "id":"...", "error":{"code":"...", "message":"..."}}
 * - event:    {"type":"event",    "event":"...", "payload":{...}}
 *
 * Phân công: [TV3] xuất bản ở Mốc 0; dùng chung cho common/net/ServerConnection và server/net/Dispatcher.
 */
public final class Packet {

    public enum Type {
        REQUEST("request"),
        RESPONSE("response"),
        EVENT("event");

        private final String wire;

        Type(String wire) {
            this.wire = wire;
        }

        public String wire() {
            return wire;
        }

        public static Type fromWire(String value) {
            for (Type t : values()) {
                if (t.wire.equals(value)) {
                    return t;
                }
            }
            throw new IllegalArgumentException("Invalid packet type");
        }
    }

    public record ErrorDetail(String code, String message) {
        public ErrorDetail {
            requireNonBlank(code, "code");
            requireNonBlank(message, "message");
        }
    }

    private static final Gson STRICT_GSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();

    private final Type type;
    private final String id;
    private final String command;
    private final String event;
    private final JsonObject payload;
    private final ErrorDetail error;

    private Packet(Type type, String id, String command, String event, JsonObject payload, ErrorDetail error) {
        this.type = Objects.requireNonNull(type, "type");
        this.id = id;
        this.command = command;
        this.event = event;
        this.payload = payload == null ? null : payload.deepCopy();
        this.error = error;
    }

    public static Packet request(String id, String command, JsonObject payload) {
        requireNonBlank(id, "id");
        requireNonBlank(command, "command");
        return new Packet(Type.REQUEST, id, command, null, payload == null ? new JsonObject() : payload, null);
    }

    public static Packet ok(String id, JsonObject payload) {
        requireNonBlank(id, "id");
        return new Packet(Type.RESPONSE, id, null, null, payload == null ? new JsonObject() : payload, null);
    }

    public static Packet error(String id, String code, String message) {
        requireNonBlank(id, "id");
        return new Packet(Type.RESPONSE, id, null, null, null, new ErrorDetail(code, message));
    }

    public static Packet event(String eventName, JsonObject payload) {
        requireNonBlank(eventName, "event");
        return new Packet(Type.EVENT, null, null, eventName, payload == null ? new JsonObject() : payload, null);
    }

    public Type type() {
        return type;
    }

    public String id() {
        return id;
    }

    public String command() {
        return command;
    }

    public String event() {
        return event;
    }

    public JsonObject payload() {
        return payload == null ? null : payload.deepCopy();
    }

    public ErrorDetail error() {
        return error;
    }

    public boolean isSuccessResponse() {
        return type == Type.RESPONSE && error == null;
    }

    /** Kiểm tra JSON có phải gói phong bì V2 (có trường "type") hay không. */
    public static boolean isEnvelope(JsonObject obj) {
        return obj != null && obj.has("type");
    }

    public JsonObject toJsonObject() {
        JsonObject json = new JsonObject();
        json.addProperty("type", type.wire());
        switch (type) {
            case REQUEST -> {
                json.addProperty("id", id);
                json.addProperty("command", command);
                json.add("payload", payload == null ? new JsonObject() : payload.deepCopy());
            }
            case RESPONSE -> {
                json.addProperty("id", id);
                if (error != null) {
                    JsonObject err = new JsonObject();
                    err.addProperty("code", error.code());
                    err.addProperty("message", error.message());
                    json.add("error", err);
                } else {
                    json.add("payload", payload == null ? new JsonObject() : payload.deepCopy());
                }
            }
            case EVENT -> {
                json.addProperty("event", event);
                json.add("payload", payload == null ? new JsonObject() : payload.deepCopy());
            }
        }
        return json;
    }

    public static Packet fromJson(String line) {
        try {
            JsonObject obj = STRICT_GSON.fromJson(line, JsonObject.class);
            return fromJson(obj);
        } catch (RuntimeException e) {
            // Không lộ nội dung JSON gốc, mật khẩu hay sessionId trong thông báo lỗi.
            throw new IllegalArgumentException("Invalid protocol packet");
        }
    }

    public static Packet fromJson(JsonObject obj) {
        if (obj == null) {
            throw new IllegalArgumentException("Invalid protocol packet");
        }
        try {
            Type type = Type.fromWire(readString(obj, "type"));
            return switch (type) {
                case REQUEST -> {
                    String id = readString(obj, "id");
                    String command = readString(obj, "command");
                    JsonObject payload = readPayloadObject(obj, true);
                    yield request(id, command, payload);
                }
                case RESPONSE -> {
                    String id = readString(obj, "id");
                    JsonElement errorEl = obj.get("error");
                    JsonElement payloadEl = obj.get("payload");
                    if (errorEl != null && !errorEl.isJsonNull()) {
                        if (payloadEl != null && !payloadEl.isJsonNull()) {
                            throw new IllegalArgumentException("Response cannot contain both payload and error");
                        }
                        if (!errorEl.isJsonObject()) {
                            throw new IllegalArgumentException("Error must be a JSON object");
                        }
                        JsonObject detail = errorEl.getAsJsonObject();
                        yield error(id, readString(detail, "code"), readString(detail, "message"));
                    }
                    if (payloadEl == null || !payloadEl.isJsonObject()) {
                        throw new IllegalArgumentException("Response payload required");
                    }
                    yield ok(id, payloadEl.getAsJsonObject());
                }
                case EVENT -> {
                    String eventName = readString(obj, "event");
                    JsonObject payload = readPayloadObject(obj, false);
                    yield event(eventName, payload);
                }
            };
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid protocol packet");
        }
    }

    private static JsonObject readPayloadObject(JsonObject obj, boolean allowMissing) {
        JsonElement el = obj.get("payload");
        if (el == null || el.isJsonNull()) {
            if (allowMissing) {
                return new JsonObject();
            }
            throw new IllegalArgumentException("Payload required");
        }
        if (!el.isJsonObject()) {
            throw new IllegalArgumentException("Payload must be a JSON object");
        }
        return el.getAsJsonObject();
    }

    private static String readString(JsonObject obj, String key) {
        JsonElement value = obj.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()
                || value.getAsString().isBlank()) {
            throw new IllegalArgumentException("Missing string field: " + key);
        }
        return value.getAsString();
    }

    private static void requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }

    @Override
    public String toString() {
        // Không in payload để tránh lộ mật khẩu, token hoặc nội dung chat vào log.
        return switch (type) {
            case REQUEST -> "Packet[REQUEST id=" + id + ", command=" + command + "]";
            case RESPONSE -> "Packet[RESPONSE id=" + id + ", ok=" + (error == null)
                    + (error != null ? ", code=" + error.code() : "") + "]";
            case EVENT -> "Packet[EVENT event=" + event + "]";
        };
    }
}
