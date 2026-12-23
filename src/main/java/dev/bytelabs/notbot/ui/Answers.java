package dev.bytelabs.notbot.ui;

import java.util.Map;

public record Answers(Map<String, String> values) {

    public static final Answers NONE = new Answers(Map.of());

    public String text(String key) {
        return values.getOrDefault(key, "").strip();
    }

    public boolean flag(String key) {
        return Boolean.parseBoolean(values.get(key));
    }
}
