package dev.bytelabs.notbot.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.LiteralCommandNode;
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
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.command.CommandSender;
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

public final class NotBotCommand {

    private final NotBot plugin;
    private final Suggest suggest;
    private final Map<String, Subcommand> commands = new LinkedHashMap<>();

    public NotBotCommand(NotBot plugin) {
        this.plugin = plugin;
        this.suggest = new Suggest(plugin);
        Punisher punisher = plugin.punisher();

        add("check", "<player>", "Open a player's join overview", Icon.VIEW, List.of(player(suggest::players)), (sender, args) ->
            target(sender, "check", args, record -> plugin.screens().overview().open(sender, record.id())));
        add("recent", "", "See who joined lately", Icon.CLOCK, List.of(), (sender, args) -> plugin.screens().lists().recent(sender, 0));
        add("suspects", "", "Online players, riskiest first", Icon.RISK, List.of(), (sender, args) -> plugin.screens().lists().suspects(sender, 0));
        add("alts", "<player>", "Accounts that share an address", Icon.ACCOUNTS, List.of(player(suggest::players)), (sender, args) ->
            target(sender, "alts", args, record -> plugin.screens().lists().accounts(sender, record, 0)));
        add("ip", "<address>", "Accounts on an IP address", Icon.ADDRESS, List.of(text("address", suggest::addresses)), this::address);
        add("bots", "", "Accounts marked as bots", Icon.BOT, List.of(), (sender, args) -> plugin.screens().lists().bots(sender, 0));
        add("warn", "<player> [reason]", "Warn a player", Icon.WARN, List.of(player(suggest::online), text("reason", suggest::reasons)),
            (sender, args) -> target(sender, "warn", args, record -> {
            if (args.length == 1 && sender instanceof Player player) {
                plugin.screens().punish().open(player, record, PunishScreen.Type.WARN);
            } else {
                punisher.warn(sender, record, join(args, 1));
            }
        }));
        add("mute", "<player> [length] [reason]", "Stop a player from chatting", Icon.MUTE, List.of(player(suggest::players),
            word("length", suggest::lengths), text("reason", suggest::reasons)), (sender, args) -> target(sender, "mute", args, record -> {
            if (args.length == 1 && sender instanceof Player player) {
                plugin.screens().punish().open(player, record, PunishScreen.Type.MUTE);
            } else {
                Duration length = length(args);
                punisher.mute(sender, record, join(args, length == null ? 1 : 2), length);
            }
        }));
        add("unmute", "<player>", "Let a player chat again", Icon.CONFIRM, List.of(player(suggest::players)), (sender, args) ->
            target(sender, "unmute", args, record -> punisher.unmute(sender, record)));
        add("kick", "<player> [reason]", "Kick a player", Icon.KICK, List.of(player(suggest::online), text("reason", suggest::reasons)),
            (sender, args) -> target(sender, "kick", args, record -> {
            if (args.length == 1 && sender instanceof Player player) {
                plugin.screens().punish().open(player, record, PunishScreen.Type.KICK);
            } else {
                punisher.kick(sender, record, join(args, 1));
            }
        }));
        add("ban", "<player> [length] [reason]", "Ban a player", Icon.BAN, List.of(player(suggest::players), word("length", suggest::lengths),
            text("reason", suggest::reasons)), (sender, args) -> target(sender, "ban", args, record -> {
            if (args.length == 1 && sender instanceof Player player) {
                plugin.screens().punish().open(player, record, PunishScreen.Type.BAN);
            } else {
                Duration length = length(args);
                punisher.ban(sender, record, join(args, length == null ? 1 : 2), length);
            }
        }));
        add("ipban", "<player|ip> [length] [reason]", "Ban an IP address", Icon.IP_BAN, List.of(token("target", suggest::players), word("length", suggest::lengths),
            text("reason", suggest::reasons)), this::banAddress);
        add("unban", "<player|ip>", "Lift a ban", Icon.CONFIRM, List.of(text("target", suggest::banned)), (sender, args) -> {
            if (args.length == 0) {
                usage(sender, "unban");
            } else {
                punisher.unban(sender, args[0]);
            }
        });
        add("trust", "<player>", "Skip every check for a player", Icon.SHIELD, List.of(player(suggest::players)), (sender, args) ->
            target(sender, "trust", args, record -> plugin.screens().overview().trust(sender, record, true)));
        add("untrust", "<player>", "Check a player like anyone else", Icon.SHIELD, List.of(player(suggest::players)), (sender, args) ->
            target(sender, "untrust", args, record -> plugin.screens().overview().trust(sender, record, false)));
        add("verify", "<player>", "Send a human check", Icon.CHECK, List.of(player(suggest::online)), (sender, args) ->
            target(sender, "verify", args, record -> plugin.screens().overview().verify(sender, record)));
        add("purge", "[time]", "Remove players who are new", Icon.PURGE, List.of(word("time", suggest::lengths)), this::purge);
        add("lockdown", "[on|off|time]", "Only let known players join", Icon.LOCK, List.of(word("mode", suggest::lockdown)), this::lockdown);
        add("log", "", "Blocks, bans, checks and attacks", Icon.LOG, List.of(), (sender, args) -> plugin.screens().lists().log(sender, 0));
        add("alerts", "", "Turn your join overviews on or off", Icon.ALERT, List.of(), (sender, args) -> player(sender, player ->
            plugin.messages().send(player, plugin.toggleAlerts(player) ? "<icon:alert>Your alerts are <good>on<gray>." : "<icon:alert>Your alerts are <main>off<gray>.")));
        add("settings", "", "Change how NotBot works", Icon.SETTINGS, List.of(), (sender, args) ->
            player(sender, player -> plugin.screens().settings().open(player)));
        add("reload", "", "Reload the config files", Icon.REFRESH, List.of(), (sender, args) -> {
            plugin.reload();
            plugin.messages().send(sender, "<icon:confirm>Reloaded.");
        });
        add("about", "", "Who made NotBot", Icon.STAR, List.of(), (sender, args) -> plugin.screens().about().open(sender));
        add("help", "", "Show this list", Icon.HELP, List.of(), (sender, args) -> help(sender));
    }

