package dev.bytelabs.notbot.guard;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FloodGuardTest {

    private final FloodGuard guard = new FloodGuard();

    @Test
    void startsOnceAndEndsAfterTheCooldown() {
        int started = 0;
        for (int i = 0; i < 20; i++) {
            if (guard.arrive(1000 + i, 5, 10_000, 60_000)) {
                started++;
            }
        }
        guard.blocked(1100);
        assertEquals(1, started);
        assertTrue(guard.attack(1100));
        assertNull(guard.finish(1100));
        FloodGuard.Summary summary = guard.finish(1019 + 60_000);
        assertNotNull(summary);
        assertEquals(1, summary.blocked());
        assertEquals(20, summary.peak());
        assertNull(guard.finish(200_000));
    }

    @Test
    void steadyJoinsAreFine() {
        for (int i = 0; i < 100; i++) {
            assertFalse(guard.arrive(i * 3000L, 5, 10_000, 60_000));
        }
    }

    @Test
    void throttlesOneAddress() {
        for (int i = 0; i < 3; i++) {
            assertFalse(guard.throttle("1.1.1.1", 1000, 3, 5000));
        }
        assertTrue(guard.throttle("1.1.1.1", 1001, 3, 5000));
        assertFalse(guard.throttle("2.2.2.2", 1001, 3, 5000));
        assertFalse(guard.throttle("1.1.1.1", 6001, 3, 5000));
    }

    @Test
    void needsAPingAfterBeingRefused() {
        guard.ping("1.1.1.1", 500);
        assertFalse(guard.returnedAfterPing("1.1.1.1", 1000));
        assertFalse(guard.returnedAfterPing("1.1.1.1", 2000));
        guard.ping("1.1.1.1", 2500);
        assertTrue(guard.returnedAfterPing("1.1.1.1", 3000));
    }

    @Test
    void timedLockdownExpiresOnce() {
        guard.lock(5000);
        assertTrue(guard.locked(4999));
        assertFalse(guard.lockExpired(4999));
        assertTrue(guard.lockExpired(5000));
        assertFalse(guard.lockExpired(6000));
    }
}
