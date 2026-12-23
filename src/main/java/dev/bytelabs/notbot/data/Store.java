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
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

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
