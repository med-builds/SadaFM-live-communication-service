package com.sadafm.livecommunication.notification.domain;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.data.annotation.GeneratedValue;
import io.micronaut.data.annotation.Id;
import io.micronaut.data.annotation.MappedEntity;
import java.time.Instant;
import java.util.UUID;

@MappedEntity("room_live_activity_end_outbox")
public record LiveActivityEndEntry(@Id @GeneratedValue Long id, UUID roomId,
                                   @Nullable UUID userId, @Nullable String activityId,
                                   int attempts, Instant nextAttemptAt,
                                   @Nullable Instant lockedUntil, Instant createdAt) {}
