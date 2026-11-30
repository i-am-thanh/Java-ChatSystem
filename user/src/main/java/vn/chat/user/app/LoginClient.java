package vn.chat.user.app;

import vn.chat.user.net.ClientRuntime;
import java.nio.file.Path;
import java.util.Arrays;

/** Client mẫu LOGIN; mật khẩu lấy từ console hoặc env, không từ command line. */
public final class LoginClient {
    public static void main(String[] args) throws Exception {
        String username = System.getenv().getOrDefault("CHAT_LOGIN_USERNAME", "nguyenvana");
        String loginPassword = System.getenv("CHAT_LOGIN_PASSWORD");
        if (loginPassword == null && System.console() != null) {
            char[] input = System.console().readPassword("Password for %s: ", username);
            if (input != null) { loginPassword = new String(input); Arrays.fill(input, '\0'); }
        }
        if (loginPassword == null) throw new IllegalArgumentException("Set CHAT_LOGIN_PASSWORD or use a console");
        Path config=Path.of("config.properties");for(String arg:args)if(arg.startsWith("--config="))config=Path.of(arg.substring(9));
        ClientRuntime.enable(config);
        try {
            var result=ClientRuntime.call("LOGIN",ClientRuntime.data("username",username,"password",loginPassword,"deviceInfo","ChatMe LOGIN sample"));
            System.out.println("LOGIN: OK; username="+result.getAsJsonObject("session").get("username").getAsString()+"; role="+result.getAsJsonObject("session").get("role").getAsString());
            var who=ClientRuntime.call("WHOAMI",ClientRuntime.data());
            System.out.println("WHOAMI: userId="+who.getAsJsonObject("session").get("userId").getAsLong());
            System.out.println("LOGOUT: "+ClientRuntime.call("LOGOUT",ClientRuntime.data()).get("loggedOut").getAsBoolean());
        } finally {ClientRuntime.disable();}
    }
}
