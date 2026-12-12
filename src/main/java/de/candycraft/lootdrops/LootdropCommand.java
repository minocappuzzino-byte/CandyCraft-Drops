package de.candycraft.lootdrops;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

final class LootdropCommand implements CommandExecutor, TabCompleter {

    private final CandyDrops plugin;

    LootdropCommand(CandyDrops plugin) {
        this.plugin = plugin;
    }

    private void msg(CommandSender s, String text, NamedTextColor c) {
        s.sendMessage(Component.text(text, c));
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("candydrops.admin")) {
            msg(s, "Keine Rechte.", NamedTextColor.RED);
            return true;
        }
        if (a.length == 0) {
            msg(s, "/lootdrop <status|test <stunde>|animation [spieler]|clear|reset>", NamedTextColor.GRAY);
            return true;
        }
        switch (a[0].toLowerCase()) {
            case "status" -> {
                DataStore d = plugin.data();
                msg(s, "Beendet: " + d.finished + " | Gespawnt: " + d.spawned
                        + " | Aktiv: " + (plugin.drops().active() != null), NamedTextColor.YELLOW);
                msg(s, "Jetzt: " + plugin.now().toLocalDateTime() + " | Nächster Slot: "
                        + plugin.nextSlot(plugin.now()), NamedTextColor.YELLOW);
            }
            case "test" -> {
                int h = plugin.firstHour();
                if (a.length > 1) {
                    try {
                        h = Integer.parseInt(a[1]);
                    } catch (NumberFormatException ex) {
                        msg(s, "Ungültige Stunde.", NamedTextColor.RED);
                        return true;
                    }
                }
                if (h < plugin.firstHour() || h > plugin.lastHour()) {
                    msg(s, "Stunde muss zwischen " + plugin.firstHour() + " und " + plugin.lastHour() + " liegen.",
                            NamedTextColor.RED);
                    return true;
                }
                plugin.drops().spawn(h, true);
                msg(s, "Test-Drop für " + h + ":00 wird gespawnt (zählt nicht fürs Event).", NamedTextColor.GREEN);
            }
            case "animation" -> {
                Player t = null;
                if (a.length > 1) t = Bukkit.getPlayerExact(a[1]);
                else if (s instanceof Player p) t = p;
                if (t == null) {
                    msg(s, "Spieler nicht gefunden.", NamedTextColor.RED);
                    return true;
                }
                plugin.animation().play(t, plugin.packEnabled());
            }
            case "clear" -> {
                plugin.drops().removeActive();
                msg(s, "Aktiver Drop entfernt.", NamedTextColor.GREEN);
            }
            case "reset" -> {
                plugin.drops().removeActive();
                plugin.countdown().stop();
                DataStore d = plugin.data();
                d.finished = false;
                d.spawned.clear();
                d.save();
                msg(s, "Event-Status zurückgesetzt.", NamedTextColor.GREEN);
            }
            default -> msg(s, "Unbekannter Befehl.", NamedTextColor.RED);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String alias, String[] a) {
        List<String> out = new ArrayList<>();
        if (!s.hasPermission("candydrops.admin")) return out;
        if (a.length == 1) {
            for (String o : List.of("status", "test", "animation", "clear", "reset")) {
                if (o.startsWith(a[0].toLowerCase())) out.add(o);
            }
        } else if (a.length == 2 && a[0].equalsIgnoreCase("test")) {
            for (int h = plugin.firstHour(); h <= plugin.lastHour(); h++) out.add(String.valueOf(h));
        } else if (a.length == 2 && a[0].equalsIgnoreCase("animation")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        }
        return out;
    }
}
