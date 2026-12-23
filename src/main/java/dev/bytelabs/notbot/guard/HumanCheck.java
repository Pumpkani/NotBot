package dev.bytelabs.notbot.guard;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.Settings;
import dev.bytelabs.notbot.data.Incident;
import dev.bytelabs.notbot.join.Session;
import dev.bytelabs.notbot.text.Icon;
import dev.bytelabs.notbot.text.Text;
import dev.bytelabs.notbot.ui.Button;
import dev.bytelabs.notbot.ui.Screen;
import dev.bytelabs.notbot.ui.Ui;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public final class HumanCheck implements Listener, Runnable {

    private static final int CHOICES = 9;
    private static final long FIRST_SHOW = 1500;
    private static final long SHOW_AGAIN = 12_000;
    private static final List<Material> ITEMS = List.of(Material.DIAMOND, Material.APPLE, Material.BREAD, Material.BUCKET,
        Material.BONE, Material.EGG, Material.EMERALD, Material.FEATHER, Material.COOKIE, Material.CARROT, Material.STICK,
        Material.COAL, Material.MELON_SLICE, Material.SNOWBALL, Material.BRICK, Material.BOOK, Material.BOWL, Material.CAKE,
        Material.SADDLE, Material.TRIDENT, Material.ELYTRA, Material.IRON_SWORD, Material.GOLDEN_APPLE, Material.PUFFERFISH);

    private final NotBot plugin;
    private final Set<UUID> waiting = ConcurrentHashMap.newKeySet();

    public HumanCheck(NotBot plugin) {
        this.plugin = plugin;
    }

    public boolean waiting(UUID id) {
        return waiting.contains(id);
    }

    public void consider(Player player, Session session) {
        if (session.check() != null || player.hasPermission(NotBot.BYPASS) || player.hasPermission(NotBot.ADMIN)
            || session.record().trusted()) {
            return;
        }
        Settings settings = plugin.settings();
        boolean fresh = !session.record().established(settings.establishedMinutes());
        boolean attack = fresh && session.burst();
        boolean required = switch (settings.checkMode()) {
            case OFF -> false;
            case ATTACK -> attack;
            case RISKY -> attack || !session.record().verified() && session.risk().score() >= settings.checkRisk();
            case NEW -> fresh;
            case ALWAYS -> true;
        };
        if (required) {
            start(player, session);
        }
    }

    public void start(Player player, Session session) {
        Settings settings = plugin.settings();
        long now = System.currentTimeMillis();
        State state = new State(now + settings.checkSeconds() * 1000L, settings.checkAttempts());
        state.shownAt = now - SHOW_AGAIN + (session.seconds() < 3 ? FIRST_SHOW : 0);
        session.check(state);
        waiting.add(player.getUniqueId());
        player.closeInventory();
    }

    public void forget(UUID id) {
        waiting.remove(id);
    }

    @Override
    public void run() {
        long now = System.currentTimeMillis();
        for (UUID id : waiting) {
            Player player = Bukkit.getPlayer(id);
            Session session = plugin.joins().session(id);
            if (player == null || session == null) {
                waiting.remove(id);
                continue;
            }
            State state = session.check();
            if (now >= state.deadline) {
                fail(player, "check-timeout", "Ran out of time");
            } else {
                player.sendActionBar(Text.of("<icon:clock>Pick the right item · <accent>{seconds}s",
                    "seconds", (state.deadline - now + 999) / 1000));
                if (now - state.shownAt >= SHOW_AGAIN) {
                    show(player, state);
                }
            }
        }
    }

    private void show(Player player, State state) {
        state.shownAt = System.currentTimeMillis();
        Component name = Component.translatable(state.answer.translationKey());
        Screen screen = Screen.titled("QUICK CHECK").openToEveryone().locked().columns(3)
            .section(Icon.CHECK, "Are you human?", List.of(
                Text.of("Click the <accent>{item}<gray> to start playing.", "item", name),
                Text.of("<dim>{left} tries left", "left", state.attempts)));
        for (Material option : state.options) {
            Component label = Text.sprites() && plugin.ui().dialogs()
                ? Text.sprite(option.getKey().getKey()) : Component.translatable(option.translationKey());
            screen.button(new Button(label, Component.empty(), option, 80, Button.Kind.RUN, "",
                (clicker, answers) -> answer(clicker, state, option)));
        }
        plugin.ui().show(player, screen);
    }

    private void answer(Player player, State state, Material option) {
        Session session = plugin.joins().session(player.getUniqueId());
        if (session == null || session.check() != state || !waiting.contains(player.getUniqueId())) {
            return;
        }
        if (option == state.answer) {
            pass(player, session);
        } else if (--state.attempts <= 0) {
            fail(player, "check-failed", "Picked the wrong items");
        } else {
            state.shuffle();
            Ui.sound(player, "block.note_block.bass", 0.6f, 0.7f);
            show(player, state);
        }
    }

    public void pass(Player player, Session session) {
        waiting.remove(player.getUniqueId());
        session.record(session.record().withVerified(true));
        plugin.store().save(session.record());
        plugin.store().log(Incident.Kind.CHECK_PASSED, player.getName(), "Picked the right item");
        plugin.joins().rescore(player, session);
        plugin.messages().send(player, "<icon:confirm>Thanks, you're good to go!");
        Ui.sound(player, "entity.experience_orb.pickup", 0.6f, 1.3f);
    }

    private void fail(Player player, String message, String reason) {
        waiting.remove(player.getUniqueId());
        plugin.flood().blocked(System.currentTimeMillis());
        plugin.store().log(Incident.Kind.CHECK_FAILED, player.getName(), reason);
        player.kick(plugin.messages().get("kick." + message));
    }

    private void freeze(UUID id, Cancellable event) {
        if (waiting.contains(id)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMove(PlayerMoveEvent event) {
        if (event.getFrom().getX() != event.getTo().getX() || event.getFrom().getZ() != event.getTo().getZ()) {
            freeze(event.getPlayer().getUniqueId(), event);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        freeze(event.getPlayer().getUniqueId(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        freeze(event.getPlayer().getUniqueId(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        freeze(event.getPlayer().getUniqueId(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        freeze(event.getPlayer().getUniqueId(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        freeze(event.getPlayer().getUniqueId(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent event) {
        freeze(event.getPlayer().getUniqueId(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent event) {
        freeze(event.getPlayer().getUniqueId(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickup(EntityPickupItemEvent event) {
        freeze(event.getEntity().getUniqueId(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent event) {
        freeze(event.getEntity().getUniqueId(), event);
        if (event instanceof EntityDamageByEntityEvent attack) {
            freeze(attack.getDamager().getUniqueId(), event);
        }
    }

    public static final class State {

        private final long deadline;
        private int attempts;
        private long shownAt;
        private Material answer;
        private List<Material> options;

        private State(long deadline, int attempts) {
            this.deadline = deadline;
            this.attempts = attempts;
            shuffle();
        }

        private void shuffle() {
            List<Material> items = new ArrayList<>(ITEMS);
            Collections.shuffle(items, ThreadLocalRandom.current());
            options = List.copyOf(items.subList(0, CHOICES));
            answer = options.get(ThreadLocalRandom.current().nextInt(CHOICES));
        }
    }
}
