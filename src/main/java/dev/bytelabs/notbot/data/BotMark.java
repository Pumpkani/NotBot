package dev.bytelabs.notbot.data;

import java.util.UUID;

public record BotMark(UUID id, String name, String reason, long at, boolean shared) {
}
