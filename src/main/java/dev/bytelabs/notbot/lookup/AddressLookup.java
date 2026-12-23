package dev.bytelabs.notbot.lookup;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.Settings;
import dev.bytelabs.notbot.util.Addresses;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public final class AddressLookup {

    private static final Duration TIMEOUT = Duration.ofSeconds(4);

    private final NotBot plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final Map<String, CompletableFuture<Optional<NetworkInfo>>> running = new ConcurrentHashMap<>();
    private volatile long pausedUntil;

    public AddressLookup(NotBot plugin) {
        this.plugin = plugin;
    }

    public CompletableFuture<Optional<NetworkInfo>> find(String address) {
        if (!plugin.settings().lookup() || Addresses.isLocal(address)) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        CompletableFuture<Optional<NetworkInfo>> created = new CompletableFuture<>();
        CompletableFuture<Optional<NetworkInfo>> existing = running.putIfAbsent(address, created);
        if (existing != null) {
            return existing;
        }
        plugin.store().network(address, plugin.settings().lookupCacheDays())
            .thenCompose(cached -> cached.isPresent() ? CompletableFuture.completedFuture(cached) : request(address))
            .whenComplete((result, error) -> {
                running.remove(address);
                if (error != null) {
                    plugin.getLogger().warning("Address lookup failed: " + error.getMessage());
                }
                created.complete(error == null ? result : Optional.empty());
            });
        return created;
    }

    private CompletableFuture<Optional<NetworkInfo>> request(String address) {
        if (System.currentTimeMillis() < pausedUntil) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        Settings settings = plugin.settings();
        String key = settings.lookupKey().isBlank() ? ""
            : "&key=" + URLEncoder.encode(settings.lookupKey().strip(), StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://proxycheck.io/v2/" + address + "?vpn=1&asn=1" + key))
            .timeout(TIMEOUT).build();
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
            .thenApply(response -> parse(address, response.body()));
    }

    private Optional<NetworkInfo> parse(String address, String body) {
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        String status = string(root, "status");
        if (status.equals("denied") || status.equals("error")) {
            pausedUntil = System.currentTimeMillis() + Duration.ofMinutes(10).toMillis();
            plugin.getLogger().warning("proxycheck.io: " + string(root, "message") + " (lookups paused for 10 minutes)");
            return Optional.empty();
        }
        if (!root.has(address) || !root.get(address).isJsonObject()) {
            return Optional.empty();
        }
        JsonObject data = root.getAsJsonObject(address);
        NetworkInfo info = new NetworkInfo(string(data, "country"), string(data, "isocode"), string(data, "city"),
            string(data, "provider"), string(data, "type"), string(data, "proxy").equals("yes"));
        plugin.store().saveNetwork(address, info);
        return Optional.of(info);
    }

    private static String string(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : "";
    }
}
