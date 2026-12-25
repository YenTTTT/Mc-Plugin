package com.customrpg.crown.road;

import com.customrpg.items.Purse;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.entity.Player;

import java.util.concurrent.ThreadLocalRandom;

/** A well beside the road. It listens, and it has a sense of humour. */
final class Well {
    private Well() {}

    /** An emerald, and whatever the well thinks of it. */
    static final class Wish extends Encounter {
        private boolean thrown;
        Wish(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) { say("well.coin"); }
        @Override void touch(Player who, String box) {
            if (thrown || age < 12) return;
            if (!Purse.pay(player, 1)) { say("well.poor"); road.end(this, ""); return; }
            thrown = true;
            var wish = draw();
            finale("coin", place.middle(), PlaceVfx.coin(!wish.items().isEmpty()));
            after(44, () -> {
                player.sendMessage(net.kyori.adventure.text.Component.text("　" + wish.line(), net.kyori.adventure.text.format.NamedTextColor.GRAY, net.kyori.adventure.text.format.TextDecoration.ITALIC));
                road.give(player, wish.items());
                road.bless(player, "well");
                win();
            });
        }
        private RoadBook.Wish draw() {
            double dice = ThreadLocalRandom.current().nextDouble() * road.book().wishes.stream().mapToDouble(RoadBook.Wish::chance).sum();
            for (var wish : road.book().wishes) if ((dice -= wish.chance()) < 0) return wish;
            return road.book().wishes.getLast();
        }
    }

    /** The bucket is heavy, so one pulls when the windlass gives. */
    static final class Pull extends Encounter {
        private static final int BEAT = 26, EARLY = 6, LATE = 8;
        private double up, shown;
        private int lastPull = -BEAT;
        private boolean done;
        Pull(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        double beat() {
            int phase = (age + EARLY) % BEAT - EARLY;
            return phase < 0 ? 1 + phase / (double) EARLY : Math.max(0, 1 - phase / (double) LATE);
        }
        @Override void start(String box) {
            say("well.bucket");
            live("bucket", place.middle(), (age, canvas) -> { if (!done) PlaceVfx.bucket(canvas, shown, beat(), age); });
        }
        @Override void touch(Player who, String box) {
            if (done || age < 12 || age - lastPull < 10) return;
            lastPull = age;
            if (beat() > .05) {
                up += .2;
                sound(place.middle(), "block.chain.step", 1, .8 + up * .5);
                hint("well.pulled");
            } else {
                up = Math.max(0, up - .15);
                sound(place.middle(), "block.chain.fall", .8, .7);
                hint("well.slipped");
            }
            if (up < .99) return;
            done = true;
            finale("gift", place.middle(), RoadVfx.gift(new V(0, .9, 1.9), place.local(player.getLocation()), "water_bucket"));
            say("well.up");
            road.bless(player, "well");
            win();
        }
        @Override void tick() {
            shown += (up - shown) * .2;
            if (!done && age % BEAT == 0) sound(place.middle(), "block.wooden_button.click_on", .8, .7);
        }
        @Override int limit() { return 1200; }
    }
}
