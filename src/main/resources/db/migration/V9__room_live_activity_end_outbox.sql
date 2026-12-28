-- Terminal-only notifications; never retain FCM or ActivityKit credentials here.
-- Separate from room metadata mutations because a closed room must still dispatch.
CREATE TABLE room_live_activity_end_outbox (
    id BIGSERIAL PRIMARY KEY,
    room_id UUID NOT NULL,
    user_id UUID,
    activity_id VARCHAR(32),
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    locked_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (activity_id IS NULL OR (user_id IS NOT NULL AND activity_id ~ '^[0-9a-f]{32}$'))
);
CREATE UNIQUE INDEX idx_live_activity_end_room ON room_live_activity_end_outbox(room_id)
    WHERE user_id IS NULL;
CREATE UNIQUE INDEX idx_live_activity_end_member ON room_live_activity_end_outbox(room_id,user_id)
    WHERE user_id IS NOT NULL AND activity_id IS NULL;
CREATE UNIQUE INDEX idx_live_activity_end_exact ON room_live_activity_end_outbox(room_id,user_id,activity_id)
    WHERE activity_id IS NOT NULL;
CREATE INDEX idx_live_activity_end_pending ON room_live_activity_end_outbox(next_attempt_at,id);
