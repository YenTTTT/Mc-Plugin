package com.customrpg.crown.boss.tree;

import com.customrpg.crown.boss.*;
import com.customrpg.crown.boss.tree.TreeParts.*;
import com.customrpg.crown.boss.tree.TreeVfx.*;
import com.customrpg.mobs.combat.Act;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VisualStage;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/**
 * The rotten tree: it stands in the middle and never takes a step. Its floor is a year ring chart, and the rings rot one
 * after the other, outward or inward. Players walk in and out with them and break whichever of its three hearts is bare.
 */
public final class TreeFight extends Fight {
    private static final Vector NORTH = new Vector(0, 0, 1);
    private static final double LASH = 2.8, GRIP = 1.5, SPORE = 1.8, ROOM = 2.3, REACH = 9;
    private static final int HOLD = 34;

    private final Kit kit = new Kit();
    private final double[] edges;
    private final int brood;
    private Spot heart;
    private int last = -1;
    private long next = Long.MAX_VALUE, closes;

    public TreeFight(Setting setting) {
        super(setting);
        double room = arena.radius();
        // The first ring is as wide as a blade reaches; the last one covers the rim, where one still takes part.
        edges = new double[]{0, 5, 5 + (room - 5) / 3, 5 + (room - 5) * 2 / 3, room + 2};
        brood = (int) number("brood");
        attack("outward", (attack, prey) -> rings(attack, true));
        attack("inward", (attack, prey) -> rings(attack, false));
        attack("lash", this::lash);
        attack("bind", this::bind);
        attack("spores", this::spores);
        attack("brood", this::brood);
        attack("thirteenth", this::thirteenth);
    }

    // ---- scenes

    @Override protected Location home() { return combat.floor(center()); }
    @Override protected int entrance() {
        hide();
        guard(number("bark"));
        show("arrival", center(), NORTH, new Arrival(arena.radius()));
        scene().later(Arrival.TRUNK, () -> fixture("trunk", center(), NORTH, anchor -> new Trunk(anchor, kit))).later(Arrival.TICKS - 10, () -> kit.rooted = true);
        next = now() + Arrival.TICKS + 120;
        return Arrival.TICKS;
    }
    @Override protected int phase(int number) {
        close();
        kit.slumped = false;
        kit.thrashing = true;
        next = now() + 160;
        int ticks = 44;
        show("shudder", center(), NORTH, new Shudder(ticks));
        scene().later(ticks - 6, () -> kit.thrashing = false);
        // It has just called its children, or named the thirteenth ring.
        force(number == 2 ? "brood" : "thirteenth");
        return ticks;
    }
    @Override protected int fall() { show("withering", center(), NORTH, new Withering()); return Withering.TICKS; }
    @Override protected void opened() { kit.slumped = true; kit.thrashing = false; }
    @Override protected void closed() { kit.slumped = false; next = now() + (long) (number("heart") * 20); }
    /** It is rooted. It only follows people with its eyes. */
    @Override protected void stalk(Player prey) { face(prey.getLocation()); }
    @Override protected double signHeight() { return 10.2; }
    @Override protected double signRadius() { return 3.4; }

    // ---- hearts

    @Override protected void tick() {
        kit.look = Math.atan2(facing().x(), facing().z());
        if (at().distanceSquared(home()) > .1) { Location back = home(); back.setYaw(at().getYaw()); body().teleport(back); }
        if (isOpen()) return;
        if (heart == null && now() >= next) bare();
        else if (heart != null && now() >= closes) { close(); next = now() + (long) (number("heart") * 20); sound(at(), "block.creaking_heart.place", .8, .6); }
    }
    /** The next heart in turn opens for a while. */
    private void bare() {
        int mine = last = (last + 1) % TreeParts.HEARTS;
        kit.heart = mine;
        closes = now() + (long) (number("awake") * 20);
        Location at = arena.at(TreeParts.angle(mine), 1.85).add(0, TreeParts.HEART_HEIGHT - .7, 0);
        sound(at, "block.creaking_heart.spawn", 1, .7);
        sound(at, "block.note_block.bell", .8, .9);
        heart = spot(at, 1.1, 1.4).tough(number("tough")).onHit((by, share) -> sound(at, "block.creaking_heart.hit", 1, .8)).onBreak((by, share) -> {
            heart = null;
            kit.heart = -1;
            show("burst", center(), NORTH, new Burst(TreeParts.angle(mine)));
            open((int) (number("open") * 20));
        });
    }
    private void close() {
        if (heart != null) heart.remove();
        heart = null;
        kit.heart = -1;
    }

    // ---- attacks

