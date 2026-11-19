package vn.chat.user.gui.friend;

import com.formdev.flatlaf.FlatClientProperties;
import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.user.bus.FriendBUS;
import vn.chat.user.bus.FriendBUS.Invite;
import vn.chat.user.bus.FriendBUS.RequestSnapshot;
import vn.chat.user.navigation.MainFrame;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import static vn.chat.user.gui.friend.FriendUi.*;

/** U06 TV1: lời mời đang chờ, nhận/gửi, tìm kiếm và xử lý qua FriendBUS. */
public class FriendRequestPanel extends JPanel {
    private enum Tab { RECEIVED, SENT }
    private enum Action { ACCEPT, DECLINE, CANCEL }
    private final User user;
    private final FriendBUS bus;
    private final boolean preview;
    private final JPanel base = new JPanel(new BorderLayout()), side = column(), listSlot = column(), notice = column();
    private final JLabel sidebarCount = label("", 11, true, LINK), summary = label("", 12, true, INK);
    private final JTextField query = new JTextField();
    private final JButton clear = button("", "clearRequestSearch", false, () -> query.setText(""));
    private final JButton refresh = button("", "refreshRequests", false, () -> reload(true));
    private final JButton[] tabs = new JButton[2];
    private final JLabel[] counts = new JLabel[2], tabLabels = new JLabel[2];
    private final Card[] tabCards = new Card[2], badges = new Card[2];
    private final Card searchShell = new Card(Color.WHITE, 14);
    private Invite target, pendingTarget;
    private final Timer delay = new Timer(320, e -> startWorker());
    private final Timer poll = new Timer(2500, e -> { if (isShowing() && !busy() && target == null) reload(false); });
    private RequestSnapshot data;
    private SwingWorker<RequestSnapshot, Void> worker;
    private Callable<RequestSnapshot> pending;
    private Tab tab = Tab.RECEIVED;
    private RequestState state = RequestState.RECEIVED;
    private Action action = Action.ACCEPT;
    private JScrollPane sidebarScroll, listScroll;
    private boolean initialized, loading, writing, stale, closed, successMessage;
    private String message;

