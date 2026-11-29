-- ============================================================================
-- SCRIPT 90: REALISTIC VIETNAMESE SEED DATA (MATCHING MockDataSeeder)
-- Project: Java Desktop Chat System
-- ============================================================================

-- Chạy trên database chat_system_db, sau 01, 02, 03.
-- Mật khẩu mẫu: user = Pass@123, admin = Admin@123 (đúng chính sách mật khẩu; lưu BCrypt qua pgcrypto).

-- 1. SEED USERS
INSERT INTO users (id, username, password_hash, full_name, address, date_of_birth, gender, email, status, role, is_online, created_at)
VALUES 
(1, 'admin', crypt('Admin@123', gen_salt('bf')), 'Quản Trị Viên Hệ Thống', '227 Nguyễn Văn Cừ, Quận 5, TP.HCM', '1995-01-15', 'MALE', 'admin@chat.vn', 'ACTIVE', 'ADMIN', true, '2025-01-10 08:00:00+07'),
(2, 'nguyenvana', crypt('Pass@123', gen_salt('bf')), 'Nguyễn Văn An', 'Hoàn Kiếm, Hà Nội', '2003-05-20', 'MALE', 'nguyenvana@gmail.com', 'ACTIVE', 'USER', true, '2025-02-14 09:30:00+07'),
(3, 'tranthib', crypt('Pass@123', gen_salt('bf')), 'Trần Thị Bích', 'Quận 1, TP Hồ Chí Minh', '2004-08-12', 'FEMALE', 'tranthib@gmail.com', 'ACTIVE', 'USER', true, '2025-03-05 14:15:00+07'),
(4, 'lequangc', crypt('Pass@123', gen_salt('bf')), 'Lê Quang Cường', 'Hải Châu, Đà Nẵng', '2003-11-02', 'MALE', 'lequangc@gmail.com', 'ACTIVE', 'USER', false, '2025-03-20 10:00:00+07'),
(5, 'phamthid', crypt('Pass@123', gen_salt('bf')), 'Phạm Thị Dung', 'Ninh Kiều, Cần Thơ', '2004-02-28', 'FEMALE', 'phamthid@gmail.com', 'ACTIVE', 'USER', true, '2025-04-10 16:45:00+07'),
(6, 'hoangvane', crypt('Pass@123', gen_salt('bf')), 'Hoàng Văn Em', 'Ngô Quyền, Hải Phòng', '2002-07-19', 'MALE', 'hoangvane@gmail.com', 'ACTIVE', 'USER', false, '2025-05-18 11:20:00+07'),
(7, 'vothif', crypt('Pass@123', gen_salt('bf')), 'Võ Thị Phượng', 'Phú Nhuận, TP Hồ Chí Minh', '2003-09-09', 'FEMALE', 'vothif@gmail.com', 'ACTIVE', 'USER', true, '2025-06-22 13:00:00+07'),
(8, 'dangvang', crypt('Pass@123', gen_salt('bf')), 'Đặng Văn Giang', 'Nha Trang, Khánh Hòa', '2001-12-01', 'MALE', 'dangvang@gmail.com', 'ACTIVE', 'USER', false, '2025-07-12 18:30:00+07'),
(9, 'buithih', crypt('Pass@123', gen_salt('bf')), 'Bùi Thị Hạnh', 'TP Vũng Tàu', '2004-04-15', 'FEMALE', 'buithih@gmail.com', 'ACTIVE', 'USER', false, '2025-08-03 08:10:00+07'),
(10, 'donamk', crypt('Pass@123', gen_salt('bf')), 'Đỗ Nam Khánh', 'Thủ Dầu Một, Bình Dương', '2002-03-25', 'MALE', 'donamk@gmail.com', 'ACTIVE', 'USER', true, '2025-09-14 15:00:00+07'),
(11, 'maihoal', crypt('Pass@123', gen_salt('bf')), 'Mai Hoa Lan', 'Biên Hòa, Đồng Nai', '2003-10-30', 'FEMALE', 'maihoal@gmail.com', 'ACTIVE', 'USER', false, '2025-10-08 20:00:00+07'),
(12, 'dinhvanm', crypt('Pass@123', gen_salt('bf')), 'Đinh Văn Minh', 'Hạ Long, Quảng Ninh', '2001-06-17', 'MALE', 'dinhvanm@gmail.com', 'ACTIVE', 'USER', false, '2025-11-25 12:00:00+07'),
(13, 'nguyenlocked', crypt('Pass@123', gen_salt('bf')), 'Nguyễn Văn Bị Khóa', 'Cầu Giấy, Hà Nội', '2000-01-01', 'OTHER', 'locked@gmail.com', 'LOCKED', 'USER', false, '2025-12-01 09:00:00+07'),
(14, 'spammer01', crypt('Pass@123', gen_salt('bf')), 'Trần Quảng Cáo Rác', 'Toàn Quốc', '1999-05-05', 'MALE', 'spammer01@spam.com', 'LOCKED', 'USER', false, '2026-01-05 10:00:00+07'),
-- User demo bổ sung theo đề nghị TV1 (docs/review/tv1/TV1_KIEM_TRA_V1.md, mục 6)
(15, 'chanan_demo', crypt('Pass@123', gen_salt('bf')), 'Châu Ngọc Ân', 'Quận 3, TP Hồ Chí Minh', '2003-03-03', 'FEMALE', 'chanan_demo@gmail.com', 'ACTIVE', 'USER', false, '2026-02-10 09:00:00+07'), -- [P1] đã chặn nguyenvana
(16, 'accepted_demo', crypt('Pass@123', gen_salt('bf')), 'Lý Minh Đạt', 'Thủ Đức, TP Hồ Chí Minh', '2002-09-21', 'MALE', 'accepted_demo@gmail.com', 'ACTIVE', 'USER', false, '2026-03-15 14:00:00+07'), -- [P1] lời mời ACCEPTED + friendship
(17, 'rejected_demo', crypt('Pass@123', gen_salt('bf')), 'Tô Thanh Hà', 'Long Biên, Hà Nội', '2004-01-09', 'FEMALE', 'rejected_demo@gmail.com', 'ACTIVE', 'USER', false, '2026-04-20 10:30:00+07'), -- [P1] lời mời REJECTED
(18, 'khac_demo', crypt('Pass@123', gen_salt('bf')), 'Lâm Gia Khả', NULL, '2001-08-08', 'OTHER', 'khac_demo@gmail.com', 'ACTIVE', 'USER', false, '2026-06-01 08:00:00+07'), -- [P2] giới tính OTHER, địa chỉ trống
(19, 'tendai_demo', crypt('Pass@123', gen_salt('bf')), 'Nguyễn Hoàng Bảo Thiên Phúc Lộc Thọ Khang Minh Trí Tuệ Quang Huy', 'Căn hộ 12.08, Tòa nhà Sunrise Riverside, Số 2468 Đường Nguyễn Hữu Thọ, Xã Phước Kiển, Huyện Nhà Bè, Thành phố Hồ Chí Minh, Việt Nam (địa chỉ dài để kiểm tra bố cục)', '2000-12-31', 'MALE', 'tendai_demo@gmail.com', 'ACTIVE', 'USER', false, '2026-08-18 16:00:00+07'), -- [P2] họ tên/địa chỉ dài
(20, 'nguyenvanan2', crypt('Pass@123', gen_salt('bf')), 'Nguyễn Văn An', 'Đống Đa, Hà Nội', '2004-06-06', 'MALE', 'nguyenvanan2@gmail.com', 'ACTIVE', 'USER', false, '2026-10-01 09:00:00+07'), -- [P2] trùng họ tên nguyenvana
(21, 'nguyenvananh', crypt('Pass@123', gen_salt('bf')), 'Nguyễn Văn Anh', 'Bình Thạnh, TP Hồ Chí Minh', '2003-02-14', 'MALE', 'nguyenvananh@gmail.com', 'ACTIVE', 'USER', false, '2026-10-01 09:00:00+07'), -- [P2] gần giống, cùng created_at với id 20
-- [TV3] Người dùng đăng ký trong tháng 11/2026 (A05, A06)
(22, 'vuhainam', crypt('Pass@123', gen_salt('bf')), 'Vũ Hải Nam', 'Thanh Xuân, Hà Nội', '2004-03-12', 'MALE', 'vuhainam@gmail.com', 'ACTIVE', 'USER', false, '2026-11-03 09:15:00+07'),
(23, 'luubaongoc', crypt('Pass@123', gen_salt('bf')), 'Lưu Bảo Ngọc', 'Quận 7, TP Hồ Chí Minh', '2005-07-21', 'FEMALE', 'luubaongoc@gmail.com', 'ACTIVE', 'USER', false, '2026-11-07 14:40:00+07'),
(24, 'caothanhtung', crypt('Pass@123', gen_salt('bf')), 'Cao Thanh Tùng', 'Hải Châu, Đà Nẵng', '2003-12-02', 'MALE', 'caothanhtung@gmail.com', 'ACTIVE', 'USER', false, '2026-11-10 08:05:00+07'),
(25, 'ngothuha', crypt('Pass@123', gen_salt('bf')), 'Ngô Thu Hà', 'Ninh Kiều, Cần Thơ', '2004-09-30', 'FEMALE', 'ngothuha@gmail.com', 'ACTIVE', 'USER', false, '2026-11-14 19:20:00+07'),
(26, 'quachgiahuy', crypt('Pass@123', gen_salt('bf')), 'Quách Gia Huy', 'Biên Hòa, Đồng Nai', '2002-05-17', 'MALE', 'quachgiahuy@gmail.com', 'ACTIVE', 'USER', false, '2026-11-16 10:30:00+07')
ON CONFLICT (id) DO NOTHING;

