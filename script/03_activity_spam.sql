-- ============================================================================
-- SCRIPT 03: ACTIVITY LOGS & SPAM REPORTS [TV3]
-- Project: Java Desktop Chat System
-- Tables: login_history, app_open_events, spam_reports
-- ============================================================================

\connect chat_system_db;

-- 1. Table: login_history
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

-- 2. Table: app_open_events
CREATE TABLE IF NOT EXISTS app_open_events (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    opened_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_app_open_user_time ON app_open_events (user_id, opened_at);
CREATE INDEX idx_app_open_time ON app_open_events (opened_at);

-- 3. Table: spam_reports
CREATE TABLE IF NOT EXISTS spam_reports (
    id BIGSERIAL PRIMARY KEY,
    reporter_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    reported_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    message_id BIGINT REFERENCES messages(id) ON DELETE SET NULL,
    reason TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'RESOLVED', 'DISMISSED')),
    reported_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_spam_not_self CHECK (reporter_id <> reported_user_id)
);

CREATE INDEX idx_spam_reports_status ON spam_reports (status);
CREATE INDEX idx_spam_reports_reported_user ON spam_reports (reported_user_id);
CREATE INDEX idx_spam_reports_time ON spam_reports (reported_at DESC);

