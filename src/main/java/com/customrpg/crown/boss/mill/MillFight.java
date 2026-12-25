package com.customrpg.crown.boss.mill;

import com.customrpg.crown.boss.*;
import com.customrpg.crown.boss.mill.MillVfx.*;
import com.customrpg.mobs.combat.Act;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

import static com.customrpg.crown.boss.Motion.*;
import static com.customrpg.crown.boss.mill.MillParts.*;

/**
 * The scout captain: an empty armour that fights with a halberd and the stone of its mill. The stone goes out on a
 * chain and comes back. Without its head it only hears, and runs to whoever struck it last. Two things open it: breaking
 * the helmet that floats about, and making a noise while the stone is on its way back, for then it catches it with its back.
 */
public final class MillFight extends Fight {
    private static final double SWEEP = 5, WIDE = 130, SLAM = 2.9, BARREL = 1.9, HELMET_WAY = 4;
    private static final int FLIGHT = 12, STUNG = 56;

    private final Kit kit = new Kit(new Motion(this::now, IDLE));
    private Anchor helmet;
    private Spot target;
    private Location heard;
    private long heardAt = -1000, shown = -1000, ripe = Long.MAX_VALUE;
    private double drift;
    private boolean crashed;

    public MillFight(Setting setting) {
        super(setting);
        attack("sweep", this::sweep);
        attack("slam", this::slam);
        attack("millstone", this::millstone);
        attack("barrels", this::barrels);
        attack("blind", this::blind);
    }
    private boolean headless() { return phase() > 1; }

    // ---- scenes

    @Override protected int entrance() {
        hide();
        carried("gear", anchor -> new Gear(anchor, kit));
        show("arrival", new Arrival());
        scene().later(Arrival.BOOTS, () -> wear(EquipmentSlot.FEET, true)).later(Arrival.LEGS, () -> wear(EquipmentSlot.LEGS, true))
                .later(Arrival.CHEST, () -> wear(EquipmentSlot.CHEST, true)).later(Arrival.HALBERD, () -> kit.halberd = true)
                .later(Arrival.HELMET, () -> kit.helmet = true).later(Arrival.STONE, () -> kit.stone = true);
        return Arrival.TICKS;
    }
    @Override protected int phase(int number) {
        kit.running = false;
        kit.stone = true;
        guard(number("hollow"));
        kit.arm.play(to(8, LIFTED), to(HeadOff.TICKS, SAGGING));
        headOff(0);
        return HeadOff.TICKS + 6;
    }
    @Override protected int fall() { show("collapse", new Collapse()); return Collapse.TICKS; }
    @Override protected void opened() {
        kit.running = false;
        kit.stone = !crashed;
        kit.arm.rest(SAGGING);
    }
    @Override protected void closed() {
        crashed = false;
        kit.stone = true;
        kit.arm.rest(IDLE);
        // It has put its head back on. The head disagrees.
        if (headless() && target.gone()) headOff((int) (number("back") * 20));
    }

    // ---- with a head

