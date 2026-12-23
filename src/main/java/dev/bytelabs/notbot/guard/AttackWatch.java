package dev.bytelabs.notbot.guard;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.data.Incident;
import dev.bytelabs.notbot.text.Text;
import dev.bytelabs.notbot.ui.Ui;
import dev.bytelabs.notbot.util.Durations;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.entity.Player;

import java.time.Duration;

public final class AttackWatch implements Runnable {

    private final NotBot plugin;
    private int ticks;

    public AttackWatch(NotBot plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run() {
        FloodGuard flood = plugin.flood();
        long now = System.currentTimeMillis();
        FloodGuard.Summary summary = flood.finish(now);
        if (summary != null) {
            attackEnded(summary);
        }
        if (flood.lockExpired(now)) {
            announce("<icon:lock>Lockdown is over. Everyone can join again.", 1.4f);
        }
        if (flood.attack(now)) {
            Component bar = Text.of("<icon:attack><main><b>UNDER ATTACK</b> <gray>· <accent>{total}<gray> blocked · <accent>{rate}<gray>/s",
                "total", flood.blockedInAttack(), "rate", flood.blockedPerSecond(now));
            plugin.staff().forEach(player -> player.sendActionBar(bar));
        }
        if (++ticks % 60 == 0) {
            flood.clean(now, plugin.settings().attemptsSeconds() * 1000L);
            plugin.gate().clean();
        }
    }

    public void attackStarted() {
        plugin.getLogger().warning("Join flood detected, new players are being checked");
        announce("<icon:attack><main>A flood of new players is joining.<gray> Protection is on.", 0.6f);
    }

    public void lock(String by, Duration length) {
        plugin.flood().lock(length == null ? FloodGuard.FOREVER : System.currentTimeMillis() + length.toMillis());
        String detail = length == null ? "until turned off" : "for " + Durations.format(length.toSeconds());
        plugin.store().log(Incident.Kind.LOCKDOWN, by, "Locked " + detail);
        announce("<icon:lock><accent>{by}<gray> locked the server {detail}. New players can't join.", 0.8f, "by", by, "detail", detail);
    }

    public void unlock(String by) {
        plugin.flood().lock(0);
        plugin.flood().calm();
        plugin.store().log(Incident.Kind.LOCKDOWN, by, "Unlocked");
        announce("<icon:lock><accent>{by}<gray> unlocked the server.", 1.4f, "by", by);
    }

    private void attackEnded(FloodGuard.Summary summary) {
        String detail = summary.blocked() + " blocked, peak of " + summary.peak() + " joins";
        plugin.store().log(Incident.Kind.ATTACK, "Join flood", detail);
        plugin.getLogger().info("Join flood is over: " + detail);
        announce("<icon:shield>The flood is over. <accent>{blocked}<gray> joins were blocked.", 1.4f, "blocked", summary.blocked());
    }

    private void announce(String template, float pitch, Object... arguments) {
        Component message = plugin.messages().prefixed(Text.of(template, arguments)).append(Component.newline())
            .append(Text.of("  <main>[Open dashboard]").clickEvent(ClickEvent.runCommand("/notbot"))
                .hoverEvent(HoverEvent.showText(Text.of("Open the NotBot dashboard"))));
        for (Player player : plugin.staff()) {
            player.sendMessage(message);
            Ui.sound(player, "block.note_block.bell", 0.8f, pitch);
        }
    }
}
