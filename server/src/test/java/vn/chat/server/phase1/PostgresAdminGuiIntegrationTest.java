package vn.chat.server.phase1;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.admin.net.AdminRuntime;
import vn.chat.admin.bus.*;
import vn.chat.admin.dao.AdminUserDAO;
import vn.chat.admin.navigation.AdminFrame;
import vn.chat.common.mock.MockDatabase;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import static vn.chat.server.phase1.PostgresSpamIntegrationTest.edt;
import static org.junit.jupiter.api.Assertions.*;

/** Kiểm tra DTO/DAO/BUS và khung Admin thật với MockDatabase rỗng. */
@Timeout(40)
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresAdminGuiIntegrationTest extends PostgresServerSupport {
    @BeforeEach void runtime(){MockDatabase.getInstance().clear();AdminRuntime.enable(trustedContext,"localhost",server.port());AdminRuntime.login("admin","Admin@123");AdminUserDAO.invalidateCache();}
    @AfterEach void cleanup()throws Exception{edt(()->{for(var w:Window.getWindows())if(w instanceof AdminFrame)w.dispose();return null;});AdminRuntime.disable();AdminUserDAO.invalidateCache();}
    @Test void adminScreensA01A02A04ToA09RenderUsingServerData()throws Exception{
        var created=AdminRuntime.call("ADMIN_USER_CREATE",AdminRuntime.data("username","integration_admin_ui","fullName","Người dùng kiểm thử ghép","email","integration_admin_ui@example.com","password","Pass@123","gender","OTHER")).getAsJsonObject("user");
        assertTrue(new AdminUserBUS().getUserByUsername("integration_admin_ui").isPresent());
        assertTrue(new LoginHistoryBUS().getAllLoginHistories().stream().anyMatch(h->h.getUsername().equals("admin")));
        assertEquals(10,new SpamBUS().getAllReports().size());
        var statistics=new StatisticsBUS();
        assertTrue(statistics.getNewRegistrations(null,null,"",StatisticsBUS.UserSort.CREATED_NEWEST).stream().anyMatch(u->u.getId()==created.get("id").getAsLong()));
        assertEquals(12,statistics.getMonthlyRegistrations(2026).length);assertEquals(12,statistics.getMonthlyActiveUsers(2026).length);
        assertTrue(MockDatabase.getInstance().getUsers().isEmpty());
        AdminFrame frame=edt(()->{var f=new AdminFrame();f.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);f.setVisible(true);return f;});
        try{
            for(String card:new String[]{"USER","LOGIN","SPAM","REG","REG_CHART","FRIEND_STATS","ACT_STATS","ACT_CHART"}){
                edt(()->{frame.selectMenu(card);assertEquals(card,frame.getCurrentCardName());assertTrue(visibleTables(frame)>0,"Không có bảng/biểu đồ dữ liệu ở "+card);return null;});
            }
            edt(()->{frame.selectMenu("SPAM");var shot=new BufferedImage(frame.getWidth(),frame.getHeight(),BufferedImage.TYPE_INT_RGB);var g=shot.createGraphics();frame.paint(g);g.dispose();var path=Path.of("target/team-integration/admin-postgres.png");Files.createDirectories(path.getParent());javax.imageio.ImageIO.write(shot,"png",path.toFile());return null;});
        }finally{edt(()->{frame.dispose();return null;});}
    }
    private static int visibleTables(Container c){int count=0;for(var child:c.getComponents()){if(child instanceof JTable t&&t.isShowing()&&t.getRowCount()>0)count++;if(child instanceof org.jfree.chart.ChartPanel chart&&chart.isShowing())count++;if(child instanceof Container nested)count+=visibleTables(nested);}return count;}
}
