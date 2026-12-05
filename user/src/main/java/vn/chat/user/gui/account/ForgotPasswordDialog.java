package vn.chat.user.gui.account;

import com.formdev.flatlaf.FlatClientProperties;
import vn.chat.common.ui.AppFont;
import vn.chat.user.bus.PasswordResetBUS;
import vn.chat.user.gui.account.AuthUi.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import static vn.chat.user.gui.account.AuthUi.*;

/** U03: xác nhận trước khi server cấp lại mật khẩu và gửi email; mạng chạy trong SwingWorker. */
public class ForgotPasswordDialog extends AuthDialog {
    private static final int WIDTH = 360;
    private final PasswordResetBUS resetBUS;
    private final JTextField email = new JTextField();
    private final JPanel emailShell = new JPanel(new BorderLayout(10, 0));
    private final PeachButton next = new PeachButton();
    private final PeachButton confirm = new PeachButton();
    private final PeachButton backAfterSuccess = new PeachButton();
    private final JButton back = linkButton("Quay lại đăng nhập");
    private final JLabel emailError = label("Email chưa đúng định dạng.", 11, false, AuthUi.ERROR);
    private final JLabel alertText = label("", 11, false, AuthUi.ERROR);
    private final JLabel confirmedEmail = label("", 14, true, INK);
    private final JLabel sentEmail = label("", 12, false, MUTED);
    private final RoundedPanel alert = new RoundedPanel(new Color(0xFEF4F3), 16);
    private final JPanel form = column();
    private final JPanel imageGap = new JPanel();
    private final JPanel alertGap = new JPanel();
    private final CardLayout cards = new CardLayout();
    private final JPanel pages = new JPanel(cards);
    private final Timer spinner = new Timer(40, e -> next.repaint());
    private final Timer delay = new Timer(650, e -> sendInBackground());
    private SwingWorker<?, Void> worker;
    private ForgotPasswordState state = ForgotPasswordState.DEFAULT;
    private String selectedEmail;
    private boolean checking;
    private boolean closed;

    public ForgotPasswordDialog(JFrame parent) { this(parent, ForgotPasswordState.DEFAULT); }

    public ForgotPasswordDialog(JFrame parent, ForgotPasswordState initialState) {
        this(parent, initialState, new PasswordResetBUS());
    }

    /** BUS có thể thay bằng mock gửi thất bại khi kiểm tra, không cần kết nối bên ngoài. */
    public ForgotPasswordDialog(JFrame parent, ForgotPasswordState initialState, PasswordResetBUS resetBUS) {
        super(parent, "U03");
        this.resetBUS = java.util.Objects.requireNonNull(resetBUS);
        buildForm();
        pages.setOpaque(false);
        pages.add(scroll(form, 54, 32), "form");
        pages.add(scroll(confirmationPage(), 54, 32), "confirm");
        pages.add(scroll(successPage(), 62, 32), "sent");
        add(columns(brandPanel(), pages, 0.40625), BorderLayout.CENTER);
        next.addActionListener(e -> continueOrRetry());
        confirm.addActionListener(e -> startSending());
        back.addActionListener(e -> dispose());
        backAfterSuccess.addActionListener(e -> dispose());
        delay.setRepeats(false);
        if (initialState != ForgotPasswordState.DEFAULT) {
            email.setText(switch (initialState) {
                case INVALID_EMAIL -> "an.nguyen@";
                case EMAIL_NOT_FOUND -> "chua.dang.ky@gmail.com";
                default -> "an.nguyen@gmail.com";
            });
            selectedEmail = email.getText();
        }
        showState(initialState);
        addWindowListener(new WindowAdapter() {
            @Override public void windowOpened(WindowEvent e) {
                if (state == ForgotPasswordState.DEFAULT) email.requestFocusInWindow();
            }
        });
    }

    public ForgotPasswordState getForgotPasswordState() { return state; }

