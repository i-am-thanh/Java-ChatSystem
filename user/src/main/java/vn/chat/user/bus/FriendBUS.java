package vn.chat.user.bus;

import vn.chat.common.model.FriendRequest;
import vn.chat.common.model.User;
import vn.chat.user.dao.FriendDAO;
import vn.chat.user.net.ClientRuntime;

import java.util.List;
import java.util.Comparator;
import java.util.Locale;
import java.text.Normalizer;
import java.time.LocalDateTime;
import vn.chat.common.enums.AccountStatus;

/**
 * FriendBUS - Xử lý nghiệp vụ quản lý bạn bè và kết bạn.
 * Phân công: [TV1] Phụ trách chính (U05, U06, U07, U08)
 */
public class FriendBUS {

    private final FriendDAO friendDAO;
    private final Object session=ClientRuntime.sessionToken();
    public FriendBUS() { this(new FriendDAO()); }
    public FriendBUS(FriendDAO dao) { friendDAO = java.util.Objects.requireNonNull(dao); }

    public record Person(long id, String name, String username, boolean online) { }
    public record Snapshot(List<Person> friends, List<Person> blocked, int incoming) {
        public Snapshot { friends = List.copyOf(friends); blocked = List.copyOf(blocked); }
    }
    public record Invite(long id, Person person, LocalDateTime createdAt) { }
    public record RequestSnapshot(List<Invite> received, List<Invite> sent) {
        public RequestSnapshot { received = List.copyOf(received); sent = List.copyOf(sent); }
    }
    public enum Relation { NONE, FRIEND, SENT, RECEIVED }
    public record SearchResult(Person person, Relation relation, long requestId) { }

    public List<SearchResult> searchUsers(long actorId, String keyword) {
        if(session!=null)return List.of(ClientRuntime.JSON.fromJson(ClientRuntime.pagesForSession(session,"USER_SEARCH",ClientRuntime.data("keyword",keyword),"results").get("results"),SearchResult[].class));
        synchronized (ChatBUS.WRITE_LOCK) {
            requireActive(actorId);
            String term = keyword == null ? "" : keyword.trim();
            if (term.isEmpty()) throw new IllegalArgumentException("Nhập username hoặc email để tìm kiếm.");
            if (term.contains("@") && !term.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"))
                throw new IllegalArgumentException("Email chưa đúng định dạng. Ví dụ: ban@gmail.com.");
            return friendDAO.searchUsers(actorId, term, term.contains("@")).stream().map(u -> {
                FriendRequest sent = friendDAO.pendingBetween(actorId, u.getId(), true);
                FriendRequest received = friendDAO.pendingBetween(actorId, u.getId(), false);
                Relation relation = friendDAO.areFriends(actorId, u.getId()) ? Relation.FRIEND
                        : sent != null ? Relation.SENT : received != null ? Relation.RECEIVED : Relation.NONE;
                long requestId = sent != null ? sent.getId() : received != null ? received.getId() : -1;
                return new SearchResult(new Person(u.getId(), u.getFullName(), u.getUsername(), u.isOnline()), relation, requestId);
            }).toList();
        }
    }

    public RequestSnapshot loadRequests(long userId) {
        if(session!=null)return ClientRuntime.JSON.fromJson(ClientRuntime.pagesForSession(session,"FRIEND_REQUEST_LIST",ClientRuntime.data(),"received","sent"),RequestSnapshot.class);
        synchronized (ChatBUS.WRITE_LOCK) {
            requireActive(userId);
            return new RequestSnapshot(invites(friendDAO.findPending(userId, true), true),
                    invites(friendDAO.findPending(userId, false), false));
        }
    }

    private List<Invite> invites(List<FriendRequest> requests, boolean received) {
        return requests.stream().map(r -> {
            User u = friendDAO.findUser(received ? r.getSenderId() : r.getReceiverId());
            return new Invite(r.getId(), new Person(u.getId(), u.getFullName(), u.getUsername(), u.isOnline()), r.getCreatedAt());
        }).toList();
    }

    public RequestSnapshot respond(long actorId, long requestId, boolean accept) {
        if(session!=null){
            var payload=ClientRuntime.data("requestId",Long.toString(requestId));payload.addProperty("accept",accept);
            ClientRuntime.callForSession(session,"FRIEND_REQUEST_RESPOND",payload);return loadRequests(actorId);
        }
        synchronized (ChatBUS.WRITE_LOCK) {
            requireActive(actorId);
            if (!friendDAO.updateReceived(actorId, requestId, accept)) throw new IllegalStateException("Lời mời này không còn khả dụng. Danh sách đã cập nhật.");
            return loadRequests(actorId);
        }
    }

    public RequestSnapshot cancelRequest(long actorId, long requestId) {
        if(session!=null){ClientRuntime.callForSession(session,"FRIEND_REQUEST_CANCEL",ClientRuntime.data("requestId",Long.toString(requestId)));return loadRequests(actorId);}
        synchronized (ChatBUS.WRITE_LOCK) {
            requireActive(actorId);
            if (!friendDAO.cancelSent(actorId, requestId)) throw new IllegalStateException("Lời mời này không còn khả dụng. Danh sách đã cập nhật.");
            return loadRequests(actorId);
        }
    }

    public Snapshot load(long userId) {
        if(session!=null)return ClientRuntime.JSON.fromJson(ClientRuntime.pagesForSession(session,"FRIEND_LIST",ClientRuntime.data(),"friends","blocked"),Snapshot.class);
        synchronized (ChatBUS.WRITE_LOCK) {
            requireActive(userId);
            return new Snapshot(people(friendDAO.findFriendsByUserId(userId)), people(friendDAO.findBlockedByUserId(userId)),
                    friendDAO.countIncomingRequests(userId));
        }
    }

    private static List<Person> people(List<User> users) {
        return users.stream().map(u -> new Person(u.getId(), u.getFullName() == null ? u.getUsername() : u.getFullName(),
                        u.getUsername(), u.isOnline() && u.getStatus() == AccountStatus.ACTIVE))
                .sorted(Comparator.comparing((Person p) -> normalize(p.name())).thenComparingLong(Person::id)).toList();
    }

    public static String normalize(String text) {
        return Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT).trim();
    }

