package vn.chat.user.app;

import com.google.gson.Gson;
import vn.chat.common.net.TlsAuthClient;
import vn.chat.common.net.TlsContexts;
import vn.chat.common.protocol.AuthRequest;
import vn.chat.common.protocol.AuthResponse;
import java.nio.file.Path;
import java.util.Arrays;

/** Client mẫu LOGIN; mật khẩu lấy từ console hoặc env, không từ command line. */
public final class LoginClient {
    public static void main(String[] args) throws Exception {
        String host = System.getenv().getOrDefault("CHAT_SERVER_HOST", "localhost");
        int port = Integer.parseInt(System.getenv().getOrDefault("CHAT_SERVER_PORT", "8443"));
        Path store = Path.of(System.getenv().getOrDefault("CHAT_TLS_TRUSTSTORE", ".tls/client-truststore.p12"));
        String username = System.getenv().getOrDefault("CHAT_LOGIN_USERNAME", "nguyenvana");
        String loginPassword = System.getenv("CHAT_LOGIN_PASSWORD");
        if (loginPassword == null && System.console() != null) {
            char[] input = System.console().readPassword("Password for %s: ", username);
            if (input != null) { loginPassword = new String(input); Arrays.fill(input, '\0'); }
        }
        if (loginPassword == null) throw new IllegalArgumentException("Set CHAT_LOGIN_PASSWORD or use a console");
        char[] password = TlsContexts.storePassword();
        javax.net.ssl.SSLContext context;
        try { context = TlsContexts.client(store, password); }
        finally { Arrays.fill(password, '\0'); }
        try (TlsAuthClient client = new TlsAuthClient(context, host, port)) {
            System.out.println("Connected using " + client.tlsProtocol());
            AuthResponse result = client.send(new AuthRequest("LOGIN", username, loginPassword));
            System.out.println(new Gson().toJson(result));
            if (result.code() != AuthResponse.Code.OK) throw new IllegalStateException("LOGIN failed: " + result.code());
            System.out.println("WHOAMI: " + new Gson().toJson(client.send(new AuthRequest("WHOAMI", null, null))));
            System.out.println("LOGOUT: " + new Gson().toJson(client.send(new AuthRequest("LOGOUT", null, null))));
        }
    }
}