    private void buildForm() {
        header(form, "Quên mật khẩu?", "Nhập email đã đăng ký để nhận mật khẩu mới.");
        imageGap.setOpaque(false); row(form, imageGap, WIDTH, 6);
        alert.setName("recoveryAlert"); alert.setLayout(new BorderLayout(10, 0));
        alertText.setName("recoveryAlertText");
        alert.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        alert.add(new JLabel(new LoginIcon(LoginIcon.Kind.WARNING, 18, AuthUi.ERROR)), BorderLayout.WEST);
        alert.add(alertText, BorderLayout.CENTER); row(form, alert, WIDTH, 44);
        alertGap.setOpaque(false); row(form, alertGap, WIDTH, 2);
        JLabel caption = label("Email đã đăng ký", 12, true, INK); caption.setLabelFor(email);
        row(form, caption, WIDTH, 18); gap(form, 6);
        email.setName("recoveryEmail"); email.setFont(AppFont.regular(13)); email.setForeground(INK);
        email.setDisabledTextColor(INK); email.setCaretColor(INK); email.setOpaque(false);
        email.setBorder(BorderFactory.createEmptyBorder());
        email.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "ban@email.com");
        email.putClientProperty(FlatClientProperties.STYLE, "placeholderForeground: #A18F84");
        email.getAccessibleContext().setAccessibleName("Email đã đăng ký");
        emailShell.setBackground(Color.WHITE); emailShell.setBorder(new FieldBorder(LINE));
        emailShell.add(new JLabel(new LoginIcon(LoginIcon.Kind.MAIL, 18, MUTED)), BorderLayout.WEST);
        emailShell.add(email); row(form, emailShell, WIDTH, 44);
        row(form, emailError, WIDTH, 14); gap(form, 12);
        row(form, label("ChatMe sẽ tạo mật khẩu ngẫu nhiên và gửi qua email.", 11, false, MUTED), WIDTH, 22);
        row(form, label("Mật khẩu cũ sẽ bị vô hiệu hóa khi cấp lại thành công.", 11, false, MUTED), WIDTH, 22);
        gap(form, 13); next.setName("continueRecovery"); row(form, next, WIDTH, 44); gap(form, 22);
        back.setName("backToLogin"); back.setIcon(new LoginIcon(LoginIcon.Kind.ARROW_LEFT, 16, LINK));
        back.setIconTextGap(7); row(form, centered(back), WIDTH, 28);
    }

    private JPanel confirmationPage() {
        JPanel content = column();
        header(content, "Cấp lại mật khẩu?", "Nhập email đã đăng ký để nhận mật khẩu mới."); gap(content, 18);
        RoundedPanel warning = new RoundedPanel(new Color(0xFCF0E7), 16);
        warning.setLayout(new BorderLayout(10, 0)); warning.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        warning.add(new JLabel(new LoginIcon(LoginIcon.Kind.WARNING, 18, LINK)), BorderLayout.WEST);
        JPanel lines = new JPanel(new GridLayout(2, 1)); lines.setOpaque(false);
        lines.add(label("Mật khẩu cũ sẽ không còn sử dụng được.", 11, false, LINK));
        lines.add(label("Mật khẩu ngẫu nhiên mới sẽ được gửi qua email.", 11, false, LINK));
        warning.add(lines); row(content, warning, WIDTH, 62); gap(content, 6);
        row(content, label("Email nhận mật khẩu", 12, false, MUTED), WIDTH, 20); gap(content, 6);
        confirmedEmail.setName("confirmedEmail"); row(content, confirmedEmail, WIDTH, 24); gap(content, 26);
        confirm.setName("confirmRecovery"); confirm.setText("Xác nhận và gửi email"); row(content, confirm, WIDTH, 44); gap(content, 12);
        JButton cancel = new JButton("Hủy"); cancel.setName("cancelRecovery"); cancel.setFont(AppFont.bold(13));
        cancel.setForeground(INK); cancel.setBackground(Color.WHITE); cancel.setBorder(new FieldBorder(LINE));
        cancel.addActionListener(e -> { selectedEmail = null; showState(ForgotPasswordState.DEFAULT); email.requestFocusInWindow(); });
        row(content, cancel, WIDTH, 44); return content;
    }

    private JPanel successPage() {
        JPanel content = column();
        header(content, "Kiểm tra email nhé", "Mật khẩu mới đã được gửi tới email của bạn."); gap(content, 20);
        RoundedPanel circle = new RoundedPanel(new Color(0xEFF8F2), 60); circle.setLayout(new GridBagLayout());
        circle.setPreferredSize(new Dimension(60, 60)); circle.add(new JLabel(new LoginIcon(LoginIcon.Kind.MAIL, 24, new Color(0x17804B))));
        row(content, centered(circle), WIDTH, 60); gap(content, 16);
        sentEmail.setName("sentEmail"); row(content, centered(sentEmail), WIDTH, 24);
        row(content, centered(label("Mật khẩu cũ đã được vô hiệu hóa.", 12, false, MUTED)), WIDTH, 24);
        row(content, centered(label("Nếu chưa thấy thư, hãy kiểm tra mục Spam.", 12, false, MUTED)), WIDTH, 24); gap(content, 44);
        backAfterSuccess.setName("loginAfterRecovery"); backAfterSuccess.setText("Quay lại đăng nhập");
        row(content, backAfterSuccess, WIDTH, 44); return content;
    }

    private void header(JPanel content, String title, String subtitle) {
        row(content, label(title, 26, true, INK), WIDTH, 36); gap(content, 2);
        row(content, label(subtitle, 12, false, MUTED), WIDTH, 18); gap(content, 14);
        row(content, centered(new ChibiPanel()), WIDTH, 124);
    }

    private void showState(ForgotPasswordState nextState) {
        state = nextState; checking = false;
        boolean failed = state == ForgotPasswordState.SEND_FAILED;
        boolean invalid = state == ForgotPasswordState.INVALID_EMAIL;
        String message = switch (state) {
            case INVALID_EMAIL -> "Vui lòng nhập một địa chỉ email hợp lệ.";
            case EMAIL_NOT_FOUND -> "Không tìm thấy tài khoản với email này.";
            case SEND_FAILED -> "<html>Chưa gửi được email khôi phục.<br>Vui lòng thử lại sau.</html>";
            default -> "";
        };
        alertText.setText(message); alert.setVisible(!message.isEmpty());
        alert.getAccessibleContext().setAccessibleName(message.replaceAll("<[^>]*>", " ").trim());
        resizeRow(alert, failed ? 62 : 44); resizeRow(imageGap, alert.isVisible() ? 18 : 6);
        resizeRow(alertGap, failed ? 4 : 2); alertGap.setVisible(alert.isVisible());
        emailError.setVisible(invalid); emailError.setText(email.getText().isBlank() ? "Vui lòng nhập email đã đăng ký." : "Email chưa đúng định dạng.");
        emailShell.setBorder(new FieldBorder(invalid ? AuthUi.ERROR : LINE));
        email.setToolTipText(invalid ? emailError.getText() : null);
        boolean busy = state == ForgotPasswordState.SENDING;
        email.setEnabled(!busy); next.setEnabled(!busy); back.setEnabled(!busy); confirm.setEnabled(!busy);
        next.setText(busy ? "Đang gửi email..." : failed ? "Thử gửi lại" : "Tiếp tục");
        next.setIcon(busy ? new LoginIcon(LoginIcon.Kind.LOADING, 20, INK) : null);
        if (busy) spinner.start(); else spinner.stop();
        String recipient = selectedEmail == null ? email.getText().trim() : selectedEmail;
        confirmedEmail.setText(recipient); sentEmail.setText(recipient);
        cards.show(pages, state == ForgotPasswordState.CONFIRM_RESET ? "confirm" : state == ForgotPasswordState.SENT ? "sent" : "form");
        getRootPane().setDefaultButton(state == ForgotPasswordState.CONFIRM_RESET ? confirm
                : state == ForgotPasswordState.SENT ? backAfterSuccess : next);
        pages.revalidate(); pages.repaint();
    }

    private void continueOrRetry() {
        if (closed || checking || state == ForgotPasswordState.SENDING || state == ForgotPasswordState.SENT) return;
        if (state == ForgotPasswordState.SEND_FAILED && selectedEmail != null && selectedEmail.equalsIgnoreCase(email.getText().trim())) {
            startSending(); return;
        }
        String input = email.getText();
        checking = true; email.setEnabled(false); next.setEnabled(false); back.setEnabled(false);
        worker = new SwingWorker<PasswordResetBUS.CheckResult, Void>() {
            @Override protected PasswordResetBUS.CheckResult doInBackground() { return resetBUS.checkEmail(input); }
            @Override protected void done() {
                if (closed || isCancelled()) return;
                try {
                    PasswordResetBUS.CheckResult result = get();
                    switch (result.status()) {
                        case INVALID_EMAIL -> showState(ForgotPasswordState.INVALID_EMAIL);
                        case EMAIL_NOT_FOUND -> showState(ForgotPasswordState.EMAIL_NOT_FOUND);
                        case READY -> { selectedEmail = result.email(); showState(ForgotPasswordState.CONFIRM_RESET); }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt(); showState(ForgotPasswordState.SEND_FAILED);
                } catch (ExecutionException e) { showFailure(e.getCause());
                } catch (CancellationException ignored) { /* Đã đóng cửa sổ. */ }
            }
        };
        worker.execute();
    }

    private void startSending() {
        if (closed || state == ForgotPasswordState.SENDING || selectedEmail == null) return;
        email.setText(selectedEmail); showState(ForgotPasswordState.SENDING); delay.restart();
    }

    private void sendInBackground() {
        if (closed) return;
        String recipient = selectedEmail;
        worker = new SwingWorker<PasswordResetBUS.ResetResult, Void>() {
            @Override protected PasswordResetBUS.ResetResult doInBackground() { return resetBUS.sendReset(recipient); }
            @Override protected void done() {
                if (closed || isCancelled()) return;
                try {
                    PasswordResetBUS.ResetResult result = get();
                    selectedEmail = result.email();
                    showState(switch (result.status()) {
                        case SENT -> ForgotPasswordState.SENT;
                        case INVALID_EMAIL -> ForgotPasswordState.INVALID_EMAIL;
                        case EMAIL_NOT_FOUND -> ForgotPasswordState.EMAIL_NOT_FOUND;
                        case SEND_FAILED -> ForgotPasswordState.SEND_FAILED;
                    });
                    if(result.status()==PasswordResetBUS.ResetStatus.SEND_FAILED&&result.message()!=null)
                        failureMessage(result.message());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt(); showState(ForgotPasswordState.SEND_FAILED);
                } catch (ExecutionException e) { showFailure(e.getCause());
                } catch (CancellationException ignored) { /* Đã đóng cửa sổ. */ }
            }
        };
        worker.execute();
    }

    private void showFailure(Throwable cause){
        showState(ForgotPasswordState.SEND_FAILED);
        if(cause instanceof vn.chat.user.net.ClientRuntime.RemoteFailure)failureMessage(cause.getMessage());
    }
    private void failureMessage(String message){
        String escaped=message.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
        alertText.setText("<html><body style='width:270px'>"+escaped+"</body></html>");
        alert.getAccessibleContext().setAccessibleName(message);
    }

    private static void gap(JPanel panel, int height) { panel.add(Box.createVerticalStrut(height)); }
    private static void resizeRow(JComponent component, int height) {
        Dimension size = new Dimension(WIDTH, height);
        component.setMinimumSize(size); component.setPreferredSize(size); component.setMaximumSize(size);
    }

    @Override public void dispose() {
        closed = true; delay.stop(); spinner.stop();
        if (worker != null) worker.cancel(true);
        super.dispose();
    }
}
