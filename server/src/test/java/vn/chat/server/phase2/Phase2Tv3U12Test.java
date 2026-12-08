package vn.chat.server.phase2;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.admin.bus.SpamBUS;
import vn.chat.admin.net.AdminRuntime;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.SpamReportStatus;
import vn.chat.common.model.SpamReport;
import vn.chat.common.protocol.Commands;
import vn.chat.common.protocol.Packet;
import vn.chat.server.app.Phase1Application;
import vn.chat.server.config.AppConfig;
import vn.chat.server.dao.account.AccountRepository;
import vn.chat.server.handler.auth.LoginService;
import vn.chat.server.handler.llm.LlmService;
import vn.chat.server.phase1.PostgresServerSupport;
import vn.chat.user.bus.AccountBUS;
import vn.chat.user.bus.LlmAssistBUS;
import vn.chat.user.bus.SpamReportBUS;
import vn.chat.user.gui.chat.LlmAssistDialog;
import vn.chat.user.gui.chat.ReportSpamDialog;
import vn.chat.user.net.ClientRuntime;

import javax.swing.*;
import java.awt.*;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử tích hợp Phase 2 TV3 (U12) trên PostgreSQL + TLS thật:
 * - LlmAssistBUS & LlmAssistDialog: gọi LLM_REWRITE (LIVE_API qua fixture HTTP cục bộ + FALLBACK + cô lập phiên).
 * - SpamReportBUS & ReportSpamDialog: gọi SPAM_REPORT_CREATE, kiểm tra lưu PostgreSQL, hiện trên Admin A04,
 *   chặn trùng PENDING và cô lập phiên.
 */
@Timeout(30)
@EnabledIfEnvironmentVariable(named = "CHAT_TEST_DB_URL", matches = ".+/chatme_phase1_test")
class Phase2Tv3U12Test extends PostgresServerSupport {

    @BeforeEach
    void enableRuntime() {
        ClientRuntime.enable(trustedContext, "localhost", server.port());
        AdminRuntime.enable(trustedContext, "localhost", server.port());
    }

    @AfterEach
    void disableRuntime() {
        ClientRuntime.disable();
        AdminRuntime.disable();
    }

    @Test
    void llmAssistDialogCallsServerLiveApiAndAppliesSuggestionToCallback() throws Exception {
        var login = new AccountBUS().authenticate("nguyenvana", "Pass@123");
        assertEquals(AccountBUS.LoginStatus.SUCCESS, login.status());

        // 1. Khi server chưa có API key -> trả FALLBACK_NO_API_KEY
        var fallback = new LlmAssistBUS().rewriteDetailed("Chiều nay họp nhóm nhé", LlmAssistBUS.Tone.CONCISE);
        assertTrue(fallback.isFallback());
        assertFalse(fallback.suggestion().isBlank());

        // 2. Nối fixture Gemini HTTP cục bộ -> LlmAssistDialog gọi LIVE_API và áp dụng vào callback
        try (var api = new LocalGeminiApi(200, "Chiều nay nhóm mình họp lúc 3 giờ nha bạn!")) {
            wireLocalGemini(api);
            AtomicReference<String> applied = new AtomicReference<>();
            LlmAssistDialog dialog = edt(() -> {
                LlmAssistDialog d = new LlmAssistDialog(null, "Trần Thị Bích", "chieu nay hop 3h", applied::set);
                d.setModal(false);
                d.setVisible(true);
                return d;
            });
            try {
                // Kiểm tra báo lỗi khi bản nháp trống
                edt(() -> {
                    ((JTextArea) find(dialog, "llmDraft")).setText("   ");
                    return null;
                });
                click(dialog, "llmGenerate");
                assertNotNull(edt(() -> find(dialog, "llmErrorBanner")));

                // Nhập bản nháp hợp lệ, chọn văn phong Thân thiện và gọi server
                edt(() -> {
                    ((JTextArea) find(dialog, "llmDraft")).setText("Chiều nay họp lúc 3h");
                    return null;
                });
                click(dialog, "llmTone_FRIENDLY");
                click(dialog, "llmGenerate");

                await(() -> edt(() -> find(dialog, "llmApply").isEnabled()));
                assertEquals("Chiều nay nhóm mình họp lúc 3 giờ nha bạn!",
                        edt(() -> ((JTextArea) find(dialog, "llmSuggestion")).getText()));
                String wire = api.received.get(4, TimeUnit.SECONDS);
                assertTrue(wire.contains("x-goog-api-key: phase2-u12-fixture"));
                assertTrue(wire.contains("Chiều nay họp lúc 3h"));

                click(dialog, "llmApply");
                await(() -> applied.get() != null);
                assertEquals("Chiều nay nhóm mình họp lúc 3 giờ nha bạn!", applied.get());
            } finally {
                edt(() -> {
                    dialog.dispose();
                    return null;
                });
            }
        }
    }

