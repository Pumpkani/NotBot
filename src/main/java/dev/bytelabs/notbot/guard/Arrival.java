package dev.bytelabs.notbot.guard;

import dev.bytelabs.notbot.data.PlayerRecord;

public record Arrival(PlayerRecord record, String host, long at, boolean firstJoin, boolean burst, boolean pinged,
                      int similarNames, int recentJoins) {
}
