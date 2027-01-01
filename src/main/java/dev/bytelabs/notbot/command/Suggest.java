package dev.bytelabs.notbot.command;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.data.PlayerRecord;
import dev.bytelabs.notbot.guard.ClassCCheck;
import dev.bytelabs.notbot.join.Session;
import dev.bytelabs.notbot.text.Text;
import dev.bytelabs.notbot.util.Addresses;
import dev.bytelabs.notbot.util.Durations;
import io.papermc.paper.ban.BanListType;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.MessageComponentSerializer;
import net.kyori.adventure.text.Component;
import org.bukkit.BanEntry;
import org.bukkit.BanList;
import org.bukkit.Bukkit;

import java.net.InetAddress;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

final class Suggest {

    private final NotBot plugin;

    Suggest(NotBot plugin) {
        this.plugin = plugin;
    }

    CompletableFuture<Suggestions> online(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        addOnline(builder);
        return builder.buildFuture();
    }

    CompletableFuture<Suggestions> players(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        addOnline(builder);
        return plugin.store().recent().handle((players, error) -> {
            if (error == null) {
                for (PlayerRecord player : players) {
                    if (plugin.joins().session(player.id()) == null) {
                        add(builder, player.name(), Text.of("Offline · seen {time}", "time", Durations.ago(player.lastSeen())));
                    }
                }
            }
            return builder.build();
        });
    }

    CompletableFuture<Suggestions> addresses(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        if (!plugin.settings().maskAddresses()) {
            for (Session session : plugin.joins().sessions()) {
                add(builder, session.address(), Text.of("{name}", "name", session.name()));
            }
        }
        return builder.buildFuture();
    }

    CompletableFuture<Suggestions> banned(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        CompletableFuture<Suggestions> result = new CompletableFuture<>();
        Runnable task = () -> {
            BanList<PlayerProfile> accounts = Bukkit.getBanList(BanListType.PROFILE);
            for (BanEntry<PlayerProfile> entry : accounts.<BanEntry<PlayerProfile>>getEntries()) {
                if (entry.getBanTarget().getName() != null && !ClassCCheck.matches(entry.getBanTarget().getId())) {
                    add(builder, entry.getBanTarget().getName(), reason(entry));
                }
            }
            if (!plugin.settings().maskAddresses()) {
                BanList<InetAddress> addresses = Bukkit.getBanList(BanListType.IP);
                for (BanEntry<InetAddress> entry : addresses.<BanEntry<InetAddress>>getEntries()) {
                    add(builder, Addresses.text(entry.getBanTarget()), reason(entry));
                }
            }
            result.complete(builder.build());
        };
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else {
            Bukkit.getScheduler().runTask(plugin, task);
        }
        return result;
    }

    CompletableFuture<Suggestions> lengths(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        add(builder, "10m", Text.of("10 minutes"));
        add(builder, "1h", Text.of("1 hour"));
        add(builder, "1d", Text.of("1 day"));
        add(builder, "7d", Text.of("7 days"));
        add(builder, "30d", Text.of("30 days"));
        return builder.buildFuture();
    }

    CompletableFuture<Suggestions> lockdown(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        add(builder, "on", Text.of("Until you turn it off"));
        add(builder, "off", Text.of("Let everyone join again"));
        return lengths(context, builder);
    }

    CompletableFuture<Suggestions> reasons(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        add(builder, "Bot account", Text.of("Shown to the player"));
        add(builder, "Ban evasion", Text.of("Shown to the player"));
        add(builder, "Suspicious activity", Text.of("Shown to the player"));
        return builder.buildFuture();
    }

    private void addOnline(SuggestionsBuilder builder) {
        for (Session session : plugin.joins().sessions()) {
            add(builder, session.name(), Text.of("<good>Online<gray> · <" + session.risk().level().colour() + ">{score}% risk",
                "score", session.risk().score()));
        }
    }

    private static Component reason(BanEntry<?> entry) {
        return Text.of("{reason}", "reason", entry.getReason() == null ? "No reason given" : entry.getReason());
    }

    private static void add(SuggestionsBuilder builder, String value, Component tooltip) {
        if (value.toLowerCase(Locale.ROOT).startsWith(builder.getRemainingLowerCase())) {
            builder.suggest(value, MessageComponentSerializer.message().serialize(tooltip));
        }
    }
}
