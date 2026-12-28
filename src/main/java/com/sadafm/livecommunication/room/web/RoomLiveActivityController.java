package com.sadafm.livecommunication.room.web;

import com.sadafm.livecommunication.notification.service.RoomLiveActivities;
import com.sadafm.livecommunication.shared.security.CurrentUser;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Delete;
import io.micronaut.http.annotation.Put;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import io.micronaut.security.annotation.Secured;
import io.micronaut.security.rules.SecurityRule;
import io.micronaut.serde.annotation.Serdeable;
import io.micronaut.validation.Validated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

import java.util.UUID;

@Controller("/api/v1/voice-rooms/{roomId}/live-activities")
@Secured(SecurityRule.IS_AUTHENTICATED)
@ExecuteOn(TaskExecutors.VIRTUAL)
@Validated
@RequiredArgsConstructor
class RoomLiveActivityController {

    private final RoomLiveActivities activities;

    @Serdeable.Deserializable
    record Tokens(@NotBlank @Size(min = 10, max = 4096) @Pattern(regexp = "^[A-Za-z0-9_:.-]+$") String fcmToken,
                  @NotBlank @Pattern(regexp = "^(?:[0-9a-f]{2}){16,256}$") String pushToken) {
        @Override public String toString() { return "RoomLiveActivityTokens[redacted]"; }
    }

    @Put("/{activityId}")
    HttpResponse<Void> register(UUID roomId, @CurrentUser UUID userId,
                                @Pattern(regexp = "^[0-9a-f]{32}$") String activityId, @Body @Valid Tokens tokens) {
        activities.register(roomId, userId, activityId, tokens.fcmToken(), tokens.pushToken());
        return HttpResponse.noContent();
    }

    @Delete("/{activityId}")
    HttpResponse<Void> revoke(UUID roomId, @CurrentUser UUID userId,
                              @Pattern(regexp = "^[0-9a-f]{32}$") String activityId) {
        activities.revoke(roomId, userId, activityId);
        return HttpResponse.noContent();
    }
}
