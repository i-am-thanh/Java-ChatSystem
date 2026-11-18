package vn.chat.user.gui.account;

import com.formdev.flatlaf.FlatClientProperties;
import vn.chat.common.enums.Gender;
import vn.chat.common.ui.AppFont;
import vn.chat.user.bus.AccountBUS;
import vn.chat.user.bus.AccountBUS.*;
import vn.chat.user.gui.account.AuthUi.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import static vn.chat.user.gui.account.AuthUi.*;

/** U02 Swing V1, TV1: đăng ký qua BUS/DAO mock; giữ form khi đọc tài liệu tài khoản. */
public class RegisterDialog extends AuthDialog {
    private static final int WIDTH = 528;
    private final AccountBUS accountBUS = new AccountBUS();
    private final Map<RegistrationField, JTextField> fields = new EnumMap<>(RegistrationField.class);
    private final Map<RegistrationField, JPanel> shells = new EnumMap<>(RegistrationField.class);
    private final Map<RegistrationField, JButton> eyes = new EnumMap<>(RegistrationField.class);
    private final JComboBox<String> gender = new JComboBox<>(new String[]{"Chọn giới tính", "Nam", "Nữ", "Khác"});
    private final JCheckBox consent = new JCheckBox();
    private final PeachButton submit = new PeachButton();
    private final JButton login = linkButton("Đăng nhập");
    private final JButton terms = linkButton("<html><u>Điều khoản sử dụng</u></html>");
    private final JButton privacy = linkButton("<html><u>Chính sách bảo mật</u></html>");
    private final JLabel hint1 = label("Ít nhất 8 ký tự · Có chữ hoa và chữ thường", 11, false, MUTED);
    private final JLabel hint2 = label("Có chữ số và ký tự đặc biệt (ví dụ: ! @ #)", 11, false, MUTED);
    private final JLabel consentError = label("Vui lòng tích đồng ý trước khi đăng ký.", 11, false, AuthUi.ERROR);
    private final RoundedPanel alert = new RoundedPanel(new Color(0xFEF4F3), 16);
    private final JLabel alertText = label("", 11, false, AuthUi.ERROR);
    private final JPanel illustration = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    private final JPanel form = column();
    private final JPanel body = new JPanel(new BorderLayout());
    private final CardLayout cards = new CardLayout();
    private final JPanel accountPages = new JPanel(cards);
    private final Timer spinner = new Timer(40, e -> submit.repaint());
    private final Timer delay = new Timer(650, e -> registerInBackground());
    private final AccountDocumentsPanel documents;
    private SwingWorker<RegistrationResult, Void> worker;
    private RegistrationInput pendingInput;
    private RegisterState state = RegisterState.DEFAULT;
    private RegisterState formState = RegisterState.DEFAULT;
    private boolean closed;

    public RegisterDialog(JFrame parent) { this(parent, RegisterState.DEFAULT); }

    /** Preview U02-xx chỉ hiển thị minh họa, không ghi vào MockDatabase. */
    public RegisterDialog(JFrame parent, RegisterState initialState) {
        super(parent, "U02");
        buildForm(); accountPages.setOpaque(false);
        accountPages.add(scroll(form, 18, 40), "form"); accountPages.add(successPage(), "success");
        documents = new AccountDocumentsPanel(this::navigate);
        add(body, BorderLayout.CENTER);
        delay.setRepeats(false);
        submit.addActionListener(e -> submitRegistration());
        login.addActionListener(e -> dispose());
        terms.addActionListener(e -> navigate(RegisterState.TERMS));
        privacy.addActionListener(e -> navigate(RegisterState.PRIVACY));
        if (initialState != RegisterState.DEFAULT && initialState != RegisterState.MISSING_INFORMATION
                && initialState != RegisterState.TERMS && initialState != RegisterState.PRIVACY) fillPreview();
        switch (initialState) {
            case INVALID_EMAIL_OR_BIRTH_DATE -> {
                fields.get(RegistrationField.EMAIL).setText("an.nguyen@");
                fields.get(RegistrationField.BIRTH_DATE).setText("31/02/2005");
            }
            case WEAK_PASSWORD -> {
                fields.get(RegistrationField.PASSWORD).setText("password");
                fields.get(RegistrationField.CONFIRM_PASSWORD).setText("password");
            }
            case PASSWORD_MISMATCH -> fields.get(RegistrationField.CONFIRM_PASSWORD).setText("Other@123");
            default -> { }
        }
        showFormState(initialState == RegisterState.TERMS || initialState == RegisterState.PRIVACY
                ? RegisterState.DEFAULT : initialState, previewErrors(initialState));
        navigate(initialState);
        addWindowListener(new WindowAdapter() {
            @Override public void windowOpened(WindowEvent e) {
                if (state == RegisterState.DEFAULT) fields.get(RegistrationField.USERNAME).requestFocusInWindow();
            }
        });
    }

