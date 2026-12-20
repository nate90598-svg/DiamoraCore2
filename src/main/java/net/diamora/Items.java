package net.diamora;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.UseCooldownComponent;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

public final class Items {
    public static final NamespacedKey KEY = new NamespacedKey("diamora", "item");
    private static Diamora plugin;
    public static void init(Diamora p) { plugin = p; }

    public enum Def {
        DASH_SWORD("dash_sword", Material.NETHERITE_SWORD, NamedTextColor.GREEN, "Dash Sword", true, true, 15,
                "A huge burst forward in the direction you face,", "then gravity takes over."),
        BOLT_SWORD("bolt_sword", Material.NETHERITE_SWORD, NamedTextColor.YELLOW, "Bolt Sword", true, false, 0,
                "Passive: 20% chance on hit to strike your", "opponent with lightning (1 heart, ignores armor)."),
        AXE_OF_LIFE("axe_of_life", Material.NETHERITE_AXE, NamedTextColor.WHITE, "Axe of Life", true, true, 45,
                "Ability: the next 2 hits dealt to you", "do no damage."),
        PUNCH_BOW("punch_bow", Material.BOW, TextColor.color(0xFF8C00), "Punch Bow", false, false, 0,
                "Power V, Flame, Punch II, Infinity.", "Not unbreakable."),
        EXHAUSTION_SWORD("exhaustion_sword", Material.NETHERITE_SWORD, NamedTextColor.GRAY, "Exhaustion Sword", true, true, 30,
                "Ability: your last tagged player (within 5s)", "gets Slowness, Blindness and can't crit for 3s."),
        AXE_OF_ERUPTION("axe_of_eruption", Material.NETHERITE_AXE, NamedTextColor.DARK_RED, "Axe of Eruption", true, true, 45,
                "Ability: blow up nearby player-placed blocks", "and launch nearby players away."),
        AXE_OF_DEFIANCE("axe_of_defiance", Material.NETHERITE_AXE, NamedTextColor.BLUE, "Axe of Defiance", true, false, 0,
                "Passive: the lower your health, the less", "damage you take (10% / 25% / 40%)."),
        RESTRICTION_SWORD("restriction_sword", Material.NETHERITE_SWORD, NamedTextColor.DARK_PURPLE, "Restriction Sword", true, true, 30,
                "Ability: your last tagged player (within 5s)", "can't place blocks for 5 seconds."),
        CHAIN_SWORD("chain_sword", Material.NETHERITE_SWORD, NamedTextColor.DARK_GREEN, "Chain Sword", true, false, 0,
                "Passive: chain crits on one player. After 3 in a row", "each crit hits harder (x1.10, x1.15, x1.20 ...)."),
        KILL_TOKEN("kill_token", Material.NETHER_STAR, NamedTextColor.DARK_BLUE, "Kill Token", false, false, 0,
                "Dropped when a player dies."),
        COMPRESSED_KILL_TOKEN("compressed_kill_token", Material.SEA_LANTERN, NamedTextColor.YELLOW, "Compressed Kill Token", false, false, 0,
                "Used to buy Ender Chest pages.", "Can't be placed."),
        KILL_TOKEN_BEACON("kill_token_beacon", Material.BEACON, NamedTextColor.YELLOW, "Kill Token Beacon", false, false, 0,
                "Can't be placed."),
        ALL_IN_ONE("all_in_one", Material.SPLASH_POTION, NamedTextColor.LIGHT_PURPLE, "All-In-One Potion", false, false, 0,
                "Splash for 8 min of Invisibility, Weaving,", "Speed and Fire Resistance, plus 3 min of Strength II.");

        public final String id; public final Material material; public final TextColor color; public final String name;
        public final boolean unbreakable, ability; public final int cooldown; public final String[] desc;
        Def(String id, Material m, TextColor c, String name, boolean unb, boolean ab, int cd, String... desc) {
            this.id = id; this.material = m; this.color = c; this.name = name; this.unbreakable = unb; this.ability = ab; this.cooldown = cd; this.desc = desc;
        }
    }

