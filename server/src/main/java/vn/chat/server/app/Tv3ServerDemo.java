package vn.chat.server.app;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import vn.chat.common.net.ServerConnection;
import vn.chat.common.net.TlsContexts;
import vn.chat.common.protocol.Commands;
import vn.chat.common.protocol.Events;
import vn.chat.server.config.AppConfig;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.entity.AccountEntity;
import vn.chat.server.net.TlsChatServer;

import javax.net.ssl.SSLContext;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.concurrent.*;

/**
 * Chương trình demo trực tiếp toàn bộ tầng Server V2 của TV3 qua TLS + PostgreSQL thật:
 * Khởi động TlsChatServer + Phase1Application (Hibernate/HikariCP -> PostgreSQL),
 * mở 2 kết nối TLS thật (nguyenvana & admin) và thực thi lần lượt:
 * 1) Chặn phân quyền Admin (NFR-12)
 * 2) A01 Quản lý người dùng (List, Create BCrypt, Reset Pass, Lock + Push ACCOUNT_LOCKED, Friends, Delete)
 * 3) A02 Nhật ký đăng nhập
 * 4) U12 + A04 Báo cáo Spam (User báo cáo, chống trùng, Admin xem chi tiết & khóa nguyên tử)
 * 5) A05 - A09 Thống kê & Biểu đồ 12 tháng
 * 6) U12 Gợi ý tin nhắn AI (LLM_REWRITE)
 */
public final class Tv3ServerDemo {

