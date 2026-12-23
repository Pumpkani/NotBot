package dev.bytelabs.notbot.ui.screen;

import dev.bytelabs.notbot.NotBot;

public final class Screens {

    private final DashboardScreen dashboard;
    private final OverviewScreen overview;
    private final PunishScreen punish;
    private final ListScreens lists;
    private final SettingsScreen settings;
    private final PurgeScreen purge;
    private final AboutScreen about;

    public Screens(NotBot plugin) {
        dashboard = new DashboardScreen(plugin);
        overview = new OverviewScreen(plugin);
        punish = new PunishScreen(plugin);
        lists = new ListScreens(plugin);
        settings = new SettingsScreen(plugin);
        purge = new PurgeScreen(plugin);
        about = new AboutScreen(plugin);
    }

    public DashboardScreen dashboard() {
        return dashboard;
    }

    public OverviewScreen overview() {
        return overview;
    }

    public PunishScreen punish() {
        return punish;
    }

    public ListScreens lists() {
        return lists;
    }

    public SettingsScreen settings() {
        return settings;
    }

    public PurgeScreen purge() {
        return purge;
    }

    public AboutScreen about() {
        return about;
    }
}
