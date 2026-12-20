package net.diamora;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** /onevsoneroomsettings <name>: building toggle, spawn point and corners/size of a 1v1 room. */
public final class RoomSettingsGui implements Listener {
    public static final class Holder implements InventoryHolder {
        final String room; Inventory inv;
        Holder(String room) { this.room = room; }
        @Override public Inventory getInventory() { return inv; }
    }
    private record Pending(String room, boolean spawn, long expires) {}

    private static final int ICON = 11, STATUS = 20, SPAWN = 13, CORNERS = 15;
    private final Diamora pl;
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();
    public RoomSettingsGui(Diamora pl) { this.pl = pl; }

    public void open(Player p, String room) {
        Holder h = new Holder(room);
        h.inv = Bukkit.createInventory(h, 27, Component.text("1v1 Room: " + room, NamedTextColor.DARK_GRAY));
        render(h);
        p.openInventory(h.inv);
    }

    private ItemStack item(Material m, Component name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(name.decoration(TextDecoration.ITALIC, false));
        meta.lore(Arrays.stream(lore)
                .map(s -> Component.text(s, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)).toList());
        it.setItemMeta(meta);
        return it;
    }

    private static String fmt(double d) { return String.format("%.1f", d); }

    private void render(Holder h) {
        boolean on = pl.data.roomBuilding(h.room);
        Region r = pl.data.rooms.get(h.room);
        h.inv.setItem(ICON, item(Material.BRICKS, Component.text("Building", NamedTextColor.AQUA),
                "Lets players place and break blocks", "inside this room (creative always can).", "Click to toggle."));
        h.inv.setItem(STATUS, item(on ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE,
                Component.text(on ? "Building: ON" : "Building: OFF", on ? NamedTextColor.GREEN : NamedTextColor.RED), "Click to toggle."));

        String spawnNow = "Auto: center of the room floor";
        if (r != null && Bukkit.getWorld(r.world()) != null) {
            Location s = pl.data.roomSpawn(h.room, Bukkit.getWorld(r.world()));
            if (s != null) spawnNow = fmt(s.getX()) + " " + fmt(s.getY()) + " " + fmt(s.getZ());
        }
        h.inv.setItem(SPAWN, item(Material.PAPER, Component.text("Spawn Point", NamedTextColor.YELLOW),
                "Where players are teleported when", "they walk into the room.", "Current: " + spawnNow,
                "Left-click: type new coords in chat.", "Right-click: reset to automatic."));

        String corners = "Unknown", size = "";
        if (r != null) {
            corners = r.x1() + " " + r.y1() + " " + r.z1() + "  to  " + r.x2() + " " + r.y2() + " " + r.z2();
            size = "Size: " + (r.x2() - r.x1() + 1) + " x " + (r.y2() - r.y1() + 1) + " x " + (r.z2() - r.z1() + 1) + " blocks";
        }
        h.inv.setItem(CORNERS, item(Material.MAP, Component.text("Corners & Size", NamedTextColor.GOLD),
                "The two opposite corners that define", "the room's walls and size.", "Current: " + corners, size,
                "Click: type the 2 corners in chat."));
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int slot = e.getRawSlot();
        if (slot == ICON || slot == STATUS) {
            pl.data.setRoomBuilding(h.room, !pl.data.roomBuilding(h.room));
            render(h);
        } else if (slot == SPAWN) {
            if (e.getClick() == ClickType.RIGHT) {
                pl.data.clearRoomSpawn(h.room);
                render(h);
                return;
            }
            prompt(p, h.room, true, "Type the spawn coordinates in chat: x y z  (optionally yaw pitch).\n"
                    + "Use ~ for relative to you, or type \"here\" to use your current position. Type \"cancel\" to stop.");
        } else if (slot == CORNERS) {
            prompt(p, h.room, false, "Type the two corners in chat: x1 y1 z1 x2 y2 z2  (opposite corners of the room).\n"
                    + "Use ~ for relative to you. This changes the room's walls and size. Type \"cancel\" to stop.");
        }
    }