SELECT setval('users_id_seq', (SELECT MAX(id) FROM users));

-- 2. SEED FRIENDSHIPS (Social Graph)
INSERT INTO friendships (user1_id, user2_id) VALUES
(2, 3), -- nguyenvana - tranthib
(2, 4), -- nguyenvana - lequangc
(2, 5), -- nguyenvana - phamthid
(2, 6), -- nguyenvana - hoangvane
(3, 7), -- tranthib - vothif (2-step friend for nguyenvana)
(3, 8), -- tranthib - dangvang (2-step friend for nguyenvana)
(4, 9), -- lequangc - buithih (2-step friend for nguyenvana)
(5, 10) -- phamthid - donamk (2-step friend for nguyenvana)
ON CONFLICT DO NOTHING;

-- [P1] nguyenvana - accepted_demo: kết quả của lời mời ACCEPTED (nguyenvana có 5 bạn)
INSERT INTO friendships (user1_id, user2_id, created_at) VALUES
(2, 16, '2026-11-08 12:00:00+07')
ON CONFLICT DO NOTHING;

-- 3. SEED FRIEND REQUESTS
INSERT INTO friend_requests (sender_id, receiver_id, status) VALUES
(10, 2, 'PENDING'), -- donamk -> nguyenvana
(11, 2, 'PENDING'), -- maihoal -> nguyenvana
(2, 12, 'PENDING')  -- nguyenvana -> dinhvanm
ON CONFLICT DO NOTHING;

