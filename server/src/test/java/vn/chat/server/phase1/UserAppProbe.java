package vn.chat.server.phase1;

import java.util.Map;

import com.google.gson.*;
import vn.chat.user.app.UserApp;
import vn.chat.user.bus.*;
import vn.chat.user.gui.chat.ChatPanel;
import vn.chat.user.gui.group.GroupDialog;
import vn.chat.user.navigation.MainFrame;
import vn.chat.user.net.ClientRuntime;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.*;

/** Test-only stdin driver around the real UserApp entry point, in its own JVM. */
public final class UserAppProbe {
    private static final Gson JSON=new Gson();
    public static void main(String[] args)throws Exception {
        System.setOut(new PrintStream(System.out,true,StandardCharsets.UTF_8));
        vn.chat.common.mock.MockDatabase.getInstance().clear();UserApp.main(new String[]{args[0]});
        try(var input=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8))){
            for(String line;(line=input.readLine())!=null;){JsonObject result=new JsonObject();try{result=action(JsonParser.parseString(line).getAsJsonObject());result.addProperty("ok",true);}catch(Throwable e){result.addProperty("ok",false);result.addProperty("error",e.toString());}System.out.println("@@GUI@@"+JSON.toJson(result));System.out.flush();}
        }finally{ClientRuntime.disable();edt(()->{for(Window w:Window.getWindows())w.dispose();return null;});System.exit(0);}
    }
    private static JsonObject action(JsonObject p)throws Exception {
        String op=p.get("op").getAsString();
        // Test fixtures for provoking a real candidate race; all follow-up recovery uses GUI controls.
        if(op.equals("prepareCandidate")){JsonObject r=new JsonObject();r.add("manifest",ClientRuntime.groupKeys().prepareRotation(p.get("group").getAsString(),"ADD",p.get("target").getAsLong()));return r;}
        if(op.equals("commitCandidate")){JsonObject r=new JsonObject();r.add("result",ClientRuntime.groupKeys().retryPending(p.get("operation").getAsString()));return r;}
        if(op.equals("apiRename")){try{new GroupBUS().renameGroup(p.get("group").getAsLong(),ClientRuntime.currentUser().getId(),"Không có quyền");throw new AssertionError("Unauthorized rename succeeded");}catch(ClientRuntime.RemoteFailure e){JsonObject r=new JsonObject();r.addProperty("code",e.code());return r;}}
        if(op.equals("burst")){var bus=new ChatBUS();for(int i=0;i<25;i++)bus.sendMessage(p.get("conversation").getAsLong(),ClientRuntime.currentUser().getId(),"Lịch sử trang "+i);return new JsonObject();}
        return edt(()->{
            JsonObject r=new JsonObject();MainFrame frame=main();ChatPanel chat=frame==null?null:(ChatPanel)find(frame,"U09Content");
            switch(op){
                case "login" -> {Window login=java.util.Arrays.stream(Window.getWindows()).filter(w->w.isShowing()&&find(w,"username")!=null).findFirst().orElseThrow();((JTextField)find(login,"username")).setText(p.get("username").getAsString());((JPasswordField)find(login,"password")).setText(System.getenv().getOrDefault("TV2_GUI_LOGIN_PASSWORD","Pass@123"));((JButton)find(login,"login")).doClick();}
                case "keysOpen" -> vn.chat.user.gui.group.E2eeKeysDialog.open(frame);
                case "keysUnlock" -> {var d=java.util.Arrays.stream(Window.getWindows()).filter(w->w.isShowing()&&find(w,"e2eeVaultPath")!=null).findFirst().orElseThrow();((JTextField)find(d,"e2eeVaultPath")).setText(p.get("path").getAsString());((JPasswordField)find(d,"e2eeVaultPassword")).setText(System.getenv("TV2_GUI_VAULT_PASSWORD"));((JCheckBox)find(d,"e2eeProvision")).setSelected(p.get("provision").getAsBoolean());((JButton)find(d,"e2eeUnlock")).doClick();}
                case "set" -> {Component c=null;for(Window w:Window.getWindows())if(w.isShowing()){var found=find(w,p.get("name").getAsString());if(found!=null)c=found;}if(c instanceof javax.swing.text.JTextComponent text)text.setText(p.get("value").getAsString());else if(c instanceof JComboBox<?> combo)combo.setSelectedIndex(p.get("index").getAsInt());else if(c instanceof JList<?> list)list.setSelectedIndex(p.get("index").getAsInt());else if(c instanceof AbstractButton b)b.setSelected(p.get("value").getAsBoolean());else throw new IllegalStateException("Field missing");}
                case "press" -> {AbstractButton button=null;for(Window w:Window.getWindows())if(w.isShowing()){var found=find(w,p.get("name").getAsString());if(found instanceof AbstractButton b)button=b;}if(button==null)throw new IllegalStateException("Button missing");AbstractButton captured=button;SwingUtilities.invokeLater(captured::doClick);}
                case "keysClose" -> {for(Window w:Window.getWindows())if(w instanceof vn.chat.user.gui.group.E2eeKeysDialog)w.dispose();}
                case "search" -> invoke(chat,"openSearchPanel",new Class[]{});
                case "members" -> ((GroupDialog.Page)field(chat,"groupPage")).showMembers();
                case "leaveDialog" -> {var page=field(chat,"groupPage");SwingUtilities.invokeLater(()->invoke(page,"showLeave",new Class[]{}));}
                case "open" -> {frame.showScreen(MainFrame.Screen.CHAT);chat.openDirectChat(p.get("target").getAsLong());frame.toFront();frame.requestFocus();}
                case "select" -> {invoke(chat,"selectConversation",new Class[]{long.class},p.get("conversation").getAsLong());frame.toFront();frame.requestFocus();}
                case "send" -> {((JTextArea)find(chat,"chatComposer")).setText(p.get("text").getAsString());((JButton)find(chat,"chatSend")).doClick();}
                case "older" -> ((JButton)find(chat,"chatOlder")).doClick();
                case "create" -> chat.openGroupCreation();
                case "candidate" -> {GroupDialog.Page page=(GroupDialog.Page)field(chat,"groupPage");((JTextField)field(page,"username")).setText(p.get("username").getAsString());invoke(page,"searchCandidate",new Class[]{boolean.class},p.has("adding")&&p.get("adding").getAsBoolean());}
                case "createSubmit" -> {var page=(GroupDialog.Page)field(chat,"groupPage");((JTextField)field(page,"groupName")).setText("Nhóm nghiệm thu PostgreSQL");((JButton)field(page,"create")).doClick();}
                case "manage" -> invoke(chat,"openGroupManagement",new Class[]{long.class},p.get("group").getAsLong());
                case "addDialog" -> {var page=field(chat,"groupPage");SwingUtilities.invokeLater(()->invoke(page,"showAdd",new Class[]{}));}
                case "assignDialog" -> {var page=field(chat,"groupPage");var info=(GroupBUS.GroupInfo)field(page,"info");var member=info.members().stream().filter(m->m.id()==p.get("target").getAsLong()).findFirst().orElseThrow();SwingUtilities.invokeLater(()->invoke(page,"showAssign",new Class[]{GroupBUS.Member.class},member));}
                case "click" -> {String title=p.get("text").getAsString();AbstractButton button=null;for(Window w:Window.getWindows())if(w.isShowing()){var found=button(w,title);if(found!=null)button=found;}if(button==null)throw new IllegalStateException("Button missing: "+title);AbstractButton captured=button;SwingUtilities.invokeLater(captured::doClick);}
                case "focus" -> {frame.toFront();frame.requestFocus();}
                case "screen" -> frame.showScreen(MainFrame.Screen.valueOf(p.get("screen").getAsString()));
                case "cycle" -> {Container parent=chat.getParent();parent.remove(chat);parent.add(chat,"CHAT");frame.showScreen(MainFrame.Screen.CHAT);parent.revalidate();}
                case "capture" -> {Path file=Path.of(p.get("path").getAsString());Files.createDirectories(file.getParent());Container c=frame.getContentPane();if(p.has("keys")&&p.get("keys").getAsBoolean())for(Window w:Window.getWindows())if(w.isShowing()&&w instanceof vn.chat.user.gui.group.E2eeKeysDialog d)c=d.getContentPane();BufferedImage image;if(p.has("screen")&&p.get("screen").getAsBoolean()){if(!frame.isActive())throw new IllegalStateException("Own UserApp window must be active for screen evidence");image=new Robot().createScreenCapture(frame.getBounds());}else{image=new BufferedImage(c.getWidth(),c.getHeight(),BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();JViewport viewport=chat==null?null:((JScrollPane)field(chat,"messageScroll")).getViewport();int mode=viewport==null?0:viewport.getScrollMode();try{if(viewport!=null)viewport.setScrollMode(JViewport.SIMPLE_SCROLL_MODE);c.printAll(g);}finally{if(viewport!=null)viewport.setScrollMode(mode);g.dispose();}}javax.imageio.ImageIO.write(image,"png",file.toFile());}
                case "snapshot" -> {
                    r.addProperty("main",frame!=null);r.addProperty("inbox",ClientRuntime.chatMessages().size());
                    var count=ClientRuntime.class.getDeclaredField("packetListeners");count.setAccessible(true);r.addProperty("listeners",((java.util.Collection<?>)count.get(null)).size());
                    JsonArray dialogs=new JsonArray();for(Window w:Window.getWindows())if(w.isShowing()&&w instanceof JDialog d){dialogs.add(d.getTitle());}r.add("dialogs",dialogs);
                    r.addProperty("unlocked",ClientRuntime.groupKeysUnlocked());
                    for(Window w:Window.getWindows())if(w.isShowing()&&w instanceof vn.chat.user.gui.account.LoginFrame)r.addProperty("loginState",field(w,"state").toString());
                    for(Window w:Window.getWindows())if(w.isShowing()&&find(w,"e2eeStatus") instanceof JTextArea status){r.addProperty("keyOwnerCorrect",w.getOwner()==frame);r.addProperty("keyStatus",status.getText());r.addProperty("fingerprint",((JTextArea)find(w,"e2eeOwnFingerprint")).getText());r.addProperty("leaveRequests",((JList<?>)find(w,"e2eeLeaveRequests")).getModel().getSize());}
                    if(chat!=null){r.addProperty("selected",(Long)field(chat,"selectedId"));r.addProperty("error",((JLabel)field(chat,"serverError")).getText());r.addProperty("composerEnabled",((JTextArea)field(chat,"composer")).isEnabled());r.addProperty("sendEnabled",((JButton)field(chat,"send")).isEnabled());r.addProperty("older",((JButton)field(chat,"older")).isVisible());r.addProperty("active",frame.isActive());
                        Long highlighted=(Long)field(chat,"highlightedMessage");r.addProperty("highlight",highlighted);
                        Component focused=highlighted==null?null:find(chat,"focusedMessage_"+highlighted);
                        r.addProperty("focusRendered",focused!=null&&focused.isShowing());
                        r.addProperty("focusVisible",focused instanceof JComponent row&&row.isShowing()&&!row.getVisibleRect().isEmpty());
                        if(focused!=null){
                            JScrollPane pane=(JScrollPane)field(chat,"messageScroll");JViewport viewport=pane.getViewport();
                            JsonObject geometry=new JsonObject();geometry.addProperty("row",focused.getBounds().toString());
                            geometry.addProperty("inViewport",SwingUtilities.convertRectangle(focused.getParent(),focused.getBounds(),viewport).toString());
                            geometry.addProperty("viewPosition",viewport.getViewPosition().toString());geometry.addProperty("extent",viewport.getExtentSize().toString());
                            geometry.addProperty("viewSize",viewport.getViewSize().toString());r.add("focusGeometry",geometry);
                        }
                        JsonArray matches=new JsonArray();collectNames(chat,matches,"searchResult_");r.add("searchResults",matches);JsonArray globalMatches=new JsonArray();collectNames(chat,globalMatches,"globalMessageConversation_");r.add("globalSearchResults",globalMatches);JsonObject globalCounts=new JsonObject();for(var entry:((Map<Long,JsonObject>)field(field(chat,"globalSearch"),"groups")).entrySet())globalCounts.addProperty(Long.toString(entry.getKey()),entry.getValue().get("matchCount").getAsLong());r.add("globalCounts",globalCounts);
                        r.addProperty("sendError",(String)field(chat,"sendError"));r.addProperty("composer",((JTextArea)field(chat,"composer")).getText());
                        JsonArray items=new JsonArray();for(var item:(List<ChatBUS.ConversationItem>)field(chat,"allItems")){JsonObject c=new JsonObject();c.addProperty("id",item.id());c.addProperty("title",item.title());c.addProperty("preview",item.preview());items.add(c);}r.add("items",items);
                        JsonArray rows=new JsonArray();for(var m:(List<ChatBUS.ThreadMessage>)field(chat,"displayedMessages")){JsonObject row=new JsonObject();row.addProperty("id",m.id());row.addProperty("content",m.content());JsonArray receipts=new JsonArray();for(var receipt:m.receipts())receipts.add(receipt.status().name());row.add("receipts",receipts);rows.add(row);}r.add("messages",rows);
                        GroupDialog.Page page=(GroupDialog.Page)field(chat,"groupPage");if(page!=null){r.addProperty("group",page.getGroupId());GroupBUS.GroupInfo info=(GroupBUS.GroupInfo)field(page,"info");if(info!=null){r.addProperty("admin",info.admin());r.addProperty("adminCount",info.adminCount());r.addProperty("members",info.members().size());}}
                    }
                }
                default -> throw new IllegalArgumentException(op);
            }return r;
        });
    }
    private static MainFrame main(){for(Window w:Window.getWindows())if(w instanceof MainFrame f&&w.isShowing())return f;return null;}
    private static void collectNames(Component c,JsonArray names,String prefix){if(c.getName()!=null&&c.getName().startsWith(prefix))names.add(c.getName());if(c instanceof Container parent)for(Component child:parent.getComponents())collectNames(child,names,prefix);}
    private static Component find(Component root,String name){if(name.equals(root.getName()))return root;if(root instanceof Container c)for(Component child:c.getComponents()){var found=find(child,name);if(found!=null)return found;}return null;}
    private static AbstractButton button(Component root,String text){if(root instanceof AbstractButton b&&b.isShowing()&&b.isEnabled()&&text.equals(b.getText()))return b;if(root instanceof Container c)for(Component child:c.getComponents()){var found=button(child,text);if(found!=null)return found;}return null;}
    private static Object field(Object object,String name){try{var f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(object);}catch(Exception e){throw new IllegalStateException(e);}}
    private static void invoke(Object object,String name,Class<?>[] types,Object... args){try{var m=object.getClass().getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(object,args);}catch(Exception e){throw new IllegalStateException(e);}}
    private static <T>T edt(Callable<T> task)throws Exception{FutureTask<T> future=new FutureTask<>(task);SwingUtilities.invokeAndWait(future);return future.get(4,TimeUnit.SECONDS);}
}
