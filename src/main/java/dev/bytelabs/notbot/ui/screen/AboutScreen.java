package dev.bytelabs.notbot.ui.screen;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.text.Icon;
import dev.bytelabs.notbot.text.Text;
import dev.bytelabs.notbot.ui.Button;
import dev.bytelabs.notbot.ui.Items;
import dev.bytelabs.notbot.ui.Screen;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.command.CommandSender;

import java.util.List;

public final class AboutScreen {

    private static final String INVITE = "https://discord.gg/FM3c7VHfGw";

    private final NotBot plugin;

    AboutScreen(NotBot plugin) {
        this.plugin = plugin;
    }

    public void open(CommandSender viewer) {
        Screen screen = Screen.titled("ABOUT NOTBOT").openToEveryone()
            .portrait(Items.head(plugin.author()), List.of(
                Text.of("<accent>Pumpkani"),
                Text.of("Developer at <main>Byte Labs")))
            .section(Icon.SHIELD, "NotBot " + plugin.getDescription().getVersion(), List.of(
                Text.of("Shows you who is joining and keeps the bots out."),
                Text.of("Free and open source, made for <main>Byte Labs<gray>.")))
            .section(Icon.DISCORD, "Get in touch", List.of(
                Text.of("{face}Discord <accent>@pumpkani", "face", Text.face("Pumpkani"))
                    .clickEvent(ClickEvent.copyToClipboard("pumpkani")).hoverEvent(HoverEvent.showText(Text.of("Click to copy"))),
                Text.of("<icon:discord>Byte Labs <accent>discord.gg/FM3c7VHfGw")
                    .clickEvent(ClickEvent.openUrl(INVITE)).hoverEvent(HoverEvent.showText(Text.of("Click to join")))))
            .button(Button.link(Icon.DISCORD, "<main>Byte Labs Discord", "Join the Byte Labs server", INVITE))
            .button(Button.copy(Icon.ACCOUNTS, "Copy @pumpkani", "Copy my Discord name", "pumpkani"));
        screen.exit(viewer.hasPermission(NotBot.ADMIN) ? Button.back(plugin.screens().dashboard()::open) : Button.close());
        plugin.ui().show(viewer, screen);
    }
}
