package dev.bytelabs.notbot;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;

public record Settings(
    String menus,
    boolean alerts,
    int alertDelay,
    int alertMinimumRisk,
    boolean alertSound,
    boolean maskAddresses,
    boolean lookup,
    String lookupKey,
    boolean blockVpn,
    int lookupCacheDays,
    boolean flood,
    int floodPlayers,
    int floodSeconds,
    int floodCooldown,
    boolean floodRequirePing,
    boolean floodHideJoins,
    int accountsPerAddress,
    int attemptsPerAddress,
    int attemptsSeconds,
    int establishedMinutes,
    CheckMode checkMode,
    int checkRisk,
    int checkSeconds,
    int checkAttempts,
    int checkRounds,
    int checkRetry,
    boolean sharedBots,
    String botListUrl,
    int markRisk,
    int markFailures,
    Set<String> mutedCommands,
    boolean blockNames,
    List<Pattern> namePatterns,
    int autoKick,
    Map<String, Integer> weights,
    int logDays
) {

    public enum CheckMode {
        OFF("Off"), ATTACK("During attacks"), RISKY("Risky players"), NEW("New players"), ALWAYS("Everyone");

        private final String label;

        CheckMode(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public static Settings load(FileConfiguration config, Logger logger) {
        return new Settings(
            config.getString("interface", "auto").toLowerCase(Locale.ROOT),
            config.getBoolean("alerts.enabled"),
            Math.max(1, config.getInt("alerts.delay-ticks")),
            config.getInt("alerts.minimum-risk"),
            config.getBoolean("alerts.sound"),
            config.getBoolean("privacy.mask-addresses"),
            config.getBoolean("lookup.enabled"),
            config.getString("lookup.api-key", ""),
            config.getBoolean("lookup.block-vpn"),
            Math.max(1, config.getInt("lookup.cache-days")),
            config.getBoolean("flood.enabled"),
            Math.max(2, config.getInt("flood.new-players")),
            Math.max(1, config.getInt("flood.seconds")),
            Math.max(10, config.getInt("flood.cooldown-seconds")),
            config.getBoolean("flood.require-ping"),
            config.getBoolean("flood.hide-join-messages"),
            config.getInt("limits.accounts-per-address"),
            config.getInt("limits.attempts-per-address"),
            Math.max(1, config.getInt("limits.attempts-seconds")),
            Math.max(0, config.getInt("limits.established-minutes")),
            mode(config.getString("check.mode", "new"), logger),
            config.getInt("check.risk"),
            Math.max(10, config.getInt("check.seconds")),
            Math.max(1, config.getInt("check.attempts")),
            Math.clamp(config.getInt("check.rounds"), 1, 5),
            Math.max(0, config.getInt("check.retry-minutes")),
            config.getBoolean("bots.shared-list"),
            config.getString("bots.list-url", ""),
            config.getInt("bots.mark-risk"),
            config.getInt("bots.mark-failed-checks"),
            config.getStringList("mute.commands").stream().map(command -> command.toLowerCase(Locale.ROOT)).collect(Collectors.toSet()),
            config.getBoolean("names.block"),
            patterns(config.getStringList("names.patterns"), logger),
            config.getInt("risk.auto-kick"),
            weights(config.getConfigurationSection("risk.weights")),
            Math.max(1, config.getInt("log.keep-days"))
        );
    }

    public boolean suspiciousName(String name) {
        return namePatterns.stream().anyMatch(pattern -> pattern.matcher(name).find());
    }

    private static CheckMode mode(String value, Logger logger) {
        String name = value.equalsIgnoreCase("false") ? "OFF" : value.toUpperCase(Locale.ROOT);
        try {
            return CheckMode.valueOf(name);
        } catch (IllegalArgumentException e) {
            logger.warning("Unknown check mode '" + value + "', using new");
            return CheckMode.NEW;
        }
    }

    private static List<Pattern> patterns(List<String> values, Logger logger) {
        List<Pattern> patterns = new ArrayList<>();
        for (String value : values) {
            try {
                patterns.add(Pattern.compile(value));
            } catch (PatternSyntaxException e) {
                logger.warning("Skipping invalid name pattern: " + value);
            }
        }
        return List.copyOf(patterns);
    }

    private static Map<String, Integer> weights(ConfigurationSection section) {
        Map<String, Integer> weights = new HashMap<>();
        if (section != null) {
            section.getKeys(false).forEach(key -> weights.put(key, section.getInt(key)));
        }
        return Map.copyOf(weights);
    }
}
