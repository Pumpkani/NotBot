package dev.bytelabs.notbot.text;

import org.bukkit.Material;

public enum Icon {
    ACCOUNTS("name_tag", Material.NAME_TAG),
    ADDRESS("recovery_compass_00", Material.RECOVERY_COMPASS),
    ALERT("bell", Material.BELL),
    ATTACK("tnt_minecart", Material.TNT_MINECART),
    BACK("arrow", Material.ARROW),
    BAN("mace", Material.MACE),
    BLOCKED("barrier", Material.BARRIER),
    BOT("zombie_spawn_egg", Material.ZOMBIE_SPAWN_EGG),
    BRAND("iron_pickaxe", Material.IRON_PICKAXE),
    CHAT("writable_book", Material.WRITABLE_BOOK),
    CHECK("ender_eye", Material.ENDER_EYE),
    CLOCK("clock_00", Material.CLOCK),
    CONFIRM("lime_dye", Material.LIME_DYE),
    DISCORD("amethyst_shard", Material.AMETHYST_SHARD),
    HELP("knowledge_book", Material.KNOWLEDGE_BOOK),
    HOST("oak_door", Material.OAK_DOOR),
    IP_BAN("netherite_axe", Material.NETHERITE_AXE),
    KICK("iron_boots", Material.IRON_BOOTS),
    LANGUAGE("written_book", Material.WRITTEN_BOOK),
    LOCATION("filled_map", Material.FILLED_MAP),
    LOCK("trial_key", Material.TRIAL_KEY),
    LOG("book", Material.BOOK),
    MOVEMENT("feather", Material.FEATHER),
    MUTE("honeycomb", Material.HONEYCOMB),
    NETWORK("lead", Material.LEAD),
    PAPER("paper", Material.PAPER),
    PING("repeater", Material.REPEATER),
    PURGE("lava_bucket", Material.LAVA_BUCKET),
    REFRESH("wind_charge", Material.WIND_CHARGE),
    RISK("redstone", Material.REDSTONE),
    SETTINGS("comparator", Material.COMPARATOR),
    SHIELD("totem_of_undying", Material.TOTEM_OF_UNDYING),
    SKIN("armor_stand", Material.ARMOR_STAND),
    STAR("nether_star", Material.NETHER_STAR),
    TELEPORT("ender_pearl", Material.ENDER_PEARL),
    VIEW("spyglass", Material.SPYGLASS),
    WARN("goat_horn", Material.GOAT_HORN),
    WARNING("fire_charge", Material.FIRE_CHARGE);

    private final String sprite;
    private final Material material;

    Icon(String sprite, Material material) {
        this.sprite = sprite;
        this.material = material;
    }

    public String sprite() {
        return sprite;
    }

    public Material material() {
        return material;
    }
}
