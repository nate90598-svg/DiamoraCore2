package net.diamora;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;
import java.util.stream.Collectors;

public final class Commands implements CommandExecutor, TabCompleter {
    private static final Set<Material> KIT_BANNED = EnumSet.of(Material.OBSIDIAN, Material.BLUE_ICE,
            Material.STONE_BRICK_WALL, Material.CHORUS_FRUIT, Material.WIND_CHARGE, Material.ENDER_PEARL);
    private static final List<String> PERMS = List.of("nick", "rename");
    private final Diamora pl;
    public Commands(Diamora pl) { this.pl = pl; }

    private static void err(CommandSender s, String m) { s.sendMessage(Component.text(m, NamedTextColor.RED)); }
    private static void ok(CommandSender s, String m) { s.sendMessage(Component.text(m, NamedTextColor.GREEN)); }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        switch (c.getName().toLowerCase()) {
            case "blockdecay" -> blockDecay(s, a);
            case "block" -> {
                if (a.length >= 2 && a[0].equalsIgnoreCase("decay")) blockDecay(s, Arrays.copyOfRange(a, 1, a.length));
                else err(s, "Usage: /block decay <start|stop>");
            }
            case "noblockzone" -> noBlockZone(s, a);
            case "onevsoneroom" -> room(s, a);
            case "markplaced" -> markPlaced(s, a);
            case "stats" -> stats(s, a);
            case "thescoreboard" -> scoreboard(s, a);
            case "settings" -> { if (s instanceof Player p) pl.settingsGui.open(p); else err(s, "Players only."); }
            case "kits" -> {
                if (s instanceof Player kp && pl.combat.inCombat(kp)) err(s, "You can't use kit commands while in combat.");
                else s.sendMessage(Component.text("Kit commands: /kit  /kit save  /kit load", NamedTextColor.AQUA));
            }
            case "kit" -> kit(s, a);
            case "permsgive" -> perms(s, a, true);
            case "permsdelete" -> perms(s, a, false);
            case "nick" -> nick(s, a);
            case "rename" -> rename(s, a);
            case "item" -> item(s, a);
            case "villagertraderspawn" -> spawnTrader(s, a);
            case "edittrades" -> editTrades(s, a);
            case "noabilityzone" -> noAbilityZone(s, a);
            case "bounty" -> bounty(s, a);
            case "trade" -> trade(s, a);
            case "spawn" -> spawn(s);
            case "setspawn" -> setSpawn(s);
            case "cooldown" -> cooldown(s, a);
            case "diamorarestart" -> restart(s, a);
            case "prefix" -> prefix(s, a);
            case "nobreak" -> noBreak(s, a);
            case "onevsoneroomsettings" -> roomSettings(s, a);
            case "information" -> { if (s instanceof Player ip) Info.open(ip); else err(s, "Players only."); }
            case "xpdebug" -> {
                pl.xpDebug = !pl.xpDebug;
                ok(s, "XP bottle debug logging " + (pl.xpDebug ? "ON - throw bottles and watch the console." : "OFF."));
            }
            default -> { return false; }
        }
        return true;
    }

    // ---------------------------------------------------------------- admin world commands
    private void blockDecay(CommandSender s, String[] a) {
        if (a.length < 1) { err(s, "Usage: /blockdecay <start|stop>"); return; }
        if (a[0].equalsIgnoreCase("start")) {
            pl.data.setDecay(true);
            ok(s, "Block decay started. Blocks placed from now on vanish after "
                    + pl.getConfig().getLong("block-decay-seconds", 60) + "s (creative placements are exempt).");
        } else if (a[0].equalsIgnoreCase("stop")) {
            pl.data.setDecay(false);
            ok(s, "Block decay stopped.");
        } else err(s, "Usage: /blockdecay <start|stop>");
    }

    private int coord(String s, double base) {
        if (s.startsWith("~")) return (int) Math.floor(base + (s.length() > 1 ? Double.parseDouble(s.substring(1)) : 0));
        return (int) Math.floor(Double.parseDouble(s));
    }
    private int[] coords(Player p, String[] a, int off) {
        if (a.length < off + 6) return null;
        try {
            Location l = p.getLocation();
            return new int[]{coord(a[off], l.getX()), coord(a[off + 1], l.getY()), coord(a[off + 2], l.getZ()),
                    coord(a[off + 3], l.getX()), coord(a[off + 4], l.getY()), coord(a[off + 5], l.getZ())};
        } catch (NumberFormatException ex) { return null; }
    }

    private void noBlockZone(CommandSender s, String[] a) {
        if (a.length >= 1 && a[0].equalsIgnoreCase("list")) {
            if (pl.data.nozones.isEmpty()) { s.sendMessage(Component.text("No zones.", NamedTextColor.GRAY)); return; }
            for (int i = 0; i < pl.data.nozones.size(); i++) s.sendMessage(Component.text((i + 1) + ". " + pl.data.nozones.get(i).ser(), NamedTextColor.GRAY));
            return;
        }
        if (a.length >= 2 && a[0].equalsIgnoreCase("remove")) {
            try {
                int i = Integer.parseInt(a[1]) - 1;
                pl.data.nozones.remove(i);
                pl.data.markDirty();
                ok(s, "Zone removed.");
            } catch (Exception ex) { err(s, "Invalid zone number."); }
            return;
        }
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        int[] c = coords(p, a, 0);
        if (c == null) { err(s, "Usage: /noblockzone <x> <y> <z> <x> <y> <z>  (also: list, remove <n>)"); return; }
        pl.data.nozones.add(Region.of(p.getWorld().getName(), c[0], c[1], c[2], c[3], c[4], c[5]));
        pl.data.markDirty();
        ok(s, "No-block zone created. Only creative players can place blocks there.");
    }

    private void noAbilityZone(CommandSender s, String[] a) {
        if (a.length >= 1 && a[0].equalsIgnoreCase("list")) {
            if (pl.data.noability.isEmpty()) { s.sendMessage(Component.text("No zones.", NamedTextColor.GRAY)); return; }
            for (int i = 0; i < pl.data.noability.size(); i++) s.sendMessage(Component.text((i + 1) + ". " + pl.data.noability.get(i).ser(), NamedTextColor.GRAY));
            return;
        }
        if (a.length >= 2 && a[0].equalsIgnoreCase("remove")) {
            try {
                int i = Integer.parseInt(a[1]) - 1;
                pl.data.noability.remove(i);
                pl.data.markDirty();
                ok(s, "Zone removed.");
            } catch (Exception ex) { err(s, "Invalid zone number."); }
            return;
        }
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        int[] c = coords(p, a, 0);
        if (c == null) { err(s, "Usage: /noabilityzone <x> <y> <z> <x> <y> <z>  (also: list, remove <n>)"); return; }
        pl.data.noability.add(Region.of(p.getWorld().getName(), c[0], c[1], c[2], c[3], c[4], c[5]));
        pl.data.markDirty();
        ok(s, "No-ability zone created. Abilities can't be used there.");
    }

    private void room(CommandSender s, String[] a) {
        if (a.length < 1) { err(s, "Usage: /onevsoneroom <create|delete|list> ..."); return; }
        switch (a[0].toLowerCase()) {
            case "create" -> {
                if (!(s instanceof Player p)) { err(s, "Players only."); return; }
                if (a.length < 8 || !a[1].matches("[A-Za-z0-9_-]+")) { err(s, "Usage: /onevsoneroom create <name> <x y z x y z>"); return; }
                int[] c = coords(p, a, 2);
                if (c == null) { err(s, "Invalid coordinates."); return; }
                pl.data.rooms.put(a[1], Region.of(p.getWorld().getName(), c[0], c[1], c[2], c[3], c[4], c[5]));
                pl.data.markDirty();
                ok(s, "1v1 room '" + a[1] + "' created.");
            }
            case "delete" -> {
                if (a.length < 2 || pl.data.rooms.remove(a[1]) == null) { err(s, "No such room."); return; }
                pl.data.set("roomsettings." + a[1], null);
                ok(s, "Room deleted.");
            }
            case "list" -> s.sendMessage(Component.text("Rooms: " + String.join(", ", pl.data.rooms.keySet()), NamedTextColor.GRAY));
            default -> err(s, "Usage: /onevsoneroom <create|delete|list> ...");
        }
    }

    private void markPlaced(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        int[] c = coords(p, a, 0);
        if (c == null) { err(s, "Usage: /markplaced <x y z x y z>"); return; }
        Region r = Region.of(p.getWorld().getName(), c[0], c[1], c[2], c[3], c[4], c[5]);
        if (r.volume() > 2_000_000L) { err(s, "Region too large (max 2,000,000 blocks)."); return; }
        World w = p.getWorld();
        int n = 0;
        for (int x = r.x1(); x <= r.x2(); x++) for (int y = r.y1(); y <= r.y2(); y++) for (int z = r.z1(); z <= r.z2(); z++) {
            Block b = w.getBlockAt(x, y, z);
            if (!b.getType().isAir()) { pl.tracker.mark(b); n++; }
        }
        ok(s, "Marked " + n + " blocks as destructible by the Axe of Eruption.");
    }

    // ---------------------------------------------------------------- player commands
    private void stats(CommandSender s, String[] a) {
        UUID u; String name;
        if (a.length == 0) {
            if (!(s instanceof Player self)) { err(s, "Specify a player."); return; }
            u = self.getUniqueId(); name = self.getName();
        } else {
            u = pl.resolve(a[0]);
            if (u == null) { err(s, "Player not found."); return; }
            name = pl.data.nameOf(u);
            boolean isSelf = s instanceof Player sp && sp.getUniqueId().equals(u);
            if (!isSelf && !pl.data.setting(u, "stats") && !s.isOp()) { err(s, "That player has hidden their stats."); return; }
        }
        int k = pl.data.kills(u), d = pl.data.deaths(u);
        double kd = d == 0 ? k : (double) k / d;
        s.sendMessage(Component.text(name + "'s Stats", NamedTextColor.AQUA, TextDecoration.BOLD));
        s.sendMessage(Component.text("Kills: ", NamedTextColor.GOLD).append(Component.text(k, NamedTextColor.GREEN)));
        s.sendMessage(Component.text("Deaths: ", NamedTextColor.GOLD).append(Component.text(d, NamedTextColor.GREEN)));
        s.sendMessage(Component.text("K/D Ratio: ", NamedTextColor.GOLD).append(Component.text(String.format("%.2f", kd), NamedTextColor.GREEN)));
    }

    private void scoreboard(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        if (a.length < 1 || !(a[0].equalsIgnoreCase("on") || a[0].equalsIgnoreCase("off"))) { err(s, "Usage: /thescoreboard <on|off>"); return; }
        boolean on = a[0].equalsIgnoreCase("on");
        pl.data.setSetting(p.getUniqueId(), "scoreboard", on);
        if (on) pl.boards.enable(p); else pl.boards.disable(p);
        ok(s, "Scoreboard turned " + (on ? "on" : "off") + ".");
    }

    // ---------------------------------------------------------------- kits
    private void kit(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        if (pl.combat.inCombat(p)) { err(s, "You can't use kit commands while in combat."); return; }
        String sub = a.length > 0 ? a[0].toLowerCase() : "";
        switch (sub) {
            case "" -> {
                ItemStack[] k = pl.data.getKit("server");
                if (k == null) { err(s, "No kit has been set up yet."); return; }
                p.getInventory().setContents(k);
                ok(s, "Kit equipped.");
            }
            case "save" -> {
                Set<String> bad = new LinkedHashSet<>();
                ItemStack[] contents = p.getInventory().getContents();
                boolean strip = pl.getConfig().getString("kit-save-mode", "block").equalsIgnoreCase("strip");
                for (int i = 0; i < contents.length; i++) {
                    ItemStack it = contents[i];
                    if (it == null) continue;
                    Items.Def d = Items.of(it);
                    if (d != null || KIT_BANNED.contains(it.getType())) {
                        bad.add(d != null ? d.name : prettify(it.getType()));
                        if (strip) contents[i] = null;
                    }
                }
                if (!bad.isEmpty() && !strip) {
                    err(s, "You can't save a kit while carrying: " + String.join(", ", bad) + ". Remove them and try again.");
                    return;
                }
                pl.data.setKit("player." + p.getUniqueId(), contents);
                ok(s, "Kit layout saved." + (strip && !bad.isEmpty() ? " (Skipped: " + String.join(", ", bad) + ")" : ""));
            }
            case "load" -> {
                ItemStack[] k = pl.data.getKit("player." + p.getUniqueId());
                if (k == null) { err(s, "You haven't saved a kit yet. Use /kit save."); return; }
                p.getInventory().setContents(k);
                ok(s, "Your saved kit has been loaded.");
            }
            case "import" -> {
                if (!p.isOp()) { err(s, "Only operators can import a kit."); return; }
                pl.data.setKit("server", p.getInventory().getContents());
                pl.data.save();
                ok(s, "Your inventory is now the server kit.");
            }
            default -> err(s, "Usage: /kit [save|load|import]");
        }
    }

    private static String prettify(Material m) {
        String[] w = m.name().toLowerCase().split("_");
        StringBuilder sb = new StringBuilder();
        for (String x : w) sb.append(Character.toUpperCase(x.charAt(0))).append(x.substring(1)).append(' ');
        return sb.toString().trim();
    }

    // ---------------------------------------------------------------- perms / nick / rename / item
    private void perms(CommandSender s, String[] a, boolean give) {
        if (a.length < 2 || !PERMS.contains(a[0].toLowerCase())) { err(s, "Usage: /" + (give ? "permsgive" : "permsdelete") + " <nick|rename> <player>"); return; }
        UUID u = pl.resolve(a[1]);
        if (u == null) { err(s, "Player not found."); return; }
        if (give) pl.data.addPerm(u, a[0].toLowerCase()); else pl.data.removePerm(u, a[0].toLowerCase());
        ok(s, (give ? "Gave " : "Removed ") + "'" + a[0].toLowerCase() + "' " + (give ? "to " : "from ") + a[1] + ".");
    }

    private void nick(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        if (!pl.canUse(p, "nick")) { err(s, "You don't have permission to use /nick."); return; }
        if (pl.combat.inCombat(p)) { err(s, "You can't change your nick while in combat."); return; }
        if (a.length < 1) { err(s, "Usage: /nick <name|reset>"); return; }
        if (a[0].equalsIgnoreCase("reset") || a[0].equalsIgnoreCase("off")) {
            pl.data.setNick(p.getUniqueId(), null);
            pl.data.save();
            p.kick(Component.text("Rejoin for your nick to work.", NamedTextColor.YELLOW));
            return;
        }
        if (!a[0].matches("[A-Za-z0-9_]{3,16}")) { err(s, "Nicknames must be 3-16 characters: letters, numbers or underscores."); return; }
        if (NameFilter.isBlocked(pl, a[0])) { err(s, "That nickname contains language that isn't allowed."); return; }
        for (Player o : Bukkit.getOnlinePlayers())
            if (!o.equals(p) && o.getName().equalsIgnoreCase(a[0])) { err(s, "That name is in use."); return; }
        UUID owner = pl.data.findUuid(a[0]);
        if (owner != null && !owner.equals(p.getUniqueId()) && pl.data.nameOf(owner).equalsIgnoreCase(a[0])) { err(s, "That name belongs to another player."); return; }
        pl.data.setNick(p.getUniqueId(), a[0]);
        pl.data.alias(p.getUniqueId(), a[0]);
        pl.data.save();
        p.kick(Component.text("Rejoin for your nick to work.", NamedTextColor.YELLOW));
    }

    private void rename(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        if (!pl.canUse(p, "rename")) { err(s, "You don't have permission to use /rename."); return; }
        ItemStack it = p.getInventory().getItemInMainHand();
        if (it.getType().isAir()) { err(s, "Hold the item you want to rename."); return; }
        if (a.length < 1) { err(s, "Usage: /rename <name>  (supports & colour codes)"); return; }
        if (NameFilter.isBlocked(pl, String.join(" ", a))) { err(s, "That name contains language that isn't allowed."); return; }
        ItemMeta m = it.getItemMeta();
        m.displayName(LegacyComponentSerializer.legacyAmpersand().deserialize(String.join(" ", a)).decoration(TextDecoration.ITALIC, false));
        it.setItemMeta(m);
        ok(s, "Item renamed.");
    }

    private void item(CommandSender s, String[] a) {
        if (a.length < 3 || !a[0].equalsIgnoreCase("give")) { err(s, "Usage: /item give <player> <item> [amount]"); return; }
        Player t = Bukkit.getPlayerExact(a[1]);
        if (t == null) { err(s, "That player isn't online."); return; }
        Items.Def d = Items.byId(a[2]);
        if (d == null) { err(s, "Unknown item. Options: " + Arrays.stream(Items.Def.values()).map(x -> x.id).collect(Collectors.joining(", "))); return; }
        int amt = 1;
        if (a.length > 3) try { amt = Math.max(1, Math.min(64, Integer.parseInt(a[3]))); } catch (NumberFormatException ignored) {}
        boolean stackable = d.material == Material.NETHER_STAR || d.material == Material.SEA_LANTERN || d.material == Material.BEACON;
        for (int i = 0; i < (stackable ? 1 : amt); i++) {
            ItemStack it = Items.create(d);
            if (stackable) it.setAmount(amt);
            pl.give(t, it);
        }
        ok(s, "Gave " + amt + "x " + d.name + " to " + t.getName() + ".");
    }

    // ---------------------------------------------------------------- villager traders
    private void spawnTrader(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        if (a.length < 1 || !a[0].matches("[A-Za-z0-9_-]+")) { err(s, "Usage: /villagertraderspawn <name>"); return; }
        if (pl.data.trader(a[0]) != null && Bukkit.getEntity(pl.data.trader(a[0])) != null) { err(s, "A trader with that name already exists."); return; }
        Location l = p.getLocation().getBlock().getLocation().add(0.5, 0, 0.5);
        l.setYaw(p.getLocation().getYaw() + 180f);
        Villager v = p.getWorld().spawn(l, Villager.class, vi -> {
            vi.setAI(false);
            vi.setSilent(true);
            vi.setInvulnerable(true);
            vi.setPersistent(true);
            vi.setRemoveWhenFarAway(false);
            vi.setCollidable(false);
            vi.setProfession(Villager.Profession.LIBRARIAN);
            vi.setVillagerLevel(5);
            vi.customName(Component.text(a[0]));
            vi.setCustomNameVisible(true);
            vi.setRecipes(new ArrayList<>());
        });
        pl.data.setTrader(a[0], v.getUniqueId());
        ok(s, "Trader '" + a[0] + "' spawned. Use /edittrades " + a[0] + " to set its trades.");
    }

    private void editTrades(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        if (a.length < 1) { err(s, "Usage: /edittrades <name>"); return; }
        UUID id = pl.data.trader(a[0]);
        Entity e = id == null ? null : Bukkit.getEntity(id);
        if (!(e instanceof Villager v)) { err(s, "No loaded trader with that name (stand near it so its chunk is loaded)."); return; }
        pl.trades.open(p, v, a[0]);
    }

    // ---------------------------------------------------------------- bounty / trade / spawn
    private void bounty(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        if (a.length < 1) { err(s, "Usage: /bounty <player>"); return; }
        UUID u = pl.resolve(a[0]);
        if (u == null) { err(s, "Player not found."); return; }
        pl.bounties.open(p, u, pl.data.nameOf(u));
    }

    private void trade(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        if (a.length >= 2 && a[0].equalsIgnoreCase("accept")) pl.trading.accept(p, a[1]);
        else if (a.length >= 1) pl.trading.request(p, a[0]);
        else err(s, "Usage: /trade <player>");
    }

    private void spawn(CommandSender s) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        pl.spawns.start(p);
    }

    private void setSpawn(CommandSender s) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        pl.data.setSpawn(p.getLocation());
        pl.data.save();
        ok(s, "Spawn set (including your look direction).");
    }

    /** Kicks everyone (without combat-log deaths) and restarts/stops the server. */
    private void restart(CommandSender s, String[] a) {
        int secs = 0;
        if (a.length > 0) {
            try { secs = Math.max(0, Integer.parseInt(a[0])); }
            catch (NumberFormatException ex) { err(s, "Usage: /diamorarestart [seconds]"); return; }
        }
        if (pl.restarting) { err(s, "A restart is already in progress."); return; }
        pl.restarting = true;
        if (secs > 0) Bukkit.broadcast(Component.text("Server restarting in " + secs + " seconds...", NamedTextColor.YELLOW));
        ok(s, "Restarting" + (secs > 0 ? " in " + secs + "s" : " now") + ". Players in combat will not die.");
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            pl.combat.clearAll();
            for (Player p : Bukkit.getOnlinePlayers()) p.kick(Component.text("Server restarting. Rejoin in a moment!", NamedTextColor.YELLOW));
            Bukkit.getScheduler().runTaskLater(pl, () -> {
                if (pl.getConfig().getString("restart-method", "shutdown").equalsIgnoreCase("spigot")) Bukkit.spigot().restart();
                else Bukkit.shutdown();
            }, 40L);
        }, secs * 20L);
    }

    private void roomSettings(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { err(s, "Players only."); return; }
        if (a.length < 1) { err(s, "Usage: /onevsoneroomsettings <name>"); return; }
        if (!pl.data.rooms.containsKey(a[0])) { err(s, "No such room. Rooms: " + String.join(", ", pl.data.rooms.keySet())); return; }
        pl.roomSettings.open(p, a[0]);
    }

    private void noBreak(CommandSender s, String[] a) {
        String sub = a.length > 0 ? a[0].toLowerCase() : "now";
        switch (sub) {
            case "now", "on", "start" -> {
                pl.tracker.clearBreakable();
                pl.data.setNoBreak(true);
                pl.data.save();
                ok(s, "No-break is ON. Every block in the world right now is protected. From here on, blocks placed can be broken (and decay if block decay is on).");
            }
            case "off", "stop" -> {
                pl.data.setNoBreak(false);
                pl.data.save();
                ok(s, "No-break is OFF. Blocks can be broken normally again.");
            }
            default -> err(s, "Usage: /nobreak [now|off]");
        }
    }

    private void prefix(CommandSender s, String[] a) {
        if (a.length >= 2 && a[0].equalsIgnoreCase("remove")) {
            UUID u = pl.resolve(a[1]);
            if (u == null) { err(s, "Player not found."); return; }
            pl.data.removePrefix(u);
            Player o = Bukkit.getPlayer(u);
            if (o != null) pl.refreshTab(o);
            ok(s, "Removed " + a[1] + "'s prefix.");
            return;
        }
        if (a.length < 4 || !a[0].equalsIgnoreCase("give")) { err(s, "Usage: /prefix give <player> <color> <name>   (or /prefix remove <player>)"); return; }
        UUID u = pl.resolve(a[1]);
        if (u == null) { err(s, "Player not found."); return; }
        TextColor c = Diamora.parseColor(a[2]);
        if (c == null) { err(s, "Unknown colour. Try purple, dark_red, gold, aqua, pink, orange... or a hex like #ff00ff."); return; }
        String name = String.join(" ", Arrays.copyOfRange(a, 3, a.length)).trim();
        if (name.isEmpty() || name.length() > 16) { err(s, "The prefix must be 1-16 characters."); return; }
        pl.data.setPrefix(u, a[2].toLowerCase(), name);
        Player o = Bukkit.getPlayer(u);
        if (o != null) pl.refreshTab(o);
        ok(s, "Gave the prefix [" + name + "] to " + a[1] + " (tab list only).");
    }

    private void cooldown(CommandSender s, String[] a) {
        if (a.length < 2 || !a[0].equalsIgnoreCase("reset")) { err(s, "Usage: /cooldown reset <player>"); return; }
        Player t = Bukkit.getPlayerExact(a[1]);
        if (t == null) { err(s, "That player isn't online."); return; }
        for (Items.Def d : Items.Def.values()) if (d.ability) t.setCooldown(Items.create(d), 0);
        ok(s, "Reset all weapon cooldowns for " + t.getName() + ".");
        if (!t.equals(s)) t.sendMessage(Component.text("Your weapon cooldowns were reset.", NamedTextColor.GREEN));
    }

    // ---------------------------------------------------------------- tab completion
    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> out = new ArrayList<>();
        String n = c.getName().toLowerCase();
        if (a.length == 1) {
            switch (n) {
                case "blockdecay" -> out.addAll(List.of("start", "stop"));
                case "block" -> out.add("decay");
                case "noblockzone", "noabilityzone" -> out.addAll(List.of("list", "remove"));
                case "cooldown" -> out.add("reset");
                case "onevsoneroom" -> out.addAll(List.of("create", "delete", "list"));
                case "thescoreboard" -> out.addAll(List.of("on", "off"));
                case "kit" -> { out.addAll(List.of("save", "load")); if (s.isOp()) out.add("import"); }
                case "permsgive", "permsdelete" -> out.addAll(PERMS);
                case "prefix" -> out.addAll(List.of("give", "remove"));
                case "nobreak" -> out.addAll(List.of("now", "off"));
                case "onevsoneroomsettings" -> out.addAll(pl.data.rooms.keySet());
                case "item" -> out.add("give");
                case "stats", "bounty", "trade" -> Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
                default -> {}
            }
        } else if (a.length == 2) {
            switch (n) {
                case "permsgive", "permsdelete", "item", "cooldown", "prefix" -> Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
                case "block" -> out.addAll(List.of("start", "stop"));
                case "onevsoneroom" -> { if (a[0].equalsIgnoreCase("delete")) out.addAll(pl.data.rooms.keySet()); }
                default -> {}
            }
        } else if (a.length == 3 && n.equals("item")) {
            for (Items.Def d : Items.Def.values()) out.add(d.id);
        } else if (a.length == 3 && n.equals("prefix") && a[0].equalsIgnoreCase("give")) {
            out.addAll(List.of("purple", "pink", "orange", "red", "dark_red", "gold", "yellow", "green", "dark_green",
                    "aqua", "dark_aqua", "blue", "dark_blue", "gray", "dark_gray", "white", "black"));
        }
        String last = a.length == 0 ? "" : a[a.length - 1].toLowerCase();
        return out.stream().filter(x -> x.toLowerCase().startsWith(last)).collect(Collectors.toList());
    }
}
