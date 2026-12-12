package de.candycraft.lootdrops;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

public final class CandyDrops extends JavaPlugin {

    private ZoneId zone;
    private LocalDate date;
    private int firstHour;
    private int lastHour;
    private int countdownSeconds;
    private LocalTime animStart;
    private LocalTime animEnd;

    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("candycraft-lootdrops-pack".getBytes());

    private DataStore data;
    private DropManager drops;
    private Countdown countdown;
    private JoinAnimation animation;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();

        data = new DataStore(this);
        drops = new DropManager(this);
        countdown = new Countdown(this);
        animation = new JoinAnimation(this);

        drops.cleanupAfterRestart();

        getServer().getPluginManager().registerEvents(new DropListener(this), this);

        PluginCommand cmd = getCommand("lootdrop");
        if (cmd != null) {
            LootdropCommand c = new LootdropCommand(this);
            cmd.setExecutor(c);
            cmd.setTabCompleter(c);
        }

        Bukkit.getScheduler().runTaskTimer(this, this::tick, 40L, 20L);
        getLogger().info("CandyDrops bereit. Event-Datum: " + date + " (" + zone + ")");
    }

    @Override
    public void onDisable() {
        if (drops != null) drops.shutdown();
        if (countdown != null) countdown.stop();
    }

    private void loadSettings() {
        FileConfiguration c = getConfig();
        zone = ZoneId.of(c.getString("zeitzone", "Europe/Berlin"));
        date = LocalDate.parse(c.getString("event.datum", "2026-12-12"));
        firstHour = c.getInt("event.erste-stunde", 13);
        lastHour = c.getInt("event.letzte-stunde", 22);
        animStart = LocalTime.parse(c.getString("join-animation.start", "09:30"));
        animEnd = LocalTime.parse(c.getString("join-animation.ende", "22:00"));
        countdownSeconds = c.getInt("countdown.sekunden", 30);
    }

    // ------------------------------------------------------------------ Zeitlogik

    public ZonedDateTime now() {
        return ZonedDateTime.now(zone);
    }

    public ZonedDateTime slotTime(int hour) {
        return ZonedDateTime.of(date, LocalTime.of(hour, 0), zone);
    }

    /** Slot, der jetzt gespawnt werden muss (auch Nachholen nach Neustart innerhalb der Stunde). */
    public int dueSlot(ZonedDateTime now) {
        for (int h = firstHour; h <= lastHour; h++) {
            if (data.spawned.contains(h)) continue;
            ZonedDateTime st = slotTime(h);
            if (now.isBefore(st)) continue;
            boolean inWindow = h == lastHour || now.isBefore(st.plusHours(1));
            if (inWindow) return h;
        }
        return -1;
    }

    public int nextSlot(ZonedDateTime now) {
        for (int h = firstHour; h <= lastHour; h++) {
            if (!data.spawned.contains(h) && slotTime(h).isAfter(now)) return h;
        }
        return -1;
    }

    public boolean inAnimationWindow(ZonedDateTime now) {
        if (!now.toLocalDate().equals(date)) return false;
        LocalTime t = now.toLocalTime();
        return !t.isBefore(animStart) && t.isBefore(animEnd);
    }

    private void tick() {
        try {
            doTick();
        } catch (Exception ex) {
            getLogger().warning("Fehler im Tick: " + ex);
        }
    }

    private void doTick() {
        if (data.finished) {
            countdown.stop();
            return;
        }
        ZonedDateTime now = now();
        if (!now.toLocalDate().equals(date)) {
            countdown.stop();
            return;
        }

        int due = dueSlot(now);
        if (due >= 0) {
            countdown.stop();
            drops.spawn(due, false);
            return;
        }

        int next = nextSlot(now);
        if (next >= 0) {
            long ms = Duration.between(now, slotTime(next)).toMillis();
            int secs = (int) Math.ceil(ms / 1000.0);
            if (secs >= 1 && secs <= countdownSeconds) {
                countdown.update(next, secs);
                return;
            }
        }
        countdown.stop();
    }

    // ------------------------------------------------------------------ Zugriffe

    public UUID packId() { return PACK_ID; }

    public boolean packEnabled() {
        return getConfig().getBoolean("resourcepack.aktiv", false)
                && !getConfig().getString("resourcepack.url", "").isEmpty();
    }

    public void sendPack(Player p) {
        String url = getConfig().getString("resourcepack.url", "");
        String sha = getConfig().getString("resourcepack.sha1", "");
        byte[] hash = null;
        if (sha != null && sha.length() == 40) {
            hash = new byte[20];
            for (int i = 0; i < 20; i++) {
                hash[i] = (byte) Integer.parseInt(sha.substring(i * 2, i * 2 + 2), 16);
            }
        }
        boolean force = getConfig().getBoolean("resourcepack.pflicht", true);
        p.addResourcePack(PACK_ID, url, hash,
                "§cCandyCraft LootDrops §7– Ballon, Kisten & Weihnachtsmann", force);
    }

    public World eventWorld() {
        String name = getConfig().getString("welt", "");
        World w = (name == null || name.isEmpty()) ? null : Bukkit.getWorld(name);
        return w != null ? w : Bukkit.getWorlds().get(0);
    }

    public DataStore data() { return data; }
    public DropManager drops() { return drops; }
    public Countdown countdown() { return countdown; }
    public JoinAnimation animation() { return animation; }
    public int firstHour() { return firstHour; }
    public int lastHour() { return lastHour; }
    public int countdownSeconds() { return countdownSeconds; }
}
