# HƯỚNG DẪN CÀI ĐẶT & CHẠY SCRIPT POSTGRESQL

Thư mục này chứa toàn bộ mã nguồn script SQL thiết kế cơ sở dữ liệu cho Đồ án Hệ thống Chat (PostgreSQL 14+).

---

## 1. Danh mục các file script theo thứ tự thực thi

1. `00_create_database.sql`: Khởi tạo cơ sở dữ liệu `chat_system_db` và các Extension mật mã (`pgcrypto`, `uuid-ossp`).
2. `01_accounts_social.sql` [TV1]: Bảng `users`, `friend_requests`, `friendships`, `blocks`.
3. `02_chat_groups.sql` [TV2]: Bảng `conversations`, `conversation_members`, `messages`, `message_deletions`.
4. `03_activity_spam.sql` [TV3]: Bảng `login_history`, `app_open_events`, `spam_reports`.
5. `90_seed.sql`: Bộ dữ liệu mẫu tiếng Việt đồng bộ hoàn toàn với `MockDataSeeder` (14 người dùng, quan hệ bạn bè 1-step & 2-step, các nhóm chat, tin nhắn E2EE, báo cáo spam, lịch sử đăng nhập & sự kiện mở app 2025-2026).

---

## 2. Hướng dẫn chạy bằng dòng lệnh (psql)

Mở Terminal / PowerShell tại thư mục `ChatSystem/script`:

```bash
# 1. Tạo database
psql -U postgres -f 00_create_database.sql

# 2. Tạo các bảng theo phân hệ
psql -U postgres -d chat_system_db -f 01_accounts_social.sql
psql -U postgres -d chat_system_db -f 02_chat_groups.sql
psql -U postgres -d chat_system_db -f 03_activity_spam.sql

# 3. Nạp dữ liệu mẫu thử nghiệm
psql -U postgres -d chat_system_db -f 90_seed.sql
```

Hoặc thực thi liên tiếp trong một câu lệnh:

```bash
psql -U postgres -f 00_create_database.sql && psql -U postgres -d chat_system_db -f 01_accounts_social.sql && psql -U postgres -d chat_system_db -f 02_chat_groups.sql && psql -U postgres -d chat_system_db -f 03_activity_spam.sql && psql -U postgres -d chat_system_db -f 90_seed.sql
```

---

## 3. Hướng dẫn chạy trên pgAdmin 4

1. Mở **pgAdmin 4** và kết nối tới PostgreSQL Server.
2. Mở công cụ **Query Tool**.
3. Mở và thực thi lần lượt từng file theo thứ tự:
   - `00_create_database.sql`
   - Chuột phải vào `chat_system_db` chọn **Query Tool**
   - Chạy `01_accounts_social.sql`
   - Chạy `02_chat_groups.sql`
   - Chạy `03_activity_spam.sql`
   - Chạy `90_seed.sql`

