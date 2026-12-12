package de.candycraft.lootdrops;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.time.ZonedDateTime;

/** Join-Animation: Der Weihnachtsmann hat Geschenke verloren (Banner aus dem Resource Pack). */
final class JoinAnimation {

    private static final int TOTAL_TICKS = 300;
    private static final TextColor PURPLE = TextColor.color(0xE060FF);
    private static final TextColor GREEN = TextColor.color(0x55FF55);

    private final CandyDrops plugin;

    JoinAnimation(CandyDrops plugin) {
        this.plugin = plugin;
    }

    /** fancy = Resource Pack geladen -> Banner-Bilder; sonst einfache Texte. */
    void play(Player p, boolean fancy) {
        // Glockenspiel (Jingle-Bells-Anfang)
        int[] ticks = {0, 4, 8, 16, 20, 24, 32, 36, 40, 44, 48};
        int[] notes = {10, 10, 10, 10, 10, 10, 10, 13, 6, 8, 10};
        for (int i = 0; i < ticks.length; i++) {
            final float pitch = (float) Math.pow(2.0, (notes[i] - 12) / 12.0);
            later(p, ticks[i], () -> p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, pitch));
        }

        // 1) Der Weihnachtsmann hat Geschenke verloren!
        later(p, 0, () -> title(p,
                fancy ? Ui.glyph(Ui.SANTA)
                        : Component.text("Der Weihnachtsmann", NamedTextColor.RED, TextDecoration.BOLD),
                fancy ? Component.empty()
                        : Component.text("hat Geschenke verloren!", NamedTextColor.WHITE, TextDecoration.BOLD), 62));

        // 2) Heute in jeder vollen Stunde ein LootDrop von 10 bis 22 Uhr!
        later(p, 72, () -> {
            title(p,
                    fancy ? Ui.glyph(Ui.HOURLY)
                            : Component.text("Heute in jeder ", NamedTextColor.WHITE, TextDecoration.BOLD)
                            .append(Component.text("vollen Stunde", NamedTextColor.GOLD, TextDecoration.BOLD)),
                    fancy ? Component.empty()
                            : Component.text("ein ", NamedTextColor.WHITE)
                            .append(Component.text("LootDrop", PURPLE, TextDecoration.BOLD))
                            .append(Component.text(" von ", NamedTextColor.WHITE))
                            .append(Component.text(plugin.firstHour() + " bis " + plugin.lastHour() + " Uhr!",
                                    GREEN, TextDecoration.BOLD)), 62);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
        });

        // 3) Naechster LootDrop: in X Minuten (um HH:00 Uhr)
        later(p, 144, () -> {
            title(p,
                    fancy ? Ui.glyph(Ui.NEXT)
                            : Component.text("Nächster LootDrop:", NamedTextColor.WHITE, TextDecoration.BOLD),
                    nextDropText(), 62);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
        });

        // 4) Viel Spass auf CandyCraft!
        later(p, 216, () -> title(p,
                fancy ? Ui.glyph(Ui.FUN)
                        : Component.text("Viel Spaß auf ", NamedTextColor.WHITE, TextDecoration.BOLD)
                        .append(Component.text("Candy", NamedTextColor.RED, TextDecoration.BOLD))
                        .append(Component.text("Craft!", NamedTextColor.WHITE, TextDecoration.BOLD)),
                Component.empty(), 62));

        // Schnee + rot/weisse Zuckerstangen-Spirale um den Spieler
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline() || t > TOTAL_TICKS) {
                    cancel();
                    return;
                }
                Location base = p.getLocation();
                double ang = t * 0.35;
                double h = (t % 40) / 40.0 * 2.3;
                for (int k = 0; k < 2; k++) {
                    double a = ang + k * Math.PI;
                    Location l = base.clone().add(Math.cos(a) * 1.2, h, Math.sin(a) * 1.2);
                    Color c = (k == 0) ? Color.RED : Color.WHITE;
                    p.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(c, 1.4f));
                }
                p.spawnParticle(Particle.SNOWFLAKE, base.clone().add(0, 2.8, 0), 4, 1.6, 0.3, 1.6, 0.01);
                t += 2;
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    private Component nextDropText() {
        ZonedDateTime now = plugin.now();
        int next = plugin.nextSlot(now);
        DropManager.Drop d = plugin.drops().active();
        if (d != null && !d.opened) {
            return Component.text("Ein LootDrop wartet gerade – folge dem roten Strahl!", NamedTextColor.GOLD,
                    TextDecoration.BOLD);
        }
        if (next < 0) {
            return Component.text("Heute folgen keine weiteren LootDrops", NamedTextColor.GRAY);
        }
        long min = Math.max(1, (long) Math.ceil(Duration.between(now, plugin.slotTime(next)).toSeconds() / 60.0));
        return Component.text("in ", NamedTextColor.WHITE, TextDecoration.BOLD)
                .append(Component.text(Util.duration(min), NamedTextColor.GOLD, TextDecoration.BOLD))
                .append(Component.text("  (um " + Util.hour(next) + " Uhr)", NamedTextColor.GRAY, TextDecoration.BOLD));
    }

    private void title(Player p, Component main, Component sub, int stayTicks) {
        p.showTitle(Title.title(main, sub, Title.Times.times(
                Duration.ofMillis(350), Duration.ofMillis(stayTicks * 50L), Duration.ofMillis(350))));
    }

    private void later(Player p, int delay, Runnable r) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) r.run();
        }, Math.max(1, delay));
    }
}
