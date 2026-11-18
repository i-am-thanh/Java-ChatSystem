import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.gui.account.*;
import vn.chat.user.navigation.MainFrame;
import javax.swing.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

public class U01Verification {
    static LoginFrame frame;
    static int checks;
    static Path out;
    static <T> T edt(Callable<T> call) throws Exception {
        FutureTask<T> task = new FutureTask<>(call);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }
    static List<Component> all(Component c) {
        List<Component> list = new ArrayList<>(); list.add(c);
        if (c instanceof Container parent) for (Component child : parent.getComponents()) list.addAll(all(child));
        return list;
    }
    static <T> T named(String name, Class<T> type) {
        return all(frame.getContentPane()).stream().filter(c -> name.equals(c.getName())).map(type::cast).findFirst().orElseThrow();
    }
    static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
        checks++; System.out.println("PASS " + name);
    }
    static void open(LoginState state) throws Exception {
        edt(() -> { if(frame != null) frame.dispose(); frame = new LoginFrame(state); frame.setVisible(true); return null; });
    }
    static void capture(String file) throws Exception {
        edt(() -> {
            frame.validate();
            Container content = frame.getContentPane();
            BufferedImage image = new BufferedImage(content.getWidth(), content.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics(); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); content.printAll(g); g.dispose();
            ImageIO.write(image, "png", out.resolve(file).toFile());
            return null;
        });
    }
    static void credentials(String user, String password) throws Exception {
        edt(() -> { named("username", JTextField.class).setText(user); named("password", JPasswordField.class).setText(password); return null; });
    }
    static void submit() throws Exception { edt(() -> { named("login", JButton.class).doClick(); return null; }); }
    static void await(LoginState state) throws Exception {
        long until=System.currentTimeMillis()+4000;
        while(System.currentTimeMillis()<until) {
            if(edt(() -> frame.getLoginState()) == state) return;
            Thread.sleep(30);
        }
        throw new AssertionError("Timed out waiting for " + state);
    }
    public static void main(String[] args) throws Exception {
        out=Paths.get(args[0]); Files.createDirectories(out);
        AppTheme.setup(); MockDataSeeder.seedIfEmpty();
        try {
            String[] files={"U01-01-dang-nhap.png","U01-02-thieu-thong-tin.png","U01-03-sai-thong-tin.png","U01-04-tai-khoan-bi-khoa.png","U01-05-dang-dang-nhap.png","U01-06-loi-ket-noi.png"};
            for(LoginState state:LoginState.values()) {
                open(state); capture(files[state.ordinal()]);
                edt(() -> {
                    check(frame.getLoginState()==state,"preview " + state.getScreenCode());
                    check(named("username",JTextField.class).getHeight()>=40,"input height " + state.getScreenCode());
                    for(Component c:all(frame.getContentPane())) {
                        if(c instanceof JLabel label && label.isShowing() && label.getText()!=null && !label.getText().startsWith("<html>")) {
                            int needed=label.getFontMetrics(label.getFont()).stringWidth(label.getText());
                            if(needed>label.getWidth()) throw new AssertionError("Clipped text: "+label.getText()+" needed="+needed+" width="+label.getWidth());
                        }
                    }
                    check(true,"labels fit " + state.getScreenCode());
                    return null;
                });
            }
            open(LoginState.DEFAULT);
            edt(() -> {
                check(named("username",JTextField.class).getText().isEmpty(),"default fields empty");
                check(frame.getRootPane().getDefaultButton()==named("login",JButton.class),"Enter activates login");
                return null;
            });
            submit(); await(LoginState.MISSING_INFORMATION); check(true,"empty submit validates");
            credentials("nguyenvana",""); submit(); await(LoginState.MISSING_INFORMATION); check(true,"password-only missing validates");
            credentials("nguyenvana","wrong"); submit();
            edt(() -> {
                check(frame.getLoginState()==LoginState.SIGNING_IN,"loading visible after submit");
                check(!named("login",JButton.class).isEnabled(),"duplicate submit disabled");
                check(!named("username",JTextField.class).isEnabled(),"fields disabled while loading");
                return null;
            });
            await(LoginState.INVALID_CREDENTIALS); check(true,"wrong credentials inline error");
            credentials("nguyenlocked","Pass@123"); submit(); await(LoginState.LOCKED_ACCOUNT);
            check(true,"locked credentials inline error");
            edt(() -> {
                JPasswordField pass=named("password",JPasswordField.class);
                char[] before=pass.getPassword();
                named("togglePassword",JButton.class).doClick();
                check(pass.getEchoChar()==0,"show password");
                named("togglePassword",JButton.class).doClick();
                check(pass.getEchoChar()!=0,"hide password");
                check(Arrays.equals(before,pass.getPassword()),"toggle preserves password");
                frame.setSize(860,480); frame.validate();
                return null;
            });
            capture("U01-small-window.png");
            edt(() -> {
                JScrollPane scroll=all(frame.getContentPane()).stream().filter(c->c instanceof JScrollPane).map(c->(JScrollPane)c).findFirst().orElseThrow();
                check(scroll.getVerticalScrollBar().isVisible(),"short window scrolls vertically");
                scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum());
                return null;
            });
            capture("U01-small-window-bottom.png");
            open(LoginState.DEFAULT);
            credentials("nguyenvana","Pass@123"); submit();
            long until=System.currentTimeMillis()+4000;
            while(System.currentTimeMillis()<until && !edt(()->Arrays.stream(Window.getWindows()).anyMatch(w->w instanceof MainFrame && w.isShowing()))) Thread.sleep(30);
            edt(() -> {
                check(Arrays.stream(Window.getWindows()).anyMatch(w->w instanceof MainFrame && w.isShowing()),"valid credentials navigate through Navigator");
                check(!frame.isDisplayable(),"login disposed after success");
                for(Window w:Window.getWindows()) w.dispose();
                return null;
            });
            open(LoginState.DEFAULT); credentials("nguyenvana","Pass@123"); submit();
            edt(()->{frame.dispose();return null;});
            Thread.sleep(850);
            edt(()->{check(Arrays.stream(Window.getWindows()).noneMatch(Window::isShowing),"close cancels pending login");return null;});
            System.out.println("U01 CHECKS PASSED: "+checks);
        } finally { edt(()->{for(Window w:Window.getWindows()) w.dispose();return null;}); }
    }
}
