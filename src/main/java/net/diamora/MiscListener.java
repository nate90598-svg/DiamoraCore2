package net.diamora;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.UUID;

public final class MiscListener implements Listener {
    private final Diamora pl;
    private final Map<UUID, UUID> lastMsg = new HashMap<>();
    private final Set<UUID> nickApplied = new HashSet<>();
    public MiscListener(Diamora pl) { this.pl = pl; }

    /** [+] name / [-] name : brackets and name grey, symbol coloured. */
    private static Component tag(String symbol, NamedTextColor color, String name) {
        return Component.text("[", NamedTextColor.GRAY).append(Component.text(symbol, color))
                .append(Component.text("] " + name, NamedTextColor.GRAY));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        UUID u = p.getUniqueId();
        pl.data.indexName(u, p.getName());          // real name (resets every login)
        String nick = pl.data.nick(u);
        if (nick != null) {
            pl.applyNick(p, nick);
            Bukkit.getScheduler().runTask(pl, () -> pl.nametags.set(p, nick));
            nickApplied.add(u);
        }
        e.joinMessage(tag("+", NamedTextColor.GREEN, nick != null ? nick : p.getName()));
        pl.refreshTab(p);
        if (pl.data.setting(u, "scoreboard")) pl.boards.enable(p);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        pl.boards.forget(p);
        pl.nametags.remove(p);
        lastMsg.remove(p.getUniqueId());
        String nick = pl.data.nick(p.getUniqueId());
        String shown = nickApplied.remove(p.getUniqueId()) && nick != null ? nick : p.getName();
        e.quitMessage(tag("-", NamedTextColor.RED, shown));
    }

    /** Dropped items vanish after 1 minute (vanilla is 5). */
    @EventHandler
    public void onItemSpawn(ItemSpawnEvent e) {
        int secs = pl.getConfig().getInt("item-despawn-seconds", 60);
        e.getEntity().setTicksLived(Math.max(1, 6000 - secs * 20));
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getEntity();
        pl.data.addDeath(v.getUniqueId());
        Player k = v.getKiller();
        if (k != null && !k.equals(v)) pl.data.addKill(k.getUniqueId());
        e.getDrops().add(Items.create(Items.Def.KILL_TOKEN));
        pl.weapons.clearState(v.getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        String msg = e.getMessage();
        if (msg.length() < 2) return;
        String[] parts = msg.substring(1).split(" ", 3);
        String label = parts[0].toLowerCase();
        if (label.contains(":")) label = label.substring(label.indexOf(':') + 1);

        if (label.equals("plugins") || label.equals("pl")) {   // /plugins DOESN'T work
            e.setCancelled(true);
            e.getPlayer().sendMessage(Component.text("Unknown or incomplete command, see below for error", NamedTextColor.RED));
            return;
        }
        if (label.equals("msg") || label.equals("tell") || label.equals("w") || label.equals("whisper") || label.equals("m")) {
            e.setCancelled(true);
            if (parts.length < 3) { e.getPlayer().sendMessage(Component.text("Usage: /msg <player> <message>", NamedTextColor.RED)); return; }
            sendPrivate(e.getPlayer(), parts[1], parts[2]);
        } else if (label.equals("reply") || label.equals("r")) {
            e.setCancelled(true);
            UUID t = lastMsg.get(e.getPlayer().getUniqueId());
            Player target = t == null ? null : Bukkit.getPlayer(t);
            if (parts.length < 2) { e.getPlayer().sendMessage(Component.text("Usage: /r <message>", NamedTextColor.RED)); return; }
            if (target == null) { e.getPlayer().sendMessage(Component.text("Nobody to reply to.", NamedTextColor.RED)); return; }
            String text = msg.substring(msg.indexOf(' ') + 1);
            sendPrivate(e.getPlayer(), target.getName(), text);
        }
    }

    private void sendPrivate(Player from, String targetName, String text) {
        Player to = Bukkit.getPlayerExact(targetName);
        if (to == null) { from.sendMessage(Component.text("That player isn't online.", NamedTextColor.RED)); return; }
        if (!pl.data.setting(to.getUniqueId(), "msg") && !from.isOp()) {
            from.sendMessage(Component.text("That player has private messages turned off.", NamedTextColor.RED));
            return;
        }
        from.sendMessage(Component.text("[You \u2192 " + to.getName() + "] ", NamedTextColor.GRAY).append(Component.text(text, NamedTextColor.WHITE)));
        to.sendMessage(Component.text("[" + from.getName() + " \u2192 You] ", NamedTextColor.GRAY).append(Component.text(text, NamedTextColor.WHITE)));
        lastMsg.put(from.getUniqueId(), to.getUniqueId());
        lastMsg.put(to.getUniqueId(), from.getUniqueId());
    }

    @EventHandler
    public void onSend(PlayerCommandSendEvent e) {   // hide /plugins from tab-complete
        e.getCommands().removeIf(c -> {
            String l = c.contains(":") ? c.substring(c.indexOf(':') + 1) : c;
            return l.equals("plugins") || l.equals("pl");
        });
    }
}
