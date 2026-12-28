# iOS remote Live Activity dismissal
Public authenticated API:
- PUT /api/v1/voice-rooms/{roomId}/live-activities/{activityId} with JSON { "fcmToken": "...", "pushToken": "..." }.
- DELETE same URI, no body; works after local disconnect, kick and room closure; authenticated owner only.
- Activity ID is a unique 32-character lowercase hex session identifier. ActivityKit push token is 16–256 bytes represented by even lower-case hex (32–512 characters). FCM token is 10–4096 characters from letters, numbers, underscore, colon, dot and hyphen.
- 204 on success, 400 on invalid input, 403 on forbidden membership/owner, 404 on inactive room, 429 on bounded churn, 503 if the optional remote-service path is unavailable. The app must continue local Live Activity behavior if remote registration cannot be performed.
- PUT requires LiveKit-confirmed presence, not a recently minted join token. A client may briefly encounter 403 before the media webhook arrives.
- No remote start or live microphone update. Closed rooms and explicit moderator kicks trigger terminal dismissal; transient loss of network/presence does not.

Deploy the companion user-service migration and endpoint first. V9 adds a small durable terminal-only outbox. Room close enqueues in the room transaction; moderator kicks enqueue immediately after the Redis ban, so the existing media removal is never blocked by optional notification failure. A crash between the Redis ban and enqueue remains a cross-store best-effort limitation, supported by local cleanup and stale-date fallback. Retries are bounded and persist across service restarts. Tokens are held only by user service and no credentials are in this outbox or logs.

Firebase reference: https://firebase.google.com/docs/cloud-messaging/customize-messages/live-activity