    private void prompt(Player p, String room, boolean spawn, String text) {
        p.closeInventory();
        pending.put(p.getUniqueId(), new Pending(room, spawn, System.currentTimeMillis() + 60_000L));
        p.sendMessage(Component.text("[" + room + "] " + text, NamedTextColor.YELLOW));
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { pending.remove(e.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Pending pd = pending.get(e.getPlayer().getUniqueId());
        if (pd == null) return;
        pending.remove(e.getPlayer().getUniqueId());
        if (pd.expires() < System.currentTimeMillis()) return; // timed out: let the message through as normal chat
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message());
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(pl, () -> handle(p, pd, text));
    }

    private static double coord(String s, double base) {
        if (s.startsWith("~")) return base + (s.length() > 1 ? Double.parseDouble(s.substring(1)) : 0);
        return Double.parseDouble(s);
    }

    private void handle(Player p, Pending pd, String text) {
        String t = text.trim();
        if (t.equalsIgnoreCase("cancel")) {
            p.sendMessage(Component.text("Cancelled.", NamedTextColor.GRAY));
            open(p, pd.room());
            return;
        }
        Region r = pl.data.rooms.get(pd.room());
        World w = r == null ? null : Bukkit.getWorld(r.world());
        if (r == null || w == null) { p.sendMessage(Component.text("That room no longer exists.", NamedTextColor.RED)); return; }
        String[] tok = t.split("\\s+");
        Location me = p.getLocation();
        try {
            if (pd.spawn()) {
                Location l;
                if (tok[0].equalsIgnoreCase("here")) {
                    if (!me.getWorld().equals(w)) throw new IllegalArgumentException("world");
                    l = me.clone();
                } else {
                    if (tok.length < 3) throw new IllegalArgumentException("short");
                    double x = coord(tok[0], me.getX()), y = coord(tok[1], me.getY()), z = coord(tok[2], me.getZ());
                    float yaw = tok.length >= 5 ? (float) coord(tok[3], me.getYaw()) : me.getYaw();
                    float pitch = tok.length >= 5 ? (float) coord(tok[4], me.getPitch()) : me.getPitch();
                    l = new Location(w, x, y, z, yaw, pitch);
                }
                pl.data.setRoomSpawn(pd.room(), l);
                p.sendMessage(Component.text("Spawn point set to " + fmt(l.getX()) + " " + fmt(l.getY()) + " " + fmt(l.getZ()) + ".", NamedTextColor.GREEN));
                if (!r.contains(l)) p.sendMessage(Component.text("Note: that point is outside the room's current corners.", NamedTextColor.GOLD));
            } else {
                if (tok.length < 6) throw new IllegalArgumentException("short");
                int[] c = new int[6];
                double[] base = {me.getX(), me.getY(), me.getZ(), me.getX(), me.getY(), me.getZ()};
                for (int i = 0; i < 6; i++) c[i] = (int) Math.floor(coord(tok[i], base[i]));
                Region nr = Region.of(r.world(), c[0], c[1], c[2], c[3], c[4], c[5]);
                if (nr.volume() > 5_000_000L) { p.sendMessage(Component.text("That room is too large (max 5,000,000 blocks).", NamedTextColor.RED)); pending.put(p.getUniqueId(), new Pending(pd.room(), false, System.currentTimeMillis() + 60_000L)); return; }
                pl.data.rooms.put(pd.room(), nr);
                pl.data.markDirty();
                p.sendMessage(Component.text("Room updated: " + nr.x1() + " " + nr.y1() + " " + nr.z1() + " to " + nr.x2() + " " + nr.y2() + " " + nr.z2()
                        + " (" + (nr.x2() - nr.x1() + 1) + " x " + (nr.y2() - nr.y1() + 1) + " x " + (nr.z2() - nr.z1() + 1) + " blocks).", NamedTextColor.GREEN));
            }
            open(p, pd.room());
        } catch (IllegalArgumentException ex) {
            String fmt = pd.spawn() ? "x y z  (or \"here\")" : "x1 y1 z1 x2 y2 z2";
            p.sendMessage(Component.text(ex.getMessage() != null && ex.getMessage().equals("world")
                    ? "You must be in the room's world to use \"here\"."
                    : "I couldn't read that. Use: " + fmt + ". Try again, or type \"cancel\".", NamedTextColor.RED));
            pending.put(p.getUniqueId(), new Pending(pd.room(), pd.spawn(), System.currentTimeMillis() + 60_000L));
        }
    }
}
