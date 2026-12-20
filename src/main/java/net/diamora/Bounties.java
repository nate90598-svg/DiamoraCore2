package net.diamora;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Shulker-style GUI per target. Anyone can add forbidden-to-kit items; nobody can ever take items out. */
public final class Bounties implements Listener {
    public static final class Holder implements InventoryHolder {
        final UUID target; Inventory inv;
        Holder(UUID t) { target = t; }
        @Override public Inventory getInventory() { return inv; }
    }
    private final Diamora pl;
    public Bounties(Diamora pl) { this.pl = pl; }

    private String key(UUID u) { return "bounty." + u; }

    public void open(Player p, UUID target, String name) {
        Holder h = new Holder(target);
        h.inv = Bukkit.createInventory(h, InventoryType.SHULKER_BOX, Component.text("Bounty: " + name, NamedTextColor.DARK_PURPLE));
        List<String> l = pl.data.raw().getStringList(key(target));
        for (int i = 0; i < Math.min(27, l.size()); i++)
            if (!l.get(i).isEmpty()) h.inv.setItem(i, ItemStack.deserializeBytes(Base64.getDecoder().decode(l.get(i))));
        p.openInventory(h.inv);
    }

    private void save(Holder h) {
        List<String> l = new ArrayList<>();
        for (int i = 0; i < 27; i++) {
            ItemStack it = h.inv.getItem(i);
            l.add(it == null || it.getType().isAir() ? "" : Base64.getEncoder().encodeToString(it.serializeAsBytes()));
        }
        pl.data.set(key(h.target), l);
        pl.data.save();
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true); // nothing ever leaves; deposits are handled manually below
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int raw = e.getRawSlot();
        Inventory top = h.inv;
        if (raw >= 0 && raw < 27) {
            ItemStack cur = e.getCursor();
            if (cur == null || cur.getType().isAir() || top.getItem(raw) != null) return;
            if (!Items.isForbidden(cur)) { deny(p); return; }
            if (e.getClick() == ClickType.RIGHT) {
                ItemStack one = cur.clone();
                one.setAmount(1);
                top.setItem(raw, one);
                ItemStack rest = cur.clone();
                rest.setAmount(cur.getAmount() - 1);
                p.setItemOnCursor(rest.getAmount() <= 0 ? null : rest);
            } else if (e.getClick() == ClickType.LEFT) {
                top.setItem(raw, cur.clone());
                p.setItemOnCursor(null);
            }
        } else if (raw >= 27 && e.isShiftClick()) {
            ItemStack it = e.getCurrentItem();
            if (it == null || it.getType().isAir()) return;
            if (!Items.isForbidden(it)) { deny(p); return; }
            Map<Integer, ItemStack> left = top.addItem(it.clone());
            Inventory src = e.getClickedInventory();
            if (src != null) src.setItem(e.getSlot(), left.isEmpty() ? null : left.values().iterator().next());
        }
    }

    private void deny(Player p) {
        p.sendActionBar(Component.text("Only items that can't be /kit saved can go in a bounty.", NamedTextColor.RED));
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Holder h) save(h);
    }

    /** Whoever kills a player with a bounty collects it. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        if (!pl.getConfig().getBoolean("bounty-payout", true)) return;
        Player victim = e.getEntity(), killer = victim.getKiller();
        if (killer == null || killer.equals(victim)) return;
        for (Player v : Bukkit.getOnlinePlayers())
            if (v.getOpenInventory().getTopInventory().getHolder() instanceof Holder h && h.target.equals(victim.getUniqueId())) v.closeInventory();
        List<String> l = pl.data.raw().getStringList(key(victim.getUniqueId()));
        int n = 0;
        for (String s : l) {
            if (s.isEmpty()) continue;
            pl.give(killer, ItemStack.deserializeBytes(Base64.getDecoder().decode(s)));
            n++;
        }
        if (n > 0) {
            pl.data.set(key(victim.getUniqueId()), null);
            killer.sendMessage(Component.text("You collected the bounty on " + victim.getName() + "!", NamedTextColor.GOLD));
        }
    }
}
