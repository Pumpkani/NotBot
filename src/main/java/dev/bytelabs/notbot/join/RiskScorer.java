package dev.bytelabs.notbot.join;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class RiskScorer {

    private static final long HOUR = 3600;

    private final Map<String, Integer> weights;
    private final List<Signal> signals = new ArrayList<>();

    private RiskScorer(Map<String, Integer> weights) {
        this.weights = weights;
    }

    public static Risk score(Facts facts, Map<String, Integer> weights) {
        if (facts.trusted()) {
            return new Risk(0, List.of(new Signal("Trusted by staff", 0)));
        }
        return new RiskScorer(weights).run(facts);
    }

    private Risk run(Facts facts) {
        if (facts.knownBot()) {
            add("known-bot", "Marked as a bot account before");
        }
        if (facts.blacklistedAddress()) {
            add("blacklisted-address", "Shares an address with a blacklisted account");
        }
        if (facts.network() != null && facts.network().proxy()) {
            add("vpn", "Uses a VPN or proxy");
        } else if (facts.network() != null && facts.network().hosting()) {
            add("hosting", "Connects from a hosting provider");
        }
        if (facts.sharing() > 0) {
            add("shared-address", facts.sharing() + " more online from this address");
        }
        if (facts.related() >= 3) {
            add("many-accounts", facts.related() + " known accounts share an address");
        }
        if (facts.firstJoin()) {
            add("new-player", "First time on the server");
        }
        if (!facts.pinged()) {
            add("no-ping", "Joined without pinging the server first");
        }
        if (facts.directAddress()) {
            add("direct-address", "Joined with a raw IP address");
        }
        if (!facts.brand()) {
            add("no-brand", "Client didn't say what it is");
        }
        if (facts.burst()) {
            add("join-burst", "Joined during a wave of new players");
        }
        if (facts.badName()) {
            add("name-pattern", "Name matches a bot pattern");
        }
        if (facts.similarNames() >= 3) {
            add("similar-names", facts.similarNames() + " similar names joined recently");
        }
        if (!facts.skin()) {
            add("no-skin", "No custom skin");
        }
        if (facts.idle()) {
            add("idle", "Hasn't moved or looked around");
        }
        if (facts.viewDistance() <= 2) {
            add("low-view-distance", "View distance of " + facts.viewDistance());
        }
        if (facts.recentJoins() >= 4) {
            add("rejoining", "Joined " + facts.recentJoins() + " times in 5 minutes");
        }
        if (facts.verified()) {
            signals.add(new Signal("Passed a human check", -25));
        }
        if (facts.playtime() >= 10 * HOUR) {
            signals.add(new Signal("Played for more than 10 hours", -40));
        } else if (facts.playtime() >= HOUR) {
            signals.add(new Signal("Played for more than an hour", -20));
        }
        int total = signals.stream().mapToInt(Signal::points).sum();
        return new Risk(Math.clamp(total, 0, 100), List.copyOf(signals));
    }

    private void add(String key, String text) {
        int points = weights.getOrDefault(key, 0);
        if (points > 0) {
            signals.add(new Signal(text, points));
        }
    }
}
