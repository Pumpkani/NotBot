package dev.bytelabs.notbot.ui.screen;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.join.Session;
import dev.bytelabs.notbot.text.Icon;
import dev.bytelabs.notbot.text.Text;
import dev.bytelabs.notbot.ui.Button;
import dev.bytelabs.notbot.ui.Screen;
import dev.bytelabs.notbot.util.Durations;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public final class PurgeScreen {

    private static final List<Duration> LENGTHS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15), Duration.ofHours(1));

    private final NotBot plugin;

    PurgeScreen(NotBot plugin) {
        this.plugin = plugin;
    }

    public void open(Player viewer) {
        Screen screen = Screen.titled("PURGE NEW PLAYERS").section(Icon.PURGE, "Clean up after a raid", List.of(
            Text.of("Removes online players whose <accent>first join<gray> was recent."),
            Text.of("Staff, trusted and human-checked players stay.")));
        for (Duration length : LENGTHS) {
            screen.button(Button.run(Icon.CLOCK, "Last " + Durations.format(length.toSeconds()) + " · <accent>" + targets(length).size() + " online",
                "You'll be asked to confirm", player -> confirm(player, length)));
        }
        plugin.ui().show(viewer, screen.exit(Button.back(plugin.screens().dashboard()::open)));
    }

    public void confirm(Player viewer, Duration length) {
        List<Session> targets = targets(length);
        List<Component> lines = new ArrayList<>();
        lines.add(Text.of("<accent>{count}<gray> online players first joined in the last <accent>{time}", "count", targets.size(),
            "time", Durations.format(length.toSeconds())));
        targets.stream().limit(8).forEach(session -> lines.add(Text.face(session.name()).append(Text.of("{name}", "name", session.name()))));
        if (targets.size() > 8) {
            lines.add(Text.of("<dim>and {more} more", "more", targets.size() - 8));
        }
        Screen screen = Screen.titled("PURGE NEW PLAYERS").section(Icon.WARNING, "Are you sure?", lines);
        if (!targets.isEmpty()) {
            screen.button(Button.run(Icon.KICK, "<main>Kick all", "They can join again", player -> plugin.punisher().purge(player, targets, false)))
                .button(Button.run(Icon.BAN, "<main>Ban all", "Permanent account bans", player -> plugin.punisher().purge(player, targets, true)));
        }
        plugin.ui().show(viewer, screen.exit(Button.back(this::open)));
    }

    public List<Session> targets(Duration length) {
        long oldest = System.currentTimeMillis() - length.toMillis();
        return plugin.joins().sessions().stream().filter(session -> session.record().firstSeen() >= oldest
            && !session.record().trusted() && !session.record().verified() && !staff(session)).toList();
    }

    private static boolean staff(Session session) {
        Player player = Bukkit.getPlayer(session.id());
        return player == null || player.hasPermission(NotBot.ADMIN) || player.hasPermission(NotBot.BYPASS);
    }
}