    public RegisterState getRegisterState() { return state; }

    private void buildForm() {
        form.setName("registrationForm");
        row(form, label("Tạo tài khoản mới", 26, true, INK), WIDTH, 34); gap(form, 2);
        row(form, label("Thêm một người bạn, thêm một câu chuyện.", 12, false, MUTED), WIDTH, 18); gap(form, 2);
        illustration.setOpaque(false);
        illustration.setBorder(BorderFactory.createEmptyBorder(0, 140, 0, 0));
        row(form, illustration, WIDTH, 80); gap(form, 4);
        alert.setName("registrationAlert"); alert.setLayout(new BorderLayout(10, 0));
        alert.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        alert.add(new JLabel(new LoginIcon(LoginIcon.Kind.WARNING, 18, AuthUi.ERROR)), BorderLayout.WEST);
        alert.add(alertText, BorderLayout.CENTER); row(form, alert, WIDTH, 44);
        Component alertGap = Box.createVerticalStrut(2); alertGap.setName("alertGap"); form.add(alertGap);
        pair(field(RegistrationField.USERNAME, "Tên đăng nhập *", "Ví dụ: linhnguyen", null),
                field(RegistrationField.FULL_NAME, "Họ và tên *", "Nhập họ và tên", null)); gap(form, 6);
        pair(field(RegistrationField.EMAIL, "Email *", "ban@email.com", null),
                field(RegistrationField.ADDRESS, "Địa chỉ", "Nhập địa chỉ", null)); gap(form, 6);
        pair(field(RegistrationField.BIRTH_DATE, "Ngày sinh", "dd/mm/yyyy", LoginIcon.Kind.CALENDAR), genderField()); gap(form, 6);
        pair(field(RegistrationField.PASSWORD, "Mật khẩu *", "Tạo mật khẩu", LoginIcon.Kind.LOCK),
                field(RegistrationField.CONFIRM_PASSWORD, "Xác nhận mật khẩu *", "Nhập lại mật khẩu", LoginIcon.Kind.LOCK)); gap(form, 4);
        row(form, hint1, WIDTH, 20); row(form, hint2, WIDTH, 20); gap(form, 4);
        JPanel consentRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)); consentRow.setOpaque(false);
        consent.setName("consent");
        consent.getAccessibleContext().setAccessibleName("Tôi đồng ý với Điều khoản sử dụng và Chính sách bảo mật");
        consent.setOpaque(false); consent.setBorder(BorderFactory.createEmptyBorder());
        consent.setPreferredSize(new Dimension(20, 20)); styleConsent(false);
        consentRow.add(consent); consentRow.add(Box.createHorizontalStrut(8));
        consentRow.add(label("Tôi đồng ý với  ", 11, false, INK));
        terms.setName("terms"); privacy.setName("privacy");
        terms.setFont(AppFont.bold(11)); privacy.setFont(AppFont.bold(11));
        consentRow.add(terms); consentRow.add(label("  và  ", 11, false, INK));
        consentRow.add(privacy); consentRow.add(label(" .", 11, false, INK));
        row(form, consentRow, WIDTH, 28);
        consentError.setBorder(BorderFactory.createEmptyBorder(0, 28, 0, 0)); row(form, consentError, WIDTH, 20);
        gap(form, 16); submit.setName("register"); row(form, submit, WIDTH, 44); gap(form, 8);
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.CENTER, 14, 0)); footer.setOpaque(false);
        footer.add(label("Đã có tài khoản?", 12, false, MUTED)); login.setName("backToLogin"); footer.add(login);
        row(form, footer, WIDTH, 28);
    }

    private JPanel field(RegistrationField key, String title, String placeholder, LoginIcon.Kind icon) {
        boolean password = key == RegistrationField.PASSWORD || key == RegistrationField.CONFIRM_PASSWORD;
        JTextField text = password ? new JPasswordField() : new JTextField();
        text.setName(switch (key) {
            case USERNAME -> "username"; case FULL_NAME -> "fullName"; case EMAIL -> "email";
            case ADDRESS -> "address"; case BIRTH_DATE -> "birthDate";
            case PASSWORD -> "password"; case CONFIRM_PASSWORD -> "confirmPassword";
            default -> throw new IllegalArgumentException("Trường không có ô nhập");
        });
        text.setFont(AppFont.regular(13)); text.setForeground(INK); text.setDisabledTextColor(INK); text.setCaretColor(INK);
        text.setBorder(BorderFactory.createEmptyBorder()); text.setOpaque(false);
        text.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
        text.putClientProperty(FlatClientProperties.STYLE, "placeholderForeground: #A18F84");
        text.getAccessibleContext().setAccessibleName(title.replace(" *", ""));
        JPanel shell = new JPanel(new BorderLayout(10, 0)); shell.setBackground(Color.WHITE);
        shell.setBorder(new FieldBorder(LINE));
        if (icon != null) shell.add(new JLabel(new LoginIcon(icon, 18, MUTED)), BorderLayout.WEST);
        shell.add(text, BorderLayout.CENTER);
        if (password) {
            JPasswordField secret = (JPasswordField) text; secret.setEchoChar('\u2022');
            JButton eye = new JButton();
            eye.setName(key == RegistrationField.PASSWORD ? "togglePassword" : "toggleConfirmation");
            eye.setPreferredSize(new Dimension(24, 32)); eye.setBorder(BorderFactory.createEmptyBorder());
            eye.setContentAreaFilled(false); eye.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); updateEye(eye, false);
            eye.addActionListener(e -> {
                int caret = secret.getCaretPosition(); boolean visible = secret.getEchoChar() != 0;
                secret.setEchoChar(visible ? (char) 0 : '\u2022'); updateEye(eye, visible);
                secret.requestFocusInWindow(); secret.setCaretPosition(caret);
            });
            shell.add(eye, BorderLayout.EAST); eyes.put(key, eye);
        }
        fields.put(key, text); shells.put(key, shell);
        JPanel group = column(); JLabel caption = label(title, 12, true, INK); caption.setLabelFor(text);
        row(group, caption, 254, 18); gap(group, 6); row(group, shell, 254, 44); return group;
    }

    private JPanel genderField() {
        gender.setName("gender"); gender.setFont(AppFont.regular(13)); gender.setForeground(INK);
        gender.getAccessibleContext().setAccessibleName("Giới tính"); gender.setBorder(BorderFactory.createEmptyBorder());
        gender.putClientProperty(FlatClientProperties.STYLE,
                "background: #FFFFFF; buttonBackground: #FFFFFF; buttonArrowColor: #826F65; buttonSeparatorWidth: 0");
        gender.setForeground(new Color(0xA18F84));
        gender.addActionListener(e -> gender.setForeground(gender.getSelectedIndex() == 0 ? new Color(0xA18F84) : INK));
        gender.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                JLabel cell = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focus);
                if (!selected) cell.setForeground("Chọn giới tính".equals(value) ? new Color(0xA18F84) : INK);
                return cell;
            }
        });
        JPanel shell = new JPanel(new BorderLayout()); shell.setBackground(Color.WHITE);
        shell.setBorder(new FieldBorder(LINE)); shell.add(gender);
        JPanel group = column(); JLabel title = label("Giới tính", 12, true, INK); title.setLabelFor(gender);
        row(group, title, 254, 18); gap(group, 6); row(group, shell, 254, 44); return group;
    }

    private void pair(JPanel left, JPanel right) {
        JPanel pair = new JPanel(new GridLayout(1, 2, 20, 0)); pair.setOpaque(false);
        pair.add(left); pair.add(right); row(form, pair, WIDTH, 68);
    }

    private void styleConsent(boolean invalid) {
        consent.putClientProperty(FlatClientProperties.STYLE,
                "icon.borderColor: " + (invalid ? "#D91D12" : "#E9DCD4")
                + "; icon.selectedBackground: #EFB28B; icon.selectedBorderColor: #A64418; icon.checkmarkColor: #332821; icon.focusWidth: 0");
    }

    private void showFormState(RegisterState next, Map<RegistrationField, String> errors) {
        formState = next; state = next; boolean busy = next == RegisterState.REGISTERING;
        String message = switch (next) {
            case MISSING_INFORMATION -> "Vui lòng điền thông tin và tích đồng ý điều khoản.";
            case DUPLICATE_USERNAME -> "Tên đăng nhập này đã có người sử dụng.";
            case DUPLICATE_EMAIL -> "Hãy dùng email khác hoặc chọn đăng nhập.";
            case INVALID_EMAIL_OR_BIRTH_DATE -> "Vui lòng kiểm tra email và ngày sinh.";
            case WEAK_PASSWORD -> "Mật khẩu chưa đáp ứng các điều kiện bên dưới.";
            case PASSWORD_MISMATCH -> "Mật khẩu xác nhận chưa trùng với mật khẩu.";
            case CONNECTION_ERROR -> "Chưa thể tạo tài khoản. Dữ liệu đã nhập được giữ lại.";
            default -> "";
        };
        if (next == RegisterState.MISSING_INFORMATION) {
            String lengthError = errors.values().stream().filter(s -> s.contains("tối đa") || s.startsWith("Tối đa")).findFirst().orElse(null);
            if (lengthError != null) message = "Vui lòng kiểm tra thông tin: " + lengthError;
        }
        alertText.setText(message); alert.setVisible(!message.isEmpty()); alert.getAccessibleContext().setAccessibleName(message);
        for (Component c : form.getComponents()) if ("alertGap".equals(c.getName())) c.setVisible(alert.isVisible());
        illustration.removeAll();
        illustration.add(new ChibiPanel(alert.isVisible() ? 160 : 200, alert.isVisible() ? 64 : 80, true));
        Dimension imageSize = new Dimension(WIDTH, alert.isVisible() ? 64 : 80);
        illustration.setMinimumSize(new Dimension(0, imageSize.height)); illustration.setPreferredSize(imageSize); illustration.setMaximumSize(imageSize);
        fields.forEach((key, text) -> {
            text.setEnabled(!busy); text.setToolTipText(errors.get(key));
            text.getAccessibleContext().setAccessibleDescription(errors.get(key));
            shells.get(key).setBorder(new FieldBorder(errors.containsKey(key) ? AuthUi.ERROR : LINE));
        });
        eyes.values().forEach(eye -> eye.setEnabled(!busy)); gender.setEnabled(!busy); consent.setEnabled(!busy);
        terms.setEnabled(!busy); privacy.setEnabled(!busy); login.setEnabled(!busy);
        styleConsent(errors.containsKey(RegistrationField.CONSENT)); consentError.setVisible(errors.containsKey(RegistrationField.CONSENT));
        boolean weak = next == RegisterState.WEAK_PASSWORD;
        hint1.setForeground(weak ? AuthUi.ERROR : MUTED);
        hint2.setText(next == RegisterState.PASSWORD_MISMATCH ? "Mật khẩu xác nhận không khớp." : "Có chữ số và ký tự đặc biệt (ví dụ: ! @ #)");
        hint2.setForeground(weak || next == RegisterState.PASSWORD_MISMATCH ? AuthUi.ERROR : MUTED);
        submit.setText(busy ? "Đang tạo tài khoản..." : "Đăng ký"); submit.setEnabled(!busy);
        submit.setIcon(busy ? new LoginIcon(LoginIcon.Kind.LOADING, 20, INK) : null);
        if (busy) spinner.start(); else spinner.stop(); form.revalidate(); form.repaint();
    }

    private void navigate(RegisterState next) {
        body.removeAll();
        if (next == RegisterState.TERMS || next == RegisterState.PRIVACY) {
            state = next; documents.showDocument(next); body.add(documents); getRootPane().setDefaultButton(null);
        } else {
            state = next == RegisterState.SUCCESS ? next : formState;
            body.add(columns(brandPanel(), accountPages, 0.40625));
            cards.show(accountPages, next == RegisterState.SUCCESS ? "success" : "form");
            getRootPane().setDefaultButton(next == RegisterState.SUCCESS ? null : submit);
        }
        body.revalidate(); body.repaint();
    }

    private JComponent successPage() {
        JPanel success = column(); row(success, label("Tài khoản đã sẵn sàng!", 26, true, INK), 360, 36); gap(success, 2);
        row(success, label("Bạn đã đăng ký ChatMe thành công.", 12, false, MUTED), 360, 18); gap(success, 12);
        row(success, centered(new ChibiPanel()), 360, 124); gap(success, 20);
        RoundedPanel circle = new RoundedPanel(new Color(0xEFF8F2), 60);
        circle.setPreferredSize(new Dimension(60, 60)); circle.setLayout(new GridBagLayout());
        circle.add(new JLabel(new LoginIcon(LoginIcon.Kind.USER, 24, new Color(0x17804B))));
        row(success, centered(circle), 360, 60); gap(success, 16);
        row(success, centered(label("Đăng nhập để bắt đầu trò chuyện nhé.", 12, false, MUTED)), 360, 24); gap(success, 42);
        PeachButton back = new PeachButton(); back.setText("Đăng nhập ngay"); back.setName("loginNow");
        back.addActionListener(e -> dispose()); row(success, back, 360, 44); return scroll(success, 62, 32);
    }

    private RegistrationInput readInput() {
        char[] password = ((JPasswordField) fields.get(RegistrationField.PASSWORD)).getPassword();
        char[] confirmation = ((JPasswordField) fields.get(RegistrationField.CONFIRM_PASSWORD)).getPassword();
        try {
            return new RegistrationInput(value(RegistrationField.USERNAME), value(RegistrationField.FULL_NAME), value(RegistrationField.EMAIL),
                    value(RegistrationField.ADDRESS), value(RegistrationField.BIRTH_DATE),
                    gender.getSelectedIndex() == 0 ? null : Gender.values()[gender.getSelectedIndex() - 1],
                    new String(password), new String(confirmation), consent.isSelected());
        } finally { java.util.Arrays.fill(password, '\0'); java.util.Arrays.fill(confirmation, '\0'); }
    }
    private String value(RegistrationField key) { return fields.get(key).getText(); }

    private void submitRegistration() {
        if (closed || state == RegisterState.REGISTERING) return;
        pendingInput = readInput(); RegistrationResult validation = accountBUS.validateRegistration(pendingInput);
        if (!validation.errors().isEmpty()) { showValidation(validation.errors()); pendingInput = null; return; }
        showFormState(RegisterState.REGISTERING, Map.of()); delay.restart();
    }

    private void showValidation(Map<RegistrationField, String> errors) {
        RegisterState next;
        boolean missing = errors.values().stream().anyMatch("Không được để trống."::equals)
                || errors.containsKey(RegistrationField.CONSENT) || errors.containsKey(RegistrationField.ADDRESS)
                || errors.values().stream().anyMatch(s -> s.startsWith("Tối đa"));
        if (missing) next = RegisterState.MISSING_INFORMATION;
        else if (errors.containsKey(RegistrationField.EMAIL) || errors.containsKey(RegistrationField.BIRTH_DATE)) next = RegisterState.INVALID_EMAIL_OR_BIRTH_DATE;
        else if (errors.containsKey(RegistrationField.PASSWORD)) next = RegisterState.WEAK_PASSWORD;
        else next = RegisterState.PASSWORD_MISMATCH;
        showFormState(next, errors);
        for (RegistrationField key : RegistrationField.values()) if (errors.containsKey(key)) {
            if (key == RegistrationField.CONSENT) consent.requestFocusInWindow(); else fields.get(key).requestFocusInWindow(); break;
        }
    }

    private void registerInBackground() {
        if (closed || pendingInput == null) return;
        RegistrationInput input = pendingInput; pendingInput = null;
        worker = new SwingWorker<>() {
            @Override protected RegistrationResult doInBackground() { return accountBUS.register(input); }
            @Override protected void done() {
                if (closed || isCancelled()) return;
                try {
                    RegistrationResult result = get();
                    switch (result.status()) {
                        case SUCCESS -> {
                            spinner.stop(); fields.get(RegistrationField.PASSWORD).setText("");
                            fields.get(RegistrationField.CONFIRM_PASSWORD).setText(""); navigate(RegisterState.SUCCESS);
                        }
                        case DUPLICATE_USERNAME -> showFormState(RegisterState.DUPLICATE_USERNAME, result.errors());
                        case DUPLICATE_EMAIL -> showFormState(RegisterState.DUPLICATE_EMAIL, result.errors());
                        case INVALID_INPUT -> showValidation(result.errors());
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt(); showFormState(RegisterState.CONNECTION_ERROR, Map.of());
                } catch (ExecutionException e) { showFormState(RegisterState.CONNECTION_ERROR, Map.of());
                } catch (CancellationException ignored) { /* Cửa sổ đã đóng. */ }
            }
        };
        worker.execute();
    }

    private void fillPreview() {
        fields.get(RegistrationField.USERNAME).setText("nguyenvana"); fields.get(RegistrationField.FULL_NAME).setText("Nguyễn Văn An");
        fields.get(RegistrationField.EMAIL).setText("an.nguyen@gmail.com"); fields.get(RegistrationField.ADDRESS).setText("TP. Hồ Chí Minh");
        fields.get(RegistrationField.BIRTH_DATE).setText("12/03/2005"); fields.get(RegistrationField.PASSWORD).setText("Pass@123");
        fields.get(RegistrationField.CONFIRM_PASSWORD).setText("Pass@123"); gender.setSelectedIndex(1); consent.setSelected(true);
    }
    private static Map<RegistrationField, String> previewErrors(RegisterState state) {
        return switch (state) {
            case MISSING_INFORMATION -> Map.of(RegistrationField.USERNAME, "Không được để trống.", RegistrationField.FULL_NAME, "Không được để trống.",
                    RegistrationField.EMAIL, "Không được để trống.", RegistrationField.PASSWORD, "Không được để trống.",
                    RegistrationField.CONFIRM_PASSWORD, "Không được để trống.", RegistrationField.CONSENT, "Vui lòng tích đồng ý trước khi đăng ký.");
            case DUPLICATE_USERNAME -> Map.of(RegistrationField.USERNAME, "Tên đăng nhập đã tồn tại.");
            case DUPLICATE_EMAIL -> Map.of(RegistrationField.EMAIL, "Email đã tồn tại.");
            case INVALID_EMAIL_OR_BIRTH_DATE -> Map.of(RegistrationField.EMAIL, "Email không hợp lệ.", RegistrationField.BIRTH_DATE, "Ngày sinh không hợp lệ.");
            case WEAK_PASSWORD -> Map.of(RegistrationField.PASSWORD, "Mật khẩu chưa đủ mạnh.");
            case PASSWORD_MISMATCH -> Map.of(RegistrationField.CONFIRM_PASSWORD, "Mật khẩu xác nhận không khớp."); default -> Map.of();
        };
    }
    private static void gap(JPanel panel, int height) { panel.add(Box.createVerticalStrut(height)); }
    private static void updateEye(JButton eye, boolean visible) {
        eye.setIcon(new LoginIcon(visible ? LoginIcon.Kind.EYE_OFF : LoginIcon.Kind.EYE, 18, MUTED));
        eye.setToolTipText(visible ? "Ẩn mật khẩu" : "Hiện mật khẩu"); eye.getAccessibleContext().setAccessibleName(eye.getToolTipText());
    }

    @Override public void dispose() {
        closed = true; delay.stop(); spinner.stop(); pendingInput = null;
        if (worker != null) worker.cancel(true);
        fields.values().stream().filter(JPasswordField.class::isInstance).forEach(field -> field.setText("")); super.dispose();
    }
}
