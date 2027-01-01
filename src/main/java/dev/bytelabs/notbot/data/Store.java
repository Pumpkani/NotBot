package dev.bytelabs.notbot.data;

import dev.bytelabs.notbot.lookup.NetworkInfo;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

public final class Store implements AutoCloseable {

    private static final int LIST_LIMIT = 200;

    private final Logger logger;
    private final Connection connection;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "NotBot Storage");
        thread.setDaemon(true);
        return thread;
    });

    public Store(File file, Logger logger) throws SQLException {
        this.logger = logger;
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.getPath());
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode = WAL");
            statement.execute("PRAGMA synchronous = NORMAL");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS players (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL COLLATE NOCASE,
                    first_seen INTEGER NOT NULL,
                    last_seen INTEGER NOT NULL,
                    joins INTEGER NOT NULL,
                    playtime INTEGER NOT NULL,
                    address TEXT NOT NULL,
                    trusted INTEGER NOT NULL,
                    verified INTEGER NOT NULL
                )""");
            statement.execute("CREATE INDEX IF NOT EXISTS players_name ON players (name)");
            statement.execute("CREATE INDEX IF NOT EXISTS players_last_seen ON players (last_seen)");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS addresses (
                    address TEXT NOT NULL,
                    player TEXT NOT NULL,
                    last_seen INTEGER NOT NULL,
                    PRIMARY KEY (address, player)
                )""");
            statement.execute("CREATE INDEX IF NOT EXISTS addresses_player ON addresses (player)");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS networks (
                    address TEXT PRIMARY KEY,
                    country TEXT NOT NULL,
                    country_code TEXT NOT NULL,
                    city TEXT NOT NULL,
                    provider TEXT NOT NULL,
                    type TEXT NOT NULL,
                    proxy INTEGER NOT NULL,
                    fetched INTEGER NOT NULL
                )""");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS incidents (
                    at INTEGER NOT NULL,
                    kind TEXT NOT NULL,
                    subject TEXT NOT NULL,
                    detail TEXT NOT NULL
                )""");
            statement.execute("CREATE INDEX IF NOT EXISTS incidents_at ON incidents (at)");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS bots (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    reason TEXT NOT NULL,
                    at INTEGER NOT NULL
                )""");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS mutes (
                    id TEXT PRIMARY KEY,
                    until INTEGER NOT NULL,
                    reason TEXT NOT NULL
                )""");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS warnings (
                    player TEXT NOT NULL,
                    at INTEGER NOT NULL,
                    reason TEXT NOT NULL
                )""");
            statement.execute("CREATE INDEX IF NOT EXISTS warnings_player ON warnings (player)");
            statement.execute("""
                CREATE TABLE IF NOT EXISTS failures (
                    player TEXT NOT NULL,
                    address TEXT NOT NULL,
                    at INTEGER NOT NULL
                )""");
            statement.execute("CREATE INDEX IF NOT EXISTS failures_player ON failures (player)");
            statement.execute("CREATE INDEX IF NOT EXISTS failures_address ON failures (address)");
        }
    }

    public CompletableFuture<Optional<PlayerRecord>> player(UUID id) {
        return query("SELECT * FROM players WHERE id = ?", Store::readPlayer, id.toString()).thenApply(Store::first);
    }

    public CompletableFuture<Optional<PlayerRecord>> player(String name) {
        return query("SELECT * FROM players WHERE name = ? ORDER BY last_seen DESC LIMIT 1", Store::readPlayer, name)
            .thenApply(Store::first);
    }

    public CompletableFuture<List<PlayerRecord>> recent() {
        return query("SELECT * FROM players ORDER BY last_seen DESC LIMIT " + LIST_LIMIT, Store::readPlayer);
    }

    public CompletableFuture<List<PlayerRecord>> onAddress(String address) {
        return query("""
            SELECT players.* FROM addresses JOIN players ON players.id = addresses.player
            WHERE addresses.address = ? ORDER BY addresses.last_seen DESC LIMIT\s""" + LIST_LIMIT, Store::readPlayer, address);
    }

    public CompletableFuture<List<PlayerRecord>> related(UUID id) {
        return query("""
            SELECT * FROM players WHERE id != ? AND id IN (
                SELECT other.player FROM addresses own JOIN addresses other ON other.address = own.address WHERE own.player = ?
            ) ORDER BY last_seen DESC LIMIT\s""" + LIST_LIMIT, Store::readPlayer, id.toString(), id.toString());
    }

    public CompletableFuture<Integer> countPlayers() {
        return query("SELECT COUNT(*) FROM players", row -> row.getInt(1)).thenApply(rows -> rows.isEmpty() ? 0 : rows.getFirst());
    }

    public CompletableFuture<List<Incident>> incidents() {
        return query("SELECT * FROM incidents ORDER BY at DESC LIMIT " + LIST_LIMIT, row -> new Incident(row.getLong("at"),
            Incident.Kind.valueOf(row.getString("kind")), row.getString("subject"), row.getString("detail")));
    }

    public CompletableFuture<Optional<NetworkInfo>> network(String address, int maxDays) {
        long oldest = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(maxDays);
        return query("SELECT * FROM networks WHERE address = ? AND fetched > ?", row -> new NetworkInfo(row.getString("country"),
            row.getString("country_code"), row.getString("city"), row.getString("provider"), row.getString("type"),
            row.getBoolean("proxy")), address, oldest).thenApply(Store::first);
    }

    public CompletableFuture<Boolean> sharesAddress(UUID id, Collection<UUID> others) {
        String marks = String.join(", ", Collections.nCopies(others.size(), "?"));
        Object[] values = Stream.concat(Stream.of(id), others.stream()).map(UUID::toString).toArray();
        return query("SELECT 1 FROM addresses own JOIN addresses other ON other.address = own.address WHERE own.player = ? AND other.player IN ("
            + marks + ") LIMIT 1", row -> true, values).thenApply(rows -> !rows.isEmpty());
    }

    public CompletableFuture<List<BotMark>> bots() {
        return query("SELECT * FROM bots", row -> new BotMark(UUID.fromString(row.getString("id")), row.getString("name"),
            row.getString("reason"), row.getLong("at"), false));
    }

    public void saveBot(BotMark mark) {
        update("INSERT OR REPLACE INTO bots (id, name, reason, at) VALUES (?, ?, ?, ?)", mark.id().toString(), mark.name(), mark.reason(), mark.at());
    }

    public void removeBot(UUID id) {
        update("DELETE FROM bots WHERE id = ?", id.toString());
    }

    public CompletableFuture<List<Mute>> mutes() {
        return query("SELECT * FROM mutes", row -> new Mute(UUID.fromString(row.getString("id")), row.getLong("until"), row.getString("reason")));
    }

    public void saveMute(Mute mute) {
        update("INSERT OR REPLACE INTO mutes (id, until, reason) VALUES (?, ?, ?)", mute.id().toString(), mute.until(), mute.reason());
    }

    public void removeMute(UUID id) {
        update("DELETE FROM mutes WHERE id = ?", id.toString());
    }

    public void warn(UUID id, String reason) {
        update("INSERT INTO warnings (player, at, reason) VALUES (?, ?, ?)", id.toString(), System.currentTimeMillis(), reason);
    }

    public CompletableFuture<Integer> countWarnings(UUID id) {
        return query("SELECT COUNT(*) FROM warnings WHERE player = ?", row -> row.getInt(1), id.toString()).thenApply(List::getFirst);
    }

    public void checkFailed(UUID id, String address) {
        update("INSERT INTO failures (player, address, at) VALUES (?, ?, ?)", id.toString(), address, System.currentTimeMillis());
    }

    public CompletableFuture<List<CheckFailure>> checkFailures(UUID id, String address, long since) {
        return query("SELECT player, at FROM failures WHERE (player = ? OR address != '' AND address = ?) AND at > ? ORDER BY at DESC",
            row -> new CheckFailure(UUID.fromString(row.getString("player")), row.getLong("at")), id.toString(), address, since);
    }

    public void save(PlayerRecord player) {
        update("""
            INSERT INTO players (id, name, first_seen, last_seen, joins, playtime, address, trusted, verified)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (id) DO UPDATE SET name = excluded.name, last_seen = excluded.last_seen, joins = excluded.joins,
                playtime = excluded.playtime, address = excluded.address, trusted = excluded.trusted, verified = excluded.verified""",
            player.id().toString(), player.name(), player.firstSeen(), player.lastSeen(), player.joins(), player.playtime(),
            player.address(), player.trusted(), player.verified());
    }

    public void saveAddress(UUID player, String address) {
        update("INSERT OR REPLACE INTO addresses (address, player, last_seen) VALUES (?, ?, ?)",
            address, player.toString(), System.currentTimeMillis());
    }

    public void saveNetwork(String address, NetworkInfo info) {
        update("""
            INSERT OR REPLACE INTO networks (address, country, country_code, city, provider, type, proxy, fetched)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)""", address, info.country(), info.countryCode(), info.city(), info.provider(),
            info.type(), info.proxy(), System.currentTimeMillis());
    }

    public void log(Incident.Kind kind, String subject, String detail) {
        update("INSERT INTO incidents (at, kind, subject, detail) VALUES (?, ?, ?, ?)",
            System.currentTimeMillis(), kind.name(), subject, detail);
    }

    public void prune(int logDays, int networkDays) {
        long now = System.currentTimeMillis();
        update("DELETE FROM incidents WHERE at < ?", now - TimeUnit.DAYS.toMillis(logDays));
        update("DELETE FROM failures WHERE at < ?", now - TimeUnit.DAYS.toMillis(1));
        update("DELETE FROM networks WHERE fetched < ?", now - TimeUnit.DAYS.toMillis(networkDays));
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                logger.warning("Storage took too long to finish, some changes may be lost");
            }
            connection.close();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Could not close the database", e);
        }
    }

    private <T> CompletableFuture<List<T>> query(String sql, Reader<T> reader, Object... values) {
        return CompletableFuture.supplyAsync(() -> {
            try (PreparedStatement statement = prepare(sql, values); ResultSet rows = statement.executeQuery()) {
                List<T> results = new ArrayList<>();
                while (rows.next()) {
                    results.add(reader.read(rows));
                }
                return results;
            } catch (SQLException e) {
                throw new IllegalStateException("Database query failed", e);
            }
        }, executor);
    }

    private void update(String sql, Object... values) {
        executor.execute(() -> {
            try (PreparedStatement statement = prepare(sql, values)) {
                statement.executeUpdate();
            } catch (SQLException e) {
                logger.log(Level.SEVERE, "Database update failed", e);
            }
        });
    }

    private PreparedStatement prepare(String sql, Object... values) throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql);
        for (int i = 0; i < values.length; i++) {
            statement.setObject(i + 1, values[i]);
        }
        return statement;
    }

    private static PlayerRecord readPlayer(ResultSet row) throws SQLException {
        return new PlayerRecord(UUID.fromString(row.getString("id")), row.getString("name"), row.getLong("first_seen"),
            row.getLong("last_seen"), row.getInt("joins"), row.getLong("playtime"), row.getString("address"),
            row.getBoolean("trusted"), row.getBoolean("verified"));
    }

    private static <T> Optional<T> first(List<T> rows) {
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    private interface Reader<T> {
        T read(ResultSet row) throws SQLException;
    }
}
