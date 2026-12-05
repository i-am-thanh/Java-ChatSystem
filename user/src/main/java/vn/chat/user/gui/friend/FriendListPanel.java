package vn.chat.user.gui.friend;

import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.user.bus.FriendBUS;
import vn.chat.user.bus.FriendBUS.Person;
import vn.chat.user.bus.FriendBUS.Snapshot;
import vn.chat.user.navigation.MainFrame;
import com.formdev.flatlaf.FlatClientProperties;
import javax.swing.*;
import javax.swing.event.*;
import java.awt.*;
import java.awt.event.*;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import static vn.chat.user.gui.friend.FriendUi.*;

/** U05 TV1: hiển thị snapshot từ BUS, không truy cập DAO/mock. */
public class FriendListPanel extends JPanel {
    private enum Tab { ALL, ONLINE, BLOCKED }
    private enum Action { UNBLOCK, UNFRIEND, BLOCK }
    private final User user;
    private final FriendBUS bus;
    private final Object session=vn.chat.user.net.ClientRuntime.sessionToken();
    private AutoCloseable presenceSubscription;
    private boolean eventRefreshPending;
    private final boolean preview;
    private final U08State u08Preview;
    private final JPanel base = new JPanel(new BorderLayout()), side = new Sidebar(), listSlot = column(), notice = column();
    private JScrollPane sidebarScroll;
    private final JLabel summary = label("",12,true,INK), incoming = label("",11,true,LINK);
    private final JTextField query = new JTextField();
    private final JButton clear = button("", "clearFriendSearch",false, () -> query.setText(""));
    private final JButton refresh = button("", "refreshFriends",false, () -> reload(true));
    private final JButton[] tabs = new JButton[3];
    private final JLabel[] counts = new JLabel[3], tabLabels = new JLabel[3];
    private final Card[] tabCards = new Card[3], badges = new Card[3];
    private final Card searchShell = new Card(Color.WHITE,14);
    private final Timer delay = new Timer(350,e -> startWorker());
    private final Timer poll = new Timer(2500,e -> pollData());
    private SwingWorker<Snapshot,Void> worker;
    private Callable<Snapshot> pending;
    private Snapshot data;
    private Tab tab = Tab.ALL;
    private FriendState state = FriendState.ALL;
    private boolean initialized, closed, loading, writing, stale, reconnecting, successMessage;
    private String message;
    private Person target, pendingTarget;
    private Action action = Action.UNBLOCK;
    private long failedTarget = -1;
    private JPopupMenu popup;
    private JScrollPane listScroll;

