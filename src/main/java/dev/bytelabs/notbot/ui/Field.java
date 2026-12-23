package dev.bytelabs.notbot.ui;

import net.kyori.adventure.text.Component;

import java.util.Map;

public sealed interface Field {

    String key();

    Component label();

    String initial();

    record Input(String key, Component label, String initial, int maxLength) implements Field {
    }

    record Toggle(String key, Component label, boolean on) implements Field {
        @Override
        public String initial() {
            return String.valueOf(on);
        }
    }

    record Choice(String key, Component label, Map<String, String> options, String initial) implements Field {
    }
}
