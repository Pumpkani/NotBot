package dev.bytelabs.notbot.ui.screen;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.Settings;
import dev.bytelabs.notbot.text.Icon;
import dev.bytelabs.notbot.text.Text;
import dev.bytelabs.notbot.ui.Answers;
import dev.bytelabs.notbot.ui.Button;
import dev.bytelabs.notbot.ui.Field;
import dev.bytelabs.notbot.ui.Screen;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class SettingsScreen {

    private final NotBot plugin;

    SettingsScreen(NotBot plugin) {
        this.plugin = plugin;
    }

    public void open(Player viewer) {
        Settings settings = plugin.settings();
        Map<String, String> modes = new LinkedHashMap<>();
        for (Settings.CheckMode mode : Settings.CheckMode.values()) {
            modes.put(mode.name().toLowerCase(Locale.ROOT), mode.label());
        }
        plugin.ui().show(viewer, Screen.titled("SETTINGS")
            .section(Icon.SETTINGS, "Protection", List.of(
                Text.of("Network lookup sends player addresses to <accent>proxycheck.io"),
                Text.of("to find their location and spot VPNs."),
                Text.of("<dim>More options are in config.yml")))
            .field(new Field.Toggle("alerts", Text.of("<icon:alert>Join overviews for staff"), settings.alerts()))
            .field(new Field.Toggle("flood", Text.of("<icon:attack>Flood protection"), settings.flood()))
            .field(new Field.Toggle("lookup", Text.of("<icon:location>Network lookup"), settings.lookup()))
            .field(new Field.Toggle("vpn", Text.of("<icon:network>Block VPNs <dim>(needs lookup)"), settings.blockVpn()))
            .field(new Field.Toggle("names", Text.of("<icon:accounts>Block bot-like names"), settings.blockNames()))
            .field(new Field.Toggle("mask", Text.of("<icon:address>Hide full IP addresses"), settings.maskAddresses()))
            .field(new Field.Choice("check", Text.of("<icon:check>Human check"), modes, settings.checkMode().name().toLowerCase(Locale.ROOT)))
            .field(new Field.Choice("accounts", Text.of("<icon:accounts>Accounts per address"), options(settings.accountsPerAddress(),
                "No limit", "", 0, 1, 2, 3, 4, 5, 8, 10), String.valueOf(settings.accountsPerAddress())))
            .field(new Field.Choice("kick", Text.of("<icon:kick>Kick at risk"), options(settings.autoKick(),
                "Never", "%", 0, 50, 60, 70, 80, 90), String.valueOf(settings.autoKick())))
            .button(Button.submit(Icon.CONFIRM, "<good>Save", "Apply these settings now", this::save))
            .button(Button.back(plugin.screens().dashboard()::open))
            .exit(Button.close()));
    }

    private void save(Player player, Answers answers) {
        FileConfiguration config = plugin.getConfig();
        config.set("alerts.enabled", answers.flag("alerts"));
        config.set("flood.enabled", answers.flag("flood"));
        config.set("lookup.enabled", answers.flag("lookup"));
        config.set("lookup.block-vpn", answers.flag("vpn"));
        config.set("names.block", answers.flag("names"));
        config.set("privacy.mask-addresses", answers.flag("mask"));
        config.set("check.mode", answers.text("check"));
        config.set("limits.accounts-per-address", Integer.parseInt(answers.text("accounts")));
        config.set("risk.auto-kick", Integer.parseInt(answers.text("kick")));
        plugin.saveSettings();
        plugin.messages().send(player, "<icon:confirm>Settings saved.");
        plugin.screens().dashboard().open(player);
    }

    private static Map<String, String> options(int current, String zero, String suffix, int... values) {
        Map<String, String> options = new LinkedHashMap<>();
        for (int value : values) {
            options.put(String.valueOf(value), value == 0 ? zero : value + suffix);
        }
        options.putIfAbsent(String.valueOf(current), current + suffix);
        return options;
    }
}
