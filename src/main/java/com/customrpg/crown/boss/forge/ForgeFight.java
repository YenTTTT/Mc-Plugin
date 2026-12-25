package com.customrpg.crown.boss.forge;

import com.customrpg.crown.boss.*;
import com.customrpg.crown.boss.forge.ForgeVfx.*;
import com.customrpg.mobs.combat.Act;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

import static com.customrpg.crown.boss.Motion.*;
import static com.customrpg.crown.boss.forge.ForgeParts.*;

/**
 * The colossus that stood up out of the crucible in which the crown was cast. While it glows hardly anything hurts it
 * and its steps burn. Three troughs of water stand at the rim: whoever strikes one is heard, the mace comes down there,
 * and the steam turns gold into a black crust that breaks. When nobody cools it, it boils over.
 */
public final class ForgeFight extends Fight {
    private static final double BLOW = 2.8, REACH = 4.1, SWEEP = 5.8, WIDE = 220, TEAR = 1.7, STEP = 1.7, PRINT = .95, HAND = 1.7, SPILL = 1.6;
    static final double TROUGH_AT = 11.3, WET = 3.1, ISLAND = 2.2;
    private static final int TROUGHS = 3, PRINTS = 4, PRINT_TIME = 110, SOAK = 100, CRAWL = 100;

    private static final class Trough {
        final Location at;
        final Anchor anchor;
        final Spot spot;
        long dry;
        Trough(Location at, Anchor anchor, Spot spot) { this.at = at; this.anchor = anchor; this.spot = spot; }
    }
    private final Kit kit = new Kit(new Motion(this::now, IDLE), new Motion(this::now, HANGING));
    private final List<Trough> troughs = new ArrayList<>();
    private Location trod;
    private double walked;
    private boolean leftFoot;
    /** Where somebody struck a trough. */
    private Location calledTo;
    private long cooled, boiled;
    /** From the stroke on a trough to the stroke of the mace, and whether the attack has been chosen already. */
    private boolean answering;
    private String last = "";
    private Anchor arm;

    public ForgeFight(Setting setting) {
        super(setting);
        learn("hammer", (attack, prey) -> hammer(attack, prey.getLocation()));
        learn("answer", (attack, prey) -> {
            Location there = calledTo == null ? prey.getLocation() : calledTo;
            calledTo = null;
            return hammer(attack, there).onEnd(done -> answering = false);
        });
        learn("sweep", this::sweep);
        learn("tears", this::tears);
        learn("pour", this::pour);
        learn("boil", this::boil);
    }
    private void learn(String id, Attack.Move move) { attack(id, (attack, prey) -> { last = id; return move.run(attack, prey); }); }
    private boolean cracked() { return phase() > 1; }
    private boolean hot() { return kit.heat > .6; }

    // ---- scenes

    @Override protected int entrance() {
        hide();
        kit.heat = kit.warmth = 1;
        kit.white = 1;
        show("casting", new Casting());
        scene().later(Casting.STANDS, () -> { carried("colossus", anchor -> new Colossus(anchor, kit)); kit.right.play(to(0, LIFTED), to(14, LIFTED)); kit.left.play(to(0, UP), to(10, UP)); })
                .later(Casting.STANDS + 12, () -> kit.white = 0);
        fixture("prints", center(), new Vector(0, 0, 1), anchor -> new Footprints(anchor, kit.prints, this::now));
        // One faces the door, the others leave the same room between them.
        double door = 1.75 + Math.PI;
        for (int i = 0; i < TROUGHS; i++) {
            Location at = combat.floor(arena.at(door + i * Math.PI * 2 / TROUGHS, TROUGH_AT));
            Vector inward = center().subtract(at).toVector().setY(0);
            var anchor = fixture("trough" + i, at, inward, TroughView::new);
            anchor.value = 1;
            var trough = new Trough(at, anchor, spot(at, 2.2, 1.5).open(false));
            trough.spot.onHit((by, share) -> call(trough));
            troughs.add(trough);
        }
        return Casting.TICKS;
    }
    @Override protected int phase(int number) {
        calm();
        calledTo = null;
        answering = false;
        if (number == 2) {
            kit.right.play(to(10, PLANTED), to(CrucibleCracks.TICKS, PLANTED));
            kit.left.play(to(14, UP), to(CrucibleCracks.TICKS, UP));
            show("cracks", center(), new Vector(0, 0, 1), new CrucibleCracks());
            return CrucibleCracks.TICKS + 4;
        }
        kit.right.play(to(8, CURLED_MACE), to(ArmOff.LOOSE, CURLED_MACE), to(ArmOff.TICKS, RAISED));
        kit.left.play(to(8, CURLED), to(ArmOff.LOOSE - 4, CURLED), to(ArmOff.LOOSE, APART));
        show("arm-off", new ArmOff());
        scene().later(ArmOff.LOOSE, () -> kit.hasArm = false).later(ArmOff.TICKS, () -> {
            Location at = combat.floor(arena.inside(local(ArmOff.REST), 1));
            arm = fixture("arm", at, forward(), CrawlingArm::new);
            scene().every(40, CRAWL, 10_000, i -> grab());
            scene().every(1, 1, 100_000, i -> crawl());
        });
        return ArmOff.TICKS + 6;
    }
    @Override protected int fall() {
        show("cooling", new Cooling(kit.rig(), kit.hasArm));
        return Cooling.TICKS;
    }
    @Override protected void opened() {
        calm();
        kit.warmth = 0;
        kit.sagging = true;
        kit.right.rest(SAGGING);
        kit.left.rest(LIMP);
    }
    @Override protected void closed() {
        cooled = now();
        kit.sagging = false;
        kit.right.rest(IDLE);
        kit.left.rest(HANGING);
    }
    private void calm() {
        kit.white = 0;
        kit.bowed = 0;
        kit.right.play();
        kit.left.play();
    }
    private Location local(V place) {
        V at = VfxMath.Frame.facing(VisualStage.v(at()), facing(), 0).point(place);
        return new Location(arena.world(), at.x(), at.y(), at.z());
    }

