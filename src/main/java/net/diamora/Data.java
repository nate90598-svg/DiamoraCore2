package net.diamora;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class Data {
    private final Diamora pl;
    private final File file;
    private final YamlConfiguration cfg;
    private boolean dirty;
    public final List<Region> nozones = new ArrayList<>();
    public final List<Region> noability = new ArrayList<>();
    public final Map<String, Region> rooms = new LinkedHashMap<>();

    public Data(Diamora pl) {
        this.pl = pl;
        pl.getDataFolder().mkdirs();
        file = new File(pl.getDataFolder(), "data.yml");
        cfg = YamlConfiguration.loadConfiguration(file);
        for (String s : cfg.getStringList("nozones")) { try { nozones.add(Region.parse(s)); } catch (Exception ignored) {} }
        for (String s : cfg.getStringList("noability")) { try { noability.add(Region.parse(s)); } catch (Exception ignored) {} }
        ConfigurationSection sec = cfg.getConfigurationSection("rooms");
        if (sec != null) for (String k : sec.getKeys(false)) { try { rooms.put(k, Region.parse(sec.getString(k))); } catch (Exception ignored) {} }
    }

    public YamlConfiguration raw() { return cfg; }
    public void set(String path, Object v) { cfg.set(path, v); dirty = true; }
    public void markDirty() { dirty = true; }

    private void persistRegions() {
        List<String> nz = new ArrayList<>();
        for (Region r : nozones) nz.add(r.ser());
        cfg.set("nozones", nz);
        List<String> na = new ArrayList<>();
        for (Region r : noability) na.add(r.ser());
        cfg.set("noability", na);
        cfg.set("rooms", null);
        for (Map.Entry<String, Region> e : rooms.entrySet()) cfg.set("rooms." + e.getKey(), e.getValue().ser());
    }
    public void save() {
        persistRegions();
        try { cfg.save(file); dirty = false; } catch (IOException ex) { pl.getLogger().warning("Could not save data.yml: " + ex.getMessage()); }
    }
    public void saveIfDirty() { if (dirty) save(); }

    // ---- stats ----
    public int kills(UUID u) { return cfg.getInt("stats." + u + ".kills"); }
    public int deaths(UUID u) { return cfg.getInt("stats." + u + ".deaths"); }
    public int streak(UUID u) { return cfg.getInt("stats." + u + ".streak"); }
    public void addKill(UUID u) { set("stats." + u + ".kills", kills(u) + 1); set("stats." + u + ".streak", streak(u) + 1); }
    public void addDeath(UUID u) { set("stats." + u + ".deaths", deaths(u) + 1); set("stats." + u + ".streak", 0); }
    public void indexName(UUID u, String realName) {
        set("names." + realName.toLowerCase(), u.toString());
        set("stats." + u + ".name", realName);
    }
    public void alias(UUID u, String name) { set("names." + name.toLowerCase(), u.toString()); }
    public UUID findUuid(String name) {
        String s = cfg.getString("names." + name.toLowerCase());
        return s == null ? null : UUID.fromString(s);
    }
    public String nameOf(UUID u) { return cfg.getString("stats." + u + ".name", "Unknown"); }

    // ---- settings ----
    public boolean setting(UUID u, String key) { return cfg.getBoolean("settings." + u + "." + key, true); }
    public boolean setting(UUID u, String key, boolean def) { return cfg.getBoolean("settings." + u + "." + key, def); }
    public void setSetting(UUID u, String key, boolean v) { set("settings." + u + "." + key, v); }

    // ---- perms ----
    public boolean hasPerm(UUID u, String perm) { return cfg.getStringList("perms." + u).contains(perm); }
    public void addPerm(UUID u, String perm) {
        List<String> l = new ArrayList<>(cfg.getStringList("perms." + u));
        if (!l.contains(perm)) l.add(perm);
        set("perms." + u, l);
    }
    public void removePerm(UUID u, String perm) {
        List<String> l = new ArrayList<>(cfg.getStringList("perms." + u));
        l.remove(perm);
        set("perms." + u, l);
    }

    // ---- nicks ----
    public String nick(UUID u) { return cfg.getString("nicks." + u); }
    public void setNick(UUID u, String nick) { set("nicks." + u, nick); }

    // ---- spawn ----
    public void setSpawn(Location l) {
        set("spawn.world", l.getWorld().getName());
        set("spawn.x", l.getX()); set("spawn.y", l.getY()); set("spawn.z", l.getZ());
        set("spawn.yaw", (double) l.getYaw()); set("spawn.pitch", (double) l.getPitch());
    }
    public Location spawn() {
        String w = cfg.getString("spawn.world");
        if (w == null) return null;
        World world = Bukkit.getWorld(w);
        if (world == null) return null;
        return new Location(world, cfg.getDouble("spawn.x"), cfg.getDouble("spawn.y"), cfg.getDouble("spawn.z"),
                (float) cfg.getDouble("spawn.yaw"), (float) cfg.getDouble("spawn.pitch"));
    }

    // ---- tab prefixes ----
    public String prefixName(UUID u) { return cfg.getString("prefix." + u + ".name"); }
    public String prefixColor(UUID u) { return cfg.getString("prefix." + u + ".color"); }
    public void setPrefix(UUID u, String color, String name) {
        set("prefix." + u + ".color", color);
        set("prefix." + u + ".name", name);
    }
    public void removePrefix(UUID u) { set("prefix." + u, null); }

    // ---- 1v1 room settings ----
    public boolean roomBuilding(String room) { return cfg.getBoolean("roomsettings." + room + ".building", true); }
    public void setRoomBuilding(String room, boolean v) { set("roomsettings." + room + ".building", v); }

    public Location roomSpawn(String room, World w) {
        String s = cfg.getString("roomsettings." + room + ".spawn");
        if (s == null) return null;
        try {
            String[] p = s.split(",");
            return new Location(w, Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]),
                    Float.parseFloat(p[3]), Float.parseFloat(p[4]));
        } catch (Exception ex) { return null; }
    }
    public void setRoomSpawn(String room, Location l) {
        set("roomsettings." + room + ".spawn", l.getX() + "," + l.getY() + "," + l.getZ() + "," + l.getYaw() + "," + l.getPitch());
    }
    public void clearRoomSpawn(String room) { set("roomsettings." + room + ".spawn", null); }

    // ---- no-break mode ----
    public boolean noBreak() { return cfg.getBoolean("nobreak.active", false); }
    public void setNoBreak(boolean b) { set("nobreak.active", b); }

    // ---- decay ----
    public boolean decayActive() { return cfg.getBoolean("decay.active", false); }
    public void setDecay(boolean b) { set("decay.active", b); }

    // ---- kits ----
    public void setKit(String key, ItemStack[] items) {
        List<String> l = new ArrayList<>();
        for (ItemStack i : items) l.add(i == null || i.getType().isAir() ? "" : Base64.getEncoder().encodeToString(i.serializeAsBytes()));
        set("kits." + key, l);
    }
    public ItemStack[] getKit(String key) {
        if (!cfg.contains("kits." + key)) return null;
        List<String> l = cfg.getStringList("kits." + key);
        ItemStack[] a = new ItemStack[l.size()];
        for (int i = 0; i < a.length; i++) {
            String s = l.get(i);
            a[i] = s.isEmpty() ? null : ItemStack.deserializeBytes(Base64.getDecoder().decode(s));
        }
        return a;
    }

    // ---- traders ----
    public UUID trader(String name) {
        String s = cfg.getString("traders." + name.toLowerCase());
        return s == null ? null : UUID.fromString(s);
    }
    public void setTrader(String name, UUID id) { set("traders." + name.toLowerCase(), id.toString()); }
}
