package vn.chat.common.mock;

import vn.chat.common.model.*;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

public class MockDatabase {

    private static volatile MockDatabase instance;

    // Entity Lists
    private final List<User> users = new CopyOnWriteArrayList<>();
    private final List<FriendRequest> friendRequests = new CopyOnWriteArrayList<>();
    private final List<Friendship> friendships = new CopyOnWriteArrayList<>();
    private final List<BlockRelation> blockRelations = new CopyOnWriteArrayList<>();
    private final List<Conversation> conversations = new CopyOnWriteArrayList<>();
    private final List<ConversationMember> conversationMembers = new CopyOnWriteArrayList<>();
    private final List<Message> messages = new CopyOnWriteArrayList<>();
    private final List<MessageReceipt> messageReceipts = new CopyOnWriteArrayList<>();
    private final List<MessageDeletion> messageDeletions = new CopyOnWriteArrayList<>();
    private final List<GroupEvent> groupEvents = new CopyOnWriteArrayList<>();
    private final List<LoginHistory> loginHistories = new CopyOnWriteArrayList<>();
    private final List<AppOpenEvent> appOpenEvents = new CopyOnWriteArrayList<>();
    private final List<SpamReport> spamReports = new CopyOnWriteArrayList<>();

    // ID Generators
    private final AtomicLong userIdGen = new AtomicLong(1);
    private final AtomicLong friendRequestIdGen = new AtomicLong(1);
    private final AtomicLong friendshipIdGen = new AtomicLong(1);
    private final AtomicLong blockRelationIdGen = new AtomicLong(1);
    private final AtomicLong conversationIdGen = new AtomicLong(1);
    private final AtomicLong conversationMemberIdGen = new AtomicLong(1);
    private final AtomicLong messageIdGen = new AtomicLong(1);
    private final AtomicLong messageDeletionIdGen = new AtomicLong(1);
    private final AtomicLong groupEventIdGen = new AtomicLong(1);
    private final AtomicLong loginHistoryIdGen = new AtomicLong(1);
    private final AtomicLong appOpenEventIdGen = new AtomicLong(1);
    private final AtomicLong spamReportIdGen = new AtomicLong(1);

    private MockDatabase() {}

    public static MockDatabase getInstance() {
        if (instance == null) {
            synchronized (MockDatabase.class) {
                if (instance == null) {
                    instance = new MockDatabase();
                }
            }
        }
        return instance;
    }

    public void clear() {
        users.clear();
        friendRequests.clear();
        friendships.clear();
        blockRelations.clear();
        conversations.clear();
        conversationMembers.clear();
        messages.clear();
        messageReceipts.clear();
        messageDeletions.clear();
        groupEvents.clear();
        loginHistories.clear();
        appOpenEvents.clear();
        spamReports.clear();

        userIdGen.set(1);
        friendRequestIdGen.set(1);
        friendshipIdGen.set(1);
        blockRelationIdGen.set(1);
        conversationIdGen.set(1);
        conversationMemberIdGen.set(1);
        messageIdGen.set(1);
        messageDeletionIdGen.set(1);
        groupEventIdGen.set(1);
        loginHistoryIdGen.set(1);
        appOpenEventIdGen.set(1);
        spamReportIdGen.set(1);
    }

    // Getters for Entity Lists
    public List<User> getUsers() { return users; }
    public List<FriendRequest> getFriendRequests() { return friendRequests; }
    public List<Friendship> getFriendships() { return friendships; }
    public List<BlockRelation> getBlockRelations() { return blockRelations; }
    public List<Conversation> getConversations() { return conversations; }
    public List<ConversationMember> getConversationMembers() { return conversationMembers; }
    public List<Message> getMessages() { return messages; }
    public List<MessageReceipt> getMessageReceipts() { return messageReceipts; }
    public List<MessageDeletion> getMessageDeletions() { return messageDeletions; }
    public List<GroupEvent> getGroupEvents() { return groupEvents; }
    public List<LoginHistory> getLoginHistories() { return loginHistories; }
    public List<AppOpenEvent> getAppOpenEvents() { return appOpenEvents; }
    public List<SpamReport> getSpamReports() { return spamReports; }

    // Next ID Helpers
    public Long nextUserId() { return userIdGen.getAndIncrement(); }
    public Long nextFriendRequestId() { return friendRequestIdGen.getAndIncrement(); }
    public Long nextFriendshipId() { return friendshipIdGen.getAndIncrement(); }
    public Long nextBlockRelationId() { return blockRelationIdGen.getAndIncrement(); }
    public Long nextConversationId() { return conversationIdGen.getAndIncrement(); }
    public Long nextConversationMemberId() { return conversationMemberIdGen.getAndIncrement(); }
    public Long nextMessageId() { return messageIdGen.getAndIncrement(); }
    public Long nextMessageDeletionId() { return messageDeletionIdGen.getAndIncrement(); }
    public Long nextGroupEventId() { return groupEventIdGen.getAndIncrement(); }
    public Long nextLoginHistoryId() { return loginHistoryIdGen.getAndIncrement(); }
    public Long nextAppOpenEventId() { return appOpenEventIdGen.getAndIncrement(); }
    public Long nextSpamReportId() { return spamReportIdGen.getAndIncrement(); }
}

