package dev.bytelabs.notbot.util;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.regex.Pattern;

public final class Addresses {

    private static final Pattern IPV4 = Pattern.compile("(\\d{1,3})(\\.\\d{1,3}){3}");
    private static final Pattern IPV6 = Pattern.compile("[0-9a-fA-F:.]*:[0-9a-fA-F:.]*");

    private Addresses() {
    }

    public static InetAddress parse(String text) {
        if (!IPV4.matcher(text).matches() && !IPV6.matcher(text).matches()) {
            return null;
        }
        try {
            return InetAddress.getByName(text);
        } catch (UnknownHostException e) {
            return null;
        }
    }

    public static String text(InetAddress address) {
        String host = address.getHostAddress();
        int scope = host.indexOf('%');
        return scope < 0 ? host : host.substring(0, scope);
    }

    public static boolean isLocal(String address) {
        InetAddress parsed = parse(address);
        if (parsed == null) {
            return true;
        }
        return parsed.isLoopbackAddress() || parsed.isSiteLocalAddress() || parsed.isLinkLocalAddress()
            || parsed.isAnyLocalAddress() || parsed instanceof Inet6Address && (parsed.getAddress()[0] & 0xfe) == 0xfc;
    }

    public static String group(String address) {
        InetAddress parsed = parse(address);
        if (!(parsed instanceof Inet6Address)) {
            return address;
        }
        byte[] bytes = parsed.getAddress();
        StringBuilder prefix = new StringBuilder();
        for (int i = 0; i < 8; i += 2) {
            prefix.append(Integer.toHexString((bytes[i] & 0xff) << 8 | bytes[i + 1] & 0xff)).append(':');
        }
        return prefix.append(":/64").toString();
    }

    public static String mask(String address) {
        if (address.contains(":")) {
            return address.substring(0, address.indexOf(':')) + ":••••";
        }
        String[] parts = address.split("\\.");
        return parts.length == 4 ? parts[0] + "." + parts[1] + ".•••.•••" : address;
    }

    public static boolean isRawHost(String host) {
        return host != null && parse(host) != null;
    }

    public static boolean behindProxy() {
        YamlConfiguration spigot = YamlConfiguration.loadConfiguration(new File("spigot.yml"));
        YamlConfiguration paper = YamlConfiguration.loadConfiguration(new File("config", "paper-global.yml"));
        return spigot.getBoolean("settings.bungeecord") || paper.getBoolean("proxies.velocity.enabled");
    }
}
