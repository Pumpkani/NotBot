package dev.bytelabs.notbot.join;

import dev.bytelabs.notbot.lookup.NetworkInfo;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RiskScorerTest {

    private static final Map<String, Integer> WEIGHTS = Map.of("vpn", 35, "new-player", 5, "no-ping", 10, "no-brand", 15,
        "join-burst", 20, "similar-names", 25, "idle", 15);
    private static final NetworkInfo VPN = new NetworkInfo("", "", "", "", "VPN", true);

    @Test
    void normalNewPlayerIsLowRisk() {
        assertEquals(Risk.Level.LOW, RiskScorer.score(facts(false, 0, null, true, false, 0), WEIGHTS).level());
    }

    @Test
    void obviousBotIsSevere() {
        Risk risk = RiskScorer.score(facts(false, 0, VPN, false, true, 9), WEIGHTS);
        assertEquals(100, risk.score());
        assertEquals(Risk.Level.SEVERE, risk.level());
    }

    @Test
    void trustAndPlaytimeLowerTheScore() {
        assertEquals(0, RiskScorer.score(facts(true, 0, VPN, false, true, 9), WEIGHTS).score());
        assertEquals(0, RiskScorer.score(facts(false, 36_000, VPN, true, false, 0), WEIGHTS).score());
    }

    private static Facts facts(boolean trusted, long playtime, NetworkInfo network, boolean normal, boolean burst, int similar) {
        return new Facts(trusted, false, playtime, playtime == 0, network, 0, 0, normal, false, normal, burst, false, similar,
            true, false, 10, 1, false, false);
    }
}
