-- Một lời mời chờ duy nhất cho cặp A/B, kể cả gửi ngược chiều.
-- Không tự xóa dữ liệu cũ: nếu đã có cặp trùng, dừng để người quản trị kiểm tra.
BEGIN;
CREATE UNIQUE INDEX IF NOT EXISTS uq_friend_pending_pair
ON friend_requests (LEAST(sender_id, receiver_id), GREATEST(sender_id, receiver_id))
WHERE status = 'PENDING';
COMMIT;
