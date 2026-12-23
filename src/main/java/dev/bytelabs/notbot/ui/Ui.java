package dev.bytelabs.notbot.ui;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.text.Text;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class Ui {

    private static final String DIALOG_RENDERER = "dev.bytelabs.notbot.ui.DialogRenderer";

    private final NotBot plugin;
    private final Renderer chest;
    private final Renderer dialog;

    public Ui(NotBot plugin, ChestRenderer chest) {
        this.plugin = plugin;
        this.chest = chest;
        this.dialog = loadDialogs();
    }

    public boolean dialogs() {
        return dialog != null && !plugin.settings().menus().equals("chest");
    }

    public void show(CommandSender viewer, Screen screen) {
        if (viewer instanceof Player player) {
            if (player.isOnline()) {
                (dialogs() ? dialog : chest).show(player, screen);
            }
        } else {
            print(viewer, screen);
        }
    }

    public void click(Player player, Screen screen, Button button, Answers answers) {
        if (!player.isOnline()) {
            return;
        }
        if (!screen.isOpenToEveryone() && !player.hasPermission(NotBot.ADMIN)) {
            return;
        }
        sound(player, "ui.button.click", 0.4f, 1.2f);
        switch (button.kind()) {
            case RUN -> button.action().accept(player, answers);
            case LINK -> plugin.messages().send(player, "{text}", "text", Text.of("<accent>[Click to open] <gray>{value}",
                "value", button.target()).clickEvent(ClickEvent.openUrl(button.target())));
            case COPY -> plugin.messages().send(player, "{text}", "text", Text.of("<accent>[Click to copy] <gray>{value}",
                "value", button.target()).clickEvent(ClickEvent.copyToClipboard(button.target())));
        }
    }

    public static void sound(Player player, String key, float volume, float pitch) {
        player.playSound(Sound.sound(Key.key(key), Sound.Source.MASTER, volume, pitch));
    }

    private void print(CommandSender viewer, Screen screen) {
        viewer.sendMessage(plugin.messages().prefixed(screen.title()));
        screen.caption().forEach(viewer::sendMessage);
        for (Screen.Section section : screen.sections()) {
            viewer.sendMessage(section.heading());
            section.lines().forEach(line -> viewer.sendMessage(Component.text("  ").append(line)));
        }
        for (Button button : screen.buttons()) {
            if (button.width() == Button.WIDE) {
                viewer.sendMessage(Component.text("  ").append(button.label()));
            }
        }
    }

    private Renderer loadDialogs() {
        try {
            Class.forName("io.papermc.paper.dialog.Dialog");
            return (Renderer) Class.forName(DIALOG_RENDERER).getConstructor(NotBot.class).newInstance(plugin);
        } catch (ClassNotFoundException e) {
            return null;
        } catch (ReflectiveOperationException | LinkageError e) {
            plugin.getLogger().warning("Dialogs aren't available, using chest menus: " + e);
            return null;
        }
    }
}
