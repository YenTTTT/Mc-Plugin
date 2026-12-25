package com.customrpg.crown.road;

import com.customrpg.vfx.VfxMath.V;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

/** An overturned cart. Either its wheel is stuck, or somebody is waiting under it. */
final class Cart {
    private Cart() {}

    /** Pull faster than the mud pulls back. Whoever else pulls helps, and gets a share. */
    static final class Lift extends Encounter {
        private static final double PULL = .06, MUD = .011;
        private static final int BAR = 14;
        private double lifted;
        private boolean free;
        private V mud;
        Lift(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) {
            mud = ground(PlaceVfx.MUD_X, PlaceVfx.MUD_Z);
            say("cart.stuck");
            live("lift", place.middle(), (age, canvas) -> { if (!free) PlaceVfx.lifting(canvas, mud, age, lifted); });
        }
        @Override void touch(Player who, String box) {
            if (free) return;
            if (who != player && helpers.add(who)) player.sendMessage(Component.text("　" + text("cart.help", who.getName()), NamedTextColor.GREEN));
            int before = (int) (lifted * 5);
            lifted += PULL;
            if ((int) (lifted * 5) > before) sound(place.at(-.4, .5, 2.9), "block.wood.hit", .8, .6 + lifted * .5);
            if (lifted < 1) return;
            free = true;
            finale("wheel", place.middle(), PlaceVfx.wheelHome(mud));
            after(24, () -> {
                finale("gift", place.middle(), RoadVfx.gift(ground(1.6, 3.4), place.local(player.getLocation()), "bread"));
                say("cart.up");
                win();
            });
        }
        @Override void tick() {
            if (free) return;
            lifted = Math.max(0, lifted - MUD);
            int full = (int) Math.round(Math.min(1, lifted) * BAR);
            Component line = Component.text(text("cart.pull") + "　").append(Component.text("■".repeat(full), RoadsideEvents.GOLD)).append(Component.text("□".repeat(BAR - full), NamedTextColor.DARK_GRAY));
            hint(player, line);
            for (Player helper : helpers) hint(helper, line);
        }
        @Override int limit() { return 900; }
    }

    /** The barrels giggle. */
    static final class Ambush extends Encounter {
        private static final int JUMP = 34;
        private boolean out;
        Ambush(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) {
            say("cart.giggle");
            var from = place.points().stream().limit(3).toList();
            finale("ambush", place.middle(), PlaceVfx.ambush(from.stream().map(place::local).toList()));
            after(JUMP, () -> {
                if (!attack(road.book().foes(place.level()), from)) { say("cart.empty"); road.end(this, ""); return; }
                out = true;
                say("cart.jump");
            });
        }
        @Override void tick() { if (out && age % 20 == 0) { int left = foes(); if (!over() && left > 0) hint("cart.left", left); } }
        @Override void cleared() {
            finale("gift", place.middle(), RoadVfx.gift(ground(0, 3.6), place.local(player.getLocation()), "emerald"));
            say("cart.won");
            win();
        }
        @Override double reach() { return 30; }
        @Override int limit() { return 3600; }
    }
}
