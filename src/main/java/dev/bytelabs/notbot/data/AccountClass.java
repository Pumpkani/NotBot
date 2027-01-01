package dev.bytelabs.notbot.data;

public enum AccountClass {
    NORMAL("A", "Normal player", "good"),
    BOT("B", "Marked as a bot", "high"),
    BLACKLISTED("C", "Blacklisted", "main");

    private final String letter;
    private final String label;
    private final String colour;

    AccountClass(String letter, String label, String colour) {
        this.letter = letter;
        this.label = label;
        this.colour = colour;
    }

    public String letter() {
        return letter;
    }

    public String label() {
        return label;
    }

    public String colour() {
        return colour;
    }
}