    /** An effect that nobody waits for, with an owner of its own, because the arena already has so much to show. */
    private void splash(String id, Location at, Vector direction, VfxRuntime.Effect effect) {
        Act act = scene();
        show(act, id, at, direction, effect);
        act.later(effect.duration(), () -> {});
    }

    // ---- heat

    @Override protected void tick() {
        if (cooled == 0) cooled = boiled = now();
        // Cold at once, warm slowly.
        kit.heat += Math.clamp(kit.warmth - kit.heat, -.09, 1 / (number("glow") * 20));
        if (!isOpen()) kit.warmth = 1;
        guard(number("cold") + (number("hot") - number("cold")) * kit.heat);
        for (Trough trough : troughs) {
            double full = number("refill") * 20;
            trough.anchor.value = trough.dry == 0 ? 1 : Math.clamp((now() - trough.dry) / full, 0, 1);
            trough.spot.open(trough.anchor.value >= 1 && kit.heat > .97 && !isOpen());
            trough.anchor.phase = trough.spot.open() ? 1 : 0;
        }
        tread();
        if (age() == 70 || age() > 0 && age() % 600 == 0 && now() - cooled > 400) say("cool");
        if (!answering && !isOpen() && now() - Math.max(cooled, boiled) > number("patience") * 20) { boiled = now(); force("boil"); }
        // It does not do the same thing twice in a row, not even when it is asked to.
        if (calledTo != null && !last.equals("answer")) force("answer");
    }
    /** Somebody struck a trough. It has heard that, and it does not think about why. */
    private void call(Trough trough) {
        if (answering || isOpen()) return;
        answering = true;
        calledTo = trough.at.clone().add(center().subtract(trough.at).toVector().setY(0).normalize().multiply(1.3));
        splash("clang", trough.at, center().subtract(trough.at).toVector(), new Clang());
    }
    @Override protected void stalk(Player target) { walk(target.getLocation(), 3.6, hot() ? 1 : .55); }

    /** Where it walks while it glows, the floor burns. */
    private void tread() {
        Location here = at();
        if (trod == null) trod = here;
        double moved = Math.hypot(here.getX() - trod.getX(), here.getZ() - trod.getZ());
        trod = here;
        walked += Math.min(moved, 1);
        if (walked < STEP) return;
        walked = 0;
        leftFoot = !leftFoot;
        sound(here, "entity.warden.step", .9, .6);
        if (!hot()) return;
        Location at = combat.floor(local(new V(leftFoot ? .6 : -.6, 0, .2)));
        if (kit.prints.size() >= PRINTS) kit.prints.removeFirst().until = now();
        var print = new Print(VisualStage.v(at).sub(VisualStage.v(center())), facing(), now(), now() + PRINT_TIME);
        kit.prints.addLast(print);
        var spot = circle(at, PRINT);
        moving(scene(), Print.GLOWS, PRINT_TIME - Print.GLOWS, i -> (x, z) -> now() < print.until && spot.covers(x, z), .25, player -> scorch(player, .4));
    }
    /** Molten gold sticks. */
    private void scorch(Player player, double k) { burn(player, k * number("burn"), 60); }
    private Consumer<Player> melt(double k, double push) { return player -> { if (hot()) scorch(player, k); shove(player, at(), push); }; }

    // ---- what it does