    public LiteralCommandNode<CommandSourceStack> node() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("notbot").executes(context -> {
            CommandSender sender = context.getSource().getSender();
            if (sender.hasPermission(NotBot.ADMIN)) {
                plugin.screens().dashboard().open(sender);
            } else {
                plugin.messages().send(sender, "<icon:lock>You need <accent>{permission}<gray> to use NotBot.", "permission", NotBot.ADMIN);
                plugin.screens().about().open(sender);
            }
            return Command.SINGLE_SUCCESS;
        });
        commands.forEach((name, subcommand) -> root.then(node(name, subcommand)));
        return root.build();
    }

    private LiteralArgumentBuilder<CommandSourceStack> node(String name, Subcommand subcommand) {
        LiteralArgumentBuilder<CommandSourceStack> literal = Commands.literal(name)
            .requires(source -> source.getSender().hasPermission(NotBot.ADMIN))
            .executes(context -> run(context, subcommand, 0));
        ArgumentBuilder<CommandSourceStack, ?> next = null;
        for (int i = subcommand.arguments().size(); i > 0; i--) {
            int count = i;
            Argument argument = subcommand.arguments().get(i - 1);
            ArgumentBuilder<CommandSourceStack, ?> current = Commands.argument(argument.name(), argument.type())
                .requires(source -> source.getSender().hasPermission(NotBot.ADMIN))
                .suggests(argument.suggestions()).executes(context -> run(context, subcommand, count));
            next = next == null ? current : current.then(next);
        }
        return next == null ? literal : literal.then(next);
    }

    private static int run(CommandContext<CommandSourceStack> context, Subcommand subcommand, int count) {
        String[] args = subcommand.arguments().stream().limit(count)
            .map(argument -> context.getArgument(argument.name(), String.class)).toArray(String[]::new);
        subcommand.action().accept(context.getSource().getSender(), args);
        return Command.SINGLE_SUCCESS;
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
        target(sender, "ipban", args, record -> {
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

    private void target(CommandSender sender, String name, String[] args, Consumer<PlayerRecord> action) {
        if (args.length == 0) {
            usage(sender, name);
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
        Subcommand command = commands.get(name);
        plugin.messages().send(sender, "{text}", "text", Text.of("<icon:help>Usage: <accent>/nb {name} {usage}<newline>  <dim>{description}",
            "name", name, "usage", command.usage(), "description", command.description())
            .clickEvent(ClickEvent.suggestCommand("/nb " + name + " ")).hoverEvent(HoverEvent.showText(Text.of("Click to type it"))));
    }

    private void add(String name, String usage, String description, Icon icon, List<Argument> arguments,
                     BiConsumer<CommandSender, String[]> action) {
        commands.put(name, new Subcommand(usage, description, icon, arguments, action));
    }

    private static Duration length(String[] args) {
        return args.length < 2 ? null : Durations.parse(args[1]);
    }

    private static String join(String[] args, int from) {
        return args.length <= from ? "" : String.join(" ", Arrays.copyOfRange(args, from, args.length));
    }

    private static Argument player(SuggestionProvider<CommandSourceStack> suggestions) {
        return token("player", suggestions);
    }

    private static Argument token(String name, SuggestionProvider<CommandSourceStack> suggestions) {
        return new Argument(name, new TokenArgument(), suggestions);
    }

    private static Argument word(String name, SuggestionProvider<CommandSourceStack> suggestions) {
        return new Argument(name, StringArgumentType.word(), suggestions);
    }

    private static Argument text(String name, SuggestionProvider<CommandSourceStack> suggestions) {
        return new Argument(name, StringArgumentType.greedyString(), suggestions);
    }

    private record Argument(String name, ArgumentType<String> type, SuggestionProvider<CommandSourceStack> suggestions) {
    }

    private record Subcommand(String usage, String description, Icon icon, List<Argument> arguments,
                              BiConsumer<CommandSender, String[]> action) {
    }
}
