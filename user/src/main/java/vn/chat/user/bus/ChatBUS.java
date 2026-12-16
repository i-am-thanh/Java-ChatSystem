package vn.chat.user.bus;

import vn.chat.common.model.Conversation;
import vn.chat.common.model.Message;
import vn.chat.common.model.MessageReceipt;
import vn.chat.common.model.User;
import vn.chat.common.model.GroupEvent;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.ConversationType;
import vn.chat.common.enums.MessageStatus;
import vn.chat.user.dao.ChatDAO;
import vn.chat.user.dao.GroupDAO;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * ChatBUS - Xử lý nghiệp vụ trò chuyện 1-1 và gửi nhận tin nhắn.
 * Phân công: [TV2] Phụ trách chính (U09, U10)
 */
public class ChatBUS {

    private final vn.chat.user.net.RemoteChatData remote = vn.chat.user.net.ClientRuntime.enabled() ? new vn.chat.user.net.RemoteChatData() : null;
    private final ChatDAO chatDAO = remote == null ? new ChatDAO() : null;
    private final GroupDAO groupDAO = remote == null ? new GroupDAO() : null;
    /** Khóa ghi chung chat/nhóm trong cùng JVM: membership và receipt dùng cùng một trạng thái. */
    static final Object WRITE_LOCK = new Object();

    /** Snapshot chỉ chứa dữ liệu U09 cần; không đưa mật khẩu/hồ sơ riêng lên GUI. */
    public record Participant(long id, String username, String name, boolean online, AccountStatus status) {}
    public record SendPermission(boolean allowed, String reason) {}
    public enum DirectState { READY, BLOCKED, BLOCKED_BY_PEER, NOT_FRIENDS, UNAVAILABLE }
    public record ConversationItem(long id, ConversationType type, String title, boolean online,
                                   boolean encrypted, int memberCount, String preview,
                                   LocalDateTime lastActivity, int unreadCount) {}
    public record ReceiptDetail(long recipientId, String name, MessageStatus status,
                                LocalDateTime deliveredAt, LocalDateTime readAt) {}
    public record ThreadMessage(long id, long senderId, String senderName, String content,
                                boolean recalled, LocalDateTime createdAt, List<ReceiptDetail> receipts) {}

    public boolean isRemote(){return remote!=null;}
    public ThreadMessage sendRemoteMessage(long conversation,long actor,String text){return remote.sendAndGet(conversation,actor,text);}
    public ThreadMessage decodeLive(com.google.gson.JsonObject message){return remote.decode(message);}
    public List<ThreadMessage> loadReceipts(long conversation,long actor,List<ThreadMessage> messages){return remote.loadReceipts(conversation,actor,messages);}
    public com.google.gson.JsonObject searchPage(String command,long actor,com.google.gson.JsonObject criteria){
        if(remote==null)throw new UnsupportedOperationException("Tìm kiếm cần server V2.");return remote.search(command,actor,criteria);
    }
    public vn.chat.user.net.RemoteChatData.ContextPage context(long conversation,long actor,long message,String before,String after,int limit){return remote.context(conversation,actor,message,before,after,limit);}
    public vn.chat.user.net.RemoteChatData.ContextPage contextWindow(long conversation,long actor,long message,int count){return remote.contextWindow(conversation,actor,message,count);}
    public void observeMutation(com.google.gson.JsonObject payload){if(remote!=null)remote.observeMutation(payload);}
    public vn.chat.user.net.RemoteChatData.HistoryPage reloadWindow(long conversation,long viewer,int count){return remote.loadedHistory(conversation,viewer,count);}
    public com.google.gson.JsonObject mutate(String command,long conversation,long viewer,java.util.Collection<Long> ids){
        if(remote==null)throw new UnsupportedOperationException("Mutation U10 cần server V2.");return remote.mutate(command,conversation,viewer,ids);
    }
    public vn.chat.user.net.RemoteChatData.HistoryPage getLatestPage(long conversation,long viewer,java.util.Set<Long> knownIds){return remote.latest(conversation,viewer,knownIds);}
    public vn.chat.user.net.RemoteChatData.HistoryPage getHistoryPage(long conversation,long viewer,String cursor){if(remote==null)throw new IllegalStateException("Chỉ dùng cho V2.");return remote.history(conversation,viewer,cursor);}

