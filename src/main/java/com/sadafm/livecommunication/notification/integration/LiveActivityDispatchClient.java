package com.sadafm.livecommunication.notification.integration;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Header;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.client.annotation.Client;
import io.micronaut.serde.annotation.Serdeable;

import java.util.UUID;

@Client(id = "user-service")
@Header(name = "X-Internal-Service-Secret", value = "${notifications.internal-secret:}")
public interface LiveActivityDispatchClient {
    @Post("/api/v1/notifications/internal/room-live-activities/register")
    void register(@Body Register body);
    @Post("/api/v1/notifications/internal/room-live-activities/revoke")
    void revoke(@Body Revoke body);
    @Post("/api/v1/notifications/internal/room-live-activities/end")
    void end(@Body End body);

    @Serdeable.Serializable
    record Register(UUID userId, UUID roomId, String activityId, String fcmToken, String pushToken) {
        @Override public String toString() { return "LiveActivityRegister[redacted]"; }
    }
    @Serdeable.Serializable
    record Revoke(UUID userId, UUID roomId, String activityId) {}
    @Serdeable.Serializable
    record End(UUID roomId, @Nullable UUID userId, @Nullable String activityId) {}
}
