package vn.chat.user.gui.account;

import vn.chat.common.model.User;
import vn.chat.user.bus.ProfileBUS;
import vn.chat.user.navigation.Navigator;
import javax.swing.*;
import java.awt.*;

/** Khung riêng để duyệt/chụp U04; MainFrame sử dụng ProfilePanel trực tiếp. */
public class ProfileDialog extends AuthDialog {
    private ProfilePanel profile;
    private final JFrame ownerFrame;

    public ProfileDialog(JFrame parent, User user) { this(parent, user, ProfileState.VIEW, new ProfileBUS(user.getId()), false); }
    public ProfileDialog(JFrame parent, User user, ProfileState preview) { this(parent, user, preview, new ProfileBUS(user.getId()), true); }
    public ProfileDialog(JFrame parent, User user, ProfileState state, ProfileBUS bus) { this(parent, user, state, bus, false); }

    private ProfileDialog(JFrame parent, User user, ProfileState state, ProfileBUS bus, boolean preview) {
        super(parent, "U04"); ownerFrame = parent;
        profile = new ProfilePanel(user, bus, state, preview, this::dispose, this::logout);
        add(profile, BorderLayout.CENTER); profile.syncDefaultButton();
    }

    public ProfilePanel getProfilePanel() { return profile; }

    private void logout() {
        profile.close();
        Navigator.navigateToLogin(ownerFrame);
        dispose();
    }

    @Override public void dispose() {
        if (profile != null) profile.close();
        super.dispose();
    }
}