    /** Lấy các hội thoại người xem hiện còn là thành viên. */
    public List<Conversation> getConversations(long userId) {
        if(remote!=null)return remote.conversations(userId).stream().map(c->new Conversation(c.id(),c.title(),c.type(),c.encrypted())).toList();
        synchronized (WRITE_LOCK) {
            return isActive(userId) ? chatDAO.findConversationsByUserId(userId) : List.of();
        }
    }

    /** Lấy lịch sử hiển thị cho một thành viên, áp dụng xóa riêng và mốc clearedBefore. */
    public List<Message> getMessages(long conversationId, long viewerUserId) {
        if(remote!=null)throw new UnsupportedOperationException("Dùng getHistoryPage cho V2.");
        synchronized (WRITE_LOCK) {
            return isActive(viewerUserId)
                    ? chatDAO.findVisibleMessagesByConversationId(conversationId, viewerUserId) : List.of();
        }
    }

    /** Trả receipt theo từng người nhận; chỉ người gửi của tin nhắn được xem các receipt này. */
    public List<MessageReceipt> getMessageReceipts(long messageId, long senderUserId) {
        if(remote!=null)throw new UnsupportedOperationException("Dùng DTO receipt V2.");
        synchronized (WRITE_LOCK) {
            return isActive(senderUserId)
                    ? chatDAO.findMessageReceiptsByMessageId(messageId, senderUserId) : List.of();
        }
    }

    /** Gửi tin mới tới hội thoại và tạo receipt SENT cho từng thành viên còn lại. */
    public boolean sendMessage(long conversationId, long senderId, String content) {
        if(remote!=null){remote.send(conversationId,senderId,content);return true;}
        synchronized (WRITE_LOCK) {
            SendPermission permission = getSendPermission(conversationId, senderId);
            if (!permission.allowed()) throw new IllegalStateException(permission.reason());
            if (content == null || content.isBlank()) {
                throw new IllegalArgumentException("Vui lòng nhập nội dung tin nhắn.");
            }
            return chatDAO.insertMessage(conversationId, senderId, content);
        }
    }

    /** Mở lại lịch sử trước khi xét quyền tạo mới: mất bạn/block không làm mất chat cũ. */
    public Conversation openDirectConversation(long userId, long targetId) {
        if(remote!=null)return remote.open(userId,targetId);
        synchronized (WRITE_LOCK) {
            requireActive(userId);
            if (userId == targetId) throw new IllegalArgumentException("Không thể trò chuyện với chính mình.");
            List<Conversation> existing = chatDAO.findDirectConversations(userId, targetId);
            if (existing.size() > 1) {
                // Contract chưa chọn cách gộp dữ liệu DIRECT cũ bị trùng; không tự sửa/gộp.
                throw new IllegalStateException("Dữ liệu có nhiều hội thoại riêng cho cùng một cặp. Cần kiểm tra dữ liệu trước khi mở.");
            }
            if (!existing.isEmpty()) return existing.get(0);
            SendPermission permission = directPermission(userId, targetId);
            if (!permission.allowed()) throw new IllegalStateException(permission.reason());
            return chatDAO.insertDirectConversation(userId, targetId);
        }
    }
    /** Metadata for the explicitly opened unsent DIRECT, never an entry in the inbox list. */
    public ConversationItem openedDirectItem(long id){return remote==null?null:remote.openedDirectItem(id);}

