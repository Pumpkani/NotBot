package dev.bytelabs.notbot.ui;

import dev.bytelabs.notbot.text.Icon;
import dev.bytelabs.notbot.text.Text;
import dev.bytelabs.notbot.text.Theme;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class Screen {

    private final Component title;
    private final List<Section> sections = new ArrayList<>();
    private final List<Field> fields = new ArrayList<>();
    private final List<Button> buttons = new ArrayList<>();
    private ItemStack portrait;
    private List<Component> caption = List.of();
    private Button exit;
    private int columns = 2;
    private boolean open;
    private boolean locked;

    private Screen(Component title) {
        this.title = title;
    }

    public static Screen titled(String title) {
        return new Screen(Text.of("<main><b>" + title));
    }

    public Screen portrait(ItemStack item, List<Component> caption) {
        this.portrait = item;
        this.caption = List.copyOf(caption);
        return this;
    }

    public Screen section(Icon icon, String heading, List<Component> lines) {
        sections.add(new Section(icon, Text.of("<main>" + Theme.smallCaps(heading)), List.copyOf(lines)));
        return this;
    }

    public Screen field(Field field) {
        fields.add(field);
        return this;
    }

    public Screen button(Button button) {
        buttons.add(button);
        return this;
    }

    public Screen exit(Button button) {
        exit = button;
        return this;
    }

    public Screen columns(int columns) {
        this.columns = columns;
        return this;
    }

    public Screen openToEveryone() {
        open = true;
        return this;
    }

    public Screen locked() {
        locked = true;
        return this;
    }

    public Component title() {
        return title;
    }

    public ItemStack portrait() {
        return portrait;
    }

    public List<Component> caption() {
        return caption;
    }

    public List<Section> sections() {
        return sections;
    }

    public List<Field> fields() {
        return fields;
    }

    public List<Button> buttons() {
        return buttons;
    }

    public Button exit() {
        return exit;
    }

    public int columns() {
        return columns;
    }

    public boolean isOpenToEveryone() {
        return open;
    }

    public boolean isLocked() {
        return locked;
    }

    public record Section(Icon icon, Component heading, List<Component> lines) {
    }
}
