-- ============================================================================
-- SCRIPT 01: ACCOUNTS, SOCIAL & LOGIN HISTORY [TV1]
-- Project: Java Desktop Chat System
-- Tables: users, friend_requests, friendships, blocks, login_history
-- Chạy trên database chat_system_db (psql -d chat_system_db hoặc Query Tool của DB đó).
-- ============================================================================

-- pgcrypto: dùng crypt()/gen_salt('bf') để seed mật khẩu dạng BCrypt (NFR-10)
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- 1. Table: users
CREATE TABLE IF NOT EXISTS users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL, -- BCrypt, không lưu plaintext (NFR-10)
    full_name VARCHAR(100) NOT NULL,
    address VARCHAR(255),
    date_of_birth DATE,
    gender VARCHAR(10) CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    email VARCHAR(100) NOT NULL UNIQUE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'LOCKED')),
    role VARCHAR(10) NOT NULL DEFAULT 'USER' CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN')),
    is_online BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_users_username ON users (LOWER(username));
CREATE INDEX idx_users_full_name ON users (LOWER(full_name));
CREATE INDEX idx_users_status ON users (status);
CREATE INDEX idx_users_created_at ON users (created_at);
CREATE UNIQUE INDEX uq_users_username_ci ON users (LOWER(username));
CREATE UNIQUE INDEX uq_users_email_ci ON users (LOWER(email));

-- 2. Table: friend_requests
CREATE TABLE IF NOT EXISTS friend_requests (
    id BIGSERIAL PRIMARY KEY,
    sender_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    receiver_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_friend_req_not_self CHECK (sender_id <> receiver_id) -- BR-02.01
);

CREATE INDEX idx_friend_req_receiver ON friend_requests (receiver_id, status);
CREATE INDEX idx_friend_req_sender ON friend_requests (sender_id, status);
-- BR-02.02: không có hai lời mời PENDING trùng cặp người gửi/nhận
CREATE UNIQUE INDEX uq_friend_req_pending ON friend_requests (sender_id, receiver_id)
    WHERE status = 'PENDING';
CREATE UNIQUE INDEX uq_friend_pending_pair ON friend_requests (LEAST(sender_id, receiver_id), GREATEST(sender_id, receiver_id))
    WHERE status = 'PENDING';

-- 3. Table: friendships
-- Mỗi cặp bạn lưu một dòng, luôn user1_id < user2_id (DAO phải sắp xếp trước khi INSERT/SELECT).
CREATE TABLE IF NOT EXISTS friendships (
    id BIGSERIAL PRIMARY KEY,
    user1_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    user2_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_friendship_order CHECK (user1_id < user2_id),
    CONSTRAINT uq_friendship_pair UNIQUE (user1_id, user2_id)
);

CREATE INDEX idx_friendships_user1 ON friendships (user1_id);
CREATE INDEX idx_friendships_user2 ON friendships (user2_id);

-- 4. Table: blocks
CREATE TABLE IF NOT EXISTS blocks (
    id BIGSERIAL PRIMARY KEY,
    blocker_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    blocked_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_block_not_self CHECK (blocker_id <> blocked_id),
    CONSTRAINT uq_block_pair UNIQUE (blocker_id, blocked_id)
);

CREATE INDEX idx_blocks_blocker ON blocks (blocker_id);
CREATE INDEX idx_blocks_blocked ON blocks (blocked_id);

-- 5. Table: login_history (ADM-01.10, ADM-02)
CREATE TABLE IF NOT EXISTS login_history (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    username VARCHAR(50) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    ip_address VARCHAR(45) NOT NULL,
    device_info VARCHAR(255) NOT NULL,
    login_time TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_login_history_time ON login_history (login_time DESC);
CREATE INDEX idx_login_history_user ON login_history (user_id);
CREATE INDEX idx_login_history_username ON login_history (username);
