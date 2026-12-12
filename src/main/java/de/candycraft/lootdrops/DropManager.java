package de.candycraft.lootdrops;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** Spawnt, bewegt, markiert und entfernt die Lootdrops. */
final class DropManager {

    static final String TAG = "candydrops_entity";

    static final class Drop {
        final int slot;
        final boolean test;
        final World world;
        final Block chest;
        final double baseX, baseZ;
        double currentY;
        ItemDisplay sprite;
        ItemDisplay crate;
        final List<Display> beam = new ArrayList<>();
        TextDisplay label;
        BukkitTask descent;
        BukkitTask timeout;
        boolean arrived, landed, opened;

        Drop(int slot, boolean test, Block chest) {
            this.slot = slot;
            this.test = test;
            this.world = chest.getWorld();
            this.chest = chest;
            this.baseX = chest.getX() + 0.5;
            this.baseZ = chest.getZ() + 0.5;
        }
    }

    private final CandyDrops plugin;
    private Drop active;
    private boolean pending;
    private Location lastGround;
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private BukkitTask markerTask;

    DropManager(CandyDrops plugin) {
        this.plugin = plugin;
    }

    Drop active() { return active; }

    // ------------------------------------------------------------------ Spawnen

    void spawn(int slot, boolean test) {
        if (pending) return;
        removeActive();
        if (!test) {
            plugin.data().spawned.add(slot);
            plugin.data().save();
        }
        pending = true;
        findGround(plugin.eventWorld(), 0, ground -> create(slot, test, ground));
    }

    private void findGround(World w, int attempt, Consumer<Block> done) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        boolean fallback = attempt >= 60;
        Location sp = w.getSpawnLocation();
        double radius = plugin.getConfig().getDouble("radius", 2000);
        double minDist = plugin.getConfig().getDouble("mindest-abstand", 400);

        double ang = rnd.nextDouble(Math.PI * 2);
        double r = fallback ? rnd.nextDouble(30, 120)
                : Math.max(150, Math.sqrt(rnd.nextDouble()) * radius);
        int x = sp.getBlockX() + (int) Math.round(Math.cos(ang) * r);
        int z = sp.getBlockZ() + (int) Math.round(Math.sin(ang) * r);

        if (!fallback) {
            if (!w.getWorldBorder().isInside(new Location(w, x, 64, z))) {
                findGround(w, attempt + 1, done);
                return;
            }
            if (lastGround != null && lastGround.getWorld() == w) {
                double dx = lastGround.getX() - x, dz = lastGround.getZ() - z;
                if (dx * dx + dz * dz < minDist * minDist) {
                    findGround(w, attempt + 1, done);
                    return;
                }
            }
        }