    public FriendRequestPanel(User user) { this(user, new FriendBUS(), null); }
    public FriendRequestPanel(User user, FriendBUS bus) { this(user, bus, null); }
    public FriendRequestPanel(User user, RequestState state) { this(user, new FriendBUS(), state); }
    private FriendRequestPanel(User user, FriendBUS bus, RequestState initial) {
        this.user = java.util.Objects.requireNonNull(user); this.bus = java.util.Objects.requireNonNull(bus); preview = initial != null;
        setName("U06Content"); setLayout(new BorderLayout()); setBackground(Color.WHITE);
        base.setBackground(Color.WHITE); base.add(buildSidebar(), BorderLayout.WEST); base.add(buildPage()); add(base);
        delay.setRepeats(false);
        if (preview) configurePreview(initial); else loading = true;
        query.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { render(false); }
            public void removeUpdate(DocumentEvent e) { render(false); }
            public void changedUpdate(DocumentEvent e) { render(false); }
        });
        query.addFocusListener(new FocusAdapter() {
            public void focusGained(FocusEvent e) { searchShell.line = LINK; searchShell.repaint(); }
            public void focusLost(FocusEvent e) { searchShell.line = LINE; searchShell.repaint(); }
        });
        addComponentListener(new ComponentAdapter() {
            public void componentResized(ComponentEvent e) {
                int width = getWidth() < 960 ? 232 : 272;
                if (sidebarScroll.getPreferredSize().width != width) { sidebarScroll.setPreferredSize(new Dimension(width, 0)); revalidate(); }
            }
        });
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) return;
            if (isShowing()) { if (!preview) { reload(!initialized); initialized = true; poll.start(); } }
            else poll.stop();
        });
        render(false);
        if (preview && (initial == RequestState.CONFIRM_DECLINE || initial == RequestState.CONFIRM_CANCEL)) {
            SwingUtilities.invokeLater(() -> showConfirmation(initial == RequestState.CONFIRM_CANCEL ? data.sent().get(0) : data.received().get(0),
                    initial == RequestState.CONFIRM_CANCEL ? Action.CANCEL : Action.DECLINE));
        }
    }
    public RequestState getRequestState() { return state; }
    public boolean isBusy() { return busy(); }
    private boolean busy() { return loading || writing || worker != null || delay.isRunning(); }
    private MainFrame owner() { return SwingUtilities.getWindowAncestor(this) instanceof MainFrame main ? main : null; }
    private void navigate(MainFrame.Screen screen) { if (!writing && owner() != null) owner().showScreen(screen); }

    private JComponent buildSidebar() {
        side.setOpaque(true); side.setBackground(PEACH); side.setBorder(BorderFactory.createEmptyBorder(36,20,36,20));
        Card brand = new Card(Color.WHITE,30); brand.line = null; brand.setLayout(new BorderLayout(8,0)); brand.setBorder(BorderFactory.createEmptyBorder(6,14,6,8));
        JLabel name = label("ChatMe",22,true,INK); name.setIcon(icon(Kind.CHAT,22,LINK)); name.setIconTextGap(10); brand.add(name); brand.add(new JLabel(chibi()),BorderLayout.EAST); row(side,brand,70);
        side.add(Box.createVerticalStrut(22)); row(side,label("KHÔNG GIAN CỦA BẠN",10,true,LINK),18); side.add(Box.createVerticalStrut(12));
        String[] titles = {"Trò chuyện","Bạn bè","Lời mời kết bạn","Tìm bạn mới"};
        Kind[] icons = {Kind.CHAT,Kind.USERS,Kind.MAIL,Kind.ADD};
        MainFrame.Screen[] screens = {MainFrame.Screen.CHAT,MainFrame.Screen.FRIENDS,MainFrame.Screen.REQUESTS,MainFrame.Screen.SEARCH};
        for (int i=0;i<4;i++) {
            final int index=i; Card card = new Card(i==2 ? Color.WHITE : new Color(0xF5CDAA),16); card.line=null; card.setLayout(new BorderLayout());
            JButton nav = new JButton(titles[i],icon(icons[i],18,LINK)); nav.setName("requestNav"+screens[i]); nav.setHorizontalAlignment(SwingConstants.LEFT); nav.setIconTextGap(12);
            nav.setContentAreaFilled(false); nav.setBorder(BorderFactory.createEmptyBorder(0,16,0,10)); nav.setFont(i==2?AppFont.bold(12):AppFont.regular(12)); nav.setForeground(i==2?LINK:INK);
            nav.addActionListener(e -> navigate(screens[index])); card.add(nav);
            if(i==2) { Card badge=new Card(new Color(0xFCF0E7),22);badge.line=null;badge.setLayout(new GridBagLayout());badge.setPreferredSize(new Dimension(22,22));badge.add(sidebarCount);JPanel holder=new JPanel(new GridBagLayout());holder.setOpaque(false);holder.setBorder(BorderFactory.createEmptyBorder(0,0,0,12));holder.add(badge);card.add(holder,BorderLayout.EAST); }
            row(side,card,46); if(i<3)side.add(Box.createVerticalStrut(12));
        }
        side.add(Box.createVerticalGlue()); side.add(Box.createVerticalStrut(20));
        Card account=new Card(new Color(0xFADDC7),24);account.line=null;account.setLayout(new BorderLayout(12,0));account.setBorder(BorderFactory.createEmptyBorder(10,12,10,12));
        String[] words=user.getFullName().trim().split("\\s+");Card actorAvatar=(Card)avatar(words[words.length-1]+(words.length>1?" "+words[0]:""),36,0);actorAvatar.fill=Color.WHITE;
        JPanel portrait=new JPanel(new GridBagLayout()){protected void paintChildren(Graphics g){super.paintChildren(g);if(user.isOnline()){g.setColor(GREEN);g.fillOval(27,(getHeight()+36)/2-9,9,9);}}};portrait.setOpaque(false);portrait.setPreferredSize(new Dimension(36,36));portrait.add(actorAvatar);account.add(portrait,BorderLayout.WEST);
        JPanel text=column();row(text,label(user.getFullName(),12,true,INK),22);row(text,label("@"+user.getUsername(),11,false,MUTED),18);account.add(text);
        JButton profile=new JButton(icon(Kind.DOWN,16,LINK));profile.setName("requestAccountMenu");profile.setBorder(BorderFactory.createEmptyBorder());profile.setContentAreaFilled(false);profile.setToolTipText("Tài khoản");
        profile.addActionListener(e->{JPopupMenu menu=new JPopupMenu();JMenuItem info=new JMenuItem("Hồ sơ cá nhân");info.addActionListener(a->navigate(MainFrame.Screen.PROFILE));menu.add(info);JMenuItem logout=new JMenuItem("Đăng xuất");logout.addActionListener(a->{if(owner()!=null)owner().confirmLogout();});menu.add(logout);menu.show(profile,-150,-menu.getPreferredSize().height);});account.add(profile,BorderLayout.EAST);row(side,account,64);
        sidebarScroll=new JScrollPane(side,JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);sidebarScroll.setName("requestSidebarScroll");sidebarScroll.setBorder(BorderFactory.createEmptyBorder());sidebarScroll.setPreferredSize(new Dimension(272,0));sidebarScroll.getVerticalScrollBar().setUnitIncrement(20);return sidebarScroll;
    }
    private JPanel buildPage() {
        JPanel page=new JPanel(new BorderLayout());page.setBackground(Color.WHITE);page.setBorder(BorderFactory.createEmptyBorder(36,40,64,48));
        JPanel top=column();row(top,label("Lời mời kết bạn",28,true,INK),40);top.add(Box.createVerticalStrut(45));
        Card bar=new Card(Color.WHITE,16);bar.setLayout(new GridBagLayout());bar.setBorder(BorderFactory.createEmptyBorder(4,4,4,4));
        String[] titles={"Lời mời đã nhận","Lời mời đã gửi"};
        for(int i=0;i<2;i++){
            final Tab selected=Tab.values()[i];tabCards[i]=new Card(Color.WHITE,12);tabCards[i].line=null;tabCards[i].setLayout(new BorderLayout());
            tabs[i]=new JButton();tabs[i].setName("requestTab"+selected);tabs[i].setContentAreaFilled(false);tabs[i].setLayout(new BorderLayout(4,0));tabs[i].setBorder(BorderFactory.createEmptyBorder(0,16,0,16));tabs[i].getAccessibleContext().setAccessibleName(titles[i]);
            tabLabels[i]=label(titles[i],12,false,MUTED);tabLabels[i].setIcon(icon(Kind.MAIL,16,i==0?LINK:MUTED));tabLabels[i].setIconTextGap(12);tabs[i].add(tabLabels[i]);
            badges[i]=new Card(new Color(0xF5F2EF),22);badges[i].line=null;badges[i].setLayout(new GridBagLayout());badges[i].setPreferredSize(new Dimension(30,22));counts[i]=label("—",11,true,MUTED);badges[i].add(counts[i]);
            JPanel holder=new JPanel(new GridBagLayout());holder.setOpaque(false);holder.add(badges[i]);tabs[i].add(holder,BorderLayout.EAST);
            tabs[i].addActionListener(e->{if(busy())return;tab=selected;message=null;query.setText("");render(false);});tabCards[i].add(tabs[i]);
            GridBagConstraints c=new GridBagConstraints();c.gridx=i;c.weightx=1;c.weighty=1;c.fill=GridBagConstraints.BOTH;bar.add(tabCards[i],c);
        }
        refresh.setIcon(icon(Kind.REFRESH,18,LINK));refresh.setToolTipText("Làm mới danh sách");refresh.setPreferredSize(new Dimension(38,38));GridBagConstraints c=new GridBagConstraints();c.gridx=2;c.fill=GridBagConstraints.BOTH;c.insets=new Insets(0,12,0,2);bar.add(refresh,c);row(top,bar,48);top.add(Box.createVerticalStrut(18));
        searchShell.setLayout(new BorderLayout(12,0));searchShell.setBorder(BorderFactory.createEmptyBorder(1,14,1,10));searchShell.add(new JLabel(icon(Kind.SEARCH,19,MUTED)),BorderLayout.WEST);
        query.setName("requestSearch");query.setBorder(BorderFactory.createEmptyBorder());query.setFont(AppFont.regular(13));query.setForeground(INK);query.putClientProperty(FlatClientProperties.STYLE,"background: #FFFFFF");searchShell.add(query);
        clear.setIcon(icon(Kind.CLOSE,16,MUTED));clear.putClientProperty("friend.borderless",true);clear.setToolTipText("Xóa bộ lọc");clear.setPreferredSize(new Dimension(24,30));searchShell.add(clear,BorderLayout.EAST);
        row(top,searchShell,46);top.add(Box.createVerticalStrut(12));top.add(notice);row(top,summary,22);top.add(Box.createVerticalStrut(14));page.add(top,BorderLayout.NORTH);page.add(listSlot);return page;
    }
    private List<Invite> visible() {
        if(data==null)return List.of();List<Invite> source=tab==Tab.RECEIVED?data.received():data.sent();String keyword=FriendBUS.normalize(query.getText());
        return source.stream().filter(invite->FriendBUS.normalize(invite.person().name()).contains(keyword)).toList();
    }
    private void render(boolean keepScroll) {
        int oldY=keepScroll&&listScroll!=null?listScroll.getVerticalScrollBar().getValue():0;
        int[] sizes=data==null?new int[]{0,0}:new int[]{data.received().size(),data.sent().size()};
        for(int i=0;i<2;i++){
            boolean selected=tab.ordinal()==i;tabCards[i].fill=selected?new Color(0xFCF0E7):Color.WHITE;badges[i].fill=selected?new Color(0xF4CBB0):new Color(0xF5F2EF);
            counts[i].setText(data==null?"—":String.valueOf(sizes[i]));counts[i].setForeground(selected?LINK:MUTED);tabLabels[i].setForeground(selected?LINK:MUTED);tabLabels[i].setFont(selected?AppFont.bold(12):AppFont.regular(12));tabs[i].setEnabled(!busy());
        }
        sidebarCount.setText(data==null?"—":String.valueOf(sizes[0]+sizes[1]));
        query.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT,tab==Tab.RECEIVED?"Tìm theo tên người gửi":"Tìm theo tên người nhận");query.setEnabled(!loading&&!writing);clear.setVisible(!query.getText().isEmpty());refresh.setEnabled(!busy());
        notice.removeAll();if(stale||message!=null){String content=stale?"Đã mất kết nối. Vui lòng kết nối lại để xử lý lời mời.":message;
            Card banner=new Card(stale?new Color(0xFCF0E7):successMessage?new Color(0xF0F8F3):new Color(0xFCF0E7),14);banner.line=null;banner.setLayout(new BorderLayout(10,0));banner.setBorder(BorderFactory.createEmptyBorder(5,12,5,8));Color color=successMessage&&!stale?GREEN:LINK;
            banner.add(new JLabel(icon(successMessage&&!stale?Kind.CHECK:Kind.WARNING,17,color)),BorderLayout.WEST);JLabel text=label(content,11,false,color);text.setToolTipText(content);banner.add(text);
            if(stale){JButton retry=button("Kết nối lại","reconnectRequests",false,()->{stale=false;reload(true);});retry.setPreferredSize(new Dimension(174,32));banner.add(retry,BorderLayout.EAST);}row(notice,banner,44);notice.add(Box.createVerticalStrut(10));}
        List<Invite> visible=visible();String description=sizes[tab.ordinal()]+" lời mời đã "+(tab==Tab.RECEIVED?"nhận":"gửi");
        if(!query.getText().isBlank())description=visible.size()+" kết quả cho “"+query.getText().trim()+"”";
        if(loading)description="Đang tải danh sách...";else if(data==null)description="Danh sách chưa tải được";
        summary.setText(description);listSlot.removeAll();listScroll=null;
        if(loading)addList(skeleton(),266);else if(data==null)addList(emptyCard(true,false),286);else if(visible.isEmpty())addList(emptyCard(false,!query.getText().isBlank()),message!=null?264:286);
        else {JPanel rows=column();for(int i=0;i<visible.size();i++)row(rows,inviteRow(visible.get(i),i),visible.size()>4?82:88);
            Card card=new Card(Color.WHITE,18);card.setLayout(new BorderLayout());card.setBorder(BorderFactory.createEmptyBorder(1,16,1,8));
            listScroll=new JScrollPane(rows,JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);listScroll.setName("requestListScroll");listScroll.setBorder(BorderFactory.createEmptyBorder());listScroll.getViewport().setBackground(Color.WHITE);listScroll.getVerticalScrollBar().setUnitIncrement(24);card.add(listScroll);addList(card,Math.min(330,visible.size()*(visible.size()>4?82:88)+2));}
        if(keepScroll&&listScroll!=null){JScrollPane current=listScroll;SwingUtilities.invokeLater(()->current.getVerticalScrollBar().setValue(oldY));}revalidate();repaint();
    }
    private void addList(JComponent component,int height){component.setAlignmentX(LEFT_ALIGNMENT);component.setPreferredSize(new Dimension(1,height));component.setMinimumSize(new Dimension(0,0));component.setMaximumSize(new Dimension(Integer.MAX_VALUE,height));listSlot.add(component);listSlot.add(Box.createVerticalGlue());}
    private JPanel inviteRow(Invite invite,int index){
        JPanel panel=new JPanel(new GridBagLayout());panel.setOpaque(false);panel.setName("requestRow_"+invite.id());panel.setBorder(BorderFactory.createMatteBorder(0,0,1,0,new Color(0xF3EEEB)));
        GridBagConstraints c=new GridBagConstraints();c.anchor=GridBagConstraints.WEST;c.insets=new Insets(8,0,8,16);panel.add(avatar(invite.person().name(),44,index+3),c);
        JPanel text=column();row(text,label(invite.person().name(),13,true,INK),23);row(text,label("@"+invite.person().username(),11,false,MUTED),20);
        String when=invite.createdAt().toLocalDate().equals(LocalDateTime.now().toLocalDate())?"Hôm nay":invite.createdAt().toLocalDate().equals(LocalDateTime.now().minusDays(1).toLocalDate())?"Hôm qua":invite.createdAt().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        row(text,label("Đã "+(tab==Tab.RECEIVED?"nhận":"gửi")+" · "+when+", "+invite.createdAt().format(DateTimeFormatter.ofPattern("HH:mm")),10,false,MUTED),20);
        c.gridx=1;c.weightx=1;c.fill=GridBagConstraints.HORIZONTAL;panel.add(text,c);
        if(tab==Tab.RECEIVED){JButton decline=button("Từ chối","declineRequest_"+invite.id(),false,()->showConfirmation(invite,Action.DECLINE));decline.setPreferredSize(new Dimension(116,38));decline.setEnabled(!stale&&!writing);c.gridx=2;c.weightx=0;c.fill=GridBagConstraints.NONE;c.insets=new Insets(8,0,8,12);panel.add(decline,c);
            JButton accept=button("Chấp nhận","acceptRequest_"+invite.id(),true,()->commit(invite,Action.ACCEPT));accept.setPreferredSize(new Dimension(126,38));accept.setEnabled(!stale&&!writing);c.gridx=3;c.insets=new Insets(8,0,8,10);panel.add(accept,c);
        }else{JButton cancel=button("Hủy lời mời","cancelRequest_"+invite.id(),false,()->showConfirmation(invite,Action.CANCEL));cancel.setPreferredSize(new Dimension(160,38));cancel.setIcon(icon(Kind.CLOSE,14,LINK));cancel.setIconTextGap(18);cancel.setEnabled(!stale&&!writing);c.gridx=2;c.weightx=0;c.fill=GridBagConstraints.NONE;c.insets=new Insets(8,0,8,10);panel.add(cancel,c);}return panel;
    }
    private JComponent skeleton(){Card card=new Card(Color.WHITE,18);card.setLayout(new GridLayout(3,1));card.setBorder(BorderFactory.createEmptyBorder(0,16,0,16));for(int i=0;i<3;i++){JPanel item=new JPanel(new BorderLayout(16,0));item.setOpaque(false);item.setBorder(BorderFactory.createEmptyBorder(14,0,14,0));Card face=new Card(new Color(0xF0ECE8),44);face.line=null;face.setPreferredSize(new Dimension(44,44));item.add(face,BorderLayout.WEST);JPanel lines=column();for(int width:new int[]{176,116,140}){Card line=new Card(new Color(0xF0ECE8),12);line.line=null;line.setAlignmentX(LEFT_ALIGNMENT);line.setMaximumSize(new Dimension(width,8));line.setPreferredSize(new Dimension(width,8));lines.add(line);lines.add(Box.createVerticalStrut(6));}item.add(lines);Card action=new Card(new Color(0xF5F2EF),12);action.line=null;action.setPreferredSize(new Dimension(160,38));item.add(action,BorderLayout.EAST);card.add(item);}return card;}
    private JComponent emptyCard(boolean error,boolean filtered){Card card=new Card(SOFT,24);card.setLayout(new BorderLayout());card.setBorder(BorderFactory.createEmptyBorder(38,24,16,24));JPanel content=column();
        Card circle=new Card(error?new Color(0xFEF3F2):new Color(0xFCF0E7),60);circle.line=null;circle.setLayout(new GridBagLayout());circle.setPreferredSize(new Dimension(60,60));circle.add(new JLabel(icon(error?Kind.WARNING:filtered?Kind.SEARCH:Kind.MAIL,26,error?RED:LINK)));
        JPanel center=new JPanel(new FlowLayout(FlowLayout.CENTER,0,0));center.setOpaque(false);center.add(circle);row(content,center,60);content.add(Box.createVerticalStrut(16));
        centered(content,error?"Chưa tải được lời mời":filtered?"Không tìm thấy lời mời phù hợp":"Chưa có lời mời đã "+(tab==Tab.RECEIVED?"nhận":"gửi"),20,true,32);
        if(error){centered(content,"Kiểm tra kết nối rồi thử lại.",12,false,24);content.add(Box.createVerticalStrut(26));JButton retry=button("Thử lại","retryRequests",true,()->reload(true));retry.setPreferredSize(new Dimension(232,44));JPanel holder=new JPanel(new FlowLayout(FlowLayout.CENTER,0,0));holder.setOpaque(false);holder.add(retry);row(content,holder,44);}card.add(content,BorderLayout.NORTH);return card;}
    private void centered(JPanel panel,String text,int size,boolean bold,int height){JLabel item=label(text,size,bold,bold?INK:MUTED);item.setHorizontalAlignment(SwingConstants.CENTER);row(panel,item,height);}
    private void showConfirmation(Invite invite,Action requested){if(busy()||stale)return;target=invite;action=requested;
        JPanel layers=new JPanel();layers.setLayout(new OverlayLayout(layers));JPanel shade=new JPanel(new GridBagLayout()){protected void paintComponent(Graphics g){g.setColor(new Color(0,0,0,60));g.fillRect(0,0,getWidth(),getHeight());}};shade.setName("requestConfirmationOverlay");shade.setOpaque(false);shade.setFocusCycleRoot(true);shade.setFocusTraversalPolicy(new LayoutFocusTraversalPolicy());MouseAdapter block=new MouseAdapter(){};shade.addMouseListener(block);shade.addMouseMotionListener(block);shade.addMouseWheelListener(MouseWheelEvent::consume);
        Card dialog=new Card(Color.WHITE,30);dialog.setName("requestConfirmation");dialog.setPreferredSize(new Dimension(560,292));dialog.setLayout(new BorderLayout(0,12));dialog.setBorder(BorderFactory.createEmptyBorder(22,24,28,24));
        JPanel top=new JPanel(new BorderLayout());top.setOpaque(false);Card symbol=new Card(new Color(0xFEF3F2),48);symbol.line=null;symbol.setLayout(new GridBagLayout());symbol.setPreferredSize(new Dimension(48,48));symbol.add(new JLabel(icon(Kind.CLOSE,26,RED)));JPanel symbolHolder=new JPanel(new GridBagLayout());symbolHolder.setOpaque(false);symbolHolder.add(symbol);top.add(symbolHolder);top.add(Box.createHorizontalStrut(26),BorderLayout.WEST);JButton close=button("","closeRequestConfirmation",false,this::closeConfirmation);close.putClientProperty("friend.borderless",true);close.setIcon(icon(Kind.CLOSE,16,MUTED));close.setPreferredSize(new Dimension(26,28));JPanel closeHolder=new JPanel(new BorderLayout());closeHolder.setOpaque(false);closeHolder.add(close,BorderLayout.NORTH);top.add(closeHolder,BorderLayout.EAST);dialog.add(top,BorderLayout.NORTH);
        JPanel content=column();centered(content,requested==Action.CANCEL?"Hủy lời mời kết bạn?":"Từ chối lời mời kết bạn?",20,true,36);
        centered(content,requested==Action.CANCEL?"Bạn muốn hủy lời mời đã gửi đến "+invite.person().name()+"?":"Bạn muốn từ chối lời mời từ "+invite.person().name()+"?",12,false,24);
        centered(content,requested==Action.CANCEL?"Người nhận sẽ không còn thấy lời mời này.":"Lời mời sẽ được xóa khỏi danh sách đã nhận.",12,false,24);dialog.add(content);
        JPanel actions=new JPanel(new GridLayout(1,2,44,0));actions.setOpaque(false);JButton back=button("Quay lại","backRequestConfirmation",false,this::closeConfirmation);back.setForeground(INK);actions.add(back);actions.add(button(requested==Action.CANCEL?"Hủy lời mời":"Từ chối","confirmRequestAction",true,()->commit(invite,requested)));actions.setPreferredSize(new Dimension(0,44));dialog.add(actions,BorderLayout.SOUTH);
        GridBagConstraints position=new GridBagConstraints();position.insets=new Insets(0,136,44,0);shade.add(dialog,position);removeAll();if(base.getParent()!=null)base.getParent().remove(base);layers.add(shade);layers.add(base);add(layers);
        JRootPane root=SwingUtilities.getRootPane(this);if(root!=null)root.setDefaultButton(back);shade.registerKeyboardAction(e->closeConfirmation(),KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE,0),JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);SwingUtilities.invokeLater(back::requestFocusInWindow);revalidate();repaint();state=requested==Action.CANCEL?RequestState.CONFIRM_CANCEL:RequestState.CONFIRM_DECLINE;
    }
    private void closeConfirmation(){target=null;removeAll();if(base.getParent()!=null)base.getParent().remove(base);add(base);JRootPane root=SwingUtilities.getRootPane(this);if(root!=null)root.setDefaultButton(null);render(true);}
    private void commit(Invite invite,Action requested){if(stale||loading||writing)return;if(target!=null)closeConfirmation();writing=true;pendingTarget=invite;action=requested;message=null;
        pending=()->{if(preview){List<Invite> received=new ArrayList<>(data.received()),sent=new ArrayList<>(data.sent());(requested==Action.CANCEL?sent:received).removeIf(r->r.id()==invite.id());return new RequestSnapshot(received,sent);}return requested==Action.CANCEL?bus.cancelRequest(user.getId(),invite.id()):bus.respond(user.getId(),invite.id(),requested==Action.ACCEPT);};delay.start();render(true);
    }
    public void reload(boolean foreground){if(closed||worker!=null||delay.isRunning()||writing||target!=null)return;if(preview){loading=false;stale=false;if(data==null)data=previewData(false,false);render(true);return;}loading=data==null;if(foreground)message=null;pending=()->bus.loadRequests(user.getId());if(foreground){delay.start();render(true);}else startWorker();}
    private void startWorker(){if(closed||pending==null)return;Callable<RequestSnapshot> job=pending;pending=null;boolean wasWriting=writing;Invite changed=pendingTarget;Action completed=action;worker=new SwingWorker<>(){
        protected RequestSnapshot doInBackground() throws Exception{return job.call();}
        protected void done(){if(closed||isCancelled())return;try{data=get();stale=false;if(wasWriting){successMessage=true;message=(completed==Action.ACCEPT?"Đã kết bạn với ":completed==Action.DECLINE?"Đã từ chối lời mời từ ":"Đã hủy lời mời gửi đến ")+changed.person().name()+".";}}
            catch(InterruptedException ex){Thread.currentThread().interrupt();}
            catch(Exception ex){if(wasWriting){successMessage=false;message="Lời mời này không còn khả dụng. Danh sách đã cập nhật.";try{data=bus.loadRequests(user.getId());}catch(Exception ignored){stale=data!=null;}}else stale=data!=null;}
            finally{worker=null;loading=false;writing=false;pendingTarget=null;render(true);}}};worker.execute();}
    private static RequestSnapshot previewData(boolean longReceived,boolean longSent){LocalDateTime today=LocalDateTime.now().withHour(9).withMinute(15);List<Invite> received=new ArrayList<>(List.of(
        new Invite(201,new FriendBUS.Person(9,"Đỗ Nam Khánh","donamk",false),today),new Invite(202,new FriendBUS.Person(10,"Mai Hoa Lan","maihoal",false),today.minusDays(1).withHour(20).withMinute(30))));
        List<Invite> sent=new ArrayList<>(List.of(new Invite(301,new FriendBUS.Person(11,"Đinh Văn Minh","dinhvanm",false),today.minusDays(1).withHour(15).withMinute(10))));
        String[] names={"Nguyễn Minh Anh","Trần Ngọc Hà","Lê Tuấn Hải","Phạm Thị Thu","Ngô Văn Phúc","Võ Thị Hương"};String[] handles={"minhanh_demo","ngochademo","tuanhai_demo","thithu_demo","vanphuc_demo","thihuong_demo"};
        if(longReceived)for(int i=0;i<6;i++)received.add(new Invite(203+i,new FriendBUS.Person(50+i,names[i],handles[i],false),today.minusDays(i+5)));
        if(longSent)for(int i=0;i<5;i++)sent.add(new Invite(302+i,new FriendBUS.Person(60+i,names[i],handles[i],false),today.minusDays(i+5)));
        return new RequestSnapshot(received,sent);
    }
    private void configurePreview(RequestState initial){state=initial;data=previewData(initial==RequestState.RECEIVED_LONG,initial==RequestState.SENT_LONG);
        if(initial==RequestState.SENT||initial==RequestState.SENT_FILTERED||initial==RequestState.SENT_NO_MATCH||initial==RequestState.SENT_EMPTY||initial==RequestState.SENT_LOADING||initial==RequestState.SENT_ERROR||initial==RequestState.CONFIRM_CANCEL||initial==RequestState.CANCELLED||initial==RequestState.SENT_LONG)tab=Tab.SENT;
        if(initial==RequestState.RECEIVED_FILTERED)query.setText("Khánh");if(initial==RequestState.RECEIVED_NO_MATCH)query.setText("Hải");if(initial==RequestState.SENT_FILTERED)query.setText("Minh");if(initial==RequestState.SENT_NO_MATCH)query.setText("Lan");
        if(initial==RequestState.RECEIVED_EMPTY||initial==RequestState.ACCEPTED_LAST||initial==RequestState.DECLINED_LAST)data=new RequestSnapshot(List.of(),data.sent());
        if(initial==RequestState.SENT_EMPTY||initial==RequestState.CANCELLED)data=new RequestSnapshot(data.received(),List.of());
        if(initial==RequestState.ACCEPTED||initial==RequestState.DECLINED||initial==RequestState.NO_LONGER_AVAILABLE)data=new RequestSnapshot(data.received().subList(1,2),data.sent());
        if(initial==RequestState.RECEIVED_LOADING||initial==RequestState.SENT_LOADING){data=null;loading=true;}if(initial==RequestState.RECEIVED_ERROR||initial==RequestState.SENT_ERROR)data=null;
        if(initial==RequestState.DISCONNECTED)stale=true;
        if(initial==RequestState.ACCEPTED||initial==RequestState.ACCEPTED_LAST){message="Đã kết bạn với Đỗ Nam Khánh.";successMessage=true;}
        if(initial==RequestState.DECLINED||initial==RequestState.DECLINED_LAST){message="Đã từ chối lời mời từ Đỗ Nam Khánh.";successMessage=true;}
        if(initial==RequestState.CANCELLED){message="Đã hủy lời mời gửi đến Đinh Văn Minh.";successMessage=true;}
        if(initial==RequestState.NO_LONGER_AVAILABLE){message="Lời mời này không còn khả dụng. Danh sách đã cập nhật.";successMessage=false;}
    }
    public void close(){closed=true;poll.stop();delay.stop();pending=null;if(worker!=null)worker.cancel(true);}
    @Override public void removeNotify(){close();super.removeNotify();}
}