    public FriendListPanel(User user) { this(user,new FriendBUS(),null,null); }
    public FriendListPanel(User user, FriendBUS bus) { this(user,bus,null,null); }
    public FriendListPanel(User user, FriendState state) { this(user,new FriendBUS(),state,null); }
    public FriendListPanel(User user, U08State state) { this(user,new FriendBUS(),null,state); }
    private FriendListPanel(User user, FriendBUS bus, FriendState initial, U08State u08Initial) {
        this.user = java.util.Objects.requireNonNull(user); this.bus = java.util.Objects.requireNonNull(bus); this.u08Preview=u08Initial; preview = initial != null || u08Initial != null;
        setName("U05Content"); setLayout(new BorderLayout()); setBackground(Color.WHITE);
        base.setBackground(Color.WHITE); base.add(buildSidebar(),BorderLayout.WEST); base.add(buildPage()); add(base);
        delay.setRepeats(false);
        if (u08Initial != null) configureU08Preview(u08Initial); else if (preview) configurePreview(initial); else loading = true;
        query.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { changed(); }
            public void removeUpdate(DocumentEvent e) { changed(); }
            public void changedUpdate(DocumentEvent e) { changed(); }
            private void changed() { updateState(); refreshView(false); }
        });
        query.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent e) { searchShell.line = LINK; searchShell.repaint(); }
            public void focusLost(FocusEvent e) { searchShell.line = LINE; searchShell.repaint(); }
        });
        addComponentListener(new ComponentAdapter() {
            public void componentResized(ComponentEvent e) {
                int width = getWidth() < 960 ? 232 : 272;
                if (sidebarScroll.getPreferredSize().width != width) { sidebarScroll.setPreferredSize(new Dimension(width,0)); revalidate(); }
            }
        });
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) return;
            if (isShowing()) {
                if (!preview) { reload(!initialized); initialized = true; poll.start(); }
                else if (state == FriendState.ACTION_MENU) SwingUtilities.invokeLater(this::showPreviewMenu);
                if(target!=null) { JButton cancel=findButton(this,"cancelFriendConfirmation");if(cancel!=null)SwingUtilities.getRootPane(this).setDefaultButton(cancel); }
            } else { poll.stop(); if (popup != null) popup.setVisible(false); }
        });
        refreshView(false);
        if (preview && initial == FriendState.CONFIRM_UNBLOCK) showConfirmation(data.blocked().get(0),Action.UNBLOCK);
        if (u08Initial == U08State.CONFIRM_UNFRIEND || u08Initial == U08State.UNFRIEND_ERROR)
            showConfirmation(data.friends().get(1),Action.UNFRIEND,u08Initial == U08State.UNFRIEND_ERROR);
        if (u08Initial == U08State.CONFIRM_BLOCK || u08Initial == U08State.BLOCK_ERROR)
            showConfirmation(data.friends().get(2),Action.BLOCK,u08Initial == U08State.BLOCK_ERROR);
    }
    public FriendState getFriendState() { return state; }
    public boolean isBusy() { return busy(); }
    public boolean hasStaleData() { return stale; }
    private void pollData() { if(isShowing()&&!busy()&&target==null&&(popup==null||!popup.isVisible()))reload(false); }
    private boolean busy() { return writing || loading || reconnecting || worker != null || delay.isRunning(); }
    private MainFrame owner() { return SwingUtilities.getWindowAncestor(this) instanceof MainFrame main ? main : null; }
    private void navigate(MainFrame.Screen screen) { if (!writing && owner() != null) owner().showScreen(screen); }

    private JComponent buildSidebar() {
        side.setOpaque(true); side.setBackground(PEACH);
        side.setBorder(BorderFactory.createEmptyBorder(36,20,36,20));
        Card brand = new Card(Color.WHITE,30); brand.line = null; brand.setLayout(new BorderLayout(8,0)); brand.setBorder(BorderFactory.createEmptyBorder(6,14,6,8));
        JLabel name = label("ChatMe",22,true,INK); name.setIcon(icon(Kind.CHAT,22,LINK)); name.setIconTextGap(10); brand.add(name); brand.add(new JLabel(chibi()),BorderLayout.EAST); row(side,brand,70);
        side.add(Box.createVerticalStrut(22)); row(side,label("KHÔNG GIAN CỦA BẠN",10,true,LINK),18); side.add(Box.createVerticalStrut(12));
        String[] titles = {"Trò chuyện","Bạn bè","Lời mời kết bạn","Tìm bạn mới"};
        Kind[] icons = {Kind.CHAT,Kind.USERS,Kind.MAIL,Kind.ADD};
        MainFrame.Screen[] screens = {MainFrame.Screen.CHAT,MainFrame.Screen.FRIENDS,MainFrame.Screen.REQUESTS,MainFrame.Screen.SEARCH};
        for (int i=0;i<4;i++) {
            final int index=i; Card card = new Card(i==1 ? Color.WHITE : new Color(0xF5CDAA),16); card.line=null; card.setLayout(new BorderLayout());
            JButton nav = new JButton(titles[i],icon(icons[i],18,LINK)); nav.setName("friendNav"+screens[i]); nav.setHorizontalAlignment(SwingConstants.LEFT); nav.setIconTextGap(12);
            nav.setContentAreaFilled(false); nav.setBorder(BorderFactory.createEmptyBorder(0,16,0,10)); nav.setFont(i==1?AppFont.bold(12):AppFont.regular(12)); nav.setForeground(i==1?LINK:INK);
            nav.addActionListener(e -> navigate(screens[index])); card.add(nav);
            if(i==2) { Card badge=new Card(Color.WHITE,22);badge.line=null;badge.setLayout(new GridBagLayout());badge.setPreferredSize(new Dimension(22,22));badge.add(incoming);JPanel holder=new JPanel(new GridBagLayout());holder.setOpaque(false);holder.setBorder(BorderFactory.createEmptyBorder(0,0,0,12));holder.add(badge);card.add(holder,BorderLayout.EAST); }
            row(side,card,46); if(i<3) side.add(Box.createVerticalStrut(12));
        }
        side.add(Box.createVerticalGlue()); side.add(Box.createVerticalStrut(20));
        Card account = new Card(new Color(0xFADDC7),24); account.line=null; account.setLayout(new BorderLayout(12,0)); account.setBorder(BorderFactory.createEmptyBorder(10,12,10,12));
        String[] words=user.getFullName().trim().split("\\s+");Card actorAvatar=(Card)avatar(words[words.length-1]+(words.length>1?" "+words[0]:""),36,0);actorAvatar.fill=Color.WHITE;
        JPanel portrait=new JPanel(new GridBagLayout()) { protected void paintChildren(Graphics g){super.paintChildren(g);if(user.isOnline()){g.setColor(GREEN);g.fillOval(27,(getHeight()+36)/2-9,9,9);}} };portrait.setOpaque(false);portrait.setPreferredSize(new Dimension(36,36));portrait.add(actorAvatar);account.add(portrait,BorderLayout.WEST);
        JPanel text=column(); row(text,label(user.getFullName(),12,true,INK),22); row(text,label("@"+user.getUsername(),11,false,MUTED),18); account.add(text);
        JButton profile = new JButton(icon(Kind.DOWN,16,LINK)); profile.setName("friendAccountMenu"); profile.setBorder(BorderFactory.createEmptyBorder()); profile.setContentAreaFilled(false); profile.setToolTipText("Tài khoản");
        profile.addActionListener(e -> {
            if(writing) return; JPopupMenu menu=new JPopupMenu(); JMenuItem info=new JMenuItem("Hồ sơ cá nhân"); info.addActionListener(a -> navigate(MainFrame.Screen.PROFILE)); menu.add(info);
            JMenuItem logout=new JMenuItem("Đăng xuất"); logout.addActionListener(a -> { if(owner()!=null) owner().confirmLogout(); }); menu.add(logout); menu.show(profile,-150,-menu.getPreferredSize().height);
        }); account.add(profile,BorderLayout.EAST); row(side,account,64);
        sidebarScroll=new JScrollPane(side,JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);sidebarScroll.setName("friendSidebarScroll");sidebarScroll.setBorder(BorderFactory.createEmptyBorder());sidebarScroll.setPreferredSize(new Dimension(272,0));sidebarScroll.getVerticalScrollBar().setUnitIncrement(20);return sidebarScroll;
    }
    private JPanel buildPage() {
        JPanel page=new JPanel(new BorderLayout()); page.setBackground(Color.WHITE); page.setBorder(BorderFactory.createEmptyBorder(36,40,64,48));
        JPanel top=column(); row(top,label("Bạn bè",28,true,INK),40); top.add(Box.createVerticalStrut(45));
        Card bar=new Card(Color.WHITE,16); bar.setLayout(new GridBagLayout()); bar.setBorder(BorderFactory.createEmptyBorder(4,4,4,4));
        String[] titles={"Tất cả bạn bè","Đang online","Đã chặn"};
        for(int i=0;i<3;i++) {
            final Tab selected=Tab.values()[i]; tabCards[i]=new Card(Color.WHITE,12); tabCards[i].line=null; tabCards[i].setLayout(new BorderLayout());
            tabs[i]=new JButton(); tabs[i].setName("tab"+selected); tabs[i].setContentAreaFilled(false); tabs[i].setLayout(new BorderLayout(4,0)); tabs[i].setBorder(BorderFactory.createEmptyBorder(0,12,0,12)); tabs[i].setMinimumSize(new Dimension(0,0)); tabs[i].getAccessibleContext().setAccessibleName(titles[i]); tabs[i].setToolTipText(titles[i]);
            tabLabels[i]=label(titles[i],12,false,MUTED); if(i==1){tabLabels[i].setIcon(onlineDot());tabLabels[i].setIconTextGap(7);} if(i==2) { tabLabels[i].setIcon(icon(Kind.BLOCK,16,RED)); tabLabels[i].setIconTextGap(7); } tabs[i].add(tabLabels[i]);
            badges[i]=new Card(new Color(0xF5F2EF),22); badges[i].line=null; badges[i].setLayout(new GridBagLayout()); badges[i].setPreferredSize(new Dimension(28,22)); counts[i]=label("—",11,true,MUTED); badges[i].add(counts[i]);
            JPanel holder=new JPanel(new GridBagLayout()); holder.setOpaque(false); holder.add(badges[i]); tabs[i].add(holder,BorderLayout.EAST);
            tabs[i].addActionListener(e -> { if(writing||loading||reconnecting)return; tab=selected; message=null; failedTarget=-1; query.setText(""); updateState(); refreshView(false); });
            tabCards[i].add(tabs[i]); GridBagConstraints c=new GridBagConstraints(); c.gridx=i; c.weightx=1; c.weighty=1; c.fill=GridBagConstraints.BOTH; bar.add(tabCards[i],c);
        }
        refresh.setIcon(icon(Kind.REFRESH,18,LINK)); refresh.setToolTipText("Làm mới danh sách"); refresh.getAccessibleContext().setAccessibleName("Làm mới danh sách"); refresh.setPreferredSize(new Dimension(38,38));
        GridBagConstraints c=new GridBagConstraints(); c.gridx=3; c.fill=GridBagConstraints.BOTH; c.insets=new Insets(0,12,0,2); bar.add(refresh,c); row(top,bar,48); top.add(Box.createVerticalStrut(18));
        searchShell.setLayout(new BorderLayout(12,0)); searchShell.setBorder(BorderFactory.createEmptyBorder(1,14,1,10)); searchShell.add(new JLabel(icon(Kind.SEARCH,19,MUTED)),BorderLayout.WEST);
        query.setName("friendSearch"); query.setBorder(BorderFactory.createEmptyBorder()); query.setFont(AppFont.regular(13)); query.setForeground(INK); query.getAccessibleContext().setAccessibleName("Tìm theo tên"); query.putClientProperty(FlatClientProperties.STYLE,"background: #FFFFFF"); searchShell.add(query);
        clear.setIcon(icon(Kind.CLOSE,16,MUTED)); clear.putClientProperty("friend.borderless",true); clear.setToolTipText("Xóa bộ lọc"); clear.setPreferredSize(new Dimension(24,30)); searchShell.add(clear,BorderLayout.EAST);
        row(top,searchShell,46); top.add(Box.createVerticalStrut(12)); top.add(notice); row(top,summary,22); top.add(Box.createVerticalStrut(14)); page.add(top,BorderLayout.NORTH); page.add(listSlot); return page;
    }

    private List<Person> visiblePeople() {
        if(data==null)return List.of(); List<Person> source=tab==Tab.BLOCKED?data.blocked():data.friends();
        if(tab==Tab.ONLINE)source=source.stream().filter(Person::online).toList(); return FriendBUS.filter(source,query.getText());
    }
    private void refreshView(boolean keepScroll) {
        int oldY=keepScroll&&listScroll!=null?listScroll.getVerticalScrollBar().getValue():0;
        int online=data==null?0:(int)data.friends().stream().filter(Person::online).count();
        int[] sizes=data==null?new int[]{0,0,0}:new int[]{data.friends().size(),online,data.blocked().size()};
        for(int i=0;i<3;i++) {
            boolean selected=tab.ordinal()==i; tabCards[i].fill=selected?new Color(0xFCF0E7):Color.WHITE; badges[i].fill=selected?new Color(0xF4CBB0):new Color(0xF5F2EF);
            counts[i].setText(data==null||i==1&&stale?"—":String.valueOf(sizes[i])); counts[i].setForeground(selected?LINK:MUTED); tabLabels[i].setForeground(selected?LINK:MUTED); tabLabels[i].setFont(selected?AppFont.bold(12):AppFont.regular(12)); tabs[i].setEnabled(!writing&&!loading&&!reconnecting);
        }
        query.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT,tab==Tab.BLOCKED?"Tìm theo tên người đã chặn":"Tìm theo tên bạn bè"); query.setEnabled(!loading&&!writing); clear.setVisible(!query.getText().isEmpty()); clear.setEnabled(!writing); refresh.setEnabled(!busy());
        incoming.setText(data!=null&&data.incoming()>0?String.valueOf(data.incoming()):""); notice.removeAll();
        if(stale||message!=null) {
            String content=stale?(reconnecting?"Đang kết nối lại. Trạng thái online đang chờ cập nhật.":"Đã mất kết nối. Trạng thái online đang chờ cập nhật."):message;
            boolean alreadyBlocked=message!=null&&message.contains("đã có trong danh sách chặn");
            Card banner=new Card(stale||alreadyBlocked?new Color(0xFCF0E7):successMessage?new Color(0xF0F8F3):new Color(0xFEF3F2),14); banner.line=null; banner.setLayout(new BorderLayout(10,0)); banner.setBorder(BorderFactory.createEmptyBorder(5,12,5,8));
            Color ink=successMessage&&!stale?GREEN:stale||alreadyBlocked?LINK:RED; banner.add(new JLabel(icon(successMessage&&!stale?Kind.CHECK:Kind.WARNING,17,ink)),BorderLayout.WEST);
            JLabel text=label(content,11,false,ink); text.setToolTipText(content); banner.add(text);
            if(stale) { JButton retry=button(reconnecting?"Đang kết nối...":"Kết nối lại","reconnectFriends",reconnecting,()->reload(true)); retry.setPreferredSize(new Dimension(168,32)); retry.setEnabled(!busy()); banner.add(retry,BorderLayout.EAST); }
            row(notice,banner,44); notice.add(Box.createVerticalStrut(10));
        }
        List<Person> visible=visiblePeople();
        String description=tab==Tab.BLOCKED?sizes[2]+" người dùng đã chặn":tab==Tab.ONLINE?online+" người bạn đang online":sizes[0]+" người bạn · "+online+" đang online";
        if(!query.getText().isBlank())description=visible.size()+" kết quả cho “"+query.getText().trim()+"”";
        if(loading)description="Đang tải danh sách..."; else if(data==null)description="Danh sách chưa tải được"; else if(reconnecting)description="Đang kết nối lại..."; else if(stale)description=sizes[0]+" người bạn · Đang chờ cập nhật";
        summary.setText(description); summary.setToolTipText(description); listSlot.removeAll(); listScroll=null;
        if(loading)addList(skeleton(),288); else if(data==null)addList(emptyCard(true,false),288); else if(visible.isEmpty())addList(emptyCard(false,!query.getText().isBlank()),288);
        else {
            JPanel rows=column(); int rowHeight=visible.size()>4||stale||message!=null?66:72;
            for(int i=0;i<visible.size();i++)row(rows,personRow(visible.get(i),i),rowHeight);
            Card card=new Card(Color.WHITE,18); card.setLayout(new BorderLayout()); card.setBorder(BorderFactory.createEmptyBorder(1,16,1,8));
            listScroll=new JScrollPane(rows,JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,JScrollPane.HORIZONTAL_SCROLLBAR_NEVER); listScroll.setName("friendListScroll"); listScroll.setBorder(BorderFactory.createEmptyBorder()); listScroll.getViewport().setBackground(Color.WHITE); listScroll.getVerticalScrollBar().setUnitIncrement(24); card.add(listScroll); addList(card,Math.min(330,visible.size()*rowHeight+2));
        }
        if(keepScroll&&listScroll!=null) { JScrollPane current=listScroll; SwingUtilities.invokeLater(()->current.getVerticalScrollBar().setValue(oldY)); }
        revalidate(); repaint();
    }
    private void addList(JComponent component,int height) {
        component.setAlignmentX(LEFT_ALIGNMENT); component.setPreferredSize(new Dimension(1,height)); component.setMinimumSize(new Dimension(0,0)); component.setMaximumSize(new Dimension(Integer.MAX_VALUE,height)); listSlot.add(component); listSlot.add(Box.createVerticalGlue());
    }
    private JPanel personRow(Person person,int index) {
        JPanel panel=new JPanel(new GridBagLayout()); panel.setOpaque(false); panel.setName("friendRow_"+person.id()); panel.setBorder(BorderFactory.createMatteBorder(0,0,1,0,new Color(0xF3EEEB)));
        GridBagConstraints c=new GridBagConstraints(); c.anchor=GridBagConstraints.WEST; c.insets=new Insets(8,0,8,16); panel.add(avatar(person.name(),44,Math.floorMod(Long.hashCode(person.id())-101,6)),c);
        JPanel text=column(); JLabel name=label(person.name(),13,true,INK); name.setToolTipText(person.name()); row(text,name,24); JLabel username=label("@"+person.username(),11,false,MUTED); username.setToolTipText(username.getText()); row(text,username,20);
        c.gridx=1; c.weightx=1; c.fill=GridBagConstraints.HORIZONTAL; panel.add(text,c);
        String status=tab==Tab.BLOCKED?"Đã chặn":stale?"Chờ cập nhật":person.online()?"Đang online":"Offline";
        JLabel presence=label((tab==Tab.BLOCKED?"":"●  ")+status,11,false,tab==Tab.BLOCKED?RED:!stale&&person.online()?GREEN:MUTED); presence.setName("presence_"+person.id()); presence.setToolTipText(status); presence.setPreferredSize(new Dimension(94,24));
        if(tab==Tab.BLOCKED) { presence.setIcon(icon(Kind.BLOCK,16,RED)); presence.setIconTextGap(8); }
        c.gridx=2; c.weightx=0; c.fill=GridBagConstraints.NONE; panel.add(presence,c);
        boolean blocked=tab==Tab.BLOCKED,working=writing&&pendingTarget!=null&&pendingTarget.id()==person.id();
        JButton primary=button(blocked?working?"Đang bỏ chặn...":failedTarget==person.id()?"Thử lại":"Bỏ chặn":"Trò chuyện",(blocked?"unblock_":"chat_")+person.id(),!blocked||working,()->{if(blocked)showConfirmation(person,Action.UNBLOCK);else openChat(person);});
        if(!blocked||working)primary.setIcon(icon(working?Kind.REFRESH:Kind.CHAT,16,LINK)); primary.setIconTextGap(10); primary.setPreferredSize(new Dimension(blocked?176:150,38)); primary.setEnabled(!writing);
        c.gridx=3; c.insets=new Insets(8,0,8,blocked?8:20); panel.add(primary,c);
        if(!blocked) { JButton more=button("","friendMore_"+person.id(),false,()->{}); more.setIcon(icon(Kind.MORE,16,MUTED)); more.setToolTipText("Thao tác với "+person.name()); more.setPreferredSize(new Dimension(36,36)); more.setEnabled(!writing); more.addActionListener(e->showMenu(person,more)); c.gridx=4; c.insets=new Insets(8,0,8,8); panel.add(more,c); }
        return panel;
    }
    private JComponent skeleton() {
        Card card=new Card(Color.WHITE,18); card.setLayout(new GridLayout(4,1)); card.setBorder(BorderFactory.createEmptyBorder(0,16,0,16));
        for(int i=0;i<4;i++) { JPanel item=new JPanel(new BorderLayout(16,0)); item.setOpaque(false); item.setBorder(BorderFactory.createEmptyBorder(14,0,14,50)); Card avatar=new Card(new Color(0xF0ECE8),44); avatar.line=null; avatar.setPreferredSize(new Dimension(44,44)); item.add(avatar,BorderLayout.WEST);
            JPanel lines=column(); for(int width:new int[]{176,116}) { Card line=new Card(new Color(0xF0ECE8),12); line.line=null; line.setAlignmentX(LEFT_ALIGNMENT); line.setMaximumSize(new Dimension(width,10)); line.setPreferredSize(new Dimension(width,10)); lines.add(line); lines.add(Box.createVerticalStrut(10)); } item.add(lines);
            Card action=new Card(new Color(0xF5F2EF),12); action.line=null; action.setPreferredSize(new Dimension(148,34)); item.add(action,BorderLayout.EAST); card.add(item); } return card;
    }
    private JComponent emptyCard(boolean error,boolean filtered) {
        Card card=new Card(SOFT,24); card.setLayout(new BorderLayout()); card.setBorder(BorderFactory.createEmptyBorder(44,24,16,24)); JPanel content=column();
        String title=error?(tab==Tab.BLOCKED?"Chưa tải được danh sách chặn":"Chưa tải được danh sách"):filtered?(tab==Tab.BLOCKED?"Không tìm thấy người phù hợp":"Không tìm thấy bạn phù hợp"):tab==Tab.BLOCKED?(state==FriendState.UNBLOCKED_LAST?"Danh sách chặn đang trống":"Chưa có người dùng bị chặn"):tab==Tab.ONLINE?"Chưa có bạn nào online":"Chưa có bạn bè";
        String hint=error?"Kiểm tra kết nối rồi thử lại.":filtered?(tab==Tab.BLOCKED?"Không có người đã chặn nào khớp với tên này.":tab==Tab.ONLINE?"Không có bạn đang online nào khớp với tên này.":"Chưa có tên nào trong danh sách khớp với bộ lọc."):tab==Tab.BLOCKED?"Những người bạn chặn sẽ xuất hiện tại đây.":tab==Tab.ONLINE?"Bạn có thể xem tất cả bạn bè và nhắn tin trước.":"Tìm một người quen và gửi lời mời kết bạn.";
        Card circle=new Card(error?new Color(0xFEF3F2):new Color(0xFCF0E7),60); circle.line=null; circle.setLayout(new GridBagLayout()); circle.setPreferredSize(new Dimension(60,60)); circle.add(new JLabel(icon(error?Kind.WARNING:tab==Tab.BLOCKED?Kind.BLOCK:Kind.USERS,26,error||tab==Tab.BLOCKED?RED:LINK)));
        JPanel center=new JPanel(new FlowLayout(FlowLayout.CENTER,0,0)); center.setOpaque(false); center.add(circle); row(content,center,60); content.add(Box.createVerticalStrut(16)); centeredText(content,title,20,true,30); centeredText(content,hint,12,false,24);
        if(filtered)centeredText(content,"Thử một tên khác hoặc xóa bộ lọc để xem lại.",12,false,22);
        if(error||filtered||tab==Tab.ONLINE) { content.add(Box.createVerticalStrut(26)); JButton retry=button(error?"Thử lại":filtered?"Xóa bộ lọc":"Xem tất cả bạn bè","friendEmptyAction",error,()->{if(error)reload(true);else{query.setText("");if(!filtered)tab=Tab.ALL;updateState();refreshView(false);}}); retry.setPreferredSize(new Dimension(232,44)); JPanel holder=new JPanel(new FlowLayout(FlowLayout.CENTER,0,0));holder.setOpaque(false);holder.add(retry);row(content,holder,44); } card.add(content,BorderLayout.NORTH);return card;
    }
    private void centeredText(JPanel panel,String text,int size,boolean bold,int height) { JLabel label=label(text,size,bold,bold?INK:MUTED);label.setHorizontalAlignment(SwingConstants.CENTER);label.setToolTipText(text);row(panel,label,height); }
    private void showMenu(Person person,JButton anchor) {
        if(busy())return; if(popup!=null)popup.setVisible(false); popup=new JPopupMenu(); popup.setName("friendActions");
        String[] titles={"Tạo nhóm","Hủy kết bạn","Chặn người dùng"}; Kind[] icons={Kind.USERS,Kind.USER,Kind.BLOCK};
        for(int i=0;i<3;i++) { final int index=i; JMenuItem item=new JMenuItem(titles[i],icon(icons[i],18,i==0?LINK:RED)); item.setName("friendAction"+i); item.setFont(AppFont.bold(12));item.setForeground(i==0?INK:RED);item.setPreferredSize(new Dimension(220,48));
            item.addActionListener(e->{if(index==0){if(owner()!=null&&!preview)owner().openFriendGroup();}else showConfirmation(person,index==1?Action.UNFRIEND:Action.BLOCK);});popup.add(item);if(i<2)popup.addSeparator(); }
        popup.show(anchor,anchor.getWidth()-220,anchor.getHeight()+2);
    }
    private void showPreviewMenu() {
        if(!isShowing()||data.friends().size()<2)return; Person person=data.friends().get(1); JButton anchor=findButton(base,"friendMore_"+person.id());if(anchor!=null)showMenu(person,anchor);
    }
    private static JButton findButton(Container root,String name) {
        for(Component component:root.getComponents()) { if(component instanceof JButton button&&name.equals(button.getName()))return button; if(component instanceof Container child){JButton found=findButton(child,name);if(found!=null)return found;} }return null;
    }
    private void openChat(Person person) {
        if(writing||owner()==null||preview)return;
        try { owner().openFriendChat(person.id()); } catch(IllegalArgumentException|IllegalStateException ex) {message=ex.getMessage();successMessage=false;refreshView(true);}
    }
    private void showConfirmation(Person person,Action requested) {
        showConfirmation(person,requested,false);
    }
    private void showConfirmation(Person person,Action requested,boolean failed) {
        if(writing||loading||closed)return; target=person; action=requested; if(popup!=null)popup.setVisible(false);
        JPanel layers=new JPanel();layers.setLayout(new OverlayLayout(layers));
        JPanel shade=new JPanel(new GridBagLayout()) { protected void paintComponent(Graphics g){g.setColor(new Color(0,0,0,60));g.fillRect(0,0,getWidth(),getHeight());} };
        shade.setName("friendConfirmationOverlay");shade.setOpaque(false);MouseAdapter block=new MouseAdapter(){};shade.addMouseListener(block);shade.addMouseMotionListener(block);shade.addMouseWheelListener(MouseWheelEvent::consume);shade.setFocusCycleRoot(true);shade.setFocusTraversalPolicy(new LayoutFocusTraversalPolicy());
        Card dialog=new Card(Color.WHITE,30);dialog.setName("friendConfirmation");dialog.setPreferredSize(new Dimension(560,292));dialog.setLayout(new BorderLayout(0,12));dialog.setBorder(BorderFactory.createEmptyBorder(22,24,28,24));
        if(requested!=Action.UNBLOCK) dialog=new ConfirmUnfriendBlockDialog(person,requested==Action.BLOCK,failed,this::cancelConfirmation,this::commitAction);
        String verb=requested==Action.UNBLOCK?"Bỏ chặn":requested==Action.BLOCK?"Chặn":"Hủy kết bạn với";
        if(requested==Action.UNBLOCK) { JPanel top=new JPanel(new BorderLayout());top.setOpaque(false);Card symbol=new Card(new Color(0xFEF3F2),48);symbol.line=null;symbol.setLayout(new GridBagLayout());symbol.setPreferredSize(new Dimension(48,48));symbol.add(new JLabel(icon(Kind.BLOCK,26,RED)));JPanel symbolHolder=new JPanel(new GridBagLayout());symbolHolder.setOpaque(false);symbolHolder.add(symbol);top.add(symbolHolder);top.add(Box.createHorizontalStrut(26),BorderLayout.WEST);JButton close=button("","closeFriendConfirmation",false,this::cancelConfirmation);close.putClientProperty("friend.borderless",true);close.setIcon(icon(Kind.CLOSE,16,MUTED));close.setPreferredSize(new Dimension(26,28));JPanel closeHolder=new JPanel(new BorderLayout());closeHolder.setOpaque(false);closeHolder.add(close,BorderLayout.NORTH);top.add(closeHolder,BorderLayout.EAST);dialog.add(top,BorderLayout.NORTH);
        JPanel content=column();centeredText(content,verb+" "+person.name()+"?",20,true,36);
        String[] hints=requested==Action.UNBLOCK?new String[]{"Người này có thể gửi lời mời kết bạn cho bạn.","Bỏ chặn không tự động khôi phục kết bạn."}:requested==Action.BLOCK?new String[]{"Quan hệ bạn bè và lời mời đang chờ sẽ được gỡ.","Bạn có thể bỏ chặn trong danh sách Đã chặn."}:new String[]{"Người này sẽ được gỡ khỏi danh sách bạn bè.","Các tin nhắn trước đó vẫn được giữ nguyên."};
        for(String hint:hints)centeredText(content,hint,12,false,24);dialog.add(content);
        JPanel actions=new JPanel(new GridLayout(1,2,44,0));actions.setOpaque(false);JButton cancel=button("Hủy","cancelFriendConfirmation",false,this::cancelConfirmation);cancel.setForeground(INK);actions.add(cancel);actions.add(button(requested==Action.UNFRIEND?"Hủy kết bạn":verb,"confirmFriendAction",true,this::commitAction));actions.setPreferredSize(new Dimension(0,44));dialog.add(actions,BorderLayout.SOUTH); }
        GridBagConstraints position=new GridBagConstraints();position.insets=new Insets(0,136,requested==Action.UNBLOCK?44:30,0);shade.add(dialog,position);
        removeAll();if(base.getParent()!=null)base.getParent().remove(base);layers.add(shade);layers.add(base);add(layers);
        JButton back=findButton(dialog,"cancelFriendConfirmation");JRootPane root=SwingUtilities.getRootPane(this);if(root!=null)root.setDefaultButton(back);
        shade.registerKeyboardAction(e->cancelConfirmation(),KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE,0),JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);if(back!=null)SwingUtilities.invokeLater(back::requestFocusInWindow);revalidate();repaint();if(requested==Action.UNBLOCK)state=FriendState.CONFIRM_UNBLOCK;
    }
    private void cancelConfirmation() {
        target=null;failedTarget=-1;removeAll();if(base.getParent()!=null)base.getParent().remove(base);add(base);JRootPane root=SwingUtilities.getRootPane(this);if(root!=null)root.setDefaultButton(null);updateState();refreshView(true);
        SwingUtilities.invokeLater(this::refreshFromEvent);
    }
    private void commitAction() {
        if(target==null||busy()||closed)return;Person person=target;Action requested=action;cancelConfirmation();pendingTarget=person;writing=true;message=null;
        if(requested==Action.UNBLOCK)state=FriendState.UNBLOCKING;
        pending=()->{
            if(preview) { List<Person> friends=data.friends(),blocked=data.blocked();if(requested==Action.UNBLOCK)blocked=blocked.stream().filter(p->p.id()!=person.id()).toList();else{friends=friends.stream().filter(p->p.id()!=person.id()).toList();if(requested==Action.BLOCK){blocked=new ArrayList<>(blocked);blocked.add(person);}}return new Snapshot(friends,blocked,data.incoming()); }
            if(requested==Action.UNBLOCK)return bus.unblock(user.getId(),person.id());return bus.changeRelationship(user.getId(),person.id(),requested==Action.BLOCK);
        };delay.start();refreshView(true);
    }
    public void reload(boolean foreground) {
        if(closed||worker!=null||delay.isRunning()||writing||target!=null)return;
        eventRefreshPending=false;
        if(preview){loading=false;stale=false;reconnecting=false;if(data==null)data=previewSnapshot(false);updateState();refreshView(true);return;}
        loading=data==null;reconnecting=stale&&foreground;if(foreground)message=null;pending=()->bus.load(user.getId());
        if(foreground){delay.start();refreshView(true);}else startWorker();
    }
    @Override public void addNotify(){
        super.addNotify();
        if(!preview&&session!=null&&presenceSubscription==null)presenceSubscription=vn.chat.user.net.ClientRuntime.listenPackets(event->{
            if(closed||!vn.chat.user.net.ClientRuntime.isCurrentSession(session))return;
            if(java.util.Set.of("USER_STATUS_CHANGED","FRIEND_UPDATED","USER_UPDATED").contains(event.name())){
                eventRefreshPending=true;refreshFromEvent();
            }
        });
    }
    private void refreshFromEvent(){
        if(eventRefreshPending&&!closed&&isShowing()&&!busy()&&target==null&&(popup==null||!popup.isVisible())){
            eventRefreshPending=false;reload(false);
        }
    }
    private void startWorker() {
        if(closed||pending==null)return;refresh.setEnabled(false);Callable<Snapshot> job=pending;pending=null;boolean wasWriting=writing;Person changed=pendingTarget;Action completed=action;
        worker=new SwingWorker<>() {
            protected Snapshot doInBackground() throws Exception{return job.call();}
            protected void done(){
                if(closed||isCancelled())return;Snapshot previous=data;boolean error=false;boolean wasBusy=loading||reconnecting||wasWriting;
                try{data=get();stale=false;failedTarget=-1;if(wasWriting){successMessage=true;message=completed==Action.BLOCK?"Đã chặn "+changed.name()+" và hủy kết bạn.":completed==Action.UNBLOCK?"Đã bỏ chặn "+changed.name()+".":"Đã hủy kết bạn với "+changed.name()+".";}}
                catch(InterruptedException ex){Thread.currentThread().interrupt();error=true;}
                catch(java.util.concurrent.ExecutionException|java.util.concurrent.CancellationException ex){error=true;
                    if(ex instanceof java.util.concurrent.ExecutionException execution && execution.getCause() instanceof FriendBUS.AlreadyBlockedException blocked) {
                        data=blocked.snapshot();tab=Tab.BLOCKED;query.setText("");message=changed.name()+" đã có trong danh sách chặn.";successMessage=false;failedTarget=-1;
                    } else if(wasWriting){successMessage=false;message=completed==Action.UNBLOCK?"Chưa thể bỏ chặn. Vui lòng thử lại.":"Chưa thể hoàn tất. Vui lòng thử lại.";failedTarget=changed.id();}else stale=data!=null;}
                finally{loading=false;reconnecting=false;writing=false;worker=null;pendingTarget=null;refresh.setEnabled(true);updateState();if(wasWriting&&completed==Action.UNBLOCK&&!error)state=data.blocked().isEmpty()?FriendState.UNBLOCKED_LAST:FriendState.UNBLOCKED;if(wasBusy||error||!java.util.Objects.equals(previous,data))refreshView(true);if(wasWriting&&error&&completed!=Action.UNBLOCK&&failedTarget>=0){message=null;showConfirmation(changed,completed,true);}SwingUtilities.invokeLater(FriendListPanel.this::refreshFromEvent);}
            }
        };worker.execute();
    }
    private void updateState() {
        if(target!=null){if(action==Action.UNBLOCK)state=FriendState.CONFIRM_UNBLOCK;return;}
        if(writing){state=FriendState.UNBLOCKING;return;}if(reconnecting){state=FriendState.RECONNECTING;return;}if(stale){state=FriendState.DISCONNECTED;return;}if(failedTarget>=0){state=FriendState.UNBLOCK_ERROR;return;}
        int offset=tab==Tab.ALL?0:tab==Tab.ONLINE?6:16;
        if(loading)state=FriendState.values()[offset+4];else if(data==null)state=FriendState.values()[offset+5];else if(!query.getText().isBlank())state=FriendState.values()[offset+(visiblePeople().isEmpty()?2:1)];else state=FriendState.values()[offset+(visiblePeople().isEmpty()?3:0)];
    }
    public void close(){closed=true;poll.stop();delay.stop();pending=null;if(worker!=null)worker.cancel(true);if(popup!=null)popup.setVisible(false);if(presenceSubscription!=null)try{presenceSubscription.close();}catch(Exception ignored){}presenceSubscription=null;}
    @Override public void removeNotify(){close();super.removeNotify();}
    private static Snapshot previewSnapshot(boolean longer) {
        List<Person> friends=new ArrayList<>(List.of(new Person(101,"Trần Thị Bích","tranthib",true),new Person(102,"Lê Quang Cường","lequangc",false),new Person(103,"Phạm Thị Dung","phamthid",true),new Person(104,"Hoàng Văn Em","hoangvane",false)));
        if(longer)friends.addAll(List.of(new Person(105,"Võ Thị Phượng","vothif",true),new Person(106,"Ngô Văn Hải","ngovanh",false),new Person(107,"Đỗ Thị Lan","dothil",true),new Person(108,"Phan Văn Khánh","phanvank",false)));
        return new Snapshot(friends,List.of(new Person(201,"Bùi Thị Hạnh","buithih",false),new Person(202,"Đặng Văn Giang","dangvang",false)),3);
    }
    private void configurePreview(FriendState initial) {
        state=initial;data=previewSnapshot(initial==FriendState.LONG_LIST);int code=initial.ordinal()+1;
        if(code>=7&&code<=12)tab=Tab.ONLINE;if(code>=17)tab=Tab.BLOCKED;
        if(code==2)query.setText("Thị");if(code==3||code==19)query.setText("Minh");if(code==8)query.setText("Bích");if(code==9)query.setText("Cường");if(code==18)query.setText("Hạnh");
        if(code==4)data=new Snapshot(List.of(),data.blocked(),3);if(code==10)data=new Snapshot(data.friends().stream().map(p->new Person(p.id(),p.name(),p.username(),false)).toList(),data.blocked(),3);
        if(code==20||code==27)data=new Snapshot(data.friends(),List.of(),3);if(code==5||code==11||code==21){loading=true;data=null;}if(code==6||code==12||code==22)data=null;
        stale=code==14||code==15;reconnecting=code==15;if(code==24){writing=true;pendingTarget=data.blocked().get(0);}if(code==25)data=new Snapshot(data.friends(),List.of(data.blocked().get(1)),3);
        if(code==25||code==27){message="Đã bỏ chặn Bùi Thị Hạnh.";successMessage=true;}if(code==26){message="Chưa thể bỏ chặn. Vui lòng thử lại.";failedTarget=201;}
    }
    private void configureU08Preview(U08State initial) {
        data=previewSnapshot(false);
        Person person=initial==U08State.UNFRIEND_SUCCESS?data.friends().get(1):data.friends().get(2);
        if(initial==U08State.UNFRIEND_SUCCESS || initial==U08State.BLOCK_SUCCESS || initial==U08State.ALREADY_BLOCKED) {
            List<Person> friends=data.friends().stream().filter(p->p.id()!=person.id()).toList();
            List<Person> blocked=new ArrayList<>(data.blocked());
            if(initial!=U08State.UNFRIEND_SUCCESS)blocked.add(person);
            data=new Snapshot(friends,blocked,data.incoming());
            message=initial==U08State.UNFRIEND_SUCCESS?"Đã hủy kết bạn với "+person.name()+".":
                    initial==U08State.BLOCK_SUCCESS?"Đã chặn "+person.name()+" và hủy kết bạn.":
                            person.name()+" đã có trong danh sách chặn.";
            successMessage=initial!=U08State.ALREADY_BLOCKED;
            if(initial==U08State.ALREADY_BLOCKED)tab=Tab.BLOCKED;
        }
        updateState();
    }
    private static final class Sidebar extends JPanel implements Scrollable {
        Sidebar(){setLayout(new BoxLayout(this,BoxLayout.Y_AXIS));}
        public Dimension getPreferredScrollableViewportSize(){return getPreferredSize();}
        public boolean getScrollableTracksViewportWidth(){return true;}
        public boolean getScrollableTracksViewportHeight(){return getParent()!=null&&getParent().getHeight()>=getPreferredSize().height;}
        public int getScrollableUnitIncrement(Rectangle r,int o,int d){return 20;}
        public int getScrollableBlockIncrement(Rectangle r,int o,int d){return Math.max(20,r.height-40);}
    }
}