-- [P1] Lời mời đã xử lý
INSERT INTO friend_requests (sender_id, receiver_id, status, created_at) VALUES
(16, 2, 'ACCEPTED', '2026-11-08 10:00:00+07'), -- accepted_demo -> nguyenvana (đã có friendship)
(17, 2, 'REJECTED', '2026-11-09 15:00:00+07')  -- rejected_demo -> nguyenvana (không có friendship)
ON CONFLICT DO NOTHING;

-- 4. SEED BLOCK RELATIONS
INSERT INTO blocks (blocker_id, blocked_id) VALUES
(2, 14) -- nguyenvana blocks spammer01
ON CONFLICT DO NOTHING;

-- [P1] chanan_demo chặn nguyenvana (chiều ngược lại)
INSERT INTO blocks (blocker_id, blocked_id, created_at) VALUES
(15, 2, '2026-11-07 19:00:00+07')
ON CONFLICT DO NOTHING;

-- 5. SEED CONVERSATIONS
INSERT INTO conversations (id, name, type, is_encrypted, created_at, updated_at) VALUES
(1, NULL, 'DIRECT', false, NOW() - INTERVAL '5 days', NOW() - INTERVAL '10 minutes'),
(2, NULL, 'DIRECT', false, NOW() - INTERVAL '4 days', NOW() - INTERVAL '2 days'),
(3, 'Nhóm Đồ Án Java 24KTPM2', 'GROUP', true, NOW() - INTERVAL '3 days', NOW() - INTERVAL '1 hour'),
(4, 'Hội Bạn Cấp 3 Chuyên Tin', 'GROUP', false, NOW() - INTERVAL '2 days', NOW() - INTERVAL '5 hours'),
(5, 'CLB Tin Học Sinh Viên HCMUS', 'GROUP', true, NOW() - INTERVAL '1 day', NOW() - INTERVAL '3 hours'),
-- [Trang Yêu cầu 2] Hội thoại đang trống (chưa có tin nhắn nào) để thử tìm kiếm/nhảy tới và tránh crash
(6, 'Hội Thảo Luận Mới (Trống)', 'GROUP', false, NOW() - INTERVAL '1 day', NOW() - INTERVAL '1 day'),
-- [Trang Bonus] Cuộc trò chuyện giữa nguyenvana (id 2) và spammer01 (id 14) để gắn báo cáo spam với tin nhắn có thật
(7, NULL, 'DIRECT', false, '2026-11-10 21:00:00+07', '2026-11-10 21:30:00+07')
ON CONFLICT (id) DO NOTHING;

