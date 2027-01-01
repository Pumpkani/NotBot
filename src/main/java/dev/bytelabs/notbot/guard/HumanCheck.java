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
import dev.bytelabs.notbot.util.Addresses;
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

    public static final long DAY = 24 * 60 * 60_000L;
    private static final int CHOICES = 9;
    private static final long TOO_FAST = 300;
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
        boolean marked = plugin.bots().find(session.id()).isPresent();
        boolean attack = fresh && session.burst();
        boolean required = switch (settings.checkMode()) {
            case OFF -> false;
            case ATTACK -> attack || marked;
            case RISKY -> attack || marked || !session.record().verified() && session.risk().score() >= settings.checkRisk();
            case NEW -> fresh || marked;
            case ALWAYS -> true;
        };
        if (required) {
            start(player, session);
        }
    }

    public void start(Player player, Session session) {
        Settings settings = plugin.settings();
        long now = System.currentTimeMillis();
        State state = new State(now + settings.checkSeconds() * 1000L, settings.checkAttempts(), settings.checkRounds());
        state.shownAt = now - SHOW_AGAIN + (session.seconds() < 3 ? FIRST_SHOW : 0);
        session.check(state);
        waiting.add(player.getUniqueId());
        player.closeInventory();
    }

    public void left(Session session) {
        if (waiting.remove(session.id()) && session.check().wrong) {
            failed(session, "Left after a wrong answer");
        }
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
                fail(player, session, "check-timeout", "Ran out of time");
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
        if (state.askedAt == 0) {
            state.askedAt = state.shownAt;
        }
        int question = state.question;
        Component name = Component.translatable(state.answer.translationKey());
        Screen screen = Screen.titled("QUICK CHECK").openToEveryone().locked().columns(3)
            .section(Icon.CHECK, "Are you human?", List.of(
                Text.of("Click the <accent>{item}<gray> to start playing.", "item", name),
                Text.of("<dim>{rounds} to go · {left} wrong answers allowed", "rounds", state.rounds, "left", state.attempts - 1)));
        for (Material option : state.options) {
            Component label = Text.sprites() && plugin.ui().dialogs()
                ? Text.sprite(option.getKey().getKey()) : Component.translatable(option.translationKey());
            screen.button(new Button(label, Component.empty(), option, 80, Button.Kind.RUN, "",
                (clicker, answers) -> answer(clicker, state, question, option)));
        }
        plugin.ui().show(player, screen);
    }

    private void answer(Player player, State state, int question, Material option) {
        Session session = plugin.joins().session(player.getUniqueId());
        if (session == null || session.check() != state || state.question != question || !waiting.contains(player.getUniqueId())) {
            return;
        }
        if (option == state.answer && System.currentTimeMillis() - state.askedAt >= TOO_FAST) {
            if (--state.rounds <= 0) {
                pass(player, session);
                return;
            }
            state.shuffle();
            Ui.sound(player, "block.note_block.pling", 0.6f, 1.4f);
            show(player, state);
            return;
        }
        state.wrong = true;
        if (--state.attempts <= 0) {
            fail(player, session, "check-failed", "Picked the wrong items");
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
        plugin.store().log(Incident.Kind.CHECK_PASSED, player.getName(), "Picked the right items");
        plugin.joins().rescore(player, session);
        plugin.messages().send(player, "<icon:confirm>Thanks, you're good to go!");
        Ui.sound(player, "entity.experience_orb.pickup", 0.6f, 1.3f);
    }

    private void fail(Player player, Session session, String message, String reason) {
        waiting.remove(player.getUniqueId());
        plugin.flood().blocked(System.currentTimeMillis());
        failed(session, reason);
        player.kick(plugin.messages().get("kick." + message));
    }

    private void failed(Session session, String reason) {
        String group = Addresses.isLocal(session.address()) ? "" : Addresses.group(session.address());
        plugin.store().checkFailed(session.id(), group);
        plugin.store().log(Incident.Kind.CHECK_FAILED, session.name(), reason);
        int limit = plugin.settings().markFailures();
        plugin.then(plugin.store().checkFailures(session.id(), "", System.currentTimeMillis() - DAY), failures -> {
            if (limit > 0 && failures.size() >= limit && !session.record().trusted()) {
                plugin.joins().mark(session, "Failed " + failures.size() + " human checks in a day");
            }
        });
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
        private int rounds;
        private int question;
        private long askedAt;
        private boolean wrong;
        private long shownAt;
        private Material answer;
        private List<Material> options;

        private State(long deadline, int attempts, int rounds) {
            this.deadline = deadline;
            this.attempts = attempts;
            this.rounds = rounds;
            shuffle();
        }

        private void shuffle() {
            question++;
            askedAt = 0;
            List<Material> items = new ArrayList<>(ITEMS);
            Collections.shuffle(items, ThreadLocalRandom.current());
            options = List.copyOf(items.subList(0, CHOICES));
            answer = options.get(ThreadLocalRandom.current().nextInt(CHOICES));
        }
    }
}
