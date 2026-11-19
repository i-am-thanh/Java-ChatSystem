package vn.chat.user.gui.friend;

import vn.chat.user.bus.FriendBUS.Person;
import javax.swing.*;
import java.awt.*;
import static vn.chat.user.gui.friend.FriendUi.*;

/** Nội dung xác nhận U08, dùng trong lớp phủ của trang Bạn bè. */
public final class ConfirmUnfriendBlockDialog extends Card {
    public ConfirmUnfriendBlockDialog(Person person, boolean block, boolean failed, Runnable back, Runnable confirm) {
        super(Color.WHITE, 30);
        setName("friendConfirmation");
        line = failed ? RED : LINE;
        setPreferredSize(new Dimension(560, failed ? 410 : 356));
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEmptyBorder(22, 24, 36, 24));
        JPanel content = column();
        JPanel header = new JPanel(new BorderLayout()); header.setOpaque(false);
        Card symbol = new Card(new Color(0xFEF3F2), 48); symbol.line = null;
        symbol.setPreferredSize(new Dimension(48, 48)); symbol.setLayout(new GridBagLayout());
        symbol.add(new JLabel(icon(block ? Kind.BLOCK : Kind.USER, 24, RED)));
        JPanel centered = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0)); centered.setOpaque(false);
        centered.add(symbol); header.add(centered);
        JButton close = button("", "closeFriendConfirmation", false, back);
        close.putClientProperty("friend.borderless", true); close.setIcon(icon(Kind.CLOSE, 16, MUTED));
        close.setPreferredSize(new Dimension(26, 28)); header.add(close, BorderLayout.EAST);
        row(content, header, 48); content.add(Box.createVerticalStrut(14));
        JLabel title = label(block ? "Chặn người dùng?" : "Hủy kết bạn?", 20, true, INK);
        title.setHorizontalAlignment(SwingConstants.CENTER); row(content, title, 34);
        content.add(Box.createVerticalStrut(7));
        Card personCard = new Card(new Color(0xFFFAF7), 14); personCard.setLayout(new BorderLayout(16, 0));
        personCard.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
        personCard.add(avatar(person.name(), 32, Math.floorMod(Long.hashCode(person.id()) - 101, 6)), BorderLayout.WEST);
        JPanel personText = column(); row(personText, label(person.name(), 13, true, INK), 22);
        row(personText, label("@" + person.username(), 11, false, MUTED), 18); personCard.add(personText);
        JPanel personHolder = new JPanel(new BorderLayout()); personHolder.setOpaque(false);
        personHolder.setBorder(BorderFactory.createEmptyBorder(0, 48, 0, 48)); personHolder.add(personCard);
        row(content, personHolder, 56); content.add(Box.createVerticalStrut(12));
        String[] hints = block ? new String[]{"Chặn sẽ đồng thời hủy kết bạn với người này.", "Người này không thể gửi lời mời kết bạn cho bạn."}
                : new String[]{"Hai bạn sẽ không còn trong danh sách bạn bè của nhau.", "Bạn có thể gửi lời mời kết bạn lại sau."};
        for (String hint : hints) { JLabel text = label(hint, 12, false, MUTED);
            text.setHorizontalAlignment(SwingConstants.CENTER); row(content, text, 22); }
        if (failed) { content.add(Box.createVerticalStrut(16));
            Card warning = new Card(new Color(0xFEF3F2), 12); warning.line = null;
            warning.setLayout(new BorderLayout(10, 0)); warning.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
            warning.add(new JLabel(icon(Kind.WARNING, 17, RED)), BorderLayout.WEST);
            warning.add(label("Chưa thể hoàn tất. Vui lòng thử lại.", 11, false, RED)); row(content, warning, 44); }
        add(content, BorderLayout.NORTH);
        JPanel actions = new JPanel(new GridLayout(1, 2, 44, 0)); actions.setOpaque(false);
        JButton cancel = button("Quay lại", "cancelFriendConfirmation", false, back); cancel.setForeground(INK);
        actions.add(cancel); actions.add(button(failed ? "Thử lại" : block ? "Chặn" : "Hủy kết bạn", "confirmFriendAction", true, confirm));
        actions.setPreferredSize(new Dimension(0, 44)); add(actions, BorderLayout.SOUTH);
    }
}