    @Test
    void reportSpamDialogPersistsToPostgresVisibleInAdminAndRejectsDuplicatePending() throws Exception {
        var login = new AccountBUS().authenticate("nguyenvana", "Pass@123");
        assertEquals(AccountBUS.LoginStatus.SUCCESS, login.status());
        long reporterId = login.user().getId();
        long targetId = 4L; // lequangc (ACTIVE, chưa có PENDING từ nguyenvana)

        AtomicReference<SpamReport> createdRef = new AtomicReference<>();
        ReportSpamDialog dialog = edt(() -> {
            ReportSpamDialog d = new ReportSpamDialog(null, reporterId, targetId, "Lê Quang Cường", "lequangc",
                    null, null, "", createdRef::set);
            d.setModal(false);
            d.setVisible(true);
            return d;
        });
        try {
            // 1. Lý do chỉ có khoảng trắng -> giữ nguyên form và hiện lỗi
            edt(() -> {
                ((JTextArea) find(dialog, "spamReason")).setText("   ");
                return null;
            });
            click(dialog, "spamNext");
            assertNotNull(edt(() -> find(dialog, "spamFormError")));

            // 2. Nhập lý do hợp lệ -> bước xác nhận -> gửi báo cáo lên server PostgreSQL
            edt(() -> {
                ((JTextArea) find(dialog, "spamReason")).setText("Gửi liên kết lừa đảo trong nhóm");
                return null;
            });
            click(dialog, "spamNext");
            await(() -> edt(() -> find(dialog, "spamSubmit") != null));
            click(dialog, "spamSubmit");

            await(() -> createdRef.get() != null);
            SpamReport created = createdRef.get();
            assertNotNull(created.getId());
            assertEquals(reporterId, created.getReporterId());
            assertEquals(targetId, created.getReportedUserId());
            assertEquals(SpamReportStatus.PENDING, created.getStatus());
            assertEquals("Gửi liên kết lừa đảo trong nhóm", created.getReason());
            assertNotNull(created.getReportedAt());
        } finally {
            edt(() -> {
                dialog.dispose();
                return null;
            });
        }

        // 3. Kiểm tra DB PostgreSQL: không tự khóa người bị báo cáo và Admin A04 đọc được ngay
        assertEquals(1, queryCount("SELECT count(*) FROM spam_reports WHERE id = " + createdRef.get().getId()
                + " AND status = 'PENDING'"));
        assertEquals(1, queryCount("SELECT count(*) FROM users WHERE id = " + targetId + " AND status = 'ACTIVE'"));

        AdminRuntime.login("admin", "Admin@123");
        SpamBUS adminSpam = new SpamBUS();
        SpamReport visibleInAdmin = adminSpam.getReport(createdRef.get().getId());
        assertNotNull(visibleInAdmin);
        assertEquals(SpamReportStatus.PENDING, visibleInAdmin.getStatus());
        assertEquals(AccountStatus.ACTIVE, adminSpam.getUser(targetId).getStatus());

        // 4. Báo cáo trùng PENDING lần 2 -> hộp thoại hiển thị lỗi CONFLICT từ server
        ReportSpamDialog dupDialog = edt(() -> {
            ReportSpamDialog d = new ReportSpamDialog(null, reporterId, targetId, "Lê Quang Cường", "lequangc",
                    null, null, "", r -> fail("Không được tạo trùng báo cáo PENDING"));
            d.setModal(false);
            d.setVisible(true);
            return d;
        });
        try {
            edt(() -> {
                ((JTextArea) find(dupDialog, "spamReason")).setText("Báo cáo lặp lại");
                return null;
            });
            click(dupDialog, "spamNext");
            await(() -> edt(() -> find(dupDialog, "spamSubmit") != null));
            click(dupDialog, "spamSubmit");
            await(() -> edt(() -> find(dupDialog, "spamConfirmError") != null));
            String err = edt(() -> find(dupDialog, "spamConfirmError").getAccessibleContext().getAccessibleName());
            assertTrue(err.contains("đang chờ xử lý"));
        } finally {
            edt(() -> {
                dupDialog.dispose();
                return null;
            });
        }
    }

    @Test
    void detachedU12BusCannotCallAfterLogout() {
        assertEquals(AccountBUS.LoginStatus.SUCCESS, new AccountBUS().authenticate("nguyenvana", "Pass@123").status());
        LlmAssistBUS oldLlm = new LlmAssistBUS();
        SpamReportBUS oldSpam = new SpamReportBUS();

        ClientRuntime.logout();
        assertEquals(AccountBUS.LoginStatus.SUCCESS, new AccountBUS().authenticate("tranthib", "Pass@123").status());

        assertThrows(CancellationException.class, () -> oldLlm.rewrite("Xin chào", LlmAssistBUS.Tone.POLITE));
        assertThrows(CancellationException.class, () -> oldSpam.report(2L, 4L, null, "Spam từ phiên cũ"));
    }

