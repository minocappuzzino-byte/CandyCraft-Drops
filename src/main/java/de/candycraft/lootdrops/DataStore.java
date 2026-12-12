package de.candycraft.lootdrops;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;

/** Speichert, welche Drops schon kamen und ob das Event beendet ist (data.yml). */
final class DataStore {

    private final JavaPlugin plugin;
    private final File file;

    boolean finished;
    final Set<Integer> spawned = new TreeSet<>();
    int activeSlot = -1;
    boolean activeOpened;
    String activeWorld = "";
    int ax, ay, az;
    String activeGround = "";

    DataStore(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
        load();
    }

    void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        finished = y.getBoolean("beendet", false);
        spawned.clear();
        spawned.addAll(y.getIntegerList("gespawnt"));
        activeSlot = y.getInt("aktiv.slot", -1);
        activeOpened = y.getBoolean("aktiv.geoeffnet", false);
        activeWorld = y.getString("aktiv.welt", "");
        ax = y.getInt("aktiv.x");
        ay = y.getInt("aktiv.y");
        az = y.getInt("aktiv.z");
        activeGround = y.getString("aktiv.boden", "");
    }

    void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("beendet", finished);
        y.set("gespawnt", new java.util.ArrayList<>(spawned));
        y.set("aktiv.slot", activeSlot);
        y.set("aktiv.geoeffnet", activeOpened);
        y.set("aktiv.welt", activeWorld);
        y.set("aktiv.x", ax);
        y.set("aktiv.y", ay);
        y.set("aktiv.z", az);
        y.set("aktiv.boden", activeGround);
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("data.yml konnte nicht gespeichert werden: " + e.getMessage());
        }
    }
}
