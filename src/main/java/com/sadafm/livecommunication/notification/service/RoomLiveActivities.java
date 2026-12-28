package com.sadafm.livecommunication.notification.service;

import java.util.UUID;

public interface RoomLiveActivities {
    void register(UUID roomId, UUID userId, String activityId, String fcmToken, String pushToken);
    void revoke(UUID roomId, UUID userId, String activityId);
    /** Called in the same DB transaction as terminal room closure. */
    void endRoom(UUID roomId);
    /** Called after committed presence ban, independent of LiveKit cleanup. */
    void endMember(UUID roomId, UUID userId);
}
