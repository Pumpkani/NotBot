package dev.bytelabs.notbot.guard;

import com.destroystokyo.paper.profile.PlayerProfile;
import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.data.Incident;
import dev.bytelabs.notbot.util.Addresses;
import io.papermc.paper.ban.BanListType;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class ClassCCheck implements Listener, Runnable {

    private static final Set<UUID> ACCOUNTS = Set.of(
        UUID.fromString("1fad584b-f5c8-44ef-8942-dc20bc0ab645"),
        UUID.fromString("3314ce1b-11ed-4d87-b402-7da41f16c093"),
        UUID.fromString("0f1e40f1-ae3a-4be3-b752-af563abb709d"));
    private static final Set<UUID> OFFLINE_MODE = Set.of(
        UUID.fromString("7ca0011a-c11e-32fc-bdde-28cb2b833f58"),
        UUID.fromString("2389ab2e-7596-3006-9a3f-9438c6f6b138"),
        UUID.fromString("dfcc2e7e-4640-30a8-aaf1-222a43a14ece"));
    private static final String REASON = "On the NotBot blacklist";
    private static final long NOTICE_EVERY = 5 * 60_000L;

    private final NotBot plugin;
    private final Map<UUID, Long> noticed = new ConcurrentHashMap<>();

    public ClassCCheck(NotBot plugin) {
        this.plugin = plugin;
    }

    public static boolean matches(UUID id) {
        return ACCOUNTS.contains(id) || OFFLINE_MODE.contains(id);
    }

    public static Set<UUID> accounts() {
        return Stream.concat(ACCOUNTS.stream(), OFFLINE_MODE.stream()).collect(Collectors.toUnmodifiableSet());
    }

    public static int count() {
        return ACCOUNTS.size();
    }

    @Override
    public void run() {
        BanList<PlayerProfile> bans = Bukkit.getBanList(BanListType.PROFILE);
        for (UUID id : ACCOUNTS) {
            PlayerProfile profile = Bukkit.createProfile(id);
            if (!bans.isBanned(profile)) {
                bans.addBan(profile, REASON, (Instant) null, "NotBot");
            }
        }
        for (Player player : List.copyOf(Bukkit.getOnlinePlayers())) {
            if (matches(player.getUniqueId())) {
                player.kick(plugin.messages().get("kick.blacklisted"));
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onLogin(AsyncPlayerPreLoginEvent event) {
        refuse(event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onLoginEnd(AsyncPlayerPreLoginEvent event) {
        if (!refuse(event)) {
            return;
        }
        UUID id = event.getUniqueId();
        String address = Addresses.text(event.getAddress());
        if (!Addresses.isLocal(address)) {
            plugin.store().saveAddress(id, address);
        }
        long now = System.currentTimeMillis();
        Long last = noticed.get(id);
        if (last == null || now - last > NOTICE_EVERY) {
            noticed.put(id, now);
            plugin.store().log(Incident.Kind.BLOCKED, event.getName(), REASON);
            Bukkit.getScheduler().runTask(plugin, () -> plugin.staff().forEach(staff -> plugin.messages().send(staff,
                "<icon:blocked><accent>{name}<gray> tried to join. They're on the NotBot blacklist.", "name", event.getName())));
        }
    }

    private boolean refuse(AsyncPlayerPreLoginEvent event) {
        if (!matches(event.getUniqueId())) {
            return false;
        }
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, plugin.messages().get("kick.blacklisted"));
        return true;
    }
}
