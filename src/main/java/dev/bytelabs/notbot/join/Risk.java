package dev.bytelabs.notbot.join;

import java.util.List;

public record Risk(int score, List<Signal> signals) {

    public static final Risk UNKNOWN = new Risk(0, List.of());

    public Level level() {
        return score >= 75 ? Level.SEVERE : score >= 50 ? Level.HIGH : score >= 25 ? Level.WATCH : Level.LOW;
    }

    public enum Level {
        LOW("good"), WATCH("warn"), HIGH("high"), SEVERE("main");

        private final String colour;

        Level(String colour) {
            this.colour = colour;
        }

        public String colour() {
            return colour;
        }
    }
}
