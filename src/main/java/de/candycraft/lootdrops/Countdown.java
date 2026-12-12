package de.candycraft.lootdrops;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Kleiner Countdown (nur eine schmale Leiste oben) in den letzten Sekunden vor jeder vollen Stunde. */
final class Countdown {

    private final CandyDrops plugin;
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private int lastSecs = -1;
    private boolean active;

    Countdown(CandyDrops plugin) {
        this.plugin = plugin;
    }

    void update(int slot, int secs) {
        Component bar = Ui.glyph(Ui.CD_HEAD).append(Component.text(" "))
                .append(Ui.digits(secs)).append(Component.text(" "))
                .append(Ui.glyph(Ui.CD_SEK));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendActionBar(bar);
        }
        active = true;

        if (lastSecs != secs) {
            boolean first = lastSecs == -1;
            lastSecs = secs;
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (first && secs > 5) {
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.6f, 1.2f);
                } else if (secs <= 5) {
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.5f, 0.8f + (5 - secs) * 0.15f);
                }
            }
        }
    }

    void stop() {
        if (active) {
            for (Player p : Bukkit.getOnlinePlayers()) p.sendActionBar(Component.empty());
            active = false;
        }
        lastSecs = -1;
    }

    void remove(Player p) {
        // nichts noetig (Actionbar verschwindet von selbst)
    }
}
