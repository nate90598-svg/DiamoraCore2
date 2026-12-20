package net.diamora;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

/**
 * Layout (54 slots): top row = buttons (slot 0 = your accept pane, slot 8 = partner status),
 * columns 0-3 = YOUR offer, column 4 = divider, columns 5-8 = THEIR offer (read-only).
 * Clicking accept starts a 5 second confirmation; the trade runs once both players are confirmed.
 * Any change to either offer resets both confirmations.
 */
public final class Trading implements Listener {
    private static final int SLOTS = 20;
    private static final long DELAY = 5000L;

    private record Req(UUID from, long time) {}
    static final class Session {
        final Player[] players = new Player[2];
        final ItemStack[][] offer = new ItemStack[2][SLOTS];
        final long[] acceptAt = new long[2];
        final Inventory[] inv = new Inventory[2];
        boolean done;
    }
    public static final class Holder implements InventoryHolder {
        final Session s; final int side; Inventory inv;
        Holder(Session s, int side) { this.s = s; this.side = side; }
        @Override public Inventory getInventory() { return inv; }
    }

    private final Diamora pl;
    private final Map<UUID, Req> requests = new HashMap<>();
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Set<Session> active = new HashSet<>();

    public Trading(Diamora pl) {
        this.pl = pl;
        Bukkit.getScheduler().runTaskTimer(pl, this::tick, 10L, 10L);
    }

    private static void err(Player p, String m) { p.sendMessage(Component.text(m, NamedTextColor.RED)); }

    // ---------------------------------------------------------------- requests
    public void request(Player p, String name) {
        Player t = Bukkit.getPlayerExact(name);
        if (t == null) { err(p, "That player isn't online."); return; }
        if (t.equals(p)) { err(p, "You can't trade with yourself."); return; }
        if (pl.combat.inCombat(p)) { err(p, "You can't trade while in combat."); return; }
        if (pl.combat.inCombat(t)) { err(p, t.getName() + " is in combat and can't trade right now."); return; }
        if (sessions.containsKey(p.getUniqueId()) || sessions.containsKey(t.getUniqueId())) { err(p, "One of you is already trading."); return; }
        requests.put(t.getUniqueId(), new Req(p.getUniqueId(), System.currentTimeMillis()));
        t.sendMessage(Component.text(p.getName() + " Sent you a trade request", NamedTextColor.GOLD)
                .appendNewline()
                .append(Component.text("Click here to accept the trade", NamedTextColor.GREEN)
                        .decorate(TextDecoration.UNDERLINED)
                        .clickEvent(ClickEvent.runCommand("/trade accept " + p.getName()))
                        .hoverEvent(HoverEvent.showText(Component.text("Accept the trade with " + p.getName())))));
        p.sendMessage(Component.text("Trade request sent to " + t.getName() + ". It expires in 60 seconds.", NamedTextColor.GREEN));
    }

    public void accept(Player p, String senderName) {
        Req r = requests.get(p.getUniqueId());
        Player sender = Bukkit.getPlayerExact(senderName);
        if (r == null || sender == null || !r.from().equals(sender.getUniqueId()) || System.currentTimeMillis() - r.time() > 60_000L) {
            err(p, "That trade request has expired or doesn't exist.");
            return;
        }
        if (pl.combat.inCombat(p) || pl.combat.inCombat(sender)) { err(p, "You can't trade while in combat."); return; }
        if (sessions.containsKey(p.getUniqueId()) || sessions.containsKey(sender.getUniqueId())) { err(p, "One of you is already trading."); return; }
        requests.remove(p.getUniqueId());
        start(sender, p);
    }

    private void start(Player a, Player b) {
        Session s = new Session();
        s.players[0] = a; s.players[1] = b;
        for (int i = 0; i < 2; i++) {
            Holder h = new Holder(s, i);
            h.inv = Bukkit.createInventory(h, 54, Component.text("Trade with " + s.players[1 - i].getName()));
            s.inv[i] = h.inv;
            sessions.put(s.players[i].getUniqueId(), s);
        }
        active.add(s);
        render(s);
        a.openInventory(s.inv[0]);
        b.openInventory(s.inv[1]);
    }

