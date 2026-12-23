package dev.bytelabs.notbot.ui;

import dev.bytelabs.notbot.text.Icon;
import dev.bytelabs.notbot.text.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

public record Button(Component label, Component tooltip, Material material, int width, Kind kind, String target,
                     BiConsumer<Player, Answers> action) {

    public static final int SMALL = 100;
    public static final int NORMAL = 150;
    public static final int WIDE = 306;

    public enum Kind {
        RUN, LINK, COPY
    }

    public static Button run(Icon icon, String label, String tooltip, Consumer<Player> action) {
        return submit(icon, label, tooltip, (player, answers) -> action.accept(player));
    }

    public static Button submit(Icon icon, String label, String tooltip, BiConsumer<Player, Answers> action) {
        return new Button(Text.icon(icon).append(Text.of(label)), Text.of(tooltip), icon.material(), NORMAL, Kind.RUN, "", action);
    }

    public static Button link(Icon icon, String label, String tooltip, String url) {
        return new Button(Text.icon(icon).append(Text.of(label)), Text.of(tooltip), icon.material(), NORMAL, Kind.LINK, url, null);
    }

    public static Button copy(Icon icon, String label, String tooltip, String text) {
        return new Button(Text.icon(icon).append(Text.of(label)), Text.of(tooltip), icon.material(), NORMAL, Kind.COPY, text, null);
    }

    public static Button player(String name, Component label, Component tooltip, Consumer<Player> action) {
        return new Button(Text.face(name).append(label), tooltip, Material.PLAYER_HEAD, WIDE, Kind.RUN, "",
            (player, answers) -> action.accept(player));
    }

    public static Button close() {
        return run(Icon.BLOCKED, "Close", "Close this menu", player -> { });
    }

    public static Button back(Consumer<Player> action) {
        return run(Icon.BACK, "Back", "Go back", action);
    }

    public Button sized(int width) {
        return new Button(label, tooltip, material, width, kind, target, action);
    }
}
