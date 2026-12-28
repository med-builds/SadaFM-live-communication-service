package com.sadafm.livecommunication.notification.service.impl;

import com.sadafm.livecommunication.notification.integration.LiveActivityDispatchClient;
import com.sadafm.livecommunication.notification.repository.LiveActivityEndOutbox;
import com.sadafm.livecommunication.notification.service.RoomLiveActivities;
import com.sadafm.livecommunication.presence.repository.PresenceRepository;
import com.sadafm.livecommunication.room.domain.VoiceRoomStatus;
import com.sadafm.livecommunication.room.repository.VoiceRoomRepository;
import io.micronaut.context.annotation.Value;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import io.micronaut.http.exceptions.HttpStatusException;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import io.micronaut.scheduling.annotation.Scheduled;
import jakarta.inject.Singleton;
import lombok.extern.slf4j.Slf4j;

import java.util.UUID;

@Singleton
@Slf4j
class RoomLiveActivitiesImpl implements RoomLiveActivities {
    private final VoiceRoomRepository rooms;
    private final PresenceRepository presence;
    private final LiveActivityDispatchClient client;
    private final LiveActivityEndOutbox outbox;
    private final boolean configured;

    RoomLiveActivitiesImpl(VoiceRoomRepository rooms, PresenceRepository presence,
                           LiveActivityDispatchClient client, LiveActivityEndOutbox outbox,
                           @Value("${notifications.internal-secret:}") String secret) {
        this.rooms = rooms;
        this.presence = presence;
        this.client = client;
        this.outbox = outbox;
        this.configured = secret != null && !secret.isBlank();
    }

    @Override
    public void register(UUID room, UUID owner, String activity, String fcm, String push) {
        requireConfigured();
        requireMembership(room, owner);
        relay(() -> client.register(new LiveActivityDispatchClient.Register(owner, room, activity, fcm, push)));
        // A terminal hook may have run while the internal request was in flight.
        // Queue the definitive terminal scope (even if no registration exists yet).
        // Temporary disconnects must never trigger a remote END.
        if (rooms.findByIdAndStatus(room, VoiceRoomStatus.ACTIVE).isEmpty()) {
            endRoom(room);
            throw new HttpStatusException(HttpStatus.NOT_FOUND, "Room unavailable");
        }
        if (presence.isBanned(room, owner)) {
            endMember(room, owner);
            throw new HttpStatusException(HttpStatus.FORBIDDEN, "Activity registration unavailable");
        }
    }

    @Override
    public void revoke(UUID room, UUID owner, String activity) {
        requireConfigured();
        // Intentionally allowed after room close, kick or app disconnect.
        relay(() -> client.revoke(new LiveActivityDispatchClient.Revoke(owner, room, activity)));
    }

    @Override
    public void endRoom(UUID room) {
        if (configured) outbox.enqueue(room, null, null);
    }

    @Override
    public void endMember(UUID room, UUID owner) {
        if (!configured) return;
        try {
            outbox.enqueue(room, owner, null);
        } catch (RuntimeException e) {
            // Redis ban is already authoritative. Do not prevent media removal
            // because the optional activity delivery path failed.
            log.warn("Could not enqueue member activity dismissal ({})", e.getClass().getSimpleName());
        }
    }

    @Scheduled(fixedDelay = "5s", initialDelay = "5s")
    @ExecuteOn(TaskExecutors.VIRTUAL)
    void sendPending() {
        if (!configured) return;
        for (int i = 0; i < 16; i++) {
            var entry = outbox.claim().orElse(null);
            if (entry == null) return;
            try {
                client.end(new LiveActivityDispatchClient.End(entry.roomId(), entry.userId(), entry.activityId()));
                outbox.acknowledge(entry.id(), entry.attempts());
            } catch (RuntimeException e) {
                try {
                    outbox.retry(entry.id(), entry.attempts(), Math.min(300, 5 << Math.min(6, entry.attempts() - 1)));
                } catch (RuntimeException ignored) {
                    // Lease expires without an acknowledgement, scheduling a later claim.
                }
                log.warn("Live Activity terminal delivery will retry ({})", e.getClass().getSimpleName());
                return;
            }
        }
    }

    @Scheduled(fixedDelay = "15m", initialDelay = "1m")
    @ExecuteOn(TaskExecutors.VIRTUAL)
    void purgeExpired() {
        outbox.purgeExpired();
    }

    private void requireMembership(UUID room, UUID owner) {
        if (rooms.findByIdAndStatus(room, VoiceRoomStatus.ACTIVE).isEmpty()) {
            throw new HttpStatusException(HttpStatus.NOT_FOUND, "Room unavailable");
        }
        // Confirmed presence, not a recently minted token or discovery entry.
        if (presence.isBanned(room, owner) || !presence.isConfirmed(room, owner)) {
            throw new HttpStatusException(HttpStatus.FORBIDDEN, "Activity registration unavailable");
        }
    }

    private void requireConfigured() {
        if (!configured) throw unavailable();
    }

    private static void relay(Runnable request) {
        try {
            request.run();
        } catch (HttpClientResponseException e) {
            switch (e.getStatus()) {
                case FORBIDDEN, NOT_FOUND, TOO_MANY_REQUESTS, CONFLICT -> {
                    throw new HttpStatusException(e.getStatus(), "Activity registration unavailable");
                }
                default -> throw unavailable();
            }
        } catch (RuntimeException e) {
            throw unavailable();
        }
    }

    private static HttpStatusException unavailable() {
        return new HttpStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Remote activities unavailable");
    }
}
