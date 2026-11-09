package vn.chat.admin.dao;

import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.LoginHistory;

import java.time.LocalDateTime;
import java.util.List;

public class LoginHistoryDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public List<LoginHistory> findLoginHistories(Long userId, LocalDateTime from, LocalDateTime to) {
        return db.getLoginHistories();
    }
}