    public static Def byId(String id) {
        for (Def d : Def.values()) if (d.id.equalsIgnoreCase(id)) return d;
        return null;
    }

    public static Def of(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        String id = it.getItemMeta().getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
        return id == null ? null : byId(id);
    }

    public static int cooldownSeconds(Def d) {
        return plugin == null ? d.cooldown : plugin.getConfig().getInt("cooldowns." + d.id, d.cooldown);
    }

    public static ItemStack create(Def d) {
        ItemStack it = new ItemStack(d.material);
        ItemMeta m = it.getItemMeta();
        m.displayName(Component.text(d.name, d.color).decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        for (String s : d.desc) lore.add(Component.text(s, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        if (d.ability) lore.add(Component.text("Cooldown: " + cooldownSeconds(d) + "s", NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, false));
        m.lore(lore);
        m.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, d.id);
        if (d.unbreakable) m.setUnbreakable(true);

        String mat = d.material.name();
        if (mat.endsWith("_SWORD")) {
            m.addEnchant(Enchantment.SHARPNESS, 5, true);
            m.addEnchant(Enchantment.FIRE_ASPECT, 2, true);
        } else if (mat.endsWith("_AXE")) {
            m.addEnchant(Enchantment.SHARPNESS, 5, true);
        } else if (d == Def.PUNCH_BOW) {
            m.addEnchant(Enchantment.POWER, 5, true);
            m.addEnchant(Enchantment.FLAME, 1, true);
            m.addEnchant(Enchantment.PUNCH, 2, true);
            m.addEnchant(Enchantment.UNBREAKING, 3, true);
            m.addEnchant(Enchantment.INFINITY, 1, true);
        }
        if (m instanceof org.bukkit.inventory.meta.PotionMeta pm) {
            pm.setColor(org.bukkit.Color.PURPLE);
            pm.addCustomEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.INVISIBILITY, 9600, 0), true);
            pm.addCustomEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.WEAVING, 9600, 0), true);
            pm.addCustomEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SPEED, 9600, 0), true);
            pm.addCustomEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.FIRE_RESISTANCE, 9600, 0), true);
            pm.addCustomEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.STRENGTH, 3600, 1), true);
        }
        if (d.ability) { // per-weapon cooldown group => shows in the hotbar like a pearl cooldown
            UseCooldownComponent uc = m.getUseCooldown();
            uc.setCooldownSeconds(1f);
            uc.setCooldownGroup(new NamespacedKey("diamora", "cd_" + d.id));
            m.setUseCooldown(uc);
        }
        it.setItemMeta(m);
        return it;
    }

    public static final java.util.Set<Material> BANNED = java.util.EnumSet.of(Material.OBSIDIAN, Material.BLUE_ICE,
            Material.STONE_BRICK_WALL, Material.CHORUS_FRUIT, Material.WIND_CHARGE, Material.ENDER_PEARL);

    /** Items that can't be /kit saved: custom items, obsidian, blue ice, stone brick walls, chorus fruit, wind charges, pearls. */
    public static boolean isForbidden(ItemStack it) {
        return it != null && !it.getType().isAir() && (of(it) != null || BANNED.contains(it.getType()));
    }

    public static boolean isSword(ItemStack it) {
        return it != null && it.getType().name().endsWith("_SWORD");
    }

    /** Every vanilla sword gets Sharp V + Fire Aspect II, every axe Sharp V. */
    public static void upgradeVanilla(ItemStack it) {
        if (it == null || it.getType().isAir() || of(it) != null) return;
        String n = it.getType().name();
        boolean sword = n.endsWith("_SWORD"), axe = n.endsWith("_AXE");
        if (!sword && !axe) return;
        if (it.getEnchantmentLevel(Enchantment.SHARPNESS) >= 5 && (!sword || it.getEnchantmentLevel(Enchantment.FIRE_ASPECT) >= 2)) return;
        it.addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
        if (sword) it.addUnsafeEnchantment(Enchantment.FIRE_ASPECT, 2);
    }
}