    public static List<Person> filter(List<Person> source, String keyword) {
        String query = normalize(keyword);
        return source.stream().filter(p -> normalize(p.name()).contains(query)).toList();
    }

    public Snapshot unblock(long userId, long targetId) {
        if(session!=null)return remoteRelationship("USER_UNBLOCK",targetId);
        synchronized (ChatBUS.WRITE_LOCK) {
            validateTarget(userId, targetId);
            if (!friendDAO.unblock(userId, targetId)) throw new IllegalStateException("Chưa thể bỏ chặn. Vui lòng thử lại.");
            return load(userId);
        }
    }

    private void requireActive(long id) {
        User user = friendDAO.findUser(id);
        if (user == null || user.getStatus() != AccountStatus.ACTIVE) throw new IllegalStateException("Tài khoản hiện không thể thực hiện thao tác này.");
    }

    private void validateTarget(long actor, long target) {
        requireActive(actor);
        if (actor == target || friendDAO.findUser(target) == null) throw new IllegalArgumentException("Người dùng không hợp lệ.");
    }

    /**
     * Lấy quan hệ bạn bè hai chiều, loại người đã chặn hoặc chặn mình (U05).
     */
    public List<User> getFriends(long userId) {
        if(session!=null)return load(userId).friends().stream().map(p->{User u=new User();u.setId(p.id());u.setFullName(p.name());u.setUsername(p.username());u.setOnline(p.online());return u;}).toList();
        synchronized (ChatBUS.WRITE_LOCK) { requireActive(userId); return friendDAO.findFriendsByUserId(userId); }
    }

    /** Gửi lời mời V1 sau khi DAO kiểm tra quan hệ, chặn và lời mời trùng. */
    public boolean sendFriendRequest(long senderId, long receiverId) {
        if(session!=null){
            try{ClientRuntime.callForSession(session,"FRIEND_REQUEST_SEND",ClientRuntime.data("targetId",Long.toString(receiverId)));return true;}
            catch(ClientRuntime.RemoteFailure e){if(List.of("CONFLICT","INVALID_REQUEST","NOT_FOUND","UNAVAILABLE").contains(e.code()))return false;throw e;}
        }
        synchronized (ChatBUS.WRITE_LOCK) {
            requireActive(senderId);
            return friendDAO.insertFriendRequest(senderId, receiverId);
        }
    }

    /**
     * [TV1] Hủy kết bạn hoặc chặn người dùng (U08) qua phiên đã tạo BUS
     */
    public boolean unfriendOrBlock(long userId, long targetId, boolean block) {
        if(session!=null){remoteRelationship(block?"USER_BLOCK":"FRIEND_REMOVE",targetId);return true;}
        synchronized (ChatBUS.WRITE_LOCK) {
            validateTarget(userId, targetId);
            return friendDAO.removeFriendshipOrBlock(userId, targetId, block);
        }
    }

    /** Thao tác U08 với kiểm tra dữ liệu mới nhất để tránh báo thành công giả khi kết quả đã cũ. */
    public Snapshot changeRelationship(long userId, long targetId, boolean block) {
        if(session!=null){
            Snapshot before=load(userId);
            if(block&&before.blocked().stream().anyMatch(p->p.id()==targetId))throw new AlreadyBlockedException(before);
            if(before.friends().stream().noneMatch(p->p.id()==targetId))throw new IllegalStateException("Quan hệ bạn bè không còn khả dụng.");
            return remoteRelationship(block?"USER_BLOCK":"FRIEND_REMOVE",targetId);
        }
        synchronized (ChatBUS.WRITE_LOCK) {
            validateTarget(userId, targetId);
            Snapshot before = load(userId);
            if (block && before.blocked().stream().anyMatch(p -> p.id() == targetId))
                throw new AlreadyBlockedException(before);
            if (before.friends().stream().noneMatch(p -> p.id() == targetId))
                throw new IllegalStateException("Quan hệ bạn bè không còn khả dụng.");
            if (!friendDAO.removeFriendshipOrBlock(userId, targetId, block))
                throw new IllegalStateException("Chưa thể hoàn tất. Vui lòng thử lại.");
            return load(userId);
        }
    }

    public static final class AlreadyBlockedException extends IllegalStateException {
        private final Snapshot snapshot;
        public AlreadyBlockedException(Snapshot snapshot) { super("Người dùng đã được chặn."); this.snapshot = snapshot; }
        public Snapshot snapshot() { return snapshot; }
    }
    private Snapshot remoteRelationship(String command,long target){ClientRuntime.callForSession(session,command,ClientRuntime.data("targetId",Long.toString(target)));return load(0);}
}