    /** Four rings of the floor, one beat apart. Whoever walks into the one that has just burst is safe. */
    private Act rings(Attack attack, boolean outward) {
        var years = new Years(edges, attack.windup, (int) (number("beat") * 20), outward);
        say("rings");
        Act act = act();
        show(act, "rot", center(), NORTH, new Rot(years, arena.radius()));
        int last = years.strike(years.count() - 1) - attack.windup;
        Location middle = center();
        return moving(act, attack.windup, last + 1, i -> i % years.gap() != 0 ? (x, z) -> false
                : (x, z) -> years.covers(i / years.gap(), Math.hypot(x - middle.getX(), z - middle.getZ())), attack.k, player -> combat.slow(player, .3, 30));
    }
    private Act lash(Attack attack, Player prey) {
        Act act = act();
        List<Vector> ways = new ArrayList<>();
        for (Player player : some(many(1, 3))) {
            Vector way = player.getLocation().subtract(center()).toVector().setY(0);
            if (way.lengthSquared() < .01) way = forward();
            Vector unit = way.normalize();
            // Two roots in the same place are one root.
            if (ways.stream().allMatch(other -> other.dot(unit) < .93)) ways.add(unit);
        }
        double length = arena.radius() - 1;
        for (Vector way : ways) {
            var lane = lane(center(), way, length, LASH);
            warn(act, lane, attack.windup);
            show(act, "lash", center(), way, new Lash(attack.windup, length, LASH));
            act.later(attack.windup, () -> hit(lane, attack.k, player -> shove(player, center(), .5)));
        }
        return act.later(attack.windup + 14, () -> {});
    }
    /** Holds whoever is slow. A blow on the roots, by anybody, lets go. */
    private Act bind(Attack attack, Player prey) {
        Act act = act();
        for (Player player : some(many(1, 3))) {
            Location at = combat.floor(player.getLocation());
            var circle = circle(at, GRIP);
            warn(act, circle, attack.windup);
            show(act, "grip", at, NORTH, new Grip(attack.windup, GRIP, HOLD));
            act.later(attack.windup, () -> hit(circle, attack.k, caught -> hold(caught)));
        }
        return act;
    }
    private void hold(Player caught) {
        if (!combat.root(caught, HOLD)) return;
        Location at = caught.getLocation();
        Spot roots = spot(at, 1.5, .8).tough(.001);
        roots.onBreak((by, share) -> { free(caught); show("freed", at, NORTH, new Freed()); });
        scene().later(HOLD, roots::remove);
    }
    private Act spores(Attack attack, Player prey) {
        int count = many(5, 10), gap = 18;
        List<Location> places = new ArrayList<>();
        for (Player player : some(count / 2)) places.add(player.getLocation());
        while (places.size() < count) {
            Player near = fighters().get(random.nextInt(fighters().size()));
            places.add(arena.inside(near.getLocation().add(random.nextDouble(-6, 6), 0, random.nextDouble(-6, 6)), 1));
        }
        List<V> local = new ArrayList<>();
        List<Shape> first = new ArrayList<>(), second = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Location at = places.get(i);
            local.add(new V(at.getX() - center().getX(), 0, at.getZ() - center().getZ()));
            (i % 2 == 0 ? first : second).add(circle(at, SPORE));
        }
        Act act = act();
        show(act, "spores", center(), NORTH, new Spores(local, attack.windup, gap, SPORE));
        return moving(act, attack.windup, gap + 1, i -> {
            List<Shape> now = i == 0 ? first : i == gap ? second : List.of();
            return (x, z) -> now.stream().anyMatch(shape -> shape.covers(x, z));
        }, attack.k, player -> combat.slow(player, .25, 30));
    }
    private Act brood(Attack attack, Player prey) {
        Act act = act();
        int count = many(2, brood);
        double turn = random.nextDouble(Math.PI * 2);
        for (int i = 0; i < count; i++) {
            Location at = combat.floor(arena.at(turn + i * Math.PI * 2 / count, arena.radius() * .5));
            show(act, "cocoon", at, NORTH, new Cocoon(attack.windup));
            act.later(attack.windup, () -> add("bark_spider", at));
        }
        return act;
    }
    /** Everything rots but a few healthy places. The wreath over the roots counts to thirteen. */
    private Act thirteenth(Attack attack, Player prey) {
        List<Shape.Circle> safe = new ArrayList<>();
        for (Player player : some(8)) if (safe.size() < 4 && safe.stream().noneMatch(place -> distance(place, player.getLocation()) <= REACH)) safe.add(healthy(player.getLocation(), safe));
        while (safe.size() < 2) safe.add(healthy(arena.at(random.nextDouble(Math.PI * 2), arena.radius() * .6), safe));
        List<V> local = safe.stream().map(place -> place.at().sub(VisualStage.v(center()))).map(at -> new V(at.x(), 0, at.z())).toList();
        kit.thrashing = true;
        Act act = act();
        show(act, "thirteen", center(), NORTH, new Thirteen(attack.windup, arena.radius(), local, ROOM));
        return flood(act, safe, attack.windup, attack.k, player -> shove(player, center(), .4), false).later(attack.windup, () -> kit.thrashing = false).onEnd(done -> kit.thrashing = false);
    }
    private static double distance(Shape.Circle place, Location at) { return Math.hypot(place.at().x() - at.getX(), place.at().z() - at.getZ()); }
    /** Some steps away from somebody, on open floor, neither in the roots nor on the rim. */
    private Shape.Circle healthy(Location from, List<Shape.Circle> others) {
        Location best = null;
        for (int i = 0; i < 24; i++) {
            double a = random.nextDouble(Math.PI * 2), far = random.nextDouble(4, 7.5);
            Location at = from.clone().add(Math.sin(a) * far, 0, Math.cos(a) * far);
            if (arena.distance(at) < 5.5 || arena.distance(at) > arena.radius() - 3) continue;
            if (best == null) best = at;
            if (others.stream().anyMatch(other -> distance(other, at) < 8) || combat.reach(at.clone().add(-ROOM, 1, 0), new Vector(1, 0, 0), ROOM * 2) < ROOM * 2 - .1
                    || combat.reach(at.clone().add(0, 1, -ROOM), new Vector(0, 0, 1), ROOM * 2) < ROOM * 2 - .1) continue;
            best = at;
            break;
        }
        return circle(combat.floor(best == null ? arena.at(random.nextDouble(Math.PI * 2), 8) : best), ROOM);
    }
}
