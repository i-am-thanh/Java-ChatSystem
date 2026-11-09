package vn.chat.user.app;

import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.gui.account.LoginFrame;

import javax.swing.*;

public class UserApp {

    public static void main(String[] args) {
        // 1. Initialize Modern FlatLaf Look and Feel
        AppTheme.setup();

        // 2. Seed Mock Data for V1
        MockDataSeeder.seedIfEmpty();

        // 3. Launch Login Frame on EDT
        SwingUtilities.invokeLater(() -> {
            LoginFrame loginFrame = new LoginFrame();
            loginFrame.setVisible(true);
        });
    }
}

