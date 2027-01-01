package dev.bytelabs.notbot.ui.screen;

import com.destroystokyo.paper.ClientOption;
import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.data.AccountClass;
import dev.bytelabs.notbot.data.Incident;
import dev.bytelabs.notbot.data.PlayerRecord;
import dev.bytelabs.notbot.guard.BotList;
import dev.bytelabs.notbot.guard.ClassCCheck;
import dev.bytelabs.notbot.join.Risk;
import dev.bytelabs.notbot.join.Session;
import dev.bytelabs.notbot.lookup.NetworkInfo;
import dev.bytelabs.notbot.text.Icon;
import dev.bytelabs.notbot.text.Text;
import dev.bytelabs.notbot.ui.Button;
import dev.bytelabs.notbot.ui.Items;
import dev.bytelabs.notbot.ui.Screen;
import dev.bytelabs.notbot.util.Addresses;
import dev.bytelabs.notbot.util.Durations;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

public final class OverviewScreen {

    private static final int BAR = 20;

    private final NotBot plugin;

    OverviewScreen(NotBot plugin) {
        this.plugin = plugin;
    }

    public void open(CommandSender viewer, UUID id) {
        plugin.then(plugin.store().player(id), found -> found.ifPresentOrElse(record -> load(viewer, record),
            () -> plugin.messages().send(viewer, "<icon:warning>That player hasn't joined yet.")));
    }

    private void load(CommandSender viewer, PlayerRecord record) {
        plugin.then(plugin.store().related(record.id()).thenCombine(plugin.lookup().find(record.address()), Details::new)
            .thenCombine(plugin.store().countWarnings(record.id()), (details, warnings) ->
                build(viewer, record, details.related(), details.network().orElse(null), warnings)), screen -> plugin.ui().show(viewer, screen));
    }

    private Screen build(CommandSender viewer, PlayerRecord stored, List<PlayerRecord> related, NetworkInfo network, int warnings) {
        Session session = plugin.joins().session(stored.id());
        Player player = Bukkit.getPlayer(stored.id());
        PlayerRecord record = session == null ? stored : session.record();
        String address = record.address();

        List<Component> caption = new ArrayList<>();
        caption.add(Text.of("<accent>{name}", "name", record.name()));
        AccountClass type = plugin.bots().classify(record);
        caption.add(Text.of("<" + type.colour() + ">Class {letter}<gray> · {label}", "letter", type.letter(), "label", type.label()));
        if (session != null) {
            Risk risk = session.risk();
            caption.add(bar(risk));
            caption.add(Text.of("<" + risk.level().colour() + ">{score}%<gray> risk of being a bot", "score", risk.score()));
        } else {
            caption.add(Text.of("Offline · seen {time}", "time", Durations.ago(record.lastSeen())));
        }

        Screen screen = Screen.titled("JOIN OVERVIEW").columns(3)
            .portrait(Items.head(player == null ? Bukkit.createProfile(record.id(), record.name()) : player.getPlayerProfile()), caption)
            .section(Icon.ADDRESS, "Connection", connection(player, session, address, network));
        if (player != null && session != null) {
            screen.section(Icon.BRAND, "Client", client(player));
            screen.section(Icon.RISK, "Signals", signals(session.risk()));
        }
        screen.section(Icon.CLOCK, "History", history(record, session, related, warnings));
        buttons(screen, viewer, record, player != null);
        return screen.exit(Button.run(Icon.BACK, "Dashboard", "Open the dashboard", plugin.screens().dashboard()::open));
    }

    private List<Component> connection(Player player, Session session, String address, NetworkInfo network) {
        List<Component> lines = new ArrayList<>();
        Component first = Text.of("<icon:address>Address <accent>{address}", "address", plugin.shownAddress(address))
            .clickEvent(ClickEvent.copyToClipboard(address)).hoverEvent(HoverEvent.showText(Text.of("Click to copy")));
        if (player != null) {
            int ping = player.getPing();
            String colour = ping < 100 ? "good" : ping < 250 ? "warn" : "high";
            first = first.append(Text.of(" · <icon:ping>Ping <" + colour + ">{ping}ms", "ping", ping));
        }
        lines.add(first);
        if (network != null) {
            lines.add(Text.of("<icon:location>Location <accent>{place}", "place", network.location()));
            lines.add(Text.of("<icon:network>Provider <accent>{provider}<gray> · " + (network.proxy() ? "<main>" : "<accent>") + "{kind}",
                "provider", network.provider().isEmpty() ? "Unknown" : network.provider(), "kind", network.kind()));
        } else if (Addresses.isLocal(address)) {
            lines.add(Text.of("<icon:network><dim>Local network, nothing to look up"));
        } else if (!plugin.settings().lookup()) {
            lines.add(Text.of("<icon:network><dim>Turn on network lookup in settings for location and VPN"));
        } else {
            lines.add(Text.of("<icon:network><dim>No network details found"));
        }
        if (session != null) {
            lines.add(Text.of("<icon:host>Joined through <accent>{host}", "host", session.host() == null ? "unknown" : session.host()));
        }
        return lines;
    }

