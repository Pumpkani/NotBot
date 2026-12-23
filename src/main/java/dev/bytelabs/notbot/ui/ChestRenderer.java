package dev.bytelabs.notbot.ui;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.text.Icon;
import dev.bytelabs.notbot.text.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ChestRenderer implements Renderer, Listener {

    private static final int PORTRAIT = 4;
    private static final int SECTIONS = 9;
    private static final int FIELDS = 18;
    private static final int BUTTONS = 27;
    private static final int EXIT = 49;

    private final NotBot plugin;

    public ChestRenderer(NotBot plugin) {
        this.plugin = plugin;
    }

    @Override
    public void show(Player player, Screen screen) {
        player.openInventory(new Menu(screen).inventory);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof Menu menu) || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        event.setCancelled(true);
        int slot = event.getRawSlot();
        Field field = menu.fields.get(slot);
        if (field != null) {
            menu.cycle(slot, field);
            Ui.sound(player, "ui.button.click", 0.4f, 1.5f);
            return;
        }
        Button button = menu.buttons.get(slot);
        if (button == null || menu.done) {
            return;
        }
        menu.done = true;
        Bukkit.getScheduler().runTask(plugin, () -> {
            player.closeInventory();
            plugin.ui().click(player, menu.screen, button, new Answers(Map.copyOf(menu.values)));
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof Menu) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder(false) instanceof Menu menu && menu.screen.isLocked() && !menu.done
            && event.getReason() == InventoryCloseEvent.Reason.PLAYER && event.getPlayer() instanceof Player player) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline() && !menu.done) {
                    show(player, menu.screen);
                }
            });
        }
    }

    private static final class Menu implements InventoryHolder {

        private final Screen screen;
        private final Inventory inventory;
        private final Map<Integer, Button> buttons = new HashMap<>();
        private final Map<Integer, Field> fields = new HashMap<>();
        private final Map<String, String> values = new HashMap<>();
        private boolean done;

        private Menu(Screen screen) {
            this.screen = screen;
            inventory = Bukkit.createInventory(this, 54, screen.title());
            for (int slot = 0; slot < 54; slot++) {
                if (slot < SECTIONS || slot >= EXIT - 4) {
                    inventory.setItem(slot, Items.named(Material.RED_STAINED_GLASS_PANE, Component.empty(), List.of()));
                }
            }
            if (screen.portrait() != null) {
                List<Component> caption = screen.caption();
                inventory.setItem(PORTRAIT, Items.named(screen.portrait(), caption.isEmpty() ? screen.title() : caption.getFirst(),
                    caption.isEmpty() ? List.of() : caption.subList(1, caption.size())));
            }
            int slot = SECTIONS;
            for (Screen.Section section : screen.sections()) {
                inventory.setItem(slot++, Items.named(section.icon().material(), section.heading(), section.lines()));
            }
            slot = FIELDS;
            for (Field field : screen.fields()) {
                values.put(field.key(), field.initial());
                if (!(field instanceof Field.Input)) {
                    fields.put(slot, field);
                    draw(slot++, field);
                }
            }
            slot = BUTTONS;
            for (Button button : screen.buttons()) {
                if (slot < EXIT - 4) {
                    place(slot++, button);
                }
            }
            if (screen.exit() != null) {
                place(EXIT, screen.exit());
            }
        }

        private void place(int slot, Button button) {
            buttons.put(slot, button);
            inventory.setItem(slot, Items.named(button.material(), button.label(), List.of(button.tooltip())));
        }

        private void cycle(int slot, Field field) {
            String current = values.get(field.key());
            if (field instanceof Field.Choice choice) {
                List<String> keys = new ArrayList<>(choice.options().keySet());
                values.put(field.key(), keys.get((keys.indexOf(current) + 1) % keys.size()));
            } else {
                values.put(field.key(), String.valueOf(!Boolean.parseBoolean(current)));
            }
            draw(slot, field);
        }

        private void draw(int slot, Field field) {
            String value = values.get(field.key());
            boolean off = value.equals("false");
            String shown = field instanceof Field.Choice choice ? choice.options().get(value) : off ? "Off" : "On";
            Material material = field instanceof Field.Choice ? Icon.SETTINGS.material() : off ? Material.GRAY_DYE : Material.LIME_DYE;
            inventory.setItem(slot, Items.named(material, field.label(),
                List.of(Text.of("Now: <accent>{value}", "value", shown), Text.of("<dim>Click to change"))));
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
