package net.diamora;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

public final class WeaponListener implements Listener {
    private record Tag(UUID victim, long time) {}
    private static final class Chain { final UUID target; int crits; long last; Chain(UUID t) { target = t; } }

    private final Diamora pl;
    private final Random rng = new Random();
    private final Map<UUID, Long> lastShift = new HashMap<>();
    private final Map<UUID, Integer> lifeShield = new HashMap<>();
    private final Map<UUID, Integer> deathCount = new HashMap<>();
    private final Map<UUID, Tag> lastTag = new HashMap<>();
    private final Map<UUID, Long> noCritUntil = new HashMap<>();
    private final Map<UUID, Long> noPlaceUntil = new HashMap<>();
    private final Map<UUID, Chain> chain = new HashMap<>();

    public WeaponListener(Diamora pl) {
        this.pl = pl;
        Bukkit.getScheduler().runTaskTimer(pl, this::chainTick, 10L, 10L);
    }

    // ------------------------------------------------------------ helpers
    private static boolean isCrit(Player p) {
        return p.getFallDistance() > 0.0F && !p.isOnGround() && !p.isClimbing() && !p.isInWater()
                && !p.hasPotionEffect(PotionEffectType.BLINDNESS) && !p.isInsideVehicle()
                && !p.isSprinting() && p.getAttackCooldown() >= 0.848F;
    }

    private Items.Def held(Player p) { return Items.of(p.getInventory().getItemInMainHand()); }

    private boolean hasInHotbar(Player p, Items.Def d) {
        for (int i = 0; i < 9; i++) if (Items.of(p.getInventory().getItem(i)) == d) return true;
        return false;
    }

    private void trueDamage(LivingEntity t, double amount, Entity src) { trueDamage(t, amount, src, false); }

    private void trueDamage(LivingEntity t, double amount, Entity src, boolean noKnockback) {
        Bukkit.getScheduler().runTask(pl, () -> {
            if (!t.isValid() || t.isDead()) return;
            Vector before = t.getVelocity();
            t.setNoDamageTicks(0);
            DamageSource ds = DamageSource.builder(DamageType.MAGIC).withCausingEntity(src).withDirectEntity(src).build();
            t.damage(amount, ds);
            if (noKnockback) t.setVelocity(before); // lightning hit adds no knockback
        });
    }

