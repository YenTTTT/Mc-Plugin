package com.customrpg.crown.road;

import com.customrpg.items.Purse;
import com.customrpg.rewards.Reward;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** A small shrine nobody remembers the name of. */
final class Shrine {
    private static final int PRICE = 1, SURELY = 6;
    private static final double CHARM = .15;
    private Shrine() {}

    /** An emerald for a blessing; sometimes, and after enough of them surely, the charm. */
    static final class Offer extends Encounter {
        private boolean paid;
        Offer(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) { say("shrine.price", PRICE); }
        @Override void touch(Player who, String box) {
            // A held mouse button repeats; nobody should pay by accident.
            if (paid || age < 12) return;
            if (!Purse.pay(player, PRICE)) { say("shrine.poor"); road.end(this, ""); return; }
            paid = true;
            finale("offering", place.middle(), RoadVfx.offering(place.local(player.getLocation())));
            after(62, this::answer);
        }
        private void answer() {
            var log = road.crown().progress().of(player);
            int prayers = log.add("road.prayers", 1);
            if (!log.has("road.charm") && (prayers >= SURELY || ThreadLocalRandom.current().nextDouble() < CHARM)) {
                log.mark("road.charm");
                say("shrine.charm");
                road.give(player, List.of(Reward.Entry.parse("accessory:roadside_charm")));
            } else say("shrine.heard");
            road.bless(player, "shrine");
            win();
        }
    }

    /** Three bows, none of them in a hurry. */
    static final class Bow extends Encounter {
        private static final int BOWS = 3, CALM = 16;
        private int made, last = -CALM;
        Bow(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) {
            say("shrine.bow");
            live("bows", place.middle(), RoadVfx.bows(() -> made));
        }
        @Override void sneak(boolean down) {
            if (!down || made >= BOWS || place.away(player.getLocation()) > 6) return;
            if (age - last < CALM) { hint("shrine.hurry"); last = age; return; }
            last = age;
            sound(place.at(made * .9 - .9, 1, 1.2), "item.flintandsteel.use", .6, 1.1 + made * .2);
            if (++made < BOWS) { hint("shrine.bowed", made); return; }
            after(20, () -> {
                finale("offering", place.middle(), RoadVfx.offering(place.local(player.getLocation())));
                say("shrine.seen");
                road.bless(player, "quiet");
                win();
            });
        }
    }
}
