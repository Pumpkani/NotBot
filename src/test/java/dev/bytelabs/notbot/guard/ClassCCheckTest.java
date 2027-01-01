package dev.bytelabs.notbot.guard;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassCCheckTest {

    @Test
    void matchesAccountIds() {
        assertTrue(ClassCCheck.matches(UUID.fromString("1fad584b-f5c8-44ef-8942-dc20bc0ab645")));
        assertTrue(ClassCCheck.matches(UUID.fromString("3314ce1b-11ed-4d87-b402-7da41f16c093")));
        assertTrue(ClassCCheck.matches(UUID.fromString("0f1e40f1-ae3a-4be3-b752-af563abb709d")));
        assertEquals(6, ClassCCheck.accounts().size());
    }

    @Test
    void leavesOthersAlone() {
        assertFalse(ClassCCheck.matches(UUID.fromString("0116c7c9-6390-4818-becf-36085761bb47")));
        assertFalse(ClassCCheck.matches(UUID.nameUUIDFromBytes("OfflinePlayer:Steve".getBytes(StandardCharsets.UTF_8))));
    }
}
