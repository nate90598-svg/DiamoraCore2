package net.diamora;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** /spawn with a 5 second countdown. Cancelled by combat, quitting, or (configurable) moving. */
public final class SpawnManager implements Listener {
    private final Diamora pl;
    private final Map<UUID, BukkitTask> tasks = new HashMap<>();
    public SpawnManager(Diamora pl) { this.pl = pl; }

    public void start(Player p) {
        if (tasks.containsKey(p.getUniqueId())) { p.sendMessage(Component.text("You're already teleporting.", NamedTextColor.RED)); return; }
        if (pl.combat.inCombat(p)) { p.sendMessage(Component.text("You can't use /spawn while in combat.", NamedTextColor.RED)); return; }
        if (pl.data.spawn() == null) { p.sendMessage(Component.text("Spawn hasn't been set yet.", NamedTextColor.RED)); return; }
        int[] left = {5};
        BukkitTask t = Bukkit.getScheduler().runTaskTimer(pl, () -> {
            if (!p.isOnline()) { cancel(p, null); return; }
            if (pl.combat.inCombat(p)) { cancel(p, "Teleport cancelled: you are in combat."); return; }
            if (left[0] <= 0) {
                cancel(p, null);
                Location l = pl.data.spawn();
                if (l != null) { p.teleport(l); p.sendMessage(Component.text("Teleported to spawn.", NamedTextColor.GREEN)); }
                return;
            }
            p.sendActionBar(Component.text("Teleporting to spawn in " + left[0] + "...", NamedTextColor.YELLOW));
            left[0]--;
        }, 0L, 20L);
        tasks.put(p.getUniqueId(), t);
    }

    private void cancel(Player p, String msg) {
        BukkitTask t = tasks.remove(p.getUniqueId());
        if (t != null) t.cancel();
        if (msg != null && p.isOnline()) p.sendMessage(Component.text(msg, NamedTextColor.RED));
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock() || !tasks.containsKey(e.getPlayer().getUniqueId())) return;
        if (pl.getConfig().getBoolean("spawn-cancel-on-move", true)) cancel(e.getPlayer(), "Teleport cancelled: you moved.");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { cancel(e.getPlayer(), null); }
}
