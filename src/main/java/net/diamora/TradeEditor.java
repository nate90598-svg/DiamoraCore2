package net.diamora;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Layout: each row holds 3 trades, each trade = [cost 1][cost 2 (optional)][result]. 18 trades max. */
public final class TradeEditor implements Listener {
    public static final class Holder implements InventoryHolder {
        UUID villager; Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }
    private final Diamora pl;
    public TradeEditor(Diamora pl) { this.pl = pl; }

    public void open(Player p, Villager v, String name) {
        Holder h = new Holder();
        h.villager = v.getUniqueId();
        h.inv = Bukkit.createInventory(h, 54, Component.text("Trades: " + name));
        List<MerchantRecipe> rs = v.getRecipes();
        for (int i = 0; i < Math.min(rs.size(), 18); i++) {
            MerchantRecipe r = rs.get(i);
            int base = (i / 3) * 9 + (i % 3) * 3;
            List<ItemStack> ing = r.getIngredients();
            if (ing.size() > 0) h.inv.setItem(base, ing.get(0));
            if (ing.size() > 1) h.inv.setItem(base + 1, ing.get(1));
            h.inv.setItem(base + 2, r.getResult());
        }
        p.openInventory(h.inv);
        for (String line : new String[]{
                "Trade editor - how it works:",
                "Each row holds 3 trades. A trade is 3 slots: [Cost 1] [Cost 2 (optional)] [Result].",
                "Put the items the player pays in the first slot(s) and what they get in the third.",
                "Close the menu to save. The items you place are copied into the trade, not returned to you."})
            p.sendMessage(Component.text(line, NamedTextColor.GRAY));
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        Entity en = Bukkit.getEntity(h.villager);
        if (!(en instanceof Villager v)) return;
        List<MerchantRecipe> out = new ArrayList<>();
        for (int row = 0; row < 6; row++) for (int t = 0; t < 3; t++) {
            int base = row * 9 + t * 3;
            ItemStack a = h.inv.getItem(base), b = h.inv.getItem(base + 1), r = h.inv.getItem(base + 2);
            if (a == null || a.getType().isAir() || r == null || r.getType().isAir()) continue;
            MerchantRecipe mr = new MerchantRecipe(r.clone(), 0, Integer.MAX_VALUE, false);
            mr.addIngredient(a.clone());
            if (b != null && !b.getType().isAir()) mr.addIngredient(b.clone());
            out.add(mr);
        }
        v.setRecipes(out);
        if (e.getPlayer() instanceof Player p) p.sendMessage(Component.text("Saved " + out.size() + " trade(s).", NamedTextColor.GREEN));
    }
}
