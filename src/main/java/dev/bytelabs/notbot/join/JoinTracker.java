package dev.bytelabs.notbot.join;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.Settings;
import dev.bytelabs.notbot.data.Incident;
import dev.bytelabs.notbot.data.PlayerRecord;
import dev.bytelabs.notbot.guard.Arrival;
import dev.bytelabs.notbot.guard.ClassCCheck;
import dev.bytelabs.notbot.util.Addresses;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.net.InetSocketAddress;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public final class JoinTracker implements Listener, Runnable {

    private static final int IDLE_SECONDS = 60;

    private final NotBot plugin;
    private final JoinAlert alert;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    public JoinTracker(NotBot plugin) {
        this.plugin = plugin;
        this.alert = new JoinAlert(plugin);
    }

    public Session session(UUID id) {
        return sessions.get(id);
    }

    public Collection<Session> sessions() {
        return sessions.values();
    }

    public List<UUID> onAddress(String group) {
        return sessions.values().stream().filter(session -> Addresses.group(session.address()).equals(group)).map(Session::id).toList();
    }

    public void resume(Player player) {
        InetSocketAddress socket = player.getAddress();
        String address = socket == null || socket.getAddress() == null ? "unknown" : Addresses.text(socket.getAddress());
        Optional<PlayerRecord> stored = plugin.store().player(player.getUniqueId()).join();
        PlayerRecord record = stored.orElseGet(() -> PlayerRecord.fresh(player.getUniqueId(), player.getName(), address))
            .joined(player.getName(), address);
        InetSocketAddress host = player.getVirtualHost();
        begin(player, new Arrival(record, host == null ? null : host.getHostString(), System.currentTimeMillis(), stored.isEmpty()
            && !player.hasPlayedBefore(), false, true, 0, 1));
        sessions.get(player.getUniqueId()).markAnalysed();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Arrival arrival = plugin.gate().take(player.getUniqueId());
        if (arrival == null) {
            resume(player);
        } else {
            begin(player, arrival);
        }
        Session session = sessions.get(player.getUniqueId());
        plugin.check().consider(player, session);
        if (session.burst() && plugin.settings().floodHideJoins()) {
            event.joinMessage(null);
        }
        CompletableFuture<Void> lookup = plugin.lookup().find(session.address()).thenAccept(found -> found.ifPresent(session::network));
        CompletableFuture<Void> related = plugin.store().related(session.id()).thenAccept(players -> session.related(players.size()));
        CompletableFuture<Void> blacklist = plugin.store().sharesAddress(session.id(), ClassCCheck.accounts())
            .thenAccept(session::nearBlacklist);
        Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.then(CompletableFuture.allOf(lookup, related, blacklist),
            done -> analyse(player, session)), plugin.settings().alertDelay());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent event) {
        Session session = sessions.remove(event.getPlayer().getUniqueId());
        if (session == null) {
            return;
        }
        boolean unchecked = plugin.check().waiting(session.id());
        plugin.check().left(session);
        if (unchecked || session.burst() && !session.record().verified() && plugin.settings().floodHideJoins()) {
            event.quitMessage(null);
        }
        end(session, unchecked);
    }

    public void endAll() {
        sessions.values().forEach(session -> end(session, plugin.check().waiting(session.id())));
        sessions.clear();
    }

    private void begin(Player player, Arrival arrival) {
        PlayerRecord record = arrival.record();
        if (record.joins() == 1 && player.hasPlayedBefore()) {
            record = record.imported(player.getFirstPlayed(), player.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20L);
        }
        sessions.put(player.getUniqueId(), new Session(record, host(arrival.host()), arrival.firstJoin(), arrival.burst(),
            arrival.pinged(), arrival.similarNames(), arrival.recentJoins()));
        plugin.store().save(record);
        if (!Addresses.isLocal(record.address())) {
            plugin.store().saveAddress(record.id(), record.address());
        }
    }

    private void end(Session session, boolean unchecked) {
        PlayerRecord record = session.record().left(unchecked ? 0 : session.seconds());
        plugin.gate().refresh(record);
        plugin.store().save(record);
    }

    private void analyse(Player player, Session session) {
        if (!player.isOnline() || sessions.get(player.getUniqueId()) != session) {
            return;
        }
        session.markAnalysed();
        rescore(player, session);
        if (enforce(player, session)) {
            return;
        }
        if (!session.burst()) {
            alert.send(player, session);
        }
        judge(player, session);
    }

    @Override
    public void run() {
        for (Session session : sessions.values()) {
            Player player = Bukkit.getPlayer(session.id());
            if (player != null && session.analysed()) {
                rescore(player, session);
                if (!enforce(player, session)) {
                    judge(player, session);
                }
            }
        }
    }

    private void judge(Player player, Session session) {
        int limit = plugin.settings().markRisk();
        if (limit > 0 && session.risk().score() >= limit && !plugin.check().waiting(session.id()) && !session.record().trusted()
            && !session.record().verified() && !player.hasPermission(NotBot.BYPASS) && !player.hasPermission(NotBot.ADMIN)) {
            mark(session, "Risk score of " + session.risk().score());
        }
    }

    public void mark(Session session, String reason) {
        if (plugin.bots().find(session.id()).isEmpty()) {
            alert.marked(plugin.bots().mark(session.id(), session.name(), reason));
        }
    }

    public void rescore(Player player, Session session) {
        Settings settings = plugin.settings();
        String group = Addresses.group(session.address());
        int sharing = Addresses.isLocal(session.address()) ? 0 : (int) onAddress(group).stream().filter(id -> !id.equals(session.id())).count();
        boolean idle = session.seconds() >= IDLE_SECONDS && !session.moved() && !session.looked()
            && session.messages() == 0 && session.commands() == 0;
        Facts facts = new Facts(session.record().trusted(), session.record().verified(), session.record().playtime() + session.seconds(),
            session.firstJoin(), session.network(), sharing, session.related(), session.pinged(), Addresses.isRawHost(session.host()),
            player.getClientBrandName() != null, session.burst(), settings.suspiciousName(session.name()), session.similarNames(),
            !Bukkit.getOnlineMode() || player.getPlayerProfile().getTextures().getSkin() != null, idle, player.getClientViewDistance(),
            session.recentJoins(), plugin.bots().find(session.id()).isPresent(), session.nearBlacklist());
        session.risk(RiskScorer.score(facts, settings.weights()));
    }

    private boolean enforce(Player player, Session session) {
        int limit = plugin.settings().autoKick();
        if (limit > 0 && session.risk().score() >= limit && !player.hasPermission(NotBot.BYPASS) && !player.hasPermission(NotBot.ADMIN)) {
            plugin.flood().blocked(System.currentTimeMillis());
            plugin.store().log(Incident.Kind.KICK, player.getName(), "Risk score of " + session.risk().score());
            player.kick(plugin.messages().get("kick.risk"));
            return true;
        }
        plugin.check().consider(player, session);
        return false;
    }

    private static String host(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        String host = raw.split("\0", 2)[0];
        int port = host.lastIndexOf(':');
        if (port > 0 && (host.indexOf(':') == port || host.charAt(port - 1) == ']')) {
            host = host.substring(0, port);
        }
        return host.replaceAll("^\\[|]$|\\.$", "");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Session session = sessions.get(event.getPlayer().getUniqueId());
        if (session == null || session.moved() && session.looked()) {
            return;
        }
        if (event.getFrom().getX() != event.getTo().getX() || event.getFrom().getZ() != event.getTo().getZ()) {
            session.markMoved();
        }
        if (event.getFrom().getYaw() != event.getTo().getYaw() || event.getFrom().getPitch() != event.getTo().getPitch()) {
            session.markLooked();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Session session = sessions.get(event.getPlayer().getUniqueId());
        if (session != null) {
            session.countMessage();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Session session = sessions.get(event.getPlayer().getUniqueId());
        if (session != null) {
            session.countCommand();
        }
    }
}
