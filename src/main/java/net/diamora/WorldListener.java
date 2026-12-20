package net.diamora;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class WorldListener implements Listener {
    private final Diamora pl;
    public WorldListener(Diamora pl) { this.pl = pl; }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void zonePlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE) return;
        Location l = e.getBlock().getLocation();
        for (Region r : pl.data.nozones) {
            if (r.contains(l)) {
                e.setCancelled(true);
                p.sendActionBar(Component.text("You can't place blocks in this area.", NamedTextColor.RED));
                return;
            }
        }
    }

    /** True if this block is inside a 1v1 room that has building turned off (creative players are exempt). */
    private boolean roomLocked(Block b, Player p) {
        if (p.getGameMode() == GameMode.CREATIVE) return false;
        for (Map.Entry<String, Region> en : pl.data.rooms.entrySet())
            if (en.getValue().contains(b.getLocation()) && !pl.data.roomBuilding(en.getKey())) return true;
        return false;
    }

    private void deny(Player p) {
        p.sendActionBar(Component.text("Building is disabled in this room.", NamedTextColor.RED));
    }

    /** /nobreak: only blocks placed since it was started can be broken (creative players are exempt). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void protectBreak(BlockBreakEvent e) {
        if (!pl.data.noBreak()) return;
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE || pl.tracker.isBreakable(e.getBlock())) return;
        e.setCancelled(true);
        p.sendActionBar(Component.text("This block is protected.", NamedTextColor.RED));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void protectExplode(EntityExplodeEvent e) {
        if (pl.data.noBreak()) e.blockList().removeIf(b -> !pl.tracker.isBreakable(b));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void protectExplode2(BlockExplodeEvent e) {
        if (pl.data.noBreak()) e.blockList().removeIf(b -> !pl.tracker.isBreakable(b));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void roomPlace(BlockPlaceEvent e) {
        if (roomLocked(e.getBlock(), e.getPlayer())) { e.setCancelled(true); deny(e.getPlayer()); }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void roomBreak(BlockBreakEvent e) {
        if (roomLocked(e.getBlock(), e.getPlayer())) { e.setCancelled(true); deny(e.getPlayer()); }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void roomBucket(PlayerBucketEmptyEvent e) {
        if (roomLocked(e.getBlock(), e.getPlayer())) { e.setCancelled(true); deny(e.getPlayer()); }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void track(BlockPlaceEvent e) {
        Block b = e.getBlockPlaced();
        if (e.getPlayer().getGameMode() == GameMode.CREATIVE) {
            pl.tracker.unmark(b);
            if (pl.data.noBreak()) pl.tracker.markBreakable(b);
            return;
        }
        pl.tracker.mark(b);
        if (pl.data.noBreak()) pl.tracker.markBreakable(b);
        if (pl.data.decayActive())
            pl.tracker.scheduleDecay(b, pl.getConfig().getLong("block-decay-seconds", 60) * 1000L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) { pl.tracker.unmark(e.getBlock()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) { for (Block b : e.blockList()) pl.tracker.unmark(b); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplode2(BlockExplodeEvent e) { for (Block b : e.blockList()) pl.tracker.unmark(b); }

    // ---- 1v1 rooms ----
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock() || e.getTo() == null) return;
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.SPECTATOR) return;
        for (Map.Entry<String, Region> en : pl.data.rooms.entrySet()) {
            Region r = en.getValue();
            if (!r.contains(e.getTo()) || r.contains(e.getFrom())) continue;
            World w = Bukkit.getWorld(r.world());
            if (w == null) continue;
            clearRoom(w, r);
            Location custom = pl.data.roomSpawn(en.getKey(), w);
            Location dest = custom != null ? custom : center(w, r);
            Bukkit.getScheduler().runTask(pl, () -> p.teleport(dest));
            return;
        }
    }

    private void clearRoom(World w, Region r) {
        List<Block> toClear = new ArrayList<>();
        for (long k : pl.tracker.keys(w)) {
            int x = BlockTracker.ux(k), y = BlockTracker.uy(k), z = BlockTracker.uz(k);
            if (r.contains(w.getName(), x, y, z) && w.isChunkLoaded(x >> 4, z >> 4)) toClear.add(w.getBlockAt(x, y, z));
        }
        for (Block b : toClear) { b.setType(Material.AIR, false); pl.tracker.unmark(b); }
    }

    private Location center(World w, Region r) {
        double cx = (r.x1() + r.x2() + 1) / 2.0, cz = (r.z1() + r.z2() + 1) / 2.0;
        int bx = (int) Math.floor(cx), bz = (int) Math.floor(cz);
        double y = r.y1();
        for (int yy = r.y2(); yy >= r.y1(); yy--) {
            if (!w.getBlockAt(bx, yy, bz).isPassable()) { y = yy + 1; break; }
        }
        return new Location(w, cx, y, cz);
    }
}
