package vn.chat.admin.gui.spam;

import vn.chat.admin.bus.SpamBUS;
import vn.chat.admin.gui.statistics.AdminUi;
import vn.chat.admin.gui.statistics.AdminUi.LineIcon;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.SpamReportStatus;
import vn.chat.common.model.Message;
import vn.chat.common.model.SpamReport;
import vn.chat.common.model.User;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/**
 * Trang "Chi tiết báo cáo" của A04 (hiển thị trong SpamReportPanel, có liên kết quay lại danh sách).
 * Phân công: [TV3]
 */
public class SpamDetailPanel extends JPanel {

    private final SpamBUS spamBUS;
    private final Runnable onBack;
    private final Runnable onChanged;

    private long reportId;

    private final JLabel lblSubtitle = new JLabel();
    private final JPanel statusHolder = new JPanel(new BorderLayout());
    private final PersonBlock reporterBlock = new PersonBlock("Người báo cáo", false);
    private final PersonBlock reportedBlock = new PersonBlock("Người bị báo cáo", true);
    private final JTextArea txtReason = new JTextArea();
    private final JPanel messageHolder = new JPanel(new BorderLayout());
    private final JPanel actionsRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));

    public SpamDetailPanel(SpamBUS spamBUS, Runnable onBack, Runnable onChanged) {
        this.spamBUS = spamBUS;
        this.onBack = onBack;
        this.onChanged = onChanged;
        setLayout(new BorderLayout(0, 16));
        setBackground(AdminUi.BG);
        setBorder(new EmptyBorder(22, 24, 24, 24));
        add(buildHeader(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);
        add(buildActions(), BorderLayout.SOUTH);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        JButton back = new JButton("Danh sách báo cáo", new LineIcon(LineIcon.Kind.ARROW_LEFT, AdminUi.ACCENT, 14));
        back.setFont(AdminUi.bold(12));
        back.setForeground(AdminUi.ACCENT);
        back.setIconTextGap(8);
        back.setContentAreaFilled(false);
        back.setBorderPainted(false);
        back.setFocusPainted(false);
        back.setMargin(new Insets(0, 0, 0, 0));
        back.setBorder(new EmptyBorder(0, 0, 0, 0));
        back.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        back.setAlignmentX(LEFT_ALIGNMENT);
        back.addActionListener(e -> onBack.run());

        JLabel title = new JLabel("Chi tiết báo cáo");
        title.setFont(AdminUi.bold(26));
        title.setForeground(AdminUi.TEXT);
        title.setAlignmentX(LEFT_ALIGNMENT);
        lblSubtitle.setFont(AdminUi.font(12));
        lblSubtitle.setForeground(AdminUi.MUTED);
        lblSubtitle.setBorder(new EmptyBorder(0, 0, 0, 6));
        lblSubtitle.setAlignmentX(LEFT_ALIGNMENT);

        left.add(back);
        left.add(Box.createVerticalStrut(4));
        left.add(title);
        left.add(Box.createVerticalStrut(6));
        left.add(lblSubtitle);

        statusHolder.setOpaque(false);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        right.setOpaque(false);
        right.setBorder(new EmptyBorder(16, 0, 0, 0));
        right.add(statusHolder);

        header.add(left, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JPanel buildBody() {
        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));

        // Thẻ 1: người báo cáo | người bị báo cáo
        AdminUi.RoundedPanel people = AdminUi.card(new GridLayout(1, 2));
        people.setBorder(new EmptyBorder(14, 16, 14, 16));
        reporterBlock.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, AdminUi.BORDER), new EmptyBorder(0, 0, 0, 16)));
        reportedBlock.setBorder(new EmptyBorder(0, 16, 0, 0));
        people.add(reporterBlock);
        people.add(reportedBlock);
        people.setPreferredSize(new Dimension(10, 128));
        people.setMaximumSize(new Dimension(Integer.MAX_VALUE, 128));
        people.setAlignmentX(LEFT_ALIGNMENT);

        // Thẻ 2: lý do
        AdminUi.RoundedPanel reasonCard = AdminUi.card(new BorderLayout(0, 10));
        reasonCard.setBorder(new EmptyBorder(14, 16, 14, 16));
        reasonCard.add(AdminUi.sectionLabel("Lý do báo cáo"), BorderLayout.NORTH);
        txtReason.setEditable(false);
        txtReason.setFocusable(false);
        txtReason.setLineWrap(true);
        txtReason.setWrapStyleWord(true);
        txtReason.setOpaque(false);
        txtReason.setFont(AdminUi.font(13.5f));
        txtReason.setForeground(AdminUi.TEXT);
        txtReason.setBorder(null);
        reasonCard.add(txtReason, BorderLayout.CENTER);
        reasonCard.setPreferredSize(new Dimension(10, 132));
        reasonCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 132));
        reasonCard.setAlignmentX(LEFT_ALIGNMENT);

        // Thẻ 3: tin nhắn đính kèm
        AdminUi.RoundedPanel messageCard = AdminUi.card(new BorderLayout(0, 12));
        messageCard.setBorder(new EmptyBorder(14, 16, 16, 16));
        messageCard.add(AdminUi.sectionLabel("Tin nhắn đính kèm"), BorderLayout.NORTH);
        messageHolder.setOpaque(false);
        messageCard.add(messageHolder, BorderLayout.CENTER);
        messageCard.setPreferredSize(new Dimension(10, 154));
        messageCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 154));
        messageCard.setAlignmentX(LEFT_ALIGNMENT);

        body.add(people);
        body.add(Box.createVerticalStrut(16));
        body.add(reasonCard);
        body.add(Box.createVerticalStrut(16));
        body.add(messageCard);
        body.add(Box.createVerticalGlue());
        return body;
    }

    private JPanel buildActions() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);
        JButton viewAccount = AdminUi.secondaryButton("Xem tài khoản");
        viewAccount.setIcon(new LineIcon(LineIcon.Kind.USER, AdminUi.ACCENT, 15));
        viewAccount.setIconTextGap(14);
        viewAccount.setPreferredSize(new Dimension(176, 42));
        viewAccount.addActionListener(e -> {
            SpamReport r = spamBUS.getReport(reportId);
            if (r != null) {
                SpamDetailDialog.showAccount(this, spamBUS.getUser(r.getReportedUserId()),
                        spamBUS.countReportsAgainst(r.getReportedUserId()));
            }
        });
        actionsRight.setOpaque(false);
        bar.add(viewAccount, BorderLayout.WEST);
        bar.add(actionsRight, BorderLayout.EAST);
        return bar;
    }

    /** Nạp dữ liệu báo cáo vào trang. */
    public void showReport(long id) {
        this.reportId = id;
        SpamReport r = spamBUS.getReport(id);
        if (r == null) {
            onBack.run();
            return;
        }
        User reporter = spamBUS.getUser(r.getReporterId());
        User reported = spamBUS.getUser(r.getReportedUserId());
        String code = SpamBUS.code(r.getId());
        lblSubtitle.setText(code + " · " + (r.getReportedAt() == null ? "" : r.getReportedAt().format(AdminUi.DATE_TIME)));

        boolean pending = r.getStatus() == SpamReportStatus.PENDING;
        statusHolder.removeAll();
        JLabel status = pending
                ? AdminUi.badge("Chờ xử lý", AdminUi.PRIMARY_SOFT, AdminUi.ACCENT)
                : AdminUi.badge("Đã xử lý", AdminUi.SUCCESS_BG, AdminUi.SUCCESS_TEXT);
        status.setPreferredSize(new Dimension(136, 24));
        statusHolder.add(status);

        reporterBlock.setUser(reporter);
        reportedBlock.setUser(reported);
        txtReason.setText(r.getReason());
        fillMessage(r.getMessageId());
        fillActions(r, reported);
        revalidate();
        repaint();
    }

    private void fillMessage(Long messageId) {
        messageHolder.removeAll();
        Message m = spamBUS.getMessage(messageId);
        if (m == null) {
            JLabel none = new JLabel("Không đính kèm tin nhắn.");
            none.setFont(AdminUi.font(13));
            none.setForeground(AdminUi.MUTED);
            none.setVerticalAlignment(SwingConstants.TOP);
            none.setBorder(new EmptyBorder(14, 0, 0, 0));
            messageHolder.add(none, BorderLayout.NORTH);
            return;
        }
        AdminUi.RoundedPanel bubble = new AdminUi.RoundedPanel(8, AdminUi.MESSAGE_BG, AdminUi.BORDER);
        bubble.setLayout(new BorderLayout(0, 8));
        bubble.setBorder(new EmptyBorder(12, 14, 12, 14));
        JLabel content = new JLabel(m.getContent());
        content.setFont(AdminUi.font(13.5f));
        content.setForeground(AdminUi.TEXT);
        User sender = spamBUS.getUser(m.getSenderId());
        String meta = (sender == null ? "user#" + m.getSenderId() : sender.getFullName() + " (@" + sender.getUsername() + ")")
                + " · " + (m.getCreatedAt() == null ? "" : m.getCreatedAt().format(AdminUi.DATE_TIME))
                + (m.isRecalled() ? " · đã thu hồi" : "");
        JLabel lblMeta = new JLabel(meta);
        lblMeta.setFont(AdminUi.font(11.5f));
        lblMeta.setForeground(AdminUi.MUTED);
        bubble.add(content, BorderLayout.NORTH);
        bubble.add(lblMeta, BorderLayout.SOUTH);
        messageHolder.add(bubble, BorderLayout.NORTH);
    }

    private void fillActions(SpamReport r, User reported) {
        actionsRight.removeAll();
        if (r.getStatus() != SpamReportStatus.PENDING) {
            JButton toList = AdminUi.secondaryButton("Về danh sách");
            toList.setPreferredSize(new Dimension(176, 42));
            toList.addActionListener(e -> onBack.run());
            actionsRight.add(toList);
            return;
        }
        JButton dismiss = AdminUi.secondaryButton("Bỏ qua báo cáo");
        dismiss.setPreferredSize(new Dimension(216, 42));
        dismiss.addActionListener(e -> {
            if (SpamDetailDialog.confirm(this, SpamDetailDialog.Kind.DISMISS, reported, SpamBUS.code(r.getId()))) {
                runAction(() -> spamBUS.dismissReport(r.getId()));
            }
        });

        JButton lock = AdminUi.primaryButton("Khóa tài khoản");
        lock.setIcon(new LineIcon(LineIcon.Kind.LOCK, AdminUi.TEXT, 15));
        lock.setIconTextGap(14);
        lock.setPreferredSize(new Dimension(280, 42));
        boolean alreadyLocked = reported != null && reported.getStatus() == AccountStatus.LOCKED;
        lock.setEnabled(!alreadyLocked);
        if (alreadyLocked) {
            lock.setToolTipText("Tài khoản này đã bị khóa. Có thể bỏ qua báo cáo để đánh dấu đã xử lý.");
        }
        lock.addActionListener(e -> {
            if (SpamDetailDialog.confirm(this, SpamDetailDialog.Kind.LOCK, reported, SpamBUS.code(r.getId()))) {
                runAction(() -> spamBUS.lockReportedUser(r.getId()));
            }
        });

        actionsRight.add(dismiss);
        actionsRight.add(Box.createHorizontalStrut(16));
        actionsRight.add(lock);
    }

    private void runAction(Runnable action) {
        try {
            action.run();
        } catch (IllegalStateException | IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Không thể xử lý", JOptionPane.WARNING_MESSAGE);
        }
        onChanged.run();
        showReport(reportId);
    }

    /** Khối "Avatar + họ tên + @username", khối người bị báo cáo có thêm trạng thái tài khoản. */
    private static final class PersonBlock extends JPanel {
        private final AdminUi.Avatar avatar = new AdminUi.Avatar("", 34);
        private final JLabel name = new JLabel();
        private final JLabel handle = new JLabel();
        private final JPanel statusSlot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        private final boolean showStatus;

        PersonBlock(String caption, boolean showStatus) {
            super(new BorderLayout(0, 10));
            this.showStatus = showStatus;
            setOpaque(false);
            JLabel lblCaption = new JLabel(caption);
            lblCaption.setFont(AdminUi.bold(12));
            lblCaption.setForeground(AdminUi.MUTED);
            add(lblCaption, BorderLayout.NORTH);

            JPanel row = new JPanel(new BorderLayout(12, 0));
            row.setOpaque(false);
            JPanel text = new JPanel(new GridLayout(2, 1, 0, 2));
            text.setOpaque(false);
            name.setFont(AdminUi.bold(15));
            name.setForeground(AdminUi.TEXT);
            handle.setFont(AdminUi.font(12));
            handle.setForeground(AdminUi.MUTED);
            text.add(name);
            text.add(handle);
            JPanel avatarWrap = new JPanel(new GridBagLayout());
            avatarWrap.setOpaque(false);
            avatarWrap.add(avatar);
            row.add(avatarWrap, BorderLayout.WEST);
            row.add(text, BorderLayout.CENTER);
            add(row, BorderLayout.CENTER);
            // Dòng trạng thái luôn chiếm cùng chiều cao ở cả hai khối để hai bên thẳng hàng
            statusSlot.setOpaque(false);
            statusSlot.setPreferredSize(new Dimension(10, 24));
            add(statusSlot, BorderLayout.SOUTH);
        }

        void setUser(User u) {
            String fullName = u == null ? "Không rõ" : u.getFullName();
            avatar.setText(AdminUi.initials(fullName));
            name.setText(fullName);
            handle.setText(u == null ? "" : "@" + u.getUsername());
            statusSlot.removeAll();
            if (showStatus && u != null) {
                boolean locked = u.getStatus() == AccountStatus.LOCKED;
                JLabel b = locked
                        ? AdminUi.badge("Bị khóa", AdminUi.DANGER_BG, AdminUi.DANGER_TEXT)
                        : AdminUi.badge("Hoạt động", AdminUi.SUCCESS_BG, AdminUi.SUCCESS_TEXT);
                b.setPreferredSize(new Dimension(116, 24));
                statusSlot.add(b);
            }
        }
    }
}
