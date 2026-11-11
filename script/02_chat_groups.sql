-- ============================================================================
-- SCRIPT 02: CHAT & GROUPS MODULE [TV2]
-- Project: Java Desktop Chat System
-- Tables: conversations, conversation_members, messages, message_deletions
-- Chạy trên database chat_system_db, sau 01.
-- ============================================================================

-- 1. Table: conversations
CREATE TABLE IF NOT EXISTS conversations (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(150), -- NULL cho chat riêng, tên nhóm cho chat nhóm
    type VARCHAR(20) NOT NULL DEFAULT 'DIRECT' CHECK (type IN ('DIRECT', 'GROUP')),
    is_encrypted BOOLEAN NOT NULL DEFAULT FALSE, -- E2EE (USR-04.07)
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_conversations_type ON conversations (type);
CREATE INDEX idx_conversations_updated_at ON conversations (updated_at DESC);

-- 2. Table: conversation_members
-- Tối đa 3 ADMIN mỗi nhóm (BR-04.05) được kiểm tra ở GroupBUS.
CREATE TABLE IF NOT EXISTS conversation_members (
    id BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role VARCHAR(20) NOT NULL DEFAULT 'MEMBER' CHECK (role IN ('MEMBER', 'ADMIN')),
    joined_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    -- USR-03.06: "xóa toàn bộ lịch sử" phía thành viên này; tin trước mốc này bị ẩn với họ,
    -- dữ liệu của người còn lại không bị xóa. NULL = chưa xóa.
    cleared_before TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_conv_member UNIQUE (conversation_id, user_id)
);

CREATE INDEX idx_conv_members_user ON conversation_members (user_id);
CREATE INDEX idx_conv_members_conv ON conversation_members (conversation_id);

-- 3. Table: messages
CREATE TABLE IF NOT EXISTS messages (
    id BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    sender_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    content TEXT NOT NULL,
    -- Trạng thái đã gửi / đã nhận / đã đọc
    status VARCHAR(20) NOT NULL DEFAULT 'SENT' CHECK (status IN ('SENT', 'DELIVERED', 'READ')),
    -- Thu hồi với mọi người (USR-03.07); NULL = chưa thu hồi
    recalled_at TIMESTAMP WITH TIME ZONE,
    recalled_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_messages_conv_created ON messages (conversation_id, created_at);
CREATE INDEX idx_messages_sender ON messages (sender_id);
-- Tin offline (USR-03.04, NFR-17): lấy nhanh các tin chưa giao khi người nhận đăng nhập lại
CREATE INDEX idx_messages_undelivered ON messages (conversation_id) WHERE status = 'SENT';

-- 4. Table: message_deletions (xóa tin phía tôi, USR-03.07)
CREATE TABLE IF NOT EXISTS message_deletions (
    id BIGSERIAL PRIMARY KEY,
    message_id BIGINT NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    deleted_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_message_deletion UNIQUE (message_id, user_id)
);

CREATE INDEX idx_message_deletions_user ON message_deletions (user_id, message_id);
