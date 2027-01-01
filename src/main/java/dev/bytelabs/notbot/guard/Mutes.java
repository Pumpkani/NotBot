package dev.bytelabs.notbot.guard;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.data.Mute;
import dev.bytelabs.notbot.util.Durations;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class Mutes implements Listener {

    private final NotBot plugin;
    private final Map<UUID, Mute> mutes = new ConcurrentHashMap<>();

    public Mutes(NotBot plugin) {
        this.plugin = plugin;
        plugin.store().mutes().join().forEach(mute -> mutes.put(mute.id(), mute));
    }

    public Mute find(UUID id) {
        Mute mute = mutes.get(id);
        if (mute != null && !mute.active(System.currentTimeMillis())) {
            remove(id);
            return null;
        }
        return mute;
    }

    public void add(Mute mute) {
        mutes.put(mute.id(), mute);
        plugin.store().saveMute(mute);
    }

    public boolean remove(UUID id) {
        boolean removed = mutes.remove(id) != null;
        if (removed) {
            plugin.store().removeMute(id);
        }
        return removed;
    }

    public void tell(Player player, Mute mute) {
        String left = mute.until() == Mute.FOREVER ? "for good"
            : "for another " + Durations.format((mute.until() - System.currentTimeMillis() + 999) / 1000);
        plugin.messages().send(player, "<icon:mute>You're muted {left}. <dim>{reason}", "left", left, "reason", mute.reason());
    }

    static String label(String line) {
        String label = line.strip().split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        label = label.startsWith("/") ? label.substring(1) : label;
        return label.substring(label.indexOf(':') + 1);
    }

    private void silence(Player player, Cancellable event, boolean tell) {
        Mute mute = find(player.getUniqueId());
        if (mute != null) {
            event.setCancelled(true);
            if (tell) {
                tell(player, mute);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        silence(event.getPlayer(), event, true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onChatEnd(AsyncChatEvent event) {
        silence(event.getPlayer(), event, false);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (plugin.settings().mutedCommands().contains(label(event.getMessage()))) {
            silence(event.getPlayer(), event, true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSign(SignChangeEvent event) {
        silence(event.getPlayer(), event, true);
    }
}
