package vn.chat.admin.app;

import vn.chat.admin.gui.login.AdminLoginFrame;
import vn.chat.admin.navigation.AdminFrame;
import vn.chat.admin.net.AdminRuntime;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.ui.AppTheme;

import javax.swing.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Điểm khởi chạy ứng dụng Quản trị.
 * Mặc định (V2): đọc config.properties (hoặc --config=đường_dẫn), đăng nhập Admin qua TLS và mọi màn hình
 * A01, A02, A04–A09 đọc/ghi PostgreSQL qua server. Cờ --mock mở giao diện với dữ liệu mẫu như V1.
 * A03 chưa có lệnh server (phần TV2, Mốc 2) nên tạm đọc dữ liệu mẫu ở cả hai chế độ.
 */
public class AdminApp {

    private static AdminFrame mainFrame;

    public static void main(String[] args) {
        AppTheme.setup();
        boolean mock = Arrays.stream(args).anyMatch(a -> a.equals("--mock") || (a.startsWith("--") && a.contains("-state=")));
        MockDataSeeder.seedIfEmpty();

        if (mock) {
            AdminRuntime.disable();
            SwingUtilities.invokeLater(() -> new AdminFrame().setVisible(true));
            return;
        }

        Path config = Path.of("config.properties");
        for (String arg : args) {
            if (arg.startsWith("--config=")) {
                config = Path.of(arg.substring("--config=".length()));
            }
        }
        try {
            AdminRuntime.enable(config);
        } catch (Exception error) {
            Path shown = config.toAbsolutePath();
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null,
                    "Không đọc được cấu hình kết nối server:\n" + shown
                            + "\n\nĐặt config.properties cạnh file JAR (xem config.example.properties)\n"
                            + "hoặc chạy với --mock để xem giao diện bằng dữ liệu mẫu.",
                    "Cấu hình", JOptionPane.ERROR_MESSAGE));
            return;
        }

        installErrorDialog();
        AdminRuntime.onConnectionLost(() -> SwingUtilities.invokeLater(() ->
                backToLogin("Mất kết nối tới server. Vui lòng đăng nhập lại.")));
        SwingUtilities.invokeLater(() -> showLogin(null));
    }

    private static void showLogin(String message) {
        AdminLoginFrame login = new AdminLoginFrame(admin -> openMain());
        login.showMessage(message);
        login.setVisible(true);
    }

    private static void openMain() {
        AdminFrame frame = new AdminFrame();
        mainFrame = frame;
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                // Nút "Đăng xuất" đóng khung chính: gửi LOGOUT rồi quay về màn đăng nhập.
                if (mainFrame == frame) {
                    mainFrame = null;
                    new Thread(AdminRuntime::logout, "admin-logout").start();
                    showLogin(null);
                }
            }
        });
        frame.setVisible(true);
    }

    private static void backToLogin(String message) {
        AdminFrame frame = mainFrame;
        if (frame == null) {
            return;
        }
        mainFrame = null;
        frame.dispose();
        showLogin(message);
    }

    /** Lỗi chưa được màn hình xử lý (ví dụ mất kết nối giữa chừng) hiện thành hộp thoại thay vì im lặng. */
    private static void installErrorDialog() {
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            String message = error.getMessage() != null ? error.getMessage() : error.getClass().getSimpleName();
            if (SwingUtilities.isEventDispatchThread()) {
                JOptionPane.showMessageDialog(mainFrame, message, "Lỗi", JOptionPane.ERROR_MESSAGE);
            } else {
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(mainFrame, message, "Lỗi",
                        JOptionPane.ERROR_MESSAGE));
            }
        });
    }
}
