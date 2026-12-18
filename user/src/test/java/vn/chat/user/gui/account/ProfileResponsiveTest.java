package vn.chat.user.gui.account;

import org.junit.jupiter.api.Test;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.ui.ChatMeWindowIcon;
import vn.chat.user.navigation.MainFrame;
import vn.chat.user.net.ClientRuntime;

import javax.swing.*;
import javax.swing.text.JTextComponent;
import java.awt.*;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

import static org.junit.jupiter.api.Assertions.*;

class ProfileResponsiveTest {
    @Test void fieldsResizeWithoutLosingDraftAndBackKeepsTheSameWindow() throws Exception {
        ClientRuntime.disable();
        MockDataSeeder.seedIfEmpty();
        MainFrame[] frame = new MainFrame[1];
        try {
            edt(() -> {
                var user = MockDatabase.getInstance().getUsers().stream()
                        .filter(u -> u.getUsername().equals("nguyenvana")).findFirst().orElseThrow();
                frame[0] = new MainFrame(user);
                frame[0].setLocation(0, 0);
                frame[0].setVisible(true);
                Object chat = field(frame[0], "chatPanel");
                JTextComponent composer = (JTextComponent) field(chat, "composer");
                composer.setText("Bản nháp cần giữ khi quay lại");
                frame[0].showScreen(MainFrame.Screen.PROFILE);
                ProfilePanel profile = (ProfilePanel) field(frame[0], "profilePanel");

                frame[0].setSize(960, 640); frame[0].validate();
                assertEquals(272, find(profile, "profileSidebar").getWidth());
                int small = find(profile, "viewFullName").getWidth();
                frame[0].setSize(1440, 800); frame[0].validate();
                assertEquals(272, find(profile, "profileSidebar").getWidth());
                assertTrue(find(profile, "viewFullName").getWidth() > small + 150);

                ((JButton) find(profile, "editProfile")).doClick(); frame[0].validate();
                JTextComponent name = (JTextComponent) find(profile, "fullName");
                name.setText("Nháp chỉnh sửa chưa lưu");
                int wide = name.getWidth();
                frame[0].setSize(960, 640); frame[0].validate();
                assertTrue(name.getWidth() < wide - 150);
                assertEquals("Nháp chỉnh sửa chưa lưu", name.getText());
                ((JButton) find(profile, "cancelEdit")).doClick();

                ((JButton) find(profile, "navUsername")).doClick(); frame[0].validate();
                int narrowUsername = find(profile, "newUsername").getWidth();
                frame[0].setSize(1440, 800); frame[0].validate();
                assertTrue(find(profile, "newUsername").getWidth() > narrowUsername + 300);
                ((JButton) find(profile, "navPassword")).doClick(); frame[0].validate();
                int widePassword = find(profile, "newPassword").getWidth();
                frame[0].setSize(960, 640); frame[0].validate();
                assertTrue(find(profile, "newPassword").getWidth() < widePassword - 300);
                ((JButton) find(profile, "navProfile")).doClick(); frame[0].validate();

                Rectangle bounds = frame[0].getBounds();
                ((JButton) find(profile, "backToChat")).doClick(); frame[0].validate();
                assertTrue(frame[0].isDisplayable(), "back must not dispose and recreate MainFrame");
                assertEquals(MainFrame.Screen.CHAT, frame[0].getCurrentScreen());
                assertEquals(bounds, frame[0].getBounds());
                assertSame(chat, field(frame[0], "chatPanel"));
                assertEquals("Bản nháp cần giữ khi quay lại", composer.getText());
                assertEquals(ChatMeWindowIcon.images(), frame[0].getIconImages());
                LoginFrame login = new LoginFrame();
                try { assertEquals(frame[0].getIconImages(), login.getIconImages()); }
                finally { login.dispose(); }
                return null;
            });
        } finally {
            edt(() -> { if (frame[0] != null) frame[0].dispose(); return null; });
        }
    }

    private static Object field(Object target, String name) throws Exception {
        var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }
    private static Component find(Container root, String name) {
        for (Component child : root.getComponents()) {
            if (name.equals(child.getName())) return child;
            if (child instanceof Container container) {
                Component match = find(container, name);
                if (match != null) return match;
            }
        }
        return null;
    }
    private static <T> T edt(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }
}
