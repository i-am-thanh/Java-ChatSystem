package vn.chat.user.dao;

import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.User;
import vn.chat.common.model.BlockRelation;
import vn.chat.common.enums.FriendRequestStatus;
import vn.chat.common.model.FriendRequest;
import vn.chat.common.model.Friendship;
import vn.chat.common.enums.AccountStatus;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * FriendDAO - Tầng truy xuất dữ liệu quan hệ bạn bè.
 * Phân công: [TV1] Phụ trách chính
 */
public class FriendDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public List<User> findFriendsByUserId(long userId) {
        synchronized (db) {
            Set<Long> ids = db.getFriendships().stream().filter(f -> f.contains(userId))
                    .map(f -> f.getOtherUserId(userId)).collect(Collectors.toSet());
            return db.getUsers().stream().filter(u -> ids.contains(u.getId()) && !blockedEitherWay(userId, u.getId())).toList();
        }
    }

    public List<User> findBlockedByUserId(long userId) {
        synchronized (db) {
            Set<Long> ids = db.getBlockRelations().stream().filter(b -> Objects.equals(b.getBlockerId(), userId))
                    .map(BlockRelation::getBlockedId).collect(Collectors.toSet());
            return db.getUsers().stream().filter(u -> ids.contains(u.getId())).toList();
        }
    }

    public User findUser(long id) {
        return db.getUsers().stream().filter(u -> Objects.equals(u.getId(), id)).findFirst().orElse(null);
    }

    public List<User> searchUsers(long actorId, String keyword, boolean email) {
        synchronized (db) {
            String needle = keyword.toLowerCase(java.util.Locale.ROOT);
            return db.getUsers().stream().filter(u -> u.getStatus() == AccountStatus.ACTIVE
                    && !Objects.equals(u.getId(), actorId) && !blockedEitherWay(actorId, u.getId())
                    && (email ? u.getEmail() != null && u.getEmail().equalsIgnoreCase(needle)
                    : u.getUsername() != null && u.getUsername().toLowerCase(java.util.Locale.ROOT).contains(needle)))
                    .sorted(java.util.Comparator.comparing(User::getUsername)).limit(50).toList();
        }
    }

    public boolean areFriends(long actorId, long targetId) {
        synchronized (db) { return db.getFriendships().stream().anyMatch(f -> f.contains(actorId) && f.contains(targetId)); }
    }

    public FriendRequest pendingBetween(long actorId, long targetId, boolean sentByActor) {
        synchronized (db) {
            return db.getFriendRequests().stream().filter(r -> r.getStatus() == FriendRequestStatus.PENDING
                    && Objects.equals(r.getSenderId(), sentByActor ? actorId : targetId)
                    && Objects.equals(r.getReceiverId(), sentByActor ? targetId : actorId)).findFirst().orElse(null);
        }
    }

    public int countIncomingRequests(long userId) {
        return (int) db.getFriendRequests().stream().filter(r -> Objects.equals(r.getReceiverId(), userId)
                && r.getStatus() == FriendRequestStatus.PENDING && !blockedEitherWay(userId, r.getSenderId()))
                .map(r -> r.getSenderId()).distinct().count();
    }

    public boolean unblock(long userId, long targetId) {
        synchronized (db) {
            db.getBlockRelations().removeIf(b -> Objects.equals(b.getBlockerId(), userId) && Objects.equals(b.getBlockedId(), targetId));
            return true; // Idempotent: another window may already have removed this actor's block.
        }
    }

    private boolean blockedEitherWay(long actor, long target) {
        return db.getBlockRelations().stream().anyMatch(b -> Objects.equals(b.getBlockerId(), actor) && Objects.equals(b.getBlockedId(), target)
                || Objects.equals(b.getBlockerId(), target) && Objects.equals(b.getBlockedId(), actor));
    }

    public boolean insertFriendRequest(long senderId, long receiverId) {
        synchronized (db) {
            if (senderId == receiverId || findUser(senderId) == null || findUser(receiverId) == null
                    || findUser(senderId).getStatus() != AccountStatus.ACTIVE
                    || findUser(receiverId).getStatus() != AccountStatus.ACTIVE
                    || blockedEitherWay(senderId, receiverId)
                    || db.getFriendships().stream().anyMatch(f -> f.contains(senderId) && f.contains(receiverId))
                    || db.getFriendRequests().stream().anyMatch(r -> r.getStatus() == FriendRequestStatus.PENDING
                    && (Objects.equals(r.getSenderId(), senderId) && Objects.equals(r.getReceiverId(), receiverId)
                    || Objects.equals(r.getSenderId(), receiverId) && Objects.equals(r.getReceiverId(), senderId)))) return false;
            db.getFriendRequests().add(new FriendRequest(db.nextFriendRequestId(), senderId, receiverId, FriendRequestStatus.PENDING));
            return true;
        }
    }

    public FriendRequest findRequest(long requestId) {
        synchronized (db) { return db.getFriendRequests().stream().filter(r -> Objects.equals(r.getId(), requestId)).findFirst().orElse(null); }
    }

    public List<FriendRequest> findPending(long actorId, boolean received) {
        synchronized (db) {
            return db.getFriendRequests().stream().filter(r -> r.getStatus() == FriendRequestStatus.PENDING
                    && Objects.equals(received ? r.getReceiverId() : r.getSenderId(), actorId)
                    && !blockedEitherWay(r.getSenderId(), r.getReceiverId()))
                    .sorted(java.util.Comparator.comparing(FriendRequest::getCreatedAt).reversed().thenComparing(FriendRequest::getId))
                    .toList();
        }
    }

    public boolean updateReceived(long actorId, long requestId, boolean accept) {
        synchronized (db) {
            FriendRequest r = findRequest(requestId);
            if (r == null || r.getStatus() != FriendRequestStatus.PENDING || !Objects.equals(r.getReceiverId(), actorId)
                    || blockedEitherWay(r.getSenderId(), r.getReceiverId()) || findUser(r.getSenderId()) == null
                    || findUser(r.getSenderId()).getStatus() != AccountStatus.ACTIVE) return false;
            if (accept && db.getFriendships().stream().noneMatch(f -> f.contains(r.getSenderId()) && f.contains(r.getReceiverId())))
                db.getFriendships().add(new Friendship(db.nextFriendshipId(), r.getSenderId(), r.getReceiverId()));
            r.setStatus(accept ? FriendRequestStatus.ACCEPTED : FriendRequestStatus.REJECTED);
            return true;
        }
    }

    public boolean cancelSent(long actorId, long requestId) {
        synchronized (db) {
            FriendRequest r = findRequest(requestId);
            return r != null && r.getStatus() == FriendRequestStatus.PENDING && Objects.equals(r.getSenderId(), actorId)
                    && db.getFriendRequests().remove(r);
        }
    }

    public boolean removeFriendshipOrBlock(long userId, long targetId, boolean block) {
        synchronized (db) {
            db.getFriendships().removeIf(f -> f.contains(userId) && Objects.equals(f.getOtherUserId(userId), targetId));
            if (block) {
                boolean exists = db.getBlockRelations().stream().anyMatch(b -> Objects.equals(b.getBlockerId(), userId) && Objects.equals(b.getBlockedId(), targetId));
                if (!exists) db.getBlockRelations().add(new BlockRelation(db.nextBlockRelationId(), userId, targetId));
                db.getFriendRequests().removeIf(r -> r.getStatus() == FriendRequestStatus.PENDING
                        && (Objects.equals(r.getSenderId(), userId) && Objects.equals(r.getReceiverId(), targetId)
                        || Objects.equals(r.getSenderId(), targetId) && Objects.equals(r.getReceiverId(), userId)));
            }
            return true;
        }
    }
}
