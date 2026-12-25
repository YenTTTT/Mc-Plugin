package com.customrpg.crown.quest;

import com.customrpg.CustomRPG;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.*;

/** Tells what nobody in particular says: chapter cards, testimonies and the lines after a fight. */
public final class Narrator {
    private static final TextColor GOLD = TextColor.color(0xE8B84B);
    /** The colour of every chapter, in the order of the story. */
    private static final List<TextColor> CHAPTERS = List.of(GOLD, GOLD, TextColor.color(0x9B7BD0), TextColor.color(0xE8742C),
            TextColor.color(0xB8BCC6), TextColor.color(0x5FD3D3), GOLD);
    private static final int READING = 50;
    private final CustomRPG plugin;
    public Narrator(CustomRPG plugin) { this.plugin = plugin; }

    /** Runs something for a player who is still there by then. */
    public void later(Player player, int ticks, Runnable action) {
        if (ticks <= 0) { action.run(); return; }
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> { if (player.isOnline()) action.run(); }, ticks);
    }
    /** One line after the other. Testimonies fill the screen. @return ticks until the last one has been read */
    public int tell(Player player, List<String> lines, int delay) {
        int at = delay;
        for (String line : lines) {
            later(player, at, () -> line(player, line));
            at += READING + line.length();
        }
        return lines.isEmpty() ? 0 : at;
    }
    private void line(Player player, String line) {
        player.sendMessage(Component.text("　" + line, NamedTextColor.GRAY, TextDecoration.ITALIC));
        if (!line.startsWith("【")) return;
        int end = line.indexOf('】');
        title(player, Component.text(line.substring(1, end), TextColor.color(0x5FD3D3)), Component.text(line.substring(end + 1), NamedTextColor.WHITE), 70);
        player.playSound(player.getLocation(), "block.bell.resonate", .7f, .6f);
    }
    /** @param chapter as the data writes it, such as 第一章・曙光之路 */
    public void chapter(Player player, String chapter, int number) {
        int dot = chapter.indexOf('・');
        title(player, Component.text(dot < 0 ? chapter : chapter.substring(0, dot), CHAPTERS.get(Math.clamp(number, 0, CHAPTERS.size() - 1))),
                Component.text(dot < 0 ? "" : chapter.substring(dot + 1), NamedTextColor.WHITE), 70);
        player.playSound(player.getLocation(), "ui.toast.challenge_complete", .7f, .9f);
        player.playSound(player.getLocation(), "block.amethyst_block.resonate", 1, .6f);
    }
    public static void title(Player player, Component title, Component subtitle, int stay) {
        player.showTitle(Title.title(title, subtitle, Title.Times.times(Duration.ofMillis(600), Duration.ofMillis(stay * 50L), Duration.ofMillis(900))));
    }
}
