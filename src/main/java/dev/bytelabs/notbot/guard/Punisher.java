package dev.bytelabs.notbot.guard;

import com.destroystokyo.paper.profile.PlayerProfile;
import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.data.Incident;
import dev.bytelabs.notbot.data.Mute;
import dev.bytelabs.notbot.data.PlayerRecord;
import dev.bytelabs.notbot.join.Session;
import dev.bytelabs.notbot.text.Text;
import dev.bytelabs.notbot.ui.Ui;
import dev.bytelabs.notbot.util.Addresses;
import dev.bytelabs.notbot.util.Durations;
import io.papermc.paper.ban.BanListType;
import net.kyori.adventure.title.Title;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

public final class Punisher {

    private static final String KICK_REASON = "Kicked by staff";
    private static final String MUTE_REASON = "Muted by staff";
    private static final String WARN_REASON = "Please follow the rules";
    private static final String BAN_REASON = "Banned by staff";

    private final NotBot plugin;

    public Punisher(NotBot plugin) {
        this.plugin = plugin;
    }

    public void kick(CommandSender staff, PlayerRecord target, String reason) {
        Player player = Bukkit.getPlayer(target.id());
        if (player == null) {
            plugin.messages().send(staff, "<icon:warning><accent>{name}<gray> isn't online.", "name", target.name());
            return;
        }
        if (refused(staff, target)) {
            return;
        }
        String text = reason.isBlank() ? KICK_REASON : reason;
        plugin.store().log(Incident.Kind.KICK, target.name(), text + " (" + staff.getName() + ")");
        player.kick(plugin.messages().get("kick.kicked", "reason", text));
        plugin.messages().send(staff, "<icon:kick>Kicked <accent>{name}<gray>.", "name", target.name());
    }

    public void warn(CommandSender staff, PlayerRecord target, String reason) {
        Player player = Bukkit.getPlayer(target.id());
        if (player == null) {
            plugin.messages().send(staff, "<icon:warning><accent>{name}<gray> isn't online.", "name", target.name());
            return;
        }
        if (refused(staff, target)) {
            return;
        }
        String text = reason.isBlank() ? WARN_REASON : reason;
        plugin.store().warn(target.id(), text);
        plugin.store().log(Incident.Kind.WARN, target.name(), text + " (" + staff.getName() + ")");
        plugin.messages().send(player, "<icon:warn><main>You've been warned: <accent>{reason}", "reason", text);
        player.showTitle(Title.title(Text.of("<main><b>WARNING"), Text.of("{reason}", "reason", text)));
        Ui.sound(player, "block.note_block.bass", 1f, 0.6f);
        plugin.messages().send(staff, "<icon:warn>Warned <accent>{name}<gray>.", "name", target.name());
    }

    public void mute(CommandSender staff, PlayerRecord target, String reason, Duration length) {
        if (refused(staff, target)) {
            return;
        }
        String text = reason.isBlank() ? MUTE_REASON : reason;
        Mute mute = new Mute(target.id(), length == null ? Mute.FOREVER : Instant.now().plus(length).toEpochMilli(), text);
        plugin.mutes().add(mute);
        plugin.store().log(Incident.Kind.MUTE, target.name(), detail(staff, text, length));
        Player player = Bukkit.getPlayer(target.id());
        if (player != null) {
            plugin.mutes().tell(player, mute);
        }
        plugin.messages().send(staff, "<icon:mute>Muted <accent>{name}<gray> · {length}.", "name", target.name(), "length", length(length));
    }

    public void unmute(CommandSender staff, PlayerRecord target) {
        if (!plugin.mutes().remove(target.id())) {
            plugin.messages().send(staff, "<icon:warning><accent>{name}<gray> isn't muted.", "name", target.name());
            return;
        }
        plugin.store().log(Incident.Kind.UNMUTE, target.name(), staff.getName());
        Player player = Bukkit.getPlayer(target.id());
        if (player != null) {
            plugin.messages().send(player, "<icon:confirm>You can talk again.");
        }
        plugin.messages().send(staff, "<icon:confirm>Unmuted <accent>{name}<gray>.", "name", target.name());
    }

    public void ban(CommandSender staff, PlayerRecord target, String reason, Duration length) {
        if (refused(staff, target)) {
            return;
        }
        String text = reason.isBlank() ? BAN_REASON : reason;
        PlayerProfile profile = Bukkit.createProfile(target.id(), target.name());
        BanList<PlayerProfile> bans = Bukkit.getBanList(BanListType.PROFILE);
        bans.addBan(profile, text, expiry(length), staff.getName());
        plugin.store().log(Incident.Kind.BAN, target.name(), detail(staff, text, length));
        kickBanned(Bukkit.getPlayer(target.id()), text, length);
        plugin.messages().send(staff, "<icon:ban>Banned <accent>{name}<gray> · {length}.", "name", target.name(), "length", length(length));
    }

