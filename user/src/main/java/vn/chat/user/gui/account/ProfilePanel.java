package vn.chat.user.gui.account;

import com.formdev.flatlaf.FlatClientProperties;
import vn.chat.common.enums.*;
import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.user.bus.ProfileBUS;
import vn.chat.user.bus.ProfileBUS.*;
import vn.chat.user.navigation.Navigator;
import vn.chat.user.gui.account.AuthUi.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.time.*;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import static vn.chat.user.gui.account.AuthUi.*;
import static vn.chat.user.gui.account.ProfileUi.*;

/** U04, TV1: hồ sơ, username, mật khẩu và xác nhận đăng xuất trên mock V1. */
public class ProfilePanel extends JPanel {
    private enum Operation { PROFILE, CHECK_USERNAME, USERNAME, PASSWORD }
    private final User sessionUser;
    private final ProfileBUS bus;
    private final Runnable backAction, logoutAction;
    private final Map<String, JTextField> inputs = new LinkedHashMap<>();
    private final Map<String, JPanel> shells = new LinkedHashMap<>();
    private final Map<String, JButton> eyes = new LinkedHashMap<>();
    private final JComboBox<String> gender = new JComboBox<>(new String[]{"Chưa cung cấp", "Nam", "Nữ", "Khác"});
    private final Timer delay = new Timer(650, e -> startWorker());
    private final Timer spinner = new Timer(40, e -> { if (this.activePrimary != null) this.activePrimary.repaint(); });
    private SwingWorker<Result, Void> worker;
    private SwingWorker<ProfileInfo,Void> refreshWorker;
    private Callable<Result> pendingTask;
    private Operation operation;
    private ProfileInfo info;
    private ProfileState state;
    private ProfileState logoutReturnState = ProfileState.VIEW;
    private Map<Field, String> errors = Map.of();
    private String bannerOverride;
    private String successText = "Đã lưu thông tin cá nhân.";
    private String pendingUsername;
    private char[] pendingPassword;
    private PeachButton activePrimary;
    private JButton defaultButton;
    private boolean busy, closed;

    /** U04 hiển thị trực tiếp trong tab Cá nhân của MainFrame. */
    public ProfilePanel(User user) {
        this(user, new ProfileBUS(user.getId()), ProfileState.VIEW, false, null, null);
    }

