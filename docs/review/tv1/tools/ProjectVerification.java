import vn.chat.common.mock.*;
import vn.chat.common.model.*;
import vn.chat.common.enums.*;
import vn.chat.user.app.UserApp;
import vn.chat.admin.app.AdminApp;
import vn.chat.user.bus.*;
import vn.chat.admin.bus.*;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Temporary inspection driver: no application source or persistent database changes. */
public class ProjectVerification {
    static Path out;
    static int failures;
    static void note(String id, Object observed) { System.out.println(id + " | " + observed); }
    static void check(String id, boolean condition) {
        note(id, condition ? "PASS" : "FAIL");
        if (!condition) failures++;
    }
    static List<Component> components(Component root) {
        List<Component> found = new ArrayList<>(); found.add(root);
        if (root instanceof Container c) for (Component child : c.getComponents()) found.addAll(components(child));
        return found;
    }
    static JButton button(Component root, String text) {
        return components(root).stream().filter(c -> c instanceof JButton b && b.getText() != null && b.getText().contains(text))
                .map(c -> (JButton)c).findFirst().orElseThrow(() -> new IllegalStateException("Missing button: " + text));
    }
    static <T extends Window> T window(Class<T> type) {
        return Arrays.stream(Window.getWindows()).filter(w -> w.isShowing() && type.isInstance(w))
                .map(type::cast).findFirst().orElseThrow();
    }
    static void capture(String id, Window w) throws Exception {
        w.validate();
        Container content = w instanceof RootPaneContainer r ? r.getContentPane() : w;
        BufferedImage image = new BufferedImage(content.getWidth(), content.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics(); content.printAll(graphics); graphics.dispose();
        ImageIO.write(image, "png", out.resolve(id + ".png").toFile());
        long todos = components(content).stream().filter(c -> c.isShowing() && c instanceof JLabel l && l.getText() != null && l.getText().contains("TODO")).count();
        note(id + ".render", "PASS; " + image.getWidth() + "x" + image.getHeight() + "; TODO labels=" + todos);
        if (id.equals("U02")) {
            for (Component c : components(content)) if (c instanceof JLabel l && l.isShowing() && l.getText() != null && !l.getText().startsWith("<html>")) {
                int needed = l.getFontMetrics(l.getFont()).stringWidth(l.getText());
                if (needed > l.getWidth()) note("U02.clipped-label", l.getText() + "; required=" + needed + "; width=" + l.getWidth());
            }
        }
    }
    static void modal(JButton trigger, String id) {
        AtomicInteger ticks = new AtomicInteger();
        javax.swing.Timer timer = new javax.swing.Timer(120, null);
        timer.addActionListener(e -> {
            if (ticks.incrementAndGet() > 40) { timer.stop(); note(id, "TIMEOUT"); failures++; return; }
            for (Window w : Window.getWindows()) if (w instanceof JDialog d && d.isShowing()) {
                timer.stop();
                try { if (id != null) capture(id, d); }
                catch (Exception ex) { ex.printStackTrace(); failures++; }
                d.dispose(); return;
            }
        });
        timer.start(); trigger.doClick();
    }
    static void userUI() throws Exception {
        UserApp.main(new String[]{"--login-state=U01-01"}); // Bộ kiểm tra UI V1 chạy mock rõ ràng.
        SwingUtilities.invokeAndWait(() -> {
            try {
                JFrame login = window(vn.chat.user.gui.account.LoginFrame.class);
                check("USER.entrypoint", login.isShowing()); capture("U01", login);
                modal(button(login, "Đăng ký"), "U02");
                modal(button(login, "Quên mật khẩu"), "U03");
                JTextField username = components(login).stream()
                        .filter(c -> "username".equals(c.getName())).map(c -> (JTextField)c).findFirst().orElseThrow();
                username.setText("nguyenvana");
                JPasswordField password = components(login).stream().filter(c -> c instanceof JPasswordField).map(c -> (JPasswordField)c).findFirst().orElseThrow();
                password.setText("wrong_password"); button(login, "Đăng nhập").doClick();
            } catch (Exception ex) { throw new IllegalStateException(ex); }
        });
        // U01 dùng SwingWorker: nhường EDT để timer và kết quả xác thực được xử lý.
        waitForUI(() -> window(vn.chat.user.gui.account.LoginFrame.class).getLoginState()
                == vn.chat.user.gui.account.LoginState.INVALID_CREDENTIALS);
        SwingUtilities.invokeAndWait(() -> {
            JFrame login = window(vn.chat.user.gui.account.LoginFrame.class);
            check("U01.wrong-password-error", components(login).stream().anyMatch(c -> c instanceof JLabel l
                    && l.getText() != null && l.getText().contains("Tên đăng nhập hoặc mật khẩu chưa đúng")));
            JPasswordField password = components(login).stream().filter(c -> c instanceof JPasswordField)
                    .map(c -> (JPasswordField)c).findFirst().orElseThrow();
            password.setText("Pass@123"); button(login, "Đăng nhập").doClick();
        });
        waitForUI(() -> Arrays.stream(Window.getWindows()).anyMatch(w ->
                w instanceof vn.chat.user.navigation.MainFrame && w.isShowing()));
        SwingUtilities.invokeAndWait(() -> {
            try {
                vn.chat.user.navigation.MainFrame main = window(vn.chat.user.navigation.MainFrame.class);
                check("USER.login-navigation", main.isShowing() && Arrays.stream(Window.getWindows())
                        .noneMatch(w -> w instanceof vn.chat.user.gui.account.LoginFrame && w.isShowing()));
                capture("U09-integrated-main", main);
                vn.chat.user.navigation.MainFrame.Screen[] screens = {
                        vn.chat.user.navigation.MainFrame.Screen.FRIENDS,
                        vn.chat.user.navigation.MainFrame.Screen.REQUESTS,
                        vn.chat.user.navigation.MainFrame.Screen.SEARCH,
                        vn.chat.user.navigation.MainFrame.Screen.PROFILE};
                String[] ids = {"U05", "U06", "U07", "U04"};
                for (int i=0; i<ids.length; i++) { main.showScreen(screens[i]); capture(ids[i], main); }
                main.showScreen(vn.chat.user.navigation.MainFrame.Screen.FRIENDS);
            } catch (Exception ex) { ex.printStackTrace(); failures++; }
        });
        waitForUI(() -> components(window(vn.chat.user.navigation.MainFrame.class)).stream()
                .filter(c -> c instanceof vn.chat.user.gui.friend.FriendListPanel)
                .map(c -> (vn.chat.user.gui.friend.FriendListPanel)c).noneMatch(vn.chat.user.gui.friend.FriendListPanel::isBusy));
        SwingUtilities.invokeAndWait(() -> {
            try {
                JFrame main = window(vn.chat.user.navigation.MainFrame.class); capture("U05", main);
                components(main).stream().filter(c -> c instanceof JButton b && b.isShowing() && b.getName() != null
                        && b.getName().startsWith("friendMore_")).map(c -> (JButton)c).findFirst().orElseThrow().doClick();
                Arrays.stream(Window.getWindows()).flatMap(w -> components(w).stream())
                        .filter(c -> c instanceof JMenuItem && c.isShowing() && "friendAction1".equals(c.getName()))
                        .map(c -> (JMenuItem)c).findFirst().orElseThrow().doClick();
                capture("U08-confirmation", main);
                check("U05.confirmation-overlay", components(main).stream().anyMatch(c -> "friendConfirmationOverlay".equals(c.getName()) && c.isShowing()));
            } catch (Exception ex) { ex.printStackTrace(); failures++; }
            finally { for (Window w : Window.getWindows()) w.dispose(); }
        });
    }
    static void waitForUI(java.util.function.BooleanSupplier condition) throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            boolean[] ready = {false};
            SwingUtilities.invokeAndWait(() -> ready[0] = condition.getAsBoolean());
            if (ready[0]) return;
            Thread.sleep(30);
        }
        throw new IllegalStateException("Timed out waiting for Swing state.");
    }
    static void adminUI() throws Exception {
        AdminApp.main(new String[0]);
        SwingUtilities.invokeAndWait(() -> {
            try {
                JFrame frame = window(vn.chat.admin.navigation.AdminFrame.class);
                check("ADMIN.entrypoint", frame.isShowing()); capture("A01", frame);
                JButton add = button(frame, "Thêm người dùng");
                JButton lock = button(frame, "Khóa / Mở khóa");
                note("A01.add-listeners", add.getActionListeners().length);
                note("A01.lock-listeners", lock.getActionListeners().length);
                button(frame, "Lịch sử Login").doClick(); capture("A02", frame);
            } catch (Exception ex) { ex.printStackTrace(); failures++; }
            finally { for (Window w : Window.getWindows()) w.dispose(); }
        });
    }
    static void fresh() { MockDatabase.getInstance().clear(); MockDataSeeder.seedIfEmpty(); }
    static void audit() {
        fresh(); MockDatabase db = MockDatabase.getInstance(); AccountBUS accounts = new AccountBUS();
        note("SEED.counts", "users="+db.getUsers().size()+", friendships="+db.getFriendships().size()+", requests="+db.getFriendRequests().size()+", blocks="+db.getBlockRelations().size()+", loginHistory="+db.getLoginHistories().size());
        Set<Long> ids = new HashSet<>(); Set<String> usernames = new HashSet<>(), emails = new HashSet<>();
        boolean unique = true;
        for(User u : db.getUsers()) unique &= ids.add(u.getId()) && usernames.add(u.getUsername().toLowerCase(Locale.ROOT)) && emails.add(u.getEmail().toLowerCase(Locale.ROOT));
        check("SEED.unique-user-id-username-email", unique);
        check("SEED.social-foreign-keys", db.getFriendships().stream().allMatch(f -> ids.contains(f.getUser1Id()) && ids.contains(f.getUser2Id())) && db.getFriendRequests().stream().allMatch(r -> ids.contains(r.getSenderId()) && ids.contains(r.getReceiverId())) && db.getBlockRelations().stream().allMatch(b -> ids.contains(b.getBlockerId()) && ids.contains(b.getBlockedId())));
        check("SEED.friendship-sql-order", db.getFriendships().stream().allMatch(f -> f.getUser1Id() < f.getUser2Id()));
        long userId = 2L;
        note("SEED.main-user-friends", db.getFriendships().stream().filter(f -> f.contains(userId)).map(f -> db.getUsers().stream().filter(u -> u.getId().equals(f.getOtherUserId(userId))).findFirst().orElseThrow()).map(u -> u.getUsername()+":"+(u.isOnline()?"ONLINE":"OFFLINE")).toList());
        note("SEED.request-statuses", db.getFriendRequests().stream().map(FriendRequest::getStatus).distinct().toList());
        note("SEED.users-blocking-main-user", db.getBlockRelations().stream().filter(b -> b.getBlockedId()==userId).count());
        note("SEED.main-user-login-history", db.getLoginHistories().stream().filter(h -> h.getUserId()==userId).count());
        check("U01.valid-login", accounts.login("nguyenvana","Pass@123").isPresent());
        check("U01.invalid-password-rejected", accounts.login("nguyenvana","wrong_password").isEmpty());
        check("U01.locked-login-rejected", accounts.login("nguyenlocked","Pass@123").isEmpty());
        int histories = db.getLoginHistories().size(); accounts.login("nguyenvana","Pass@123");
        check("U01.login-record-created", db.getLoginHistories().size()==histories+1);
        int friendsInSeed = (int)db.getFriendships().stream().filter(f -> f.contains(userId)).count();
        note("U05.friend-seed-vs-bus", friendsInSeed + " vs " + new FriendBUS().getFriends(userId).size());
        int requests = db.getFriendRequests().size(); boolean sent = new FriendBUS().sendFriendRequest(2L,13L);
        check("U06.send-request-persists", sent && db.getFriendRequests().size()==requests+1);
        int totalHistory = db.getLoginHistories().size();
        List<LoginHistory> filtered = new LoginHistoryBUS().getLoginHistories(userId, LocalDateTime.of(2000,1,1,0,0), LocalDateTime.of(2000,1,2,0,0));
        note("A02.empty-range-actual-count", filtered.size()+" (expected 0; total="+totalHistory+")");
        check("A02.date-filter", filtered.isEmpty());
        User original = db.getUsers().stream().filter(u -> u.getId()==userId).findFirst().orElseThrow();
        User detached = new User(original.getId(), original.getUsername(), original.getPassword(), "Changed by verification", original.getAddress(), original.getDateOfBirth(), original.getGender(), original.getEmail(), original.getStatus());
        check("U04.profile-update-persists", accounts.updateProfile(detached) && original.getFullName().equals(detached.getFullName()));
        check("A01.lock-mutates-mock", new AdminUserBUS().lockOrUnlockUser(userId,true) && original.getStatus()==AccountStatus.LOCKED);
        fresh(); User duplicate = new User(0L,"nguyenvana","x","Duplicate","Test",LocalDate.of(2000,1,1),Gender.OTHER,"nguyenvana@gmail.com",AccountStatus.ACTIVE);
        check("U02.duplicate-user-rejected", !accounts.register(duplicate));
        fresh(); check("U03.existing-email-reset", accounts.forgotPassword("nguyenvana@gmail.com"));
        check("U03.unknown-email-rejected", !accounts.forgotPassword("missing@example.test"));
        note("U03.reset-is-fixed", accounts.login("nguyenvana","Reset@123").isPresent());
        note("ENUM.account-status", Arrays.toString(AccountStatus.values()));
        note("ENUM.gender", Arrays.toString(Gender.values()));
        note("ENUM.friend-request-status", Arrays.toString(FriendRequestStatus.values()));
        note("AUDIT.behavior-failures", failures);
        // Failed expectations document existing defects; do not change application code.
        fresh();
    }
    public static void main(String[] args) throws Exception {
        System.setOut(new java.io.PrintStream(System.out, true, java.nio.charset.StandardCharsets.UTF_8));
        System.setErr(new java.io.PrintStream(System.err, true, java.nio.charset.StandardCharsets.UTF_8));
        out=Paths.get(args[1]); Files.createDirectories(out);
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{error.printStackTrace(); System.exit(2);});
        if(args[0].equals("user")) userUI(); else if(args[0].equals("admin")) adminUI(); else audit();
        System.out.println("INSPECTION_COMPLETE mode="+args[0]+" failed-expectations="+failures);
        System.exit(args[0].equals("audit") ? 0 : (failures==0 ? 0 : 1));
    }
}
