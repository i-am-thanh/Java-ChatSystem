package vn.chat.user.gui.chat;

import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.user.gui.UserDesignAssets;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * Giao diện U10 theo SVG: chỉ quản lý trạng thái trình bày Swing.
 * Không gọi BUS/DAO, truy vấn/lọc tin, thay đổi dữ liệu hoặc cuộn tới kết quả.
 * Các câu hiển thị cố định bên dưới lấy từ frame, không phải dữ liệu mock/seed.
 */
public class MessageSearchDeletePanel {
    public enum Confirmation { DELETE_FOR_ME, RECALL, CLEAR_HISTORY }

    private static final Color FILTER = new Color(0xF4F1EF);
    private final JPanel resultCards = ChatStyles.panel(new CardLayout(), ChatStyles.WHITE);
    private final JLabel resultCount = ChatStyles.label("Tin nhắn (3)", 13, true, ChatStyles.TEXT);
    private JPopupMenu activePopover;

    /** Giữ chữ ký gọi hiện có; U10 không đọc model người dùng. */
    public MessageSearchDeletePanel(User user) {}

    /** Trang tìm kiếm nằm bên phải khung chat, rộng 320px như SVG. */
    public JPanel createPanel(Runnable onClose) {
        JPanel dock = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        dock.setPreferredSize(new Dimension(320, 0));
        dock.setMinimumSize(new Dimension(300, 0));
        dock.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, ChatStyles.LINE));

        JPanel heading = ChatStyles.panel(new BorderLayout(8, 0), ChatStyles.WHITE);
        heading.setPreferredSize(new Dimension(320, 86));
        heading.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, ChatStyles.LINE),
                BorderFactory.createEmptyBorder(0, 16, 0, 16)));
        heading.add(ChatStyles.label("Tìm kiếm trong trò chuyện", 16, true, ChatStyles.TEXT), BorderLayout.CENTER);
        JButton close = ChatStyles.iconButton("close", 18, 24, "Đóng tìm kiếm", ChatStyles.WHITE);
        close.addActionListener(event -> { closePopover(); onClose.run(); });
        heading.add(close, BorderLayout.EAST);
        dock.add(heading, BorderLayout.NORTH);

        JPanel body = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        body.setBorder(BorderFactory.createEmptyBorder(18, 16, 20, 16));
        JPanel controls = vertical();
        JTextField keyword = new JTextField("giao diện");
        keyword.setFont(AppFont.regular(12));
        keyword.setBorder(BorderFactory.createEmptyBorder());
        keyword.setOpaque(false);
        keyword.putClientProperty("JTextField.placeholderText", "Tìm tin nhắn");
        ChatStyles.RoundedPanel query = new ChatStyles.RoundedPanel(new BorderLayout(10, 0), ChatStyles.WHITE, true);
        query.setBorder(BorderFactory.createCompoundBorder(outline(ChatStyles.ACCENT),
                BorderFactory.createEmptyBorder(0, 12, 0, 12)));
        query.add(new JLabel(UserDesignAssets.icon("search")), BorderLayout.WEST);
        query.add(keyword, BorderLayout.CENTER);
        JButton clear = ChatStyles.link("Xóa");
        clear.setFont(AppFont.bold(11));
        clear.addActionListener(event -> keyword.setText("")); // Chỉ xóa nội dung ô nhập, không tìm lại.
        query.add(clear, BorderLayout.EAST);
        controls.add(fixed(query, 38));
        controls.add(Box.createVerticalStrut(10));

        JPanel filters = ChatStyles.panel(new BorderLayout(6, 0), ChatStyles.WHITE);
        JLabel filterLabel = ChatStyles.label("Lọc theo:", 10, false, ChatStyles.MUTED);
        filterLabel.setPreferredSize(new Dimension(50, 30)); filters.add(filterLabel, BorderLayout.WEST);
        JPanel buttons = ChatStyles.panel(new BorderLayout(6, 0), ChatStyles.WHITE);
        JButton sender = filterButton("Người gửi", "u10-person");
        JButton date = filterButton("Ngày gửi", "u10-calendar");
        sender.addActionListener(event -> showSender(filters, sender));
        date.addActionListener(event -> showDates(filters, date));
        sender.setPreferredSize(new Dimension(105, 30));
        buttons.add(sender, BorderLayout.WEST); buttons.add(date, BorderLayout.CENTER);
        filters.add(buttons, BorderLayout.CENTER);
        controls.add(fixed(filters, 30));
        controls.add(Box.createVerticalStrut(8));

        JButton scope = ChatStyles.link("Hội thoại này");
        scope.setForeground(ChatStyles.MUTED); scope.setFont(AppFont.regular(11));
        scope.setIcon(UserDesignAssets.icon("u10-chevron"));
        scope.setHorizontalTextPosition(SwingConstants.LEFT);
        scope.setIconTextGap(10);
        scope.addActionListener(event -> {
            JPopupMenu menu = ChatStyles.groupPopup();
            menu.putClientProperty("chat.menuWidth", 210);
            for (String label : new String[]{"Hội thoại này", "Mọi cuộc trò chuyện"}) {
                ChatStyles.groupMenuItem(menu, label, null, false, () -> scope.setText(label));
            }
            ChatStyles.showGroupPopup(menu, scope);
        });
        JPanel scopeRow = ChatStyles.panel(new FlowLayout(FlowLayout.LEFT, 0, 0), ChatStyles.WHITE);
        scopeRow.add(scope); controls.add(fixed(scopeRow, 22));
        controls.add(Box.createVerticalStrut(12));
        controls.add(fixed(resultCount, 18));
        controls.add(Box.createVerticalStrut(14));
        body.add(controls, BorderLayout.NORTH);

        JPanel results = vertical();
        ButtonGroup selected = new ButtonGroup();
        // Chỉ là các thành phần trình bày từ SVG; chọn hàng không mở/cuộn tới tin.
        results.add(result(selected, "Bạn", false, "09:43", "Mình gửi", "mới cho bạn nhé."));
        results.add(result(selected, "Bạn", false, "09:41", "Mình đã cập nhật", "đăng nhập."));
        results.add(result(selected, "Trần Thị Bích", true, "09:40", "Bạn xem giúp mình bản", "nhé."));
        results.add(Box.createVerticalGlue());
        JScrollPane scroll = new JScrollPane(results);
        scroll.setBorder(null);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getViewport().setBackground(ChatStyles.WHITE);
        scroll.getVerticalScrollBar().setUnitIncrement(20);
        resultCards.removeAll();
        resultCards.add(scroll, "RESULTS");
        resultCards.add(noResults(), "EMPTY");
        body.add(resultCards, BorderLayout.CENTER);
        dock.add(body, BorderLayout.CENTER);
        return dock;
    }

    /** Điểm trình bày cho frame rỗng; không được tự gọi từ nội dung ô tìm kiếm. */
    public void showEmptyPresentation(boolean empty) {
        resultCount.setText(empty ? "Tin nhắn (0)" : "Tin nhắn (3)");
        ((CardLayout) resultCards.getLayout()).show(resultCards, empty ? "EMPTY" : "RESULTS");
    }

    /** Đường mở cũ vẫn được giữ cho nơi chưa gắn panel vào khung chat. */
    public void showDialog(JFrame parent) {
        JDialog dialog = new JDialog(parent, "Tìm kiếm trong trò chuyện", true);
        dialog.setContentPane(createPanel(dialog::dispose));
        dialog.setSize(336, 676); dialog.setLocationRelativeTo(parent); dialog.setVisible(true);
    }

    public void closePopover() {
        if (activePopover != null) activePopover.setVisible(false);
        activePopover = null;
    }

    private JButton filterButton(String text, String asset) {
        JButton button = ChatStyles.button(text, false);
        button.setBackground(FILTER); button.setForeground(ChatStyles.TEXT);
        button.setFont(AppFont.regular(11));
        button.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
        button.putClientProperty("chat.flat", true);
        button.setLayout(new BorderLayout(5, 0));
        button.setText("");
        button.add(new JLabel(UserDesignAssets.icon(asset)), BorderLayout.WEST);
        button.add(ChatStyles.label(text, 11, false, ChatStyles.TEXT), BorderLayout.CENTER);
        button.add(new JLabel(UserDesignAssets.icon("u10-chevron")), BorderLayout.EAST);
        button.getAccessibleContext().setAccessibleName(text);
        return button;
    }

    private JToggleButton result(ButtonGroup group, String sender, boolean peer, String time, String prefix, String suffix) {
        JToggleButton row = new JToggleButton() {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(isSelected() ? ChatStyles.SOFT : ChatStyles.WHITE);
                g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
                if (isSelected()) {
                    g.setColor(ChatStyles.ACCENT); g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
                }
                g.dispose();
            }
        };
        row.setLayout(new BorderLayout(12, 0));
        row.setOpaque(false); row.setContentAreaFilled(false); row.setBorderPainted(false);
        row.setBorder(BorderFactory.createEmptyBorder(8, 0, 18, 0));
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setPreferredSize(new Dimension(0, 112));
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 112));
        JPanel avatarSlot = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE); avatarSlot.setOpaque(false);
        avatarSlot.add(new ChatStyles.Avatar(peer ? "Trần Bích" : "An Nguyễn", 32, peer), BorderLayout.NORTH);
        row.add(avatarSlot, BorderLayout.WEST);
        JPanel text = vertical(); text.setOpaque(false);
        JPanel title = ChatStyles.panel(new BorderLayout(4, 0), ChatStyles.WHITE); title.setOpaque(false);
        title.add(ChatStyles.label(sender, 12, true, ChatStyles.TEXT), BorderLayout.CENTER);
        title.add(ChatStyles.label(time, 9, false, ChatStyles.MUTED), BorderLayout.EAST);
        text.add(fixed(title, 18)); text.add(Box.createVerticalStrut(7));
        text.add(ChatStyles.label(prefix, 12, false, ChatStyles.TEXT));
        text.add(Box.createVerticalStrut(7));
        JPanel line = ChatStyles.panel(new FlowLayout(FlowLayout.LEFT, 5, 0), ChatStyles.WHITE); line.setOpaque(false);
        line.add(ChatStyles.label("giao diện", 12, true, ChatStyles.ACCENT));
        line.add(ChatStyles.label(suffix, 12, false, ChatStyles.TEXT));
        text.add(fixed(line, 20));
        text.add(Box.createVerticalGlue()); text.add(rule());
        row.add(text, BorderLayout.CENTER);
        group.add(row);
        forwardSelection(row, row);
        row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        row.getAccessibleContext().setAccessibleName(sender + ", " + time + ", " + prefix + " giao diện " + suffix);
        return row;
    }

    private void forwardSelection(Container parent, JToggleButton row) {
        for (Component child : parent.getComponents()) {
            child.addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent event) { row.doClick(); }
            });
            if (child instanceof Container container) forwardSelection(container, row);
        }
    }

    private JPanel noResults() {
        JPanel empty = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        JPanel block = vertical();
        JLabel icon = new JLabel(UserDesignAssets.icon("header-search")); icon.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel title = ChatStyles.label("Không có tin phù hợp", 15, true, ChatStyles.TEXT); title.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel hint = ChatStyles.label("Thử một từ khóa khác.", 12, false, ChatStyles.MUTED); hint.setAlignmentX(Component.CENTER_ALIGNMENT);
        title.setHorizontalAlignment(SwingConstants.CENTER); hint.setHorizontalAlignment(SwingConstants.CENTER);
        block.add(Box.createVerticalStrut(72)); block.add(fixed(icon, 28)); block.add(Box.createVerticalStrut(18));
        block.add(fixed(title, 20)); block.add(Box.createVerticalStrut(12)); block.add(fixed(hint, 18));
        empty.add(block, BorderLayout.NORTH);
        return empty;
    }

    private void showSender(JComponent anchor, JButton source) {
        JPanel panel = vertical();
        JTextField input = new JTextField();
        input.setFont(AppFont.regular(12)); input.putClientProperty("JTextField.placeholderText", "Tìm người gửi");
        ChatStyles.styleSearchField(input);
        input.setBackground(FILTER);
        panel.add(fixed(input, 34)); panel.add(Box.createVerticalStrut(8));
        ButtonGroup choices = new ButtonGroup();
        panel.add(senderChoice(choices, "Bạn", false));
        panel.add(senderChoice(choices, "Trần Thị Bích", true));
        panel.add(rule());
        JButton all = textButton("Tất cả người gửi");
        panel.add(fixed(all, 30));
        JPopupMenu popup = popover(panel, 180, anchor);
        all.addActionListener(event -> popup.setVisible(false));
        source.getAccessibleContext().setAccessibleDescription("Lựa chọn giao diện, không lọc kết quả.");
    }

    private JToggleButton senderChoice(ButtonGroup choices, String name, boolean peer) {
        JToggleButton button = new JToggleButton(name) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(isSelected() ? ChatStyles.SOFT : ChatStyles.WHITE);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12); g.dispose();
            }
        };
        button.setFont(AppFont.regular(12)); button.setForeground(ChatStyles.TEXT);
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setBackground(ChatStyles.WHITE);
        button.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        button.setOpaque(false); button.setBorderPainted(false); button.setContentAreaFilled(false);
        button.setPreferredSize(new Dimension(0, 40)); button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        button.setLayout(new BorderLayout(12, 0)); button.setText("");
        JPanel avatar = ChatStyles.panel(new GridBagLayout(), ChatStyles.WHITE); avatar.setOpaque(false);
        avatar.add(new ChatStyles.Avatar(peer ? "Trần Bích" : "An Nguyễn", 28, peer));
        button.add(avatar, BorderLayout.WEST);
        button.add(ChatStyles.label(name, 12, false, ChatStyles.TEXT), BorderLayout.CENTER);
        choices.add(button);
        forwardSelection(button, button);
        return button;
    }

    private void showDates(JComponent anchor, JButton source) {
        closePopover();
        JPopupMenu popup = new JPopupMenu();
        popup.setOpaque(false); popup.setBorder(BorderFactory.createEmptyBorder());
        replacePopover(popup, dateSuggestions(popup), 252);
        activePopover = popup;
        popup.show(anchor, 0, anchor.getHeight() + 8);
        source.getAccessibleContext().setAccessibleDescription("Bộ chọn ngày chỉ trình bày giao diện.");
    }

    private JPanel dateSuggestions(JPopupMenu popup) {
        JPanel suggestions = vertical();
        suggestions.add(ChatStyles.label("Gợi ý thời gian", 12, true, ChatStyles.TEXT));
        suggestions.add(Box.createVerticalStrut(12));
        for (String label : new String[]{"Tất cả thời gian", "Hôm nay", "7 ngày qua", "30 ngày qua"}) {
            suggestions.add(fixed(textButton(label), 34));
        }
        suggestions.add(rule()); suggestions.add(Box.createVerticalStrut(8));
        JButton range = textButton("Chọn khoảng thời gian");
        suggestions.add(fixed(range, 34));
        range.addActionListener(event -> replacePopover(popup, dateRange(popup), 252));
        return suggestions;
    }

    private JPanel dateRange(JPopupMenu popup) {
        JPanel range = vertical();
        JButton suggestions = textButton("Gợi ý thời gian");
        suggestions.setIcon(UserDesignAssets.icon("u10-next")); suggestions.setHorizontalTextPosition(SwingConstants.LEFT);
        suggestions.addActionListener(event -> replacePopover(popup, dateSuggestions(popup), 252));
        range.add(fixed(suggestions, 34)); range.add(rule()); range.add(Box.createVerticalStrut(18));
        range.add(ChatStyles.label("Chọn khoảng thời gian", 13, true, ChatStyles.TEXT)); range.add(Box.createVerticalStrut(16));
        JPanel dates = ChatStyles.panel(new GridLayout(1, 2, 14, 0), ChatStyles.WHITE);
        for (String label : new String[]{"Từ ngày", "Đến ngày"}) {
            JButton field = ChatStyles.button(label, false);
            field.setFont(AppFont.regular(11)); field.setForeground(ChatStyles.MUTED);
            field.setLayout(new BorderLayout(6, 0)); field.setText("");
            field.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
            field.add(ChatStyles.label(label, 11, false, ChatStyles.MUTED), BorderLayout.CENTER);
            field.add(new JLabel(UserDesignAssets.icon("u10-calendar")), BorderLayout.EAST);
            field.getAccessibleContext().setAccessibleName(label);
            field.addActionListener(event -> replacePopover(popup, calendar(popup), 354));
            dates.add(field);
        }
        range.add(fixed(dates, 40)); range.add(Box.createVerticalStrut(24));
        JButton apply = ChatStyles.button("Áp dụng", false); apply.setEnabled(false);
        range.add(fixed(apply, 34)); range.add(Box.createVerticalStrut(10));
        range.add(fixed(textButton("Xóa ngày đã chọn"), 30));
        return range;
    }

    private JPanel calendar(JPopupMenu popup) {
        JPanel panel = vertical();
        JPanel heading = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        heading.add(ChatStyles.iconButton("u10-prev", 24, 26, "Tháng trước", ChatStyles.WHITE), BorderLayout.WEST);
        JLabel month = ChatStyles.label("Tháng 11, 2026", 14, true, ChatStyles.TEXT); month.setHorizontalAlignment(SwingConstants.CENTER);
        heading.add(month, BorderLayout.CENTER);
        heading.add(ChatStyles.iconButton("u10-next", 24, 26, "Tháng sau", ChatStyles.WHITE), BorderLayout.EAST);
        panel.add(fixed(heading, 28)); panel.add(Box.createVerticalStrut(16));
        JPanel days = ChatStyles.panel(new GridLayout(7, 7, 2, 2), ChatStyles.WHITE);
        for (String day : new String[]{"T2", "T3", "T4", "T5", "T6", "T7", "CN"})
            days.add(centerLabel(day, true));
        ButtonGroup choice = new ButtonGroup();
        for (int cell = 0; cell < 42; cell++) {
            int day = cell - 5;
            if (day < 1 || day > 30) { days.add(new JLabel()); continue; }
            JToggleButton button = new JToggleButton(String.valueOf(day)) {
                @Override protected void paintComponent(Graphics graphics) {
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    int size = Math.min(28, Math.min(getWidth(), getHeight()));
                    if (isSelected()) { g.setColor(ChatStyles.PEACH); g.fillOval((getWidth() - size) / 2, (getHeight() - size) / 2, size, size); }
                    g.setColor(ChatStyles.TEXT); g.setFont(getFont()); FontMetrics metrics = g.getFontMetrics();
                    g.drawString(getText(), (getWidth() - metrics.stringWidth(getText())) / 2,
                            (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent()); g.dispose();
                }
            };
            button.setFont(AppFont.regular(11)); button.setForeground(ChatStyles.TEXT);
            button.setBorder(BorderFactory.createEmptyBorder()); button.setBackground(ChatStyles.WHITE);
            button.setOpaque(false); button.setBorderPainted(false); button.setContentAreaFilled(false);
            choice.add(button); button.setSelected(day == 16);
            days.add(button);
        }
        panel.add(fixed(days, 216)); panel.add(Box.createVerticalStrut(10));
        panel.add(ChatStyles.label("Chọn ngày bắt đầu", 11, false, ChatStyles.MUTED));
        panel.add(Box.createVerticalStrut(12));
        JButton done = ChatStyles.button("Xong", true); done.addActionListener(event -> popup.setVisible(false));
        panel.add(fixed(done, 34));
        return panel;
    }

    private JPopupMenu popover(JComponent content, int height, JComponent anchor) {
        closePopover();
        JPopupMenu popup = new JPopupMenu();
        popup.setOpaque(false); popup.setBorder(BorderFactory.createEmptyBorder());
        replacePopover(popup, content, height);
        activePopover = popup;
        popup.show(anchor, 0, anchor.getHeight() + 8);
        return popup;
    }

    private void replacePopover(JPopupMenu popup, JComponent content, int height) {
        popup.removeAll();
        ChatStyles.RoundedPanel shell = new ChatStyles.RoundedPanel(new BorderLayout(), ChatStyles.WHITE, true, 24);
        shell.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12)); shell.add(content);
        shell.setPreferredSize(new Dimension(288, height));
        popup.add(shell); popup.setPopupSize(288, height); popup.revalidate(); popup.repaint();
    }

    /** Thanh chọn chỉ thay đổi hình thức chọn của GUI; các callback chỉ mở/đóng UI. */
    public JPanel createSelectionToolbar(int count, boolean allOwn, Runnable cancel, Runnable delete, Runnable recall) {
        JPanel toolbar = ChatStyles.panel(new BorderLayout(0, 14), ChatStyles.WHITE);
        toolbar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, ChatStyles.LINE),
                BorderFactory.createEmptyBorder(16, 16, 28, 16)));
        JPanel heading = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        heading.add(ChatStyles.label("Đã chọn " + count + " tin nhắn", 13, true, ChatStyles.TEXT), BorderLayout.WEST);
        JButton stop = textButton("Hủy chọn"); stop.addActionListener(event -> cancel.run());
        heading.add(stop, BorderLayout.EAST); toolbar.add(heading, BorderLayout.NORTH);
        JPanel actions = ChatStyles.panel(new GridLayout(1, 2, 16, 0), ChatStyles.WHITE);
        JButton remove = ChatStyles.button("Xóa phía tôi", true); remove.setEnabled(count > 0);
        remove.addActionListener(event -> delete.run()); actions.add(remove);
        if (allOwn && count > 0) {
            JButton undo = ChatStyles.button("Thu hồi", true); undo.addActionListener(event -> recall.run()); actions.add(undo);
        } else actions.add(ChatStyles.label("Chỉ thu hồi được tin do bạn gửi.", 11, false, ChatStyles.MUTED));
        toolbar.add(actions, BorderLayout.CENTER);
        return toolbar;
    }

    public JCheckBox createSelectionBox() {
        JCheckBox checkbox = new JCheckBox();
        checkbox.setOpaque(false);
        checkbox.setIcon(checkIcon(false)); checkbox.setSelectedIcon(checkIcon(true));
        checkbox.setPreferredSize(new Dimension(20, 20)); checkbox.setBorder(BorderFactory.createEmptyBorder());
        checkbox.getAccessibleContext().setAccessibleName("Chọn tin nhắn");
        return checkbox;
    }

    public javax.swing.border.Border selectionOutline() { return outline(ChatStyles.ACCENT); }

    private Icon checkIcon(boolean selected) {
        return new Icon() {
            public int getIconWidth() { return 18; }
            public int getIconHeight() { return 18; }
            public void paintIcon(Component component, Graphics graphics, int x, int y) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(selected ? ChatStyles.PEACH : ChatStyles.WHITE); g.fillRoundRect(x, y, 18, 18, 5, 5);
                g.setColor(selected ? ChatStyles.ACCENT : ChatStyles.LINE); g.drawRoundRect(x, y, 18, 18, 5, 5);
                if (selected) {
                    g.setColor(ChatStyles.TEXT); g.drawLine(x + 4, y + 9, x + 7, y + 12); g.drawLine(x + 7, y + 12, x + 13, y + 6);
                }
                g.dispose();
            }
        };
    }

    /** Hộp xác nhận chỉ có nút đóng/quay lại; nút xác nhận chưa gắn xử lý dữ liệu. */
    public void showConfirmation(Component anchor, Confirmation kind, String conversation, String excerpt) {
        showConfirmation(anchor,kind,conversation,excerpt,null,()->{});
    }
    public void showConfirmation(Component anchor,Confirmation kind,String conversation,String excerpt,
                                 java.util.function.Supplier<java.util.concurrent.CompletableFuture<com.google.gson.JsonObject>> mutation,Runnable success){
        Window owner = SwingUtilities.getWindowAncestor(anchor);
        boolean recall = kind == Confirmation.RECALL, clear = kind == Confirmation.CLEAR_HISTORY;
        String title = clear ? "Xóa toàn bộ lịch sử?" : recall ? "Thu hồi tin nhắn?" : "Xóa tin nhắn phía tôi?";
        String action = clear ? "Xóa toàn bộ" : recall ? "Thu hồi" : "Xóa phía tôi";
        JDialog dialog = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
        dialog.getRootPane().putClientProperty("u10.mutation",true);
        dialog.setUndecorated(true); dialog.setBackground(new Color(0, 0, 0, 0));
        ChatStyles.RoundedPanel panel = new ChatStyles.RoundedPanel(new BorderLayout(0, 18), ChatStyles.WHITE, true, 28);
        panel.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        JPanel top = ChatStyles.panel(new BorderLayout(12, 0), ChatStyles.WHITE);
        top.add(ChatStyles.label(title, 22, true, ChatStyles.TEXT), BorderLayout.CENTER);
        JButton close = ChatStyles.iconButton("close", 18, 22, "Đóng", ChatStyles.WHITE);
        close.addActionListener(event -> dialog.dispose()); top.add(close, BorderLayout.EAST); panel.add(top, BorderLayout.NORTH);
        JPanel details = vertical();
        details.add(ChatStyles.label(conversation, 14, true, ChatStyles.TEXT)); details.add(Box.createVerticalStrut(14));
        JTextArea description = ChatStyles.text(clear ? "Chỉ xóa toàn bộ lịch sử của bạn trong hội thoại này.\nTin nhắn phía người khác vẫn được giữ."
                : recall ? "Chỉ thu hồi tin do bạn gửi.\nMọi người sẽ thấy thông báo thay cho nội dung cũ."
                : "Chỉ bạn không còn thấy các tin nhắn đã chọn.\nNhững người khác vẫn xem được nội dung.", ChatStyles.MUTED);
        description.setFont(AppFont.regular(12)); details.add(fixed(description, 40));
        details.add(Box.createVerticalStrut(16));
        ChatStyles.RoundedPanel preview = new ChatStyles.RoundedPanel(new BorderLayout(12, 8), clear ? ChatStyles.SOFT : ChatStyles.CANVAS, !clear);
        preview.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        if (clear) {
            preview.add(new JLabel(UserDesignAssets.icon("u10-warning")), BorderLayout.WEST);
            preview.add(ChatStyles.label("Bạn không thể khôi phục lịch sử đã xóa.", 12, false, ChatStyles.ACCENT), BorderLayout.CENTER);
            preview.add(ChatStyles.label("Thao tác này không xóa cuộc trò chuyện của người khác.", 11, false, ChatStyles.MUTED), BorderLayout.SOUTH);
        } else {
            JTextArea text = ChatStyles.text(excerpt, ChatStyles.TEXT); text.setFont(AppFont.regular(11)); text.setRows(3);
            preview.add(text, BorderLayout.CENTER);
        }
        details.add(fixed(preview, clear ? 64 : 74)); details.add(Box.createVerticalGlue()); panel.add(details, BorderLayout.CENTER);
        JPanel actions = ChatStyles.panel(new GridBagLayout(), ChatStyles.WHITE);
        JButton back = ChatStyles.button("Quay lại", false); back.setForeground(ChatStyles.TEXT);
        back.addActionListener(event -> dialog.dispose());
        JButton confirm = ChatStyles.button(action, true);
        confirm.setEnabled(mutation!=null);
        confirm.addActionListener(event->{
            confirm.setEnabled(false);
            try{mutation.get().whenComplete((result,error)->SwingUtilities.invokeLater(()->{
                if(error==null){success.run();dialog.dispose();}
                else if(dialog.isDisplayable()){Throwable cause=error;while(cause.getCause()!=null)cause=cause.getCause();description.setText(cause.getMessage());description.setForeground(ChatStyles.ERROR);confirm.setText("Thử lại");confirm.setEnabled(true);}
            }));}catch(RuntimeException error){description.setText(error.getMessage());confirm.setEnabled(true);}
        });
        if (!recall) { confirm.setBackground(ChatStyles.ERROR); confirm.setForeground(ChatStyles.WHITE); }
        GridBagConstraints constraints = new GridBagConstraints(); constraints.fill = GridBagConstraints.BOTH;
        constraints.weightx = 1; constraints.gridx = 0; constraints.insets = new Insets(0, 0, 0, 16); actions.add(back, constraints);
        constraints.weightx = 2; constraints.gridx = 1; constraints.insets = new Insets(0, 0, 0, 0); actions.add(confirm, constraints);
        actions.setPreferredSize(new Dimension(0, 40)); panel.add(actions, BorderLayout.SOUTH);
        dialog.setContentPane(panel);
        dialog.getRootPane().registerKeyboardAction(event -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setSize(536, 354); dialog.setLocationRelativeTo(anchor);
        JRootPane root = owner instanceof RootPaneContainer container ? container.getRootPane() : null;
        Component oldGlass = root == null ? null : root.getGlassPane();
        boolean oldVisible = oldGlass != null && oldGlass.isVisible();
        if (root != null) {
            Rectangle area = SwingUtilities.convertRectangle(anchor.getParent(), anchor.getBounds(), root);
            JComponent shade = new JComponent() {
                @Override protected void paintComponent(Graphics graphics) {
                    graphics.setColor(new Color(48, 37, 31, 55)); graphics.fillRect(area.x, area.y, area.width, area.height);
                }
            };
            root.setGlassPane(shade); shade.setVisible(true);
        }
        try { dialog.setVisible(true); }
        finally { if (root != null && oldGlass != null) { root.setGlassPane(oldGlass); oldGlass.setVisible(oldVisible); } }
    }

    private static JPanel vertical() {
        return new Column();
    }
    private static final class Column extends JPanel implements Scrollable {
        Column() { setBackground(ChatStyles.WHITE); setLayout(new BoxLayout(this, BoxLayout.Y_AXIS)); setAlignmentX(Component.LEFT_ALIGNMENT); }
        @Override protected void addImpl(Component component, Object constraints, int index) {
            if (component instanceof JComponent child) child.setAlignmentX(Component.LEFT_ALIGNMENT);
            super.addImpl(component, constraints, index);
        }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() { return false; }
        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 20; }
        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) { return Math.max(20, visible.height - 20); }
    }
    private static JPanel fixed(JComponent component, int height) {
        JPanel row = ChatStyles.panel(new BorderLayout(), ChatStyles.WHITE);
        row.setOpaque(false);
        row.add(component); row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setPreferredSize(new Dimension(0, height)); row.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        return row;
    }
    private static JPanel rule() {
        JPanel line = ChatStyles.panel(null, ChatStyles.LINE);
        line.setAlignmentX(Component.LEFT_ALIGNMENT); line.setPreferredSize(new Dimension(0, 1));
        line.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1)); return line;
    }
    private static JButton textButton(String title) {
        JButton button = ChatStyles.link(title); button.setFont(AppFont.bold(11));
        button.setHorizontalAlignment(SwingConstants.LEFT); return button;
    }
    private static JLabel centerLabel(String text, boolean bold) {
        JLabel label = ChatStyles.label(text, 10, bold, ChatStyles.MUTED);
        label.setHorizontalAlignment(SwingConstants.CENTER); return label;
    }
    private static javax.swing.border.Border outline(Color color) {
        return new javax.swing.border.AbstractBorder() {
            @Override public void paintBorder(Component component, Graphics graphics, int x, int y, int width, int height) {
                Graphics2D g = (Graphics2D) graphics.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color); g.drawRoundRect(x, y, width - 1, height - 1, 16, 16); g.dispose();
            }
        };
    }
}
