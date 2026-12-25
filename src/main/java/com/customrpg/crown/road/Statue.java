package com.customrpg.crown.road;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.concurrent.ThreadLocalRandom;

/** A giant of stone without a name. */
final class Statue {
    private Statue() {}

    private static void plate(Encounter encounter) {
        encounter.finale("plate", encounter.place.middle(), PlaceVfx.plate());
        encounter.player.sendMessage(Component.text("　「" + Encounters.turn(encounter, encounter.road.book().plates) + "」", RoadsideEvents.GOLD, TextDecoration.ITALIC));
        encounter.road.bless(encounter.player, "stone");
        encounter.win();
    }
    private static int clump(String box) { return box.length() == 1 ? box.charAt(0) - '0' : -1; }

    /** Under the moss there is a plate. */
    static final class Moss extends Encounter {
        final int[] left = {4, 4, 4};
        Moss(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) {
            say("statue.moss");
            live("moss", place.middle(), (age, canvas) -> PlaceVfx.moss(canvas, left));
        }
        @Override void touch(Player who, String box) {
            int clump = clump(box);
            if (clump < 0) return;
            if (left[clump] > 0) { left[clump]--; show("wiped", PlaceVfx.wiped(clump)); }
            if (left[0] + left[1] + left[2] == 0) after(10, () -> plate(this));
            else if (left[clump] == 0) hint("statue.clean");
        }
    }

    /** It only looks every now and then. Whoever is moving when it does begins again. */
    static final class Still extends Encounter {
        private static final double START = 7, MOVED = .22;
        private static final int GRACE = 8;
        boolean armed, open;
        private boolean touched;
        private int turn;
        private double lid;
        private Location stood;
        Still(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) {
            say("statue.still");
            turn = age + 40;
            live("eyes", place.middle(), (age, canvas) -> PlaceVfx.eyes(canvas, lid, age));
        }
        double away() {
            var at = place.local(player.getLocation());
            return Math.hypot(at.x(), at.z() - 2.5);
        }
        @Override void tick() {
            lid += ((open ? 1 : 0) - lid) * .5;
            if (!armed && away() >= START) { armed = true; hint("statue.go"); }
            if (!armed && age % 40 == 0) hint("statue.back");
            if (age >= turn) {
                open = !open;
                stood = null;
                turn = age + (open ? 34 : ThreadLocalRandom.current().nextInt(26, 64));
                sound(place.at(0, 9, 1.5), open ? "block.grindstone.use" : "block.stone.place", .8, open ? 1.6 : .6);
                return;
            }
            if (!open || !armed) return;
            if (stood == null) { if (turn - age <= 34 - GRACE) stood = player.getLocation(); return; }
            if (stood.distance(player.getLocation()) < MOVED) return;
            armed = false;
            sound(place.at(0, 9, 1.5), "entity.warden.sonic_charge", .4, 1.6);
            say("statue.caught");
        }
        @Override void touch(Player who, String box) {
            if (touched || clump(box) < 0) return;
            if (!armed) { hint("statue.back"); return; }
            touched = true;
            say("statue.reached");
            plate(this);
        }
        @Override double reach() { return 22; }
        @Override int limit() { return 2400; }
    }
}
