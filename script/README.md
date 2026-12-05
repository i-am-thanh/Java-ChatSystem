# HƯỚNG DẪN CÀI ĐẶT & CHẠY SCRIPT POSTGRESQL

Chuyển dữ liệu hiện có lên Supabase (giữ DB local, không chạy script 00 trên cloud):
[SUPABASE_DATABASE.md](../docs/SUPABASE_DATABASE.md).

Thư mục này chứa toàn bộ mã nguồn script SQL thiết kế cơ sở dữ liệu cho Đồ án Hệ thống Chat (PostgreSQL 14+).

---

## 1. Danh mục các file script theo thứ tự thực thi

1. `00_create_database.sql` [TV3]: Tạo cơ sở dữ liệu `chat_system_db` (UTF8, template0, không ghi cứng locale nên chạy được trên PostgreSQL cho Windows).
2. `01_accounts_social.sql` [TV1]: Extension `pgcrypto`; bảng `users`, `friend_requests`, `friendships`, `blocks`, `login_history`.
3. `02_chat_groups.sql` [TV2]: Bảng `conversations`, `conversation_members` (có `cleared_before`), `messages` (có `recalled_at`, `recalled_by`), `message_receipts` (trạng thái SENT/DELIVERED/READ theo từng người nhận), `message_deletions`.
4. `03_activity_spam.sql` [TV3]: Bảng `app_open_events`, `spam_reports`.
5. `90_seed.sql`: Bộ dữ liệu mẫu tiếng Việt đồng bộ hoàn toàn với `MockDataSeeder` (21 người dùng, gồm 7 user demo cho kiểm tra TV1, mật khẩu BCrypt `Pass@123` / admin `Admin@123`, quan hệ bạn bè 1-step & 2-step, các nhóm chat, tin nhắn E2EE, báo cáo spam, lịch sử đăng nhập & sự kiện mở app 2025-2026).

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

Các script không dùng lệnh `\connect` của psql nên chạy được trong Query Tool.

1. Mở **pgAdmin 4** và kết nối tới PostgreSQL Server.
2. Mở **Query Tool** trên database `postgres`:
   - Chạy `00_create_database.sql`. Nếu pgAdmin báo `DROP DATABASE cannot run inside a transaction block`, bôi đen và chạy từng câu lệnh một.
3. Refresh danh sách Databases, chuột phải vào `chat_system_db` chọn **Query Tool**, rồi chạy lần lượt:
   - Chạy `01_accounts_social.sql`
   - Chạy `02_chat_groups.sql`
   - Chạy `03_activity_spam.sql`
   - Chạy `90_seed.sql`

---

## 4. Ghi chú ràng buộc dành cho DAO

- `friendships`: mỗi cặp bạn chỉ lưu một dòng với `user1_id < user2_id`; DAO sắp xếp hai id trước khi INSERT hoặc tìm kiếm.
- `friend_requests`, `spam_reports`: có unique index trên cặp người gửi/nhận khi `status = 'PENDING'`, nên gửi trùng sẽ lỗi `23505` (unique_violation); BUS nên kiểm tra trước để báo lỗi thân thiện.
- `messages`: tin chưa thu hồi có `recalled_at IS NULL`. Tin bị ẩn với một người nếu nằm trong `message_deletions` của họ hoặc `created_at <= conversation_members.cleared_before`.
- Đã chạy thử toàn bộ 00 → 90 trên PostgreSQL 16 trống (11/11/2026).

## 5. Quyền hệ thống users.role (29/11/2026)

Schema 01 có `users.role NOT NULL DEFAULT 'USER'`, chỉ nhận `USER` hoặc `ADMIN`.
Seed 90 ghi role tường minh: admin mẫu là ADMIN, 25 user còn lại là USER.
Quyền này độc lập với quyền ADMIN trong nhóm chat.

Nếu đã có database V1, không chạy lại script 00 (có lệnh xóa DB). Chạy migration giữ dữ liệu:

```powershell
psql -U postgres -d chat_system_db -v ON_ERROR_STOP=1 -f 04_users_role.sql
```

Hoặc mở Query Tool trên database hiện có và chạy nội dung `04_users_role.sql`.
Migration gán ADMIN cho bản ghi admin demo có đủ id=1, username=admin, email=admin@chat.vn;
tài khoản khác nhận mặc định USER. Chạy lại migration không xóa dữ liệu.
Với database mới, cột đã có trong script 01 nên không cần script 04.
Role đã được kiểm tra trên PostgreSQL thật trong Phase 1; hướng dẫn TLS hiện tại:
[TLS_LOGIN.md](../docs/TLS_LOGIN.md).

## 6. Database cục bộ Phase 1 của TV1

Xem [PHASE1_TV1.md](../docs/PHASE1_TV1.md). Script `local-postgres.ps1` dùng cluster riêng
ở `.local/`, cổng 55432, không xóa database hiện hữu. Migration `05_account_identity.sql`
thêm unique index không phân biệt hoa/thường cho username và email; script 01 cũng có các
index này cho database mới. Kiểm thử chỉ reset `chatme_phase1_test`, tách khỏi dữ liệu ứng dụng.

Migration `06_friend_pending_pair.sql` bổ sung unique cặp pending hai chiều. Database V1
chạy lần lượt 04, 05, 06; database mới có đầy đủ các index trong 01. Migration dừng nếu dữ liệu
cũ vi phạm unique, không tự xóa/gộp dữ liệu. Đã chạy 01/02/03/04/05/06/90 trên database PostgreSQL
16.16 trống: 26 users, 1 ADMIN, 26 BCrypt hashes. Script 00 chỉ dùng khi chủ động tạo lại DB.