    public void banAddress(CommandSender staff, String address, String reason, Duration length) {
        InetAddress parsed = Addresses.parse(address);
        if (parsed == null) {
            plugin.messages().send(staff, "<icon:warning>That isn't an IP address.");
            return;
        }
        if (Addresses.isLocal(address)) {
            plugin.messages().send(staff, "<icon:warning><accent>{address}<gray> is a local address. Banning it could lock everyone out.",
                "address", address);
            return;
        }
        if (staff instanceof Player player && address.equals(address(player))) {
            plugin.messages().send(staff, "<icon:warning>That's your own address.");
            return;
        }
        String text = reason.isBlank() ? BAN_REASON : reason;
        BanList<InetAddress> bans = Bukkit.getBanList(BanListType.IP);
        bans.addBan(parsed, text, expiry(length), staff.getName());
        String shown = plugin.shownAddress(address);
        plugin.store().log(Incident.Kind.IP_BAN, shown, detail(staff, text, length));
        int removed = 0;
        for (Session session : List.copyOf(plugin.joins().sessions())) {
            Player player = Bukkit.getPlayer(session.id());
            if (player != null && session.address().equals(address) && !player.equals(staff)) {
                kickBanned(player, text, length);
                removed++;
            }
        }
        plugin.messages().send(staff, "<icon:ip_ban>Banned <accent>{address}<gray> · {length}. {count} online removed.",
            "address", shown, "length", length(length), "count", removed);
    }

    public void unban(CommandSender staff, String target) {
        boolean removed;
        if (Addresses.parse(target) != null) {
            BanList<InetAddress> bans = Bukkit.getBanList(BanListType.IP);
            InetAddress address = Addresses.parse(target);
            removed = bans.isBanned(address);
            bans.pardon(address);
            finishUnban(staff, target, removed);
            return;
        }
        plugin.then(plugin.store().player(target), found -> {
            BanList<PlayerProfile> bans = Bukkit.getBanList(BanListType.PROFILE);
            PlayerProfile profile = found.map(record -> Bukkit.createProfile(record.id(), record.name())).orElse(null);
            if (profile == null) {
                plugin.messages().send(staff, "<icon:warning>No player named <accent>{name}<gray> has joined.", "name", target);
                return;
            }
            if (ClassCCheck.matches(profile.getId())) {
                plugin.messages().send(staff, "<icon:lock><accent>{name}<gray> is Class C. That ban can't be lifted.", "name", profile.getName());
                return;
            }
            boolean banned = bans.isBanned(profile);
            bans.pardon(profile);
            finishUnban(staff, profile.getName(), banned);
        });
    }

    public int purge(CommandSender staff, List<Session> targets, boolean ban) {
        int removed = 0;
        for (Session session : targets) {
            Player player = Bukkit.getPlayer(session.id());
            if (player == null) {
                continue;
            }
            if (ban) {
                BanList<PlayerProfile> bans = Bukkit.getBanList(BanListType.PROFILE);
                bans.addBan(Bukkit.createProfile(session.id(), session.name()), "Bot account", (Instant) null, staff.getName());
                kickBanned(player, "Bot account", null);
            } else {
                player.kick(plugin.messages().get("kick.kicked", "reason", "Clearing out new accounts, please join again later"));
            }
            removed++;
        }
        plugin.store().log(ban ? Incident.Kind.BAN : Incident.Kind.KICK, removed + " new players", "Purge (" + staff.getName() + ")");
        plugin.messages().send(staff, "<icon:purge>Removed <accent>{count}<gray> new players.", "count", removed);
        return removed;
    }

    private void finishUnban(CommandSender staff, String target, boolean removed) {
        if (removed) {
            plugin.store().log(Incident.Kind.UNBAN, target, staff.getName());
            plugin.messages().send(staff, "<icon:confirm>Unbanned <accent>{name}<gray>.", "name", target);
        } else {
            plugin.messages().send(staff, "<icon:warning><accent>{name}<gray> isn't banned.", "name", target);
        }
    }

    private boolean refused(CommandSender staff, PlayerRecord target) {
        Player player = Bukkit.getPlayer(target.id());
        if (staff instanceof Player self && self.getUniqueId().equals(target.id())) {
            plugin.messages().send(staff, "<icon:warning>You can't do that to yourself.");
            return true;
        }
        if (staff instanceof Player && (player != null && player.hasPermission(NotBot.ADMIN) || Bukkit.getOfflinePlayer(target.id()).isOp())) {
            plugin.messages().send(staff, "<icon:warning><accent>{name}<gray> is staff. Use the console for that.", "name", target.name());
            return true;
        }
        return false;
    }

    private void kickBanned(Player player, String reason, Duration length) {
        if (player != null) {
            player.kick(plugin.messages().get("kick.banned", "reason", reason, "length", length(length)));
        }
    }

    private String address(Player player) {
        Session session = plugin.joins().session(player.getUniqueId());
        return session == null ? "" : session.address();
    }

    private static Instant expiry(Duration length) {
        return length == null ? null : Instant.now().plus(length);
    }

    private static String length(Duration length) {
        return length == null ? "permanent" : Durations.format(length.toSeconds());
    }

    private static String detail(CommandSender staff, String reason, Duration length) {
        return reason + " · " + length(length) + " (" + staff.getName() + ")";
    }
}
