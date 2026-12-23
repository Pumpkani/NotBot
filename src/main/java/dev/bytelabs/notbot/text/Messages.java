package dev.bytelabs.notbot.text;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

public final class Messages {

    private final Plugin plugin;
    private YamlConfiguration file;

    public Messages(Plugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        File target = new File(plugin.getDataFolder(), "messages.yml");
        if (!target.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        file = YamlConfiguration.loadConfiguration(target);
        file.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(
            Objects.requireNonNull(plugin.getResource("messages.yml")), StandardCharsets.UTF_8)));
    }

    public Component get(String key, Object... arguments) {
        return Text.of(file.getString(key, key), arguments);
    }

    public Component prefixed(Component body) {
        return Component.textOfChildren(get("prefix"), body);
    }

    public void send(Audience audience, String template, Object... arguments) {
        audience.sendMessage(prefixed(Text.of(template, arguments)));
    }
}
