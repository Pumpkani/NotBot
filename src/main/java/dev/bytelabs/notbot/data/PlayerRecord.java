package dev.bytelabs.notbot.data;

import java.util.UUID;

public record PlayerRecord(UUID id, String name, long firstSeen, long lastSeen, int joins, long playtime,
                           String address, boolean trusted, boolean verified) {

    public static PlayerRecord fresh(UUID id, String name, String address) {
        long now = System.currentTimeMillis();
        return new PlayerRecord(id, name, now, now, 0, 0, address, false, false);
    }

    public PlayerRecord joined(String name, String address) {
        return new PlayerRecord(id, name, firstSeen, System.currentTimeMillis(), joins + 1, playtime, address, trusted, verified);
    }

    public PlayerRecord imported(long firstSeen, long playtime) {
        return new PlayerRecord(id, name, firstSeen, lastSeen, joins, playtime, address, trusted, verified);
    }

    public PlayerRecord left(long seconds) {
        return new PlayerRecord(id, name, firstSeen, System.currentTimeMillis(), joins, playtime + seconds, address, trusted, verified);
    }

    public PlayerRecord withTrusted(boolean trusted) {
        return new PlayerRecord(id, name, firstSeen, lastSeen, joins, playtime, address, trusted, verified);
    }

    public PlayerRecord withVerified(boolean verified) {
        return new PlayerRecord(id, name, firstSeen, lastSeen, joins, playtime, address, trusted, verified);
    }

    public boolean established(int minutes) {
        return trusted || verified || playtime >= minutes * 60L;
    }
}