    private Act sweep(Attack attack, Player prey) {
        kit.arm.play(to(attack.windup - 5, swung(-118)), snap(attack.windup - 2, swung(-50)), to(attack.windup, swung(25)), to(attack.windup + 3, swung(88)), to(attack.windup + 12, swung(96)));
        Act act = strike(attack, cone(SWEEP, WIDE), player -> shove(player, at(), .5)).later(attack.windup + 8, () -> {});
        show(act, "sweep", at(), forward(), new Sweep(attack.windup, SWEEP, WIDE));
        return act;
    }
    private Act slam(Attack attack, Player prey) {
        Location goal = combat.floor(arena.inside(headless() && heard != null ? heard : prey.getLocation(), 1.5));
        int land = attack.windup + FLIGHT;
        kit.arm.play(to(attack.windup - 3, RAISED), to(land - 4, RAISED), snap(land - 2, OVER), to(land, DOWN), to(land + 10, DOWN));
        Act act = leap(attack, goal, FLIGHT, SLAM, player -> shove(player, goal, .7));
        show(act, "slam", goal, forward(), new Slam(land, SLAM));
        return act;
    }
    /** Out and back along one lane. The lane stays lit until the stone has come home. */
    private Act millstone(Attack attack, Player prey) {
        if (headless() && heard != null) face(heard);
        Location from = at();
        Vector way = forward();
        double far = length(from, way);
        var lane = lane(from, way, far + Path.RADIUS, Path.RADIUS * 2);
        int pull = attack.windup + Path.OUT + Path.HOLD, home = pull + Path.BACK_AGAIN;
        Zone[] places = new Zone[Path.TICKS];
        for (int i = 0; i < places.length; i++) places[i] = circle(from.clone().add(way.clone().multiply(Path.along(i, far))), Path.RADIUS)::covers;
        say("stone");
        kit.stone = false;
        kit.arm.play(to(attack.windup / 2, PLANTED), to(attack.windup + Path.TICKS, PLANTED));
        Anchor stone = fixture("stone", from, way, anchor -> new Rolling(anchor, attack.windup, far));
        Act act = act();
        warn(act, lane, attack.windup);
        moving(act, attack.windup, Path.OUT, i -> places[i], attack.k, player -> shove(player, from, .8));
        moving(act, pull, Path.BACK_AGAIN, i -> places[Path.OUT + Path.HOLD + i], attack.k, player -> shove(player, from, -.5));
        act.later(attack.windup, () -> warn(act, lane, Path.OUT + Path.HOLD));
        act.later(home, () -> {
            if (!headless() || now() - heardAt > Path.HOLD + Path.BACK_AGAIN) return;
            crashed = true;
            show("crash", new RunOver(STUNG));
            open(STUNG);
        });
        return act.later(home + Path.STOW, () -> {}).onEnd(done -> { stone.end(); kit.stone = !crashed; });
    }
    /** As far as the room goes: the rim of the arena or the first wall or pillar in the way of either shoulder of the stone. */
    private double length(Location from, Vector way) {
        double far = Math.min(number("chain"), arena.toRim(from, way) - .6);
        Vector side = new Vector(way.getZ(), 0, -way.getX());
        for (double off : new double[]{-.8, 0, .8}) far = Math.min(far, combat.reach(from.clone().add(side.clone().multiply(off)).add(0, 1, 0), way, 24) - .9);
        return Math.max(3, far);
    }
    private Act barrels(Attack attack, Player prey) {
        int stomp = attack.windup / 2, count = many(2, 4);
        kit.arm.play(to(stomp - 4, LIFTED), snap(stomp, PLANTED), to(stomp + 8, PLANTED));
        say("ale");
        Act act = act();
        var frame = VfxMath.Frame.facing(VisualStage.v(at()), facing(), 0);
        List<V> racks = new ArrayList<>(), goals = new ArrayList<>();
        List<Location> places = new ArrayList<>();
        for (Player player : some(count)) places.add(player.getLocation());
        // One each, and the rest near them, so that the way to the boss becomes sticky.
        while (places.size() < count) places.add(prey.getLocation().add(random.nextDouble(-3.5, 3.5), 0, random.nextDouble(-3.5, 3.5)));
        for (Location place : places) {
            Location goal = combat.floor(arena.inside(place, 1.5));
            double angle = Math.atan2(goal.getX() - center().getX(), goal.getZ() - center().getZ()) + random.nextDouble(-1.1, 1.1);
            racks.add(frame.local(VisualStage.v(combat.floor(arena.at(angle, arena.radius() * .82)))));
            goals.add(frame.local(VisualStage.v(goal)));
            var circle = circle(goal, BARREL);
            warn(act, circle, attack.windup);
            act.later(attack.windup, () -> { hit(circle, attack.k, ONLY); puddle(goal); });
        }
        show(act, "barrels", at(), forward(), new Barrels(racks, goals, stomp, attack.windup, BARREL));
        return act;
    }
    private void puddle(Location at) {
        int ticks = (int) (number("puddle") * 20);
        var circle = circle(at, BARREL);
        show("puddle" + random.nextInt(10_000), at, new Vector(0, 0, 1), new Puddle(BARREL, ticks));
        scene().every(4, 5, Math.max(1, ticks / 5 - 3), i -> {
            for (Player player : fighters()) {
                Location feet = player.getLocation();
                if (circle.covers(feet.getX(), feet.getZ()) && feet.getY() - at.getY() < 1) combat.slow(player, .45, 8);
            }
        });
    }

