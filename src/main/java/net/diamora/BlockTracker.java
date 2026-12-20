package net.diamora;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.io.*;
import java.util.*;

/** Tracks blocks placed by non-creative players + pending block-decay timers. */
public final class BlockTracker {
    public record Decay(long expiry, Material mat) {}

    private final Diamora pl;
    private final File file;
    private final Map<UUID, Set<Long>> placed = new HashMap<>();
    private final Map<UUID, Map<Long, Decay>> decay = new HashMap<>();
    /** Blocks placed while /nobreak is active - the only blocks non-creative players may break then. */
    private final Map<UUID, Set<Long>> breakable = new HashMap<>();

    public BlockTracker(Diamora pl) { this.pl = pl; this.file = new File(pl.getDataFolder(), "placed.dat"); }

    public static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | ((y + 2048) & 0xFFF);
    }
    public static int ux(long k) { return (int) (k >> 38); }
    public static int uz(long k) { return (int) ((k << 26) >> 38); }
    public static int uy(long k) { return (int) (k & 0xFFF) - 2048; }

    private Set<Long> set(World w) { return placed.computeIfAbsent(w.getUID(), u -> new HashSet<>()); }
    private Set<Long> bset(World w) { return breakable.computeIfAbsent(w.getUID(), u -> new HashSet<>()); }

    private Map<Long, Decay> dmap(World w) { return decay.computeIfAbsent(w.getUID(), u -> new HashMap<>()); }

    public void mark(Block b) { set(b.getWorld()).add(pack(b.getX(), b.getY(), b.getZ())); }
    public void unmark(Block b) {
        long k = pack(b.getX(), b.getY(), b.getZ());
        set(b.getWorld()).remove(k);
        dmap(b.getWorld()).remove(k);
        bset(b.getWorld()).remove(k);
    }
    public void markBreakable(Block b) { bset(b.getWorld()).add(pack(b.getX(), b.getY(), b.getZ())); }
    public boolean isBreakable(Block b) { return bset(b.getWorld()).contains(pack(b.getX(), b.getY(), b.getZ())); }
    public void clearBreakable() { breakable.clear(); }
    public boolean isPlaced(Block b) { return set(b.getWorld()).contains(pack(b.getX(), b.getY(), b.getZ())); }
    public void scheduleDecay(Block b, long ms) {
        dmap(b.getWorld()).put(pack(b.getX(), b.getY(), b.getZ()), new Decay(System.currentTimeMillis() + ms, b.getType()));
    }
    public List<Long> keys(World w) { return new ArrayList<>(set(w)); }

    public void processDecay() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Map<Long, Decay>> we : decay.entrySet()) {
            World w = Bukkit.getWorld(we.getKey());
            if (w == null) continue;
            Iterator<Map.Entry<Long, Decay>> it = we.getValue().entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Long, Decay> en = it.next();
                if (en.getValue().expiry() > now) continue;
                long k = en.getKey();
                int x = ux(k), y = uy(k), z = uz(k);
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue; // try again once it loads
                Block b = w.getBlockAt(x, y, z);
                if (b.getType() == en.getValue().mat()) {
                    w.spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 0.5, 0.5), 20, 0.3, 0.3, 0.3, b.getBlockData());
                    b.setType(Material.AIR, false);
                }
                it.remove();
                set(w).remove(k);
                bset(w).remove(k);
            }
        }
    }

    public void save() {
        try (BufferedWriter w = new BufferedWriter(new FileWriter(file))) {
            for (Map.Entry<UUID, Set<Long>> e : placed.entrySet())
                for (long k : e.getValue()) { w.write("P;" + e.getKey() + ";" + k); w.newLine(); }
            for (Map.Entry<UUID, Set<Long>> e : breakable.entrySet())
                for (long k : e.getValue()) { w.write("B;" + e.getKey() + ";" + k); w.newLine(); }
            for (Map.Entry<UUID, Map<Long, Decay>> e : decay.entrySet())
                for (Map.Entry<Long, Decay> d : e.getValue().entrySet()) {
                    w.write("D;" + e.getKey() + ";" + d.getKey() + ";" + d.getValue().expiry() + ";" + d.getValue().mat().name());
                    w.newLine();
                }
        } catch (IOException ex) { pl.getLogger().warning("Could not save placed.dat: " + ex.getMessage()); }
    }

    public void load() {
        if (!file.exists()) return;
        try (BufferedReader r = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.split(";");
                try {
                    UUID w = UUID.fromString(p[1]);
                    if (p[0].equals("P")) placed.computeIfAbsent(w, u -> new HashSet<>()).add(Long.parseLong(p[2]));
                    else if (p[0].equals("B")) breakable.computeIfAbsent(w, u -> new HashSet<>()).add(Long.parseLong(p[2]));
                    else if (p[0].equals("D")) decay.computeIfAbsent(w, u -> new HashMap<>())
                            .put(Long.parseLong(p[2]), new Decay(Long.parseLong(p[3]), Material.valueOf(p[4])));
                } catch (Exception ignored) {}
            }
        } catch (IOException ex) { pl.getLogger().warning("Could not read placed.dat: " + ex.getMessage()); }
    }
}
