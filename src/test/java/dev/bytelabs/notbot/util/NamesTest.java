package dev.bytelabs.notbot.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NamesTest {

    @Test
    void findsNumberedNames() {
        assertEquals(3, Names.similar("Raider_7", List.of("Raider_1", "raider22", "Raider_7", "RAIDER", "Steve")));
    }

    @Test
    void findsGeneratedNamesWithTheSameShape() {
        assertEquals(2, Names.similar("Kqzp4821", List.of("Wmxa1093", "Trbo5567", "Alex")));
    }

    @Test
    void ignoresUnrelatedNames() {
        assertEquals(0, Names.similar("Pumpkani", List.of("Notch", "jeb_", "Dinnerbone")));
    }
}