    /** The mace comes down where somebody stands. If that is beside a full trough, the colossus has made a mistake. */
    private Act hammer(Attack attack, Location wish) {
        int w = attack.windup;
        Location goal = combat.floor(arena.inside(wish, 1));
        face(goal);
        double far = at().distance(goal) - REACH, pace = Math.clamp(far / (w - 10.0), -.12, .5);
        kit.right.play(to(w - 8, RAISED), to(w - 5, RAISED), snap(w - 1, OVER), to(w, DOWN), to(w + 16, DOWN));
        kit.left.play(to(w - 8, HELD), to(w, HELD), to(w + 16, HELD));
        var circle = circle(goal, BLOW);
        Act act = strike(attack, circle, melt(.5, .8));
        show(act, "hammer", goal, forward(), new Hammer(w, BLOW, attack.id.equals("answer")));
        act.every(1, 1, w - 8, i -> { if (arena.distance(at()) < arena.radius() - .5 || pace < 0) body().setVelocity(forward().multiply(pace)); });
        act.later(w - 7, () -> body().setVelocity(new Vector()));
        act.later(w - 2, () -> kit.bowed = 24);
        act.later(w, () -> troughs.stream().filter(trough -> trough.anchor.value >= 1 && trough.at.distance(goal) < BLOW + 1).findFirst().ifPresent(this::quench));
        return act.later(w + 14, () -> kit.bowed = 0).later(w + 18, () -> {});
    }
    private void quench(Trough trough) {
        if (!hot()) return;
        trough.dry = now();
        trough.anchor.value = 0;
        splash("burst", trough.at, center().subtract(trough.at).toVector(), new Quench());
        show("hiss", new Hiss());
        open((int) (number("open") * 20));
    }
    /** Once around with the whole weight of it. Only its back is safe, or a long step away. */
    private Act sweep(Attack attack, Player prey) {
        int w = attack.windup;
        kit.right.play(to(w - 6, swung(-140)), to(w - 4, swung(-145)), snap(w - 1, swung(-60)), to(w + 1, swung(20)), to(w + 4, swung(100)), to(w + 16, swung(112)));
        kit.left.play(to(w - 4, APART), to(w + 16, APART));
        Act act = strike(attack, cone(SWEEP, WIDE), melt(.5, 1));
        show(act, "sweep", at(), forward(), new Sweep(kit, w, SWEEP, WIDE));
        return act.later(w + 18, () -> {});
    }
    /** It weeps, and what it weeps is gold. */
    private Act tears(Attack attack, Player prey) {
        int w = attack.windup, count = many(3, 6);
        kit.left.play(to(8, FACE), to(w - 12, FACE), to(w - 6, APART), to(w + 8, APART));
        Act act = act();
        List<Location> places = new ArrayList<>();
        for (Player player : some(count)) places.add(player.getLocation());
        while (places.size() < count) places.add(prey.getLocation().add(aside(2.6 + random.nextDouble(2.5))));
        var frame = VfxMath.Frame.facing(VisualStage.v(at()), facing(), 0);
        List<V> goals = new ArrayList<>();
        for (Location place : places) {
            Location goal = combat.floor(arena.inside(place, .8));
            goals.add(frame.local(VisualStage.v(goal)));
            var circle = circle(goal, TEAR);
            // Drawn by the effect: so many rings would be too much for one screen.
            moving(act, w, 1, i -> circle::covers, attack.k, player -> scorch(player, 1));
        }
        show(act, "tears", at(), forward(), new Tears(goals, w, TEAR));
        return act.later(w + 8, () -> {});
    }
    private Vector aside(double far) { V way = VfxMath.polar(far, random.nextDouble(Math.PI * 2), 0); return new Vector(way.x(), 0, way.z()); }
    /** The crucible over the arena tips. Gold runs over everything except the plates that rise out of the floor. */
    private Act pour(Attack attack, Player prey) {
        int w = attack.windup;
        kit.right.play(to(16, PLANTED), to(w + Pour.STAYS - 8, PLANTED));
        kit.left.play(to(16, UP), to(w + 4, UP), to(w + 14, HANGING));
        List<Shape> islands = new ArrayList<>();
        List<V> places = new ArrayList<>();
        for (Player player : some(3)) island(player.getLocation().add(aside(2.5 + random.nextDouble(2))), islands, places);
        for (int tries = 0; islands.size() < 4 && tries < 60; tries++) island(arena.at(random.nextDouble(Math.PI * 2), 4 + random.nextDouble(arena.radius() - 7)), islands, places);
        Act act = act();
        show(act, "pour", center(), new Vector(0, 0, 1), new Pour(places, w, ISLAND, arena.radius()));
        moving(act, w, Pour.STAYS, i -> (x, z) -> Math.hypot(x - center().getX(), z - center().getZ()) <= Pour.reach(i, arena.radius() + 3) && islands.stream().noneMatch(island -> island.covers(x, z)),
                attack.k, player -> scorch(player, 1.4));
        if (cracked()) act.later(w + Pour.STAYS, () -> spill(many(2, 3)));
        return act.later(w + Pour.STAYS + 6, () -> {});
    }
    private void island(Location wish, List<Shape> islands, List<V> places) {
        Location at = combat.floor(arena.inside(wish, ISLAND + .4));
        if (at.distance(at()) < 3.4) return;
        var shape = circle(at, ISLAND);
        if (islands.stream().anyMatch(other -> other.at().sub(shape.at()).length() < ISLAND * 2 + 1)) return;
        islands.add(shape);
        places.add(shape.at().sub(VisualStage.v(center())));
    }
    /** Some of the gold does not run off. It has a face. Who stands on it in time keeps it down. */
    private void spill(int count) {
        say("spill");
        for (int i = 0; i < count; i++) {
            Player near = fighters().isEmpty() ? null : fighters().get(i % fighters().size());
            Location at = combat.floor(arena.inside((near == null ? center() : near.getLocation()).add(aside(3 + random.nextDouble(2.5))), 1.5));
            Anchor puddle = fixture("spill" + i + "-" + now(), at, center().subtract(at).toVector().add(new Vector(0, 0, .01)), anchor -> new Spill(anchor, SPILL, SOAK));
            pickup(at, SPILL, SOAK, player -> splash("kept", at, new Vector(0, 0, 1), new Kept())).onEnd(done -> {
                puddle.end();
                if (done && add("gold_weeper", at) != null) splash("weeper", at, new Vector(0, 0, 1), new Weeper());
            });
        }
    }
    /** It has not been cooled for too long. Only the wet stones around the troughs stay cool enough to stand on. */
    private Act boil(Attack attack, Player prey) {
        int w = attack.windup;
        boiled = now();
        say("boil");
        kit.right.play(to(14, CURLED_MACE), to(w - 4, CURLED_MACE), snap(w, LIFTED), to(w + 14, LIFTED));
        kit.left.play(to(14, CURLED), to(w - 4, CURLED), snap(w, UP), to(w + 14, UP));
        kit.bowed = 20;
        kit.white = 1;
        Act act = act();
        List<Shape> wet = new ArrayList<>();
        List<V> places = new ArrayList<>();
        for (Trough trough : troughs) { wet.add(circle(trough.at, WET)); places.add(VisualStage.v(trough.at).sub(VisualStage.v(center()))); }
        show(act, "boil", center(), new Vector(0, 0, 1), new Boil(places, VisualStage.v(at()).sub(VisualStage.v(center())), w, WET, arena.radius()));
        flood(act, wet, w, attack.k, player -> scorch(player, 3.2), false);
        act.every(1, 1, w, i -> kit.heat = Math.min(1, kit.heat + .025)).later(w, () -> kit.bowed = -10);
        return act.later(w + 20, () -> {}).onEnd(done -> { kit.white = 0; kit.bowed = 0; });
    }

