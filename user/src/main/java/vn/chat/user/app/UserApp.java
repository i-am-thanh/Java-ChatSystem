package vn.chat.user.app;

import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.gui.account.LoginFrame;
import vn.chat.user.gui.account.LoginState;
import vn.chat.user.gui.account.RegisterDialog;
import vn.chat.user.gui.account.RegisterState;
import vn.chat.user.gui.account.ForgotPasswordDialog;
import vn.chat.user.gui.account.ForgotPasswordState;
import vn.chat.user.gui.account.ProfileDialog;
import vn.chat.user.gui.account.ProfileState;
import vn.chat.user.bus.AccountBUS;

import javax.swing.*;

public class UserApp {

    public static void main(String[] args) {
        // 1. Initialize Modern FlatLaf Look and Feel
        AppTheme.setup();

        // 2. Seed Mock Data for V1
        MockDataSeeder.seedIfEmpty();

        LoginState initialState = LoginState.fromArgs(args);
        RegisterState registerState = RegisterState.fromArgs(args);
        ForgotPasswordState forgotState = ForgotPasswordState.fromArgs(args);
        ProfileState profileState = ProfileState.fromArgs(args);

        // 3. Launch Login Frame on EDT
        SwingUtilities.invokeLater(() -> {
            if (profileState != null) {
                var user = new AccountBUS().login("nguyenvana", "Pass@123").orElseThrow();
                new ProfileDialog(null, user, profileState).setVisible(true);
                return;
            }
            LoginFrame loginFrame = new LoginFrame(initialState);
            loginFrame.setVisible(true);
            if (registerState != null) new RegisterDialog(loginFrame, registerState).setVisible(true);
            if (forgotState != null) new ForgotPasswordDialog(loginFrame, forgotState).setVisible(true);
        });
    }
}

