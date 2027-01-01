package dev.bytelabs.notbot.guard;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.data.AccountClass;
import dev.bytelabs.notbot.data.BotMark;
import dev.bytelabs.notbot.data.Incident;
import dev.bytelabs.notbot.data.PlayerRecord;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public final class BotList implements Runnable {

    private static final String REPORTS = "https://github.com/Pumpkani/NotBot/issues/new";
    private static final Pattern NAME = Pattern.compile("\\w{1,16}");
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final int MAX_REASON = 80;

    private final NotBot plugin;
    private final Path cache;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final Map<UUID, BotMark> local = new ConcurrentHashMap<>();
    private volatile Map<UUID, BotMark> shared = Map.of();
    private boolean failed;

    public BotList(NotBot plugin) {
        this.plugin = plugin;
        this.cache = plugin.getDataFolder().toPath().resolve("shared-bots.json");
        plugin.store().bots().join().forEach(mark -> local.put(mark.id(), mark));
    }

    public Optional<BotMark> find(UUID id) {
        BotMark mark = local.get(id);
        if (mark == null && plugin.settings().sharedBots()) {
            mark = shared.get(id);
        }
        return Optional.ofNullable(mark);
    }

    public AccountClass classify(PlayerRecord record) {
        if (ClassCCheck.matches(record.id())) {
            return AccountClass.BLACKLISTED;
        }
        return !record.trusted() && find(record.id()).isPresent() ? AccountClass.BOT : AccountClass.NORMAL;
    }

    public BotMark mark(UUID id, String name, String reason) {
        BotMark mark = new BotMark(id, name, reason, System.currentTimeMillis(), false);
        local.put(id, mark);
        plugin.store().saveBot(mark);
        plugin.store().log(Incident.Kind.MARKED, name, reason);
        return mark;
    }

    public void clear(UUID id) {
        if (local.remove(id) != null) {
            plugin.store().removeBot(id);
        }
    }

    public Collection<BotMark> local() {
        return local.values();
    }

    public int sharedCount() {
        return plugin.settings().sharedBots() ? shared.size() : 0;
    }

    public static boolean reportable(BotMark mark) {
        return !mark.shared() && mark.id().version() == 4;
    }

    public String report(BotMark mark) {
        String body = "Account: " + mark.name() + "\nUUID: " + mark.id() + "\nReason: " + mark.reason() + "\nMarked: "
            + LocalDate.ofInstant(Instant.ofEpochMilli(mark.at()), ZoneOffset.UTC) + "\nNotBot: " + plugin.getDescription().getVersion();
        return REPORTS + "?title=" + encode("Bot: " + mark.name()) + "&body=" + encode(body);
    }

    @Override
    public synchronized void run() {
        if (!plugin.settings().sharedBots()) {
            return;
        }
        if (shared.isEmpty() && Files.exists(cache)) {
            try {
                shared = parse(Files.readString(cache));
            } catch (IOException | RuntimeException e) {
                plugin.getLogger().warning("Could not read the saved bot list: " + e.getMessage());
            }
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(plugin.settings().botListUrl())).timeout(TIMEOUT).build();
            HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            byte[] body;
            try (InputStream stream = response.body()) {
                body = stream.readNBytes(MAX_BYTES + 1);
            }
            if (response.statusCode() != 200 || body.length > MAX_BYTES) {
                throw new IOException(body.length > MAX_BYTES ? "the list is too big" : "status " + response.statusCode());
            }
            String text = new String(body, StandardCharsets.UTF_8);
            shared = parse(text);
            Files.writeString(cache, text);
            failed = false;
        } catch (IOException | RuntimeException e) {
            if (!failed) {
                plugin.getLogger().info("Could not load the shared bot list, trying again later (" + e.getMessage() + ")");
            }
            failed = true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static Map<UUID, BotMark> parse(String text) {
        JsonArray accounts = JsonParser.parseString(text).getAsJsonObject().getAsJsonArray("accounts");
        Map<UUID, BotMark> marks = new HashMap<>();
        for (JsonElement element : accounts) {
            try {
                JsonObject account = element.getAsJsonObject();
                UUID id = UUID.fromString(account.get("id").getAsString());
                String name = account.get("name").getAsString();
                String reason = account.get("reason").getAsString();
                long at = LocalDate.parse(account.get("marked").getAsString()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
                if (id.version() == 4 && NAME.matcher(name).matches()) {
                    marks.put(id, new BotMark(id, name, reason.substring(0, Math.min(reason.length(), MAX_REASON)), at, true));
                }
            } catch (RuntimeException ignored) {
                continue;
            }
        }
        return Map.copyOf(marks);
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
