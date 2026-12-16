package vn.chat.user.gui.group;

import vn.chat.user.gui.chat.ChatStyles;
import javax.swing.*;
import java.awt.*;

/** Settings entry; no key details or I/O in the main navigation. */
public final class SecuritySettingsPanel extends JPanel {
    public SecuritySettingsPanel(){
        super(new BorderLayout());setName("settingsContent");setBackground(ChatStyles.WHITE);
        setBorder(BorderFactory.createEmptyBorder(32,32,32,32));
        JPanel top=ChatStyles.panel(new BorderLayout(0,24),ChatStyles.WHITE);
        top.add(ChatStyles.label("Cài đặt",24,true,ChatStyles.TEXT),BorderLayout.NORTH);
        JPanel card=new ChatStyles.RoundedPanel(new BorderLayout(16,12),ChatStyles.CANVAS,true,20);card.setBorder(BorderFactory.createEmptyBorder(20,20,20,20));
        JPanel text=ChatStyles.panel(new BorderLayout(0,8),ChatStyles.CANVAS);text.add(ChatStyles.label("Bảo mật",16,true,ChatStyles.TEXT),BorderLayout.NORTH);
        text.add(ChatStyles.text("Xem trạng thái bảo mật của thiết bị và các tùy chọn nâng cao.",ChatStyles.MUTED));card.add(text);
        JButton security=ChatStyles.button("Bảo mật",false);security.setName("settingsSecurity");security.addActionListener(e->E2eeKeysDialog.open(this));card.add(security,BorderLayout.EAST);
        top.add(card);add(top,BorderLayout.NORTH);
    }
}