SELECT setval('conversations_id_seq', (SELECT MAX(id) FROM conversations));

-- 6. SEED CONVERSATION MEMBERS
INSERT INTO conversation_members (conversation_id, user_id, role, cleared_before) VALUES
-- c1: nguyenvana & tranthib
(1, 2, 'MEMBER', NULL), (1, 3, 'MEMBER', NULL),
-- c2: nguyenvana & lequangc ([Trang Yêu cầu 1] Mốc cleared_before cho lequangc; tin trước mốc này bị ẩn phía lequangc)
(2, 2, 'MEMBER', NULL), (2, 4, 'MEMBER', NOW() - INTERVAL '1 day'),
-- c3: Nhóm Đồ Án Java ([Trang Yêu cầu 3] Đúng 3 ADMIN theo BR-04.05 và 1 MEMBER)
(3, 2, 'ADMIN', NULL), (3, 3, 'ADMIN', NULL), (3, 4, 'ADMIN', NULL), (3, 5, 'MEMBER', NULL),
-- c4: Hội Bạn Cấp 3
(4, 3, 'ADMIN', NULL), (4, 2, 'MEMBER', NULL), (4, 7, 'MEMBER', NULL),
-- c5: CLB Tin Học
(5, 4, 'ADMIN', NULL), (5, 2, 'MEMBER', NULL), (5, 8, 'MEMBER', NULL), (5, 9, 'MEMBER', NULL),
-- c6: Hội Thảo Luận Mới (Trống)
(6, 2, 'ADMIN', NULL), (6, 5, 'MEMBER', NULL),
-- c7: Chat với spammer01
(7, 2, 'MEMBER', NULL), (7, 14, 'MEMBER', NULL)
ON CONFLICT DO NOTHING;

