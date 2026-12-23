package dev.bytelabs.notbot.text;

import net.kyori.adventure.text.format.TextColor;

public final class Theme {

    public static final TextColor MAIN = TextColor.color(0xE61C3D);
    public static final TextColor GRAY = TextColor.color(0xC0C7D1);
    public static final TextColor ACCENT = TextColor.color(0xFFA8B5);
    public static final TextColor DIM = TextColor.color(0x9BA3AF);
    public static final TextColor GOOD = TextColor.color(0x7BE07B);
    public static final TextColor WARN = TextColor.color(0xFFD378);
    public static final TextColor HIGH = TextColor.color(0xFF8F4F);

    private static final String LETTERS = "abcdefghijklmnopqrstuvwxyz";
    private static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘqʀꜱᴛᴜᴠᴡxʏᴢ";

    private Theme() {
    }

    public static String smallCaps(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            int index = LETTERS.indexOf(Character.toLowerCase(c));
            out.append(index < 0 ? c : SMALL.charAt(index));
        }
        return out.toString();
    }
}
