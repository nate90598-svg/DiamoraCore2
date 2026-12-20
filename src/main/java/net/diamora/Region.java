package net.diamora;

import org.bukkit.Location;

public record Region(String world, int x1, int y1, int z1, int x2, int y2, int z2) {
    public static Region of(String w, int a, int b, int c, int d, int e, int f) {
        return new Region(w, Math.min(a, d), Math.min(b, e), Math.min(c, f), Math.max(a, d), Math.max(b, e), Math.max(c, f));
    }
    public boolean contains(Location l) {
        return l.getWorld() != null && contains(l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ());
    }
    public boolean contains(String w, int x, int y, int z) {
        return world.equals(w) && x >= x1 && x <= x2 && y >= y1 && y <= y2 && z >= z1 && z <= z2;
    }
    public long volume() { return (long) (x2 - x1 + 1) * (y2 - y1 + 1) * (z2 - z1 + 1); }
    public String ser() { return world + "," + x1 + "," + y1 + "," + z1 + "," + x2 + "," + y2 + "," + z2; }
    public static Region parse(String s) {
        String[] p = s.split(",");
        return new Region(p[0], Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]),
                Integer.parseInt(p[4]), Integer.parseInt(p[5]), Integer.parseInt(p[6]));
    }
}
