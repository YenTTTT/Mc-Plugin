package com.customrpg.crown.road;

import com.customrpg.vfx.VfxMath.V;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The lookout: somebody left a telescope, and a good wind. */
final class Lookout {
    private static final V EYE = new V(0, 8.6, 0);
    private Lookout() {}

    private static double yaw(Location from, Location to) { return Math.toDegrees(Math.atan2(from.getX() - to.getX(), to.getZ() - from.getZ())); }
    /** A point in this direction, seen from the platform. */
    private static V toward(Place place, double yaw, double distance, double height) {
        double turn = Math.toRadians(yaw);
        Location at = place.middle().clone().add(-Math.sin(turn) * distance, height, Math.cos(turn) * distance);
        return place.local(at);
    }

    /** Three lights on the horizon. Who looks at one long enough finds out what is there; a closed waystone then knows them. */
    static final class Stars extends Encounter {
        record Sight(double yaw, String name, Location at, Runnable found) {}
        private static final double FAR = 420, NARROW = 5;
        private static final int LOOK = 24;
        final List<Sight> sights = new ArrayList<>();
        final boolean[] named = new boolean[3];
        private int looking = -1, since;
        private boolean done;
        Stars(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        @Override void start(String box) {
            choose();
            say("lookout.stars");
            live("sights", place.middle(), (age, canvas) -> {
                if (done) return;
                for (int i = 0; i < sights.size(); i++) {
                    double bright = named[i] ? 1 : i == looking ? .5 + .5 * (this.age - since) / LOOK : .42 + .08 * Math.sin(age * .12 + i * 2);
                    RoadVfx.answer(canvas, i * 3, toward(place, sights.get(i).yaw, 23, 12.5), Math.min(1, bright), age);
                }
            });
        }
        private void choose() {
            var crown = road.crown();
            var log = crown.progress().of(player);
            List<Sight> all = new ArrayList<>();
            var story = crown.world().read("crown/story.yml");
            for (var stone : crown.data().waystones().values()) {
                Location at = stone.at().in(place.middle().getWorld());
                // The waystones themselves keep what was found under this flag, and open with a step of the main quest.
                String flag = "stone." + stone.id();
                int step = story.getInt("waystones." + stone.id(), -1);
                if (step != 0 && !(step > 0 && log.done(step)) && !log.has(flag)) all.add(sight(text("lookout.waystone", stone.name()), at, () -> log.mark(flag)));
            }
            all.sort(Comparator.comparingDouble(sight -> place.away(sight.at)));
            List<Sight> found = new ArrayList<>(all.stream().filter(sight -> place.away(sight.at) < FAR).limit(1).toList());
            List<Sight> roadside = new ArrayList<>();
            for (Place other : road.book().places()) if (other != place && other.kind() != Place.Kind.HEN && !log.has("road.seen." + other.id())) roadside.add(sight(other.name(), other.middle(), () -> road.discover(player, other)));
            List<Sight> known = new ArrayList<>();
            for (var town : crown.data().places().values()) if (town.type().town()) known.add(sight(town.name(), town.arrive().in(place.middle().getWorld()), () -> {}));
            for (var more : List.of(roadside, known)) { more.sort(Comparator.comparingDouble(sight -> place.away(sight.at))); found.addAll(more); }
            // Two lights in one direction would be one.
            for (Sight sight : found) if (sights.size() < 3 && sights.stream().allMatch(old -> apart(old.yaw, sight.yaw) > 25)) sights.add(sight);
        }
        private static double apart(double a, double b) { double turn = Math.abs(a - b) % 360; return Math.min(turn, 360 - turn); }
        private Sight sight(String name, Location at, Runnable found) { return new Sight(yaw(place.middle(), at), name, at, found); }
        @Override void tick() {
            if (done) return;
            int now = -1;
            if (player.getLocation().getY() > place.middle().getY() + 5)
                for (int i = 0; i < sights.size(); i++) if (!named[i] && aside(sights.get(i).yaw) < NARROW && player.getLocation().getPitch() < 25) now = i;
            if (now != looking) { looking = now; since = age; if (now >= 0) sound(player.getLocation(), "item.spyglass.use", .5, 1.2); }
            if (looking < 0 || age - since < LOOK) return;
            Sight sight = sights.get(looking);
            named[looking] = true;
            looking = -1;
            sight.found.run();
            sound(player.getLocation(), "block.amethyst_block.chime", .9, 1.2);
            player.sendMessage(Component.text("　" + text("lookout.there") + " ", NamedTextColor.GRAY).append(Component.text(sight.name, RoadsideEvents.GOLD))
                    .append(Component.text("　" + Math.round(place.away(sight.at)) + " 格", NamedTextColor.GRAY)));
            int left = 0;
            for (int i = 0; i < sights.size(); i++) if (!named[i]) left++;
            if (left > 0) return;
            done = true;
            finale("relay", place.middle(), RoadVfx.figure("lamp"));
            say("lookout.seen");
            road.bless(player, "view");
            win();
        }
    }

    /** A kite goes where the wind goes; whoever follows it with their eyes keeps it up. */
    static final class Kite extends Encounter {
        private static final double WIDE = 15;
        private static final int NEEDS = 260;
        private double pull = .5, yaw;
        private int held;
        private boolean done;
        Kite(RoadsideEvents road, Place place, Player player) { super(road, place, player); }
        double wind() { return yaw + 40 * Math.sin(age * .024) + 22 * Math.sin(age * .061 + 1); }
        private V kite() { return toward(place, wind(), 13, 10.5 + 4.5 * pull + .5 * Math.sin(age * .09)); }
        @Override void start(String box) {
            yaw = Math.toDegrees(Math.atan2(-place.forward().getX(), place.forward().getZ()));
            say("lookout.kite");
            sound(place.at(0, 8, 2), "entity.breeze.idle_ground", .6, 1.4);
            live("kite", place.middle(), (age, canvas) -> { if (!done) PlaceVfx.kite(canvas, EYE.add(new V(0, -.4, 1.6)), kite(), pull, age); });
        }
        @Override void tick() {
            if (done || age < 30) return;
            boolean good = aside(wind()) < WIDE && player.getLocation().getPitch() < 20;
            pull = Math.clamp(pull + (good ? .02 : -.012), 0, 1);
            if (good) held += 2;
            if (age % 40 == 0) sound(place.at(0, 10, 6), "block.wool.step", .7, .7 + pull);
            if (pull <= 0) { lose("lookout.fell"); return; }
            int full = Math.min(12, held * 12 / NEEDS);
            hint(player, Component.text(text(good ? "lookout.flies" : "lookout.follow") + "　", good ? NamedTextColor.GREEN : NamedTextColor.RED)
                    .append(Component.text("■".repeat(full), RoadsideEvents.GOLD)).append(Component.text("□".repeat(12 - full), NamedTextColor.DARK_GRAY)));
            if (held < NEEDS) return;
            done = true;
            finale("gift", place.middle(), RoadVfx.gift(new V(0, 7, .4), place.local(player.getLocation()), "feather"));
            say("lookout.landed");
            road.bless(player, "view");
            win();
        }
    }
}
