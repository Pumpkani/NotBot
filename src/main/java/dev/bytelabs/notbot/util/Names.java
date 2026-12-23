package dev.bytelabs.notbot.util;

import java.util.Collection;
import java.util.Locale;

public final class Names {

    private Names() {
    }

    public static int similar(String name, Collection<String> others) {
        String stem = stem(name);
        String shape = shape(name);
        int count = 0;
        for (String other : others) {
            if (other.equalsIgnoreCase(name)) {
                continue;
            }
            if (stem.length() >= 3 && stem.equals(stem(other)) || digits(name) >= 3 && shape.equals(shape(other))) {
                count++;
            }
        }
        return count;
    }

    static String stem(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[\\d_]+$", "").replaceAll("^[\\d_]+", "");
    }

    static String shape(String name) {
        StringBuilder shape = new StringBuilder(name.length());
        for (char c : name.toCharArray()) {
            shape.append(Character.isDigit(c) ? '0' : Character.isUpperCase(c) ? 'A' : Character.isLowerCase(c) ? 'a' : c);
        }
        return shape.toString();
    }

    private static long digits(String name) {
        return name.chars().filter(Character::isDigit).count();
    }
}