    public Conversation openDirectConversation(long userId, String username) {
        if(remote!=null)return remote.open(userId,remote.candidate(userId,username).id());
        requireActive(userId);
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập username.");
        }
        User target = chatDAO.findUserByUsername(username);
        if (target == null) throw new IllegalArgumentException("Không tìm thấy username này.");
        return openDirectConversation(userId, target.getId());
    }

    /** Danh sách bạn chỉ đọc phục vụ chọn người chat, không thay nghiệp vụ FriendBUS. */
    public List<Participant> getDirectContacts(long userId) {
        if(remote!=null)return remote.contacts(userId);
        if (!isActive(userId)) return List.of();
        return chatDAO.findFriendsForChat(userId).stream().map(this::participant)
                .sorted(Comparator.comparing(Participant::name, String.CASE_INSENSITIVE_ORDER)
                        .thenComparingLong(Participant::id)).toList();
    }

    public SendPermission getAccountPermission(long userId) {
        if(remote!=null){try{remote.actor(userId);return new SendPermission(true,"");}catch(IllegalStateException e){return denied(e.getMessage());}}
        return isActive(userId) ? new SendPermission(true, "")
                : denied("Tài khoản của bạn không khả dụng. Không thể thao tác chat.");
    }

    public SendPermission getSendPermission(long conversationId, long senderId) {
        if(remote!=null)return remote.permission(conversationId,senderId);
        synchronized (WRITE_LOCK) {
            if (!isActive(senderId)) return denied("Tài khoản của bạn không khả dụng. Không thể thao tác chat.");
            Conversation conversation = chatDAO.findConversation(conversationId);
            List<Long> members = chatDAO.findCurrentMembers(conversationId).stream()
                    .map(member -> member.getUserId()).distinct().toList();
            if (conversation == null || !members.contains(senderId)) {
                return denied("Bạn không còn quyền truy cập cuộc trò chuyện này.");
            }
            if (conversation.getType() == ConversationType.DIRECT) {
                if (members.size() != 2) return denied("Dữ liệu cuộc trò chuyện riêng không hợp lệ.");
                long targetId = members.stream().filter(id -> id != senderId).findFirst().orElseThrow();
                return directPermission(senderId, targetId);
            }
            if (conversation.getType() == ConversationType.GROUP) return new SendPermission(true, "");
            return denied("Loại cuộc trò chuyện không hợp lệ.");
        }
    }

    public boolean canViewConversation(long conversationId, long viewerId) {
        if(remote!=null)return remote.contains(conversationId,viewerId);
        synchronized (WRITE_LOCK) {
            return isActive(viewerId) && chatDAO.findConversation(conversationId) != null
                    && chatDAO.findCurrentMembers(conversationId).stream()
                            .anyMatch(member -> Objects.equals(member.getUserId(), viewerId));
        }
    }

    /** Snapshot chỉ đọc cho U09; không thay đổi quan hệ xã hội của TV1. */
    public DirectState getDirectState(long conversationId, long viewerId) {
        if(remote!=null)return remote.directState(conversationId,viewerId);
        synchronized (WRITE_LOCK) {
            Conversation conversation = chatDAO.findConversation(conversationId);
            if (conversation == null || conversation.getType() != ConversationType.DIRECT
                    || !canViewConversation(conversationId, viewerId)) return DirectState.UNAVAILABLE;
            List<Long> members = chatDAO.findCurrentMembers(conversationId).stream()
                    .map(member -> member.getUserId()).distinct().toList();
            if (members.size() != 2) return DirectState.UNAVAILABLE;
            long peerId = members.stream().filter(id -> id != viewerId).findFirst().orElseThrow();
            if (!isActive(peerId)) return DirectState.UNAVAILABLE;
            if (chatDAO.isBlockedBy(viewerId, peerId)) return DirectState.BLOCKED;
            if (chatDAO.isBlockedBy(peerId, viewerId)) return DirectState.BLOCKED_BY_PEER;
            return chatDAO.areFriends(viewerId, peerId) ? DirectState.READY : DirectState.NOT_FRIENDS;
        }
    }

    /** Lấy userId của đối phương trong hội thoại 1-1 (phục vụ U12 báo cáo spam). */
    public Long getDirectPeerId(long conversationId, long viewerId) {
        if (remote != null) return remote.peerId(conversationId);
        synchronized (WRITE_LOCK) {
            Conversation conversation = chatDAO.findConversation(conversationId);
            if (conversation == null || conversation.getType() != ConversationType.DIRECT
                    || !canViewConversation(conversationId, viewerId)) return null;
            return chatDAO.findCurrentMembers(conversationId).stream()
                    .map(member -> member.getUserId())
                    .filter(id -> id != null && id != viewerId)
                    .findFirst().orElse(null);
        }
    }

    public List<ConversationItem> getConversationItems(long viewerId) {
        if(remote!=null)return remote.conversations(viewerId);
        synchronized (WRITE_LOCK) {
            return getConversations(viewerId).stream().map(conversation -> {
                List<Message> messages = getMessages(conversation.getId(), viewerId);
                Message last = messages.isEmpty() ? null : messages.get(messages.size() - 1);
                List<Participant> members = chatDAO.findCurrentMembers(conversation.getId()).stream()
                        .map(member -> chatDAO.findUser(member.getUserId())).filter(Objects::nonNull)
                        .map(this::participant).toList();
                Participant peer = members.stream().filter(member -> member.id() != viewerId).findFirst().orElse(null);
                boolean direct = conversation.getType() == ConversationType.DIRECT;
                String title = direct ? (peer == null ? "Tài khoản không còn khả dụng" : peer.name())
                        : (conversation.getName() == null || conversation.getName().isBlank() ? "Nhóm chat" : conversation.getName());
                String preview = "Chưa có tin nhắn";
                if (last != null) {
                    preview = last.isRecalled() ? "Tin nhắn đã được thu hồi"
                            : (Objects.equals(last.getSenderId(), viewerId) ? "Bạn: "
                            : (direct ? "" : nameOf(last.getSenderId()) + ": ")) + last.getContent();
                }
                LocalDateTime lastActivity = last == null ? conversation.getCreatedAt() : last.getCreatedAt();
                List<GroupEvent> events = groupDAO.findVisibleEvents(conversation.getId(), viewerId);
                if (!events.isEmpty()) {
                    GroupEvent latestEvent = events.get(events.size() - 1);
                    if (last == null || lastActivity == null || !latestEvent.getCreatedAt().isBefore(lastActivity)) {
                        preview = latestEvent.getContent();
                        lastActivity = latestEvent.getCreatedAt();
                    }
                }
                return new ConversationItem(conversation.getId(), conversation.getType(), title,
                        direct && peer != null && peer.online() && peer.status() == AccountStatus.ACTIVE,
                        conversation.isEncrypted(), chatDAO.findCurrentMembers(conversation.getId()).size(), preview,
                        lastActivity,
                        chatDAO.countUnreadMessages(conversation.getId(), viewerId));
            }).sorted(Comparator.comparing(ConversationItem::lastActivity,
                    Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(Comparator.comparingLong(ConversationItem::id).reversed())).toList();
        }
    }

    public List<ThreadMessage> getThread(long conversationId, long viewerId) {
        if(remote!=null)return remote.loadReceipts(conversationId,viewerId,remote.history(conversationId,viewerId,null).messages());
        synchronized (WRITE_LOCK) {
            return getMessages(conversationId, viewerId).stream().map(message ->
                    new ThreadMessage(message.getId(), message.getSenderId(), nameOf(message.getSenderId()),
                            message.isRecalled() ? "Tin nhắn đã được thu hồi" : message.getContent(),
                            message.isRecalled(), message.getCreatedAt(),
                            Objects.equals(message.getSenderId(), viewerId)
                                    ? getReceiptDetails(message.getId(), viewerId) : List.of())).toList();
        }
    }

    public List<ReceiptDetail> getReceiptDetails(long messageId, long senderId) {
        if(remote!=null)throw new UnsupportedOperationException("Receipt V2 cần conversationId.");
        synchronized (WRITE_LOCK) {
            return getMessageReceipts(messageId, senderId).stream()
                    .map(receipt -> new ReceiptDetail(receipt.getRecipientId(), nameOf(receipt.getRecipientId()),
                            receipt.getStatus(), receipt.getDeliveredAt(), receipt.getReadAt())).toList();
        }
    }

    private SendPermission directPermission(long senderId, long targetId) {
        if (!isActive(senderId)) return denied("Tài khoản của bạn không khả dụng. Không thể thao tác chat.");
        if (senderId == targetId) return denied("Không thể trò chuyện với chính mình.");
        if (!isActive(targetId)) return denied("Tài khoản người nhận không khả dụng. Bạn vẫn có thể xem lịch sử đã có.");
        if (chatDAO.hasBlock(senderId, targetId)) {
            return denied("Có quan hệ chặn giữa hai tài khoản. Không thể gửi tin nhắn.");
        }
        if (!chatDAO.areFriends(senderId, targetId)) {
            return denied("Hai bạn chưa kết bạn hoặc không còn là bạn. Không thể gửi tin nhắn.");
        }
        return new SendPermission(true, "");
    }

    private SendPermission denied(String reason) {
        return new SendPermission(false, reason);
    }

    private boolean isActive(long userId) {
        User user = chatDAO.findUser(userId);
        return user != null && user.getStatus() == AccountStatus.ACTIVE;
    }

    private void requireActive(long userId) {
        if (!isActive(userId)) throw new IllegalStateException("Tài khoản của bạn không khả dụng. Không thể thao tác chat.");
    }

    private Participant participant(User user) {
        return new Participant(user.getId(), user.getUsername(), nameOf(user.getId()), user.isOnline(), user.getStatus());
    }

    private String nameOf(Long userId) {
        User user = userId == null ? null : chatDAO.findUser(userId);
        if (user == null) return "Người dùng không còn khả dụng";
        return user.getFullName() == null || user.getFullName().isBlank() ? user.getUsername() : user.getFullName();
    }

    /**
     * TODO: [TV2] Tìm chuỗi trong lịch sử chat với một người (USR-03.08, U10).
     * Không trả về tin đã xóa phía userId, tin đã thu hồi, hoặc tin trước mốc cleared_before.
     */
    public List<Message> searchMessages(long userId, long conversationId, String keyword) {
        // TODO: [TV2] Lọc tin nhắn theo từ khóa
        return Collections.emptyList();
    }

    /**
     * TODO: [TV2] Tìm chuỗi trong lịch sử chat với tất cả mọi người (USR-03.10, U10).
     * Kết quả mang conversationId để nhảy tới cuộc trò chuyện (USR-03.11).
     */
    public List<Message> searchAllConversations(long userId, String keyword) {
        // TODO: [TV2] Lọc tin nhắn theo từ khóa trên mọi cuộc trò chuyện của userId
        return Collections.emptyList();
    }

    /** Xóa lịch sử chỉ cho thành viên này, không xóa dữ liệu của thành viên khác. */
    public boolean clearHistory(long conversationId, long userId) {
        if(remote!=null)throw new UnsupportedOperationException("U10 thuộc Phase 2.");
        return chatDAO.clearHistory(conversationId, userId);
    }

    /** Đánh dấu đã đọc các tin còn hiển thị cho thành viên này trong cuộc trò chuyện. */
    public void markAsRead(long conversationId, long readerId) {
        if(remote!=null)throw new UnsupportedOperationException("GUI V2 phải ACK các ID đã hiển thị.");
        synchronized (WRITE_LOCK) {
            if (canViewConversation(conversationId, readerId)) chatDAO.markMessagesRead(conversationId, readerId);
        }
    }

    /** Đánh dấu các tin chưa giao là đã nhận cho một thành viên cụ thể. */
    public void markAsDelivered(long conversationId, long recipientId) {
        if(remote!=null)throw new UnsupportedOperationException("ClientRuntime quản lý ACK delivered V2.");
        synchronized (WRITE_LOCK) {
            if (canViewConversation(conversationId, recipientId)) chatDAO.markMessagesDelivered(conversationId, recipientId);
        }
    }

    /**
     * TODO: [TV2] Xóa tin nhắn (xóa phía tôi hoặc thu hồi) (U10)
     */
    public boolean deleteMessage(long messageId, long userId, boolean forEveryone) {
        if(remote!=null)throw new UnsupportedOperationException("U10 thuộc Phase 2.");
        // TODO: [TV2] Đánh dấu xóa tin nhắn
        return chatDAO.deleteMessage(messageId, userId, forEveryone);
    }
}