-- 7. SEED MESSAGES
INSERT INTO messages (id, conversation_id, sender_id, content, recalled_at, recalled_by, created_at) VALUES
(1, 1, 3, 'Chào An! Bạn đã làm xong phần UI Version 1 chưa?', NULL, NULL, NOW() - INTERVAL '3 hours'),
(2, 1, 2, 'Mình vừa hoàn thành xong toàn bộ màn hình Swing và FlatLaf rồi nhé Bích!', NULL, NULL, NOW() - INTERVAL '2 hours 30 minutes'),
(3, 1, 3, 'Tuyệt vời quá! Nhớ kiểm tra lại tính năng E2EE và tích hợp gợi ý LLM nhé.', NULL, NULL, NOW() - INTERVAL '1 hour'),
(4, 1, 2, 'Tin nhắn này bị thu hồi để test tính năng thu hồi', NOW() - INTERVAL '40 minutes', 2, NOW() - INTERVAL '45 minutes'),
-- [Trang Yêu cầu 2] Từ khóa "deadline đồ án" xuất hiện ở c1
(5, 1, 2, 'Đã chuẩn bị sẵn sàng nộp Version 1 rồi nhé! Nhớ hạn chót deadline đồ án Chủ nhật.', NULL, NULL, NOW() - INTERVAL '10 minutes'),
-- [Trang Yêu cầu 2] Từ khóa "deadline đồ án" xuất hiện ở g1 (c3)
(6, 3, 2, 'Chào cả nhóm! Chúng ta bắt đầu họp phân chia task V1 và chốt deadline đồ án nhé.', NULL, NULL, NOW() - INTERVAL '1 day 4 hours'),
(7, 3, 4, 'Mình phụ trách TV2: Chat, Nhóm chat và E2EE encryption badge.', NULL, NULL, NOW() - INTERVAL '1 day 3 hours'),
(8, 3, 5, 'Mình làm TV3: Thống kê JFreeChart, Báo cáo Spam và Biểu đồ hoạt động.', NULL, NULL, NOW() - INTERVAL '1 day 2 hours'),
(9, 3, 3, 'Mình làm TV1: Quản lý người dùng, Bạn bè và Đăng nhập/Đăng ký.', NULL, NULL, NOW() - INTERVAL '1 day 1 hour'),
-- [Trang Yêu cầu 1 & 2] Tin nhắn trong c2: tin cũ trước mốc clearedBefore của lequangc (id 4), và tin mới chứa từ khóa "deadline đồ án"
(10, 2, 2, 'Chào Cường, tuần trước bạn đã xem qua tài liệu kiến trúc chưa?', NULL, NULL, NOW() - INTERVAL '3 days'),
(11, 2, 4, 'Chào An! Mình đang kiểm tra lại deadline đồ án để hoàn thành đúng hạn.', NULL, NULL, NOW() - INTERVAL '2 hours'),
-- [Trang Bonus] Tin nhắn spam thật từ spammer01 (id 14) gửi nguyenvana (id 2) trong c7
(12, 7, 14, 'Dịch vụ vay vốn sinh viên lãi suất 0%, hỗ trợ làm đồ án bao đậu Zalo 0909xxxxxx!', NULL, NULL, '2026-11-10 21:30:00+07')
ON CONFLICT (id) DO NOTHING;

SELECT setval('messages_id_seq', COALESCE((SELECT MAX(id) FROM messages), 1), true);

