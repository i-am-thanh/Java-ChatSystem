package vn.chat.user.gui.group;

import vn.chat.user.net.ClientRuntime;
import vn.chat.user.net.RemoteChatData;
import vn.chat.user.gui.chat.ChatTasks;
import vn.chat.user.gui.chat.ChatStyles;
import vn.chat.common.ui.AppFont;
import vn.chat.common.crypto.EpochCrypto;
import com.google.gson.*;
import javax.swing.*;
import java.awt.*;
import java.nio.file.*;
import java.util.*;

/** First-use TOFU is automatic; manual verification is optional under Security. No key replacement or auto-provisioning. */
public final class E2eeKeysDialog extends JDialog {
    private static final class Form extends JPanel implements Scrollable {
        Form(){setBackground(ChatStyles.WHITE);setFont(AppFont.regular(12));}
        public Dimension getPreferredScrollableViewportSize(){return new Dimension(640,600);}
        public int getScrollableUnitIncrement(Rectangle visible,int orientation,int direction){return 24;}
        public int getScrollableBlockIncrement(Rectangle visible,int orientation,int direction){return Math.max(24,visible.height-24);}
        public boolean getScrollableTracksViewportWidth(){return true;}
        public boolean getScrollableTracksViewportHeight(){return false;}
    }
    private final Object session=ClientRuntime.sessionToken();
    private final JTextField path=new JTextField(),peer=new JTextField(),fingerprint=new JTextField(),group=new JTextField();
    private final JPasswordField password=new JPasswordField();
    private final JLabel automaticState=new JLabel();
    private AutoCloseable runtimeSubscription;
    private JPanel legacyPage;
    private final JToggleButton expand=new JToggleButton("Nâng cao");
    private final JPanel advanced=ChatStyles.panel(new BorderLayout(0,8),ChatStyles.WHITE);
    private final JTextArea own=new JTextArea(3,56),status=new JTextArea(3,56),trustDetails=new JTextArea(4,56);
    private final JComboBox<GroupChoice> groups=new JComboBox<>();
    private record GroupChoice(String id,String title){public String toString(){return title;}}
    private final DefaultListModel<String> operations=new DefaultListModel<>();
    private final JList<String> pending=new JList<>(operations);
    public static void open(Component owner){if(!ClientRuntime.e2eeGuiEnabled())return;Window window=owner instanceof Window w?w:SwingUtilities.getWindowAncestor(owner);for(Window w:Window.getWindows())if(w instanceof E2eeKeysDialog d&&d.isDisplayable()){d.toFront();return;}new E2eeKeysDialog(window).setVisible(true);}
    public E2eeKeysDialog(Window owner){
        super(owner,"Bảo mật",ModalityType.MODELESS);setUndecorated(true);setBackground(new Color(0,0,0,0));setName("e2eeKeysDialog");setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        var content=new Form();content.setLayout(new BoxLayout(content,BoxLayout.Y_AXIS));content.setBorder(BorderFactory.createEmptyBorder(16,16,16,16));
        long id=ClientRuntime.currentUser().getId();
        path.setText(Path.of(System.getProperty("chat.e2ee.vaultDir",Path.of(System.getProperty("user.home"),".chatme","keys").toString()),"user-"+id+".vault").toString());
        path.setName("e2eeVaultPath");password.setName("e2eeVaultPassword");peer.setName("e2eePeer");fingerprint.setName("e2eeExpectedFingerprint");group.setName("e2eeConflictGroup");pending.setName("e2eePending");own.setName("e2eeOwnFingerprint");status.setName("e2eeStatus");
        automaticState.setName("e2eeDeviceStatus");automaticState.setText(ClientRuntime.groupKeysUnlocked()?"Thiết bị đã sẵn sàng. Kho được mở tự động bằng tài khoản Windows.":"Thiết bị chưa sẵn sàng. Không gửi E2EE khi thiếu/hỏng kho.");
        caption(content,"Không tự phục hồi khi mất kho hoặc chuyển sang máy/tài khoản Windows khác.");
        caption(content,"Chuyển kho mật khẩu cũ (chỉ cần một lần, không tạo khóa mới):");
        addField(content,"Đường dẫn kho cũ",path);addField(content,"Mật khẩu kho cũ",password);
        button(content,"Chuyển kho cũ sang tự động","e2eeMigrate",()->{char[] secret=password.getPassword();String filename=path.getText();run(()->{try{ClientRuntime.migrateGroupKeys(Path.of(filename),secret);return "Đã chuyển kho, giữ nguyên thiết bị và tin cũ. Các lần đăng nhập sau tự mở kho.";}finally{Arrays.fill(secret,'\0');}},()->{password.setText("");showOwn();});});
        Form vaultPage=content;legacyPage=vaultPage;
        content=new Form();content.setLayout(new BoxLayout(content,BoxLayout.Y_AXIS));content.setBorder(BorderFactory.createEmptyBorder(16,16,16,16));Form securityPage=content;securityPage.setName("e2eeSecurity");
        var explanation=vn.chat.user.gui.chat.ChatStyles.text("Ứng dụng tự ghi nhớ khóa lần đầu (TOFU).\nChưa đối chiếu không có nghĩa là đã xác minh danh tính.\nTOFU không phát hiện server tráo khóa ngay lần đầu.\nKhóa đã ghi nhớ thay đổi sẽ bị chặn; không tự chấp nhận khóa mới.",vn.chat.user.gui.chat.ChatStyles.MUTED);content.add(scroll(explanation,90));
        trustDetails.setName("e2eeTrustDetails");trustDetails.setEditable(false);trustDetails.setLineWrap(true);trustDetails.setWrapStyleWord(true);caption(content,"Khóa đã ghi nhớ trên thiết bị này:");content.add(scroll(trustDetails,130));
        button(content,"Làm mới trạng thái bảo mật","e2eeTrustRefresh",this::refreshTrust);
        own.setEditable(false);own.setLineWrap(true);caption(content,"Fingerprint của bạn — trao đổi ngoài ứng dụng với từng người:");content.add(scroll(own,90));
        addField(content,"ID tài khoản hoặc username cần xác minh",peer);addField(content,"Fingerprint nhận qua kênh độc lập (64 ký tự hex)",fingerprint);
        button(content,"Xác minh fingerprint","e2eeVerify",()->{String who=peer.getText().trim(),expected=fingerprint.getText().trim().toLowerCase(Locale.ROOT);run(()->{long user=who.matches("[0-9]+")?Long.parseLong(who):new RemoteChatData().candidate(id,who).id();ClientRuntime.groupKeysForSession(session).verifyDevice(user,expected);return "Đã xác minh khóa tài khoản #"+user+". Khóa thay đổi sẽ bị chặn.";},()->{fingerprint.setText("");refreshTrust();});});
        content=new Form();content.setLayout(new BoxLayout(content,BoxLayout.Y_AXIS));content.setBorder(BorderFactory.createEmptyBorder(16,16,16,16));Form operationsPage=content;
        caption(content,"Tác vụ chưa xác nhận (timeout không chứng minh thất bại):");content.add(scroll(pending,100));
        button(content,"Gửi lại đúng tác vụ đã lưu","e2eeRetry",()->{String op=pending.getSelectedValue();if(op!=null)run(()->{ClientRuntime.groupKeysForSession(session).retryPending(op);return "Đã xác nhận tác vụ.";},this::updateOperations);});
        groups.setName("e2eeGroups");groups.addActionListener(e->{if(groups.getSelectedItem() instanceof GroupChoice choice)group.setText(choice.id);});addField(content,"Chọn nhóm để đối chiếu",groups);
        addField(content,"UUID nhóm cần giải quyết candidate xung đột",group);
        button(content,"Kiểm tra lại trạng thái nhóm","e2eeResolve",()->{String g=group.getText().trim();if(JOptionPane.showConfirmDialog(this,"Ứng dụng sẽ đối chiếu trạng thái bảo mật. Dữ liệu chờ cũ được giữ lại; tin nhắn cũ không tự gửi lại.","Kiểm tra nhóm",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION)run(()->{ClientRuntime.groupKeysForSession(session).resolveConflict(g);return "Đã đối chiếu trạng thái nhóm. Bạn có thể thử gửi lại.";},this::updateOperations);});
        var root=new ChatStyles.RoundedPanel(new BorderLayout(0,16),ChatStyles.WHITE,true,24);root.setBorder(BorderFactory.createEmptyBorder(20,24,24,24));
        JPanel summary=ChatStyles.panel(new BorderLayout(0,12),ChatStyles.WHITE);automaticState.setFont(AppFont.bold(13));summary.add(automaticState,BorderLayout.NORTH);summary.add(ChatStyles.text("Ứng dụng tự chuẩn bị bảo mật. Bạn không cần thao tác thêm khi thiết bị đã sẵn sàng.",ChatStyles.MUTED));
        expand.setName("e2eeAdvancedToggle");expand.setFont(AppFont.bold(12));expand.setForeground(ChatStyles.ACCENT);expand.setBackground(ChatStyles.SOFT);expand.setBorder(BorderFactory.createEmptyBorder(8,12,8,12));summary.add(expand,BorderLayout.SOUTH);
        JPanel heading=ChatStyles.panel(new BorderLayout(),ChatStyles.WHITE);heading.setName("e2eeTitleBar");JLabel title=ChatStyles.label("Bảo mật",20,true,ChatStyles.TEXT);heading.add(title);
        JButton close=ChatStyles.iconButton("close",18,28,"Đóng",ChatStyles.WHITE);close.setName("e2eeClose");close.addActionListener(e->dispose());heading.add(close,BorderLayout.EAST);
        var drag=new java.awt.event.MouseAdapter(){private Point pointer,origin;public void mousePressed(java.awt.event.MouseEvent e){if(!SwingUtilities.isLeftMouseButton(e))return;pointer=e.getLocationOnScreen();origin=getLocation();}public void mouseReleased(java.awt.event.MouseEvent e){pointer=null;}public void mouseDragged(java.awt.event.MouseEvent e){if(pointer==null)return;Point now=e.getLocationOnScreen();setLocation(origin.x+now.x-pointer.x,origin.y+now.y-pointer.y);fitPosition();}};
        heading.addMouseListener(drag);heading.addMouseMotionListener(drag);title.addMouseListener(drag);title.addMouseMotionListener(drag);
        JPanel top=ChatStyles.panel(new BorderLayout(0,18),ChatStyles.WHITE);top.add(heading,BorderLayout.NORTH);top.add(summary);root.add(top,BorderLayout.NORTH);
        Form devicePage=new Form();devicePage.setLayout(new BoxLayout(devicePage,BoxLayout.Y_AXIS));devicePage.add(ChatStyles.text("Ứng dụng tự chuẩn bị dữ liệu bảo mật trên thiết bị này. Khi thiết bị đã sẵn sàng, bạn không cần chuyển kho cũ.",ChatStyles.MUTED));devicePage.add(vaultPage);var tabs=new JTabbedPane();tabs.setName("e2eeTabs");tabs.addTab("Thiết bị",pageScroll(devicePage));tabs.addTab("Xác minh liên hệ",pageScroll(securityPage));tabs.addTab("Khắc phục sự cố",pageScroll(operationsPage));
        tabs.addChangeListener(e->{if(expand.isSelected()){if(tabs.getSelectedIndex()==1)refreshTrust();if(tabs.getSelectedIndex()==2)reload();}});advanced.add(tabs);status.setEditable(false);status.setLineWrap(true);status.setWrapStyleWord(true);status.setFont(AppFont.regular(12));advanced.add(scroll(status,65),BorderLayout.SOUTH);advanced.setVisible(false);root.add(advanced);
        expand.addActionListener(e->{advanced.setVisible(expand.isSelected());expand.setText(expand.isSelected()?"Ẩn nâng cao":"Nâng cao");fit(expand.isSelected());if(expand.isSelected()){showOwn();if(tabs.getSelectedIndex()==2)reload();}});
        setContentPane(root);updateSummary();fit(false);setLocationRelativeTo(owner);if(ClientRuntime.groupKeysUnlocked())showOwn();
        getRootPane().registerKeyboardAction(e->dispose(),KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE,0),JComponent.WHEN_IN_FOCUSED_WINDOW);
        runtimeSubscription=ClientRuntime.listenPackets(event->{if(!isDisplayable()||!ClientRuntime.isCurrentSession(session))return;if(event.name().equals("E2EE_KEYS_UNLOCKED"))showOwn();else if(event.name().equals("E2EE_KEYS_ERROR")){updateSummary();status.setText(event.payload().get("message").getAsString());}});
        addWindowListener(new java.awt.event.WindowAdapter(){@Override public void windowClosed(java.awt.event.WindowEvent event){if(runtimeSubscription!=null)try{runtimeSubscription.close();}catch(Exception ignored){}}});
    }
    private void showOwn(){if(ClientRuntime.groupKeysUnlocked()){updateSummary();var d=ClientRuntime.groupKeysForSession(session).device();own.setText("Tài khoản #"+d.get("userId")+" · thiết bị "+d.get("deviceId").getAsString()+"\n"+EpochCrypto.fingerprint(d));refreshTrust();}}
    private static JScrollPane pageScroll(Form content){var viewport=new JScrollPane(content);viewport.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);viewport.getVerticalScrollBar().setUnitIncrement(24);return viewport;}
    private void refreshTrust(){
        if(!ClientRuntime.groupKeysUnlocked()){trustDetails.setText("Mở kho để xem trạng thái bảo mật.");return;}
        ChatTasks.run(()->{
            StringBuilder text=new StringBuilder();for(var value:ClientRuntime.groupKeysForSession(session).trustedDevices()){
                var row=value.getAsJsonObject();text.append("Tài khoản #").append(row.get("userId").getAsLong()).append(" · ")
                    .append(row.get("verified").getAsBoolean()?"Đã xác minh":"Đã ghi nhớ lần đầu — Chưa đối chiếu")
                    .append('\n').append(row.get("fingerprint").getAsString()).append("\n\n");
            }return text.toString();
        },text->{if(isDisplayable()&&ClientRuntime.isCurrentSession(session))trustDetails.setText(text);},error->{if(isDisplayable())trustDetails.setText(ChatTasks.message(error));});
    }
    private void updateOperations(){operations.clear();ClientRuntime.groupKeysForSession(session).pendingOperations().forEach(operations::addElement);}
    private void updateSummary(){boolean ready=ClientRuntime.groupKeysUnlocked();automaticState.setText(ready?"Thiết bị này đã sẵn sàng cho tin nhắn mã hóa.":"Thiết bị này cần kiểm tra bảo mật trong Nâng cao.");automaticState.setForeground(ready?ChatStyles.GREEN:ChatStyles.ACCENT);legacyPage.setVisible(!ready&&ClientRuntime.groupKeyFailure().contains("KEY_MISSING"));}
    private void fit(boolean expanded){
        GraphicsConfiguration configuration=getGraphicsConfiguration();Rectangle area=new Rectangle(configuration.getBounds());Insets insets=Toolkit.getDefaultToolkit().getScreenInsets(configuration);area.x+=insets.left;area.y+=insets.top;area.width-=insets.left+insets.right;area.height-=insets.top+insets.bottom;
        setSize(Math.min(expanded?720:560,area.width-24),Math.min(expanded?680:250,area.height-24));
        setLocation(Math.max(area.x+12,Math.min(getX(),area.x+area.width-getWidth()-12)),Math.max(area.y+12,Math.min(getY(),area.y+area.height-getHeight()-12)));revalidate();
    }
    private void fitPosition(){GraphicsConfiguration gc=getGraphicsConfiguration();Rectangle area=new Rectangle(gc.getBounds());Insets edge=Toolkit.getDefaultToolkit().getScreenInsets(gc);area.x+=edge.left;area.y+=edge.top;area.width-=edge.left+edge.right;area.height-=edge.top+edge.bottom;setLocation(Math.max(area.x,Math.min(getX(),area.x+area.width-getWidth())),Math.max(area.y,Math.min(getY(),area.y+area.height-getHeight())));}
    private record RecoveryData(java.util.List<String> operations,java.util.List<GroupChoice> groups){}
    private int reloadVersion;
    private void reload(){if(!ClientRuntime.groupKeysUnlocked())return;int version=++reloadVersion;
        ChatTasks.run(()->{var keys=ClientRuntime.groupKeysForSession(session);var list=keys.pendingOperations();var choices=new ArrayList<GroupChoice>();String cursor=null;Set<String> seen=new HashSet<>();do{JsonObject p=new JsonObject();p.addProperty("limit",50);if(cursor!=null)p.addProperty("cursor",cursor);var page=ClientRuntime.callForSession(session,"CONVERSATION_LIST",p);for(var value:page.getAsJsonArray("items")){var c=value.getAsJsonObject();if(c.has("cryptoGroupId"))choices.add(new GroupChoice(c.get("cryptoGroupId").getAsString(),c.get("title").getAsString()));}cursor=page.get("nextCursor").isJsonNull()?null:page.get("nextCursor").getAsString();if(cursor!=null&&!seen.add(cursor))throw new IllegalStateException("Phân trang không tiến.");}while(cursor!=null);return new RecoveryData(list,choices);},result->{if(!isDisplayable()||version!=reloadVersion||!ClientRuntime.isCurrentSession(session))return;String selected=group.getText();operations.clear();result.operations.forEach(operations::addElement);groups.removeAllItems();result.groups.forEach(groups::addItem);for(var choice:result.groups)if(choice.id.equals(selected))groups.setSelectedItem(choice);},error->{if(isDisplayable()&&version==reloadVersion)status.setText(ChatTasks.message(error));});
    }
    private void run(java.util.concurrent.Callable<String> action,Runnable done){status.setText("Đang xử lý…");ChatTasks.run(()->{if(!ClientRuntime.isCurrentSession(session))throw new IllegalStateException("Phiên đã đổi");try{return action.call();}catch(Exception e){throw new IllegalStateException(e.getMessage(),e);}},message->{if(isDisplayable()){status.setText(message);done.run();}},e->{if(isDisplayable())status.setText(ChatTasks.message(e)+"\nTin nhắn mã hóa vẫn được bảo vệ. Kiểm tra thông tin ở mục Nâng cao.");});}
    private static void caption(JPanel panel,String text){var label=ChatStyles.label(text,12,false,ChatStyles.TEXT);label.setAlignmentX(Component.LEFT_ALIGNMENT);label.setPreferredSize(new Dimension(640,28));label.setMaximumSize(new Dimension(Integer.MAX_VALUE,28));panel.add(label);}
    private static JScrollPane scroll(JComponent component,int height){component.setBackground(ChatStyles.WHITE);var pane=new JScrollPane(component);pane.getViewport().setBackground(ChatStyles.WHITE);pane.setAlignmentX(Component.LEFT_ALIGNMENT);pane.setPreferredSize(new Dimension(640,height));pane.setMinimumSize(new Dimension(200,height));pane.setMaximumSize(new Dimension(Integer.MAX_VALUE,height));return pane;}
    private static void addField(JPanel panel,String label,JComponent field){caption(panel,label);field.setAlignmentX(Component.LEFT_ALIGNMENT);field.setMaximumSize(new Dimension(Integer.MAX_VALUE,30));panel.add(field);}
    private static void button(JPanel panel,String text,String name,Runnable action){var b=ChatStyles.button(text,false);b.setAlignmentX(Component.LEFT_ALIGNMENT);b.setName(name);b.addActionListener(e->action.run());panel.add(b);}
}
