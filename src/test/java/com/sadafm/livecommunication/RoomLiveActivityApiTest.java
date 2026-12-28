package com.sadafm.livecommunication;

import com.sadafm.livecommunication.notification.integration.LiveActivityDispatchClient;
import com.sadafm.livecommunication.presence.repository.PresenceRepository;
import com.sadafm.livecommunication.support.ApiTestBase;
import io.micronaut.context.annotation.Replaces;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import static org.junit.jupiter.api.Assertions.*;

class RoomLiveActivityApiTest extends ApiTestBase {
    @Singleton
    @Replaces(LiveActivityDispatchClient.class)
    static class RecordingClient implements LiveActivityDispatchClient {
        final CopyOnWriteArrayList<Register> registrations = new CopyOnWriteArrayList<>();
        final CopyOnWriteArrayList<Revoke> revocations = new CopyOnWriteArrayList<>();
        final CopyOnWriteArrayList<End> endings = new CopyOnWriteArrayList<>();
        @Override public void register(Register body) { registrations.add(body); }
        @Override public void revoke(Revoke body) { revocations.add(body); }
        @Override public void end(End body) { endings.add(body); }
    }

    @Inject RecordingClient client;
    @Inject PresenceRepository presence;

    @Override public Map<String, String> getProperties() {
        var props = new HashMap<>(super.getProperties());
        props.put("notifications.internal-secret", "test-secret");
        return props;
    }

    @Test
    void authenticatedConfirmedMemberCanRegisterAndRevokeAfterClose() {
        var room = createRoom("host", "Live activity contract", 8);
        var path = path(room, "/live-activities/" + "a".repeat(32));
        var body = Map.of("fcmToken", "test_device_token", "pushToken", "b".repeat(64));
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(HttpClientResponseException.class,
                () -> http.exchange(HttpRequest.PUT(path, body))).getStatus());
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(HttpClientResponseException.class,
                () -> http.exchange(HttpRequest.PUT(path, body).bearerAuth(token("outsider")))).getStatus());
        presence.connected(uuid(room), id("host"));
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(HttpClientResponseException.class,
                () -> http.exchange(HttpRequest.PUT(path, Map.of("fcmToken", "test_device_token", "pushToken", "invalid"))
                        .bearerAuth(token("host")))).getStatus());
        assertEquals(HttpStatus.NO_CONTENT, http.exchange(HttpRequest.PUT(path, body).bearerAuth(token("host"))).getStatus());
        assertTrue(client.registrations.stream().anyMatch(r -> id("host").equals(r.userId()) && uuid(room).equals(r.roomId())));
        assertEquals(HttpStatus.NO_CONTENT, delete(room, "", "host").getStatus());
        await("terminal room dispatch", 15000, () -> client.endings.stream().anyMatch(e -> uuid(room).equals(e.roomId()) && e.userId() == null));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(HttpClientResponseException.class,
                () -> http.exchange(HttpRequest.PUT(path, body).bearerAuth(token("host")))).getStatus());
        assertEquals(HttpStatus.NO_CONTENT, http.exchange(HttpRequest.DELETE(path).bearerAuth(token("host"))).getStatus());
    }
}
