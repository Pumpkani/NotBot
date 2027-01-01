package dev.bytelabs.notbot.guard;

import dev.bytelabs.notbot.data.BotMark;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotListTest {

    private static final String GOOD = "11111111-2222-4333-8444-555555555555";

    @Test
    void readsAccounts() {
        Map<UUID, BotMark> marks = BotList.parse(list(account(GOOD, "Bot_1")));
        assertEquals("Bot_1", marks.get(UUID.fromString(GOOD)).name());
        assertTrue(marks.get(UUID.fromString(GOOD)).shared());
    }

    @Test
    void skipsBrokenEntries() {
        String offline = account("11111111-2222-3333-8444-555555555555", "Cracked");
        assertEquals(1, BotList.parse(list("{}", "5", account("nope", "Bot"), account(GOOD.replace('5', '6'), "<red>"), offline,
            account(GOOD, "Bot_1"))).size());
    }

    @Test
    void labelsIgnoreNamespaces() {
        assertEquals("msg", Mutes.label("/minecraft:MSG Steve hi"));
        assertEquals("w", Mutes.label("/w Steve hi"));
    }

    private static String list(String... accounts) {
        return "{\"accounts\": [" + String.join(",", accounts) + "]}";
    }

    private static String account(String id, String name) {
        return "{\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"reason\":\"Risk score of 90\",\"marked\":\"2026-12-31\"}";
    }
}
