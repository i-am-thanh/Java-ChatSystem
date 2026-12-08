-- Additive U10 migration, run once (safe to repeat) on an EXISTING chat schema.
-- No seed/reset. Back up shared DB and coordinate deployment before applying there.
BEGIN;
CREATE TABLE IF NOT EXISTS chat_clear_operations (
    actor_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    operation_id UUID NOT NULL,
    conversation_id BIGINT NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    cleared_before TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (actor_id, operation_id)
);
COMMIT;
