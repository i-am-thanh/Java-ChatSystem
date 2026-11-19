package vn.chat.user.gui.friend;

import com.formdev.flatlaf.FlatClientProperties;
import vn.chat.common.model.User;
import vn.chat.common.ui.AppFont;
import vn.chat.user.bus.FriendBUS;
import vn.chat.user.bus.FriendBUS.Person;
import vn.chat.user.bus.FriendBUS.Relation;
import vn.chat.user.bus.FriendBUS.SearchResult;
import vn.chat.user.navigation.MainFrame;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import static vn.chat.user.gui.friend.FriendUi.*;

/** U07 TV1: tìm username/email và xử lý quan hệ qua FriendBUS. */
public class UserSearchPanel extends JPanel {
    private enum Action { CANCEL, DECLINE, UNFRIEND, BLOCK }
    private final User user;
    private final FriendBUS bus;
    private final boolean preview;
    private final JPanel base = new JPanel(new BorderLayout()), side = column(), listSlot = column(), notice = column();
    private final JLabel sidebarCount = label("",11,true,LINK), summary = label("",12,true,INK), validation = label("",11,false,RED);
    private final JTextField query = new JTextField();
    private final Card searchShell = new Card(Color.WHITE,14);
    private final JButton clear = button("","clearUserSearch",false,this::clearSearch);
    private final JButton submit = button("Tìm kiếm","submitUserSearch",true,this::search);
    private final Timer delay = new Timer(350,e->startWorker());
    private JScrollPane sidebarScroll, listScroll;
    private SwingWorker<List<SearchResult>,Void> worker;
    private Callable<List<SearchResult>> pending;
    private List<SearchResult> results;
    private SearchResult target, pendingTarget;
    private Action action;
    private SearchState state = SearchState.START;
    private String message, lastQuery = "";
    private String pendingVerb;
    private boolean searching, writing, unavailable, closed, successMessage;
    private JPopupMenu popup;

    public UserSearchPanel(User user) { this(user,new FriendBUS(),null); }
    public UserSearchPanel(User user,FriendBUS bus) { this(user,bus,null); }
    public UserSearchPanel(User user,SearchState state) { this(user,new FriendBUS(),state); }
    private UserSearchPanel(User user,FriendBUS bus,SearchState initial) {
        this.user=java.util.Objects.requireNonNull(user);this.bus=java.util.Objects.requireNonNull(bus);preview=initial!=null;
        setName("U07Content");setLayout(new BorderLayout());setBackground(Color.WHITE);
        base.setBackground(Color.WHITE);base.add(buildSidebar(),BorderLayout.WEST);base.add(buildPage());add(base);
        delay.setRepeats(false);if(preview)configurePreview(initial);else updateSidebarCount();
        query.getDocument().addDocumentListener(new DocumentListener(){
            public void insertUpdate(DocumentEvent e){changed();}public void removeUpdate(DocumentEvent e){changed();}public void changedUpdate(DocumentEvent e){changed();}
            private void changed(){validation.setText("");if(!query.getText().equals(lastQuery)&&!searching){results=null;unavailable=false;message=null;}render(false);}
        });
        query.addFocusListener(new FocusAdapter(){public void focusGained(FocusEvent e){searchShell.line=LINK;searchShell.repaint();}public void focusLost(FocusEvent e){searchShell.line=LINE;searchShell.repaint();}});
        addComponentListener(new ComponentAdapter(){public void componentResized(ComponentEvent e){int width=getWidth()<960?232:272;if(sidebarScroll.getPreferredSize().width!=width){sidebarScroll.setPreferredSize(new Dimension(width,0));revalidate();}}});
        addHierarchyListener(e->{if((e.getChangeFlags()&HierarchyEvent.SHOWING_CHANGED)==0)return;if(isShowing()){if(preview&&state==SearchState.FRIEND_MENU)SwingUtilities.invokeLater(this::showPreviewMenu);else if(!preview)updateSidebarCount();}else if(popup!=null)popup.setVisible(false);});
        render(false);
        if(preview&&(initial==SearchState.CONFIRM_CANCEL||initial==SearchState.CONFIRM_DECLINE))SwingUtilities.invokeLater(()->showConfirmation(results.get(0),initial==SearchState.CONFIRM_CANCEL?Action.CANCEL:Action.DECLINE));
    }
    public SearchState getSearchState(){return state;}
    public boolean isBusy(){return searching||writing||worker!=null||delay.isRunning();}
    private MainFrame owner(){return SwingUtilities.getWindowAncestor(this) instanceof MainFrame main?main:null;}
    private void navigate(MainFrame.Screen screen){if(!isBusy()&&owner()!=null)owner().showScreen(screen);}
    private void updateSidebarCount(){try{var snapshot=bus.loadRequests(user.getId());sidebarCount.setText(String.valueOf(snapshot.received().size()+snapshot.sent().size()));}catch(RuntimeException ex){sidebarCount.setText("—");}}

