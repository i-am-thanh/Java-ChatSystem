package vn.chat.user.navigation;

import vn.chat.common.model.User;
import vn.chat.user.gui.account.LoginFrame;

import javax.swing.*;

public class Navigator {

    public static void navigateToLogin(JFrame current) {
        vn.chat.user.net.ClientRuntime.logout();
        if (current != null) {
            current.dispose();
        }
        new LoginFrame().setVisible(true);
    }

    public static void navigateToMain(JFrame current, User user) {
        if (current != null) {
            current.dispose();
        }
        new MainFrame(user).setVisible(true);
    }
}
