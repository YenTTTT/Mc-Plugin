package com.customrpg.crown.npc;

import com.customrpg.CustomRPG;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.List;

/** A character speaking to one player: every line in the chat and, written letter by letter, in a bubble over the head. */
final class Talk {
    private static final int LETTERS = 3;
    final Player player;
    final String npc;
    private final Component name;
    private final Actor actor;
    private final Person.Voice voice;
    private final List<String> lines;
    private final Runnable after;
    private Bubble bubble;
    private int line = -1, letters, rest, beat;

    /** @param actor null when the voice has no body here; the lines then only stand in the chat */
    Talk(CustomRPG plugin, Player player, String npc, Component name, Actor actor, Person person, List<String> lines, Runnable after) {
        this.player = player; this.npc = npc; this.name = name; this.actor = actor; this.lines = List.copyOf(lines); this.after = after;
        voice = person.voice();
        if (actor != null) {
            actor.hush();
            bubble = new Bubble(plugin, actor.mouth(), 1.15f, List.of(player));
        }
        Location from = actor == null ? player.getLocation() : actor.home;
        player.playSound(from, person.hello().sound(), .7f, person.hello().pitch());
        next();
    }
    /** The line that is being spoken, or the last one. */
    String line() { return lines.get(Math.clamp(line, 0, lines.size() - 1)); }
    boolean over() { return line >= lines.size(); }

    /** Every other tick. */
    void tick() {
        if (over()) return;
        if (letters < line().length()) {
            letters = Math.min(line().length(), letters + LETTERS);
            if (beat++ % 2 == 0) player.playSound(actor == null ? player.getLocation() : actor.home, voice.sound(), .13f, (float) Math.clamp(voice.pitch() * (.94 + line().charAt(letters - 1) % 7 * .02), .5, 2));
            write();
        } else if ((rest -= 2) <= 0) next();
    }
    /** A click: first the rest of the line, then the next one. */
    void skip() {
        if (over()) return;
        if (letters < line().length()) { letters = line().length(); write(); } else next();
    }
    private void next() {
        line++;
        letters = 0;
        if (over()) { close(); after.run(); return; }
        rest = Math.clamp(16 + line().length() * 4 / 5, 26, 52);
        player.sendMessage(aside() ? Component.text(line(), NamedTextColor.GRAY, TextDecoration.ITALIC) : name.append(Component.text("　" + line(), NamedTextColor.WHITE)));
        write();
    }
    /** Lines in brackets tell what happens instead of what is said. */
    private boolean aside() { return line().startsWith("（"); }
    private void write() {
        if (bubble == null) return;
        boolean done = letters >= line().length();
        var text = Component.text(line().substring(0, letters), aside() ? NamedTextColor.GRAY : NamedTextColor.WHITE);
        bubble.text(done ? text.append(Component.text(line + 1 < lines.size() ? " ▸" : "", NamedTextColor.DARK_GRAY)) : text);
    }
    void close() {
        line = lines.size();
        if (bubble != null) { bubble.remove(); bubble = null; }
    }
}
