package dev.bytelabs.notbot.ui.screen;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.data.PlayerRecord;
import dev.bytelabs.notbot.text.Icon;
import dev.bytelabs.notbot.text.Text;
import dev.bytelabs.notbot.ui.Answers;
import dev.bytelabs.notbot.ui.Button;
import dev.bytelabs.notbot.ui.Field;
import dev.bytelabs.notbot.ui.Items;
import dev.bytelabs.notbot.ui.Screen;
import dev.bytelabs.notbot.util.Addresses;
import dev.bytelabs.notbot.util.Durations;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PunishScreen {

    public enum Type {
        WARN("WARN PLAYER", "Warn", Icon.WARN), MUTE("MUTE PLAYER", "Mute", Icon.MUTE),
        KICK("KICK PLAYER", "Kick", Icon.KICK), BAN("BAN PLAYER", "Ban", Icon.BAN), IP_BAN("BAN IP ADDRESS", "IP ban", Icon.IP_BAN);

        private final String title;
        private final String verb;
        private final Icon icon;

        Type(String title, String verb, Icon icon) {
            this.title = title;
            this.verb = verb;
            this.icon = icon;
        }
    }

    private static final Map<String, String> LENGTHS = new LinkedHashMap<>();

    static {
        LENGTHS.put("permanent", "Permanent");
        LENGTHS.put("1h", "1 hour");
        LENGTHS.put("1d", "1 day");
        LENGTHS.put("7d", "7 days");
        LENGTHS.put("30d", "30 days");
    }

    private final NotBot plugin;

    PunishScreen(NotBot plugin) {
        this.plugin = plugin;
    }

    public void open(Player viewer, PlayerRecord target, Type type) {
        if (type == Type.IP_BAN) {
            plugin.then(plugin.store().onAddress(target.address()), accounts -> show(viewer, target, type, accounts));
        } else {
            show(viewer, target, type, List.of());
        }
    }

    private void show(Player viewer, PlayerRecord target, Type type, List<PlayerRecord> accounts) {
        List<Component> caption = new ArrayList<>();
        caption.add(Text.of("<accent>{name}", "name", target.name()));
        caption.add(Text.of("<icon:address>{address}", "address", plugin.shownAddress(target.address())));
        Screen screen = Screen.titled(type.title)
            .portrait(Items.head(Bukkit.createProfile(target.id(), target.name())), caption);
        if (type == Type.IP_BAN) {
            screen.section(Icon.WARNING, "Who this affects", affected(target, accounts));
        }
        screen.field(new Field.Input("reason", Text.of("<icon:chat>Reason"), "", 120));
        if (type != Type.KICK && type != Type.WARN) {
            screen.field(new Field.Choice("length", Text.of("<icon:clock>Length"), LENGTHS, type == Type.MUTE ? "1h" : "permanent"));
        }
        screen.button(Button.submit(type.icon, "<main>" + type.verb + " " + (type == Type.IP_BAN ? "address" : "player"), "This happens right away",
                (staff, answers) -> apply(staff, target, type, answers)))
            .button(Button.back(player -> plugin.screens().overview().open(player, target.id())));
        plugin.ui().show(viewer, screen.exit(Button.close()));
    }

    private List<Component> affected(PlayerRecord target, List<PlayerRecord> accounts) {
        if (Addresses.isLocal(target.address())) {
            return List.of(Text.of("<main>This is a local address and can't be banned."),
                Text.of("Your server may be behind a proxy or tunnel."));
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Text.of("<accent>{count}<gray> known accounts use this address:", "count", accounts.size()));
        accounts.stream().limit(6).forEach(account -> lines.add(Text.face(account.name()).append(Text.of("{name}", "name", account.name()))));
        return lines;
    }

    private void apply(Player staff, PlayerRecord target, Type type, Answers answers) {
        String reason = answers.text("reason");
        Duration length = Durations.parse(answers.text("length"));
        switch (type) {
            case WARN -> plugin.punisher().warn(staff, target, reason);
            case MUTE -> plugin.punisher().mute(staff, target, reason, length);
            case KICK -> plugin.punisher().kick(staff, target, reason);
            case BAN -> plugin.punisher().ban(staff, target, reason, length);
            case IP_BAN -> plugin.punisher().banAddress(staff, target.address(), reason, length);
        }
    }
}
