package dev.bytelabs.notbot.command;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.data.PlayerRecord;
import dev.bytelabs.notbot.guard.Punisher;
import dev.bytelabs.notbot.join.Session;
import dev.bytelabs.notbot.text.Icon;
import dev.bytelabs.notbot.text.Text;
import dev.bytelabs.notbot.ui.Button;
import dev.bytelabs.notbot.ui.Screen;
import dev.bytelabs.notbot.ui.screen.PunishScreen;
import dev.bytelabs.notbot.util.Addresses;
import dev.bytelabs.notbot.util.Durations;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class NotBotCommand implements TabExecutor {

    private static final List<String> LENGTHS = List.of("10m", "1h", "1d", "7d", "30d");

    private final NotBot plugin;
    private final Map<String, Subcommand> commands = new LinkedHashMap<>();

    public NotBotCommand(NotBot plugin) {
        this.plugin = plugin;
        Punisher punisher = plugin.punisher();

        add("check", "<player>", "Open a player's join overview", Icon.VIEW, Hint.PLAYER, (sender, args) ->
            target(sender, args, record -> plugin.screens().overview().open(sender, record.id())));
        add("recent", "", "See who joined lately", Icon.CLOCK, Hint.NONE, (sender, args) -> plugin.screens().lists().recent(sender, 0));
        add("suspects", "", "Online players, riskiest first", Icon.RISK, Hint.NONE, (sender, args) -> plugin.screens().lists().suspects(sender, 0));
        add("alts", "<player>", "Accounts that share an address", Icon.ACCOUNTS, Hint.PLAYER, (sender, args) ->
            target(sender, args, record -> plugin.screens().lists().accounts(sender, record, 0)));
        add("ip", "<address>", "Accounts on an IP address", Icon.ADDRESS, Hint.NONE, this::address);
        add("kick", "<player> [reason]", "Kick a player", Icon.KICK, Hint.PLAYER, (sender, args) -> target(sender, args, record -> {
            if (args.length == 1 && sender instanceof Player player) {
                plugin.screens().punish().open(player, record, PunishScreen.Type.KICK);
            } else {
                punisher.kick(sender, record, join(args, 1));
            }
        }));
        add("ban", "<player> [length] [reason]", "Ban a player", Icon.BAN, Hint.PLAYER_LENGTH, (sender, args) -> target(sender, args, record -> {
            if (args.length == 1 && sender instanceof Player player) {
                plugin.screens().punish().open(player, record, PunishScreen.Type.BAN);
            } else {
                Duration length = length(args);
                punisher.ban(sender, record, join(args, length == null ? 1 : 2), length);
            }
        }));
        add("ipban", "<player|ip> [length] [reason]", "Ban an IP address", Icon.IP_BAN, Hint.PLAYER_LENGTH, this::banAddress);
        add("unban", "<player|ip>", "Lift a ban", Icon.CONFIRM, Hint.NONE, (sender, args) -> {
            if (args.length == 0) {
                usage(sender, "unban");
            } else {
                punisher.unban(sender, args[0]);
            }
        });
        add("trust", "<player>", "Skip every check for a player", Icon.SHIELD, Hint.PLAYER, (sender, args) ->
            target(sender, args, record -> plugin.screens().overview().trust(sender, record, true)));
        add("untrust", "<player>", "Check a player like anyone else", Icon.SHIELD, Hint.PLAYER, (sender, args) ->
            target(sender, args, record -> plugin.screens().overview().trust(sender, record, false)));
        add("verify", "<player>", "Send a human check", Icon.CHECK, Hint.PLAYER, (sender, args) ->
            target(sender, args, record -> plugin.screens().overview().verify(sender, record)));
        add("purge", "[time]", "Remove players who are new", Icon.PURGE, Hint.LENGTH, this::purge);
        add("lockdown", "[on|off|time]", "Only let known players join", Icon.LOCK, Hint.LOCKDOWN, this::lockdown);
        add("log", "", "Blocks, bans, checks and attacks", Icon.LOG, Hint.NONE, (sender, args) -> plugin.screens().lists().log(sender, 0));
        add("alerts", "", "Turn your join overviews on or off", Icon.ALERT, Hint.NONE, (sender, args) -> player(sender, player ->
            plugin.messages().send(player, plugin.toggleAlerts(player) ? "<icon:alert>Your alerts are <good>on<gray>." : "<icon:alert>Your alerts are <main>off<gray>.")));
        add("settings", "", "Change how NotBot works", Icon.SETTINGS, Hint.NONE, (sender, args) ->
            player(sender, player -> plugin.screens().settings().open(player)));
        add("reload", "", "Reload the config files", Icon.REFRESH, Hint.NONE, (sender, args) -> {
            plugin.reload();
            plugin.messages().send(sender, "<icon:confirm>Reloaded.");
        });
        add("about", "", "Who made NotBot", Icon.STAR, Hint.NONE, (sender, args) -> plugin.screens().about().open(sender));
        add("help", "", "Show this list", Icon.HELP, Hint.NONE, (sender, args) -> help(sender));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(NotBot.ADMIN)) {
            plugin.screens().about().open(sender);
            return true;
        }
        if (args.length == 0) {
            plugin.screens().dashboard().open(sender);
            return true;
        }
        Subcommand subcommand = commands.get(args[0].toLowerCase(Locale.ROOT));
        if (subcommand == null) {
            help(sender);
        } else {
            subcommand.action().accept(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(NotBot.ADMIN)) {
            return List.of();
        }
        if (args.length == 1) {
            return matching(commands.keySet().stream().toList(), args[0]);
        }
        Subcommand subcommand = commands.get(args[0].toLowerCase(Locale.ROOT));
        if (subcommand == null) {
            return List.of();
        }
        Hint hint = subcommand.hint();
        if (args.length == 2) {
            return switch (hint) {
                case PLAYER, PLAYER_LENGTH -> matching(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[1]);
                case LENGTH -> matching(LENGTHS, args[1]);
                case LOCKDOWN -> matching(List.of("on", "off", "10m", "1h"), args[1]);
                case NONE -> List.of();
            };
        }
        return args.length == 3 && hint == Hint.PLAYER_LENGTH ? matching(LENGTHS, args[2]) : List.of();
    }

    private void help(CommandSender sender) {
        List<Component> lines = new ArrayList<>();
        commands.forEach((name, command) -> lines.add(Text.of("{icon}<accent>/nb {name}<dim>{usage}<gray> · {description}",
            "icon", Text.icon(command.icon()), "name", name, "usage", command.usage().isEmpty() ? "" : " " + command.usage(), "description", command.description())
            .clickEvent(ClickEvent.suggestCommand("/nb " + name + " "))));
        plugin.ui().show(sender, Screen.titled("COMMANDS").section(Icon.HELP, "Everything NotBot can do", lines)
            .exit(Button.back(plugin.screens().dashboard()::open)));
    }

    private void address(CommandSender sender, String[] args) {
        if (args.length == 0) {
            usage(sender, "ip");
        } else if (Addresses.parse(args[0]) == null) {
            plugin.messages().send(sender, "<icon:warning>That isn't an IP address.");
        } else {
            plugin.screens().lists().address(sender, Addresses.text(Addresses.parse(args[0])), 0);
        }
    }

    private void banAddress(CommandSender sender, String[] args) {
        if (args.length > 0 && Addresses.parse(args[0]) != null) {
            Duration length = length(args);
            plugin.punisher().banAddress(sender, Addresses.text(Addresses.parse(args[0])), join(args, length == null ? 1 : 2), length);
            return;
        }
        target(sender, args, record -> {
            if (args.length == 1 && sender instanceof Player player) {
                plugin.screens().punish().open(player, record, PunishScreen.Type.IP_BAN);
            } else {
                Duration length = length(args);
                plugin.punisher().banAddress(sender, record.address(), join(args, length == null ? 1 : 2), length);
            }
        });
    }

    private void purge(CommandSender sender, String[] args) {
        Duration length = args.length == 0 ? null : Durations.parse(args[0]);
        if (args.length > 0 && length == null || length == null && !(sender instanceof Player)) {
            usage(sender, "purge");
        } else if (sender instanceof Player player) {
            if (length == null) {
                plugin.screens().purge().open(player);
            } else {
                plugin.screens().purge().confirm(player, length);
            }
        } else {
            List<Session> targets = plugin.screens().purge().targets(length);
            plugin.punisher().purge(sender, targets, false);
        }
    }

    private void lockdown(CommandSender sender, String[] args) {
        boolean locked = plugin.flood().locked(System.currentTimeMillis());
        String option = args.length == 0 ? locked ? "off" : "on" : args[0].toLowerCase(Locale.ROOT);
        Duration length = Durations.parse(option);
        if (option.equals("off")) {
            plugin.watch().unlock(sender.getName());
        } else if (option.equals("on") || length != null) {
            plugin.watch().lock(sender.getName(), length);
        } else {
            usage(sender, "lockdown");
            return;
        }
        if (!(sender instanceof Player)) {
            plugin.messages().send(sender, option.equals("off") ? "Unlocked." : "Locked.");
        }
    }

    private void target(CommandSender sender, String[] args, Consumer<PlayerRecord> action) {
        if (args.length == 0) {
            plugin.messages().send(sender, "<icon:warning>Which player?");
            return;
        }
        plugin.then(find(args[0]), found -> found.ifPresentOrElse(action,
            () -> plugin.messages().send(sender, "<icon:warning>No player named <accent>{name}<gray> has joined.", "name", args[0])));
    }

    private CompletableFuture<Optional<PlayerRecord>> find(String query) {
        if (query.length() == 36) {
            try {
                return plugin.store().player(UUID.fromString(query));
            } catch (IllegalArgumentException e) {
                return CompletableFuture.completedFuture(Optional.empty());
            }
        }
        return plugin.store().player(query);
    }

    private void player(CommandSender sender, Consumer<Player> action) {
        if (sender instanceof Player player) {
            action.accept(player);
        } else {
            plugin.messages().send(sender, "Only players can use this.");
        }
    }

    private void usage(CommandSender sender, String name) {
        plugin.messages().send(sender, "<icon:help>Use <accent>/nb {name} {usage}", "name", name, "usage", commands.get(name).usage());
    }

    private void add(String name, String usage, String description, Icon icon, Hint hint, BiConsumer<CommandSender, String[]> action) {
        commands.put(name, new Subcommand(usage, description, icon, hint, action));
    }

    private static Duration length(String[] args) {
        return args.length < 2 ? null : Durations.parse(args[1]);
    }

    private static String join(String[] args, int from) {
        return args.length <= from ? "" : String.join(" ", Arrays.copyOfRange(args, from, args.length));
    }

    private static List<String> matching(List<String> options, String input) {
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(input.toLowerCase(Locale.ROOT))).toList();
    }

    private enum Hint {
        NONE, PLAYER, PLAYER_LENGTH, LENGTH, LOCKDOWN
    }

    private record Subcommand(String usage, String description, Icon icon, Hint hint, BiConsumer<CommandSender, String[]> action) {
    }
}
