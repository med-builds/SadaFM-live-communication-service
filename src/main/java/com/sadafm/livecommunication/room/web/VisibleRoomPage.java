package com.sadafm.livecommunication.room.web;

import com.sadafm.livecommunication.room.dto.response.VoiceRoomResponse;
import io.micronaut.data.model.CursoredPage;
import io.micronaut.data.model.Pageable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import static com.sadafm.livecommunication.shared.config.CommunicationConstants.MAX_PAGE_SIZE;

/** Filters a viewer's bans after the shared cache while retaining aligned keyset cursors. */
final class VisibleRoomPage {
    private VisibleRoomPage() {}

    @FunctionalInterface
    interface NextPage {
        CursoredPage<VoiceRoomResponse> load(int size, Instant afterCreatedAt, UUID afterId);
    }

    static CursoredPage<VoiceRoomResponse> fill(CursoredPage<VoiceRoomResponse> first, int size,
                                               Function<List<UUID>, Set<UUID>> bannedIds, NextPage next) {
        Set<UUID> banned = bannedIds.apply(ids(first));
        if (banned.isEmpty()) return first;

        var visible = new ArrayList<VoiceRoomResponse>(size);
        var cursors = new ArrayList<Pageable.Cursor>(size);
        var page = first;
        int scanSize = size;
        for (;;) {
            List<VoiceRoomResponse> content = page.getContent();
            for (int i = 0; i < content.size() && visible.size() < size; i++) {
                if (!banned.contains(content.get(i).id())) {
                    visible.add(content.get(i));
                    cursors.add(page.getCursors().get(i));
                }
            }
            if (visible.size() == size || content.size() < scanSize) break;

            // Scan a larger shared page after a ban, in bounded batches. The
            // next client cursor is the last visible row, not a banned room.
            VoiceRoomResponse last = content.getLast();
            scanSize = MAX_PAGE_SIZE;
            page = next.load(scanSize, last.createdAt(), last.id());
            if (!page.getContent().isEmpty() && page.getContent().getLast().id().equals(last.id())) {
                throw new IllegalStateException("Room cursor did not advance");
            }
            banned = bannedIds.apply(ids(page));
        }
        return CursoredPage.of(List.copyOf(visible), first.getPageable(), List.copyOf(cursors), null);
    }

    private static List<UUID> ids(CursoredPage<VoiceRoomResponse> page) {
        return page.getContent().stream().map(VoiceRoomResponse::id).toList();
    }
}
