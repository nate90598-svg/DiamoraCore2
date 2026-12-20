package net.diamora;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/** Double-size ender chest: 5 storage rows (45 slots) + a locked navigation row per page. */
public final class EnderChests implements Listener {
    public static final class Holder implements InventoryHolder {
        final UUID owner; final int page; Inventory inv;
        Holder(UUID owner, int page) { this.owner = owner; this.page = page; }
        @Override public Inventory getInventory() { return inv; }
    }
    private static final int STORAGE = 45, PREV = 45, NEXT = 53;
    private final Diamora pl;
    public EnderChests(Diamora pl) { this.pl = pl; }

    private int pages(UUID u) { return Math.max(1, pl.data.raw().getInt("ec." + u + ".pages", 1)); }
    private int maxPages() { return pl.cfgInt("max-ender-chest-pages", 10); }

    private void migrate(Player p) {
        UUID u = p.getUniqueId();
        if (pl.data.raw().getBoolean("ec." + u + ".migrated")) return;
        List<String> page1 = new ArrayList<>();
        ItemStack[] old = p.getEnderChest().getContents();
        for (int i = 0; i < STORAGE; i++) page1.add(i < old.length ? ser(old[i]) : "");
        pl.data.set("ec." + u + ".p1", page1);
        pl.data.set("ec." + u + ".migrated", true);
        p.getEnderChest().clear();
    }

    private static String ser(ItemStack i) {
        return i == null || i.getType().isAir() ? "" : Base64.getEncoder().encodeToString(i.serializeAsBytes());
    }

    public void open(Player p, int page) {
        migrate(p);
        int pages = pages(p.getUniqueId());
        page = Math.max(1, Math.min(page, pages));
        Holder h = new Holder(p.getUniqueId(), page);
        h.inv = Bukkit.createInventory(h, 54, Component.text("Ender Chest - Page " + page, NamedTextColor.DARK_PURPLE));
        List<String> l = pl.data.raw().getStringList("ec." + p.getUniqueId() + ".p" + page);
        for (int i = 0; i < Math.min(STORAGE, l.size()); i++)
            if (!l.get(i).isEmpty()) h.inv.setItem(i, ItemStack.deserializeBytes(Base64.getDecoder().decode(l.get(i))));
        nav(h);
        p.openInventory(h.inv);
    }

    private void save(Holder h) {
        List<String> l = new ArrayList<>();
        for (int i = 0; i < STORAGE; i++) l.add(ser(h.inv.getItem(i)));
        pl.data.set("ec." + h.owner + ".p" + h.page, l);
        pl.data.save();
    }

    private ItemStack pane(Material m, String name, NamedTextColor c, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text(name, c).decoration(TextDecoration.ITALIC, false));
        if (lore.length > 0) {
            List<Component> ls = new ArrayList<>();
            for (String s : lore) ls.add(Component.text(s, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            meta.lore(ls);
        }
        it.setItemMeta(meta);
        return it;
    }

    private void nav(Holder h) {
        for (int i = STORAGE; i < 54; i++) h.inv.setItem(i, pane(Material.GRAY_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY));
        h.inv.setItem(PREV, pane(Material.YELLOW_STAINED_GLASS_PANE, "Previous Page", NamedTextColor.YELLOW));
        boolean owned = h.page < pages(h.owner);
        if (owned) h.inv.setItem(NEXT, pane(Material.YELLOW_STAINED_GLASS_PANE, "Next Page", NamedTextColor.YELLOW));
        else if (pages(h.owner) >= maxPages()) h.inv.setItem(NEXT, pane(Material.YELLOW_STAINED_GLASS_PANE, "Next Page", NamedTextColor.YELLOW,
                "All pages unlocked."));
        else {
            int price = pages(h.owner); // page 2 = 1 COMP, page 3 = 2 COMP, page 4 = 3 COMP ...
            h.inv.setItem(NEXT, pane(Material.YELLOW_STAINED_GLASS_PANE, "Next Page", NamedTextColor.YELLOW,
                    "Price: " + price + " Compressed Kill Token" + (price == 1 ? "" : "s"), "Drag tokens here and left-click to buy."));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) return;
        Block b = e.getClickedBlock();
        if (b == null || b.getType() != Material.ENDER_CHEST) return;
        if (e.getPlayer().isSneaking() && e.getItem() != null) return; // let people place blocks on it
        e.setCancelled(true);
        e.getPlayer().playSound(e.getPlayer().getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 1f, 1f);
        open(e.getPlayer(), 1);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int raw = e.getRawSlot();
        if (raw < PREV || raw >= 54) return;            // normal storage / player inventory clicks
        e.setCancelled(true);                           // bottom row is permanent
        if (raw == PREV) {
            if (h.page <= 1) { p.sendActionBar(Component.text("You're already on the first page.", NamedTextColor.RED)); return; }
            Bukkit.getScheduler().runTask(pl, () -> open(p, h.page - 1));
        } else if (raw == NEXT) {
            int pages = pages(h.owner);
            if (h.page < pages) { Bukkit.getScheduler().runTask(pl, () -> open(p, h.page + 1)); return; }
            if (pages >= maxPages()) { p.sendActionBar(Component.text("You have the maximum number of pages.", NamedTextColor.RED)); return; }
            ItemStack cur = e.getCursor();
            if (e.getClick() == ClickType.LEFT && Items.of(cur) == Items.Def.COMPRESSED_KILL_TOKEN && cur.getAmount() >= pages) {
                ItemStack rest = cur.clone();
                rest.setAmount(cur.getAmount() - pages);
                p.setItemOnCursor(rest.getAmount() <= 0 ? null : rest);
                pl.data.set("ec." + h.owner + ".pages", pages + 1);
                nav(h);
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
                p.sendMessage(Component.text("You unlocked Ender Chest page " + (pages + 1) + "!", NamedTextColor.GREEN));
            } else {
                p.sendMessage(Component.text("Drag " + pages + " Compressed Kill Token" + (pages == 1 ? "" : "s") + " onto \"Next Page\" and left-click to unlock the next page.", NamedTextColor.YELLOW));
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder)) return;
        for (int s : e.getRawSlots()) if (s >= PREV && s < 54) { e.setCancelled(true); return; }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Holder h) save(h);
    }
}