-- 8. SEED MESSAGE RECEIPTS: trạng thái riêng theo từng người nhận.
INSERT INTO message_receipts (message_id, recipient_id, delivered_at, read_at) VALUES
-- Tin nhắn trực tiếp (c1: user 2 và 3).
(1, 2, NOW() - INTERVAL '2 hours 59 minutes', NOW() - INTERVAL '2 hours 58 minutes'),
(2, 3, NOW() - INTERVAL '2 hours 29 minutes', NOW() - INTERVAL '2 hours 28 minutes'),
(3, 2, NOW() - INTERVAL '59 minutes', NOW() - INTERVAL '58 minutes'),
(4, 3, NOW() - INTERVAL '44 minutes', NOW() - INTERVAL '43 minutes'),
(5, 3, NOW() - INTERVAL '9 minutes', NULL),
-- Tin nhóm: cùng một tin có thể có trạng thái khác nhau theo từng thành viên.
(6, 3, NOW() - INTERVAL '1 day 3 hours 59 minutes', NOW() - INTERVAL '1 day 3 hours 58 minutes'),
(6, 4, NOW() - INTERVAL '1 day 3 hours 59 minutes', NULL),
(6, 5, NULL, NULL),
(7, 2, NOW() - INTERVAL '1 day 2 hours 59 minutes', NOW() - INTERVAL '1 day 2 hours 58 minutes'),
(7, 3, NOW() - INTERVAL '1 day 2 hours 59 minutes', NULL),
(7, 5, NULL, NULL),
(8, 2, NOW() - INTERVAL '1 day 1 hour 59 minutes', NULL),
(8, 3, NOW() - INTERVAL '1 day 1 hour 59 minutes', NOW() - INTERVAL '1 day 1 hour 58 minutes'),
(8, 4, NULL, NULL),
(9, 2, NULL, NULL),
(9, 4, NOW() - INTERVAL '59 minutes', NULL),
(9, 5, NOW() - INTERVAL '59 minutes', NOW() - INTERVAL '58 minutes'),
-- Tin nhắn c2 (id 10, 11) và c7 (id 12)
(10, 4, NOW() - INTERVAL '3 days' + INTERVAL '1 minute', NOW() - INTERVAL '3 days' + INTERVAL '2 minutes'),
(11, 2, NOW() - INTERVAL '1 hour 59 minutes', NOW() - INTERVAL '1 hour 58 minutes'),
(12, 2, '2026-11-10 21:30:30+07', '2026-11-10 21:40:00+07')
ON CONFLICT (message_id, recipient_id) DO NOTHING;

-- 8b. SEED MESSAGE DELETIONS ([Trang Yêu cầu 1] Xóa tin phía tôi: nguyenvana xóa tin nhắn id=2 phía mình)
INSERT INTO message_deletions (message_id, user_id, deleted_at) VALUES
(2, 2, NOW() - INTERVAL '1 hour')
ON CONFLICT DO NOTHING;

-- 9. SEED LOGIN HISTORY
INSERT INTO login_history (user_id, username, full_name, ip_address, device_info, login_time) VALUES
(1, 'admin', 'Quản Trị Viên Hệ Thống', '192.168.1.100', 'Windows 11 / Chrome Desktop', NOW() - INTERVAL '5 hours'),
(2, 'nguyenvana', 'Nguyễn Văn An', '192.168.1.105', 'Windows 11 / UserApp Desktop', NOW() - INTERVAL '3 hours'),
(3, 'tranthib', 'Trần Thị Bích', '14.161.22.4', 'macOS Sonoma / UserApp Desktop', NOW() - INTERVAL '2 hours'),
(4, 'lequangc', 'Lê Quang Cường', '113.160.10.88', 'Linux Ubuntu / UserApp Desktop', NOW() - INTERVAL '1 day'),
(5, 'phamthid', 'Phạm Thị Dung', '171.244.15.2', 'Windows 10 / UserApp Desktop', NOW() - INTERVAL '2 days'),
(6, 'hoangvane', 'Hoàng Văn Em', '42.112.30.9', 'Windows 11 / UserApp Desktop', NOW() - INTERVAL '3 days'),
-- [P1] Nhiều lần đăng nhập của nguyenvana vào thời điểm cố định
(2, 'nguyenvana', 'Nguyễn Văn An', '192.168.1.105', 'Windows 11 / UserApp Desktop', '2026-11-10 08:00:00+07'),
(2, 'nguyenvana', 'Nguyễn Văn An', '10.0.0.24', 'Windows 10 / UserApp Desktop', '2026-11-11 20:30:00+07'),
(2, 'nguyenvana', 'Nguyễn Văn An', '192.168.1.105', 'Windows 11 / UserApp Desktop', '2026-11-12 09:00:00+07');

