package vn.chat.user.gui.group;

import vn.chat.user.net.ClientRuntime;
import vn.chat.user.net.RemoteChatData;
import vn.chat.user.gui.chat.ChatTasks;
import vn.chat.common.crypto.EpochCrypto;
import com.google.gson.*;
import javax.swing.*;
import java.awt.*;
import java.nio.file.*;
import java.util.*;

/** Key management is explicit: no automatic pinning, replacement, or vault provisioning. */
public final class E2eeKeysDialog extends JDialog {
    private static final class Form extends JPanel implements Scrollable {
        public Dimension getPreferredScrollableViewportSize(){return new Dimension(640,600);}
        public int getScrollableUnitIncrement(Rectangle visible,int orientation,int direction){return 24;}
        public int getScrollableBlockIncrement(Rectangle visible,int orientation,int direction){return Math.max(24,visible.height-24);}
        public boolean getScrollableTracksViewportWidth(){return true;}
        public boolean getScrollableTracksViewportHeight(){return false;}
    }
    private final Object session=ClientRuntime.sessionToken();
    private final JTextField path=new JTextField(),peer=new JTextField(),fingerprint=new JTextField(),group=new JTextField();
    private final JPasswordField password=new JPasswordField();
    private final JCheckBox provision=new JCheckBox("Khởi tạo kho mới — chỉ lần đầu, không thay kho bị mất/hỏng");
    private final JTextArea own=new JTextArea(3,56),status=new JTextArea(3,56);
    private final JComboBox<GroupChoice> groups=new JComboBox<>();
    private record GroupChoice(String id,String title){public String toString(){return title+" · "+id;}}
    private final DefaultListModel<String> operations=new DefaultListModel<>();
    private final JList<String> pending=new JList<>(operations);
    private final DefaultListModel<Leave> requests=new DefaultListModel<>();
    private final JList<Leave> leaves=new JList<>(requests);
    private record Leave(String group,long user,String name){public String toString(){return name+" · tài khoản #"+user+" xin rời";}}
    public static void open(Component owner){if(!ClientRuntime.e2eeGuiEnabled())return;Window window=owner instanceof Window w?w:SwingUtilities.getWindowAncestor(owner);for(Window w:Window.getWindows())if(w instanceof E2eeKeysDialog d&&d.isDisplayable()){d.toFront();return;}new E2eeKeysDialog(window).setVisible(true);}
    public E2eeKeysDialog(Window owner){
        super(owner,"Khóa nhóm E2EE",ModalityType.MODELESS);setName("e2eeKeysDialog");setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        var content=new Form();content.setLayout(new BoxLayout(content,BoxLayout.Y_AXIS));content.setBorder(BorderFactory.createEmptyBorder(16,16,16,16));
        long id=ClientRuntime.currentUser().getId();
        path.setText(Path.of(System.getProperty("chat.e2ee.vaultDir",Path.of(System.getProperty("user.home"),".chatme","keys").toString()),"user-"+id+".vault").toString());
        path.setName("e2eeVaultPath");password.setName("e2eeVaultPassword");provision.setName("e2eeProvision");peer.setName("e2eePeer");fingerprint.setName("e2eeExpectedFingerprint");group.setName("e2eeConflictGroup");pending.setName("e2eePending");leaves.setName("e2eeLeaveRequests");own.setName("e2eeOwnFingerprint");status.setName("e2eeStatus");
        addField(content,"Kho trên máy này (không có phục hồi khi mất toàn bộ khóa)",path);addField(content,"Mật khẩu kho riêng, tối thiểu 12 ký tự",password);content.add(provision);
        button(content,"Mở kho","e2eeUnlock",()->{char[] secret=password.getPassword();String filename=path.getText();boolean create=provision.isSelected();run(()->{try{ClientRuntime.unlockGroupKeys(Path.of(filename),secret,create);return "Đã mở kho; tự đồng bộ tin nền.";}finally{Arrays.fill(secret,'\0');}},()->{password.setText("");showOwn();});});
        own.setEditable(false);own.setLineWrap(true);caption(content,"Fingerprint của bạn — trao đổi ngoài ứng dụng với từng người:");content.add(scroll(own,90));
        addField(content,"ID tài khoản hoặc username cần xác minh",peer);addField(content,"Fingerprint nhận qua kênh độc lập (64 ký tự hex)",fingerprint);
        button(content,"Xác minh fingerprint","e2eeVerify",()->{String who=peer.getText().trim(),expected=fingerprint.getText().trim().toLowerCase(Locale.ROOT);run(()->{long user=who.matches("[0-9]+")?Long.parseLong(who):new RemoteChatData().candidate(id,who).id();ClientRuntime.groupKeysForSession(session).verifyDevice(user,expected);return "Đã xác minh khóa tài khoản #"+user+". Khóa thay đổi sẽ bị chặn.";},()->fingerprint.setText(""));});
        caption(content,"Tác vụ chưa xác nhận (timeout không chứng minh thất bại):");content.add(scroll(pending,100));
        button(content,"Gửi lại đúng tác vụ đã lưu","e2eeRetry",()->{String op=pending.getSelectedValue();if(op!=null)run(()->{ClientRuntime.groupKeysForSession(session).retryPending(op);return "Đã xác nhận tác vụ.";},this::updateOperations);});
        groups.setName("e2eeGroups");groups.addActionListener(e->{if(groups.getSelectedItem() instanceof GroupChoice choice)group.setText(choice.id);});addField(content,"Chọn nhóm để đối chiếu",groups);
        addField(content,"UUID nhóm cần giải quyết candidate xung đột",group);
        button(content,"Đối chiếu epoch với server","e2eeResolve",()->{String g=group.getText().trim();if(JOptionPane.showConfirmDialog(this,"Chỉ thay candidate chưa commit bằng manifest đã xác minh. Candidate cũ được giữ trong kho mã hóa; không tự gửi lại nội dung cũ.","Xung đột epoch",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION)run(()->{ClientRuntime.groupKeysForSession(session).resolveConflict(g);return "Đã đối chiếu epoch; candidate thua được lưu riêng trong kho.";},this::updateOperations);});
        caption(content,"Yêu cầu rời: thiết bị còn lại sinh khóa, người rời không biết khóa mới.");content.add(scroll(leaves,100));
        button(content,"Duyệt rời và đổi khóa","e2eeApproveLeave",()->{Leave r=leaves.getSelectedValue();if(r!=null&&JOptionPane.showConfirmDialog(this,"Cho tài khoản #"+r.user+" rời và tạo khóa mới? Nếu đây là Admin cuối, bạn nhận quyền Admin.","Duyệt rời nhóm",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION)run(()->{ClientRuntime.groupKeysForSession(session).rotate(r.group,"LEAVE",r.user);return "Đã đổi khóa và hoàn tất rời nhóm.";},()->requests.removeElement(r));});
        button(content,"Làm mới tác vụ / yêu cầu rời","e2eeReload",this::reload);status.setEditable(false);status.setLineWrap(true);status.setWrapStyleWord(true);
        var root=new JPanel(new BorderLayout(0,8));var viewport=new JScrollPane(content);viewport.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);viewport.getVerticalScrollBar().setUnitIncrement(24);root.add(viewport);root.add(scroll(status,85),BorderLayout.SOUTH);
        setContentPane(root);setSize(720,780);setLocationRelativeTo(owner);if(ClientRuntime.groupKeysUnlocked()){showOwn();SwingUtilities.invokeLater(this::reload);}
    }
    private void showOwn(){if(ClientRuntime.groupKeysUnlocked()){var d=ClientRuntime.groupKeysForSession(session).device();own.setText("Tài khoản #"+d.get("userId")+" · thiết bị "+d.get("deviceId").getAsString()+"\n"+EpochCrypto.fingerprint(d));}}
    private void updateOperations(){operations.clear();ClientRuntime.groupKeysForSession(session).pendingOperations().forEach(operations::addElement);}
    private void reload(){if(!ClientRuntime.groupKeysUnlocked())return;run(()->{var keys=ClientRuntime.groupKeysForSession(session);var list=keys.pendingOperations();JsonObject page=keys.leaveRequests();var choices=new ArrayList<GroupChoice>();String cursor=null;do{JsonObject p=new JsonObject();p.addProperty("limit",50);if(cursor!=null)p.addProperty("cursor",cursor);var groupsPage=ClientRuntime.callForSession(session,"CONVERSATION_LIST",p);for(var item:groupsPage.getAsJsonArray("items")){var c=item.getAsJsonObject();if(c.has("cryptoGroupId"))choices.add(new GroupChoice(c.get("cryptoGroupId").getAsString(),c.get("title").getAsString()));}cursor=groupsPage.get("nextCursor").isJsonNull()?null:groupsPage.get("nextCursor").getAsString();}while(cursor!=null);
        SwingUtilities.invokeLater(()->{if(!isDisplayable())return;String operation=pending.getSelectedValue(),selectedGroup=group.getText();Leave selectedLeave=leaves.getSelectedValue();operations.clear();list.forEach(operations::addElement);if(operation!=null)pending.setSelectedValue(operation,true);requests.clear();for(var e:page.getAsJsonArray("requests")){var r=e.getAsJsonObject();requests.addElement(new Leave(r.get("groupId").getAsString(),r.get("leavingId").getAsLong(),r.get("name").getAsString()));}if(selectedLeave!=null)leaves.setSelectedValue(selectedLeave,true);groups.removeAllItems();choices.forEach(groups::addItem);if(!selectedGroup.isBlank()){for(var choice:choices)if(choice.id.equals(selectedGroup))groups.setSelectedItem(choice);group.setText(selectedGroup);}});return "Đã tải tác vụ và yêu cầu rời. Chọn nhóm để đối chiếu epoch.";},()->{});}
    private void run(java.util.concurrent.Callable<String> action,Runnable done){status.setText("Đang xử lý…");ChatTasks.run(()->{if(!ClientRuntime.isCurrentSession(session))throw new IllegalStateException("Phiên đã đổi");try{return action.call();}catch(Exception e){throw new IllegalStateException(e.getMessage(),e);}},message->{if(isDisplayable()){status.setText(message);done.run();}},e->{if(isDisplayable())status.setText(ChatTasks.message(e)+"\nKhông chuyển sang plaintext. Kiểm tra fingerprint/kho hoặc đối chiếu candidate.");});}
    private static void caption(JPanel panel,String text){var label=new JLabel(text);label.setAlignmentX(Component.LEFT_ALIGNMENT);label.setPreferredSize(new Dimension(640,28));label.setMaximumSize(new Dimension(Integer.MAX_VALUE,28));panel.add(label);}
    private static JScrollPane scroll(JComponent component,int height){var pane=new JScrollPane(component);pane.setAlignmentX(Component.LEFT_ALIGNMENT);pane.setPreferredSize(new Dimension(640,height));pane.setMinimumSize(new Dimension(200,height));pane.setMaximumSize(new Dimension(Integer.MAX_VALUE,height));return pane;}
    private static void addField(JPanel panel,String label,JComponent field){caption(panel,label);field.setAlignmentX(Component.LEFT_ALIGNMENT);field.setMaximumSize(new Dimension(Integer.MAX_VALUE,30));panel.add(field);}
    private static void button(JPanel panel,String text,String name,Runnable action){var b=new JButton(text);b.setAlignmentX(Component.LEFT_ALIGNMENT);b.setName(name);b.addActionListener(e->action.run());panel.add(b);}
}