    // ---------------------------------------------------------------- rendering
    private ItemStack pane(Material m, String name, NamedTextColor c, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text(name, c).decoration(TextDecoration.ITALIC, false));
        if (lore.length > 0) {
            List<Component> l = new ArrayList<>();
            for (String x : lore) l.add(Component.text(x, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            meta.lore(l);
        }
        it.setItemMeta(meta);
        return it;
    }

    private static boolean locked(Session s, int i, long now) { return s.acceptAt[i] > 0 && now >= s.acceptAt[i]; }

    private void render(Session s) {
        long now = System.currentTimeMillis();
        ItemStack gray = pane(Material.GRAY_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY);
        for (int i = 0; i < 2; i++) {
            int o = 1 - i;
            Inventory inv = s.inv[i];
            for (int sl = 0; sl < 9; sl++) inv.setItem(sl, gray);
            for (int r = 1; r <= 5; r++) inv.setItem(r * 9 + 4, gray);

            if (s.acceptAt[i] == 0) inv.setItem(0, pane(Material.GREEN_STAINED_GLASS_PANE, "Accept Trade", NamedTextColor.GREEN,
                    "Click to accept.", "It confirms after " + DELAY / 1000 + " seconds."));
            else if (!locked(s, i, now)) inv.setItem(0, pane(Material.YELLOW_STAINED_GLASS_PANE,
                    "Confirming... " + (int) Math.ceil((s.acceptAt[i] - now) / 1000.0) + "s", NamedTextColor.YELLOW, "Click to cancel."));
            else inv.setItem(0, pane(Material.LIME_STAINED_GLASS_PANE, "You accepted", NamedTextColor.GREEN, "Click to cancel."));

            String on = s.players[o].getName();
            if (s.acceptAt[o] == 0) inv.setItem(8, pane(Material.RED_STAINED_GLASS_PANE, on + " hasn't accepted", NamedTextColor.RED));
            else if (!locked(s, o, now)) inv.setItem(8, pane(Material.YELLOW_STAINED_GLASS_PANE, on + " is confirming...", NamedTextColor.YELLOW));
            else inv.setItem(8, pane(Material.LIME_STAINED_GLASS_PANE, on + " accepted", NamedTextColor.GREEN));

            for (int k = 0; k < SLOTS; k++) {
                int row = k / 4 + 1, col = k % 4;
                inv.setItem(row * 9 + col, s.offer[i][k]);
                inv.setItem(row * 9 + 5 + col, s.offer[o][k]);
            }
        }
    }

    private static int ownIndex(int raw) {
        int row = raw / 9, col = raw % 9;
        return (row >= 1 && row <= 5 && col <= 3) ? (row - 1) * 4 + col : -1;
    }

    private void changed(Session s) {
        s.acceptAt[0] = 0; s.acceptAt[1] = 0; // any change resets both confirmations
        render(s);
    }

    // ---------------------------------------------------------------- tick / finish
    private void tick() {
        long now = System.currentTimeMillis();
        for (Session s : new ArrayList<>(active)) {
            if (s.done) continue;
            if (!s.players[0].isOnline() || !s.players[1].isOnline()) { cancel(s, null, "Trade cancelled."); continue; }
            if (pl.combat.inCombat(s.players[0]) || pl.combat.inCombat(s.players[1])) { cancel(s, null, "Trade cancelled: a player entered combat."); continue; }
            if (locked(s, 0, now) && locked(s, 1, now)) { complete(s); continue; }
            render(s);
        }
    }

    private void finish(Session s) {
        s.done = true;
        active.remove(s);
        for (Player p : s.players) sessions.remove(p.getUniqueId());
    }

    private void complete(Session s) {
        finish(s);
        for (int i = 0; i < 2; i++) {
            for (int k = 0; k < SLOTS; k++) {
                if (s.offer[i][k] != null) pl.give(s.players[1 - i], s.offer[i][k]);
                s.offer[i][k] = null;
            }
        }
        for (Player p : s.players) {
            p.closeInventory();
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
            p.sendMessage(Component.text("Trade completed!", NamedTextColor.GREEN));
        }
    }

    private void cancel(Session s, Player closer, String msg) {
        if (s.done) return;
        finish(s);
        for (int i = 0; i < 2; i++) {
            for (int k = 0; k < SLOTS; k++) {
                if (s.offer[i][k] != null) pl.give(s.players[i], s.offer[i][k]);
                s.offer[i][k] = null;
            }
        }
        for (Player p : s.players) {
            if (!p.equals(closer)) p.closeInventory();
            p.sendMessage(Component.text(msg, NamedTextColor.RED));
        }
    }

    // ---------------------------------------------------------------- events
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Session s = h.s;
        if (s.done) return;
        int side = h.side, raw = e.getRawSlot();

        if (raw == 0) {
            s.acceptAt[side] = s.acceptAt[side] == 0 ? System.currentTimeMillis() + DELAY : 0;
            render(s);
            return;
        }
        if (raw >= 0 && raw < 54) {
            int idx = ownIndex(raw);
            if (idx < 0) return;
            ItemStack in = s.offer[side][idx];
            if (e.isShiftClick()) {
                if (in == null) return;
                pl.give(p, in);
                s.offer[side][idx] = null;
                changed(s);
                return;
            }
            ItemStack cur = e.getCursor();
            boolean curEmpty = cur == null || cur.getType().isAir();
            if (curEmpty && in == null) return;
            s.offer[side][idx] = curEmpty ? null : cur.clone();
            p.setItemOnCursor(in); // swap: you pick up whatever was in the slot
            changed(s);
        } else if (raw >= 54 && e.isShiftClick()) {
            ItemStack it = e.getCurrentItem();
            if (it == null || it.getType().isAir()) return;
            for (int k = 0; k < SLOTS; k++) {
                if (s.offer[side][k] == null) {
                    s.offer[side][k] = it.clone();
                    e.setCurrentItem(null);
                    changed(s);
                    return;
                }
            }
            p.sendActionBar(Component.text("Your offer is full.", NamedTextColor.RED));
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Holder h && !h.s.done && e.getPlayer() instanceof Player p)
            cancel(h.s, p, "Trade cancelled.");
    }
}