        w.getChunkAtAsync(x >> 4, z >> 4).thenAccept(chunk -> {
            int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            Block g = w.getBlockAt(x, y, z);
            if (!fallback && (g.isLiquid() || y <= w.getMinHeight() + 4)) {
                findGround(w, attempt + 1, done);
            } else {
                done.accept(g);
            }
        }).exceptionally(ex -> {
            pending = false;
            plugin.getLogger().warning("Drop-Position konnte nicht geladen werden: " + ex);
            return null;
        });
    }

    private void create(int slot, boolean test, Block ground) {
        pending = false;
        World w = ground.getWorld();
        Block chest = ground.getRelative(BlockFace.UP);
        Drop d = new Drop(slot, test, chest);
        active = d;
        lastGround = chest.getLocation();

        int cx = chest.getX() >> 4, cz = chest.getZ() >> 4;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                w.addPluginChunkTicket(cx + dx, cz + dz, plugin);

        if (!test) {
            DataStore ds = plugin.data();
            ds.activeSlot = slot;
            ds.activeOpened = false;
            ds.activeWorld = w.getName();
            ds.ax = chest.getX();
            ds.ay = chest.getY();
            ds.az = chest.getZ();
            ds.save();
        }

        double startHeight = plugin.getConfig().getDouble("starthoehe", 80);
        d.currentY = Math.min(chest.getY() + startHeight, w.getMaxHeight() - 16);

        buildBeam(d);
        buildFalling(d);
        announce(d);
        startDescent(d);
        ensureMarkerTask();

        long minutes = plugin.getConfig().getLong("despawn-nach-minuten", 300);
        d.timeout = Bukkit.getScheduler().runTaskLater(plugin, () -> expire(d), minutes * 60L * 20L);
    }

    // ------------------------------------------------------------------ Optik

    private static ItemStack model(String name) {
        ItemStack it = new ItemStack(Material.STICK);
        ItemMeta m = it.getItemMeta();
        m.setItemModel(NamespacedKey.fromString("candycraft:" + name));
        it.setItemMeta(m);
        return it;
    }

    private ItemDisplay itemDisplay(World w, double x, double y, double z, String model,
                                    float scale, float ty, Display.Billboard bb, int tele) {
        return w.spawn(new Location(w, x, y, z), ItemDisplay.class, e -> {
            e.setItemStack(model(model));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setBillboard(bb);
            e.setTransformation(new Transformation(new Vector3f(0f, ty, 0f), new AxisAngle4f(),
                    new Vector3f(scale, scale, scale), new AxisAngle4f()));
            e.setBrightness(new Display.Brightness(15, 15));
            e.setViewRange(4.0f);
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
            if (tele > 0) e.setTeleportDuration(tele);
        });
    }

    private BlockDisplay column(World w, double x, double y, double z, Material m, float width, float height) {
        return w.spawn(new Location(w, x, y, z), BlockDisplay.class, e -> {
            e.setBlock(m.createBlockData());
            e.setTransformation(new Transformation(new Vector3f(-width / 2f, 0f, -width / 2f), new AxisAngle4f(),
                    new Vector3f(width, height, width), new AxisAngle4f()));
            e.setBrightness(new Display.Brightness(15, 15));
            e.setViewRange(16.0f);
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
        });
    }

    /** Roter Lichtstrahl bis in den Himmel; der Leuchtrand ist auch durch Waende sichtbar. */
    private void buildBeam(Drop d) {
        World w = d.world;
        float h = (float) (w.getMaxHeight() - d.chest.getY() + 60);
        BlockDisplay outer = column(w, d.baseX, d.chest.getY(), d.baseZ, Material.RED_STAINED_GLASS, 1.2f, h);
        outer.setGlowing(true);
        outer.setGlowColorOverride(Color.fromRGB(255, 40, 50));
        BlockDisplay mid = column(w, d.baseX, d.chest.getY(), d.baseZ, Material.RED_CONCRETE, 0.55f, h);
        BlockDisplay core = column(w, d.baseX, d.chest.getY(), d.baseZ, Material.WHITE_CONCRETE, 0.22f, h);
        d.beam.add(outer);
        d.beam.add(mid);
        d.beam.add(core);
    }

    /** Ballon + Kiste exakt nach deinem Bild (als Sprite, dreht sich zum Spieler). */
    private void buildFalling(Drop d) {
        d.sprite = itemDisplay(d.world, d.baseX, d.currentY, d.baseZ, "drop", 5.5f, 2.75f,
                Display.Billboard.VERTICAL, 20);
    }

    private void startDescent(Drop d) {
        double speed = plugin.getConfig().getDouble("fallgeschwindigkeit", 4.0);
        d.descent = new BukkitRunnable() {
            @Override
            public void run() {
                if (active != d) {
                    cancel();
                    return;
                }
                if (d.arrived) {
                    cancel();
                    land(d);
                    return;
                }
                double ground = d.chest.getY();
                double next = Math.max(ground, d.currentY - speed);
                d.currentY = next;
                Location l = d.sprite.getLocation();
                l.setY(next);
                d.sprite.teleport(l);
                Location trail = new Location(d.world, d.baseX, next + 3.5, d.baseZ);
                d.world.spawnParticle(Particle.SNOWFLAKE, trail, 12, 0.8, 0.3, 0.8, 0.01, null, true);
                if (next <= ground) d.arrived = true;
            }
        }.runTaskTimer(plugin, 10L, 20L);
    }

    private void land(Drop d) {
        World w = d.world;
        Block b = d.chest;
        Location pop = new Location(w, d.baseX, b.getY() + 1, d.baseZ);

        w.spawnParticle(Particle.FIREWORK, pop, 80, 0.6, 0.8, 0.6, 0.12, null, true);
        w.playSound(pop, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 4f, 1f);
        w.playSound(pop, Sound.BLOCK_NOTE_BLOCK_BELL, 4f, 1.4f);

        // Ballon-Sprite loest sich auf, die Kiste bleibt
        if (d.sprite != null) {
            d.sprite.remove();
            d.sprite = null;
        }

        b.setType(Material.CHEST);
        if (b.getBlockData() instanceof Directional dir) {
            BlockFace[] faces = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
            dir.setFacing(faces[ThreadLocalRandom.current().nextInt(4)]);
            b.setBlockData(dir);
        }
        if (b.getState() instanceof Chest st) {
            st.customName(Component.text("Weihnachtsmann-LootDrop", NamedTextColor.RED, TextDecoration.BOLD));
            st.update();
        }
        if (b.getState() instanceof Chest st) {
            Inventory inv = st.getBlockInventory();
            List<ItemStack> loot = LootTable.forHour(d.slot);
            List<Integer> slots = new ArrayList<>();
            for (int i = 0; i < inv.getSize(); i++) slots.add(i);
            Collections.shuffle(slots);
            for (int i = 0; i < loot.size() && i < slots.size(); i++) inv.setItem(slots.get(i), loot.get(i));
        }

        // Kisten-Modell (deckt die echte Kiste komplett ab)
        d.crate = w.spawn(new Location(w, d.baseX, b.getY(), d.baseZ), ItemDisplay.class, e -> {
            e.setItemStack(model("crate"));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setTransformation(new Transformation(new Vector3f(0f, 0.5f, 0f), new AxisAngle4f(),
                    new Vector3f(1.06f, 1.06f, 1.06f), new AxisAngle4f()));
            e.setBrightness(new Display.Brightness(15, 15));
            e.setViewRange(4.0f);
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
            e.setGlowing(true);
            e.setGlowColorOverride(Color.fromRGB(255, 60, 60));
        });

        boolean finale = d.slot == plugin.lastHour();
        Location ll = new Location(w, d.baseX, b.getY() + 2.1, d.baseZ);
        d.label = w.spawn(ll, TextDisplay.class, e -> {
            e.text(Component.text(finale ? "★ FINALER LOOTDROP ★" : "★ LOOTDROP ★",
                            NamedTextColor.RED, TextDecoration.BOLD)
                    .appendNewline()
                    .append(Component.text(Util.hour(d.slot) + " Uhr", NamedTextColor.WHITE))
                    .appendNewline()
                    .append(Component.text("Rechtsklick zum Öffnen", NamedTextColor.GOLD)));
            e.setBillboard(Display.Billboard.CENTER);
            e.setShadowed(true);
            e.setBackgroundColor(Color.fromARGB(120, 0, 0, 0));
            e.setViewRange(3.0f);
            e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                    new Vector3f(1.2f, 1.2f, 1.2f), new AxisAngle4f()));
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
        });

        d.landed = true;
    }

    // ------------------------------------------------------------------ Ankuendigung

    private Component infoLine(Player p, Drop d) {
        Location target = d.chest.getLocation().add(0.5, 0.5, 0.5);
        if (p.getWorld() != d.world) return Component.text("in einer anderen Welt", NamedTextColor.GRAY);
        double dist = p.getLocation().distance(target);
        return Component.text("Richtung: ", NamedTextColor.WHITE, TextDecoration.BOLD)
                .append(Component.text(Util.direction(p.getLocation(), target), NamedTextColor.RED, TextDecoration.BOLD))
                .append(Component.text("   ·   ", NamedTextColor.GRAY))
                .append(Component.text(Util.num(Math.round(dist)), NamedTextColor.RED, TextDecoration.BOLD))
                .append(Component.text(" Blöcke entfernt!", NamedTextColor.WHITE, TextDecoration.BOLD));
    }

    private void announce(Drop d) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showTitle(Title.title(Ui.glyph(Ui.HUD), infoLine(p, d), Title.Times.times(
                    Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(800))));
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1f);
        }
    }

    // ------------------------------------------------------------------ HUD / Marker

    private void ensureMarkerTask() {
        if (markerTask != null) return;
        markerTask = new BukkitRunnable() {
            @Override
            public void run() {
                Drop d = active;
                if (d == null || d.opened) {
                    stopMarkers();
                    return;
                }
                updateHud(d);
            }
        }.runTaskTimer(plugin, 5L, 20L);
    }

    /** Oben im Bild: Banner + Richtung + Entfernung, fuer jeden Spieler einzeln. */
    private void updateHud(Drop d) {
        double radius = plugin.getConfig().getDouble("radius", 2000);
        Location target = d.chest.getLocation().add(0.5, 0.5, 0.5);
        for (Player p : Bukkit.getOnlinePlayers()) {
            BossBar bar = bars.get(p.getUniqueId());
            boolean created = false;
            if (bar == null) {
                bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
                bars.put(p.getUniqueId(), bar);
                created = true;
            }
            float progress = 1f;
            if (p.getWorld() == d.world) {
                double dist = p.getLocation().distance(target);
                progress = (float) Math.max(0.03, 1.0 - Math.min(1.0, dist / (radius * 1.5)));
                p.setCompassTarget(target);
            }
            bar.name(Ui.glyph(Ui.HUD).append(Component.text("  ")).append(infoLine(p, d)));
            bar.progress(progress);
            if (created) p.showBossBar(bar);
        }
    }

    void stopMarkers() {
        if (markerTask != null) {
            markerTask.cancel();
            markerTask = null;
        }
        for (Map.Entry<UUID, BossBar> en : bars.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null) p.hideBossBar(en.getValue());
        }
        bars.clear();
    }

    void removeBar(Player p) {
        BossBar b = bars.remove(p.getUniqueId());
        if (b != null) p.hideBossBar(b);
    }

    // ------------------------------------------------------------------ Schutz / Oeffnen / Entfernen

    boolean isDropChest(Block b) {
        Drop d = active;
        return d != null && d.landed && b.getWorld() == d.world && b.getX() == d.chest.getX()
                && b.getY() == d.chest.getY() && b.getZ() == d.chest.getZ();
    }

    boolean isDropChest(Location l) {
        return l != null && l.getWorld() != null && isDropChest(l.getBlock());
    }

    boolean isProtected(Block b) {
        return isDropChest(b);
    }

    private void removeBeam(Drop d) {
        for (Display e : d.beam) e.remove();
        d.beam.clear();
    }

    void open(Drop d, Player p) {
        if (d.opened) return;
        d.opened = true;
        if (d.timeout != null) d.timeout.cancel();
        stopMarkers();
        removeBeam(d);                           // Strahl weg
        if (d.crate != null) d.crate.setGlowing(false);
        if (d.label != null) {
            d.label.text(Component.text("Geöffnet von " + p.getName(), NamedTextColor.GREEN, TextDecoration.BOLD));
        }

        boolean finale = !d.test && d.slot == plugin.lastHour();
        if (!d.test) {
            DataStore ds = plugin.data();
            ds.activeOpened = true;
            if (finale) ds.finished = true;
            ds.save();
        }

        Location l = d.chest.getLocation().add(0.5, 1.2, 0.5);
        d.world.spawnParticle(Particle.FIREWORK, l, 100, 0.8, 1.0, 0.8, 0.15, null, true);
        d.world.playSound(l, Sound.ENTITY_PLAYER_LEVELUP, 3f, 1f);

        // Claim-Animation fuer alle Spieler
        Component sub = Component.text("Geclaimed von ", NamedTextColor.WHITE, TextDecoration.BOLD)
                .append(Component.text(p.getName(), NamedTextColor.GREEN, TextDecoration.BOLD));
        for (Player pl : Bukkit.getOnlinePlayers()) {
            pl.showTitle(Title.title(Ui.glyph(Ui.CLAIM), sub, Title.Times.times(
                    Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofSeconds(1))));
            pl.playSound(pl.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.2f);
        }

        if (finale) {
            plugin.countdown().stop();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Component s = Component.text("Das war der letzte LootDrop – frohe Weihnachten!",
                        NamedTextColor.WHITE, TextDecoration.BOLD);
                for (Player pl : Bukkit.getOnlinePlayers()) {
                    pl.showTitle(Title.title(Ui.glyph(Ui.FUN), s, Title.Times.times(
                            Duration.ofMillis(400), Duration.ofSeconds(5), Duration.ofSeconds(1))));
                }
            }, 120L);
        } else {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                ZonedDateTime now = plugin.now();
                int next = plugin.nextSlot(now);
                if (next < 0) return;
                long min = Math.max(1, (long) Math.ceil(
                        Duration.between(now, plugin.slotTime(next)).toSeconds() / 60.0));
                Component s = Component.text("in ", NamedTextColor.WHITE, TextDecoration.BOLD)
                        .append(Component.text(Util.duration(min), NamedTextColor.GOLD, TextDecoration.BOLD))
                        .append(Component.text(" (um " + Util.hour(next) + " Uhr)", NamedTextColor.GRAY));
                for (Player pl : Bukkit.getOnlinePlayers()) {
                    pl.showTitle(Title.title(Ui.glyph(Ui.NEXT), s, Title.Times.times(
                            Duration.ofMillis(400), Duration.ofSeconds(4), Duration.ofSeconds(1))));
                }
            }, 120L);
        }
    }

    /** Niemand hat den Drop geholt -> alles verschwindet. */
    private void expire(Drop d) {
        if (active != d || d.opened) return;
        boolean finale = !d.test && d.slot == plugin.lastHour();
        removeActive();
        if (finale) {
            plugin.data().finished = true;
            plugin.data().save();
            plugin.countdown().stop();
        }
    }

    void removeEmptied(Drop d) {
        if (active == d) removeActive();
    }

    private void removeVisuals(Drop d) {
        if (d.descent != null) d.descent.cancel();
        if (d.timeout != null) d.timeout.cancel();
        if (d.sprite != null) d.sprite.remove();
        if (d.crate != null) d.crate.remove();
        if (d.label != null) d.label.remove();
        removeBeam(d);
    }

    void removeActive() {
        Drop d = active;
        if (d == null) return;
        active = null;
        stopMarkers();
        removeVisuals(d);

        if (d.landed) {
            Block b = d.chest;
            if (b.getState() instanceof Chest ch) ch.getBlockInventory().clear();
            if (b.getType() == Material.CHEST) b.setType(Material.AIR);
        }

        int cx = d.chest.getX() >> 4, cz = d.chest.getZ() >> 4;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                d.world.removePluginChunkTicket(cx + dx, cz + dz, plugin);

        if (!d.test) {
            plugin.data().activeSlot = -1;
            plugin.data().save();
        }
    }

    void shutdown() {
        Drop d = active;
        stopMarkers();
        if (d == null) return;
        removeVisuals(d);
        if (d.landed) {
            Block b = d.chest;
            if (b.getState() instanceof Chest ch) ch.getBlockInventory().clear();
            if (b.getType() == Material.CHEST) b.setType(Material.AIR);
        }
    }

    void cleanupAfterRestart() {
        DataStore ds = plugin.data();
        if (ds.activeSlot < 0) return;
        World w = Bukkit.getWorld(ds.activeWorld);
        final int x = ds.ax, y = ds.ay, z = ds.az;
        if (w != null) {
            w.getChunkAtAsync(x >> 4, z >> 4).thenAccept(c -> {
                Block b = w.getBlockAt(x, y, z);
                if (b.getType() == Material.CHEST) {
                    if (b.getState() instanceof Chest ch) ch.getBlockInventory().clear();
                    b.setType(Material.AIR);
                }
            });
        }
        if (!ds.activeOpened) ds.spawned.remove(ds.activeSlot);
        ds.activeSlot = -1;
        ds.save();
    }
}
