package com.customrpg.crown.road;

import com.customrpg.crown.npc.NpcService.Choice;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** The hermit. He wanted quiet, and then it was too quiet. */
final class Hut {
    private Hut() {}

    static final class Riddle extends Encounter {
        private boolean talked;
        Riddle(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) {
            var riddle = Encounters.turn(this, road.book().riddles);
            String hermit = RoadsideEvents.guest(place);
            var npcs = road.crown().npcs();
            npcs.say(player, hermit, riddle.question(), () -> {
                talked = true;
                if (over()) return;
                List<Choice> answers = new ArrayList<>();
                answers.add(new Choice(riddle.right(), "", () -> { if (!over()) npcs.say(player, hermit, List.of(riddle.after()), this::right); }));
                for (String wrong : riddle.wrong()) answers.add(new Choice(wrong, "", () -> { if (!over()) { sound(place.person(), "entity.villager.no", .8, .7); lose("hut.wrong"); } }));
                Collections.shuffle(answers);
                npcs.ask(player, hermit, answers);
            });
        }
        private void right() {
            if (over()) return;
            V hermit = place.local(place.person());
            finale("gift", place.middle(), RoadVfx.gift(hermit.add(new V(0, 0, 1.1)), place.local(player.getLocation()), "book"));
            win();
        }
        @Override void tick() { if (!talked && age > 4 && !road.crown().npcs().talking(player)) road.end(this, ""); }
        @Override double reach() { return 17; }
    }

    /** Three pots, one emerald, and hands that are faster than they look. */
    static final class Pots extends Encounter {
        private static final int SWAP = 12, SWAPS = 8;
        private static final double APART = 1.35;
        private final double[] lift = new double[3], goal = new double[3];
        /** Place number of each pot. */
        private final int[] seat = {0, 1, 2};
        int under;
        private int swaps, moving = -1, other = -1, since;
        private boolean open, chosen;
        private V table;
        Pots(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) {
            table = place.local(place.person()).add(new V(0, 0, 1.7));
            under = ThreadLocalRandom.current().nextInt(3);
            say("hut.pots");
            live("pots", place.middle(), (age, canvas) -> PlaceVfx.pots(canvas, List.of(at(0), at(1), at(2)), lift, under, "emerald", age));
            after(16, () -> goal[under] = 1);
            after(50, () -> { goal[under] = 0; hint("hut.look"); });
            after(64, this::swap);
        }
        private V at(int pot) {
            double x = seat[pot], z = 0;
            if (pot == moving || pot == other) {
                int partner = pot == moving ? other : moving;
                double t = com.customrpg.vfx.VfxShapes.smooth(Math.clamp((age - since) / (double) SWAP, 0, 1));
                x = seat[partner] + (seat[pot] - seat[partner]) * t;
                z = (pot == moving ? .75 : -.75) * Math.sin(Math.PI * t);
            }
            return table.add(new V((x - 1) * APART, 0, z));
        }
        private void swap() {
            moving = ThreadLocalRandom.current().nextInt(3);
            other = (moving + 1 + ThreadLocalRandom.current().nextInt(2)) % 3;
            since = age;
            int before = seat[moving];
            seat[moving] = seat[other];
            seat[other] = before;
            sound(place.person(), "block.decorated_pot.hit", .7, .9 + swaps * .06);
            if (++swaps < SWAPS) after(SWAP, this::swap);
            else after(SWAP + 2, () -> {
                moving = other = -1;
                for (int pot = 0; pot < 3; pot++) { V at = at(pot); box("pot" + pot, place.at(at.x(), at.y(), at.z()), .9, 1.1); }
                open = true;
                hint("hut.choose");
            });
        }
        @Override void touch(Player who, String box) {
            if (!open || chosen || !box.startsWith("pot")) return;
            chosen = true;
            int pot = box.charAt(3) - '0';
            goal[pot] = 1;
            sound(place.person(), "block.decorated_pot.insert", .9, 1);
            after(16, () -> {
                if (pot == under) {
                    finale("gift", place.middle(), RoadVfx.gift(at(pot).add(new V(0, 0, .9)), place.local(player.getLocation()), "emerald"));
                    say("hut.found");
                    win();
                } else { goal[under] = 1; after(24, () -> lose("hut.missed")); }
            });
        }
        @Override void tick() { for (int i = 0; i < 3; i++) lift[i] += (goal[i] - lift[i]) * .35; }
        @Override double reach() { return 17; }
    }
}
