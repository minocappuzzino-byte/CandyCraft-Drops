package de.candycraft.lootdrops;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

/** Bilder-Banner aus dem Resource Pack (eigene Schrift "candycraft:ui"). */
final class Ui {

    private Ui() {}

    static final Key FONT = Key.key("candycraft", "ui");

    static final String SANTA = "\uE000";
    static final String HOURLY = "\uE001";
    static final String NEXT = "\uE002";
    static final String FUN = "\uE003";
    static final String CLAIM = "\uE004";
    static final String HUD = "\uE005";
    static final String CD_HEAD = "\uE006";
    static final String CD_SEK = "\uE007";

    static Component glyph(String s) {
        return Component.text(s).font(FONT).color(NamedTextColor.WHITE)
                .decoration(TextDecoration.BOLD, false).decoration(TextDecoration.ITALIC, false);
    }

    static Component digits(int n) {
        StringBuilder sb = new StringBuilder();
        for (char c : String.valueOf(n).toCharArray()) sb.append((char) (0xE010 + (c - '0')));
        return glyph(sb.toString());
    }
}
