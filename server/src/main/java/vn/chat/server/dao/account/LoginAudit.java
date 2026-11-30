package vn.chat.server.dao.account;

import org.hibernate.Session;
import vn.chat.server.entity.AccountEntity;

/** Hai bảng dùng chung được ghi nguyên tử; mặc định CURRENT_TIMESTAMP là thời điểm transaction DB. */
public final class LoginAudit {
    private LoginAudit() { }
    public static void record(Session session,AccountEntity account,String ip,String device){
        session.createNativeMutationQuery("""
                INSERT INTO login_history(user_id,username,full_name,ip_address,device_info)
                VALUES(:id,:username,:name,:ip,:device)
                """)
                .setParameter("id",account.id).setParameter("username",account.username)
                .setParameter("name",account.fullName).setParameter("ip",ip).setParameter("device",device).executeUpdate();
        session.createNativeMutationQuery("INSERT INTO app_open_events(user_id) VALUES(:id)")
                .setParameter("id",account.id).executeUpdate();
    }
}
