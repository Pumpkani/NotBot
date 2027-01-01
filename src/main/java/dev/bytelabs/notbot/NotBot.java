package dev.bytelabs.notbot;

import com.destroystokyo.paper.profile.PlayerProfile;
import dev.bytelabs.notbot.command.NotBotCommand;
import dev.bytelabs.notbot.data.Store;
import dev.bytelabs.notbot.guard.AttackWatch;
import dev.bytelabs.notbot.guard.BotList;
import dev.bytelabs.notbot.guard.ClassCCheck;
import dev.bytelabs.notbot.guard.FloodGuard;
import dev.bytelabs.notbot.guard.Gate;
import dev.bytelabs.notbot.guard.HumanCheck;
import dev.bytelabs.notbot.guard.Mutes;
import dev.bytelabs.notbot.guard.Punisher;
import dev.bytelabs.notbot.join.JoinTracker;
import dev.bytelabs.notbot.lookup.AddressLookup;
import dev.bytelabs.notbot.text.Messages;
import dev.bytelabs.notbot.ui.ChestRenderer;
import dev.bytelabs.notbot.ui.Ui;
import dev.bytelabs.notbot.ui.screen.Screens;
import dev.bytelabs.notbot.util.Addresses;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.logging.Level;

public final class NotBot extends JavaPlugin {

    public static final String ADMIN = "notbot.admin";
    public static final String BYPASS = "notbot.bypass";
    private static final UUID AUTHOR = UUID.fromString("0116c7c9-6390-4818-becf-36085761bb47");

    private final FloodGuard flood = new FloodGuard();
    private volatile Settings settings;
    private NamespacedKey mutedKey;
    private Messages messages;
    private Store store;
    private AddressLookup lookup;
    private BotList bots;
    private Mutes mutes;
    private Gate gate;
    private HumanCheck check;
    private AttackWatch watch;
    private JoinTracker joins;
    private Punisher punisher;
    private Ui ui;
    private Screens screens;
    private volatile PlayerProfile author;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getConfig().options().copyDefaults(true);
        saveConfig();
        settings = Settings.load(getConfig(), getLogger());
        messages = new Messages(this);
        mutedKey = new NamespacedKey(this, "muted");
        try {
            store = new Store(new File(getDataFolder(), "notbot.db"), getLogger());
        } catch (SQLException e) {
            getLogger().log(Level.SEVERE, "Could not open the database", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        store.prune(settings.logDays(), settings.lookupCacheDays());

        ChestRenderer chest = new ChestRenderer(this);
        ui = new Ui(this, chest);
        lookup = new AddressLookup(this);
        bots = new BotList(this);
        mutes = new Mutes(this);
        ClassCCheck classC = new ClassCCheck(this);
        gate = new Gate(this);
        check = new HumanCheck(this);
        watch = new AttackWatch(this);
        joins = new JoinTracker(this);
        punisher = new Punisher(this);
        screens = new Screens(this);
        listen(classC, mutes, chest, gate, check, joins);
        classC.run();

        NotBotCommand command = new NotBotCommand(this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> event.registrar()
            .register(command.node(), "Open the NotBot dashboard", List.of("nb", "antibot")));

        getServer().getScheduler().runTaskTimer(this, watch, 20, 20);
        getServer().getScheduler().runTaskTimer(this, check, 10, 10);
        getServer().getScheduler().runTaskTimer(this, joins, 100, 100);
        getServer().getScheduler().runTaskTimer(this, classC, 100, 100);
        getServer().getScheduler().runTaskTimerAsynchronously(this, bots, 20, 20 * 60 * 30);
        Bukkit.getOnlinePlayers().forEach(joins::resume);

        author = Bukkit.createProfile(AUTHOR, "Pumpkani");
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            PlayerProfile completed = Bukkit.createProfile(AUTHOR, "Pumpkani");
            if (completed.complete(true, true)) {
                author = completed;
            }
        });
        if (gate.proxied()) {
            getLogger().info("Running behind a proxy, ping checks are off");
        }
    }

    @Override
    public void onDisable() {
        if (joins != null) {
            joins.endAll();
        }
        if (store != null) {
            store.close();
        }
    }

    public void reload() {
        reloadConfig();
        settings = Settings.load(getConfig(), getLogger());
        messages.reload();
    }

    public void saveSettings() {
        saveConfig();
        settings = Settings.load(getConfig(), getLogger());
    }

    public <T> void then(CompletableFuture<T> future, Consumer<T> action) {
        future.whenComplete((value, error) -> {
            if (!isEnabled()) {
                return;
            }
            if (error != null) {
                getLogger().log(Level.SEVERE, "Something went wrong in the background", error);
                return;
            }
            getServer().getScheduler().runTask(this, () -> action.accept(value));
        });
    }

    public List<Player> staff() {
        return Bukkit.getOnlinePlayers().stream().filter(player -> player.hasPermission(ADMIN)).map(Player.class::cast).toList();
    }

    public boolean alertsMuted(Player player) {
        return player.getPersistentDataContainer().has(mutedKey, PersistentDataType.BYTE);
    }

    public boolean toggleAlerts(Player player) {
        if (alertsMuted(player)) {
            player.getPersistentDataContainer().remove(mutedKey);
            return true;
        }
        player.getPersistentDataContainer().set(mutedKey, PersistentDataType.BYTE, (byte) 1);
        return false;
    }

    public String shownAddress(String address) {
        return settings.maskAddresses() ? Addresses.mask(address) : address;
    }

    public PlayerProfile author() {
        return author;
    }

    public Settings settings() {
        return settings;
    }

    public Messages messages() {
        return messages;
    }

    public Store store() {
        return store;
    }

    public AddressLookup lookup() {
        return lookup;
    }

    public FloodGuard flood() {
        return flood;
    }

    public BotList bots() {
        return bots;
    }

    public Mutes mutes() {
        return mutes;
    }

    public Gate gate() {
        return gate;
    }

    public HumanCheck check() {
        return check;
    }

    public AttackWatch watch() {
        return watch;
    }

    public JoinTracker joins() {
        return joins;
    }

    public Punisher punisher() {
        return punisher;
    }

    public Ui ui() {
        return ui;
    }

    public Screens screens() {
        return screens;
    }

    private void listen(Listener... listeners) {
        for (Listener listener : listeners) {
            getServer().getPluginManager().registerEvents(listener, this);
        }
    }
}
