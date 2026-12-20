package net.diamora;

import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Console logging of XP bottle throws. Toggle with /xpdebug. */
public final class XpDebug implements Listener {
    private final Diamora pl;
    public XpDebug(Diamora pl) { this.pl = pl; }

    private void log(String msg) { pl.getLogger().info("[XPDebug " + (System.currentTimeMillis() % 100000) + "ms] " + msg); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(PlayerInteractEvent e) {
        if (!pl.xpDebug || e.getHand() != EquipmentSlot.HAND) return;
        if (e.getItem() == null || e.getItem().getType() != Material.EXPERIENCE_BOTTLE) return;
        Action a = e.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;
        log(e.getPlayer().getName() + " right-clicked XP bottle: action=" + a + " cancelled=" + e.isCancelled()
                + " useItem=" + e.useItemInHand());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onLaunch(PlayerLaunchProjectileEvent e) {
        if (!pl.xpDebug || e.getProjectile().getType() != EntityType.EXPERIENCE_BOTTLE) return;
        log(e.getPlayer().getName() + " XP bottle launch event: cancelled=" + e.isCancelled());
    }
}
