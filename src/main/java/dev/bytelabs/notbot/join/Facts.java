package dev.bytelabs.notbot.join;

import dev.bytelabs.notbot.lookup.NetworkInfo;

public record Facts(boolean trusted, boolean verified, long playtime, boolean firstJoin, NetworkInfo network, int sharing,
                    int related, boolean pinged, boolean directAddress, boolean brand, boolean burst, boolean badName,
                    int similarNames, boolean skin, boolean idle, int viewDistance, int recentJoins,
                    boolean knownBot, boolean blacklistedAddress) {
}
