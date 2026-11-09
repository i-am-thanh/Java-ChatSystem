package vn.chat.admin.app;

import vn.chat.admin.navigation.AdminFrame;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.ui.AppTheme;

import javax.swing.*;

public class AdminApp {

    public static void main(String[] args) {
        // 1. Initialize Modern FlatLaf Look and Feel
        AppTheme.setup();

        // 2. Seed Realistic Mock Data for V1
        MockDataSeeder.seedIfEmpty();

        // 3. Launch Admin Management Frame on EDT
        SwingUtilities.invokeLater(() -> {
            AdminFrame adminFrame = new AdminFrame();
            adminFrame.setVisible(true);
        });
    }
}

