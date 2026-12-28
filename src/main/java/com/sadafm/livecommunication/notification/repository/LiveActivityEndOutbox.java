package com.sadafm.livecommunication.notification.repository;

import com.sadafm.livecommunication.notification.domain.LiveActivityEndEntry;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.data.annotation.Query;
import io.micronaut.data.jdbc.annotation.JdbcRepository;
import io.micronaut.data.model.query.builder.sql.Dialect;
import io.micronaut.data.repository.CrudRepository;

import java.util.Optional;
import java.util.UUID;

@JdbcRepository(dialect = Dialect.POSTGRES)
public interface LiveActivityEndOutbox extends CrudRepository<LiveActivityEndEntry, Long> {

    @Query(value = """
            INSERT INTO room_live_activity_end_outbox(room_id,user_id,activity_id)
            VALUES (:roomId,:userId,:activityId) ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    void enqueue(UUID roomId, @Nullable UUID userId, @Nullable String activityId);

    @Query(value = """
            UPDATE room_live_activity_end_outbox AS item
            SET locked_until = now() + INTERVAL '1 minute', attempts = attempts + 1
            WHERE id = (
                SELECT candidate.id FROM room_live_activity_end_outbox AS candidate
                WHERE candidate.next_attempt_at <= now()
                AND (candidate.locked_until IS NULL OR candidate.locked_until <= now())
                AND candidate.created_at > now() - INTERVAL '8 hours'
                AND candidate.attempts < 12
                ORDER BY candidate.next_attempt_at, candidate.id
                FOR UPDATE SKIP LOCKED LIMIT 1
            ) RETURNING item.*
            """, nativeQuery = true)
    Optional<LiveActivityEndEntry> claim();

    @Query(value = """
            UPDATE room_live_activity_end_outbox
            SET locked_until = NULL, next_attempt_at = now() + make_interval(secs => :delay)
            WHERE id = :id AND attempts = :attempt
            """, nativeQuery = true)
    int retry(Long id, int attempt, int delay);

    @Query(value = """
            DELETE FROM room_live_activity_end_outbox WHERE id = :id AND attempts = :attempt
            """, nativeQuery = true)
    int acknowledge(Long id, int attempt);

    @Query(value = """
            DELETE FROM room_live_activity_end_outbox
            WHERE created_at <= now() - INTERVAL '8 hours'
            OR (attempts >= 12 AND locked_until <= now())
            """, nativeQuery = true)
    int purgeExpired();
}