    ProfilePanel(User user, ProfileBUS bus, ProfileState initial, boolean preview, Runnable back, Runnable logout) {
        sessionUser = java.util.Objects.requireNonNull(user); this.bus = bus;
        backAction = back == null ? () -> {
            Window owner = SwingUtilities.getWindowAncestor(this);
            if (owner instanceof vn.chat.user.navigation.MainFrame frame)
                frame.showScreen(vn.chat.user.navigation.MainFrame.Screen.CHAT);
            else Navigator.navigateToMain((JFrame) owner, sessionUser);
        } : back;
        logoutAction = logout == null ? () -> Navigator.navigateToLogin((JFrame) SwingUtilities.getWindowAncestor(this)) : logout;
        info = preview ? previewInfo() : bus.getProfile();
        setName("U04Content"); setLayout(new BorderLayout()); setBackground(Color.WHITE);
        initInputs(); loadProfileDraft();
        delay.setRepeats(false);
        state = initial; busy = initial == ProfileState.SAVING_PROFILE;
        if (preview) loadPreview(initial);
        render();
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) return;
            if (isShowing()) {syncDefaultButton();if(!preview)refreshProfile();}
            else {
                JRootPane root = SwingUtilities.getRootPane(this);
                if (root != null && root.getDefaultButton() != null
                        && SwingUtilities.isDescendingFrom(root.getDefaultButton(), this)) root.setDefaultButton(null);
            }
        });
    }

    public ProfileState getProfileState() { return state; }
    public boolean isBusy() { return busy; }
    private void refreshProfile(){
        if(!vn.chat.user.net.ClientRuntime.enabled()||closed||busy||!isView()||refreshWorker!=null)return;
        refreshWorker=new SwingWorker<>(){
            @Override protected ProfileInfo doInBackground(){return bus.getProfile();}
            @Override protected void done(){try{ProfileInfo fresh=get();if(!closed&&!busy&&isView()){info=fresh;render();}}
                catch(Exception ignored){/* Mất kết nối được runtime báo; giữ snapshot đang hiển thị. */}
                finally{refreshWorker=null;}}
        };refreshWorker.execute();
    }

    private void initInputs() {
        input("fullName", "Nhập họ và tên", null, false);
        input("email", "ban@email.com", null, false);
        input("birthDate", "dd/mm/yyyy", LoginIcon.Kind.CALENDAR, false);
        input("address", "Nhập địa chỉ", null, false);
        input("newUsername", "Nhập username mới", LoginIcon.Kind.USER, false);
        input("usernamePassword", "Nhập mật khẩu để xác nhận", LoginIcon.Kind.LOCK, true);
        input("currentPassword", "Nhập mật khẩu hiện tại", LoginIcon.Kind.LOCK, true);
        input("newPassword", "Nhập mật khẩu mới", LoginIcon.Kind.LOCK, true);
        input("confirmPassword", "Nhập lại mật khẩu mới", LoginIcon.Kind.LOCK, true);
        gender.setName("profileGender"); gender.setFont(AppFont.regular(13)); gender.setForeground(INK);
        gender.getAccessibleContext().setAccessibleName("Giới tính"); gender.setBorder(BorderFactory.createEmptyBorder());
        gender.putClientProperty(FlatClientProperties.STYLE,
                "background: #FFFFFF; buttonBackground: #FFFFFF; buttonArrowColor: #826F65; buttonSeparatorWidth: 0");
    }

    private void input(String name, String placeholder, LoginIcon.Kind icon, boolean secret) {
        JTextField text = secret ? new JPasswordField() : new JTextField();
        JButton eye = secret ? new JButton() : null;
        if (eye != null) { eye.setName("toggle_" + name); eyes.put(name, eye); }
        inputs.put(name, text); shells.put(name, ProfileUi.input(text, name, placeholder, icon, eye, false));
    }

    private void loadProfileDraft() {
        set("fullName", info.fullName()); set("email", info.email()); set("address", info.address());
        set("birthDate", info.birthDate() == null ? "" : info.birthDate().format(DATE));
        gender.setSelectedIndex(info.gender() == null ? 0 : info.gender().ordinal() + 1);
    }

    private void render() {
        removeAll(); defaultButton = null; activePrimary = null;
        boolean logout = state == ProfileState.CONFIRM_LOGOUT;
        JPanel main = new JPanel(new BorderLayout());
        main.setName("profileLayout");
        JScrollPane side = sidebar();
        side.setName("profileSidebar");
        side.setPreferredSize(new Dimension(272, 0));
        main.add(side, BorderLayout.WEST);
        main.add(responsiveScroll(page().panel), BorderLayout.CENTER);
        if (logout) {
            JPanel layers = new JPanel(); layers.setLayout(new OverlayLayout(layers));
            JPanel shade = new JPanel(new GridBagLayout()) {
                @Override protected void paintComponent(Graphics g) {
                    g.setColor(new Color(0, 0, 0, 60)); g.fillRect(0, 0, getWidth(), getHeight());
                }
            };
            shade.setOpaque(false); shade.setName("logoutOverlay");
            MouseAdapter blockPointer = new MouseAdapter() { };
            shade.addMouseListener(blockPointer); shade.addMouseMotionListener(blockPointer);
            shade.addMouseWheelListener(java.awt.event.MouseWheelEvent::consume);
            shade.setFocusCycleRoot(true); shade.setFocusTraversalPolicy(new LayoutFocusTraversalPolicy());
            GridBagConstraints c = new GridBagConstraints(); c.insets = new Insets(0, 0, 34, 0);
            JPanel confirmation = logoutCard(); confirmation.setPreferredSize(new Dimension(448, 294));
            shade.add(confirmation, c); layers.add(shade); layers.add(main); add(layers);
        } else add(main);
        inputs.forEach((name, field) -> {
            field.setEnabled(!busy);
            shells.get(name).setBackground(busy ? READ_ONLY : Color.WHITE);
            String error = errors.get(fieldFor(name));
            shells.get(name).setBorder(new FieldBorder(error == null ? LINE : AuthUi.ERROR));
            field.setToolTipText(error); field.getAccessibleContext().setAccessibleDescription(error);
        });
        gender.setEnabled(!busy); eyes.values().forEach(button -> button.setEnabled(!busy));
        if (busy && activePrimary != null) {
            activePrimary.setText(operation == Operation.CHECK_USERNAME ? "Đang kiểm tra..." : "Đang lưu...");
            activePrimary.setIcon(new LoginIcon(LoginIcon.Kind.LOADING, 20, INK));
            activePrimary.setEnabled(false); spinner.start();
        } else spinner.stop();
        syncDefaultButton(); revalidate(); repaint();
    }

    private Page page() {
        return switch (state) {
            case EDIT, INVALID_PROFILE, SAVING_PROFILE -> editPage();
            case USERNAME, INVALID_USERNAME, DUPLICATE_USERNAME, WRONG_USERNAME_PASSWORD, USERNAME_CONNECTION_ERROR -> usernamePage();
            case CONFIRM_USERNAME -> usernameConfirmation();
            case PASSWORD, WRONG_CURRENT_PASSWORD, WEAK_NEW_PASSWORD, PASSWORD_MISMATCH, PASSWORD_CONNECTION_ERROR -> passwordPage();
            case PASSWORD_SAVED -> passwordSuccess();
            default -> viewPage();
        };
    }

    private Page header(String title, String subtitle, boolean identity) {
        Page page = new Page();
        JButton back = linkButton(state == ProfileState.CONFIRM_LOGOUT ? "Về trò chuyện" : "");
        back.setName("backToChat"); back.setIcon(new LoginIcon(LoginIcon.Kind.ARROW_LEFT, 16, LINK));
        back.getAccessibleContext().setAccessibleName("Quay lại"); back.setEnabled(!busy);
        back.addActionListener(e -> { if (isView()) backAction.run(); else cancel(); });
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)); top.setOpaque(false); top.add(back);
        page.add(top, 22); page.gap(8);
        JPanel heading = new JPanel(new BorderLayout()); heading.setOpaque(false);
        heading.add(label(title, 28, true, INK));
        if (isView() && state != ProfileState.CONFIRM_LOGOUT) {
            JButton logout = outline("Đăng xuất", "logout", this::requestLogout);
            logout.setHorizontalAlignment(SwingConstants.LEFT); logout.setIcon(new LoginIcon(LoginIcon.Kind.LOGOUT, 18, LINK));
            logout.setIconTextGap(9); logout.setPreferredSize(new Dimension(216, 46)); heading.add(logout, BorderLayout.EAST);
        }
        page.add(heading, 46); page.add(label(subtitle, 12, false, MUTED), 20);
        if (identity) { page.at(180); page.add(identity(info), 106); }
        return page;
    }

    private Page viewPage() {
        Page page = header("Hồ sơ cá nhân", "Thông tin và thiết lập tài khoản ChatMe của bạn.", true);
        JButton rename = linkButton("Đổi"); rename.setName("renameInline"); rename.setFont(AppFont.bold(11)); rename.addActionListener(e -> beginUsername());
        page.at(310); page.add(pair("Username", readOnly("viewUsername", info.username(), rename), null,
                "Họ và tên", readOnly("viewFullName", info.fullName(), null), null, false), 72);
        page.gap(12); page.add(pair("Email", readOnly("viewEmail", info.email(), null), null,
                "Ngày sinh", readOnly("viewBirthDate", info.birthDate() == null ? "Chưa cung cấp" : info.birthDate().format(DATE), null), null, false), 72);
        page.gap(12); page.add(pair("Giới tính", readOnly("viewGender", info.gender() == null ? "Chưa cung cấp" : info.gender().toString(), null), null,
                "Địa chỉ", readOnly("viewAddress", info.address() == null ? "Chưa cung cấp" : info.address(), null), null, false), 72);
        page.at(570); JPanel password = card(SOFT, 7, 20); password.setLayout(new BorderLayout(18, 0));
        password.add(new JLabel(new LoginIcon(LoginIcon.Kind.LOCK, 22, LINK)), BorderLayout.WEST);
        JPanel text = column(); stretchRow(text, label("Mật khẩu  ••••••••", 13, true, INK), 360, 24);
        stretchRow(text, label("Giữ an toàn cho tài khoản của bạn.", 11, false, MUTED), 360, 18); password.add(text);
        JButton change = outline("Đổi mật khẩu", "changePassword", this::beginPassword);
        change.setPreferredSize(new Dimension(170, 44)); password.add(change, BorderLayout.EAST); page.add(password, 60);
        JButton edit = primaryButton("Chỉnh sửa thông tin", "editProfile", this::beginEdit);
        if (state == ProfileState.PROFILE_SAVED) {
            page.at(641); JPanel saved = alert(new String[]{successText}, false, true); saved.setPreferredSize(new Dimension(400, 44));
            JPanel footer = new JPanel(new BorderLayout(32, 0)); footer.setOpaque(false); footer.add(saved);
            JPanel action = new JPanel(new GridBagLayout()); action.setOpaque(false);
            GridBagConstraints c = new GridBagConstraints(); c.anchor = GridBagConstraints.SOUTH; c.weighty = 1;
            edit.setPreferredSize(new Dimension(232, 44)); action.add(edit, c); footer.add(action, BorderLayout.EAST); page.add(footer, 52);
        } else { page.at(649); page.add(actions(outline("Quay lại trò chuyện", "returnToChat", backAction), edit), 44); }
        return page;
    }

    private Page editPage() {
        Page page = header("Chỉnh sửa hồ sơ", "Cập nhật thông tin để bạn bè nhận ra bạn dễ hơn.", false);
        boolean invalid = state == ProfileState.INVALID_PROFILE || bannerOverride != null;
        if (invalid) { page.at(186); page.add(alert(new String[]{bannerOverride == null ? "Một số thông tin chưa hợp lệ." : bannerOverride,
                errors.keySet().equals(java.util.Set.of(Field.EMAIL, Field.BIRTH_DATE))
                        ? "Vui lòng kiểm tra email và ngày sinh bên dưới." : "Vui lòng kiểm tra các thông tin bên dưới."}, false, false), 62); page.gap(8); }
        else page.at(214);
        JButton rename = linkButton("Đổi username"); rename.setName("editRename"); rename.setFont(AppFont.bold(11));
        rename.setEnabled(!busy); rename.addActionListener(e -> beginUsername());
        JPanel pair = pair("Username", readOnly("editUsername", info.username(), rename), "Đổi username trong mục riêng của tài khoản.",
                "Họ và tên *", shells.get("fullName"), errors.get(Field.FULL_NAME), true);
        // Gợi ý username dùng màu phụ, cùng vị trí với các dòng lỗi bên phải.
        for (Component c : ((JPanel) pair.getComponent(0)).getComponents()) if (c instanceof JLabel label && label.getText().startsWith("Đổi username")) label.setForeground(MUTED);
        page.add(pair, 90);
        page.add(pair("Email *", shells.get("email"), errors.get(Field.EMAIL), "Ngày sinh", shells.get("birthDate"), errors.get(Field.BIRTH_DATE), true), 90);
        JPanel genderShell = new JPanel(new BorderLayout()); genderShell.setBackground(busy ? READ_ONLY : Color.WHITE);
        genderShell.setBorder(new FieldBorder(LINE)); genderShell.add(gender);
        page.add(pair("Giới tính", genderShell, null, "Địa chỉ", shells.get("address"), errors.get(Field.ADDRESS), false), 72);
        page.gap(12); page.add(label(errors.containsKey(Field.ADDRESS) ? errors.get(Field.ADDRESS) : "Địa chỉ, ngày sinh và giới tính có thể bổ sung sau.",
                11, false, errors.containsKey(Field.ADDRESS) ? AuthUi.ERROR : MUTED), 20);
        page.at(588);
        if (busy) page.add(actions(label("Đang lưu thông tin, vui lòng chờ...", 11, false, MUTED), primaryButton("Đang lưu...", "saveProfile", this::saveProfile)), 44);
        else page.add(actions(outline("Hủy", "cancelEdit", this::cancel), primaryButton("Lưu thay đổi", "saveProfile", this::saveProfile)), 44);
        page.at(656); page.add(label("Mật khẩu được quản lý tại mục Đổi mật khẩu.", 11, false, MUTED), 20); return page;
    }

    private Page usernamePage() {
        Page page = header("Đổi username", "Chọn tên đăng nhập mới cho tài khoản của bạn.", true);
        boolean error = state != ProfileState.USERNAME || bannerOverride != null;
        if (error) {
            page.at(307);
            String message = bannerOverride != null ? bannerOverride : switch (state) {
                case INVALID_USERNAME -> "Vui lòng nhập username mới.";
                case DUPLICATE_USERNAME -> "Username này đã có người sử dụng.";
                case WRONG_USERNAME_PASSWORD -> "Mật khẩu xác nhận chưa đúng.";
                default -> "Chưa thể lưu thay đổi. Vui lòng thử lại.";
            };
            page.add(alert(new String[]{message}, false, false), 44); page.at(362);
        } else page.at(324);
        addField(page, "Username mới *", "newUsername");
        String hint = errors.get(Field.USERNAME);
        page.add(label(hint == null ? "Bắt buộc · Tối đa 50 ký tự · Không trùng tài khoản khác." : hint, 11, false, hint == null ? MUTED : AuthUi.ERROR), 20);
        page.at(error ? 470 : 432); addField(page, "Mật khẩu hiện tại *", "usernamePassword");
        if (errors.containsKey(Field.CURRENT_PASSWORD)) page.add(label(errors.get(Field.CURRENT_PASSWORD), 11, false, AuthUi.ERROR), 20);
        page.at(610); page.add(actions(outline("Hủy", "cancelUsername", this::cancel), primaryButton("Tiếp tục", "continueUsername", this::checkUsername)), 44);
        page.at(678); page.add(label("Username mới sẽ được dùng cho lần đăng nhập tiếp theo.", 11, false, MUTED), 20); return page;
    }

    private Page usernameConfirmation() {
        Page page = header("Xác nhận đổi username", "Kiểm tra tên mới trước khi lưu thay đổi.", false);
        page.at(218); JPanel comparison = card(SOFT, 20, 28); comparison.setLayout(new BorderLayout());
        JPanel oldName = column(); row(oldName, label("Username hiện tại", 12, false, MUTED), 268, 20);
        oldName.add(Box.createVerticalStrut(12)); row(oldName, label(info.username(), 22, true, INK), 268, 40);
        JPanel newName = column(); row(newName, label("Username mới", 12, false, MUTED), 252, 20);
        newName.add(Box.createVerticalStrut(12)); JLabel name = label(pendingUsername == null ? value("newUsername") : pendingUsername, 22, true, LINK);
        name.setToolTipText(name.getText()); row(newName, name, 252, 40);
        comparison.add(oldName, BorderLayout.WEST); comparison.add(newName, BorderLayout.EAST);
        comparison.add(new JLabel(new LoginIcon(LoginIcon.Kind.ARROW_RIGHT, 28, LINK), SwingConstants.CENTER)); page.add(comparison, 152);
        page.at(403); page.add(alert(new String[]{"Sau khi đổi, hãy đăng nhập bằng username mới.", "Mật khẩu và các cuộc trò chuyện được giữ nguyên."}, true, false), 62);
        page.at(487); JLabel explanation = label("Bạn đang đổi username cho tài khoản " + info.fullName() + ".", 12, false, MUTED);
        explanation.setToolTipText(explanation.getText()); page.add(explanation, 24);
        page.at(554); page.add(actions(outline("Quay lại chỉnh sửa", "backToUsername", this::backToUsername),
                primaryButton("Xác nhận thay đổi", "confirmUsername", this::commitUsername)), 44);
        page.at(642); page.add(label("Thay đổi chỉ được lưu sau khi bạn xác nhận.", 11, false, MUTED), 20); return page;
    }

    private Page passwordPage() {
        Page page = header("Đổi mật khẩu", "Bảo vệ tài khoản bằng một mật khẩu mạnh.", true);
        boolean error = state != ProfileState.PASSWORD || bannerOverride != null;
        if (error) {
            page.at(303); String message = bannerOverride != null ? bannerOverride : switch (state) {
                case WRONG_CURRENT_PASSWORD -> "Mật khẩu hiện tại chưa đúng.";
                case WEAK_NEW_PASSWORD -> "Mật khẩu mới chưa đủ mạnh.";
                case PASSWORD_MISMATCH -> "Mật khẩu xác nhận chưa khớp.";
                default -> "Chưa thể lưu thay đổi. Vui lòng thử lại.";
            };
            page.add(alert(new String[]{message}, false, false), 44);
        }
        page.at(error ? 352 : 312); addField(page, "Mật khẩu hiện tại *", "currentPassword");
        page.at(error ? 432 : 392); addField(page, "Mật khẩu mới *", "newPassword");
        page.at(error ? 512 : 472); addField(page, "Xác nhận mật khẩu mới *", "confirmPassword");
        page.at(error ? 590 : 550); Color hint = errors.containsKey(Field.NEW_PASSWORD) ? AuthUi.ERROR : MUTED;
        page.add(label("Tối thiểu 8 ký tự, có chữ hoa, chữ thường, chữ số", 11, false, hint), 20);
        page.add(label("và ít nhất một ký tự đặc biệt (ví dụ: ! @ #).", 11, false, hint), 20);
        page.at(649); page.add(actions(outline("Hủy", "cancelPassword", this::cancel), primaryButton("Lưu mật khẩu mới", "savePassword", this::savePassword)), 44); return page;
    }

    private Page passwordSuccess() {
        Page page = header("Đã đổi mật khẩu", "Mật khẩu mới của bạn đã được lưu thành công.", true);
        page.at(318); JPanel success = card(SOFT, 25, 20); success.setLayout(new BoxLayout(success, BoxLayout.Y_AXIS));
        RoundedPanel circle = new RoundedPanel(new Color(0xEFF8F2), 64); circle.setLayout(new GridBagLayout()); circle.setPreferredSize(new Dimension(64, 64));
        circle.add(new JLabel(new LoginIcon(LoginIcon.Kind.SHIELD, 26, GREEN)));
        row(success, centered(circle), 624, 64); success.add(Box.createVerticalStrut(16));
        row(success, centered(label("Mật khẩu đã được cập nhật", 20, true, INK)), 624, 32);
        success.add(Box.createVerticalStrut(14)); row(success, centered(label("Ở lần đăng nhập sau, hãy dùng mật khẩu mới.", 12, false, MUTED)), 624, 24);
        success.add(Box.createVerticalStrut(2)); row(success, centered(label("Bạn có thể tiếp tục sử dụng ChatMe.", 12, false, MUTED)), 624, 24);
        page.add(success, 252); page.at(649);
        page.add(actions(outline("Về trò chuyện", "returnToChat", backAction), primaryButton("Về hồ sơ cá nhân", "returnToProfile", this::cancel)), 44); return page;
    }

    private void addField(Page page, String title, String name) {
        JLabel caption = label(title, 12, true, INK); caption.setLabelFor(inputs.get(name));
        inputs.get(name).getAccessibleContext().setAccessibleName(title.replace(" *", ""));
        page.add(caption, 18); page.gap(10); page.add(shells.get(name), 44);
    }

    private JPanel readOnly(String name, String value, JButton trailing) {
        return ProfileUi.input(new JTextField(value == null ? "" : value), name, "", null, trailing, true);
    }

    private PeachButton primaryButton(String text, String name, Runnable action) {
        activePrimary = primary(text, name, action); defaultButton = activePrimary; return activePrimary;
    }

    private JScrollPane sidebar() {
        Sidebar side = new Sidebar(); side.setBorder(BorderFactory.createEmptyBorder(36, 20, 26, 20));
        RoundedPanel logo = new RoundedPanel(Color.WHITE, 30);
        logo.setName("profileBrand"); logo.setLayout(new BorderLayout(8, 0));
        logo.setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 8));
        JLabel brandName = label("ChatMe", 22, true, INK);
        brandName.setIcon(new LoginIcon(LoginIcon.Kind.CHAT, 22, LINK)); brandName.setIconTextGap(10);
        logo.add(brandName, BorderLayout.CENTER);
        logo.add(new JLabel(vn.chat.user.gui.friend.FriendUi.chibi()), BorderLayout.EAST);
        row(side, logo, 232, 70); gap(side, 44);
        sidebarLine(side, "Một chút về bạn,", 20, true, INK, 28); sidebarLine(side, "để gần nhau hơn.", 20, true, INK, 28); gap(side, 18);
        sidebarLine(side, "Quản lý thông tin cá nhân", 12, false, INK, 22); sidebarLine(side, "và giữ tài khoản luôn an toàn.", 12, false, INK, 22); gap(side, 20);
        sidebarLine(side, "TÀI KHOẢN CỦA BẠN", 10, true, LINK, 18); gap(side, 12);
        row(side, nav("Thông tin cá nhân", "navProfile", LoginIcon.Kind.USER, !isUsername() && !isPassword(), this::cancel), 232, 46); gap(side, 12);
        row(side, nav("Đổi username", "navUsername", LoginIcon.Kind.USER, isUsername(), this::beginUsername), 232, 46); gap(side, 12);
        row(side, nav("Đổi mật khẩu", "navPassword", LoginIcon.Kind.LOCK, isPassword(), this::beginPassword), 232, 46); gap(side, 24);
        RoundedPanel picture = new RoundedPanel(Color.WHITE, 28); picture.setLayout(new GridBagLayout()); picture.add(new ChibiPanel(208, 104)); row(side, picture, 232, 112);
        side.add(Box.createVerticalGlue());
        if (state == ProfileState.CONFIRM_LOGOUT) {
            JButton logout = outline("Đăng xuất", "sidebarLogout", this::requestLogout);
            logout.setHorizontalAlignment(SwingConstants.LEFT); logout.setIcon(new LoginIcon(LoginIcon.Kind.LOGOUT, 18, LINK)); row(side, logout, 232, 44);
        } else {
            JLabel footer = label("Tài khoản của bạn, theo cách bạn.", 10, false, INK);
            footer.setIcon(new LoginIcon(LoginIcon.Kind.SHIELD, 16, INK)); footer.setIconTextGap(8);
            footer.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0)); row(side, footer, 232, 24);
        }
        JScrollPane scroll = new JScrollPane(side, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setBackground(PEACH); scroll.getViewport().setBackground(PEACH);
        scroll.getVerticalScrollBar().putClientProperty(FlatClientProperties.STYLE,
                "track: #EDB48C; thumb: #E1A780");
        scroll.getVerticalScrollBar().setUnitIncrement(20); return scroll;
    }

    private JPanel nav(String title, String name, LoginIcon.Kind icon, boolean selected, Runnable action) {
        RoundedPanel background = new RoundedPanel(selected ? Color.WHITE : new Color(0xF5CAA8), 16); background.setLayout(new BorderLayout());
        JButton button = new JButton(title); button.setName(name); button.setFont(selected ? AppFont.bold(12) : AppFont.regular(12));
        button.setForeground(selected ? LINK : INK); button.setIcon(new LoginIcon(icon, 18, LINK)); button.setIconTextGap(10);
        button.setHorizontalAlignment(SwingConstants.LEFT); button.setContentAreaFilled(false); button.setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 8));
        button.setEnabled(!busy); button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); button.addActionListener(e -> action.run()); background.add(button); return background;
    }

    private static void sidebarLine(JPanel side, String text, int size, boolean bold, Color color, int height) {
        JLabel line = label(text, size, bold, color); line.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0)); row(side, line, 224, height);
    }

    private JPanel logoutCard() {
        RoundedPanel card = new RoundedPanel(Color.WHITE, 28); card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 16));
        JPanel header = new JPanel(new BorderLayout(16, 0)); header.setOpaque(false);
        RoundedPanel circle = new RoundedPanel(new Color(0xFCF0E7), 44); circle.setLayout(new GridBagLayout()); circle.setPreferredSize(new Dimension(44, 44));
        circle.add(new JLabel(new LoginIcon(LoginIcon.Kind.LOGOUT, 24, LINK))); header.add(circle, BorderLayout.WEST);
        header.add(label("Đăng xuất khỏi ChatMe?", 20, true, INK));
        JButton close = linkButton(""); close.setName("closeLogout"); close.setIcon(new LoginIcon(LoginIcon.Kind.CLOSE, 18, MUTED)); close.setToolTipText("Hủy đăng xuất");
        close.setPreferredSize(new Dimension(22, 22)); close.setBorder(BorderFactory.createEmptyBorder());
        close.addActionListener(e -> cancelLogout());
        JPanel closeHolder = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0)); closeHolder.setOpaque(false); closeHolder.add(close);
        header.add(closeHolder, BorderLayout.EAST); row(card, header, 408, 44); gap(card, 12);
        row(card, label("Bạn có chắc muốn đăng xuất?", 13, false, INK), 400, 20);
        row(card, label("Bạn sẽ cần đăng nhập lại để tiếp tục trò chuyện.", 12, false, MUTED), 400, 20); gap(card, 18);
        JPanel account = card(SOFT, 12, 14); account.setLayout(new BorderLayout(14, 0)); account.add(avatar(info.fullName(), 34), BorderLayout.WEST);
        JPanel text = column(); row(text, label(info.fullName(), 13, true, INK), 300, 20); row(text, label("@" + info.username(), 11, false, MUTED), 300, 20);
        account.add(text); row(card, account, 400, 64); gap(card, 22);
        JPanel actions = new JPanel(new BorderLayout(16, 0)); actions.setOpaque(false);
        JButton cancel = outline("Hủy", "cancelLogout", this::cancelLogout); cancel.setPreferredSize(new Dimension(184, 44));
        JButton confirm = primary("Đăng xuất", "confirmLogout", () -> { if (closed) return; clearSecrets(); logoutAction.run(); }); confirm.setPreferredSize(new Dimension(200, 44));
        actions.add(cancel, BorderLayout.WEST); actions.add(confirm, BorderLayout.EAST); row(card, actions, 400, 44);
        SwingUtilities.invokeLater(() -> { if (state == ProfileState.CONFIRM_LOGOUT && cancel.isShowing()) cancel.requestFocusInWindow(); });
        defaultButton = cancel; return card;
    }

    private void beginEdit() { if (busy) return; clearSecrets(); loadProfileDraft(); resetErrors(); state = ProfileState.EDIT; render(); }
    private void beginUsername() { if (busy) return; clearSecrets(); set("newUsername", ""); resetErrors(); state = ProfileState.USERNAME; render(); }
    private void beginPassword() { if (busy) return; clearSecrets(); resetErrors(); state = ProfileState.PASSWORD; render(); }
    private void cancel() {
        if (busy) return;
        if (state == ProfileState.CONFIRM_USERNAME) { backToUsername(); return; }
        clearSecrets(); resetErrors(); info = bus.getProfile(); state = ProfileState.VIEW; render();
    }
    private void backToUsername() { if (busy) return; wipePendingPassword(); resetErrors(); state = ProfileState.USERNAME; render(); }
    public void requestLogout() { if (busy) return; logoutReturnState = state; state = ProfileState.CONFIRM_LOGOUT; render(); }
    private void cancelLogout() { state = logoutReturnState == ProfileState.CONFIRM_LOGOUT ? ProfileState.VIEW : logoutReturnState; render(); }

    private void saveProfile() {
        if (busy || closed) return;
        ProfileInput input = new ProfileInput(value("fullName"), value("email"), value("address"), value("birthDate"),
                gender.getSelectedIndex() == 0 ? null : Gender.values()[gender.getSelectedIndex() - 1]);
        Result validation = bus.validateProfile(input);
        if (validation.status() != ProfileBUS.Status.SUCCESS) { errors = validation.errors(); bannerOverride = null; state = ProfileState.INVALID_PROFILE; render(); return; }
        execute(Operation.PROFILE, () -> bus.saveProfile(input));
    }
    private void checkUsername() {
        String username = value("newUsername"), password = secret("usernamePassword");
        execute(Operation.CHECK_USERNAME, () -> bus.checkUsername(username, password));
    }
    private void commitUsername() {
        if (pendingUsername == null || pendingPassword == null || busy) return;
        String username = pendingUsername, password = new String(pendingPassword); wipePendingPassword();
        execute(Operation.USERNAME, () -> bus.changeUsername(username, password));
    }
    private void savePassword() {
        String current = secret("currentPassword"), next = secret("newPassword"), confirmation = secret("confirmPassword");
        execute(Operation.PASSWORD, () -> bus.changePassword(current, next, confirmation));
    }
    private void execute(Operation op, Callable<Result> action) {
        if (busy || closed) return;
        operation = op; pendingTask = action; busy = true; resetErrors();
        if (op == Operation.PROFILE) state = ProfileState.SAVING_PROFILE;
        render(); delay.restart();
    }
    private void startWorker() {
        if (closed || pendingTask == null) return;
        Callable<Result> task = pendingTask; pendingTask = null;
        worker = new SwingWorker<>() {
            @Override protected Result doInBackground() throws Exception { return task.call(); }
            @Override protected void done() {
                if (closed || isCancelled()) return;
                busy = false;
                try { handleResult(get()); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); connectionError(null); }
                catch (ExecutionException e) { connectionError(null); }
                catch (CancellationException ignored) { /* Cửa sổ đã đóng. */ }
            }
        }; worker.execute();
    }
    private void handleResult(Result result) {
        if (result.status() == ProfileBUS.Status.SUCCESS) {
            info = result.profile(); resetErrors();
            switch (operation) {
                case CHECK_USERNAME -> {
                    pendingUsername = value("newUsername").trim(); pendingPassword = ((JPasswordField) inputs.get("usernamePassword")).getPassword(); state = ProfileState.CONFIRM_USERNAME;
                }
                case PROFILE -> { successText = "Đã lưu thông tin cá nhân."; state = ProfileState.PROFILE_SAVED; }
                case USERNAME -> { clearSecrets(); successText = "Đã đổi username."; state = ProfileState.PROFILE_SAVED; }
                case PASSWORD -> { clearSecrets(); state = ProfileState.PASSWORD_SAVED; }
            }
            render(); return;
        }
        errors = result.errors(); bannerOverride = null;
        if (result.status() == ProfileBUS.Status.ACCOUNT_UNAVAILABLE) { connectionError("Tài khoản hiện không khả dụng. Vui lòng đăng nhập lại."); return; }
        if (operation == Operation.PROFILE) state = ProfileState.INVALID_PROFILE;
        else if (operation == Operation.CHECK_USERNAME || operation == Operation.USERNAME) {
            state = result.status() == ProfileBUS.Status.DUPLICATE_USERNAME ? ProfileState.DUPLICATE_USERNAME
                    : errors.containsKey(Field.USERNAME) ? ProfileState.INVALID_USERNAME : ProfileState.WRONG_USERNAME_PASSWORD;
            if (state == ProfileState.INVALID_USERNAME) bannerOverride = result.status() == ProfileBUS.Status.UNCHANGED
                    ? errors.get(Field.USERNAME) : value("newUsername").isBlank() ? "Vui lòng nhập username mới." : errors.get(Field.USERNAME);
        } else state = errors.containsKey(Field.CURRENT_PASSWORD) ? ProfileState.WRONG_CURRENT_PASSWORD
                : errors.containsKey(Field.NEW_PASSWORD) ? ProfileState.WEAK_NEW_PASSWORD : ProfileState.PASSWORD_MISMATCH;
        render();
    }
    private void connectionError(String message) {
        busy = false; errors = Map.of(); bannerOverride = message;
        state = operation == Operation.PROFILE ? ProfileState.EDIT
                : operation == Operation.PASSWORD ? ProfileState.PASSWORD_CONNECTION_ERROR : ProfileState.USERNAME_CONNECTION_ERROR;
        if (operation == Operation.PROFILE && bannerOverride == null) bannerOverride = "Chưa thể lưu thay đổi. Vui lòng thử lại.";
        render();
    }

    void syncDefaultButton() {
        JRootPane root = SwingUtilities.getRootPane(this);
        if (root != null && isShowing()) root.setDefaultButton(defaultButton);
    }
    public void close() {
        closed = true; delay.stop(); spinner.stop(); pendingTask = null;
        if (worker != null) worker.cancel(true); clearSecrets();
        if(refreshWorker!=null)refreshWorker.cancel(true);
    }
    @Override public void removeNotify() { close(); super.removeNotify(); }
    private void clearSecrets() {
        inputs.values().stream().filter(JPasswordField.class::isInstance).map(JPasswordField.class::cast)
                .forEach(field -> { field.setText(""); field.setEchoChar('\u2022'); });
        eyes.values().forEach(button -> { button.setIcon(new LoginIcon(LoginIcon.Kind.EYE, 18, MUTED)); button.setToolTipText("Hiện mật khẩu"); });
        wipePendingPassword(); pendingUsername = null;
    }
    private void wipePendingPassword() { if (pendingPassword != null) Arrays.fill(pendingPassword, '\0'); pendingPassword = null; }
    private void resetErrors() { errors = Map.of(); bannerOverride = null; }
    private String value(String name) { return inputs.get(name).getText(); }
    private void set(String name, String text) { inputs.get(name).setText(text == null ? "" : text); }
    private String secret(String name) {
        char[] value = ((JPasswordField) inputs.get(name)).getPassword();
        try { return new String(value); } finally { Arrays.fill(value, '\0'); }
    }
    private static Field fieldFor(String name) {
        return switch (name) {
            case "fullName" -> Field.FULL_NAME; case "email" -> Field.EMAIL; case "address" -> Field.ADDRESS;
            case "birthDate" -> Field.BIRTH_DATE; case "newUsername" -> Field.USERNAME;
            case "newPassword" -> Field.NEW_PASSWORD; case "confirmPassword" -> Field.CONFIRM_PASSWORD;
            default -> Field.CURRENT_PASSWORD;
        };
    }
    private boolean isView() { return state == ProfileState.VIEW || state == ProfileState.PROFILE_SAVED || state == ProfileState.CONFIRM_LOGOUT; }
    private boolean isUsername() { return state.ordinal() >= ProfileState.USERNAME.ordinal() && state.ordinal() <= ProfileState.USERNAME_CONNECTION_ERROR.ordinal(); }
    private boolean isPassword() { return state.ordinal() >= ProfileState.PASSWORD.ordinal() && state.ordinal() <= ProfileState.PASSWORD_CONNECTION_ERROR.ordinal(); }
    private static void gap(JPanel panel, int height) { panel.add(Box.createVerticalStrut(height)); }

    private static ProfileInfo previewInfo() {
        return new ProfileInfo(1L, "nguyenvana", "Nguyễn Văn An", "an.nguyen@gmail.com", "TP. Hồ Chí Minh", LocalDate.of(2005, 3, 12),
                Gender.MALE, AccountStatus.ACTIVE, LocalDateTime.of(2026, 11, 9, 8, 0));
    }
    private void loadPreview(ProfileState initial) {
        if (initial == ProfileState.EDIT || initial == ProfileState.INVALID_PROFILE || initial == ProfileState.SAVING_PROFILE) set("address", "Thủ Đức, TP. Hồ Chí Minh");
        if (initial == ProfileState.PROFILE_SAVED) info = new ProfileInfo(info.id(), info.username(), info.fullName(), info.email(), "Thủ Đức, TP. Hồ Chí Minh", info.birthDate(), info.gender(), info.status(), info.createdAt());
        if (initial == ProfileState.INVALID_PROFILE) { set("email", "an.nguyen@"); set("birthDate", "31/02/2005"); errors = Map.of(Field.EMAIL, "Email chưa đúng định dạng.", Field.BIRTH_DATE, "Ngày sinh không hợp lệ."); }
        if (isUsername() && initial != ProfileState.USERNAME) {
            set("newUsername", initial == ProfileState.INVALID_USERNAME ? "" : initial == ProfileState.DUPLICATE_USERNAME ? "nguyenvanb" : "nguyenan"); set("usernamePassword", "Pass@123");
            if (initial == ProfileState.INVALID_USERNAME) errors = Map.of(Field.USERNAME, "Username mới không được để trống.");
            if (initial == ProfileState.DUPLICATE_USERNAME) errors = Map.of(Field.USERNAME, "Hãy chọn một username khác.");
            if (initial == ProfileState.WRONG_USERNAME_PASSWORD) errors = Map.of(Field.CURRENT_PASSWORD, "Vui lòng kiểm tra mật khẩu hiện tại.");
            if (initial == ProfileState.CONFIRM_USERNAME) { pendingUsername = "nguyenan"; pendingPassword = "Pass@123".toCharArray(); }
        }
        if (isPassword() && initial != ProfileState.PASSWORD && initial != ProfileState.PASSWORD_SAVED) {
            set("currentPassword", "Pass@123"); set("newPassword", initial == ProfileState.WEAK_NEW_PASSWORD ? "weak" : "NewPass@123");
            set("confirmPassword", initial == ProfileState.PASSWORD_MISMATCH ? "Other@123" : "NewPass@123");
            if (initial == ProfileState.WRONG_CURRENT_PASSWORD) errors = Map.of(Field.CURRENT_PASSWORD, "Mật khẩu hiện tại chưa đúng.");
            if (initial == ProfileState.WEAK_NEW_PASSWORD) errors = Map.of(Field.NEW_PASSWORD, "Mật khẩu mới chưa đủ mạnh.");
            if (initial == ProfileState.PASSWORD_MISMATCH) errors = Map.of(Field.CONFIRM_PASSWORD, "Mật khẩu xác nhận chưa khớp.");
        }
    }
    private static final class Sidebar extends JPanel implements Scrollable {
        Sidebar() { setLayout(new BoxLayout(this, BoxLayout.Y_AXIS)); setBackground(PEACH); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 20; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return Math.max(20, r.height - 40); }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return getParent() != null && getParent().getHeight() >= getPreferredSize().height; }
    }
}