-- 10. SEED APP OPEN EVENTS [TV3]
-- Sinh đúng theo cùng công thức với MockDataSeeder để A08/A09 cho cùng số liệu trên mock và PostgreSQL:
-- user_id = (k % 14) + 1 (14 user gốc), ngày = (k % 27) + 1 (riêng 11/2026: (k % 16) + 1), giờ = k % 23, phút = (k * 7) % 59.
DO $$
DECLARE
    counts2025 INT[] := ARRAY[15, 22, 38, 45, 60, 52, 48, 70, 85, 90, 110, 130];
    counts2026 INT[] := ARRAY[140, 155, 170, 190, 210, 230, 250, 280, 310, 340, 120, 0];
    m INT;
    k INT;
    max_day INT;
BEGIN
    FOR m IN 1..12 LOOP
        FOR k IN 0..(counts2025[m] - 1) LOOP
            INSERT INTO app_open_events (user_id, opened_at)
            VALUES ((k % 14) + 1, make_timestamptz(2025, m, (k % 27) + 1, k % 23, (k * 7) % 59, 0, 'Asia/Ho_Chi_Minh'));
        END LOOP;
    END LOOP;

    FOR m IN 1..11 LOOP
        max_day := CASE WHEN m = 11 THEN 16 ELSE 27 END;
        FOR k IN 0..(counts2026[m] - 1) LOOP
            INSERT INTO app_open_events (user_id, opened_at)
            VALUES ((k % 14) + 1, make_timestamptz(2026, m, (k % max_day) + 1, k % 23, (k * 7) % 59, 0, 'Asia/Ho_Chi_Minh'));
        END LOOP;
    END LOOP;
END $$;

-- 11. SEED SPAM REPORTS [TV3] (khớp MockDataSeeder; SR001 gắn tin nhắn spam id 12)
INSERT INTO spam_reports (id, reporter_id, reported_user_id, message_id, reason, status, reported_at) VALUES
(1, 2, 14, 12, 'Tài khoản gửi tin nhắn rác quảng cáo vay tiền, lừa đảo sinh viên.', 'RESOLVED', '2026-11-10 21:45:00+07'),
(2, 3, 14, NULL, 'Liên tục spam tin nhắn làm phiền trong giờ làm việc.', 'RESOLVED', '2026-11-11 08:20:00+07'),
(3, 11, 13, NULL, 'Tài khoản có hành vi quấy rối khi tham gia thảo luận nhóm.', 'RESOLVED', '2026-11-09 15:00:00+07'),
(4, 6, 10, NULL, 'Nghi vấn xúc phạm danh dự qua tin nhắn riêng.', 'PENDING', '2026-11-12 20:10:00+07'),
(5, 5, 3, NULL, 'Báo cáo nhầm lẫn liên quan đến tài liệu nhóm học tập.', 'RESOLVED', '2026-11-14 11:30:00+07'),
(6, 8, 7, NULL, 'Liên tục gửi tin nhắn quảng cáo bán hàng làm phiền vào ban đêm.', 'PENDING', '2026-11-15 18:00:00+07'),
(7, 3, 6, NULL, 'Người này liên tục gửi tin nhắn kèm đường link lạ.', 'PENDING', '2026-11-16 09:50:00+07'),
(8, 5, 8, NULL, 'Gửi tin nhắn tuyển dụng việc nhẹ lương cao đáng ngờ.', 'PENDING', '2026-11-16 09:55:00+07'),
(9, 4, 10, NULL, 'Gửi lời mời đầu tư tiền ảo nhiều lần dù đã từ chối.', 'PENDING', '2026-11-16 10:00:00+07'),
(10, 2, 3, NULL, 'Người này liên tục gửi đường dẫn quảng cáo không mong muốn.', 'PENDING', '2026-11-16 10:05:00+07')
ON CONFLICT DO NOTHING;

SELECT setval('spam_reports_id_seq', (SELECT MAX(id) FROM spam_reports));

