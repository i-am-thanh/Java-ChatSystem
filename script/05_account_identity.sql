-- TV1 Phase 1: DB bảo đảm unique username/email theo cùng quy tắc không phân biệt hoa thường.
-- Nếu DB cũ có bản ghi trùng sau lower(), migration dừng để nhóm xử lý tường minh.
BEGIN;
CREATE UNIQUE INDEX IF NOT EXISTS uq_users_username_ci ON users (LOWER(username));
CREATE UNIQUE INDEX IF NOT EXISTS uq_users_email_ci ON users (LOWER(email));
COMMIT;