    // ---- the arm

    private void crawl() {
        if (arm == null || arm.ended() || arm.phase != 0 || isOpen()) return;
        Player near = nearest(armAt());
        if (near == null) return;
        Vector way = near.getLocation().subtract(armAt()).toVector().setY(0);
        if (way.length() < 1.5) return;
        way.normalize();
        arm.move(arm.at().add(VisualStage.v(way.clone().multiply(.05)))).turn(VisualStage.v(way));
    }
    private Location armAt() { V at = arm.at(); return new Location(arena.world(), at.x(), at.y(), at.z()); }
    /** It still wants to hold on to something. */
    private void grab() {
        if (arm == null || arm.ended() || isOpen()) return;
        Player near = nearest(armAt());
        if (near == null || near.getLocation().distance(armAt()) > 9) return;
        Location goal = combat.floor(arena.inside(near.getLocation(), 1));
        V from = arm.at(), to = VisualStage.v(goal);
        int ready = (int) (number("grab") * 20);
        var circle = circle(goal, HAND);
        if (to.sub(from).length() > .3) arm.turn(new V(to.x() - from.x(), 0, to.z() - from.z()));
        arm.phase = 1;
        Act act = scene();
        warn(act, circle, ready);
        act.every(1, 1, ready, i -> {
            double q = VfxShapes.span(i + 1, ready - 10, ready);
            arm.move(from.lerp(to, q).add(new V(0, VfxShapes.swell(q) * 2.6, 0)));
        }).later(ready, () -> {
            arm.phase = 0;
            splash("grab", goal, new Vector(0, 0, 1), new Grab(HAND));
            hit(circle, number("arm"), player -> scorch(player, .6));
        }).onEnd(done -> { if (!arm.ended()) arm.phase = 0; });
    }
}
