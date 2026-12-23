package dev.bytelabs.notbot.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;

import java.util.Collection;
import java.util.Locale;
import java.util.regex.Pattern;

public final class Text {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final Pattern ACCOUNT_NAME = Pattern.compile("\\w{3,16}");
    private static final Pattern ARGUMENT = Pattern.compile("\\{([a-z]+)}");
    private static final boolean SPRITES = hasSprites();
    private static final String ATLAS = Bukkit.getMinecraftVersion().matches("1\\.21\\.(9|10)") ? "blocks" : "items";
    private static final TagResolver THEME = TagResolver.resolver(
        Placeholder.styling("main", Theme.MAIN),
        Placeholder.styling("gray", Theme.GRAY),
        Placeholder.styling("accent", Theme.ACCENT),
        Placeholder.styling("dim", Theme.DIM),
        Placeholder.styling("good", Theme.GOOD),
        Placeholder.styling("warn", Theme.WARN),
        Placeholder.styling("high", Theme.HIGH),
        TagResolver.resolver("icon", (arguments, context) -> Tag.selfClosingInserting(
            icon(Icon.valueOf(arguments.popOr("icon name").value().toUpperCase(Locale.ROOT))))));

    private Text() {
    }

    public static boolean sprites() {
        return SPRITES;
    }

    public static Component of(String template, Object... arguments) {
        TagResolver.Builder resolver = TagResolver.builder().resolver(THEME);
        for (int i = 0; i < arguments.length; i += 2) {
            String key = (String) arguments[i];
            Object value = arguments[i + 1];
            resolver.resolver(value instanceof ComponentLike component
                ? Placeholder.component(key, component)
                : Placeholder.unparsed(key, String.valueOf(value)));
        }
        String input = arguments.length == 0 ? template : ARGUMENT.matcher(template).replaceAll("<$1>");
        return Component.text().color(Theme.GRAY).decoration(TextDecoration.ITALIC, false)
            .append(MINI.deserialize(input, resolver.build())).build();
    }

    public static Component icon(Icon icon) {
        return sprite(icon.sprite());
    }

    public static Component sprite(String item) {
        if (!SPRITES) {
            return Component.empty();
        }
        return object("<sprite:" + ATLAS + ":item/" + item + ">").append(Component.text(" "));
    }

    public static Component face(String name) {
        if (!SPRITES || !ACCOUNT_NAME.matcher(name).matches()) {
            return icon(Icon.ACCOUNTS);
        }
        return object("<head:" + name + ">").append(Component.text(" "));
    }

    public static Component lines(Collection<? extends ComponentLike> lines) {
        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private static Component object(String tag) {
        return Component.text().color(NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false)
            .append(MINI.deserialize(tag)).build();
    }

    private static boolean hasSprites() {
        try {
            Class.forName("net.kyori.adventure.text.object.ObjectContents");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
