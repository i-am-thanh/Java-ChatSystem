import vn.chat.common.mock.*;
import vn.chat.common.model.User;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.bus.*;
import vn.chat.user.dao.AccountDAO;
import vn.chat.user.gui.account.*;
import vn.chat.user.navigation.MainFrame;
import vn.chat.user.app.UserApp;
import javax.swing.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicBoolean;

/** Duyệt 18 trạng thái U04 và thao tác thật trên mock, không sửa dữ liệu ngoài JVM. */
public class U04Verification {
    static ProfileDialog dialog;
    static User user;
    static int checks;
    static Path out;
    static <T> T edt(Callable<T> call) throws Exception {
        FutureTask<T> task = new FutureTask<>(call); SwingUtilities.invokeAndWait(task); return task.get();
    }
    static List<Component> all(Component c) {
        List<Component> result = new ArrayList<>(); result.add(c);
        if (c instanceof Container parent) for (Component child : parent.getComponents()) result.addAll(all(child)); return result;
    }
    static <T> T named(String name, Class<T> type) {
        return named(dialog.getContentPane(), name, type);
    }
    static <T> T named(Component parent, String name, Class<T> type) {
        return all(parent).stream().filter(c -> name.equals(c.getName())).map(type::cast).findFirst().orElseThrow();
    }
    static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name); checks++; System.out.println("PASS " + name);
    }
    static void open(ProfileState state, boolean preview) throws Exception {
        open(state, preview, new ProfileBUS(user.getId()));
    }
    static void open(ProfileState state, boolean preview, ProfileBUS bus) throws Exception {
        edt(() -> {
            if (dialog != null) dialog.dispose();
            dialog = preview ? new ProfileDialog(null, user, state) : new ProfileDialog(null, user, state, bus);
            dialog.setModalityType(Dialog.ModalityType.MODELESS); dialog.setVisible(true); return null;
        });
    }
    static void capture(String name) throws Exception {
        capture(dialog.getContentPane(), name);
    }
    static void capture(Container content, String name) throws Exception {
        edt(() -> {
            content.validate();
            BufferedImage image = new BufferedImage(content.getWidth(), content.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics(); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); content.printAll(g); g.dispose();
            ImageIO.write(image, "png", out.resolve(name + ".png").toFile()); return null;
        });
    }
    static void text(String name, String value) throws Exception { edt(() -> { named(name, JTextField.class).setText(value); return null; }); }
    static void click(String name) throws Exception { edt(() -> { named(name, AbstractButton.class).doClick(); return null; }); }
    static void await(ProfileState state) throws Exception {
        long until = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < until) {
            if (edt(() -> dialog.getProfilePanel().getProfileState() == state && !dialog.getProfilePanel().isBusy())) return;
            Thread.sleep(30);
        }
        throw new AssertionError("Timed out: " + state + "; actual=" + edt(() -> dialog.getProfilePanel().getProfileState()));
    }
    static MainFrame mainFrame() {
        return Arrays.stream(Window.getWindows()).filter(w -> w instanceof MainFrame && w.isShowing())
                .map(w -> (MainFrame)w).findFirst().orElseThrow();
    }
    static void singleWindow(String name) {
        check(Arrays.stream(Window.getWindows()).filter(Window::isShowing).count() == 1
                && Arrays.stream(Window.getWindows()).noneMatch(w -> w instanceof ProfileDialog && w.isShowing()), name);
    }
    static void verifyEmbedding() throws Exception {
        MainFrame main = edt(() -> {
            if (dialog != null) dialog.dispose();
            MainFrame frame = new MainFrame(user); frame.setVisible(true);
            named(frame, "openPROFILE", JButton.class).doClick(); return frame;
        });
        // A second EDT turn also observes any windows enqueued by SHOWING_CHANGED listeners.
        edt(() -> {
            singleWindow("profile screen displays inline without an extra window");
            check(named(main, "U04Content", ProfilePanel.class).isShowing(), "profile content belongs to MainFrame");
            check(main.isUndecorated() && main.getTitle().equals("ChatMe"), "application uses ChatMe window chrome");
            check(named(main, "chatMeTitleBar", JPanel.class).getHeight() == 44, "ChatMe title bar matches design height");
            check(!named(main, "moduleNavigation", JPanel.class).isShowing(), "U04 hides module navigation");
            check(all(main).stream().noneMatch(c -> c.isShowing() && (c instanceof JTabbedPane
                    || c instanceof JLabel label && label.getText() != null
                    && (label.getText().contains("ChatSystem") || label.getText().startsWith("Xin chào,")))), "U04 has no skeleton header or technical tabs");
            ProfilePanel profile = named(main, "U04Content", ProfilePanel.class);
            check(SwingUtilities.convertPoint(profile, 0, 0, main.getContentPane()).y == 44
                    && profile.getHeight() == main.getContentPane().getHeight() - 44, "U04 fills all space below title bar");
            for (int i = 0; i < 3; i++) { main.showScreen(MainFrame.Screen.CHAT); named(main, "openPROFILE", JButton.class).doClick(); }
            named(main, "editProfile", JButton.class).doClick();
            check(main.getRootPane().getDefaultButton() == named(main, "saveProfile", JButton.class), "inline form Enter uses its save button");
            main.showScreen(MainFrame.Screen.CHAT);
            check(main.getRootPane().getDefaultButton() == null, "chat screen cannot submit a hidden profile form");
            named(main, "openPROFILE", JButton.class).doClick();
            check(main.getRootPane().getDefaultButton() == named(main, "saveProfile", JButton.class), "return to profile restores Enter binding");
            named(main, "cancelEdit", JButton.class).doClick(); return null;
        });
        edt(() -> { singleWindow("repeated screen changes never launch U04 dialogs"); return null; });
        capture(main.getContentPane(), "U04-ChatMe-1024x720");
        edt(() -> { named(main, "windowMaximize", JButton.class).doClick(); return null; });
        edt(() -> { check((main.getExtendedState() & JFrame.MAXIMIZED_BOTH) != 0, "ChatMe maximize button works"); return null; });
        capture(main.getContentPane(), "U04-inline-MainFrame");
        edt(() -> { named(main, "returnToChat", JButton.class).doClick(); return null; });
        edt(() -> {
            MainFrame current = mainFrame();
            singleWindow("return to chat leaves one application window");
            check(!main.isDisplayable() && current.getCurrentScreen() == MainFrame.Screen.CHAT, "return to chat uses existing Navigator contract");
            check(named(current, "moduleNavigation", JPanel.class).isShowing(), "chat restores access to other modules");
            for (MainFrame.Screen screen : MainFrame.Screen.values()) {
                if (screen == MainFrame.Screen.PROFILE) continue;
                named(current, "open" + screen.name(), JButton.class).doClick();
                check(current.getCurrentScreen() == screen, "module navigation reaches " + screen);
            }
            named(current, "openPROFILE", JButton.class).doClick();
            check(named(current, "viewFullName", JTextField.class).getText().equals(user.getFullName()), "profile reopens with current user data");
            named(current, "logout", JButton.class).doClick();
            named(current, "cancelLogout", JButton.class).doClick();
            check(named(current, "U04Content", ProfilePanel.class).getProfileState() == ProfileState.VIEW, "inline logout cancellation keeps session");
            named(current, "logout", JButton.class).doClick(); named(current, "confirmLogout", JButton.class).doClick();
            check(Arrays.stream(Window.getWindows()).filter(Window::isShowing).count() == 1
                    && Arrays.stream(Window.getWindows()).anyMatch(w -> w instanceof LoginFrame && w.isShowing()), "confirmed logout leaves only U01 through Navigator");
            check(Arrays.stream(Window.getWindows()).noneMatch(w -> w instanceof MainFrame && w.isDisplayable()), "logout disposes authenticated MainFrame");
            for (Window window : Window.getWindows()) window.dispose();
            MainFrame closeCheck = new MainFrame(user); closeCheck.setVisible(true);
            named(closeCheck, "windowClose", JButton.class).doClick();
            check(!closeCheck.isDisplayable(), "ChatMe close button disposes application window");
            MockDatabase.getInstance().clear(); // Start the preview with a fresh V1 seed in this test JVM.
            return null;
        });
        UserApp.main(new String[]{"--profile-state=U04-01"});
        edt(() -> {
            check(Arrays.stream(Window.getWindows()).filter(Window::isShowing).count() == 1
                    && Arrays.stream(Window.getWindows()).anyMatch(w -> w instanceof ProfileDialog && w.isShowing())
                    && Arrays.stream(Window.getWindows()).noneMatch(w -> w instanceof MainFrame && w.isDisplayable()),
                    "U04 preview opens alone without creating MainFrame behind it"); return null;
        });
    }
    public static void main(String[] args) throws Exception {
        out = Paths.get(args[0]); Files.createDirectories(out); AppTheme.setup(); MockDataSeeder.seedIfEmpty();
        AccountBUS login = new AccountBUS(); user = login.login("nguyenvana", "Pass@123").orElseThrow();
        try {
            if (args.length > 1 && args[1].equals("--embedding-only")) {
                verifyEmbedding(); System.out.println("U04 EMBEDDING CHECKS PASSED: " + checks); return;
            }
            var original = new ProfileBUS(user.getId()).getProfile();
            for (ProfileState state : ProfileState.values()) {
                open(state, true); capture(state.code());
                edt(() -> {
                    check(dialog.getProfilePanel().getProfileState() == state, "preview " + state.code());
                    for (Component c : all(dialog.getContentPane())) {
                        if (c instanceof JLabel label && label.isShowing() && label.getText() != null && !label.getText().startsWith("<html>")) {
                            int needed = label.getFontMetrics(label.getFont()).stringWidth(label.getText());
                            if (label.getIcon() != null) needed += label.getIcon().getIconWidth() + label.getIconTextGap();
                            needed += label.getInsets().left + label.getInsets().right;
                            if (needed > label.getWidth() && label.getToolTipText() == null) throw new AssertionError("Clipped label: " + label.getText() + " needed=" + needed + " width=" + label.getWidth());
                        }
                    }
                    check(true, "labels fit " + state.code()); return null;
                });
            }
            check(original.equals(new ProfileBUS(user.getId()).getProfile()) && login.login("nguyenvana", "Pass@123").isPresent(), "previews never modify account");
            open(ProfileState.VIEW, false); click("editProfile"); text("fullName", "Unsaved Name"); click("cancelEdit");
            check(user.getFullName().equals(original.fullName()), "cancel discards profile draft");
            click("editProfile"); text("email", "bad@"); text("birthDate", "31/02/2005"); click("saveProfile"); await(ProfileState.INVALID_PROFILE);
            check(original.equals(new ProfileBUS(user.getId()).getProfile()), "invalid profile does not partially save");
            text("email", "updated@example.com"); text("birthDate", "12/03/2005"); text("fullName", "Nguyễn An"); text("address", "Thủ Đức"); click("saveProfile");
            edt(() -> { check(dialog.getProfilePanel().isBusy(), "profile saving visible"); check(!named("saveProfile", JButton.class).isEnabled(), "profile double save disabled"); return null; });
            await(ProfileState.PROFILE_SAVED); check(user.getFullName().equals("Nguyễn An") && user.getEmail().equals("updated@example.com"), "profile persists to shared mock user");
            click("navUsername"); text("newUsername", ""); text("usernamePassword", "Pass@123"); click("continueUsername"); await(ProfileState.INVALID_USERNAME); check(true, "blank username inline");
            text("newUsername", "TRANTHIB"); click("continueUsername"); await(ProfileState.DUPLICATE_USERNAME); check(true, "duplicate username inline");
            text("newUsername", "nguyenan_new"); text("usernamePassword", "wrong"); click("continueUsername"); await(ProfileState.WRONG_USERNAME_PASSWORD); check(true, "username password validation");
            text("usernamePassword", "Pass@123"); click("continueUsername"); await(ProfileState.CONFIRM_USERNAME);
            check(login.login("nguyenvana", "Pass@123").isPresent() && login.login("nguyenan_new", "Pass@123").isEmpty(), "username check waits for explicit confirmation");
            click("backToUsername"); await(ProfileState.USERNAME);
            edt(() -> { check(named("newUsername", JTextField.class).getText().equals("nguyenan_new"), "back to username preserves draft"); return null; });
            click("continueUsername"); await(ProfileState.CONFIRM_USERNAME); click("confirmUsername"); await(ProfileState.PROFILE_SAVED);
            check(login.login("nguyenvana", "Pass@123").isEmpty() && login.login("nguyenan_new", "Pass@123").orElseThrow().getId().equals(user.getId()), "username commit preserves ID and changes login");
            click("navPassword");
            for (String name : List.of("currentPassword", "newPassword", "confirmPassword")) {
                text(name, name.equals("currentPassword") ? "wrong" : "NewPass@123"); click("toggle_" + name);
                edt(() -> { check(named(name, JPasswordField.class).getEchoChar() == 0, name + " show"); return null; }); click("toggle_" + name);
            }
            click("savePassword"); await(ProfileState.WRONG_CURRENT_PASSWORD); check(true, "wrong current password inline");
            text("currentPassword", "Pass@123"); text("newPassword", "weak"); text("confirmPassword", "weak"); click("savePassword"); await(ProfileState.WEAK_NEW_PASSWORD); check(true, "weak password inline");
            text("newPassword", "NewPass@123"); text("confirmPassword", "Other@123"); click("savePassword"); await(ProfileState.PASSWORD_MISMATCH); check(true, "password mismatch inline");
            text("confirmPassword", "NewPass@123"); click("savePassword"); await(ProfileState.PASSWORD_SAVED);
            check(login.login("nguyenan_new", "Pass@123").isEmpty() && login.login("nguyenan_new", "NewPass@123").isPresent(), "password changes only on success");
            click("navPassword"); edt(() -> { check(named("newPassword", JPasswordField.class).getPassword().length == 0, "password fields cleared after leaving form"); return null; });
            click("cancelPassword"); click("logout"); await(ProfileState.CONFIRM_LOGOUT);
            Point behind = edt(() -> {
                dialog.setAlwaysOnTop(true); dialog.toFront(); JButton edit = named("editProfile", JButton.class);
                Point point = edit.getLocationOnScreen(); point.translate(edit.getWidth() / 2, edit.getHeight() / 2); return point;
            });
            Robot robot = new Robot(); robot.mouseMove(behind.x, behind.y);
            robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); robot.waitForIdle();
            edt(() -> { check(dialog.getProfilePanel().getProfileState() == ProfileState.CONFIRM_LOGOUT, "logout overlay blocks clicks on underlying controls");
                named("cancelLogout", JButton.class).requestFocusInWindow(); return null; });
            robot.keyPress(java.awt.event.KeyEvent.VK_TAB); robot.keyRelease(java.awt.event.KeyEvent.VK_TAB); robot.waitForIdle();
            edt(() -> { check(SwingUtilities.isDescendingFrom(KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner(), named("logoutOverlay", JPanel.class)), "logout keyboard focus stays within confirmation");
                dialog.setAlwaysOnTop(false); return null; });
            click("cancelLogout"); await(ProfileState.VIEW); check(true, "logout cancellation restores profile");
            click("logout"); click("closeLogout"); await(ProfileState.VIEW); check(true, "logout close button cancels without ending session");
            AtomicBoolean fail = new AtomicBoolean(true);
            AccountDAO flaky = new AccountDAO() {
                @Override public UpdateResult changeUsername(Long id, String username, String password, boolean commit) {
                    if (commit && fail.get()) throw new IllegalStateException("mock disconnected"); return super.changeUsername(id, username, password, commit);
                }
                @Override public UpdateResult changePassword(Long id, String current, String next) {
                    if (fail.get()) throw new IllegalStateException("mock disconnected"); return super.changePassword(id, current, next);
                }
            };
            open(ProfileState.USERNAME, false, new ProfileBUS(user.getId(), flaky)); text("newUsername", "retried_name"); text("usernamePassword", "NewPass@123");
            click("continueUsername"); await(ProfileState.CONFIRM_USERNAME); click("confirmUsername"); await(ProfileState.USERNAME_CONNECTION_ERROR);
            check(login.login("nguyenan_new", "NewPass@123").isPresent(), "username connection failure preserves account");
            edt(() -> { check(named("newUsername", JTextField.class).getText().equals("retried_name"), "username connection failure keeps draft"); return null; });
            fail.set(false); click("continueUsername"); await(ProfileState.CONFIRM_USERNAME); click("confirmUsername"); await(ProfileState.PROFILE_SAVED);
            check(login.login("retried_name", "NewPass@123").isPresent(), "username retry succeeds");
            fail.set(true); click("navPassword"); text("currentPassword", "NewPass@123"); text("newPassword", "Another@123"); text("confirmPassword", "Another@123");
            click("savePassword"); await(ProfileState.PASSWORD_CONNECTION_ERROR); check(login.login("retried_name", "NewPass@123").isPresent(), "password connection failure preserves password");
            fail.set(false); click("savePassword"); await(ProfileState.PASSWORD_SAVED); check(login.login("retried_name", "Another@123").isPresent(), "password retry succeeds");
            click("returnToProfile"); click("editProfile"); text("fullName", "Must Not Save"); click("saveProfile"); edt(() -> { dialog.dispose(); return null; }); Thread.sleep(850);
            check(!user.getFullName().equals("Must Not Save"), "closing cancels pending profile save");
            open(ProfileState.PASSWORD_CONNECTION_ERROR, true); edt(() -> { dialog.setSize(860, 480); dialog.validate(); return null; }); capture("U04-small-window");
            edt(() -> { check(all(dialog.getContentPane()).stream().filter(c -> c instanceof JScrollPane && c.isShowing()).map(c -> (JScrollPane)c).allMatch(s -> s.getVerticalScrollBar().isVisible()), "short profile content and sidebar scroll"); return null; });
            verifyEmbedding();
            System.out.println("U04 CHECKS PASSED: " + checks);
        } finally { edt(() -> { for (Window window : Window.getWindows()) window.dispose(); return null; }); }
    }
}
