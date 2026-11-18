import vn.chat.common.mock.*;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.bus.AccountBUS;
import vn.chat.user.gui.account.*;
import javax.swing.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

/** Chạy trên desktop thật: chụp 12 trạng thái và kiểm tra tương tác qua EDT. */
public class U02Verification {
    static RegisterDialog dialog;
    static int checks;
    static Path out;
    static <T> T edt(Callable<T> call) throws Exception {
        FutureTask<T> task = new FutureTask<>(call); SwingUtilities.invokeAndWait(task); return task.get();
    }
    static List<Component> all(Component c) {
        List<Component> result = new ArrayList<>(); result.add(c);
        if (c instanceof Container parent) for (Component child : parent.getComponents()) result.addAll(all(child));
        return result;
    }
    static <T> T named(String name, Class<T> type) {
        return all(dialog.getContentPane()).stream().filter(c -> name.equals(c.getName())).map(type::cast).findFirst().orElseThrow();
    }
    static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name); checks++; System.out.println("PASS " + name);
    }
    static void open(RegisterState state) throws Exception {
        edt(() -> { if (dialog != null) dialog.dispose(); dialog = new RegisterDialog(null, state);
            dialog.setModalityType(Dialog.ModalityType.MODELESS); dialog.setVisible(true); return null; });
    }
    static void capture(String name) throws Exception {
        edt(() -> {
            dialog.validate(); Container content = dialog.getContentPane();
            BufferedImage image = new BufferedImage(content.getWidth(), content.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics(); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); content.printAll(g); g.dispose();
            ImageIO.write(image, "png", out.resolve(name + ".png").toFile()); return null;
        });
    }
    static void text(String name, String value) throws Exception { edt(() -> { named(name, JTextField.class).setText(value); return null; }); }
    static void click(String name) throws Exception { edt(() -> { named(name, AbstractButton.class).doClick(); return null; }); }
    static void await(RegisterState state) throws Exception {
        long until = System.currentTimeMillis() + 4000;
        while (System.currentTimeMillis() < until) {
            if (edt(() -> dialog.getRegisterState()) == state) return; Thread.sleep(30);
        }
        throw new AssertionError("Timed out waiting for " + state);
    }
    static void valid(String username, String email) throws Exception {
        text("username", username); text("fullName", "Nguyễn Văn An"); text("email", email);
        text("password", "Pass@123"); text("confirmPassword", "Pass@123");
        edt(() -> { named("consent", JCheckBox.class).setSelected(true); return null; });
    }
    public static void main(String[] args) throws Exception {
        out = Paths.get(args[0]); Files.createDirectories(out); AppTheme.setup(); MockDataSeeder.seedIfEmpty();
        try {
            int count = MockDatabase.getInstance().getUsers().size();
            for (RegisterState state : RegisterState.values()) {
                open(state); capture(state.code());
                edt(() -> {
                    check(dialog.getRegisterState() == state, "preview " + state.code());
                    for (Component c : all(dialog.getContentPane())) {
                        if (c instanceof JLabel label && label.isShowing() && label.getText() != null && !label.getText().startsWith("<html>")) {
                            int needed = label.getFontMetrics(label.getFont()).stringWidth(label.getText());
                            if (label.getIcon() != null) needed += label.getIcon().getIconWidth() + label.getIconTextGap();
                            needed += label.getInsets().left + label.getInsets().right;
                            if (needed > label.getWidth()) throw new AssertionError("Clipped label: " + label.getText() + " needed=" + needed + " width=" + label.getWidth());
                        }
                    }
                    check(true, "labels fit " + state.code()); return null;
                });
            }
            check(count == MockDatabase.getInstance().getUsers().size(), "previews never create users");
            open(RegisterState.DEFAULT);
            edt(() -> {
                check(!named("consent", JCheckBox.class).isSelected(), "consent initially unchecked");
                check(named("username", JTextField.class).getText().isEmpty(), "default form empty");
                check(dialog.getRootPane().getDefaultButton() == named("register", JButton.class), "Enter submits registration"); return null;
            });
            click("register"); await(RegisterState.MISSING_INFORMATION); check(true, "empty form validates inline");
            valid("u02_ui_new", "u02_ui_new@example.com");
            text("birthDate", "31/02/2005"); text("email", "an.nguyen@"); click("register"); await(RegisterState.INVALID_EMAIL_OR_BIRTH_DATE);
            check(true, "invalid email and birth date inline"); text("birthDate", "12/03/2005"); text("email", "u02_ui_new@example.com");
            text("password", "weak"); text("confirmPassword", "weak"); click("register"); await(RegisterState.WEAK_PASSWORD); check(true, "weak password inline");
            text("password", "Pass@123"); text("confirmPassword", "Other@123"); click("register"); await(RegisterState.PASSWORD_MISMATCH); check(true, "confirmation mismatch inline");
            text("confirmPassword", "Pass@123");
            edt(() -> { named("consent", JCheckBox.class).setSelected(false); return null; });
            click("terms"); await(RegisterState.TERMS); click("navPrivacy"); await(RegisterState.PRIVACY); click("backToRegister");
            edt(() -> {
                check(!named("consent", JCheckBox.class).isSelected(), "reading documents never accepts consent");
                check("u02_ui_new".equals(named("username", JTextField.class).getText()), "documents preserve username");
                check("Pass@123".equals(new String(named("password", JPasswordField.class).getPassword())), "documents preserve password");
                check(dialog.getRegisterState() == RegisterState.PASSWORD_MISMATCH, "documents preserve form error state"); return null;
            });
            for (String name : List.of("togglePassword", "toggleConfirmation")) {
                String field = name.equals("togglePassword") ? "password" : "confirmPassword";
                click(name); edt(() -> { check(named(field, JPasswordField.class).getEchoChar() == 0, name + " shows"); return null; });
                click(name); edt(() -> { check(named(field, JPasswordField.class).getEchoChar() != 0, name + " hides"); return null; });
            }
            edt(() -> { named("consent", JCheckBox.class).setSelected(true); return null; });
            text("username", "NGUYENVANA"); click("register");
            edt(() -> {
                check(dialog.getRegisterState() == RegisterState.REGISTERING, "loading visible");
                check(!named("register", JButton.class).isEnabled() && !named("username", JTextField.class).isEnabled(), "busy prevents duplicate submissions"); return null;
            });
            await(RegisterState.DUPLICATE_USERNAME); check(true, "duplicate username from DAO inline");
            text("username", "u02_ui_new"); text("email", "nguyenvana@gmail.com"); click("register"); await(RegisterState.DUPLICATE_EMAIL); check(true, "duplicate email from DAO inline");
            text("email", "u02_ui_new@example.com"); click("register"); await(RegisterState.SUCCESS); capture("U02-success-interaction");
            check(new AccountBUS().login("u02_ui_new", "Pass@123").isPresent(), "registered account can authenticate");
            check(MockDatabase.getInstance().getUsers().size() == count + 1, "only one account inserted");
            click("loginNow"); edt(() -> { check(!dialog.isDisplayable(), "success returns to login"); return null; });
            open(RegisterState.CONNECTION_ERROR);
            edt(() -> {
                check("nguyenvana".equals(named("username", JTextField.class).getText()), "connection error retains input");
                check(named("register", JButton.class).isEnabled(), "connection error can retry");
                dialog.setSize(860, 480); dialog.validate(); return null;
            });
            capture("U02-small-window");
            edt(() -> {
                JScrollPane scroll = all(dialog.getContentPane()).stream().filter(c -> c instanceof JScrollPane && c.isShowing()).map(c -> (JScrollPane)c).findFirst().orElseThrow();
                check(scroll.getVerticalScrollBar().isVisible(), "short window scrolls"); scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum()); return null;
            });
            capture("U02-small-window-bottom");
            click("terms");
            edt(() -> {
                dialog.validate();
                check(all(dialog.getContentPane()).stream().filter(c -> c instanceof JScrollPane && c.isShowing())
                        .map(c -> (JScrollPane)c).allMatch(s -> s.getVerticalScrollBar().isVisible()), "short legal page and sidebar both scroll");
                check(dialog.getRootPane().getDefaultButton() == null, "Enter on document cannot submit registration"); return null;
            });
            capture("U02-legal-small-window");
            click("backToRegister");
            edt(() -> { check(named("consent", JCheckBox.class).isSelected(), "documents retain existing checked consent"); return null; });
            open(RegisterState.DEFAULT); valid("cancelled_user", "cancelled@example.com"); click("register"); edt(() -> { dialog.dispose(); return null; });
            Thread.sleep(850); check(new AccountBUS().login("cancelled_user", "Pass@123").isEmpty(), "closing cancels pending registration");
            System.out.println("U02 CHECKS PASSED: " + checks);
        } finally { edt(() -> { for (Window window : Window.getWindows()) window.dispose(); return null; }); }
    }
}
