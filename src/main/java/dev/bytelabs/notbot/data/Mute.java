package dev.bytelabs.notbot.data;

import java.util.UUID;

public record Mute(UUID id, long until, String reason) {

    public static final long FOREVER = Long.MAX_VALUE;

    public boolean active(long now) {
        return now < until;
    }
}
