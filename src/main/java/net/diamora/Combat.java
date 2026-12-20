package net.diamora;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public final class Combat implements Listener {
    private final Diamora pl;
    private final Map<UUID, Long> until = new HashMap<>();

    public Combat(Diamora pl) {
        this.pl = pl;
        Bukkit.getScheduler().runTaskTimer(pl, this::tick, 20L, 20L);
    }

    private long ms() { return pl.getConfig().getLong("combat-seconds", 60) * 1000L; }

    public boolean inCombat(Player p) {
        Long t = until.get(p.getUniqueId());
        return t != null && t > System.currentTimeMillis();
    }

    public void clearAll() { until.clear(); }

    public void tag(Player p) {
        until.put(p.getUniqueId(), System.currentTimeMillis() + ms());
        p.sendActionBar(Component.text("Combat: " + ms() / 1000, NamedTextColor.RED));
    }

    public void clear(Player p) {
        if (until.remove(p.getUniqueId()) != null)
            p.sendActionBar(Component.text("You are no longer in combat.", NamedTextColor.GREEN));
    }

    private void tick() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Long>> it = until.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) continue;
            if (e.getValue() <= now) {
                it.remove();
                p.sendActionBar(Component.text("You are no longer in combat.", NamedTextColor.GREEN));
            } else {
                p.sendActionBar(Component.text("Combat: " + (int) Math.ceil((e.getValue() - now) / 1000.0), NamedTextColor.RED));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Entity d = e.getDamager();
        if (d instanceof Projectile pr && pr.getShooter() instanceof Entity s) d = s;
        if (!(d instanceof Player attacker) || attacker.equals(victim)) return;
        tag(victim);
        if (pl.getConfig().getBoolean("combat-tag-attacker", true)) tag(attacker);
    }

    /** Logging out in combat = death. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (pl.restarting || !inCombat(p)) return;
        until.remove(p.getUniqueId());
        Bukkit.broadcast(Component.text(p.getName() + " logged out in combat and died.", NamedTextColor.RED));
        p.setHealth(0.0);
    }

    /** Killing a player instantly removes your combat timer. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        until.remove(e.getEntity().getUniqueId());
        Player k = e.getEntity().getKiller();
        if (k != null) clear(k);
    }
}
