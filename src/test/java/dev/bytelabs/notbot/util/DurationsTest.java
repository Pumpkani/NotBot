package dev.bytelabs.notbot.util;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DurationsTest {

    @Test
    void parsesCombinedLengths() {
        assertEquals(Duration.ofMinutes(90), Durations.parse("1h30m"));
        assertEquals(Duration.ofDays(14), Durations.parse("2W"));
    }

    @Test
    void rejectsAnythingElse() {
        assertNull(Durations.parse(""));
        assertNull(Durations.parse("0m"));
        assertNull(Durations.parse("10"));
        assertNull(Durations.parse("griefing"));
        assertNull(Durations.parse("1h later"));
    }

    @Test
    void formatsTheTwoLargestUnits() {
        assertEquals("45s", Durations.format(45));
        assertEquals("1h", Durations.format(3600));
        assertEquals("2d 3h", Durations.format(2 * 86400 + 3 * 3600 + 59));
    }
}
