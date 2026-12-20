package net.diamora;

import com.destroystokyo.paper.profile.PlayerProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class Diamora extends JavaPlugin {
    public Data data;
    public BlockTracker tracker;
    public EnderChests enderChests;
    public Boards boards;
    public WeaponListener weapons;
    public TradeEditor trades;
    public SettingsGui settingsGui;
    public RoomSettingsGui roomSettings;
    public Combat combat;
    public boolean xpDebug;
    public boolean restarting;
    public NameTags nametags;
    public SpawnManager spawns;
    public Bounties bounties;
    public Trading trading;

    private static final List<String> CMDS = List.of("blockdecay", "block", "noblockzone", "onevsoneroom", "markplaced",
            "stats", "thescoreboard", "settings", "kits", "kit", "permsgive", "permsdelete", "nick", "rename", "item",
            "villagertraderspawn", "edittrades", "noabilityzone", "bounty", "trade", "spawn", "setspawn", "cooldown", "xpdebug", "diamorarestart", "information", "prefix", "onevsoneroomsettings", "nobreak");

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Items.init(this);
        data = new Data(this);
        tracker = new BlockTracker(this);
        tracker.load();
        enderChests = new EnderChests(this);
        boards = new Boards(this);
        weapons = new WeaponListener(this);
        trades = new TradeEditor(this);
        settingsGui = new SettingsGui(this);
        roomSettings = new RoomSettingsGui(this);
        nametags = new NameTags(this);
        spawns = new SpawnManager(this);
        combat = new Combat(this);
        bounties = new Bounties(this);
        trading = new Trading(this);

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(weapons, this);
        pm.registerEvents(new WorldListener(this), this);
        pm.registerEvents(enderChests, this);
        pm.registerEvents(new MiscListener(this), this);
        pm.registerEvents(settingsGui, this);
        pm.registerEvents(roomSettings, this);
        pm.registerEvents(trades, this);
        pm.registerEvents(combat, this);
        pm.registerEvents(new XpDebug(this), this);
        pm.registerEvents(spawns, this);
        pm.registerEvents(bounties, this);
        pm.registerEvents(trading, this);

        Commands cmds = new Commands(this);
        for (String n : CMDS) {
            PluginCommand c = getCommand(n);
            if (c != null) { c.setExecutor(cmds); c.setTabCompleter(cmds); }
        }

        Bukkit.getScheduler().runTaskTimer(this, tracker::processDecay, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, boards::tick, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, weapons::upgradeTick, 40L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, data::saveIfDirty, 600L, 600L);
        getLogger().info("DiamoraCore enabled.");
    }

    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            var h = p.getOpenInventory().getTopInventory().getHolder();
            if (h instanceof EnderChests.Holder || h instanceof TradeEditor.Holder || h instanceof SettingsGui.Holder
                    || h instanceof Bounties.Holder || h instanceof Trading.Holder || h instanceof RoomSettingsGui.Holder) p.closeInventory();
        }
        restarting = true; // shutting down: nobody should die from combat-logging
        if (combat != null) combat.clearAll();
        if (nametags != null) nametags.shutdown();
        if (weapons != null) weapons.shutdown();
        if (tracker != null) tracker.save();
        if (data != null) data.save();
    }

    public int cfgInt(String p, int d) { return getConfig().getInt(p, d); }
    public double cfgD(String p, double d) { return getConfig().getDouble(p, d); }

    public void give(Player p, ItemStack it) {
        p.getInventory().addItem(it).values().forEach(r -> p.getWorld().dropItemNaturally(p.getLocation(), r));
    }

    public UUID resolve(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online.getUniqueId();
        return data.findUuid(name);
    }

    private static final Map<String, TextColor> COLOR_ALIASES = Map.of(
            "purple", NamedTextColor.DARK_PURPLE, "pink", NamedTextColor.LIGHT_PURPLE, "magenta", NamedTextColor.LIGHT_PURPLE,
            "orange", TextColor.color(0xFF8C00), "lime", NamedTextColor.GREEN, "cyan", NamedTextColor.AQUA,
            "grey", NamedTextColor.GRAY, "dark_grey", NamedTextColor.DARK_GRAY);

    /** Accepts Minecraft colour names (dark_red, gold...), a few aliases (purple, orange) or #RRGGBB. Null if unknown. */
    public static TextColor parseColor(String raw) {
        if (raw == null) return null;
        String s = raw.toLowerCase();
        TextColor a = COLOR_ALIASES.get(s);
        if (a != null) return a;
        NamedTextColor n = NamedTextColor.NAMES.value(s);
        if (n != null) return n;
        return s.startsWith("#") ? TextColor.fromHexString(s) : null;
    }

    /** Tab list only: "[PREFIX] name". Never touches join messages, chat or the nametag. */
    public void refreshTab(Player p) {
        refreshTab(p, PlainTextComponentSerializer.plainText().serialize(p.displayName()));
    }

    public void refreshTab(Player p, String name) {
        String pn = data.prefixName(p.getUniqueId());
        if (pn == null) { p.playerListName(Component.text(name)); return; }
        TextColor c = parseColor(data.prefixColor(p.getUniqueId()));
        p.playerListName(Component.text("[" + pn + "] ", c == null ? NamedTextColor.WHITE : c)
                .append(Component.text(name, NamedTextColor.WHITE)));
    }

    public boolean canUse(Player p, String perm) {
        return p.isOp() || data.hasPerm(p.getUniqueId(), perm);
    }

    /** nick == null resets to the real name. */
    public void applyNick(Player p, String nick) {
        String real = data.nameOf(p.getUniqueId());
        if (real.equals("Unknown")) real = p.getName();
        String target = nick == null ? real : nick;
        PlayerProfile old = p.getPlayerProfile();
        PlayerProfile np = Bukkit.createProfile(p.getUniqueId(), target);
        np.setProperties(old.getProperties()); // keep skin
        p.setPlayerProfile(np);
        p.displayName(Component.text(target));
        refreshTab(p, target);
        data.setNick(p.getUniqueId(), nick);
        if (nick != null) data.alias(p.getUniqueId(), nick);
    }
}
