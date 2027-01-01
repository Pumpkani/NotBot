package dev.bytelabs.notbot.data;

import dev.bytelabs.notbot.text.Icon;

public record Incident(long at, Kind kind, String subject, String detail) {

    public enum Kind {
        BLOCKED("Blocked", Icon.BLOCKED),
        KICK("Kicked", Icon.KICK),
        BAN("Banned", Icon.BAN),
        IP_BAN("IP banned", Icon.IP_BAN),
        WARN("Warned", Icon.WARN),
        MUTE("Muted", Icon.MUTE),
        UNMUTE("Unmuted", Icon.CONFIRM),
        MARKED("Marked as a bot", Icon.BOT),
        UNBAN("Unbanned", Icon.CONFIRM),
        CHECK_PASSED("Passed check", Icon.CHECK),
        CHECK_FAILED("Failed check", Icon.WARNING),
        TRUST("Trust changed", Icon.SHIELD),
        LOCKDOWN("Lockdown", Icon.LOCK),
        ATTACK("Attack", Icon.ATTACK);

        private final String label;
        private final Icon icon;

        Kind(String label, Icon icon) {
            this.label = label;
            this.icon = icon;
        }

        public String label() {
            return label;
        }

        public Icon icon() {
            return icon;
        }
    }
}
