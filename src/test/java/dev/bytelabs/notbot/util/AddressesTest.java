package dev.bytelabs.notbot.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AddressesTest {

    @Test
    void neverResolvesHostNames() {
        assertNull(Addresses.parse("localhost"));
        assertNull(Addresses.parse("play.example.com"));
        assertNull(Addresses.parse("999.1.1.1"));
    }

    @Test
    void knowsLocalAddresses() {
        assertTrue(Addresses.isLocal("127.0.0.1"));
        assertTrue(Addresses.isLocal("172.18.0.1"));
        assertTrue(Addresses.isLocal("fd00::1"));
        assertFalse(Addresses.isLocal("8.8.8.8"));
        assertFalse(Addresses.isLocal("2001:4860:4860::8888"));
    }

    @Test
    void groupsIpv6BySubnet() {
        assertEquals(Addresses.group("2001:db8:1:2::1"), Addresses.group("2001:db8:1:2:ffff::9"));
        assertNotEquals(Addresses.group("2001:db8:1:2::1"), Addresses.group("2001:db8:1:3::1"));
        assertEquals("8.8.8.8", Addresses.group("8.8.8.8"));
    }

    @Test
    void masksTheEnd() {
        assertEquals("81.12.•••.•••", Addresses.mask("81.12.33.44"));
        assertFalse(Addresses.mask("2001:db8::1").contains("db8"));
    }
}
