package vn.chat.server.dao.account;

import jakarta.persistence.LockModeType;
import org.hibernate.Session;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.entity.AccountEntity;
import java.util.Locale;

/** DAO tài khoản phía server. Mỗi caller quyết định ranh giới transaction của nghiệp vụ. */
public final class AccountRepository {
    public AccountEntity byEmail(String email) {
        return HibernateUtil.inTransaction(session -> session.createQuery(
                "from AccountEntity where lower(email)=:email",AccountEntity.class)
                .setParameter("email",email.toLowerCase(Locale.ROOT)).uniqueResult());
    }
    public AccountEntity byUsername(String username) {
        return HibernateUtil.inTransaction(session -> session.createQuery(
                "from AccountEntity where lower(username)=:name", AccountEntity.class)
                .setParameter("name", username.toLowerCase(Locale.ROOT)).uniqueResult());
    }
    public AccountEntity byId(long id) {
        return HibernateUtil.inTransaction(session -> session.find(AccountEntity.class, id));
    }
    public AccountEntity locked(Session session, long id) {
        return session.find(AccountEntity.class, id, LockModeType.PESSIMISTIC_WRITE);
    }
    public void setOnline(long id, boolean online) {
        HibernateUtil.inTransaction(session -> {
            AccountEntity account = locked(session, id);
            if (account != null) account.online = online;
            return null;
        });
    }
}
