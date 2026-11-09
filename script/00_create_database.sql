-- ============================================================================
-- SCRIPT 00: CREATE DATABASE & EXTENSIONS
-- Project: Java Desktop Chat System (HCMUS - Java Application Programming)
-- Database Engine: PostgreSQL 14+
-- ============================================================================

-- Terminate active connections if recreating
SELECT pg_terminate_backend(pg_stat_activity.pid)
FROM pg_stat_activity
WHERE pg_stat_activity.datname = 'chat_system_db'
  AND pid <> pg_backend_pid();

DROP DATABASE IF EXISTS chat_system_db;

CREATE DATABASE chat_system_db
    WITH 
    OWNER = postgres
    ENCODING = 'UTF8'
    LC_COLLATE = 'en_US.UTF-8'
    LC_CTYPE = 'en_US.UTF-8'
    TABLESPACE = pg_default
    CONNECTION LIMIT = -1;

\connect chat_system_db

-- Useful extensions for security & hashing
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

