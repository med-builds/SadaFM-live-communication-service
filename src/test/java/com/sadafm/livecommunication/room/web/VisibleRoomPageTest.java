package com.sadafm.livecommunication.room.web;

import com.sadafm.livecommunication.room.domain.VoiceRoomStatus;
import com.sadafm.livecommunication.room.dto.response.VoiceRoomResponse;
import io.micronaut.data.model.CursoredPage;
import io.micronaut.data.model.CursoredPageable;
import io.micronaut.data.model.Pageable;
import io.micronaut.data.model.Sort;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class VisibleRoomPageTest {
    private static final Sort NEWEST = Sort.of(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private static VoiceRoomResponse room(int value) {
        return new VoiceRoomResponse(new UUID(0, value), "Room " + value, "", new UUID(1, value),
                "fr", "en", 8, VoiceRoomStatus.ACTIVE, Instant.ofEpochMilli(value), List.of(), 0, 0);
    }

    private static CursoredPage<VoiceRoomResponse> page(List<VoiceRoomResponse> rows, int size) {
        return CursoredPage.of(rows, CursoredPageable.from(size, NEWEST),
                rows.stream().map(row -> Pageable.Cursor.of(row.createdAt(), row.id())).toList(), null);
    }

    @Test
    void noBansUsesTheOriginalSharedPageWithoutAdditionalReads() {
        var initial = page(List.of(room(3), room(2)), 2);
        assertSame(initial, VisibleRoomPage.fill(initial, 2, ids -> Set.of(),
                (size, time, id) -> { throw new AssertionError("Unexpected page read"); }));
    }

    @Test
    void skipsFullyBannedPagesAndKeepsOnlyVisibleCursors() {
        var first = page(List.of(room(6), room(5)), 2);
        var bans = Set.of(room(6).id(), room(5).id(), room(3).id());
        var scans = new AtomicInteger();
        var result = VisibleRoomPage.fill(first, 2,
                ids -> Set.copyOf(ids.stream().filter(bans::contains).toList()),
                (size, time, id) -> {
                    scans.incrementAndGet();
                    assertEquals(room(5).createdAt(), time);
                    assertEquals(room(5).id(), id);
                    return page(List.of(room(4), room(3), room(2), room(1)), size);
                });
        assertEquals(List.of(room(4), room(2)), result.getContent());
        assertEquals(List.of(Pageable.Cursor.of(room(4).createdAt(), room(4).id()),
                             Pageable.Cursor.of(room(2).createdAt(), room(2).id())), result.getCursors());
        assertEquals(1, scans.get());
        assertTrue(result.hasNext());
    }

    @Test
    void exhaustedBannedRowsNeverAdvertiseAnInvisibleCursor() {
        var first = page(List.of(room(2), room(1)), 2);
        var result = VisibleRoomPage.fill(first, 2, Set::copyOf,
                (size, time, id) -> page(List.of(), size));
        assertTrue(result.getContent().isEmpty());
        assertTrue(result.getCursors().isEmpty());
        assertFalse(result.hasNext());
    }

    @Test
    void scansAcrossMultipleBatchesWithoutRepeatingOrSkippingVisibleRows() {
        var first = page(List.of(room(150), room(149)), 2);
        AtomicInteger scans = new AtomicInteger();
        var result = VisibleRoomPage.fill(first, 2,
                ids -> Set.copyOf(ids.stream().filter(id -> id.getLeastSignificantBits() > 2).toList()),
                (size, time, id) -> {
                    scans.incrementAndGet();
                    int last = (int) id.getLeastSignificantBits();
                    var rows = IntStream.range(1, Math.min(size, last - 1) + 1)
                            .mapToObj(i -> room(last - i)).toList();
                    return page(rows, size);
                });
        assertEquals(List.of(room(2), room(1)), result.getContent());
        assertEquals(2, scans.get());
    }
}
