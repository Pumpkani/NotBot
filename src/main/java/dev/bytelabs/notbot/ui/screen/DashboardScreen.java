package dev.bytelabs.notbot.ui.screen;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.Settings;
import dev.bytelabs.notbot.guard.FloodGuard;
import dev.bytelabs.notbot.text.Icon;
import dev.bytelabs.notbot.text.Text;
import dev.bytelabs.notbot.ui.Button;
import dev.bytelabs.notbot.ui.Screen;
import dev.bytelabs.notbot.util.Durations;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

public final class DashboardScreen {

    private final NotBot plugin;

    DashboardScreen(NotBot plugin) {
        this.plugin = plugin;
    }

    public void open(CommandSender viewer) {
        plugin.then(plugin.store().countPlayers(), known -> plugin.ui().show(viewer, build(viewer, known)));
    }

    private Screen build(CommandSender viewer, int known) {
        FloodGuard flood = plugin.flood();
        Settings settings = plugin.settings();
        long now = System.currentTimeMillis();
        boolean locked = flood.locked(now);
        long risky = plugin.joins().sessions().stream().filter(session -> session.risk().score() >= 50).count();
        boolean muted = viewer instanceof Player player && plugin.alertsMuted(player);

        return Screen.titled("NOTBOT").columns(2)
            .section(flood.attack(now) ? Icon.ATTACK : Icon.SHIELD, "Status", List.of(
                status(flood, now),
                Text.of("<icon:accounts>Online <accent>{online}<gray> · Known players <accent>{known}",
                    "online", Bukkit.getOnlinePlayers().size(), "known", known),
                Text.of("<icon:risk>Risky players online <accent>{risky}", "risky", risky),
                Text.of("<icon:blocked>Joins blocked since startup <accent>{blocked}", "blocked", flood.blockedTotal())))
            .section(Icon.SETTINGS, "Protection", List.of(
                Text.of("<icon:attack>Flood protection {state}", "state", state(settings.flood())),
                Text.of("<icon:check>Human check <accent>{mode}", "mode", settings.checkMode().label()),
                Text.of("<icon:network>Network lookup {state}<gray> · Block VPNs {vpn}", "state", state(settings.lookup()),
                    "vpn", state(settings.lookup() && settings.blockVpn()))))
            .button(Button.run(Icon.CLOCK, "Recent joins", "The last players who joined", player -> plugin.screens().lists().recent(player, 0)))
            .button(Button.run(Icon.RISK, "Risky players", "Online players, riskiest first", player -> plugin.screens().lists().suspects(player, 0)))
            .button(locked
                ? Button.run(Icon.LOCK, "Unlock server", "Let new players join again", player -> {
                    plugin.watch().unlock(player.getName());
                    open(player);
                })
                : Button.run(Icon.LOCK, "<main>Lock server", "Only known players can join", player -> {
                    plugin.watch().lock(player.getName(), null);
                    open(player);
                }))
            .button(Button.run(Icon.PURGE, "<main>Purge new players", "Remove everyone who joined recently", player -> plugin.screens().purge().open(player)))
            .button(Button.run(Icon.BOT, "Bot accounts", "Accounts marked as bots", player -> plugin.screens().lists().bots(player, 0)))
            .button(Button.run(Icon.LOG, "Activity log", "Blocks, bans, checks and attacks", player -> plugin.screens().lists().log(player, 0)))
            .button(Button.run(Icon.SETTINGS, "Settings", "Change how NotBot protects the server", player -> plugin.screens().settings().open(player)))
            .button(Button.run(Icon.ALERT, muted ? "Turn on my alerts" : "Turn off my alerts", "Join overviews in your chat", player -> {
                plugin.toggleAlerts(player);
                open(player);
            }))
            .button(Button.run(Icon.STAR, "About", "Who made NotBot", player -> plugin.screens().about().open(player)))
            .exit(Button.close());
    }

    private static Component status(FloodGuard flood, long now) {
        if (flood.locked(now)) {
            return flood.lockedUntil() == FloodGuard.FOREVER ? Text.of("<icon:lock><warn>Locked<gray> until you unlock it")
                : Text.of("<icon:lock><warn>Locked<gray> for another <accent>{time}", "time", Durations.format((flood.lockedUntil() - now) / 1000));
        }
        return flood.attack(now) ? Text.of("<icon:attack><main>Under attack<gray> · <accent>{count}<gray> blocked", "count", flood.blockedInAttack())
            : Text.of("<icon:shield><good>All quiet");
    }

    private static Component state(boolean on) {
        return on ? Text.of("<good>on") : Text.of("<dim>off");
    }
}