    private static <T> T edt(Callable<T> action) throws Exception {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> error = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                result.set(action.call());
            } catch (Throwable t) {
                error.set(t);
            }
        });
        if (error.get() != null) {
            if (error.get() instanceof Exception e) throw e;
            throw new AssertionError(error.get());
        }
        return result.get();
    }

    private static void await(Callable<Boolean> condition) throws Exception {
        long deadline = System.currentTimeMillis() + 8_000;
        while (System.currentTimeMillis() < deadline) {
            if (Boolean.TRUE.equals(condition.call())) return;
            Thread.sleep(25);
        }
        fail("Hết thời gian chờ điều kiện kiểm thử.");
    }

    private static Component find(Container root, String name) {
        if (name.equals(root.getName())) return root;
        for (Component c : root.getComponents()) {
            if (name.equals(c.getName())) return c;
            if (c instanceof Container child) {
                Component found = find(child, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void click(Container root, String name) throws Exception {
        edt(() -> {
            Component c = find(root, name);
            assertNotNull(c, "Không tìm thấy nút " + name);
            ((AbstractButton) c).doClick();
            return null;
        });
    }

    private static int queryCount(String sql) throws Exception {
        try (var conn = jdbc(); var st = conn.createStatement(); var rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private void wireLocalGemini(LocalGeminiApi api) throws Exception {
        Properties p = new Properties();
        p.setProperty("llm.apiUrl", "http://127.0.0.1:" + api.socket.getLocalPort() + "/generate");
        p.setProperty("llm.apiKey", "phase2-u12-fixture");
        p.setProperty("llm.provider", "gemini");
        var path = root.resolve(".local/phase2-u12-llm.properties");
        Files.createDirectories(path.getParent());
        try (var out = Files.newBufferedWriter(path)) {
            p.store(out, "Phase 2 U12 local Gemini fixture");
        }
        var service = new LlmService(new LoginService(new AccountRepository(), application.sessions()), AppConfig.load(path));
        application.dispatcher().registerAuthenticated(Commands.LLM_REWRITE,
                Phase1Application.safe((ctx, req) -> Packet.ok(req.id(), service.rewrite(ctx, req.payload()))));
    }

    private static final class LocalGeminiApi implements AutoCloseable {
        final ServerSocket socket = new ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"));
        final CompletableFuture<String> received = new CompletableFuture<>();
        final ExecutorService worker = Executors.newSingleThreadExecutor();

        LocalGeminiApi(int status, String text) throws Exception {
            socket.setSoTimeout(7000);
            worker.submit(() -> {
                try (var peer = socket.accept()) {
                    peer.setSoTimeout(5000);
                    var in = new BufferedInputStream(peer.getInputStream());
                    var header = new ByteArrayOutputStream();
                    while (!header.toString(StandardCharsets.ISO_8859_1).endsWith("\r\n\r\n")) {
                        int b = in.read();
                        if (b < 0 || header.size() > 8192) throw new IOException();
                        header.write(b);
                    }
                    String headers = header.toString(StandardCharsets.ISO_8859_1);
                    int length = 0;
                    for (String line : headers.split("\r\n")) {
                        if (line.toLowerCase(Locale.ROOT).startsWith("content-length:")) {
                            length = Integer.parseInt(line.substring(15).trim());
                        }
                    }
                    received.complete(headers + new String(in.readNBytes(length), StandardCharsets.UTF_8));
                    JsonObject value = new JsonObject();
                    value.addProperty("text", text);
                    JsonArray parts = new JsonArray();
                    parts.add(value);
                    JsonObject content = new JsonObject();
                    content.add("parts", parts);
                    JsonObject candidate = new JsonObject();
                    candidate.add("content", content);
                    JsonArray candidates = new JsonArray();
                    candidates.add(candidate);
                    JsonObject result = new JsonObject();
                    result.add("candidates", candidates);
                    byte[] body = result.toString().getBytes(StandardCharsets.UTF_8);
                    var out = peer.getOutputStream();
                    out.write(("HTTP/1.1 " + status + " OK\r\nContent-Type: application/json\r\nContent-Length: "
                            + body.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    out.write(body);
                    out.flush();
                } catch (Exception e) {
                    received.completeExceptionally(e);
                }
            });
        }

        @Override
        public void close() throws Exception {
            socket.close();
            worker.shutdownNow();
            assertTrue(worker.awaitTermination(3, TimeUnit.SECONDS));
        }
    }
}
