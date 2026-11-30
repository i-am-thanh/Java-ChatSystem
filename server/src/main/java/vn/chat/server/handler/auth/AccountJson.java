package vn.chat.server.handler.auth;

import com.google.gson.JsonObject;
import vn.chat.server.entity.AccountEntity;
import vn.chat.common.protocol.AuthResponse.Identity;

public final class AccountJson {
    private AccountJson() { }
    public static JsonObject user(AccountEntity account) {
        var user = account.snapshot();
        JsonObject json = new JsonObject();
        json.addProperty("id", user.getId()); json.addProperty("username", user.getUsername());
        json.addProperty("fullName", user.getFullName()); json.addProperty("email", user.getEmail());
        json.addProperty("address", user.getAddress());
        json.addProperty("dateOfBirth", user.getDateOfBirth() == null ? null : user.getDateOfBirth().toString());
        json.addProperty("gender", user.getGender() == null ? null : user.getGender().name());
        json.addProperty("status", user.getStatus().name()); json.addProperty("role", user.getRole().name());
        json.addProperty("online", user.isOnline()); json.addProperty("createdAt", user.getCreatedAt().toString());
        json.addProperty("updatedAt", user.getUpdatedAt().toString());
        return json;
    }
    public static JsonObject session(Identity identity, AccountEntity account) {
        JsonObject session = new JsonObject();
        session.addProperty("sessionId", identity.sessionId()); session.addProperty("userId", identity.userId());
        session.addProperty("username", account.username); session.addProperty("role", account.role.name());
        JsonObject result = new JsonObject(); result.add("session", session); result.add("user", user(account));
        return result;
    }
    public static String text(JsonObject payload, String key) {
        var value = payload.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }
}
