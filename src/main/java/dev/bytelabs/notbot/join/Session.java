package dev.bytelabs.notbot.join;

import dev.bytelabs.notbot.data.PlayerRecord;
import dev.bytelabs.notbot.guard.HumanCheck;
import dev.bytelabs.notbot.lookup.NetworkInfo;

import java.util.UUID;

public final class Session {

    private final UUID id;
    private final String name;
    private final String address;
    private final String host;
    private final long joinedAt = System.currentTimeMillis();
    private final boolean firstJoin;
    private final boolean burst;
    private final boolean pinged;
    private final int similarNames;
    private final int recentJoins;

    private PlayerRecord record;
    private volatile NetworkInfo network;
    private Risk risk = Risk.UNKNOWN;
    private HumanCheck.State check;
    private volatile int related;
    private volatile boolean nearBlacklist;
    private volatile int messages;
    private int commands;
    private boolean moved;
    private boolean looked;
    private boolean analysed;

    Session(PlayerRecord record, String host, boolean firstJoin, boolean burst, boolean pinged, int similarNames, int recentJoins) {
        this.id = record.id();
        this.name = record.name();
        this.address = record.address();
        this.record = record;
        this.host = host;
        this.firstJoin = firstJoin;
        this.burst = burst;
        this.pinged = pinged;
        this.similarNames = similarNames;
        this.recentJoins = recentJoins;
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String address() {
        return address;
    }

    public String host() {
        return host;
    }

    public boolean firstJoin() {
        return firstJoin;
    }

    public boolean burst() {
        return burst;
    }

    public boolean pinged() {
        return pinged;
    }

    public int similarNames() {
        return similarNames;
    }

    public int recentJoins() {
        return recentJoins;
    }

    public long seconds() {
        return (System.currentTimeMillis() - joinedAt) / 1000;
    }

    public PlayerRecord record() {
        return record;
    }

    public void record(PlayerRecord record) {
        this.record = record;
    }

    public NetworkInfo network() {
        return network;
    }

    public void network(NetworkInfo network) {
        this.network = network;
    }

    public Risk risk() {
        return risk;
    }

    public void risk(Risk risk) {
        this.risk = risk;
    }

    public HumanCheck.State check() {
        return check;
    }

    public void check(HumanCheck.State check) {
        this.check = check;
    }

    public int related() {
        return related;
    }

    public void related(int related) {
        this.related = related;
    }

    public boolean nearBlacklist() {
        return nearBlacklist;
    }

    public void nearBlacklist(boolean nearBlacklist) {
        this.nearBlacklist = nearBlacklist;
    }

    public int messages() {
        return messages;
    }

    public void countMessage() {
        messages++;
    }

    public int commands() {
        return commands;
    }

    public void countCommand() {
        commands++;
    }

    public boolean moved() {
        return moved;
    }

    public void markMoved() {
        moved = true;
    }

    public boolean looked() {
        return looked;
    }

    public void markLooked() {
        looked = true;
    }

    public boolean analysed() {
        return analysed;
    }

    public void markAnalysed() {
        analysed = true;
    }
}