    private static List<Component> client(Player player) {
        String brand = player.getClientBrandName();
        boolean skin = player.getPlayerProfile().getTextures().getSkin() != null;
        boolean cape = player.getPlayerProfile().getTextures().getCape() != null;
        return List.of(
            Text.of("<icon:brand>Client <accent>{brand}<gray> · protocol <accent>{protocol}", "brand", brand == null ? "didn't say" : brand,
                "protocol", player.getProtocolVersion()),
            Text.of("<icon:language>Language <accent>{language}<gray> · View distance <accent>{distance}", "language",
                player.locale().getDisplayName(Locale.ENGLISH), "distance", player.getClientViewDistance()),
            Text.of("<icon:skin>Custom skin {skin}<gray> · Cape {cape}<gray> · Main hand <accent>{hand}", "skin", yes(skin), "cape", yes(cape),
                "hand", player.getClientOption(ClientOption.MAIN_HAND).name().toLowerCase(Locale.ROOT)));
    }

    private static List<Component> signals(Risk risk) {
        if (risk.signals().isEmpty()) {
            return List.of(Text.of("<icon:shield><good>Nothing suspicious"));
        }
        return risk.signals().stream().map(signal -> {
            if (signal.points() == 0) {
                return Text.of("<icon:shield><good>{text}", "text", signal.text());
            }
            return signal.points() > 0 ? Text.of("<icon:warning>{text} <main>+{points}", "text", signal.text(), "points", signal.points())
                : Text.of("<icon:shield>{text} <good>{points}", "text", signal.text(), "points", signal.points());
        }).toList();
    }

    private List<Component> history(PlayerRecord record, Session session, List<PlayerRecord> related, int warnings) {
        List<Component> lines = new ArrayList<>();
        long playtime = record.playtime() + (session == null ? 0 : session.seconds());
        lines.add(Text.of("<icon:star>First seen <accent>{time}<gray> · Joins <accent>{joins}", "time", Durations.ago(record.firstSeen()),
            "joins", record.joins()));
        lines.add(Text.of("<icon:clock>Playtime <accent>{total}" + (session == null ? "" : "<gray> · This visit <accent>{visit}"),
            "total", Durations.format(playtime), "visit", session == null ? "" : Durations.format(session.seconds())));
        if (session != null) {
            lines.add(Text.of("<icon:movement>Moved {moved}<gray> · Looked around {looked}<gray> · Messages <accent>{messages}",
                "moved", yes(session.moved()), "looked", yes(session.looked()), "messages", session.messages()));
        }
        lines.add(Text.of("<icon:check>Human check {state}<gray> · Trusted {trusted}", "state",
            session != null && plugin.check().waiting(record.id()) ? Text.of("<warn>waiting") : record.verified() ? Text.of("<good>passed")
                : Text.of("<dim>not taken"), "trusted", yes(record.trusted())));
        lines.add(Text.of("<icon:warn>Warnings <accent>{warnings}<gray> · Muted {muted}", "warnings", warnings,
            "muted", yes(plugin.mutes().find(record.id()) != null)));
        plugin.bots().find(record.id()).ifPresent(mark -> lines.add(Text.of("<icon:bot><high>Marked as a bot<gray> · {reason} · {source}",
            "reason", mark.reason(), "source", mark.shared() ? "shared list" : "this server")));
        String names = String.join(", ", related.stream().limit(4).map(PlayerRecord::name).toList());
        lines.add(related.isEmpty() ? Text.of("<icon:accounts><dim>No other accounts on this address")
            : Text.of("<icon:accounts>Other accounts <warn>{names}{more}", "names", names, "more", related.size() > 4 ? " +" + (related.size() - 4) : ""));
        return lines;
    }

