package vn.chat.admin.dao;

import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.User;

import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class StatisticsDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public List<User> findNewUsers(LocalDate from, LocalDate to) {
        return db.getUsers();
    }

    public Map<LocalDate, Integer> countRegistrationsByDay(LocalDate from, LocalDate to) {
        Map<LocalDate, Integer> map = new HashMap<>();
        map.put(LocalDate.now(), 5);
        return map;
    }

    public Map<String, Integer> calculateFriendDistribution(long userId) {
        Map<String, Integer> map = new HashMap<>();
        map.put("Bạn bè trực tiếp (Bậc 1)", 5);
        map.put("Bạn của bạn (Bậc 2)", 12);
        return map;
    }

    public Map<Integer, Integer> countActivityByHour(LocalDate date) {
        Map<Integer, Integer> map = new HashMap<>();
        map.put(8, 10);
        map.put(14, 25);
        map.put(20, 40);
        return map;
    }
}
