-- ============================================================================
-- SCRIPT 00: CREATE DATABASE [TV3]
-- Project: Java Desktop Chat System (HCMUS - Java Application Programming)
-- Database Engine: PostgreSQL 14+
-- Chạy khi đang kết nối vào database "postgres".
-- ============================================================================

-- Ngắt các kết nối đang mở nếu tạo lại database
SELECT pg_terminate_backend(pg_stat_activity.pid)
FROM pg_stat_activity
WHERE pg_stat_activity.datname = 'chat_system_db'
  AND pid <> pg_backend_pid();

DROP DATABASE IF EXISTS chat_system_db;

-- Không ghi cứng LC_COLLATE/LC_CTYPE: tên locale 'en_US.UTF-8' không tồn tại
-- trên PostgreSQL cài trên Windows (NFR-01). Dùng template0 + UTF8 để chạy được mọi nơi.
CREATE DATABASE chat_system_db
    WITH
    OWNER = postgres
    TEMPLATE = template0
    ENCODING = 'UTF8'
    CONNECTION LIMIT = -1;
