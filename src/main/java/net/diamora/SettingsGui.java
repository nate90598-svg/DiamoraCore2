package net.diamora;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

public final class SettingsGui implements Listener {
    public static final class Holder implements InventoryHolder {
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    private static final String[] KEYS = {"msg", "scoreboard", "stats", "fability"};
    private static final boolean[] DEFAULTS = {true, true, true, false};
    private static final String[] NAMES = {"Private Messages", "Scoreboard", "Show My Stats", "F Key Abilities (instead of Shift + Right Click)"};
    private static final Material[] ICONS = {Material.WRITABLE_BOOK, Material.OAK_SIGN, Material.BOOK, Material.BLAZE_ROD};
    private static final int[] SLOTS = {10, 12, 14, 16};

    private final Diamora pl;
    public SettingsGui(Diamora pl) { this.pl = pl; }

    public void open(Player p) {
        Holder h = new Holder();
        h.inv = Bukkit.createInventory(h, 27, Component.text("Settings", NamedTextColor.DARK_GRAY));
        render(p, h.inv);
        p.openInventory(h.inv);
    }

    private void render(Player p, Inventory inv) {
        for (int i = 0; i < KEYS.length; i++) {
            boolean on = pl.data.setting(p.getUniqueId(), KEYS[i], DEFAULTS[i]);
            inv.setItem(SLOTS[i], item(ICONS[i], Component.text(NAMES[i], NamedTextColor.AQUA),
                    "Click to toggle"));
            inv.setItem(SLOTS[i] + 9, item(on ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE,
                    Component.text(on ? "ON" : "OFF", on ? NamedTextColor.GREEN : NamedTextColor.RED), "Click to toggle"));
        }
    }

    private ItemStack item(Material m, Component name, String lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(name.decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text(lore, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        it.setItemMeta(meta);
        return it;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getRawSlot() >= 27) return;
        for (int i = 0; i < KEYS.length; i++) {
            if (e.getRawSlot() == SLOTS[i] || e.getRawSlot() == SLOTS[i] + 9) {
                boolean now = !pl.data.setting(p.getUniqueId(), KEYS[i], DEFAULTS[i]);
                pl.data.setSetting(p.getUniqueId(), KEYS[i], now);
                if (KEYS[i].equals("scoreboard")) { if (now) pl.boards.enable(p); else pl.boards.disable(p); }
                render(p, h.inv);
                return;
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }
}
