package com.customrpg.crown.road;

import com.customrpg.vfx.VfxMath.V;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

import java.util.concurrent.ThreadLocalRandom;

/** The ruined watchtower. The ladder still holds, and there is a bowl for a fire at the top. */
final class Tower {
    private static final V FAR = new V(-7, 14, 24);
    private Tower() {}

    /** A light answers from far away. It wants to hear its own number back. */
    static final class Signal extends Encounter {
        private static final int BEAT = 18, PATIENCE = 40, TRIES = 3;
        int wanted, knocks;
        private int tries, blinkFrom = Integer.MAX_VALUE, lastKnock;
        boolean listening;
        private boolean done;
        Signal(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) {
            say("tower.lit");
            sound(place.at(0, 5.5, 0), "item.firecharge.use", .7, .8);
            live("beacon", place.middle(), (age, canvas) -> {
                if (done) return;
                RoadVfx.beacon(canvas, age, Math.min(1, age / 40.0) * .7 + (listening && this.age - lastKnock < 8 ? .6 : 0), null);
                RoadVfx.answer(canvas, 40, FAR, blink(), age);
            });
            after(50, this::ask);
        }
        private double blink() {
            int since = age - blinkFrom;
            if (since < 0 || since >= wanted * BEAT) return 0;
            double part = since % BEAT / (double) BEAT;
            return part < .55 ? Math.sin(part / .55 * Math.PI) : 0;
        }
        private void ask() {
            wanted = ThreadLocalRandom.current().nextInt(3, 7);
            knocks = 0;
            listening = false;
            blinkFrom = age;
            hint("tower.watch");
            for (int i = 0; i < wanted; i++) after(i * BEAT + 4, () -> sound(place.at(-3, 8, 8), "block.bell.use", .35, 1.6));
            after(wanted * BEAT + 6, () -> { listening = true; lastKnock = age; hint("tower.answer"); });
        }
        @Override void touch(Player who, String box) {
            if (!listening || age - lastKnock < 5) return;
            knocks++;
            lastKnock = age;
            sound(place.at(0, 5.5, 0), "block.copper.hit", .9, .8 + knocks * .08);
            hint(player, Component.text("●".repeat(knocks), RoadsideEvents.GOLD));
        }
        @Override void tick() {
            if (!listening || knocks == 0 || age - lastKnock < PATIENCE) return;
            listening = false;
            if (knocks == wanted) {
                done = true;
                finale("relay", place.middle(), RoadVfx.relay(2.4));
                say("tower.answered");
                road.bless(player, "watch");
                win();
            } else if (++tries < TRIES) { say("tower.again", knocks); after(30, this::ask); }
            else lose("tower.silent");
        }
    }

    /** A fire wants to be fed, but not stuffed. */
    static final class Keep extends Encounter {
        private static final double LOW = .35, HIGH = .78;
        private static final int NEEDS = 240;
        double heat = .55;
        private int good, fed;
        private boolean done;
        Keep(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        private boolean right() { return heat >= LOW && heat <= HIGH; }
        @Override void start(String box) {
            say("tower.keep");
            sound(place.at(0, 5.5, 0), "item.firecharge.use", .7, .8);
            live("beacon", place.middle(), (age, canvas) -> { if (!done) RoadVfx.beacon(canvas, age, heat, right()); });
        }
        @Override void touch(Player who, String box) {
            if (done || age - fed < 5) return;
            fed = age;
            heat += .17;
            sound(place.at(0, 5.5, 0), "block.wood.place", .7, .9);
        }
        @Override void tick() {
            if (done) return;
            heat -= .0062 + .0022 * Math.sin(age * .05);
            if (heat <= 0) { lose("tower.out"); return; }
            if (heat > 1.15) { heat = .16; sound(place.at(0, 5.5, 0), "block.fire.extinguish", .6, .8); hint("tower.stuffed"); return; }
            if (right()) good += 2;
            int full = good * 12 / NEEDS;
            hint(player, Component.text(text(heat < LOW ? "tower.hungry" : heat > HIGH ? "tower.full" : "tower.fine") + "　", right() ? NamedTextColor.GREEN : NamedTextColor.RED)
                    .append(Component.text("■".repeat(Math.min(12, full)), RoadsideEvents.GOLD)).append(Component.text("□".repeat(Math.max(0, 12 - full)), NamedTextColor.DARK_GRAY)));
            if (good < NEEDS) return;
            done = true;
            finale("relay", place.middle(), RoadVfx.relay(2.4));
            say("tower.kept");
            road.bless(player, "watch");
            win();
        }
        @Override int limit() { return 1200; }
    }
}
