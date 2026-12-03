package dev.ndh.survival.modules.tpa;

import dev.ndh.survival.modules.tpa.model.TpaRequest;
import dev.ndh.survival.modules.tpa.model.TpaType;
import dev.ndh.survival.modules.tpa.service.TpaRequestManager;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pruebas del almacén de solicitudes TPA sin depender de Bukkit. */
class TpaRequestManagerTest {

    private static final UUID ALICE = UUID.randomUUID();
    private static final UUID BOB = UUID.randomUUID();
    private static final UUID CAROL = UUID.randomUUID();

    @Test
    void findsLatestIncomingAndFiltersByRequester() {
        TpaRequestManager manager = new TpaRequestManager();
        TpaRequest first = request(ALICE, "Alice", BOB, "Bob", 1_000L);
        TpaRequest second = request(CAROL, "Carol", BOB, "Bob", 2_000L);
        manager.add(first);
        manager.add(second);

        assertEquals(2, manager.incomingCount(BOB));
        assertEquals(second, manager.findIncoming(BOB, null).orElseThrow());
        assertEquals(first, manager.findIncoming(BOB, ALICE).orElseThrow());
        assertTrue(manager.findIncoming(BOB, UUID.randomUUID()).isEmpty());
        assertTrue(manager.hasPending(CAROL, BOB));
        assertFalse(manager.hasPending(CAROL, ALICE));
    }

    @Test
    void removesExpiredRequests() {
        TpaRequestManager manager = new TpaRequestManager();
        TpaRequest old = request(ALICE, "Alice", BOB, "Bob", 1_000L);
        TpaRequest recent = request(CAROL, "Carol", BOB, "Bob", 2_000L);
        manager.add(old);
        manager.add(recent);

        List<TpaRequest> expired = manager.removeExpired(500L, 2_100L);

        assertEquals(List.of(old), expired);
        assertEquals(List.of(recent), manager.incoming(BOB));
    }

    @Test
    void removesOutgoingInBothDirections() {
        TpaRequestManager manager = new TpaRequestManager();
        TpaRequest toBob = request(ALICE, "Alice", BOB, "Bob", 1_000L);
        TpaRequest fromBob = request(BOB, "Bob", ALICE, "Alice", 2_000L);
        manager.add(toBob);
        manager.add(fromBob);

        List<TpaRequest> removed = manager.removeOutgoing(ALICE);

        assertEquals(List.of(toBob), removed);
        assertEquals(List.of(fromBob), manager.incoming(ALICE));
        assertTrue(manager.outgoing(ALICE).isEmpty());
    }

    @Test
    void removesIncomingAndConcreteRequests() {
        TpaRequestManager manager = new TpaRequestManager();
        TpaRequest request = request(ALICE, "Alice", BOB, "Bob", 1_000L);
        manager.add(request);

        assertTrue(manager.remove(request));
        assertFalse(manager.remove(request));
        assertEquals(0, manager.incomingCount(BOB));
    }

    private TpaRequest request(UUID requesterId, String requesterName, UUID targetId, String targetName, long createdAt) {
        return new TpaRequest(requesterId, requesterName, targetId, targetName, TpaType.TO_TARGET, createdAt);
    }
}
