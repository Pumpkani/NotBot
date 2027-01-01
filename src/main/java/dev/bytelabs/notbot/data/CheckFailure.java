package dev.bytelabs.notbot.data;

import java.util.UUID;

public record CheckFailure(UUID player, long at) {
}
