package de.candycraft.lootdrops;

import org.bukkit.Location;

import java.util.Locale;

final class Util {

    private Util() {}

    private static final String[] DIRS = {"Norden", "Nordosten", "Osten", "Südosten",
            "Süden", "Südwesten", "Westen", "Nordwesten"};

    /** Himmelsrichtung von "from" nach "to" (Norden = -Z). */
    static String direction(Location from, Location to) {
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        double ang = Math.toDegrees(Math.atan2(dx, -dz));
        int idx = (((int) Math.round(ang / 45.0)) % 8 + 8) % 8;
        return DIRS[idx];
    }

    static String num(long n) {
        return String.format(Locale.GERMANY, "%,d", n);
    }

    static String hour(int h) {
        return String.format("%02d:00", h);
    }

    static String duration(long minutes) {
        if (minutes < 60) return minutes + (minutes == 1 ? " Minute" : " Minuten");
        long h = minutes / 60, m = minutes % 60;
        return m == 0 ? h + " Std" : h + " Std " + m + " Min";
    }
}
