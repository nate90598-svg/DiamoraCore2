package net.diamora;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.*;

/**
 * Shows a nicked player's nick above their head: the vanilla nametag is hidden (via a team on every
 * scoreboard) and a billboarded text display rides the player instead.
 */
public final class NameTags {
    private final Diamora pl;
    private final Map<UUID, String> nicks = new HashMap<>();
    private final Map<UUID, TextDisplay> displays = new HashMap<>();

    public NameTags(Diamora pl) {
        this.pl = pl;
        Bukkit.getScheduler().runTaskTimer(pl, this::tick, 5L, 5L);
    }

    private String teamName(UUID u) { return "dn" + u.toString().replace("-", "").substring(0, 8); }

    private List<Scoreboard> allBoards() {
        List<Scoreboard> l = new ArrayList<>();
        l.add(Bukkit.getScoreboardManager().getMainScoreboard());
        l.addAll(pl.boards.all());
        return l;
    }

    private void hide(Scoreboard sb, Player p, String nick) {
        String tn = teamName(p.getUniqueId());
        Team t = sb.getTeam(tn);
        if (t == null) t = sb.registerNewTeam(tn);
        t.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
        t.addEntry(p.getName());
        t.addEntry(pl.data.nameOf(p.getUniqueId()));
        t.addEntry(nick);
    }

    public void set(Player p, String nick) {
        nicks.put(p.getUniqueId(), nick);
        for (Scoreboard sb : allBoards()) hide(sb, p, nick);
        tick();
    }

    /** Called when a player's personal scoreboard is created so nicked players stay hidden on it. */
    public void registerBoard(Scoreboard sb) {
        for (Map.Entry<UUID, String> en : nicks.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null) hide(sb, p, en.getValue());
        }
    }

    public void remove(Player p) {
        UUID u = p.getUniqueId();
        nicks.remove(u);
        TextDisplay d = displays.remove(u);
        if (d != null) d.remove();
        for (Scoreboard sb : allBoards()) {
            Team t = sb.getTeam(teamName(u));
            if (t != null) t.unregister();
        }
    }

    private TextDisplay create(Player p, String nick) {
        float off = (float) pl.cfgD("nametag-offset", 0.45);
        return p.getWorld().spawn(p.getLocation(), TextDisplay.class, t -> {
            t.text(Component.text(nick));
            t.setBillboard(Display.Billboard.CENTER);
            t.setPersistent(false);
            t.setTransformation(new Transformation(new Vector3f(0, off, 0), new AxisAngle4f(), new Vector3f(1, 1, 1), new AxisAngle4f()));
        });
    }

    private void tick() {
        for (Map.Entry<UUID, String> en : new ArrayList<>(nicks.entrySet())) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) continue;
            TextDisplay d = displays.get(p.getUniqueId());
            if (d == null || !d.isValid()) {
                d = create(p, en.getValue());
                displays.put(p.getUniqueId(), d);
            }
            boolean hidden = p.isDead() || p.getGameMode() == GameMode.SPECTATOR || p.hasPotionEffect(PotionEffectType.INVISIBILITY);
            d.text(hidden ? Component.empty() : Component.text(en.getValue()));
            if (!p.getPassengers().contains(d)) { // teleports eject passengers, so re-mount
                if (d.isInsideVehicle()) d.leaveVehicle();
                d.teleport(p.getLocation());
                p.addPassenger(d);
                p.hideEntity(pl, d); // you don't see your own floating nick
            }
        }
    }

    public void shutdown() {
        for (TextDisplay d : displays.values()) d.remove();
        displays.clear();
    }
}
