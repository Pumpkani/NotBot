package dev.bytelabs.notbot.guard;

import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.Settings;
import dev.bytelabs.notbot.data.CheckFailure;
import dev.bytelabs.notbot.data.Incident;
import dev.bytelabs.notbot.data.PlayerRecord;
import dev.bytelabs.notbot.lookup.NetworkInfo;
import dev.bytelabs.notbot.util.Addresses;
import dev.bytelabs.notbot.util.Durations;
import dev.bytelabs.notbot.util.Names;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class Gate implements Listener {

    private static final long ARRIVAL_TIMEOUT = 15_000;
    private static final long NAME_MEMORY = 5 * 60_000;
    private static final int NAME_LIMIT = 200;

    private final NotBot plugin;
    private final boolean proxied;
    private final Map<UUID, Arrival> arrivals = new ConcurrentHashMap<>();
    private final Deque<Seen> recentNames = new ArrayDeque<>();
    private final Object admission = new Object();

    public Gate(NotBot plugin) {
        this.plugin = plugin;
        this.proxied = Addresses.behindProxy();
    }

    public boolean proxied() {
        return proxied;
    }

    public Arrival take(UUID id) {
        return arrivals.remove(id);
    }

    public void refresh(PlayerRecord record) {
        arrivals.computeIfPresent(record.id(), (id, arrival) -> new Arrival(record, arrival.host(), arrival.at(), arrival.firstJoin(),
            arrival.burst(), arrival.pinged(), arrival.similarNames(), arrival.recentJoins()));
    }

    public void clean() {
        long now = System.currentTimeMillis();
        arrivals.values().removeIf(arrival -> now - arrival.at() > ARRIVAL_TIMEOUT);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPing(PaperServerListPingEvent event) {
        if (!proxied && event.getAddress() != null) {
            plugin.flood().ping(Addresses.group(Addresses.text(event.getAddress())), System.currentTimeMillis());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }
        try {
            Refusal refusal = check(event);
            if (refusal != null) {
                refuse(event, refusal);
            }
        } catch (RuntimeException e) {
            boolean known = Bukkit.getOfflinePlayer(event.getUniqueId()).hasPlayedBefore();
            plugin.getLogger().log(Level.SEVERE, "Could not check " + event.getName() + (known ? ", letting them in" : ", turning them away"), e);
            if (!known) {
                refuse(event, new Refusal("busy", "Could not be checked"));
            }
        }
    }

    private Refusal check(AsyncPlayerPreLoginEvent event) {
        Settings settings = plugin.settings();
        FloodGuard flood = plugin.flood();
        UUID id = event.getUniqueId();
        String name = event.getName();
        String address = Addresses.text(event.getAddress());
        String group = Addresses.group(address);
        boolean local = Addresses.isLocal(address);
        long now = System.currentTimeMillis();

        Optional<PlayerRecord> stored = plugin.store().player(id).orTimeout(5, TimeUnit.SECONDS).join();
        OfflinePlayer offline = Bukkit.getOfflinePlayer(id);
        boolean playedBefore = stored.isPresent() || offline.hasPlayedBefore();
        boolean established = stored.map(record -> record.established(settings.establishedMinutes())).orElse(playedBefore) || offline.isOp();
        PlayerRecord record = stored.orElseGet(() -> PlayerRecord.fresh(id, name, address)).joined(name, address);

        boolean pinged = proxied || local || flood.pinged(group, now);
        int similar = 0;
        int joins = 0;
        if (!established) {
            synchronized (recentNames) {
                recentNames.removeIf(seen -> now - seen.at() > NAME_MEMORY);
                joins = 1 + (int) recentNames.stream().filter(seen -> seen.name().equalsIgnoreCase(name)).count();
                similar = Names.similar(name, recentNames.stream().map(Seen::name).distinct().toList());
                recentNames.addLast(new Seen(name, now));
                if (recentNames.size() > NAME_LIMIT) {
                    recentNames.removeFirst();
                }
            }
            if (settings.flood() && flood.arrive(now, settings.floodPlayers(), settings.floodSeconds() * 1000L, settings.floodCooldown() * 1000L)) {
                Bukkit.getScheduler().runTask(plugin, () -> plugin.watch().attackStarted());
            }
            if (flood.locked(now)) {
                return new Refusal("lockdown", "Server is locked");
            }
            if (!local && settings.attemptsPerAddress() > 0
                && flood.throttle(group, now, settings.attemptsPerAddress(), settings.attemptsSeconds() * 1000L)) {
                return new Refusal("throttled", "Joined too often", "seconds", settings.attemptsSeconds());
            }
            if (settings.blockNames() && settings.suspiciousName(name)) {
                return new Refusal("name", "Name matches a bot pattern");
            }
            if (flood.attack(now) && settings.floodRequirePing()) {
                if (proxied || local) {
                    if (flood.arrivalsOverLimit(settings.floodPlayers())) {
                        return new Refusal("busy", "Too many joins");
                    }
                } else if (!flood.returnedAfterPing(group, now)) {
                    return new Refusal("verify", "Didn't ping the server and rejoin");
                }
            }
        }
        boolean trusted = record.trusted() || offline.isOp();
        long wait = trusted ? 0 : retryAfter(id, local || established ? "" : group, now, settings.checkRetry());
        if (wait > 0) {
            return new Refusal("retry", "Failed the human check recently", "time", Durations.format(wait / 1000 + 1));
        }
        if (!trusted && settings.blockVpn() && settings.lookup() && !local) {
            CompletableFuture<Optional<NetworkInfo>> lookup = plugin.lookup().find(address);
            if (lookup.completeOnTimeout(Optional.empty(), 5, TimeUnit.SECONDS).join().filter(NetworkInfo::proxy).isPresent()) {
                return new Refusal("vpn", "Uses a VPN or proxy");
            }
        }
        boolean burst = !established && flood.attack(now);
        Arrival arrival = new Arrival(record, event.getHostname(), now, !playedBefore, burst, pinged, similar, joins);
        synchronized (admission) {
            int limit = settings.accountsPerAddress();
            if (!trusted && !local && limit > 0 && accounts(group, id, now) >= limit) {
                return new Refusal("accounts", "Too many accounts on one address", "limit", limit);
            }
            arrivals.put(id, arrival);
        }
        return null;
    }

    private long retryAfter(UUID id, String group, long now, int minutes) {
        List<CheckFailure> failures = plugin.store().checkFailures(id, group, now - HumanCheck.DAY).orTimeout(5, TimeUnit.SECONDS).join();
        if (failures.isEmpty()) {
            return 0;
        }
        long pause = TimeUnit.MINUTES.toMillis(Math.min(60L, (long) minutes * failures.size()));
        return failures.getFirst().at() + pause - now;
    }

    private long accounts(String group, UUID except, long now) {
        List<UUID> online = plugin.joins().onAddress(group);
        long waiting = arrivals.values().stream().filter(arrival -> now - arrival.at() < ARRIVAL_TIMEOUT
            && !arrival.record().id().equals(except) && !online.contains(arrival.record().id())
            && Addresses.group(arrival.record().address()).equals(group)).count();
        return waiting + online.stream().filter(id -> !id.equals(except)).count();
    }

    private void refuse(AsyncPlayerPreLoginEvent event, Refusal refusal) {
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, plugin.messages().get("kick." + refusal.key(), refusal.arguments()));
        long now = System.currentTimeMillis();
        plugin.flood().blocked(now);
        if (!plugin.flood().attack(now)) {
            plugin.store().log(Incident.Kind.BLOCKED, event.getName(), refusal.reason());
        }
    }

    private record Seen(String name, long at) {
    }

    private record Refusal(String key, String reason, Object... arguments) {
    }
}
