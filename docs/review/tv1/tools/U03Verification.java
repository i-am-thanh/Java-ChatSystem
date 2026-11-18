import vn.chat.common.mock.*;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.bus.*;
import vn.chat.user.dao.*;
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
import java.util.concurrent.atomic.AtomicBoolean;

/** Kiểm tra U03 trên desktop thật, qua EDT, không gửi email ra ngoài. */
public class U03Verification {
    static ForgotPasswordDialog dialog;
    static int checks;
    static Path out;
    static final String EMAIL = "nguyenvana@gmail.com";
    static <T> T edt(Callable<T> call) throws Exception {
        FutureTask<T> task = new FutureTask<>(call); SwingUtilities.invokeAndWait(task); return task.get();
    }
    static List<Component> all(Component c) {
        List<Component> result = new ArrayList<>(); result.add(c);
        if (c instanceof Container parent) for (Component child : parent.getComponents()) result.addAll(all(child)); return result;
    }
    static <T> T named(String name, Class<T> type) {
        return all(dialog.getContentPane()).stream().filter(c -> name.equals(c.getName())).map(type::cast).findFirst().orElseThrow();
    }
    static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name); checks++; System.out.println("PASS " + name);
    }
    static void open(ForgotPasswordState state) throws Exception { open(state, new PasswordResetBUS()); }
    static void open(ForgotPasswordState state, PasswordResetBUS bus) throws Exception {
        edt(() -> { if (dialog != null) dialog.dispose(); dialog = new ForgotPasswordDialog(null, state, bus);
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
    static void email(String value) throws Exception { edt(() -> { named("recoveryEmail", JTextField.class).setText(value); return null; }); }
    static void click(String name) throws Exception { edt(() -> { named(name, AbstractButton.class).doClick(); return null; }); }
    static void await(ForgotPasswordState state) throws Exception {
        long until = System.currentTimeMillis() + 4000;
        while (System.currentTimeMillis() < until) {
            if (edt(() -> dialog.getForgotPasswordState() == state
                    && (state == ForgotPasswordState.SENDING || named("recoveryEmail", JTextField.class).isEnabled()))) return;
            Thread.sleep(30);
        }
        throw new AssertionError("Timed out waiting for " + state);
    }
    public static void main(String[] args) throws Exception {
        out = Paths.get(args[0]); Files.createDirectories(out); AppTheme.setup(); MockDataSeeder.seedIfEmpty(); PasswordMailDAO.clearMockDeliveries();
        AccountBUS login = new AccountBUS(); PasswordMailDAO mail = new PasswordMailDAO();
        try {
            for (ForgotPasswordState state : ForgotPasswordState.values()) {
                open(state); capture(state.code());
                edt(() -> {
                    check(dialog.getForgotPasswordState() == state, "preview " + state.code());
                    for (Component c : all(dialog.getContentPane())) {
                        if (c instanceof JLabel label && label.isShowing() && label.getText() != null && !label.getText().startsWith("<html>")) {
                            int needed = label.getFontMetrics(label.getFont()).stringWidth(label.getText());
                            if (label.getIcon() != null) needed += label.getIcon().getIconWidth() + label.getIconTextGap();
                            needed += label.getInsets().left + label.getInsets().right;
                            if (needed > label.getWidth()) throw new AssertionError("Clipped label: " + label.getText());
                        }
                    }
                    check(true, "labels fit " + state.code()); return null;
                });
            }
            check(login.login("nguyenvana", "Pass@123").isPresent() && mail.findLastDelivery(EMAIL).isEmpty(), "previews never reset or send");
            open(ForgotPasswordState.DEFAULT);
            edt(() -> {
                check(named("recoveryEmail", JTextField.class).getText().isEmpty(), "default email empty");
                check(dialog.getRootPane().getDefaultButton() == named("continueRecovery", JButton.class), "Enter continues"); return null;
            });
            click("continueRecovery"); await(ForgotPasswordState.INVALID_EMAIL); check(true, "blank email rejected");
            email("an.nguyen@"); click("continueRecovery"); await(ForgotPasswordState.INVALID_EMAIL); check(true, "invalid email rejected");
            email("missing@example.com"); click("continueRecovery"); await(ForgotPasswordState.EMAIL_NOT_FOUND); check(true, "unknown email inline");
            check(login.login("nguyenvana", "Pass@123").isPresent(), "invalid and unknown email preserve password");
            email(" NGUYENVANA@GMAIL.COM "); click("continueRecovery"); await(ForgotPasswordState.CONFIRM_RESET);
            check(login.login("nguyenvana", "Pass@123").isPresent() && mail.findLastDelivery(EMAIL).isEmpty(), "continue only checks email");
            edt(() -> {
                check(named("confirmedEmail", JLabel.class).getText().equals(EMAIL), "confirmation shows stored recipient");
                check(dialog.getRootPane().getDefaultButton() == named("confirmRecovery", JButton.class), "Enter confirms"); return null;
            });
            click("cancelRecovery"); await(ForgotPasswordState.DEFAULT);
            check(login.login("nguyenvana", "Pass@123").isPresent() && mail.findLastDelivery(EMAIL).isEmpty(), "cancel preserves password without delivery");
            edt(() -> { check(named("recoveryEmail", JTextField.class).getText().trim().equalsIgnoreCase(EMAIL), "cancel retains email"); return null; });
            click("continueRecovery"); await(ForgotPasswordState.CONFIRM_RESET); click("confirmRecovery");
            edt(() -> {
                check(dialog.getForgotPasswordState() == ForgotPasswordState.SENDING, "sending visible after confirmation");
                check(!named("continueRecovery", JButton.class).isEnabled() && !named("recoveryEmail", JTextField.class).isEnabled(), "busy disables duplicate submission and editing");
                check(!named("backToLogin", JButton.class).isEnabled(), "busy disables back link"); return null;
            });
            await(ForgotPasswordState.SENT);
            String password = mail.findLastDelivery(EMAIL).orElseThrow().password();
            check(login.login("nguyenvana", "Pass@123").isEmpty(), "old password invalidated after success");
            check(login.login("nguyenvana", password).isPresent() && AccountBUS.isStrongPassword(password), "new random password authenticates");
            edt(() -> { check(named("sentEmail", JLabel.class).getText().equals(EMAIL), "success shows recipient");
                check(all(dialog.getContentPane()).stream().noneMatch(c -> c instanceof JLabel label && label.getText() != null && label.getText().contains(password)), "password never displayed in UI"); return null; });
            click("loginAfterRecovery"); edt(() -> { check(!dialog.isDisplayable(), "success returns to login"); return null; });
            AtomicBoolean fail = new AtomicBoolean(true);
            PasswordMailDAO flaky = new PasswordMailDAO() {
                @Override public boolean send(String recipient, String generated) { return !fail.get() && super.send(recipient, generated); }
            };
            open(ForgotPasswordState.DEFAULT, new PasswordResetBUS(new AccountDAO(), flaky));
            email(EMAIL); click("continueRecovery"); await(ForgotPasswordState.CONFIRM_RESET); click("confirmRecovery"); await(ForgotPasswordState.SEND_FAILED);
            check(login.login("nguyenvana", password).isPresent(), "mail failure preserves working password");
            check(mail.findLastDelivery(EMAIL).orElseThrow().password().equals(password), "mail failure preserves previous delivery");
            edt(() -> { check(named("recoveryEmail", JTextField.class).getText().equals(EMAIL), "failure retains email");
                check(named("continueRecovery", JButton.class).isEnabled(), "failure allows retry"); return null; });
            fail.set(false); click("continueRecovery"); await(ForgotPasswordState.SENT);
            String retriedPassword = mail.findLastDelivery(EMAIL).orElseThrow().password();
            check(!retriedPassword.equals(password) && login.login("nguyenvana", retriedPassword).isPresent(), "retry delivers new working password");
            open(ForgotPasswordState.DEFAULT); email(EMAIL); click("continueRecovery"); await(ForgotPasswordState.CONFIRM_RESET);
            click("confirmRecovery"); edt(() -> { dialog.dispose(); return null; }); Thread.sleep(850);
            check(login.login("nguyenvana", retriedPassword).isPresent(), "closing during delay cancels reset");
            open(ForgotPasswordState.SEND_FAILED); edt(() -> { dialog.setSize(860, 480); dialog.validate(); return null; }); capture("U03-small-window");
            edt(() -> {
                JScrollPane scroll = all(dialog.getContentPane()).stream().filter(c -> c instanceof JScrollPane && c.isShowing()).map(c -> (JScrollPane)c).findFirst().orElseThrow();
                check(scroll.getVerticalScrollBar().isVisible(), "short window scrolls"); scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum()); return null;
            });
            capture("U03-small-window-bottom");
            click("backToLogin"); edt(() -> { check(!dialog.isDisplayable(), "back link closes recovery"); return null; });
            System.out.println("U03 CHECKS PASSED: " + checks);
        } finally { edt(() -> { for (Window window : Window.getWindows()) window.dispose(); return null; }); }
    }
}