    // ------------------------------------------------------------ abilities (offhand key)
    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        Items.Def d = Items.of(hand);
        if (d == null || !d.ability) return;
        if (!pl.data.setting(p.getUniqueId(), "fability", false)) return; // default is shift + right click, so F swaps hands normally
        e.setCancelled(true); // ability only, never actually swaps the weapon
        activate(p, hand, d);
    }

    /** Alternative activation (toggle in /settings): sneak + right click while holding the weapon. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onShiftRightClick(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action act = e.getAction();
        if (act != Action.RIGHT_CLICK_AIR && act != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        if (!p.isSneaking() || pl.data.setting(p.getUniqueId(), "fability", false)) return;
        ItemStack hand = p.getInventory().getItemInMainHand();
        Items.Def d = Items.of(hand);
        if (d == null || !d.ability) return;
        e.setCancelled(true);
        long now = System.currentTimeMillis();
        Long last = lastShift.get(p.getUniqueId());
        if (last != null && now - last < 300L) return;
        lastShift.put(p.getUniqueId(), now);
        activate(p, hand, d);
    }

    private void activate(Player p, ItemStack hand, Items.Def d) {
        for (Region r : pl.data.noability) {
            if (r.contains(p.getLocation())) {
                p.sendActionBar(Component.text("Abilities can't be used in this area.", NamedTextColor.RED));
                return;
            }
        }
        if (p.hasCooldown(hand)) {
            int secs = (int) Math.ceil(p.getCooldown(hand) / 20.0);
            p.sendActionBar(Component.text(d.name + " is on cooldown: " + secs + "s", NamedTextColor.RED));
            return;
        }
        boolean used = switch (d) {
            case DASH_SWORD -> dash(p);
            case AXE_OF_LIFE -> life(p);
            case EXHAUSTION_SWORD -> exhaust(p);
            case RESTRICTION_SWORD -> restrict(p);
            case AXE_OF_ERUPTION -> erupt(p);
            default -> false;
        };
        if (used) p.setCooldown(hand, Items.cooldownSeconds(d) * 20);
    }

    private boolean dash(Player p) {
        Vector dir = p.getLocation().getDirection().normalize();
        int ticks = Math.max(1, pl.cfgInt("dash-boost-ticks", 2)); // 2 ticks = 0.1 seconds of boost
        // After the boost your momentum just carries on and fades with air drag (~0.91 per tick),
        // so the distance budget covers the fade-out too (roughly ticks + 10 "ticks" of speed).
        double perTick = Math.min(3.9, pl.cfgD("dash-distance", 25.0) / (ticks + 10.1));
        World w = p.getWorld();
        p.setFallDistance(0);
        Vector first = dir.clone().multiply(perTick);
        if (p.isOnGround() && dir.getY() > -0.1) first.setY(Math.max(first.getY(), pl.cfgD("dash-lift", 0.25))); // leave the ground so friction doesn't eat the dash
        p.setVelocity(first);
        w.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 1f);
        w.spawnParticle(Particle.FIREWORK, p.getLocation().add(0, 1, 0), 25, 0.3, 0.3, 0.3, 0.05);
        if (ticks > 1) {
            int[] n = {1};
            Bukkit.getScheduler().runTaskTimer(pl, task -> {
                if (!p.isOnline() || p.isDead() || n[0] >= ticks) { task.cancel(); return; }
                p.setVelocity(dir.clone().multiply(perTick));   // keep the boost for the first 0.1s only
                p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 1, 0), 3, 0.2, 0.2, 0.2, 0.01);
                n[0]++;
            }, 1L, 1L);
        }
        return true;                                            // after the boost: no more velocity changes, gravity + drag take over
    }

    private boolean life(Player p) {
        lifeShield.put(p.getUniqueId(), 2);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_ANVIL_LAND, 1f, 1.2f);
        p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1, 0), 25, 0.4, 0.6, 0.4, 0.02);
        p.sendActionBar(Component.text("Axe of Life: the next 2 hits against you are blocked.", NamedTextColor.WHITE));
        return true;
    }

    private Player recentTag(Player p) {
        Tag t = lastTag.get(p.getUniqueId());
        if (t == null || System.currentTimeMillis() - t.time() > 5000L) return null;
        Player v = Bukkit.getPlayer(t.victim());
        return (v == null || v.isDead()) ? null : v;
    }

    private static final Component NO_TAG = Component.text(
            "Ability unavailable: you have not tagged a player within the last 5 seconds.", NamedTextColor.RED);

    private boolean exhaust(Player p) {
        Player v = recentTag(p);
        if (v == null) { p.sendMessage(NO_TAG); return false; }
        v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
        v.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 60, 0));
        noCritUntil.put(v.getUniqueId(), System.currentTimeMillis() + 3000L);
        v.sendMessage(Component.text("You have been exhausted for 3 seconds.", NamedTextColor.GRAY));
        p.sendMessage(Component.text("You exhausted " + v.getName() + " for 3 seconds.", NamedTextColor.GRAY));
        p.getWorld().playSound(v.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 0.8f);
        return true;
    }

    private boolean restrict(Player p) {
        Player v = recentTag(p);
        if (v == null) { p.sendMessage(NO_TAG); return false; }
        noPlaceUntil.put(v.getUniqueId(), System.currentTimeMillis() + 5000L);
        v.sendMessage(Component.text("You cannot place blocks for the next 5 seconds.", NamedTextColor.DARK_PURPLE));
        p.sendMessage(Component.text(v.getName() + " cannot place blocks for 5 seconds.", NamedTextColor.DARK_PURPLE));
        p.getWorld().playSound(v.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.8f, 0.6f);
        return true;
    }

    private boolean erupt(Player p) {
        int r = pl.cfgInt("eruption-radius", 5);
        double kb = pl.cfgD("eruption-knockback", 2.2);
        Location c = p.getLocation();
        World w = c.getWorld();
        for (int x = -r; x <= r; x++) for (int y = -r; y <= r; y++) for (int z = -r; z <= r; z++) {
            if (x * x + y * y + z * z > r * r) continue;
            Block b = w.getBlockAt(c.getBlockX() + x, c.getBlockY() + y, c.getBlockZ() + z);
            Material m = b.getType();
            if (m.isAir() || m.name().contains("STONE_BRICK_WALL")) continue;
            if (pl.data.noBreak() && !pl.tracker.isBreakable(b)) continue; // /nobreak protects older blocks
            if (!pl.tracker.isPlaced(b)) continue; // only survival-placed / marked (schematic) blocks
            w.spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 0.5, 0.5), 8, 0.3, 0.3, 0.3, b.getBlockData());
            b.setType(Material.AIR, false);
            pl.tracker.unmark(b);
        }
        for (Player t : w.getNearbyPlayers(c, r)) {
            if (t.equals(p) || t.getGameMode() == GameMode.SPECTATOR) continue;
            Vector away = t.getLocation().toVector().subtract(c.toVector()).setY(0);
            if (away.lengthSquared() < 0.01) away = new Vector(rng.nextDouble() - 0.5, 0, rng.nextDouble() - 0.5);
            away.normalize().multiply(kb).setY(0.6);
            t.setVelocity(away);
        }
        // loud layered explosion (volume > 1 carries further and is guaranteed audible to the user)
        w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 4f, 0.8f);
        w.playSound(c, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, 3f, 0.7f);
        w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 3f, 1.2f);
        p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.9f);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, c.clone().add(0, 1, 0), 3);
        return true;
    }

    // ------------------------------------------------------------ combat
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof LivingEntity victim)) return;
        DamageCause cause = e.getCause();
        boolean melee = cause == DamageCause.ENTITY_ATTACK || cause == DamageCause.ENTITY_SWEEP_ATTACK;
        Entity damager = e.getDamager();
        Player attacker = damager instanceof Player pp ? pp : null;
        if (!melee || attacker == null) return;
        boolean crit = isCrit(attacker);

        // Axe of Life: blocked crits
        if (victim instanceof Player vp) {
            Integer left = lifeShield.get(vp.getUniqueId());
            if (left != null && left > 0 && hasInHotbar(vp, Items.Def.AXE_OF_LIFE)) {
                e.setCancelled(true);
                if (left <= 1) lifeShield.remove(vp.getUniqueId()); else lifeShield.put(vp.getUniqueId(), left - 1);
                vp.getWorld().playSound(vp.getLocation(), Sound.BLOCK_ANVIL_LAND, 1f, 1f);
                vp.getWorld().spawnParticle(Particle.CRIT, vp.getLocation().add(0, 1, 0), 10, 0.3, 0.4, 0.3, 0.1);
                vp.sendActionBar(Component.text("Hit blocked (" + Math.max(0, left - 1) + " left)", NamedTextColor.WHITE));
                return;
            }
        }

        // Exhaustion: attacker can't crit
        Long nc = noCritUntil.get(attacker.getUniqueId());
        if (nc != null && crit) {
            if (nc > System.currentTimeMillis()) e.setDamage(e.getDamage() / 1.5);
            else noCritUntil.remove(attacker.getUniqueId());
            crit = false;
        }

        if (hasInHotbar(attacker, Items.Def.BOLT_SWORD) && rng.nextDouble() < pl.cfgD("bolt-chance", 0.20)) {
            victim.getWorld().strikeLightningEffect(victim.getLocation());
            trueDamage(victim, 2.0, attacker, true);
        }
        if (hasInHotbar(attacker, Items.Def.CHAIN_SWORD) && crit) {
            long now = System.currentTimeMillis();
            Chain cs = chain.get(attacker.getUniqueId());
            if (cs != null && !cs.target.equals(victim.getUniqueId())) chainLost(attacker, cs);
            if (cs == null || !cs.target.equals(victim.getUniqueId()) || now - cs.last > 15000L) cs = new Chain(victim.getUniqueId());
            cs.crits++;
            cs.last = now;
            chain.put(attacker.getUniqueId(), cs);
            if (cs.crits > 3) victim.getWorld().playSound(victim.getLocation(), Sound.BLOCK_CHAIN_HIT, 1f, 1f + Math.min(0.9f, 0.1f * (cs.crits - 3)));
            if (cs.crits > 3) {
                int level = cs.crits - 3;               // 1 -> x1.10, 2 -> x1.15, 3 -> x1.20 ...
                double mult = 1.05 + 0.05 * level;
                e.setDamage(e.getDamage() * mult);
                attacker.sendActionBar(Component.text("Chain x" + String.format("%.2f", mult), NamedTextColor.DARK_GREEN));
            } else {
                attacker.sendActionBar(Component.text("Chain " + cs.crits + "/3", NamedTextColor.DARK_GREEN));
            }
        }
    }

    /** Records who was tagged and resets chains when the chained target hits back. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHitMonitor(EntityDamageByEntityEvent e) {
        Entity dmg = e.getDamager();
        if (dmg instanceof Projectile pr && pr.getShooter() instanceof Entity s) dmg = s;
        if (dmg instanceof Player a && e.getEntity() instanceof Player v && !a.equals(v)) {
            lastTag.put(a.getUniqueId(), new Tag(v.getUniqueId(), System.currentTimeMillis()));
        }
        if (e.getEntity() instanceof Player victim) {
            Chain cs = chain.get(victim.getUniqueId());
            if (cs != null && cs.target.equals(dmg.getUniqueId())) { chain.remove(victim.getUniqueId()); chainLost(victim, cs); }
        }
    }

    /** Axe of Defiance: stronger resistance as health drops. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAnyDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !hasInHotbar(p, Items.Def.AXE_OF_DEFIANCE)) return;
        double hp = p.getHealth();
        double red = hp > 12 ? 0 : hp > 8 ? 0.10 : hp > 6 ? 0.25 : 0.40; // 6-4 hearts / 4-3 / 3-0
        if (red > 0) {
            e.setDamage(e.getDamage() * (1 - red));
            p.getWorld().playSound(p.getLocation(), Sound.ITEM_SHIELD_BLOCK, 0.7f, 0.8f);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onShoot(org.bukkit.event.entity.EntityShootBowEvent e) {
        if (e.getEntity() instanceof Player p && Items.of(e.getBow()) == Items.Def.PUNCH_BOW)
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 0.8f, 1.3f);
    }

    // ------------------------------------------------------------ restrictions
    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (Items.of(e.getItemInHand()) != null) { e.setCancelled(true); return; }
        Long until = noPlaceUntil.get(e.getPlayer().getUniqueId());
        if (until != null) {
            long left = until - System.currentTimeMillis();
            if (left > 0) {
                e.setCancelled(true);
                e.getPlayer().sendActionBar(Component.text("You can't place blocks for " + (int) Math.ceil(left / 1000.0) + "s.", NamedTextColor.DARK_PURPLE));
            } else noPlaceUntil.remove(e.getPlayer().getUniqueId());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        Long until = noPlaceUntil.get(e.getPlayer().getUniqueId());
        if (until != null && until > System.currentTimeMillis()) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        for (ItemStack it : e.getInventory().getMatrix()) if (Items.of(it) != null) { e.setCancelled(true); return; }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID u = e.getPlayer().getUniqueId();
        lifeShield.remove(u); deathCount.remove(u); lastTag.remove(u); noCritUntil.remove(u); noPlaceUntil.remove(u); chain.remove(u);
    }

    /** Sound + message when a charged chain (3+ crits) is lost. */
    private void chainLost(Player p, Chain cs) {
        if (cs.crits < 3) return;
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_CHAIN_BREAK, 1f, 0.8f);
        p.sendActionBar(Component.text("Chain lost", NamedTextColor.DARK_GREEN));
    }

    private void chainTick() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Chain>> it = chain.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Chain> en = it.next();
            if (now - en.getValue().last <= 15000L) continue;
            it.remove();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null) chainLost(p, en.getValue());
        }
    }

    public void clearState(UUID u) { lifeShield.remove(u); deathCount.remove(u); chain.remove(u); }

    // ------------------------------------------------------------ vanilla enchant upgrade
    public void upgradeTick() {
        if (!pl.getConfig().getBoolean("upgrade-vanilla-weapons", true)) return;
        for (Player p : Bukkit.getOnlinePlayers())
            for (ItemStack it : p.getInventory().getContents()) Items.upgradeVanilla(it);
    }

    public void shutdown() {}
}
