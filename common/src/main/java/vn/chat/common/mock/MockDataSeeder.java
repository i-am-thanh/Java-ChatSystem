package vn.chat.common.mock;

import vn.chat.common.enums.*;
import vn.chat.common.model.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

public class MockDataSeeder {

    public static synchronized void seedIfEmpty() {
        MockDatabase db = MockDatabase.getInstance();
        if (!db.getUsers().isEmpty()) {
            return;
        }

        // ==========================================
        // 1. SEED USERS
        // ==========================================
        User admin = new User(db.nextUserId(), "admin", "Admin@123", "Quản Trị Viên Hệ Thống",
                "227 Nguyễn Văn Cừ, Quận 5, TP.HCM", LocalDate.of(1995, 1, 15), Gender.MALE,
                "admin@chat.vn", AccountStatus.ACTIVE);
        admin.setRole(UserRole.ADMIN);
        admin.setOnline(true);
        admin.setCreatedAt(LocalDateTime.of(2025, 1, 10, 8, 0));
        db.getUsers().add(admin);

        User u1 = new User(db.nextUserId(), "nguyenvana", "Pass@123", "Nguyễn Văn An",
                "Hoàn Kiếm, Hà Nội", LocalDate.of(2003, 5, 20), Gender.MALE,
                "nguyenvana@gmail.com", AccountStatus.ACTIVE);
        u1.setOnline(true);
        u1.setCreatedAt(LocalDateTime.of(2025, 2, 14, 9, 30));
        db.getUsers().add(u1);

        User u2 = new User(db.nextUserId(), "tranthib", "Pass@123", "Trần Thị Bích",
                "Quận 1, TP Hồ Chí Minh", LocalDate.of(2004, 8, 12), Gender.FEMALE,
                "tranthib@gmail.com", AccountStatus.ACTIVE);
        u2.setOnline(true);
        u2.setCreatedAt(LocalDateTime.of(2025, 3, 5, 14, 15));
        db.getUsers().add(u2);

        User u3 = new User(db.nextUserId(), "lequangc", "Pass@123", "Lê Quang Cường",
                "Hải Châu, Đà Nẵng", LocalDate.of(2003, 11, 2), Gender.MALE,
                "lequangc@gmail.com", AccountStatus.ACTIVE);
        u3.setOnline(false);
        u3.setCreatedAt(LocalDateTime.of(2025, 3, 20, 10, 0));
        db.getUsers().add(u3);

        User u4 = new User(db.nextUserId(), "phamthid", "Pass@123", "Phạm Thị Dung",
                "Ninh Kiều, Cần Thơ", LocalDate.of(2004, 2, 28), Gender.FEMALE,
                "phamthid@gmail.com", AccountStatus.ACTIVE);
        u4.setOnline(true);
        u4.setCreatedAt(LocalDateTime.of(2025, 4, 10, 16, 45));
        db.getUsers().add(u4);

        User u5 = new User(db.nextUserId(), "hoangvane", "Pass@123", "Hoàng Văn Em",
                "Ngô Quyền, Hải Phòng", LocalDate.of(2002, 7, 19), Gender.MALE,
                "hoangvane@gmail.com", AccountStatus.ACTIVE);
        u5.setOnline(false);
        u5.setCreatedAt(LocalDateTime.of(2025, 5, 18, 11, 20));
        db.getUsers().add(u5);

        User u6 = new User(db.nextUserId(), "vothif", "Pass@123", "Võ Thị Phượng",
                "Phú Nhuận, TP Hồ Chí Minh", LocalDate.of(2003, 9, 9), Gender.FEMALE,
                "vothif@gmail.com", AccountStatus.ACTIVE);
        u6.setOnline(true);
        u6.setCreatedAt(LocalDateTime.of(2025, 6, 22, 13, 0));
        db.getUsers().add(u6);

        User u7 = new User(db.nextUserId(), "dangvang", "Pass@123", "Đặng Văn Giang",
                "Nha Trang, Khánh Hòa", LocalDate.of(2001, 12, 1), Gender.MALE,
                "dangvang@gmail.com", AccountStatus.ACTIVE);
        u7.setOnline(false);
        u7.setCreatedAt(LocalDateTime.of(2025, 7, 12, 18, 30));
        db.getUsers().add(u7);

        User u8 = new User(db.nextUserId(), "buithih", "Pass@123", "Bùi Thị Hạnh",
                "TP Vũng Tàu", LocalDate.of(2004, 4, 15), Gender.FEMALE,
                "buithih@gmail.com", AccountStatus.ACTIVE);
        u8.setOnline(false);
        u8.setCreatedAt(LocalDateTime.of(2025, 8, 3, 8, 10));
        db.getUsers().add(u8);

        User u9 = new User(db.nextUserId(), "donamk", "Pass@123", "Đỗ Nam Khánh",
                "Thủ Dầu Một, Bình Dương", LocalDate.of(2002, 3, 25), Gender.MALE,
                "donamk@gmail.com", AccountStatus.ACTIVE);
        u9.setOnline(true);
        u9.setCreatedAt(LocalDateTime.of(2025, 9, 14, 15, 0));
        db.getUsers().add(u9);

        User u10 = new User(db.nextUserId(), "maihoal", "Pass@123", "Mai Hoa Lan",
                "Biên Hòa, Đồng Nai", LocalDate.of(2003, 10, 30), Gender.FEMALE,
                "maihoal@gmail.com", AccountStatus.ACTIVE);
        u10.setOnline(false);
        u10.setCreatedAt(LocalDateTime.of(2025, 10, 8, 20, 0));
        db.getUsers().add(u10);

        User u11 = new User(db.nextUserId(), "dinhvanm", "Pass@123", "Đinh Văn Minh",
                "Hạ Long, Quảng Ninh", LocalDate.of(2001, 6, 17), Gender.MALE,
                "dinhvanm@gmail.com", AccountStatus.ACTIVE);
        u11.setOnline(false);
        u11.setCreatedAt(LocalDateTime.of(2025, 11, 25, 12, 0));
        db.getUsers().add(u11);

        User u12 = new User(db.nextUserId(), "nguyenlocked", "Pass@123", "Nguyễn Văn Bị Khóa",
                "Cầu Giấy, Hà Nội", LocalDate.of(2000, 1, 1), Gender.OTHER,
                "locked@gmail.com", AccountStatus.LOCKED);
        u12.setOnline(false);
        u12.setCreatedAt(LocalDateTime.of(2025, 12, 1, 9, 0));
        db.getUsers().add(u12);

        User uSpam = new User(db.nextUserId(), "spammer01", "Pass@123", "Trần Quảng Cáo Rác",
                "Toàn Quốc", LocalDate.of(1999, 5, 5), Gender.MALE,
                "spammer01@spam.com", AccountStatus.LOCKED);
        uSpam.setOnline(false);
        uSpam.setCreatedAt(LocalDateTime.of(2026, 1, 5, 10, 0));
        db.getUsers().add(uSpam);

        // Danh sách 14 user gốc; dùng cho sự kiện mở app để thống kê A08/A09 không đổi khi thêm user demo
        java.util.List<User> coreUsers = new java.util.ArrayList<>(db.getUsers());

        // ------------------------------------------
        // 1b. USER DEMO bổ sung theo đề nghị của TV1 (docs/review/tv1/TV1_KIEM_TRA_V1.md, mục 6)
        // ------------------------------------------
        // [P1] id 15: đã chặn nguyenvana (U07: nguyenvana không được tìm thấy người này)
        User uBlocker = new User(db.nextUserId(), "chanan_demo", "Pass@123", "Châu Ngọc Ân",
                "Quận 3, TP Hồ Chí Minh", LocalDate.of(2003, 3, 3), Gender.FEMALE,
                "chanan_demo@gmail.com", AccountStatus.ACTIVE);
        uBlocker.setCreatedAt(LocalDateTime.of(2026, 2, 10, 9, 0));
        db.getUsers().add(uBlocker);

        // [P1] id 16: lời mời gửi nguyenvana đã ACCEPTED, có friendship tương ứng
        User uAccepted = new User(db.nextUserId(), "accepted_demo", "Pass@123", "Lý Minh Đạt",
                "Thủ Đức, TP Hồ Chí Minh", LocalDate.of(2002, 9, 21), Gender.MALE,
                "accepted_demo@gmail.com", AccountStatus.ACTIVE);
        uAccepted.setCreatedAt(LocalDateTime.of(2026, 3, 15, 14, 0));
        db.getUsers().add(uAccepted);

        // [P1] id 17: lời mời gửi nguyenvana đã REJECTED, không có friendship
        User uRejected = new User(db.nextUserId(), "rejected_demo", "Pass@123", "Tô Thanh Hà",
                "Long Biên, Hà Nội", LocalDate.of(2004, 1, 9), Gender.FEMALE,
                "rejected_demo@gmail.com", AccountStatus.ACTIVE);
        uRejected.setCreatedAt(LocalDateTime.of(2026, 4, 20, 10, 30));
        db.getUsers().add(uRejected);

        // [P2] id 18: giới tính OTHER, trường tùy chọn (địa chỉ) để trống
        User uOther = new User(db.nextUserId(), "khac_demo", "Pass@123", "Lâm Gia Khả",
                null, LocalDate.of(2001, 8, 8), Gender.OTHER,
                "khac_demo@gmail.com", AccountStatus.ACTIVE);
        uOther.setCreatedAt(LocalDateTime.of(2026, 6, 1, 8, 0));
        db.getUsers().add(uOther);

        // [P2] id 19: họ tên và địa chỉ dài (trong giới hạn VARCHAR(100) / VARCHAR(255))
        User uLong = new User(db.nextUserId(), "tendai_demo", "Pass@123",
                "Nguyễn Hoàng Bảo Thiên Phúc Lộc Thọ Khang Minh Trí Tuệ Quang Huy",
                "Căn hộ 12.08, Tòa nhà Sunrise Riverside, Số 2468 Đường Nguyễn Hữu Thọ, Xã Phước Kiển, Huyện Nhà Bè, Thành phố Hồ Chí Minh, Việt Nam (địa chỉ dài để kiểm tra bố cục)",
                LocalDate.of(2000, 12, 31), Gender.MALE,
                "tendai_demo@gmail.com", AccountStatus.ACTIVE);
        uLong.setCreatedAt(LocalDateTime.of(2026, 8, 18, 16, 0));
        db.getUsers().add(uLong);

        // [P2] id 20, 21: họ tên giống/gần giống nguyenvana, cùng thời điểm tạo (thử tìm kiếm và sắp xếp phụ)
        LocalDateTime sameCreatedAt = LocalDateTime.of(2026, 10, 1, 9, 0);
        User uSameName = new User(db.nextUserId(), "nguyenvanan2", "Pass@123", "Nguyễn Văn An",
                "Đống Đa, Hà Nội", LocalDate.of(2004, 6, 6), Gender.MALE,
                "nguyenvanan2@gmail.com", AccountStatus.ACTIVE);
        uSameName.setCreatedAt(sameCreatedAt);
        db.getUsers().add(uSameName);

        User uSimilarName = new User(db.nextUserId(), "nguyenvananh", "Pass@123", "Nguyễn Văn Anh",
                "Bình Thạnh, TP Hồ Chí Minh", LocalDate.of(2003, 2, 14), Gender.MALE,
                "nguyenvananh@gmail.com", AccountStatus.ACTIVE);
        uSimilarName.setCreatedAt(sameCreatedAt);
        db.getUsers().add(uSimilarName);

        // ------------------------------------------
        // 1c. [TV3] Người dùng đăng ký trong tháng 11/2026 (id 22-26) để A05 "Tháng này" và A06 có dữ liệu
        // ------------------------------------------
        User uNov22 = new User(db.nextUserId(), "vuhainam", "Pass@123", "Vũ Hải Nam",
                "Thanh Xuân, Hà Nội", LocalDate.of(2004, 3, 12), Gender.MALE,
                "vuhainam@gmail.com", AccountStatus.ACTIVE);
        uNov22.setCreatedAt(LocalDateTime.of(2026, 11, 3, 9, 15));
        db.getUsers().add(uNov22);
        User uNov23 = new User(db.nextUserId(), "luubaongoc", "Pass@123", "Lưu Bảo Ngọc",
                "Quận 7, TP Hồ Chí Minh", LocalDate.of(2005, 7, 21), Gender.FEMALE,
                "luubaongoc@gmail.com", AccountStatus.ACTIVE);
        uNov23.setCreatedAt(LocalDateTime.of(2026, 11, 7, 14, 40));
        db.getUsers().add(uNov23);
        User uNov24 = new User(db.nextUserId(), "caothanhtung", "Pass@123", "Cao Thanh Tùng",
                "Hải Châu, Đà Nẵng", LocalDate.of(2003, 12, 2), Gender.MALE,
                "caothanhtung@gmail.com", AccountStatus.ACTIVE);
        uNov24.setCreatedAt(LocalDateTime.of(2026, 11, 10, 8, 5));
        db.getUsers().add(uNov24);
        User uNov25 = new User(db.nextUserId(), "ngothuha", "Pass@123", "Ngô Thu Hà",
                "Ninh Kiều, Cần Thơ", LocalDate.of(2004, 9, 30), Gender.FEMALE,
                "ngothuha@gmail.com", AccountStatus.ACTIVE);
        uNov25.setCreatedAt(LocalDateTime.of(2026, 11, 14, 19, 20));
        db.getUsers().add(uNov25);
        User uNov26 = new User(db.nextUserId(), "quachgiahuy", "Pass@123", "Quách Gia Huy",
                "Biên Hòa, Đồng Nai", LocalDate.of(2002, 5, 17), Gender.MALE,
                "quachgiahuy@gmail.com", AccountStatus.ACTIVE);
        uNov26.setCreatedAt(LocalDateTime.of(2026, 11, 16, 10, 30));
        db.getUsers().add(uNov26);

        // ==========================================
        // 2. SEED FRIENDSHIPS (Social Graph)
        // ==========================================
        // u1 (nguyenvana) is friends with: u2 (bich), u3 (cuong), u4 (dung), u5 (em)
        db.getFriendships().add(new Friendship(db.nextFriendshipId(), u1.getId(), u2.getId()));
        db.getFriendships().add(new Friendship(db.nextFriendshipId(), u1.getId(), u3.getId()));
        db.getFriendships().add(new Friendship(db.nextFriendshipId(), u1.getId(), u4.getId()));
        db.getFriendships().add(new Friendship(db.nextFriendshipId(), u1.getId(), u5.getId()));

        // u2 (bich) is friends with: u6 (phuong), u7 (giang) -> 2-step friends for u1!
        db.getFriendships().add(new Friendship(db.nextFriendshipId(), u2.getId(), u6.getId()));
        db.getFriendships().add(new Friendship(db.nextFriendshipId(), u2.getId(), u7.getId()));

        // u3 (cuong) is friends with: u8 (hanh) -> 2-step friend for u1!
        db.getFriendships().add(new Friendship(db.nextFriendshipId(), u3.getId(), u8.getId()));

        // u4 (dung) is friends with: u9 (khanh)
        db.getFriendships().add(new Friendship(db.nextFriendshipId(), u4.getId(), u9.getId()));

        // [P1] nguyenvana - accepted_demo: kết quả của lời mời ACCEPTED (nguyenvana có 5 bạn)
        Friendship fAccepted = new Friendship(db.nextFriendshipId(), u1.getId(), uAccepted.getId());
        fAccepted.setCreatedAt(LocalDateTime.of(2026, 11, 8, 12, 0));
        db.getFriendships().add(fAccepted);

        // ==========================================
        // 3. SEED FRIEND REQUESTS
        // ==========================================
        // Incoming to u1 from u9 and u10
        db.getFriendRequests().add(new FriendRequest(db.nextFriendRequestId(), u9.getId(), u1.getId(), FriendRequestStatus.PENDING));
        db.getFriendRequests().add(new FriendRequest(db.nextFriendRequestId(), u10.getId(), u1.getId(), FriendRequestStatus.PENDING));

        // Outgoing from u1 to u11
        db.getFriendRequests().add(new FriendRequest(db.nextFriendRequestId(), u1.getId(), u11.getId(), FriendRequestStatus.PENDING));

        // [P1] Lời mời đã xử lý (danh sách chờ U06 chỉ hiện PENDING, không xử lý lại được)
        FriendRequest rAccepted = new FriendRequest(db.nextFriendRequestId(), uAccepted.getId(), u1.getId(), FriendRequestStatus.ACCEPTED);
        rAccepted.setCreatedAt(LocalDateTime.of(2026, 11, 8, 10, 0));
        db.getFriendRequests().add(rAccepted);
        FriendRequest rRejected = new FriendRequest(db.nextFriendRequestId(), uRejected.getId(), u1.getId(), FriendRequestStatus.REJECTED);
        rRejected.setCreatedAt(LocalDateTime.of(2026, 11, 9, 15, 0));
        db.getFriendRequests().add(rRejected);

        // ==========================================
        // 4. SEED BLOCK RELATIONS
        // ==========================================
        db.getBlockRelations().add(new BlockRelation(db.nextBlockRelationId(), u1.getId(), uSpam.getId()));

        // [P1] chanan_demo chặn nguyenvana (chiều ngược lại; không có friendship hay lời mời PENDING giữa hai người)
        BlockRelation bBlocker = new BlockRelation(db.nextBlockRelationId(), uBlocker.getId(), u1.getId());
        bBlocker.setCreatedAt(LocalDateTime.of(2026, 11, 7, 19, 0));
        db.getBlockRelations().add(bBlocker);

        // ==========================================
        // 5. SEED CONVERSATIONS & MEMBERS
        // ==========================================
        // Direct conversation 1: u1 & u2
        Conversation c1 = new Conversation(db.nextConversationId(), null, ConversationType.DIRECT, false);
        db.getConversations().add(c1);
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), c1.getId(), u1.getId(), GroupRole.MEMBER));
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), c1.getId(), u2.getId(), GroupRole.MEMBER));

        // Direct conversation 2: u1 & u3
        Conversation c2 = new Conversation(db.nextConversationId(), null, ConversationType.DIRECT, false);
        db.getConversations().add(c2);
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), c2.getId(), u1.getId(), GroupRole.MEMBER));
        ConversationMember cmU3InC2 = new ConversationMember(db.nextConversationMemberId(), c2.getId(), u3.getId(), GroupRole.MEMBER);
        // [Trang Yêu cầu 1] Mốc clearedBefore cho lequangc (u3); tin trước mốc này bị ẩn phía u3 nhưng u1 vẫn thấy
        cmU3InC2.setClearedBefore(LocalDateTime.now().minusDays(1));
        db.getConversationMembers().add(cmU3InC2);

        // Group 1: "Nhóm Đồ Án Java 24KTPM2" ([Trang Yêu cầu 3] u1, u2, u3 là 3 ADMIN theo BR-04.05, u4 là MEMBER, E2EE = true)
        Conversation g1 = new Conversation(db.nextConversationId(), "Nhóm Đồ Án Java 24KTPM2", ConversationType.GROUP, true);
        db.getConversations().add(g1);
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), g1.getId(), u1.getId(), GroupRole.ADMIN));
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), g1.getId(), u2.getId(), GroupRole.ADMIN));
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), g1.getId(), u3.getId(), GroupRole.ADMIN));
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), g1.getId(), u4.getId(), GroupRole.MEMBER));

        // Group 2: "Hội Bạn Cấp 3 Chuyên Tin" (u2 Admin, u1, u6 members, E2EE = false)
        Conversation g2 = new Conversation(db.nextConversationId(), "Hội Bạn Cấp 3 Chuyên Tin", ConversationType.GROUP, false);
        db.getConversations().add(g2);
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), g2.getId(), u2.getId(), GroupRole.ADMIN));
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), g2.getId(), u1.getId(), GroupRole.MEMBER));
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), g2.getId(), u6.getId(), GroupRole.MEMBER));

        // Group 3: "CLB Tin Học Sinh Viên HCMUS" (u3 Admin, u1, u7, u8 members, E2EE = true)
        Conversation g3 = new Conversation(db.nextConversationId(), "CLB Tin Học Sinh Viên HCMUS", ConversationType.GROUP, true);
        db.getConversations().add(g3);
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), g3.getId(), u3.getId(), GroupRole.ADMIN));
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), g3.getId(), u1.getId(), GroupRole.MEMBER));
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), g3.getId(), u7.getId(), GroupRole.MEMBER));
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), g3.getId(), u8.getId(), GroupRole.MEMBER));

        // [Trang Yêu cầu 2] Hội thoại đang trống (chưa có tin nhắn nào) để thử tìm kiếm/nhảy tới và tránh crash
        Conversation cEmpty = new Conversation(db.nextConversationId(), "Hội Thảo Luận Mới (Trống)", ConversationType.GROUP, false);
        db.getConversations().add(cEmpty);
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), cEmpty.getId(), u1.getId(), GroupRole.ADMIN));
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), cEmpty.getId(), u4.getId(), GroupRole.MEMBER));

        // [Trang Bonus] Cuộc trò chuyện giữa u1 và spammer01 để gắn báo cáo spam với tin nhắn có thật
        Conversation cSpam = new Conversation(db.nextConversationId(), null, ConversationType.DIRECT, false);
        db.getConversations().add(cSpam);
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), cSpam.getId(), u1.getId(), GroupRole.MEMBER));
        db.getConversationMembers().add(new ConversationMember(db.nextConversationMemberId(), cSpam.getId(), uSpam.getId(), GroupRole.MEMBER));

        // ==========================================
        // 6. SEED MESSAGES
        // ==========================================
        // Direct messages c1 (u1 and u2)
        Message m1 = new Message(db.nextMessageId(), c1.getId(), u2.getId(), "Chào An! Bạn đã làm xong phần UI Version 1 chưa?");
        m1.setCreatedAt(LocalDateTime.now().minusHours(3));
        db.getMessages().add(m1);

        Message m2 = new Message(db.nextMessageId(), c1.getId(), u1.getId(), "Mình vừa hoàn thành xong toàn bộ màn hình Swing và FlatLaf rồi nhé Bích!");
        m2.setCreatedAt(LocalDateTime.now().minusHours(2).minusMinutes(30));
        db.getMessages().add(m2);

        // [Trang Yêu cầu 1] Một tin bị xóa riêng phía nguyenvana (u1); tranthib (u2) vẫn xem được
        db.getMessageDeletions().add(new MessageDeletion(db.nextMessageDeletionId(), m2.getId(), u1.getId()));

        Message m3 = new Message(db.nextMessageId(), c1.getId(), u2.getId(), "Tuyệt vời quá! Nhớ kiểm tra lại tính năng E2EE và tích hợp gợi ý LLM nhé.");
        m3.setCreatedAt(LocalDateTime.now().minusHours(1));
        db.getMessages().add(m3);

        Message m4 = new Message(db.nextMessageId(), c1.getId(), u1.getId(), "Tin nhắn này bị thu hồi để test tính năng thu hồi");
        m4.recall(u1.getId());
        m4.setCreatedAt(LocalDateTime.now().minusMinutes(45));
        db.getMessages().add(m4);

        // [Trang Yêu cầu 2] Từ khóa "deadline đồ án" xuất hiện ở c1
        Message m5 = new Message(db.nextMessageId(), c1.getId(), u1.getId(), "Đã chuẩn bị sẵn sàng nộp Version 1 rồi nhé! Nhớ hạn chót deadline đồ án Chủ nhật.");
        m5.setCreatedAt(LocalDateTime.now().minusMinutes(10));
        db.getMessages().add(m5);

        // Group messages g1 ([Trang Yêu cầu 2] Từ khóa "deadline đồ án" xuất hiện ở g1)
        Message mg1 = new Message(db.nextMessageId(), g1.getId(), u1.getId(), "Chào cả nhóm! Chúng ta bắt đầu họp phân chia task V1 và chốt deadline đồ án nhé.");
        mg1.setCreatedAt(LocalDateTime.now().minusDays(1).minusHours(4));
        db.getMessages().add(mg1);

        Message mg2 = new Message(db.nextMessageId(), g1.getId(), u3.getId(), "Mình phụ trách TV2: Chat, Nhóm chat và E2EE encryption badge.");
        mg2.setCreatedAt(LocalDateTime.now().minusDays(1).minusHours(3));
        db.getMessages().add(mg2);

        Message mg3 = new Message(db.nextMessageId(), g1.getId(), u4.getId(), "Mình làm TV3: Thống kê JFreeChart, Báo cáo Spam và Biểu đồ hoạt động.");
        mg3.setCreatedAt(LocalDateTime.now().minusDays(1).minusHours(2));
        db.getMessages().add(mg3);

        Message mg4 = new Message(db.nextMessageId(), g1.getId(), u2.getId(), "Mình làm TV1: Quản lý người dùng, Bạn bè và Đăng nhập/Đăng ký.");
        mg4.setCreatedAt(LocalDateTime.now().minusDays(1).minusHours(1));
        db.getMessages().add(mg4);

        // [Trang Yêu cầu 1 & 2] Tin nhắn trong c2: tin cũ trước mốc clearedBefore của u3, và tin mới chứa từ khóa "deadline đồ án"
        Message mc2Old = new Message(db.nextMessageId(), c2.getId(), u1.getId(), "Chào Cường, tuần trước bạn đã xem qua tài liệu kiến trúc chưa?");
        mc2Old.setCreatedAt(LocalDateTime.now().minusDays(3)); // Trước mốc clearedBefore 1 ngày của u3
        db.getMessages().add(mc2Old);

        Message mc2New = new Message(db.nextMessageId(), c2.getId(), u3.getId(), "Chào An! Mình đang kiểm tra lại deadline đồ án để hoàn thành đúng hạn.");
        mc2New.setCreatedAt(LocalDateTime.now().minusHours(2)); // Sau mốc clearedBefore
        db.getMessages().add(mc2New);

        // [Trang Bonus] Tin nhắn spam thật từ spammer01 gửi u1 để liên kết báo cáo spam
        Message mSpamReal = new Message(db.nextMessageId(), cSpam.getId(), uSpam.getId(), "Dịch vụ vay vốn sinh viên lãi suất 0%, hỗ trợ làm đồ án bao đậu Zalo 0909xxxxxx!");
        // [TV3] Tin spam gửi trước khi spammer01 bị khóa (SR001 được xử lý bằng cách khóa tài khoản)
        mSpamReal.setCreatedAt(LocalDateTime.of(2026, 11, 10, 21, 30));
        db.getMessages().add(mSpamReal);

        // Receipt được lưu riêng cho từng người nhận, kể cả trong hội thoại nhóm.
        addReceipt(db, m1, u1.getId(), MessageStatus.READ);
        addReceipt(db, m2, u2.getId(), MessageStatus.READ);
        addReceipt(db, m3, u1.getId(), MessageStatus.READ);
        addReceipt(db, m4, u2.getId(), MessageStatus.READ);
        addReceipt(db, m5, u2.getId(), MessageStatus.DELIVERED);

        addReceipt(db, mg1, u2.getId(), MessageStatus.READ);
        addReceipt(db, mg1, u3.getId(), MessageStatus.DELIVERED);
        addReceipt(db, mg1, u4.getId(), MessageStatus.SENT);
        addReceipt(db, mg2, u1.getId(), MessageStatus.READ);
        addReceipt(db, mg2, u2.getId(), MessageStatus.DELIVERED);
        addReceipt(db, mg2, u4.getId(), MessageStatus.SENT);
        addReceipt(db, mg3, u1.getId(), MessageStatus.DELIVERED);
        addReceipt(db, mg3, u2.getId(), MessageStatus.READ);
        addReceipt(db, mg3, u3.getId(), MessageStatus.SENT);
        addReceipt(db, mg4, u1.getId(), MessageStatus.SENT);
        addReceipt(db, mg4, u3.getId(), MessageStatus.DELIVERED);
        addReceipt(db, mg4, u4.getId(), MessageStatus.READ);

        addReceipt(db, mc2Old, u3.getId(), MessageStatus.READ);
        addReceipt(db, mc2New, u1.getId(), MessageStatus.READ);
        addReceipt(db, mSpamReal, u1.getId(), MessageStatus.READ);

        // ==========================================
        // 7. SEED LOGIN HISTORY
        // ==========================================
        db.getLoginHistories().add(new LoginHistory(db.nextLoginHistoryId(), admin.getId(), admin.getUsername(),
                admin.getFullName(), "192.168.1.100", "Windows 11 / Chrome Desktop", LocalDateTime.now().minusHours(5)));
        db.getLoginHistories().add(new LoginHistory(db.nextLoginHistoryId(), u1.getId(), u1.getUsername(),
                u1.getFullName(), "192.168.1.105", "Windows 11 / UserApp Desktop", LocalDateTime.now().minusHours(3)));
        db.getLoginHistories().add(new LoginHistory(db.nextLoginHistoryId(), u2.getId(), u2.getUsername(),
                u2.getFullName(), "14.161.22.4", "macOS Sonoma / UserApp Desktop", LocalDateTime.now().minusHours(2)));
        db.getLoginHistories().add(new LoginHistory(db.nextLoginHistoryId(), u3.getId(), u3.getUsername(),
                u3.getFullName(), "113.160.10.88", "Linux Ubuntu / UserApp Desktop", LocalDateTime.now().minusDays(1)));
        db.getLoginHistories().add(new LoginHistory(db.nextLoginHistoryId(), u4.getId(), u4.getUsername(),
                u4.getFullName(), "171.244.15.2", "Windows 10 / UserApp Desktop", LocalDateTime.now().minusDays(2)));
        db.getLoginHistories().add(new LoginHistory(db.nextLoginHistoryId(), u5.getId(), u5.getUsername(),
                u5.getFullName(), "42.112.30.9", "Windows 11 / UserApp Desktop", LocalDateTime.now().minusDays(3)));

        // [P1] Nhiều lần đăng nhập của nguyenvana vào thời điểm cố định (giờ Asia/Ho_Chi_Minh), để thử sắp xếp và lọc A02
        db.getLoginHistories().add(new LoginHistory(db.nextLoginHistoryId(), u1.getId(), u1.getUsername(),
                u1.getFullName(), "192.168.1.105", "Windows 11 / UserApp Desktop", LocalDateTime.of(2026, 11, 10, 8, 0)));
        db.getLoginHistories().add(new LoginHistory(db.nextLoginHistoryId(), u1.getId(), u1.getUsername(),
                u1.getFullName(), "10.0.0.24", "Windows 10 / UserApp Desktop", LocalDateTime.of(2026, 11, 11, 20, 30)));
        db.getLoginHistories().add(new LoginHistory(db.nextLoginHistoryId(), u1.getId(), u1.getUsername(),
                u1.getFullName(), "192.168.1.105", "Windows 11 / UserApp Desktop", LocalDateTime.of(2026, 11, 12, 9, 0)));

        // ==========================================
        // 8. SEED APP OPEN EVENTS (For Year 2025 & 2026 Monthly Statistics)
        // ==========================================
        // Seed 2025 app open events across months 1-12
        int[] counts2025 = { 15, 22, 38, 45, 60, 52, 48, 70, 85, 90, 110, 130 };
        for (int month = 1; month <= 12; month++) {
            int opens = counts2025[month - 1];
            for (int k = 0; k < opens; k++) {
                Long uid = coreUsers.get(k % coreUsers.size()).getId();
                db.getAppOpenEvents().add(new AppOpenEvent(db.nextAppOpenEventId(), uid,
                        LocalDateTime.of(2025, month, (k % 27) + 1, (k % 23), (k * 7) % 59)));
            }
        }

        // Seed 2026 app open events (Jan to Nov)
        int[] counts2026 = { 140, 155, 170, 190, 210, 230, 250, 280, 310, 340, 120, 0 };
        for (int month = 1; month <= 11; month++) {
            int opens = counts2026[month - 1];
            for (int k = 0; k < opens; k++) {
                Long uid = coreUsers.get(k % coreUsers.size()).getId();
                db.getAppOpenEvents().add(new AppOpenEvent(db.nextAppOpenEventId(), uid,
                        LocalDateTime.of(2026, month, (k % maxDay2026(month)) + 1, (k % 23), (k * 7) % 59)));
            }
        }

        // ==========================================
        // 9. SEED SPAM REPORTS [TV3]
        // Mốc thời gian nhất quán: spammer01 và nguyenlocked bị khóa khi SR001/SR002/SR003 được xử lý,
        // nên mọi báo cáo về hai tài khoản này đều đã xử lý. Báo cáo chờ xử lý nhắm vào tài khoản đang hoạt động
        // để demo nút "Khóa tài khoản" ở A04. Mỗi cặp (người báo, người bị báo) có tối đa một báo cáo chờ xử lý.
        // ==========================================
        SpamReport sr1 = new SpamReport(db.nextSpamReportId(), u1.getId(), uSpam.getId(), mSpamReal.getId(),
                "Tài khoản gửi tin nhắn rác quảng cáo vay tiền, lừa đảo sinh viên.", SpamReportStatus.RESOLVED);
        sr1.setReportedAt(LocalDateTime.of(2026, 11, 10, 21, 45));
        db.getSpamReports().add(sr1);
        SpamReport sr2 = new SpamReport(db.nextSpamReportId(), u2.getId(), uSpam.getId(), null,
                "Liên tục spam tin nhắn làm phiền trong giờ làm việc.", SpamReportStatus.RESOLVED);
        sr2.setReportedAt(LocalDateTime.of(2026, 11, 11, 8, 20));
        db.getSpamReports().add(sr2);
        SpamReport sr3 = new SpamReport(db.nextSpamReportId(), u10.getId(), u12.getId(), null,
                "Tài khoản có hành vi quấy rối khi tham gia thảo luận nhóm.", SpamReportStatus.RESOLVED);
        sr3.setReportedAt(LocalDateTime.of(2026, 11, 9, 15, 0));
        db.getSpamReports().add(sr3);
        SpamReport sr4 = new SpamReport(db.nextSpamReportId(), u5.getId(), u9.getId(), null,
                "Nghi vấn xúc phạm danh dự qua tin nhắn riêng.", SpamReportStatus.PENDING);
        sr4.setReportedAt(LocalDateTime.of(2026, 11, 12, 20, 10));
        db.getSpamReports().add(sr4);
        SpamReport sr5 = new SpamReport(db.nextSpamReportId(), u4.getId(), u2.getId(), null,
                "Báo cáo nhầm lẫn liên quan đến tài liệu nhóm học tập.", SpamReportStatus.RESOLVED);
        sr5.setReportedAt(LocalDateTime.of(2026, 11, 14, 11, 30));
        db.getSpamReports().add(sr5);
        SpamReport sr6 = new SpamReport(db.nextSpamReportId(), u7.getId(), u6.getId(), null,
                "Liên tục gửi tin nhắn quảng cáo bán hàng làm phiền vào ban đêm.", SpamReportStatus.PENDING);
        sr6.setReportedAt(LocalDateTime.of(2026, 11, 15, 18, 0));
        db.getSpamReports().add(sr6);
        SpamReport sr7 = new SpamReport(db.nextSpamReportId(), u2.getId(), u5.getId(), null,
                "Người này liên tục gửi tin nhắn kèm đường link lạ.", SpamReportStatus.PENDING);
        sr7.setReportedAt(LocalDateTime.of(2026, 11, 16, 9, 50));
        db.getSpamReports().add(sr7);
        SpamReport sr8 = new SpamReport(db.nextSpamReportId(), u4.getId(), u7.getId(), null,
                "Gửi tin nhắn tuyển dụng việc nhẹ lương cao đáng ngờ.", SpamReportStatus.PENDING);
        sr8.setReportedAt(LocalDateTime.of(2026, 11, 16, 9, 55));
        db.getSpamReports().add(sr8);
        SpamReport sr9 = new SpamReport(db.nextSpamReportId(), u3.getId(), u9.getId(), null,
                "Gửi lời mời đầu tư tiền ảo nhiều lần dù đã từ chối.", SpamReportStatus.PENDING);
        sr9.setReportedAt(LocalDateTime.of(2026, 11, 16, 10, 0));
        db.getSpamReports().add(sr9);
        SpamReport sr10 = new SpamReport(db.nextSpamReportId(), u1.getId(), u2.getId(), null,
                "Người này liên tục gửi đường dẫn quảng cáo không mong muốn.", SpamReportStatus.PENDING);
        sr10.setReportedAt(LocalDateTime.of(2026, 11, 16, 10, 5));
        db.getSpamReports().add(sr10);
    }

    /** Ngày lớn nhất dùng khi sinh sự kiện mở app: tháng 11/2026 chỉ tới ngày 16 để không có dữ liệu ở tương lai. */
    static int maxDay2026(int month) {
        return month == 11 ? 16 : 27;
    }

    private static void addReceipt(MockDatabase db, Message message, Long recipientId, MessageStatus status) {
        MessageReceipt receipt = new MessageReceipt(message.getId(), recipientId);
        LocalDateTime deliveredAt = message.getCreatedAt().plusSeconds(1);
        if (status == MessageStatus.DELIVERED || status == MessageStatus.READ) {
            receipt.markDelivered(deliveredAt);
        }
        if (status == MessageStatus.READ) {
            receipt.markRead(deliveredAt.plusSeconds(1));
        }
        db.getMessageReceipts().add(receipt);
    }
}