    private JComponent buildSidebar(){
        side.setOpaque(true);side.setBackground(PEACH);side.setBorder(BorderFactory.createEmptyBorder(36,20,36,20));
        Card brand=new Card(Color.WHITE,30);brand.line=null;brand.setLayout(new BorderLayout(8,0));brand.setBorder(BorderFactory.createEmptyBorder(6,14,6,8));
        JLabel name=label("ChatMe",22,true,INK);name.setIcon(icon(Kind.CHAT,22,LINK));name.setIconTextGap(10);brand.add(name);brand.add(new JLabel(chibi()),BorderLayout.EAST);row(side,brand,70);
        side.add(Box.createVerticalStrut(22));row(side,label("KHÔNG GIAN CỦA BẠN",10,true,LINK),18);side.add(Box.createVerticalStrut(12));
        String[] titles={"Trò chuyện","Bạn bè","Lời mời kết bạn","Tìm bạn mới"};Kind[] icons={Kind.CHAT,Kind.USERS,Kind.MAIL,Kind.ADD};
        MainFrame.Screen[] screens={MainFrame.Screen.CHAT,MainFrame.Screen.FRIENDS,MainFrame.Screen.REQUESTS,MainFrame.Screen.SEARCH};
        for(int i=0;i<4;i++){final int index=i;Card card=new Card(i==3?Color.WHITE:new Color(0xF5CDAA),16);card.line=null;card.setLayout(new BorderLayout());
            JButton nav=new JButton(titles[i],icon(icons[i],18,LINK));nav.setName("searchNav"+screens[i]);nav.setHorizontalAlignment(SwingConstants.LEFT);nav.setIconTextGap(12);nav.setContentAreaFilled(false);nav.setBorder(BorderFactory.createEmptyBorder(0,16,0,10));nav.setFont(i==3?AppFont.bold(12):AppFont.regular(12));nav.setForeground(i==3?LINK:INK);nav.addActionListener(e->navigate(screens[index]));card.add(nav);
            if(i==2){Card badge=new Card(Color.WHITE,22);badge.line=null;badge.setLayout(new GridBagLayout());badge.setPreferredSize(new Dimension(22,22));badge.add(sidebarCount);JPanel holder=new JPanel(new GridBagLayout());holder.setOpaque(false);holder.setBorder(BorderFactory.createEmptyBorder(0,0,0,12));holder.add(badge);card.add(holder,BorderLayout.EAST);}row(side,card,46);if(i<3)side.add(Box.createVerticalStrut(12));}
        side.add(Box.createVerticalGlue());side.add(Box.createVerticalStrut(20));
        Card account=new Card(new Color(0xFADDC7),24);account.line=null;account.setLayout(new BorderLayout(12,0));account.setBorder(BorderFactory.createEmptyBorder(10,12,10,12));
        String[] words=user.getFullName().trim().split("\\s+");Card actorAvatar=(Card)avatar(words[words.length-1]+(words.length>1?" "+words[0]:""),36,0);actorAvatar.fill=Color.WHITE;
        JPanel portrait=new JPanel(new GridBagLayout()){protected void paintChildren(Graphics g){super.paintChildren(g);if(user.isOnline()){g.setColor(GREEN);g.fillOval(27,(getHeight()+36)/2-9,9,9);}}};portrait.setOpaque(false);portrait.setPreferredSize(new Dimension(36,36));portrait.add(actorAvatar);account.add(portrait,BorderLayout.WEST);
        JPanel accountText=column();row(accountText,label(user.getFullName(),12,true,INK),22);row(accountText,label("@"+user.getUsername(),11,false,MUTED),18);account.add(accountText);
        JButton profile=new JButton(icon(Kind.DOWN,16,LINK));profile.setName("searchAccountMenu");profile.setBorder(BorderFactory.createEmptyBorder());profile.setContentAreaFilled(false);profile.setToolTipText("Tài khoản");profile.addActionListener(e->{JPopupMenu menu=new JPopupMenu();JMenuItem info=new JMenuItem("Hồ sơ cá nhân");info.addActionListener(a->navigate(MainFrame.Screen.PROFILE));menu.add(info);JMenuItem logout=new JMenuItem("Đăng xuất");logout.addActionListener(a->{if(owner()!=null)owner().confirmLogout();});menu.add(logout);menu.show(profile,-150,-menu.getPreferredSize().height);});account.add(profile,BorderLayout.EAST);row(side,account,64);
        sidebarScroll=new JScrollPane(side,JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);sidebarScroll.setName("searchSidebarScroll");sidebarScroll.setBorder(BorderFactory.createEmptyBorder());sidebarScroll.setPreferredSize(new Dimension(272,0));sidebarScroll.getVerticalScrollBar().setUnitIncrement(20);return sidebarScroll;
    }
    private JPanel buildPage(){
        JPanel page=new JPanel(new BorderLayout());page.setBackground(Color.WHITE);page.setBorder(BorderFactory.createEmptyBorder(36,40,64,48));JPanel top=column();row(top,label("Tìm bạn mới",28,true,INK),40);top.add(Box.createVerticalStrut(45));
        JPanel searchBar=new JPanel(new BorderLayout(16,0));searchBar.setOpaque(false);searchShell.setLayout(new BorderLayout(12,0));searchShell.setBorder(BorderFactory.createEmptyBorder(1,14,1,10));searchShell.add(new JLabel(icon(Kind.SEARCH,19,MUTED)),BorderLayout.WEST);
        query.setName("userSearchQuery");query.setBorder(BorderFactory.createEmptyBorder());query.setFont(AppFont.regular(13));query.setForeground(INK);query.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT,"Nhập username hoặc email");query.putClientProperty(FlatClientProperties.STYLE,"background: #FFFFFF");query.addActionListener(e->search());searchShell.add(query);
        clear.setIcon(icon(Kind.CLOSE,16,MUTED));clear.putClientProperty("friend.borderless",true);clear.setPreferredSize(new Dimension(24,30));clear.setToolTipText("Xóa nội dung");searchShell.add(clear,BorderLayout.EAST);searchBar.add(searchShell);submit.setPreferredSize(new Dimension(158,44));searchBar.add(submit,BorderLayout.EAST);row(top,searchBar,44);
        top.add(Box.createVerticalStrut(12));row(top,validation,22);top.add(notice);row(top,summary,22);top.add(Box.createVerticalStrut(14));page.add(top,BorderLayout.NORTH);page.add(listSlot);return page;
    }
    private void clearSearch(){query.setText("");lastQuery="";results=null;message=null;unavailable=false;validation.setText("");render(false);query.requestFocusInWindow();}
    private void search(){if(isBusy()||target!=null)return;String term=query.getText().trim();
        if(term.isEmpty()){validation.setText("Nhập username hoặc email để tìm kiếm.");state=SearchState.EMPTY_QUERY;render(false);query.requestFocusInWindow();return;}
        if(term.contains("@")&&!term.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")){validation.setText("Email chưa đúng định dạng. Ví dụ: ban@gmail.com.");state=SearchState.INVALID_EMAIL;render(false);query.requestFocusInWindow();return;}
        validation.setText("");message=null;unavailable=false;lastQuery=term;results=null;searching=true;state=SearchState.SEARCHING;
        pending=()->preview?previewResults(term):bus.searchUsers(user.getId(),term);delay.start();render(false);
    }
    private void startWorker(){if(closed||pending==null)return;Callable<List<SearchResult>> job=pending;pending=null;boolean wasWriting=writing;SearchResult changed=pendingTarget;Action doneAction=action;String doneVerb=pendingVerb;
        worker=new SwingWorker<>(){protected List<SearchResult> doInBackground()throws Exception{return job.call();}
            protected void done(){if(closed||isCancelled())return;try{results=get();if(wasWriting){successMessage=true;message=doneAction==null?doneVerb+changed.person().name()+".":switch(doneAction){case CANCEL->"Đã hủy lời mời gửi đến "+changed.person().name()+".";case DECLINE->"Đã từ chối lời mời từ "+changed.person().name()+".";case UNFRIEND->"Đã hủy kết bạn với "+changed.person().name()+".";case BLOCK->"Đã chặn "+changed.person().name()+".";};}}
                catch(Exception ex){if(wasWriting){unavailable=true;successMessage=false;message="Không thể xử lý tài khoản này. Hãy tìm lại.";results=List.of();}else{results=null;state=SearchState.ERROR;}}
                finally{searching=false;writing=false;worker=null;pendingTarget=null;pendingVerb=null;updateSidebarCount();render(true);}}};worker.execute();
    }
    private void commit(SearchResult person,Action requested){if(isBusy()||closed)return;if(target!=null)closeConfirmation();writing=true;pendingTarget=person;action=requested;message=null;
        pending=()->{if(preview){List<SearchResult> next=new ArrayList<>(results);next.removeIf(r->r.person().id()==person.person().id());return next;}
            switch(requested){case CANCEL->bus.cancelRequest(user.getId(),person.requestId());case DECLINE->bus.respond(user.getId(),person.requestId(),false);case UNFRIEND,BLOCK->{if(!bus.unfriendOrBlock(user.getId(),person.person().id(),requested==Action.BLOCK))throw new IllegalStateException("Không thể cập nhật quan hệ.");}}
            return bus.searchUsers(user.getId(),lastQuery);};delay.start();render(true);
    }
    private void send(SearchResult person){if(isBusy()||closed)return;writing=true;pendingTarget=person;action=null;pendingVerb="Đã gửi lời mời đến ";message=null;
        pending=()->{if(preview){return results.stream().map(r->r.person().id()==person.person().id()?new SearchResult(r.person(),Relation.SENT,999):r).toList();}
            if(!bus.sendFriendRequest(user.getId(),person.person().id()))throw new IllegalStateException("Không thể gửi lời mời.");return bus.searchUsers(user.getId(),lastQuery);};delay.start();render(true);
    }
    private void render(boolean keepScroll){
        int oldY=keepScroll&&listScroll!=null?listScroll.getVerticalScrollBar().getValue():0;boolean invalid=!validation.getText().isEmpty();searchShell.line=invalid?RED:query.hasFocus()||!query.getText().isBlank()?LINK:LINE;searchShell.repaint();clear.setVisible(!query.getText().isEmpty());query.setEnabled(!isBusy());submit.setEnabled(!isBusy());submit.setText(searching?"Đang tìm...":"Tìm kiếm");submit.setIcon(searching?icon(Kind.REFRESH,18,INK):null);
        validation.setVisible(invalid);notice.removeAll();if(message!=null){Card banner=new Card(successMessage?new Color(0xF0F8F3):new Color(0xFCF0E7),14);banner.line=null;banner.setLayout(new BorderLayout(10,0));banner.setBorder(BorderFactory.createEmptyBorder(5,12,5,8));Color color=successMessage?GREEN:LINK;banner.add(new JLabel(icon(successMessage?Kind.CHECK:Kind.WARNING,17,color)),BorderLayout.WEST);banner.add(label(message,11,false,color));row(notice,banner,44);notice.add(Box.createVerticalStrut(10));}
        summary.setVisible(!invalid);summary.setText(searching?"Đang tìm người dùng...":state==SearchState.ERROR?"Tìm kiếm chưa hoàn tất":unavailable?"Kết quả đã cập nhật":results!=null?results.size()+" người dùng phù hợp":"");
        listSlot.removeAll();listScroll=null;if(searching)addList(skeleton(),248);else if(state==SearchState.ERROR)addList(emptyCard("Chưa thể tìm kiếm",true),286);else if(unavailable)addList(emptyCard("Kết quả không còn khả dụng",false),273);else if(results==null)addList(emptyCard("Tìm người bạn muốn kết nối",false),273);else if(results.isEmpty())addList(emptyCard("Không tìm thấy người dùng",false),273);
        else{JPanel rows=column();for(int i=0;i<results.size();i++)row(rows,resultRow(results.get(i),i),82);Card card=new Card(Color.WHITE,18);card.setLayout(new BorderLayout());card.setBorder(BorderFactory.createEmptyBorder(1,16,1,8));listScroll=new JScrollPane(rows,JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);listScroll.setName("searchResultScroll");listScroll.setBorder(BorderFactory.createEmptyBorder());listScroll.getViewport().setBackground(Color.WHITE);listScroll.getVerticalScrollBar().setUnitIncrement(24);card.add(listScroll);addList(card,Math.min(330,results.size()*82+2));}
        if(keepScroll&&listScroll!=null){JScrollPane current=listScroll;SwingUtilities.invokeLater(()->current.getVerticalScrollBar().setValue(oldY));}revalidate();repaint();
    }
    private void addList(JComponent component,int height){component.setAlignmentX(LEFT_ALIGNMENT);component.setPreferredSize(new Dimension(1,height));component.setMinimumSize(new Dimension(0,0));component.setMaximumSize(new Dimension(Integer.MAX_VALUE,height));listSlot.add(component);listSlot.add(Box.createVerticalGlue());}
    private JPanel resultRow(SearchResult item,int index){JPanel panel=new JPanel(new GridBagLayout());panel.setOpaque(false);panel.setName("searchRow_"+item.person().id());panel.setBorder(BorderFactory.createMatteBorder(0,0,1,0,new Color(0xF3EEEB)));GridBagConstraints c=new GridBagConstraints();c.anchor=GridBagConstraints.WEST;c.insets=new Insets(8,0,8,16);int avatarIndex=preview&&state==SearchState.MANY_RESULTS&&index>0?index+2:item.relation()==Relation.SENT?1:item.relation()==Relation.RECEIVED?3:index;panel.add(avatar(item.person().name(),44,avatarIndex),c);
        JPanel text=column();row(text,label(item.person().name(),13,true,INK),23);row(text,label("@"+item.person().username(),11,false,MUTED),20);String status=switch(item.relation()){case NONE->"Chưa kết bạn";case FRIEND->"Đã là bạn bè";case SENT->"Đã gửi lời mời";case RECEIVED->"Đã nhận lời mời";};row(text,label(status,10,false,item.relation()==Relation.FRIEND?GREEN:MUTED),20);c.gridx=1;c.weightx=1;c.fill=GridBagConstraints.HORIZONTAL;panel.add(text,c);
        if(item.relation()==Relation.NONE){JButton add=button("Kết bạn","sendRequest_"+item.person().id(),true,()->send(item));add.setIcon(icon(Kind.ADD,16,LINK));add.setIconTextGap(36);add.setPreferredSize(new Dimension(176,38));add.setEnabled(!isBusy());c.gridx=2;c.weightx=0;c.fill=GridBagConstraints.NONE;c.insets=new Insets(8,0,8,10);panel.add(add,c);}
        else if(item.relation()==Relation.SENT){JButton cancel=button("Hủy lời mời","searchCancel_"+item.person().id(),false,()->showConfirmation(item,Action.CANCEL));cancel.setIcon(icon(Kind.CLOSE,14,LINK));cancel.setIconTextGap(18);cancel.setPreferredSize(new Dimension(176,38));cancel.setEnabled(!isBusy());c.gridx=2;c.weightx=0;c.fill=GridBagConstraints.NONE;c.insets=new Insets(8,0,8,10);panel.add(cancel,c);}
        else if(item.relation()==Relation.RECEIVED){JButton decline=button("Từ chối","searchDecline_"+item.person().id(),false,()->showConfirmation(item,Action.DECLINE));decline.setPreferredSize(new Dimension(116,38));decline.setEnabled(!isBusy());c.gridx=2;c.weightx=0;c.fill=GridBagConstraints.NONE;c.insets=new Insets(8,0,8,12);panel.add(decline,c);JButton accept=button("Chấp nhận","searchAccept_"+item.person().id(),true,()->accept(item));accept.setPreferredSize(new Dimension(126,38));accept.setEnabled(!isBusy());c.gridx=3;c.insets=new Insets(8,0,8,10);panel.add(accept,c);}
        else{JButton chat=button("Trò chuyện","searchChat_"+item.person().id(),true,()->{if(owner()!=null&&!preview)owner().openFriendChat(item.person().id());});chat.setIcon(icon(Kind.CHAT,16,LINK));chat.setIconTextGap(28);chat.setPreferredSize(new Dimension(150,38));c.gridx=2;c.weightx=0;c.fill=GridBagConstraints.NONE;c.insets=new Insets(8,0,8,18);panel.add(chat,c);JButton more=button("","searchMore_"+item.person().id(),false,()->{});more.setIcon(icon(Kind.MORE,16,MUTED));more.setPreferredSize(new Dimension(38,38));more.setToolTipText("Thao tác với "+item.person().name());more.addActionListener(e->showMenu(item,more));c.gridx=3;c.insets=new Insets(8,0,8,10);panel.add(more,c);}return panel;
    }
    private void accept(SearchResult item){if(isBusy())return;writing=true;pendingTarget=item;action=null;pendingVerb="Đã kết bạn với ";message=null;pending=()->{if(preview)return results.stream().map(r->r.person().id()==item.person().id()?new SearchResult(r.person(),Relation.FRIEND,-1):r).toList();bus.respond(user.getId(),item.requestId(),true);return bus.searchUsers(user.getId(),lastQuery);};delay.start();render(true);}
    private JComponent skeleton(){Card card=new Card(Color.WHITE,18);card.setLayout(new GridLayout(3,1));card.setBorder(BorderFactory.createEmptyBorder(0,16,0,16));for(int i=0;i<3;i++){JPanel item=new JPanel(new BorderLayout(16,0));item.setOpaque(false);item.setBorder(BorderFactory.createEmptyBorder(14,0,14,0));Card face=new Card(new Color(0xF0ECE8),44);face.line=null;face.setPreferredSize(new Dimension(44,44));item.add(face,BorderLayout.WEST);JPanel lines=column();for(int width:new int[]{176,116,132}){Card line=new Card(new Color(0xF0ECE8),12);line.line=null;line.setAlignmentX(LEFT_ALIGNMENT);line.setMaximumSize(new Dimension(width,8));line.setPreferredSize(new Dimension(width,8));lines.add(line);lines.add(Box.createVerticalStrut(6));}item.add(lines);Card action=new Card(new Color(0xF5F2EF),12);action.line=null;action.setPreferredSize(new Dimension(176,38));item.add(action,BorderLayout.EAST);card.add(item);}return card;}
    private JComponent emptyCard(String title,boolean error){Card card=new Card(SOFT,24);card.setLayout(new BorderLayout());card.setBorder(BorderFactory.createEmptyBorder(38,24,16,24));JPanel content=column();Card circle=new Card(error?new Color(0xFEF3F2):new Color(0xFCF0E7),60);circle.line=null;circle.setLayout(new GridBagLayout());circle.setPreferredSize(new Dimension(60,60));circle.add(new JLabel(icon(error?Kind.WARNING:Kind.SEARCH,26,error?RED:LINK)));JPanel center=new JPanel(new FlowLayout(FlowLayout.CENTER,0,0));center.setOpaque(false);center.add(circle);row(content,center,60);content.add(Box.createVerticalStrut(16));centered(content,title,20,true,32);
        if(error){centered(content,"Kiểm tra kết nối rồi thử lại.",12,false,24);content.add(Box.createVerticalStrut(26));JButton retry=button("Thử lại","retryUserSearch",true,this::search);retry.setPreferredSize(new Dimension(232,44));JPanel holder=new JPanel(new FlowLayout(FlowLayout.CENTER,0,0));holder.setOpaque(false);holder.add(retry);row(content,holder,44);}card.add(content,BorderLayout.NORTH);return card;}
    private void centered(JPanel panel,String text,int size,boolean bold,int height){JLabel item=label(text,size,bold,bold?INK:MUTED);item.setHorizontalAlignment(SwingConstants.CENTER);row(panel,item,height);}
    private void showMenu(SearchResult item,JButton anchor){if(isBusy())return;if(popup!=null)popup.setVisible(false);popup=new JPopupMenu();popup.setName("searchActions");popup.setBackground(Color.WHITE);popup.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE),BorderFactory.createEmptyBorder(4,4,4,4)));String[] titles={"Tạo nhóm","Hủy kết bạn","Chặn"};Kind[] icons={Kind.USERS,Kind.USER,Kind.BLOCK};for(int i=0;i<3;i++){final int index=i;JMenuItem menu=new JMenuItem(titles[i],icon(icons[i],18,i==0?LINK:RED));menu.setName("searchAction"+i);menu.setFont(AppFont.bold(12));menu.setForeground(i==0?INK:RED);menu.setPreferredSize(new Dimension(212,44));menu.addActionListener(e->{if(index==0){if(owner()!=null&&!preview)owner().openFriendGroup();}else showConfirmation(item,index==1?Action.UNFRIEND:Action.BLOCK);});popup.add(menu);if(i<2)popup.addSeparator();}popup.show(anchor,anchor.getWidth()-220,anchor.getHeight()+2);}
    private void showPreviewMenu(){if(!isShowing()||results==null||results.isEmpty())return;SearchResult item=results.get(0);for(Component c:all(base))if(c instanceof JButton b&&("searchMore_"+item.person().id()).equals(b.getName())){showMenu(item,b);return;}}
    private static List<Component> all(Component root){List<Component> list=new ArrayList<>();list.add(root);if(root instanceof Container c)for(Component child:c.getComponents())list.addAll(all(child));return list;}
    private void showConfirmation(SearchResult item,Action requested){if(isBusy()||closed)return;target=item;action=requested;if(popup!=null)popup.setVisible(false);
        JPanel layers=new JPanel();layers.setLayout(new OverlayLayout(layers));JPanel shade=new JPanel(new GridBagLayout()){protected void paintComponent(Graphics g){g.setColor(new Color(0,0,0,60));g.fillRect(0,0,getWidth(),getHeight());}};shade.setName("searchConfirmationOverlay");shade.setOpaque(false);shade.setFocusCycleRoot(true);shade.setFocusTraversalPolicy(new LayoutFocusTraversalPolicy());MouseAdapter block=new MouseAdapter(){};shade.addMouseListener(block);shade.addMouseMotionListener(block);shade.addMouseWheelListener(MouseWheelEvent::consume);
        Card dialog=new Card(Color.WHITE,30);dialog.setName("searchConfirmation");dialog.setPreferredSize(new Dimension(560,292));dialog.setLayout(new BorderLayout(0,12));dialog.setBorder(BorderFactory.createEmptyBorder(22,24,28,24));JPanel top=new JPanel(new BorderLayout());top.setOpaque(false);Card symbol=new Card(new Color(0xFEF3F2),48);symbol.line=null;symbol.setLayout(new GridBagLayout());symbol.setPreferredSize(new Dimension(48,48));symbol.add(new JLabel(icon(Kind.CLOSE,26,RED)));JPanel symbolHolder=new JPanel(new GridBagLayout());symbolHolder.setOpaque(false);symbolHolder.add(symbol);top.add(symbolHolder);top.add(Box.createHorizontalStrut(26),BorderLayout.WEST);JButton close=button("","closeSearchConfirmation",false,this::closeConfirmation);close.putClientProperty("friend.borderless",true);close.setIcon(icon(Kind.CLOSE,16,MUTED));close.setPreferredSize(new Dimension(26,28));JPanel closeHolder=new JPanel(new BorderLayout());closeHolder.setOpaque(false);closeHolder.add(close,BorderLayout.NORTH);top.add(closeHolder,BorderLayout.EAST);dialog.add(top,BorderLayout.NORTH);
        JPanel content=column();String title=switch(requested){case CANCEL->"Hủy lời mời kết bạn?";case DECLINE->"Từ chối lời mời kết bạn?";case UNFRIEND->"Hủy kết bạn với "+item.person().name()+"?";case BLOCK->"Chặn "+item.person().name()+"?";};centered(content,title,20,true,36);centered(content,requested==Action.CANCEL?"Bạn muốn hủy lời mời đã gửi đến "+item.person().name()+"?":requested==Action.DECLINE?"Bạn muốn từ chối lời mời từ "+item.person().name()+"?":"Quan hệ với người này sẽ được cập nhật.",12,false,24);centered(content,requested==Action.CANCEL?"Người nhận sẽ không còn thấy lời mời này.":requested==Action.DECLINE?"Lời mời sẽ được xóa khỏi danh sách đã nhận.":"Các tin nhắn trước đó vẫn được giữ nguyên.",12,false,24);dialog.add(content);
        JPanel actions=new JPanel(new GridLayout(1,2,44,0));actions.setOpaque(false);JButton back=button("Quay lại","backSearchConfirmation",false,this::closeConfirmation);back.setForeground(INK);actions.add(back);actions.add(button(switch(requested){case CANCEL->"Hủy lời mời";case DECLINE->"Từ chối";case UNFRIEND->"Hủy kết bạn";case BLOCK->"Chặn";},"confirmSearchAction",true,()->commit(item,requested)));actions.setPreferredSize(new Dimension(0,44));dialog.add(actions,BorderLayout.SOUTH);GridBagConstraints position=new GridBagConstraints();position.insets=new Insets(0,136,44,0);shade.add(dialog,position);removeAll();if(base.getParent()!=null)base.getParent().remove(base);layers.add(shade);layers.add(base);add(layers);JRootPane root=SwingUtilities.getRootPane(this);if(root!=null)root.setDefaultButton(back);shade.registerKeyboardAction(e->closeConfirmation(),KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE,0),JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);SwingUtilities.invokeLater(back::requestFocusInWindow);revalidate();repaint();if(preview)state=requested==Action.CANCEL?SearchState.CONFIRM_CANCEL:SearchState.CONFIRM_DECLINE;
    }
    private void closeConfirmation(){target=null;removeAll();if(base.getParent()!=null)base.getParent().remove(base);add(base);JRootPane root=SwingUtilities.getRootPane(this);if(root!=null)root.setDefaultButton(null);render(true);}
    private static List<SearchResult> previewResults(String term){
        List<SearchResult> all=List.of(result(101,"Nguyễn Minh Anh","minhanh_demo",Relation.NONE,-1),result(102,"Lê Minh Hải","minhhai_demo",Relation.NONE,-1),result(103,"Trần Minh Trang","minhtrang_demo",Relation.NONE,-1),result(301,"Đinh Văn Minh","dinhvanm",Relation.SENT,301),result(201,"Đỗ Nam Khánh","donamk",Relation.RECEIVED,201),result(401,"Trần Thị Bích","tranthib",Relation.FRIEND,-1));
        String needle=term.toLowerCase(java.util.Locale.ROOT);return all.stream().filter(item->item.person().username().contains(needle)).toList();
    }
    private void configurePreview(SearchState initial){state=initial;sidebarCount.setText("3");
        switch(initial){case EMPTY_QUERY->validation.setText("Nhập username hoặc email để tìm kiếm.");case SEARCHING->{query.setText("vothif");searching=true;}case MANY_RESULTS->{query.setText("minh");results=List.of(result(101,"Nguyễn Minh Anh","minhanh_demo",Relation.NONE,-1),result(102,"Lê Minh Hải","minhhai_demo",Relation.NONE,-1),result(103,"Trần Minh Trang","minhtrang_demo",Relation.NONE,-1));}case NO_RESULTS->{query.setText("khongtontai");results=List.of();}case ERROR->{query.setText("vothif");}case SENT,CONFIRM_CANCEL->{query.setText("dinhvanm");results=List.of(result(301,"Đinh Văn Minh","dinhvanm",Relation.SENT,301));}case RECEIVED,CONFIRM_DECLINE->{query.setText("donamk");results=List.of(result(201,"Đỗ Nam Khánh","donamk",Relation.RECEIVED,201));}case INVALID_EMAIL->{query.setText("vothif@");validation.setText("Email chưa đúng định dạng. Ví dụ: ban@gmail.com.");}case FRIEND,FRIEND_MENU->{query.setText("tranthib");results=List.of(result(401,"Trần Thị Bích","tranthib",Relation.FRIEND,-1));}case UNAVAILABLE->{query.setText("vothif");unavailable=true;message="Không thể gửi lời mời đến tài khoản này. Hãy tìm lại.";}default->{}}
        lastQuery=query.getText();
    }
    private static SearchResult result(long id,String name,String username,Relation relation,long request){return new SearchResult(new Person(id,name,username,false),relation,request);}
    public void close(){closed=true;delay.stop();pending=null;if(worker!=null)worker.cancel(true);if(popup!=null)popup.setVisible(false);}
    @Override public void removeNotify(){close();super.removeNotify();}
}
