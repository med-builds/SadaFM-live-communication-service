# Room discovery and private invitation recovery (draft rollout)

The existing `GET /api/v1/voice-rooms` contract is unchanged. The shared
cached pages are still reused, but viewer-specific bans are filtered before
constructing the returned CursoredPage. If needed, subsequent shared pages
are scanned in batches of at most 100 until the visible page is filled or the
directory is exhausted. Each returned cursor belongs to the corresponding
visible room; a blocked row can neither produce a constructor mismatch nor
prematurely end the visible page. The paired cursor parameters are required.

The authenticated recipient's join/reconnect snapshot now exposes
`snapshot.engagement.microMicInvite` as either the private unexpired pass
(id, inviterId, expiresAt, optional note) or explicit null. It is read from that
recipient's own Redis key, never from a public invite roster. A stale,
expired, closed-room or already-seated invite is suppressed. Clients should
use the included server clock and only replace an invitation when the field
is present, preserving compatibility with older servers. The existing
`POST /stage/invite/respond` remains authoritative.

## Verification status

Java 25 compilation of the room visibility helper and Engagement DTO passed
with the pinned Micronaut Data model. Four JUnit pagination tests passed using
the actual CursoredPage implementation. Nine invitation cases passed with the
Redis 8.0.2 bundled Lua/cjson runtime and stubbed Redis commands; starting a
real local Redis socket was denied in this workspace. Authenticated HTTP
regressions are included for pagination and recipient-only invitation
recovery. They must pass with PostgreSQL, Redis and the fake LiveKit gateway
before deployment. No production change was made.
