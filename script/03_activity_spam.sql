-- ============================================================================
-- SCRIPT 03: ACTIVITY & SPAM REPORTS [TV3]
-- Project: Java Desktop Chat System
-- Tables: app_open_events, spam_reports
-- Chạy trên database chat_system_db, sau 01 và 02.
-- (login_history đã chuyển sang 01_accounts_social.sql, thuộc TV1)
-- ============================================================================

-- 1. Table: app_open_events (ADM-08, ADM-09)
-- Mỗi lần mở ứng dụng đều phải đăng nhập (không dùng refresh token), nên ghi một dòng mỗi lần đăng nhập thành công.
CREATE TABLE IF NOT EXISTS app_open_events (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    opened_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_app_open_user_time ON app_open_events (user_id, opened_at);
CREATE INDEX idx_app_open_time ON app_open_events (opened_at);

-- 2. Table: spam_reports (USR-05.01, ADM-04)
CREATE TABLE IF NOT EXISTS spam_reports (
    id BIGSERIAL PRIMARY KEY,
    reporter_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    reported_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    message_id BIGINT REFERENCES messages(id) ON DELETE SET NULL,
    reason TEXT NOT NULL CHECK (length(trim(reason)) > 0), -- bắt buộc có lý do
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'RESOLVED')),
    reported_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_spam_not_self CHECK (reporter_id <> reported_user_id)
);

CREATE INDEX idx_spam_reports_status ON spam_reports (status);
CREATE INDEX idx_spam_reports_reported_user ON spam_reports (reported_user_id);
CREATE INDEX idx_spam_reports_time ON spam_reports (reported_at DESC);
-- Không báo trùng khi báo cáo trước đó còn đang chờ xử lý
CREATE UNIQUE INDEX uq_spam_report_pending ON spam_reports (reporter_id, reported_user_id)
    WHERE status = 'PENDING';
