-- Migration cho database đã tạo từ schema V1. Chạy một lần trước khi dùng server thật.
-- Không cần chạy migration này khi tạo mới bằng 01_accounts_social.sql.
BEGIN;
ALTER TABLE users ADD COLUMN IF NOT EXISTS role VARCHAR(10) NOT NULL DEFAULT 'USER';
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint
                   WHERE conrelid = 'users'::regclass AND conname = 'chk_users_role') THEN
        ALTER TABLE users ADD CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN'));
    END IF;
END $$;
-- Chỉ gán ADMIN cho tài khoản demo đã biết trong seed; không suy quyền khi LOGIN.
UPDATE users SET role = 'ADMIN'
WHERE id = 1 AND username = 'admin' AND email = 'admin@chat.vn';
COMMIT;
