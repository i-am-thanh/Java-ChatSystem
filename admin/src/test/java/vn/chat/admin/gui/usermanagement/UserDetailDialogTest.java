package vn.chat.admin.gui.usermanagement;

import org.junit.jupiter.api.Test;
import vn.chat.admin.bus.AdminUserBUS;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.net.AdminRuntime;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.mock.MockDatabase;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

import static org.junit.jupiter.api.Assertions.*;

class UserDetailDialogTest {
    @Test void openingEachTabShowsMatchingContentImmediatelyAndKeepsSwitchingCorrectly() throws Exception {
        AdminRuntime.disable();
        MockDataSeeder.seedIfEmpty();
        edt(() -> {
            var user = MockDatabase.getInstance().getUsers().stream()
                    .filter(u -> u.getUsername().equals("nguyenvana")).findFirst().orElseThrow();
            for (int initial : new int[]{2, 1, 0}) {
                UserDetailDialog dialog = new UserDetailDialog(null, new AdminUserBUS(), user, initial, () -> {});
                try {
                    dialog.setModal(false);
                    dialog.setSize(780, 560);
                    dialog.setVisible(true);
                    JPanel cards = (JPanel) field(dialog, "tabContainer");
                    AdminUi.TabBar tabs = (AdminUi.TabBar) field(dialog, "tabBar");
                    assertEquals(initial, tabs.getSelectedIndex());
                    assertOnlyVisible(cards, initial);
                    for (int target : new int[]{initial, 0, 1, 2}) {
                        Component tab = tabs.getComponent(target);
                        tab.dispatchEvent(new MouseEvent(tab, MouseEvent.MOUSE_CLICKED,
                                System.currentTimeMillis(), 0, 5, 5, 1, false, MouseEvent.BUTTON1));
                        assertEquals(target, tabs.getSelectedIndex());
                        assertOnlyVisible(cards, target);
                    }
                } finally { dialog.dispose(); }
            }
            return null;
        });
    }

    private static void assertOnlyVisible(JPanel cards, int expected) {
        for (int index = 0; index < cards.getComponentCount(); index++)
            assertEquals(index == expected, cards.getComponent(index).isVisible(),
                    "Only the selected tab's content must be visible");
    }
    private static Object field(Object target, String name) throws Exception {
        var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }
    private static <T> T edt(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }
}