    private void buttons(Screen screen, CommandSender viewer, PlayerRecord record, boolean online) {
        PunishScreen punish = plugin.screens().punish();
        if (online) {
            add(screen, Button.run(Icon.WARN, "<warn>Warn", "Show them a warning", player -> punish.open(player, record, PunishScreen.Type.WARN)));
        }
        add(screen, plugin.mutes().find(record.id()) == null
            ? Button.run(Icon.MUTE, "<warn>Mute", "Stop them from chatting", player -> punish.open(player, record, PunishScreen.Type.MUTE))
            : Button.run(Icon.MUTE, "<good>Unmute", "Let them chat again", player -> {
                plugin.punisher().unmute(player, record);
                open(player, record.id());
            }));
        if (online) {
            add(screen, Button.run(Icon.KICK, "<main>Kick", "Remove them from the server", player -> punish.open(player, record, PunishScreen.Type.KICK)));
        }
        add(screen, Button.run(Icon.BAN, "<main>Ban", "Ban this account", player -> punish.open(player, record, PunishScreen.Type.BAN)));
        add(screen, Button.run(Icon.IP_BAN, "<main>IP ban", "Ban everyone on this address", player -> punish.open(player, record, PunishScreen.Type.IP_BAN)));
        add(screen, record.trusted()
            ? Button.run(Icon.SHIELD, "Untrust", "Check this player like anyone else", player -> trust(player, record, false))
            : Button.run(Icon.SHIELD, "<good>Trust", "Skip every check for this player", player -> trust(player, record, true)));
        if (online) {
            add(screen, Button.run(Icon.CHECK, "Human check", "Freeze them until they pick the right item", player -> verify(player, record)));
            if (viewer instanceof Player self && !self.getUniqueId().equals(record.id())) {
                add(screen, Button.run(Icon.TELEPORT, "Teleport", "Go to this player", player -> teleport(player, record)));
            }
        }
        add(screen, Button.run(Icon.ACCOUNTS, "Accounts", "Accounts that share an address", player -> plugin.screens().lists().accounts(player, record, 0)));
        add(screen, Button.copy(Icon.ADDRESS, "Copy IP", "Copy the address", record.address()));
        add(screen, Button.copy(Icon.PAPER, "Copy UUID", record.id().toString(), record.id().toString()));
        add(screen, Button.link(Icon.SKIN, "NameMC", "Look up name and skin history", "https://namemc.com/profile/" + record.id()));
        plugin.bots().find(record.id()).filter(BotList::reportable).ifPresent(mark -> add(screen,
            Button.link(Icon.BOT, "<high>Report bot", "Suggest this account for the shared bot list", plugin.bots().report(mark))));
        add(screen, Button.run(Icon.REFRESH, "Refresh", "Load the latest details", player -> open(player, record.id())));
    }

    private static void add(Screen screen, Button button) {
        screen.button(button.sized(Button.SMALL));
    }

    public void trust(CommandSender staff, PlayerRecord target, boolean trusted) {
        if (ClassCCheck.matches(target.id())) {
            plugin.messages().send(staff, "<icon:lock><accent>{name}<gray> is Class C and can't be trusted.", "name", target.name());
            return;
        }
        if (trusted) {
            plugin.bots().clear(target.id());
        }
        Session session = plugin.joins().session(target.id());
        PlayerRecord updated = (session == null ? target : session.record()).withTrusted(trusted);
        plugin.store().save(updated);
        plugin.store().log(Incident.Kind.TRUST, target.name(), (trusted ? "Trusted by " : "Untrusted by ") + staff.getName());
        Player player = Bukkit.getPlayer(target.id());
        if (session != null && player != null) {
            session.record(updated);
            if (trusted && plugin.check().waiting(target.id())) {
                plugin.check().pass(player, session);
            }
            plugin.joins().rescore(player, session);
        }
        plugin.messages().send(staff, trusted ? "<icon:shield><accent>{name}<gray> is now trusted." : "<icon:shield><accent>{name}<gray> is no longer trusted.",
            "name", target.name());
        if (staff instanceof Player) {
            open(staff, target.id());
        }
    }

    public void verify(CommandSender staff, PlayerRecord target) {
        Player player = Bukkit.getPlayer(target.id());
        Session session = plugin.joins().session(target.id());
        if (player == null || session == null) {
            plugin.messages().send(staff, "<icon:warning><accent>{name}<gray> isn't online.", "name", target.name());
            return;
        }
        plugin.check().start(player, session);
        plugin.messages().send(staff, "<icon:check>Sent <accent>{name}<gray> a human check.", "name", target.name());
    }

    private void teleport(Player staff, PlayerRecord target) {
        Player player = Bukkit.getPlayer(target.id());
        if (player != null) {
            staff.teleportAsync(player.getLocation());
        }
    }

    static Component bar(Risk risk) {
        int filled = Math.round(risk.score() * BAR / 100f);
        return Text.of("<" + risk.level().colour() + ">{on}<dim>{off}", "on", "|".repeat(filled), "off", "|".repeat(BAR - filled));
    }

    private record Details(List<PlayerRecord> related, Optional<NetworkInfo> network) {
    }

    private static Component yes(boolean value) {
        return value ? Text.of("<good>yes") : Text.of("<dim>no");
    }
}
