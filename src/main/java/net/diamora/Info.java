package net.diamora;

import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** /information - opens a guide book (nothing is added to the inventory). */
public final class Info {
    private Info() {}

    private static Component page(String title, TextColor color, String body) {
        return Component.text()
                .append(Component.text(title, color, TextDecoration.BOLD))
                .append(Component.text("\n\n" + body, NamedTextColor.BLACK))
                .build();
    }

    private static String cd(Items.Def d) { return Items.cooldownSeconds(d) + "s"; }

    public static void open(Player p) {
        List<Component> pages = new ArrayList<>();
        pages.add(page("Diamora Guide", NamedTextColor.DARK_AQUA,
                "Activate a weapon's ability with Shift + Right Click while holding it.\n\n"
                + "Prefer the F key? Open /settings and turn on F Key Abilities.\n\n"
                + "Cooldowns show on your hotbar."));
        pages.add(page("Dash Sword", NamedTextColor.DARK_GREEN,
                "Ability: a huge burst forward (about 25 blocks) in the direction you face, "
                + "then gravity takes over. You can dash up or down too.\nCooldown: " + cd(Items.Def.DASH_SWORD)));
        pages.add(page("Bolt Sword", NamedTextColor.GOLD,
                "Passive: 20% chance on hit to strike lightning. Deals 1 heart, ignores armor, "
                + "no knockback.\nWorks while it is in your hotbar."));
        pages.add(page("Axe of Life", NamedTextColor.DARK_GRAY,
                "Ability: the next 2 hits dealt to you do no damage and play an anvil sound.\n"
                + "Cooldown: " + cd(Items.Def.AXE_OF_LIFE) + "\nKeep it in your hotbar."));
        pages.add(page("Exhaustion Sword", NamedTextColor.GRAY,
                "Ability: the last player you hit (within 5 seconds) gets Slowness and Blindness and "
                + "can't crit for 3 seconds.\nCooldown: " + cd(Items.Def.EXHAUSTION_SWORD)));
        pages.add(page("Restriction Sword", NamedTextColor.DARK_PURPLE,
                "Ability: the last player you hit (within 5 seconds) can't place blocks for 5 seconds.\n"
                + "Cooldown: " + cd(Items.Def.RESTRICTION_SWORD)));
        pages.add(page("Axe of Eruption", NamedTextColor.DARK_RED,
                "Ability: destroys nearby blocks placed by players (not stone brick walls) and "
                + "launches players within 5 blocks about 20 blocks away. No damage.\n"
                + "Cooldown: " + cd(Items.Def.AXE_OF_ERUPTION)));
        pages.add(page("Axe of Defiance", NamedTextColor.BLUE,
                "Passive: the lower your health, the less damage you take.\n"
                + "6-4 hearts: 10%\n4-3 hearts: 25%\n3-0 hearts: 40%\nKeep it in your hotbar."));
        pages.add(page("Chain Sword", NamedTextColor.DARK_GREEN,
                "Passive: crit the same player 3 times in a row, then every crit hits harder (chain sound): "
                + "x1.10, x1.15, x1.20 and rising. Resets if they hit you, you switch targets, "
                + "or 15 seconds pass without a crit."));
        pages.add(page("Punch Bow", NamedTextColor.GOLD,
                "Power V, Flame, Punch II, Unbreaking III and Infinity. The only mythic weapon that can break."));
        pages.add(page("Tokens & Ender Chest", NamedTextColor.DARK_BLUE,
                "Players drop a Kill Token when they die. Compressed Kill Tokens buy Ender Chest pages: "
                + "page 2 costs 1, page 3 costs 2 and so on, up to page 10. Drag tokens onto Next Page "
                + "and left-click."));
        pages.add(page("Combat & Commands", NamedTextColor.DARK_RED,
                "Hit a player and you're in combat for 60 seconds. Logging out in combat kills you. "
                + "No /spawn, /kit or /nick in combat.\n\n/spawn  /stats  /settings  /kit  /bounty  /trade"));
        p.openBook(Book.book(Component.text("Diamora Guide"), Component.text("Diamora"), pages));
    }
}