    public static void main(String[] args) throws Exception {
        AppConfig config = AppConfig.load(args);
        char[] password = config.tlsStorePassword();
        SSLContext serverCtx;
        SSLContext clientCtx;
        try {
            serverCtx = TlsContexts.server(config.tlsKeystore(), password.clone());
            clientCtx = TlsContexts.client(config.tlsTruststore(), password.clone());
        } finally {
            Arrays.fill(password, '\0');
        }

        HibernateUtil.registerEntity(AccountEntity.class);
        HibernateUtil.init(config);
        Phase1Application app = new Phase1Application(config);

        ExecutorService acceptor = Executors.newSingleThreadExecutor();
        try (TlsChatServer server = new TlsChatServer(serverCtx, InetAddress.getByName("127.0.0.1"), 0,
                app.sessions(), app.dispatcher())) {
            app.eventSink(server::sendEventToUser);
            Future<?> serving = acceptor.submit(() -> {
                server.serve();
                return null;
            });

            System.out.println("=========================================================================");
            System.out.println("  DEMO TANG SERVER V2 (TV3) - TLS 1.3 + HIBERNATE/HIKARICP + POSTGRESQL  ");
            System.out.println("  Server dang chay tai 127.0.0.1:" + server.port() + " | DB: " + config.dbUrl());
            System.out.println("=========================================================================");

            try (ServerConnection userConn = ServerConnection.connect(clientCtx, "localhost", server.port()).get(5, TimeUnit.SECONDS);
                 ServerConnection adminConn = ServerConnection.connect(clientCtx, "localhost", server.port()).get(5, TimeUnit.SECONDS)) {

                System.out.println("\n[1] DANG NHAP & KIEM TRA PHAN QUYEN ADMIN (NFR-12)");
                var uLogin = req(userConn, Commands.LOGIN, obj("username", "nguyenvana", "password", "Pass@123"));
                System.out.println("  -> User 'nguyenvana' dang nhap: ok=" + uLogin.successful()
                        + ", role=" + uLogin.payload().getAsJsonObject("session").get("role").getAsString()
                        + ", TLS=" + userConn.tlsProtocol());

                var forbidden = req(userConn, Commands.ADMIN_USER_LIST, new JsonObject());
                System.out.println("  -> User thu goi ADMIN_USER_LIST: ok=" + forbidden.successful()
                        + ", error=" + forbidden.error().code() + " (" + forbidden.error().message() + ")");

                var aLogin = req(adminConn, Commands.LOGIN, obj("username", "admin", "password", "Admin@123"));
                System.out.println("  -> Admin 'admin' dang nhap: ok=" + aLogin.successful()
                        + ", role=" + aLogin.payload().getAsJsonObject("session").get("role").getAsString());

                System.out.println("\n[2] A01 - QUAN LY NGUOI DUNG (POSTGRESQL + BCRYPT + PUSH LOCK)");
                var listUsers = req(adminConn, Commands.ADMIN_USER_LIST, intProp(obj("sort", "CREATED_DESC"), "limit", 3));
                System.out.println("  -> ADMIN_USER_LIST: tong=" + listUsers.payload().get("total").getAsLong()
                        + " (active=" + listUsers.payload().get("activeCount").getAsLong()
                        + ", locked=" + listUsers.payload().get("lockedCount").getAsLong()
                        + ", nextOffset=" + listUsers.payload().get("nextOffset").getAsInt() + ")");

                String demoUsername = "demo_sv_" + (System.currentTimeMillis() % 10000);
                JsonObject createPayload = obj("username", demoUsername, "fullName", "Sinh Vien Demo V2",
                        "email", demoUsername + "@hcmus.edu.vn", "password", "Demo@1234", "gender", "MALE");
                var created = req(adminConn, Commands.ADMIN_USER_CREATE, createPayload);
                long newId = created.payload().getAsJsonObject("user").get("id").getAsLong();
                System.out.println("  -> ADMIN_USER_CREATE: tao thanh cong id=" + newId + " (@" + demoUsername + ", hash BCrypt)");

                JsonObject resetPayload = obj("newPassword", "Reset@999");
                resetPayload.addProperty("userId", newId);
                req(adminConn, Commands.ADMIN_USER_RESET_PASSWORD, resetPayload);
                System.out.println("  -> ADMIN_USER_RESET_PASSWORD: da doi sang mat khau moi 'Reset@999'");

                try (ServerConnection demoUserConn = ServerConnection.connect(clientCtx, "localhost", server.port()).get(5, TimeUnit.SECONDS)) {
                    CompletableFuture<String> pushMsg = new CompletableFuture<>();
                    demoUserConn.addEventListener(ev -> {
                        if (Events.ACCOUNT_LOCKED.equals(ev.name())) {
                            pushMsg.complete(ev.payload().get("reason").getAsString());
                        }
                    });
                    var demoLogin = req(demoUserConn, Commands.LOGIN, obj("username", demoUsername, "password", "Reset@999"));
                    System.out.println("  -> Xac minh @" + demoUsername + " dang nhap bang pass moi: ok=" + demoLogin.successful());

                    JsonObject lockPayload = obj("status", "LOCKED");
                    lockPayload.addProperty("userId", newId);
                    var lockRes = req(adminConn, Commands.ADMIN_USER_SET_STATUS, lockPayload);
                    System.out.println("  -> ADMIN_USER_SET_STATUS(LOCKED): status="
                            + lockRes.payload().getAsJsonObject("user").get("status").getAsString());
                    System.out.println("  -> Client @" + demoUsername + " nhan PUSH realtime ACCOUNT_LOCKED: \""
                            + pushMsg.get(3, TimeUnit.SECONDS) + "\"");
                }

                JsonObject delPayload = new JsonObject();
                delPayload.addProperty("userId", newId);
                req(adminConn, Commands.ADMIN_USER_DELETE, delPayload);
                System.out.println("  -> ADMIN_USER_DELETE: da don sach tai khoan demo id=" + newId);

                System.out.println("\n[3] A02 - NHAT KY DANG NHAP TOAN HE THONG");
                var logs = req(adminConn, Commands.ADMIN_LOGIN_HISTORY_LIST, intProp(new JsonObject(), "limit", 4));
                System.out.println("  -> ADMIN_LOGIN_HISTORY_LIST: tong=" + logs.payload().get("total").getAsLong() + " luot. 3 luot gan nhat:");
                JsonArray histArr = logs.payload().getAsJsonArray("histories");
                for (int i = 0; i < Math.min(3, histArr.size()); i++) {
                    JsonObject h = histArr.get(i).getAsJsonObject();
                    System.out.println("     - " + h.get("loginTime").getAsString() + " | @" + h.get("username").getAsString()
                            + " | " + h.get("fullName").getAsString() + " | IP=" + h.get("ipAddress").getAsString());
                }

                System.out.println("\n[4] U12 & A04 - BAO CAO SPAM (CHONG TRUNG + KHOA NGUYEN TU)");
                JsonObject spamReq = obj("reason", "Demo bao cao gui link quang cao rac");
                spamReq.addProperty("reportedUserId", 6L);
                var spamCreated = req(userConn, Commands.SPAM_REPORT_CREATE, spamReq);
                long repId = spamCreated.payload().getAsJsonObject("report").get("id").getAsLong();
                System.out.println("  -> User 'nguyenvana' gui SPAM_REPORT_CREATE: id=#" + repId + " (status=PENDING)");

                var dupSpam = req(userConn, Commands.SPAM_REPORT_CREATE, spamReq);
                System.out.println("  -> Thu bao trung khi dang PENDING: ok=" + dupSpam.successful()
                        + ", error=" + dupSpam.error().code());

                var spamList = req(adminConn, Commands.ADMIN_SPAM_LIST, intProp(new JsonObject(), "limit", 3));
                System.out.println("  -> ADMIN_SPAM_LIST: total=" + spamList.payload().get("total").getAsLong()
                        + ", pending=" + spamList.payload().get("pendingCount").getAsLong()
                        + ", resolved=" + spamList.payload().get("resolvedCount").getAsLong());

                JsonObject dismissReq = new JsonObject();
                dismissReq.addProperty("reportId", repId);
                var dismissed = req(adminConn, Commands.ADMIN_SPAM_DISMISS, dismissReq);
                System.out.println("  -> ADMIN_SPAM_DISMISS (#" + repId + "): status="
                        + dismissed.payload().get("status").getAsString() + ", userLocked="
                        + dismissed.payload().get("userLocked").getAsBoolean());

                System.out.println("\n[5] A05 - A09 - THONG KE & BIEU DO 12 THANG (POSTGRESQL)");
                var a05 = req(adminConn, Commands.ADMIN_STATS_NEW_REGISTRATIONS, intProp(new JsonObject(), "limit", 3));
                System.out.println("  -> A05 Dang ky moi: total=" + a05.payload().get("total").getAsLong() + " users");

                var a06 = req(adminConn, Commands.ADMIN_STATS_MONTHLY_REGISTRATIONS, intProp(new JsonObject(), "year", 2026));
                System.out.println("  -> A06 Bieu do dang ky 2026 (T1..T12): " + a06.payload().getAsJsonArray("months")
                        + " | Tong=" + a06.payload().get("total").getAsInt());

                JsonObject a07Req = intProp(obj("operator", "GREATER"), "value", 0);
                a07Req.addProperty("limit", 4);
                var a07 = req(adminConn, Commands.ADMIN_STATS_FRIENDS, a07Req);
                System.out.println("  -> A07 Thong ke ban be (> 0 ban truc tiep): total=" + a07.payload().get("total").getAsInt());
                for (JsonElement el : a07.payload().getAsJsonArray("items")) {
                    JsonObject r = el.getAsJsonObject();
                    System.out.println("     - " + r.get("fullName").getAsString() + " (@" + r.get("username").getAsString()
                            + "): truc tiep=" + r.get("directFriends").getAsInt()
                            + ", pham vi 2 buoc=" + r.get("friendsOfFriends").getAsInt());
                }

                var a08 = req(adminConn, Commands.ADMIN_STATS_ACTIVITY, intProp(new JsonObject(), "limit", 4));
                System.out.println("  -> A08 Thong ke hoat dong: total=" + a08.payload().get("total").getAsLong() + " users hoat dong");
                for (JsonElement el : a08.payload().getAsJsonArray("items")) {
                    JsonObject r = el.getAsJsonObject();
                    System.out.println("     - " + r.get("fullName").getAsString()
                            + ": mo app=" + r.get("appOpens").getAsInt()
                            + ", nguoi chat=" + r.get("directChatPartners").getAsInt()
                            + ", nhom chat=" + r.get("groupsChatted").getAsInt());
                }

                var a09 = req(adminConn, Commands.ADMIN_STATS_MONTHLY_ACTIVITY, intProp(new JsonObject(), "year", 2026));
                System.out.println("  -> A09 Bieu do hoat dong 2026 (T1..T12): " + a09.payload().getAsJsonArray("months")
                        + " | Trong nam=" + a09.payload().get("yearlyActiveUsers").getAsLong() + " nguoi");

                System.out.println("\n[6] U12 - GOI Y TIN NHAN AI (LLM_REWRITE)");
                for (String tone : new String[]{"POLITE", "FRIENDLY", "CONCISE"}) {
                    var llm = req(userConn, Commands.LLM_REWRITE, obj("draft", "Gửi mình bản phân công V2 nhé", "tone", tone));
                    System.out.println("  -> Tone=" + tone + " [" + llm.payload().get("mode").getAsString() + "]: "
                            + llm.payload().get("suggestion").getAsString());
                }

                System.out.println("\n=========================================================================");
                System.out.println("  HOAN TAT DEMO TANG SERVER TV3 - TAT CA CHUC NANG HOAT DONG CHINH XAC!  ");
                System.out.println("=========================================================================");
            } finally {
                server.close();
                serving.get(5, TimeUnit.SECONDS);
            }
        } finally {
            acceptor.shutdownNow();
            HibernateUtil.shutdown();
        }
    }

    private static ServerConnection.Response req(ServerConnection conn, String cmd, JsonObject payload) throws Exception {
        return conn.request(cmd, payload).get(8, TimeUnit.SECONDS);
    }

    private static JsonObject obj(String... kv) {
        JsonObject o = new JsonObject();
        for (int i = 0; i < kv.length; i += 2) {
            o.addProperty(kv[i], kv[i + 1]);
        }
        return o;
    }

    private static JsonObject intProp(JsonObject o, String key, int value) {
        o.addProperty(key, value);
        return o;
    }
}
