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
        if(op.equals("apiSend")){JsonObject r=new JsonObject();try{ClientRuntime.call("MESSAGE_SEND",vn.chat.user.net.RemoteChatData.data("conversationId",p.get("conversation").getAsLong(),"content","forged send after relationship change"));r.addProperty("code","OK");}catch(ClientRuntime.RemoteFailure e){r.addProperty("code",e.code());}return r;}
        // Test fixtures for provoking a real candidate race; all follow-up recovery uses GUI controls.
        if(op.equals("prepareCandidate")){JsonObject r=new JsonObject();r.add("manifest",ClientRuntime.groupKeys().prepareRotation(p.get("group").getAsString(),"ADD",p.get("target").getAsLong()));return r;}
        if(op.equals("commitCandidate")){JsonObject r=new JsonObject();r.add("result",ClientRuntime.groupKeys().retryPending(p.get("operation").getAsString()));return r;}
        if(op.equals("apiRename")){try{new GroupBUS().renameGroup(p.get("group").getAsLong(),ClientRuntime.currentUser().getId(),"Không có quyền");throw new AssertionError("Unauthorized rename succeeded");}catch(ClientRuntime.RemoteFailure e){JsonObject r=new JsonObject();r.addProperty("code",e.code());return r;}}
        if(op.equals("burst")){var bus=new ChatBUS();for(int i=0;i<25;i++)bus.sendMessage(p.get("conversation").getAsLong(),ClientRuntime.currentUser().getId(),"Lịch sử trang "+i);return new JsonObject();}
        return edt(()->{
            JsonObject r=new JsonObject();MainFrame frame=main();ChatPanel chat=frame==null?null:(ChatPanel)find(frame,"U09Content");
            switch(op){
                case "login" -> {Window login=java.util.Arrays.stream(Window.getWindows()).filter(w->w.isShowing()&&find(w,"username")!=null).findFirst().orElseThrow();((JTextField)find(login,"username")).setText(p.get("username").getAsString());((JPasswordField)find(login,"password")).setText(System.getenv().getOrDefault("TV2_GUI_LOGIN_PASSWORD","Pass@123"));((JButton)find(login,"login")).doClick();}
                case "keysOpen" -> {frame.showScreen(MainFrame.Screen.SETTINGS);((JButton)find(frame,"settingsSecurity")).doClick();}
                case "keysMigrate" -> {var d=java.util.Arrays.stream(Window.getWindows()).filter(w->w.isShowing()&&find(w,"e2eeVaultPath")!=null).findFirst().orElseThrow();if(find(d,"e2eeAdvancedToggle") instanceof JToggleButton toggle&&!toggle.isSelected())toggle.doClick();((JTextField)find(d,"e2eeVaultPath")).setText(p.get("path").getAsString());((JPasswordField)find(d,"e2eeVaultPassword")).setText(System.getenv("TV2_GUI_VAULT_PASSWORD"));((JButton)find(d,"e2eeMigrate")).doClick();}
                case "set" -> {Component c=null;for(Window w:Window.getWindows())if(w.isShowing()){var found=find(w,p.get("name").getAsString());if(found!=null)c=found;}if(c instanceof javax.swing.text.JTextComponent text)text.setText(p.get("value").getAsString());else if(c instanceof JComboBox<?> combo)combo.setSelectedIndex(p.get("index").getAsInt());else if(c instanceof JList<?> list)list.setSelectedIndex(p.get("index").getAsInt());else if(c instanceof AbstractButton b)b.setSelected(p.get("value").getAsBoolean());else throw new IllegalStateException("Field missing");}
                case "press" -> {AbstractButton button=null;for(Window w:Window.getWindows())if(w.isShowing()){var found=find(w,p.get("name").getAsString());if(found instanceof AbstractButton b)button=b;}if(button==null)throw new IllegalStateException("Button missing");AbstractButton captured=button;SwingUtilities.invokeLater(captured::doClick);}
                case "keysTab" -> {for(Window w:Window.getWindows())if(w.isShowing()&&find(w,"e2eeTabs") instanceof JTabbedPane tabs){if(find(w,"e2eeAdvancedToggle") instanceof JToggleButton toggle&&!toggle.isSelected())toggle.doClick();tabs.setSelectedIndex(p.get("index").getAsInt());}}
                case "keysClose" -> {for(Window w:Window.getWindows())if(w instanceof vn.chat.user.gui.group.E2eeKeysDialog)w.dispose();frame.showScreen(MainFrame.Screen.CHAT);}
                case "search" -> invoke(chat,"openSearchPanel",new Class[]{});
                case "members" -> ((GroupDialog.Page)field(chat,"groupPage")).showMembers();
                case "leaveDialog" -> {var page=field(chat,"groupPage");SwingUtilities.invokeLater(()->invoke(page,"showLeave",new Class[]{}));}
                case "open" -> {frame.showScreen(MainFrame.Screen.CHAT);chat.openDirectChat(p.get("target").getAsLong());frame.toFront();frame.requestFocus();}
                case "select" -> {invoke(chat,"selectConversation",new Class[]{long.class},p.get("conversation").getAsLong());frame.toFront();frame.requestFocus();}
                case "send" -> {((javax.swing.text.JTextComponent)find(chat,"chatComposer")).setText(p.get("text").getAsString());((JButton)find(chat,"chatSend")).doClick();}
                case "older" -> ((JButton)find(chat,"chatOlder")).doClick();
                case "create" -> chat.openGroupCreation();
                case "candidate" -> {GroupDialog.Page page=(GroupDialog.Page)field(chat,"groupPage");((JTextField)field(page,"username")).setText(p.get("username").getAsString());invoke(page,"searchCandidate",new Class[]{boolean.class},p.has("adding")&&p.get("adding").getAsBoolean());}
                case "createSubmit" -> {var page=(GroupDialog.Page)field(chat,"groupPage");((JTextField)field(page,"groupName")).setText("Nhóm nghiệm thu PostgreSQL");((JButton)field(page,"create")).doClick();}
                case "manage" -> invoke(chat,"openGroupManagement",new Class[]{long.class},p.get("group").getAsLong());
                case "addDialog" -> {var page=field(chat,"groupPage");SwingUtilities.invokeLater(()->invoke(page,"showAdd",new Class[]{}));}
                case "assignDialog" -> {var page=field(chat,"groupPage");var info=(GroupBUS.GroupInfo)field(page,"info");var member=info.members().stream().filter(m->m.id()==p.get("target").getAsLong()).findFirst().orElseThrow();SwingUtilities.invokeLater(()->invoke(page,"showAssign",new Class[]{GroupBUS.Member.class},member));}
                case "click" -> {String title=p.get("text").getAsString();AbstractButton button=null;for(Window w:Window.getWindows())if(w.isShowing()){var found=button(w,title);if(found!=null)button=found;}if(button==null)throw new IllegalStateException("Button missing: "+title);AbstractButton captured=button;SwingUtilities.invokeLater(captured::doClick);}
                case "captureEmoji" -> {JPopupMenu menu=null;for(MenuElement element:MenuSelectionManager.defaultManager().getSelectedPath())if(element instanceof JPopupMenu m)menu=m;if(menu==null)throw new IllegalStateException("Emoji popup missing");BufferedImage image=new BufferedImage(menu.getWidth(),menu.getHeight(),BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();try{menu.printAll(g);}finally{g.dispose();}javax.imageio.ImageIO.write(image,"png",Path.of(p.get("path").getAsString()).toFile());}
                case "relationship" -> invoke(chat,"relationshipAction",new Class[]{long.class,String.class},p.get("conversation").getAsLong(),p.get("command").getAsString());
                case "emojiFilter" -> {for(MenuElement element:MenuSelectionManager.defaultManager().getSelectedPath())if(element instanceof JPopupMenu menu){((JToggleButton)find(menu,"emojiCategory_"+p.get("group").getAsInt())).doClick();((JTextField)find(menu,"emojiSearch")).setText(p.get("query").getAsString());}}
                case "securityCheck" -> {var dialog=new vn.chat.user.gui.group.E2eeKeysDialog(frame);dialog.setLocation(2000,2000);dialog.setVisible(true);((JToggleButton)find(dialog,"e2eeAdvancedToggle")).doClick();Rectangle area=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();r.addProperty("fits",area.contains(dialog.getBounds()));r.addProperty("decorated",!dialog.isUndecorated());Point before=dialog.getLocation();Component bar=find(dialog,"e2eeTitleBar");Point screen=bar.getLocationOnScreen();long when=System.currentTimeMillis();bar.dispatchEvent(new java.awt.event.MouseEvent(bar,java.awt.event.MouseEvent.MOUSE_PRESSED,when,0,8,8,screen.x+8,screen.y+8,1,false,java.awt.event.MouseEvent.BUTTON1));bar.dispatchEvent(new java.awt.event.MouseEvent(bar,java.awt.event.MouseEvent.MOUSE_DRAGGED,when+1,java.awt.event.InputEvent.BUTTON1_DOWN_MASK,8,8,screen.x-7,screen.y-2,0,false,java.awt.event.MouseEvent.NOBUTTON));r.addProperty("moves",!before.equals(dialog.getLocation()));((JButton)find(dialog,"e2eeClose")).doClick();r.addProperty("closed",!dialog.isDisplayable());}
                case "resizeSearch" -> {var split=(JSplitPane)find(chat,"chatSearchSplit");split.setDividerLocation(p.get("width").getAsInt());frame.validate();r.addProperty("width",split.getLeftComponent().getWidth());r.addProperty("searchWidth",split.getRightComponent().getWidth());}
                case "closeSearch" -> invoke(chat,"closeSearchPanel",new Class[]{});
                case "resizeConversationList" -> {var split=(JSplitPane)find(chat,"chatConversationSplit");split.setDividerLocation(p.get("width").getAsInt());frame.validate();r.addProperty("width",split.getLeftComponent().getWidth());r.addProperty("chatWidth",split.getRightComponent().getWidth());}
                case "emoji" -> invoke(chat,"showEmoji",new Class[]{});
                case "focus" -> {frame.toFront();frame.requestFocus();}
                case "screen" -> frame.showScreen(MainFrame.Screen.valueOf(p.get("screen").getAsString()));
                case "cycle" -> {Container parent=chat.getParent();parent.remove(chat);parent.add(chat,"CHAT");frame.showScreen(MainFrame.Screen.CHAT);parent.revalidate();}
                case "capture" -> {Path file=Path.of(p.get("path").getAsString());Files.createDirectories(file.getParent());Container c=frame.getContentPane();if(p.has("keys")&&p.get("keys").getAsBoolean())for(Window w:Window.getWindows())if(w.isShowing()&&w instanceof vn.chat.user.gui.group.E2eeKeysDialog d)c=d.getContentPane();BufferedImage image;if(p.has("screen")&&p.get("screen").getAsBoolean()){if(!frame.isActive())throw new IllegalStateException("Own UserApp window must be active for screen evidence");image=new Robot().createScreenCapture(frame.getBounds());}else{image=new BufferedImage(c.getWidth(),c.getHeight(),BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();JViewport viewport=chat==null?null:((JScrollPane)field(chat,"messageScroll")).getViewport();int mode=viewport==null?0:viewport.getScrollMode();try{if(viewport!=null)viewport.setScrollMode(JViewport.SIMPLE_SCROLL_MODE);c.printAll(g);}finally{if(viewport!=null)viewport.setScrollMode(mode);g.dispose();}}javax.imageio.ImageIO.write(image,"png",file.toFile());}
                case "snapshot" -> {
                    if(chat!=null){Component locked=find(chat,"chatLockedNotice"),unblock=find(chat,"chatUnblock");r.addProperty("lockedNotice",locked!=null&&locked.isShowing());r.addProperty("unblockVisible",unblock!=null&&unblock.isShowing());}
                    r.addProperty("emojiPopup",java.util.Arrays.stream(MenuSelectionManager.defaultManager().getSelectedPath()).anyMatch(e->e.getComponent().getName()!=null&&e.getComponent().getName().equals("emojiPicker")));
                    if(chat!=null)r.addProperty("composerText",((javax.swing.text.JTextComponent)field(chat,"composer")).getText());
                    if(ClientRuntime.groupKeysUnlocked()){var trust=new JsonObject();for(var device:ClientRuntime.groupKeys().trustedDevices()){var d=device.getAsJsonObject();trust.addProperty(d.get("userId").getAsString(),d.get("verified").getAsBoolean()?"VERIFIED":"TOFU");}r.add("trust",trust);}
                    r.addProperty("keyFailure",ClientRuntime.groupKeyFailure());if(ClientRuntime.groupKeysUnlocked()){r.addProperty("fingerprint",vn.chat.common.crypto.EpochCrypto.fingerprint(ClientRuntime.groupKeys().device()));r.addProperty("automaticVault",ClientRuntime.automaticGroupVaultPath().toString());}r.addProperty("main",frame!=null);if(frame!=null){r.addProperty("legacySecurityShortcut",find(frame,"openE2eeSecurity")!=null);Component leaves=find(frame,"groupLeaveRequests");r.addProperty("leaveRequests",leaves instanceof JPanel panel&&panel.getClientProperty("requestCount") instanceof Number count?count.intValue():0);}r.addProperty("inbox",ClientRuntime.chatMessages().size());
                    var count=ClientRuntime.class.getDeclaredField("packetListeners");count.setAccessible(true);r.addProperty("listeners",((java.util.Collection<?>)count.get(null)).size());
                    JsonArray dialogs=new JsonArray();for(Window w:Window.getWindows())if(w.isShowing()&&w instanceof JDialog d){dialogs.add(d.getTitle());}r.add("dialogs",dialogs);
                    r.addProperty("unlocked",ClientRuntime.groupKeysUnlocked());
                    for(Window w:Window.getWindows())if(w.isShowing()&&w instanceof vn.chat.user.gui.account.LoginFrame)r.addProperty("loginState",field(w,"state").toString());
                    for(Window w:Window.getWindows())if(w.isShowing()&&find(w,"e2eeStatus") instanceof JTextArea status){r.addProperty("keyOwnerCorrect",w.getOwner()==frame);r.addProperty("keyStatus",status.getText());r.addProperty("fingerprint",((JTextArea)find(w,"e2eeOwnFingerprint")).getText());r.addProperty("advanced",((JToggleButton)find(w,"e2eeAdvancedToggle")).isSelected());r.addProperty("technicalVisible",find(w,"e2eeVaultPath").isShowing()||find(w,"e2eeExpectedFingerprint").isShowing()||find(w,"e2eeConflictGroup").isShowing());r.addProperty("securityDialogHeight",w.getHeight());r.addProperty("summary",((JLabel)find(w,"e2eeDeviceStatus")).getText());}
                    if(chat!=null){r.addProperty("selected",(Long)field(chat,"selectedId"));r.addProperty("error",((JLabel)field(chat,"serverError")).getText());r.addProperty("composerEnabled",((javax.swing.text.JTextComponent)field(chat,"composer")).isEnabled());r.addProperty("sendEnabled",((JButton)field(chat,"send")).isEnabled());r.addProperty("older",((JButton)field(chat,"older")).isVisible());r.addProperty("active",frame.isActive());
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
                        r.addProperty("sendError",(String)field(chat,"sendError"));r.addProperty("composer",((javax.swing.text.JTextComponent)field(chat,"composer")).getText());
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
    private static AbstractButton button(Component root,String text){if(root instanceof AbstractButton b&&b.isShowing()&&b.isEnabled()&&(text.equals(b.getText())||text.equals(b.getClientProperty("emoji.unicode"))))return b;if(root instanceof Container c)for(Component child:c.getComponents()){var found=button(child,text);if(found!=null)return found;}return null;}
    private static Object field(Object object,String name){try{var f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(object);}catch(Exception e){throw new IllegalStateException(e);}}
    private static void invoke(Object object,String name,Class<?>[] types,Object... args){try{var m=object.getClass().getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(object,args);}catch(Exception e){throw new IllegalStateException(e);}}
    private static <T>T edt(Callable<T> task)throws Exception{FutureTask<T> future=new FutureTask<>(task);SwingUtilities.invokeAndWait(future);return future.get(4,TimeUnit.SECONDS);}
}
