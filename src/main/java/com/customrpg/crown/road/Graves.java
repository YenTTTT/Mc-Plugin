package com.customrpg.crown.road;

import com.customrpg.crown.CrownVfx;
import com.customrpg.crown.npc.NpcService.Choice;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VfxShapes;
import com.customrpg.vfx.VfxRuntime.Look;
import com.customrpg.vfx.VfxMath.Quat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

import java.util.*;

/** Graves without visitors, and one of those who lie there. */
final class Graves {
    private Graves() {}

    private static int stone(String box) { return box.matches("\\d") ? box.charAt(0) - '0' : -1; }

    /** The dead one has forgotten the name. It stands on one of the stones. */
    static final class Name extends Encounter {
        private static final int TRIES = 3;
        final Map<Integer, String> names = new HashMap<>();
        private final Set<Integer> read = new LinkedHashSet<>();
        RoadBook.Lost who;
        private int wrong;
        Name(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) {
            if (player.getLocation().distance(place.person()) > 7.5) { hint("graves.far"); road.end(this, ""); return; }
            who = Encounters.turn(this, road.book().lost);
            List<String> all = new ArrayList<>(who.others().keySet());
            Collections.shuffle(all);
            all = new ArrayList<>(all.subList(0, Math.min(all.size(), place.points().size() - 1)));
            all.add(who.name());
            List<Integer> stones = new ArrayList<>();
            for (int i = 0; i < place.points().size(); i++) stones.add(i);
            Collections.shuffle(stones);
            for (int i = 0; i < all.size(); i++) names.put(stones.get(i), all.get(i));
            clue();
        }
        private void clue() { road.crown().npcs().say(player, RoadsideEvents.guest(place), who.clues(), () -> { if (!over()) hint("graves.read"); }); }
        @Override void touch(Player player, String box) {
            int stone = stone(box);
            if (stone < 0) { if (read.isEmpty()) clue(); else ask(); return; }
            String name = names.get(stone);
            sound(place.points().get(stone), "item.brush.brushing.generic", .7, .9);
            if (name == null) { say("graves.washed"); return; }
            read.add(stone);
            player.sendMessage(Component.text("　" + name, NamedTextColor.WHITE).append(Component.text("　" + (name.equals(who.name()) ? who.epitaph() : who.others().get(name)), NamedTextColor.GRAY)));
            if (read.size() == 2) hint("graves.back");
        }
        private void ask() {
            road.crown().npcs().ask(player, RoadsideEvents.guest(place), read.stream().map(stone -> new Choice(text("graves.are", names.get(stone)), "", () -> answer(stone))).toList());
        }
        private void answer(int stone) {
            if (over()) return;
            if (!names.get(stone).equals(who.name())) {
                if (++wrong >= TRIES) { lose("graves.gone"); return; }
                say("graves.wrong" + wrong);
                return;
            }
            finale("remembered", place.middle(), PlaceVfx.remembered(place.local(place.points().get(stone)).add(new V(0, .6, 0)), place.local(place.person()), who.name()));
            say("graves.remembered", who.name());
            road.bless(player, "quiet");
            win();
        }
        @Override double reach() { return 20; }
        @Override int limit() { return 3600; }
    }

    /** All candles have to burn at the same time, and the wind has other plans. */
    static final class Candles extends Encounter {
        final int count;
        private final int[] until;
        private boolean done;
        Candles(RoadsideEvents road, Place place, Player player) {
            super(road, place, player);
            count = Math.min(5, place.points().size());
            until = new int[count];
        }
        private int burns() { return 70 + count * 34; }
        @Override void start(String box) {
            say("graves.candles", count);
            live("candles", place.middle(), (age, canvas) -> {
                for (int i = 0; i < count && !done; i++) {
                    V at = place.local(place.points().get(i)).add(new V(0, 0, .72));
                    canvas.model(i * 7, Look.block("candle[candles=1]").shaded(), at.add(new V(0, .5, 0)), 1, Quat.IDENTITY);
                    double left = (until[i] - this.age) / (double) burns();
                    if (left > 0) CrownVfx.flame(canvas, i * 7 + 1, at.add(new V(0, .5, 0)), .25 + .4 * VfxShapes.out(left), age + i * 9, true);
                }
            });
            touch(player, box);
        }
        @Override void touch(Player who, String box) {
            int stone = stone(box);
            if (stone < 0 || done) return;
            if (stone >= count) { hint("graves.nocandle"); return; }
            until[stone] = age + burns();
            sound(place.points().get(stone), "item.flintandsteel.use", .6, 1.2);
            int lit = 0;
            for (int each : until) if (each > age) lit++;
            hint("graves.lit", lit, count);
            if (lit < count) return;
            done = true;
            finale("remembered", place.middle(), PlaceVfx.remembered(place.local(place.points().getFirst()).add(new V(0, .8, 0)), place.local(place.points().get(count / 2)), text("graves.thanks")));
            say("graves.bright");
            road.bless(player, "quiet");
            win();
        }
        @Override void tick() {
            for (int i = 0; i < count; i++) if (until[i] != 0 && until[i] <= age) { until[i] = 0; sound(place.points().get(i), "block.candle.extinguish", .8, 1); }
        }
        @Override double reach() { return 20; }
    }
}