    // ---- without a head

    /** It runs to where it heard something, and past it. */
    private Act blind(Attack attack, Player prey) {
        if (heard == null) listen(prey.getLocation());
        face(heard);
        say("noise");
        double far = Math.max(5, at().distance(heard) + 3);
        kit.arm.play(to(attack.windup - 3, DRAWN), snap(attack.windup + 2, THRUST), to(attack.windup + 16, THRUST));
        sound(at(), "entity.ravager.stunned", .7, .6);
        Act act = charge(attack, forward(), far, (int) Math.round(far * 1.5), 1, player -> shove(player, at(), .9), () -> {
            kit.running = false;
            sound(at(), "block.anvil.place", .6, .7);
        });
        return act.later(attack.windup, () -> { kit.running = true; sound(at(), "entity.ravager.attack", .9, .7); }).onEnd(done -> kit.running = false);
    }
    @Override protected Player aim() {
        Player loud = headless() && heard != null ? nearest(heard) : null;
        return loud == null ? super.aim() : loud;
    }
    @Override protected void stalk(Player prey) {
        if (!headless()) { super.stalk(prey); return; }
        // Steps are loud enough when nothing else is.
        if (now() - heardAt > 40) listen(prey.getLocation());
        if (heard != null) walk(heard, 2.2, .85);
    }
    @Override protected void hurt(Player by, double share) {
        if (!headless()) return;
        listen(by.getLocation());
        if (!isOpen() && random.nextInt(3) == 0) sound(at(), "block.bell.resonate", .5, 1.6);
    }
    private void listen(Location at) {
        boolean fresh = heard == null || now() - shown > 30 || now() - shown > 12 && heard.distance(at) > 3;
        heard = at.clone();
        heardAt = now();
        if (!fresh || isOpen()) return;
        shown = now();
        show("noise", at, new Vector(0, 0, 1), new Noise());
    }

    // ---- the helmet

    private Location hover() { return arena.at(drift, HELMET_WAY).add(0, 1.3, 0); }
    private V local(V world) { return VfxMath.Frame.facing(VisualStage.v(at()), facing(), 0).local(world); }
    /** The far side of the room, seen from the body. */
    private double away() { return Math.atan2(at().getX() - center().getX(), at().getZ() - center().getZ()) + Math.PI; }
    /** It jumps off and floats away. After this time it can be struck. */
    private void headOff(int ticks) {
        kit.helmet = false;
        drift = away();
        Location goal = hover();
        show("head", new HeadOff(local(VisualStage.v(goal))));
        scene().later(HeadOff.TICKS, () -> {
            ripe = now() + ticks;
            helmet = fixture("helmet", goal, new Vector(0, 0, 1), Floating::new);
            target = spot(goal.clone().subtract(0, .5, 0), 1.1, 1.1).tough(number("helmet")).open(false)
                    .onHit((by, share) -> sound(helmet(), "block.chain.hit", .8, 1.2)).onBreak((by, share) -> struck());
        });
    }
    private Location helmet() { V at = helmet.at(); return new Location(arena.world(), at.x(), at.y(), at.z()); }
    private void struck() {
        V from = local(helmet.at());
        helmet.end();
        open((int) (number("open") * 20));
        show("home", new Home(from));
        scene().later(Home.TICKS - 1, () -> kit.helmet = isOpen());
    }
    @Override protected void tick() {
        if (target == null || target.gone()) return;
        if (now() >= ripe) { ripe = Long.MAX_VALUE; helmet.phase = 1; target.open(true); }
        // It keeps away from the body, slower than anybody walks.
        double off = Math.IEEEremainder(away() - drift, Math.PI * 2);
        if (Math.abs(off) > .3) drift += Math.signum(off) * .012;
        Location at = hover();
        helmet.move(VisualStage.v(at)).turn(new V(at().getX() - at.getX(), 0, at().getZ() - at.getZ()));
        if (now() % 2 == 0) target.move(at.subtract(0, .5, 0));
    }
}
