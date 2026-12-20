package net.diamora;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.*;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public final class Boards {
    private static final int LINES = 11;
    private final Diamora pl;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();

    public Boards(Diamora pl) { this.pl = pl; }

    public void enable(Player p) {
        Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective o = sb.registerNewObjective("diamora", Criteria.DUMMY,
                Component.text("Diamora", NamedTextColor.AQUA, TextDecoration.BOLD));
        o.setDisplaySlot(DisplaySlot.SIDEBAR);
        o.numberFormat(NumberFormat.blank());
        for (int i = 0; i < LINES; i++) {
            Team t = sb.registerNewTeam("l" + i);
            String entry = "\u00A7" + Integer.toHexString(i) + "\u00A7r";
            t.addEntry(entry);
            o.getScore(entry).setScore(LINES - i);
        }
        boards.put(p.getUniqueId(), sb);
        pl.nametags.registerBoard(sb);
        update(p, sb);
        p.setScoreboard(sb);
    }

    public void disable(Player p) {
        if (boards.remove(p.getUniqueId()) != null) p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }
    public void forget(Player p) { boards.remove(p.getUniqueId()); }
    public java.util.Collection<Scoreboard> all() { return boards.values(); }

    public void tick() {
        Iterator<Map.Entry<UUID, Scoreboard>> it = boards.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Scoreboard> e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) { it.remove(); continue; }
            update(p, e.getValue());
        }
    }

    private static final NamedTextColor BAR = NamedTextColor.DARK_GRAY;

    private static Component header(String text) {
        return Component.text("\u250C ", BAR).append(Component.text(text, NamedTextColor.AQUA, TextDecoration.BOLD));
    }

    private static Component row(String label, String value) {
        return Component.text("\u2502 ", BAR).append(Component.text(label, NamedTextColor.GOLD))
                .append(Component.text(": ", NamedTextColor.GRAY)).append(Component.text(value, NamedTextColor.GREEN));
    }

    private void update(Player p, Scoreboard sb) {
        UUID u = p.getUniqueId();
        int k = pl.data.kills(u), d = pl.data.deaths(u), s = pl.data.streak(u);
        double kdr = d == 0 ? k : (double) k / d;
        Component[] lines = new Component[LINES];
        lines[0] = Component.text(LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yy")), NamedTextColor.WHITE);
        lines[1] = header("STATS");
        lines[2] = row("KILLS", String.valueOf(k));
        lines[3] = row("DEATHS", String.valueOf(d));
        lines[4] = row("KILLSTREAK", String.valueOf(s));
        lines[5] = row("KDR", String.format("%.2f", kdr));
        lines[6] = Component.empty();
        lines[7] = header("PROFILE");
        lines[8] = row("NAME", p.getName());
        lines[9] = row("PING", p.getPing() + "ms");
        lines[10] = Component.text("\u25B6 Diamora.mcserver.host", NamedTextColor.WHITE);
        for (int i = 0; i < LINES; i++) {
            Team t = sb.getTeam("l" + i);
            if (t != null) t.prefix(lines[i]);
        }
    }
}
