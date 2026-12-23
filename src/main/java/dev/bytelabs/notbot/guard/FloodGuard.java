package dev.bytelabs.notbot.guard;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

public final class FloodGuard {

    public static final long FOREVER = Long.MAX_VALUE;
    private static final long PING_MEMORY = 30 * 60_000L;
    private static final long REFUSAL_MEMORY = 10 * 60_000L;
    private static final int TRACKED_ADDRESSES = 50_000;

    private final Deque<Long> arrivals = new ArrayDeque<>();
    private final Deque<Long> blocks = new ArrayDeque<>();
    private final Map<String, Deque<Long>> attempts = new HashMap<>();
    private final Map<String, Long> pings = new HashMap<>();
    private final Map<String, Long> refusals = new HashMap<>();
    private long attackUntil;
    private long lockedUntil;
    private int blockedInAttack;
    private int peak;
    private long blockedTotal;

    public synchronized boolean arrive(long now, int limit, long window, long cooldown) {
        arrivals.addLast(now);
        trim(arrivals, now - window);
        boolean active = now < attackUntil;
        if (active) {
            peak = Math.max(peak, arrivals.size());
        }
        if (arrivals.size() <= limit) {
            return false;
        }
        attackUntil = now + cooldown;
        if (active) {
            return false;
        }
        blockedInAttack = 0;
        peak = arrivals.size();
        return true;
    }

    public synchronized boolean arrivalsOverLimit(int limit) {
        return arrivals.size() > limit;
    }

    public synchronized boolean throttle(String address, long now, int limit, long window) {
        if (attempts.size() >= TRACKED_ADDRESSES && !attempts.containsKey(address)) {
            return false;
        }
        Deque<Long> recent = attempts.computeIfAbsent(address, key -> new ArrayDeque<>());
        trim(recent, now - window);
        if (recent.size() >= limit) {
            return true;
        }
        recent.addLast(now);
        return false;
    }

    public synchronized void ping(String address, long now) {
        if (pings.size() < TRACKED_ADDRESSES || pings.containsKey(address)) {
            pings.put(address, now);
        }
    }

    public synchronized boolean pinged(String address, long now) {
        Long last = pings.get(address);
        return last != null && now - last < PING_MEMORY;
    }

    public synchronized boolean returnedAfterPing(String address, long now) {
        Long refused = refusals.get(address);
        Long pinged = pings.get(address);
        if (refused != null && pinged != null && pinged > refused) {
            return true;
        }
        if (refused == null && refusals.size() < TRACKED_ADDRESSES) {
            refusals.put(address, now);
        }
        return false;
    }

    public synchronized void blocked(long now) {
        blocks.addLast(now);
        trim(blocks, now - 1000);
        blockedTotal++;
        if (now < attackUntil) {
            blockedInAttack++;
        }
    }

    public synchronized boolean attack(long now) {
        return now < attackUntil;
    }

    public synchronized Summary finish(long now) {
        if (attackUntil == 0 || now < attackUntil) {
            return null;
        }
        attackUntil = 0;
        refusals.clear();
        return new Summary(blockedInAttack, peak);
    }

    public synchronized void calm() {
        if (attackUntil != 0) {
            attackUntil = 1;
        }
        arrivals.clear();
    }

    public synchronized void lock(long until) {
        lockedUntil = until;
    }

    public synchronized boolean locked(long now) {
        return now < lockedUntil;
    }

    public synchronized long lockedUntil() {
        return lockedUntil;
    }

    public synchronized boolean lockExpired(long now) {
        if (lockedUntil == 0 || now < lockedUntil) {
            return false;
        }
        lockedUntil = 0;
        return true;
    }

    public synchronized int blockedPerSecond(long now) {
        trim(blocks, now - 1000);
        return blocks.size();
    }

    public synchronized int blockedInAttack() {
        return blockedInAttack;
    }

    public synchronized long blockedTotal() {
        return blockedTotal;
    }

    public synchronized void clean(long now, long attemptWindow) {
        pings.values().removeIf(at -> now - at > PING_MEMORY);
        refusals.values().removeIf(at -> now - at > REFUSAL_MEMORY);
        attempts.values().removeIf(recent -> {
            trim(recent, now - attemptWindow);
            return recent.isEmpty();
        });
    }

    private static void trim(Deque<Long> times, long oldest) {
        while (!times.isEmpty() && times.peekFirst() <= oldest) {
            times.removeFirst();
        }
    }

    public record Summary(int blocked, int peak) {
    }
}
