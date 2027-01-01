package dev.bytelabs.notbot.ui.screen;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.data.BotMark;
import dev.bytelabs.notbot.data.Incident;
import dev.bytelabs.notbot.data.PlayerRecord;
import dev.bytelabs.notbot.guard.ClassCCheck;
import dev.bytelabs.notbot.join.Session;
import dev.bytelabs.notbot.text.Icon;
import dev.bytelabs.notbot.text.Text;
import dev.bytelabs.notbot.ui.Button;
import dev.bytelabs.notbot.ui.Screen;
import dev.bytelabs.notbot.util.Durations;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class ListScreens {

    private static final int PAGE = 10;

    private final NotBot plugin;

    ListScreens(NotBot plugin) {
        this.plugin = plugin;
    }

    public void recent(CommandSender viewer, int page) {
        plugin.then(plugin.store().recent(), players -> players(viewer, "RECENT JOINS", "Newest first", players, page, this::recent,
            plugin.screens().dashboard()::open));
    }

    public void accounts(CommandSender viewer, PlayerRecord target, int page) {
        plugin.then(plugin.store().related(target.id()), players -> players(viewer, "LINKED ACCOUNTS",
            "Accounts that share an address with " + target.name(), players, page, (player, next) -> accounts(player, target, next),
            player -> plugin.screens().overview().open(player, target.id())));
    }

    public void address(CommandSender viewer, String address, int page) {
        plugin.then(plugin.store().onAddress(address), players -> players(viewer, "ACCOUNTS ON ADDRESS", plugin.shownAddress(address),
            players, page, (player, next) -> address(player, address, next), plugin.screens().dashboard()::open));
    }

    public void suspects(CommandSender viewer, int page) {
        List<Session> sessions = plugin.joins().sessions().stream()
            .sorted(Comparator.comparingInt((Session session) -> session.risk().score()).reversed().thenComparing(Session::name)).toList();
        Screen screen = Screen.titled("RISKY PLAYERS").columns(1).section(Icon.RISK, "Online now",
            List.of(Text.of("<accent>{count}<gray> players, riskiest first", "count", sessions.size())));
        for (Session session : slice(sessions, page)) {
            Component label = Text.of("<accent>{name}<gray> · <" + session.risk().level().colour() + ">{score}%",
                "name", session.name(), "score", session.risk().score());
            List<Component> reasons = new ArrayList<>();
            session.risk().signals().forEach(signal -> reasons.add(Text.of("<dim>• <gray>{text}", "text", signal.text())));
            screen.button(Button.player(session.name(), label, reasons.isEmpty() ? Text.of("<good>Nothing suspicious") : Text.lines(reasons),
                player -> plugin.screens().overview().open(player, session.id())));
        }
        finish(viewer, screen, sessions.size(), page, this::suspects, plugin.screens().dashboard()::open);
    }

    public void log(CommandSender viewer, int page) {
        plugin.then(plugin.store().incidents(), incidents -> {
            List<Component> lines = new ArrayList<>();
            for (Incident incident : slice(incidents, page)) {
                lines.add(Text.of("{icon}<accent>{subject}<gray> · {kind} · <dim>{time}", "icon", Text.icon(incident.kind().icon()),
                    "subject", incident.subject(), "kind", incident.kind().label(), "time", Durations.ago(incident.at())));
                lines.add(Text.of("<dim>{detail}", "detail", incident.detail()));
            }
            if (lines.isEmpty()) {
                lines.add(Text.of("Nothing has happened yet."));
            }
            finish(viewer, Screen.titled("ACTIVITY LOG").section(Icon.LOG, "Latest activity", lines), incidents.size(), page, this::log,
                plugin.screens().dashboard()::open);
        });
    }

    public void bots(CommandSender viewer, int page) {
        List<BotMark> marks = plugin.bots().local().stream().sorted(Comparator.comparingLong(BotMark::at).reversed()).toList();
        Screen screen = Screen.titled("BOT ACCOUNTS").columns(1).section(Icon.BOT, "Marked accounts", List.of(
            Text.of("<high>Class B<gray> · <accent>{count}<gray> marked on this server", "count", marks.size()),
            Text.of("<high>Class B<gray> · <accent>{count}<gray> on the shared list", "count", plugin.bots().sharedCount()),
            Text.of("<main>Class C<gray> · <accent>{count}<gray> banned on every NotBot server", "count", ClassCCheck.count())));
        for (BotMark mark : slice(marks, page)) {
            screen.button(Button.player(mark.name(), Text.of("<accent>{name}<gray> · <dim>{time}", "name", mark.name(), "time", Durations.ago(mark.at())),
                Text.of("{reason}", "reason", mark.reason()), player -> plugin.screens().overview().open(player, mark.id())));
        }
        finish(viewer, screen, marks.size(), page, this::bots, plugin.screens().dashboard()::open);
    }

    private void players(CommandSender viewer, String title, String heading, List<PlayerRecord> players, int page,
                         BiConsumer<Player, Integer> turn, Consumer<Player> back) {
        Screen screen = Screen.titled(title).columns(1).section(Icon.ACCOUNTS, heading, List.of(players.isEmpty()
            ? Text.of("No accounts found.") : Text.of("<accent>{count}<gray> accounts", "count", players.size())));
        for (PlayerRecord record : slice(players, page)) {
            boolean online = plugin.joins().session(record.id()) != null;
            Component label = Text.of("<accent>{name}<gray> · " + (online ? "<good>online" : "<dim>{time}"), "name", record.name(),
                "time", Durations.ago(record.lastSeen()));
            Component tooltip = Text.lines(List.of(Text.of("<icon:address>{address}", "address", plugin.shownAddress(record.address())),
                Text.of("<icon:star>{joins} joins · {time} played", "joins", record.joins(), "time", Durations.format(record.playtime()))));
            screen.button(Button.player(record.name(), label, tooltip, player -> plugin.screens().overview().open(player, record.id())));
        }
        finish(viewer, screen, players.size(), page, turn, back);
    }

    private void finish(CommandSender viewer, Screen screen, int total, int page, BiConsumer<Player, Integer> turn, Consumer<Player> back) {
        if (page > 0) {
            screen.button(Button.run(Icon.BACK, "Previous page", "Page " + page, player -> turn.accept(player, page - 1)));
        }
        if ((page + 1) * PAGE < total) {
            screen.button(Button.run(Icon.VIEW, "Next page", "Page " + (page + 2), player -> turn.accept(player, page + 1)));
        }
        plugin.ui().show(viewer, screen.exit(Button.back(back)));
    }

    private static <T> List<T> slice(List<T> entries, int page) {
        int from = Math.min(page * PAGE, entries.size());
        return entries.subList(from, Math.min(from + PAGE, entries.size()));
    }
}
