package com.customrpg.crown.boss.marshal;

import com.customrpg.crown.boss.*;
import com.customrpg.crown.boss.marshal.MarshalVfx.*;
import com.customrpg.mobs.combat.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import static com.customrpg.crown.boss.Motion.*;
import static com.customrpg.crown.boss.marshal.MarshalParts.*;

/**
 * The marshal fights in three uniforms: a blue one with spear and shields, a purple one with a hammer and trenches, a red
 * one with two blades and riders. The banner he plants shows which. While it stands, arrows and soldiers keep coming;
 * whoever breaks it tears the uniform off him. Later somebody runs around with the banner. At the end he wears all three,
 * every banner rules a third of the field, and the army behind a broken banner understands and throws its spears at him.
 */
public final class MarshalFight extends Fight {
    private static final Vector NORTH = new Vector(0, 0, 1);
    private static final String[] NAMES = {"dawn", "deep", "ember"}, SOLDIERS = {"faceless_elite_blue", "faceless_elite_purple", "faceless_elite_red"};
    private static final double THRUST = 9.5, HAMMER = 2.9, QUAKE = 6.4, CUT = 5.2, CARRIED = 8.5, PLANTED = 8;
    private static final int QUAKE_AFTER = 18, CUT_AFTER = 16, CHANGE = 46;

    /** A banner that stands, or runs. */
    private static final class Flag {
        final int army;
        final Anchor anchor;
        Spot spot;
        Flag(int army, Anchor anchor) { this.army = army; this.anchor = anchor; }
    }

    private final Kit kit = new Kit(this::now);
    private final double room;
    private final Flag[] flags = new Flag[3];
    private final boolean[] awake = new boolean[3];
    private double turned, running;
    /** Something crosses the whole field. The archers wait until it is over. */
    private Act crossing;
    private long volley, soldier;
    private int orders;
    private Act arrows, dressing;
    private Location before;

    public MarshalFight(Setting setting) {
        super(setting);
        room = arena.radius();
        attack("thrust", this::thrust);
        attack("line", this::line);
        attack("hammer", this::hammer);
        attack("trench", this::trench);
        attack("cuts", this::cuts);
        attack("cavalry", this::cavalry);
    }

    // ---- scenes

    @Override protected int entrance() {
        hide();
        guard(number("uniform"));
        carried("marshal", anchor -> new MarshalParts.Figure(anchor, kit));
        show("arrival", new Arrival());
        dressing = scene().every(0, 1, Arrival.STANDS, i -> kit.dissolve = 1 - (i + 1) / (double) Arrival.STANDS)
                .later(Arrival.DRESSED, () -> wear(DAWN));
        raise(dressing, Arrival.TICKS - 8, 8);
        return Arrival.TICKS;
    }
    @Override protected int phase(int number) {
        // He may have been changing anyway, or planting a banner.
        if (dressing != null) dressing.stop();
        for (int i = 0; i < 3; i++) strike(i);
        kit.bare = true;
        kit.nod = 0;
        kit.spine.rest(STANDING);
        show("torn", new Torn(kit.uniform, 40));
        show("dressed", new Dressed(number == 2 ? EMBER : ALL));
        dressing = scene().later(12, () -> wear(number == 2 ? EMBER : ALL));
        raise(dressing, CHANGE - 14, 12);
        if (number == 3) {
            // One army behind each banner.
            turned = random.nextDouble(Math.PI * 2);
            fixture("armies", center(), NORTH, anchor -> new Armies(anchor, room, turned, awake));
        }
        return CHANGE;
    }
    @Override protected int fall() {
        Player near = nearest(at());
        Vector way = near == null ? forward() : near.getLocation().subtract(at()).toVector().setY(0);
        if (way.lengthSquared() < .01) way = forward();
        kit.bare = true;
        kit.dissolve = 0;
        show("truce", at(), way, new Truce(kit));
        show("standing", center(), NORTH, new Standing(room, turned));
        return Truce.TICKS;
    }
    /** The helmet says it, from the ground. */
    @Override protected int lastWords() { return Truce.SPEAKS; }
    @Override protected void opened() {
        kit.spine.rest(KNEELING);
        kit.right.rest(DROPPED);
        kit.left.rest(LOW);
        kit.nod = 1;
        // Now everybody should look at him.
        for (Flag flag : flags) if (flag != null) flag.spot.open(false);
    }
    @Override protected void closed() {
        kit.nod = 0;
        kit.spine.rest(STANDING);
        ready();
        for (Flag flag : flags) if (flag != null) flag.spot.open(true);
        if (standing() > 0) return;
        int next = phase() == 3 ? ALL : (kit.uniform + 1) % (phase() == 1 ? 2 : 3);
        dressing = scene().later(10, () -> wear(next));
        show(dressing, "dressed", at(), forward(), new Dressed(next));
        raise(dressing, (int) (number("fresh") * 20), 12);
    }
    private void wear(int uniform) {
        kit.uniform = uniform;
        kit.bare = false;
        kit.armed = true;
        kit.weapon = uniform == ALL ? random.nextInt(3) : uniform;
        ready();
        if (uniform != ALL) say(NAMES[uniform]);
    }
    private void ready() {
        kit.right.rest(restOf(kit.weapon));
        kit.left.rest(leftOf(kit.weapon));
    }
    @Override protected double signHeight() { return 3.3; }
    /** Only what fits his uniform, and nothing crosses the field while arrows are in the air. */
    @Override protected boolean wants(Attack next) {
        String attack = next.id;
        boolean crosses = attack.equals("line") || attack.equals("trench") || attack.equals("cavalry");
        return (phase() == 3 || weaponOf(attack) == kit.uniform) && !(crosses && arrows != null && arrows.running());
    }
    private static int weaponOf(String attack) { return switch (attack) { case "thrust", "line" -> DAWN; case "hammer", "trench" -> DEEP; default -> EMBER; }; }
    @Override protected void stalk(Player prey) { walk(prey.getLocation(), 3, kit.weapon == EMBER ? 1.15 : .9); }
    @Override protected void tick() {
        Location at = at();
        if (before != null) kit.walked += Math.min(.6, Math.hypot(at.getX() - before.getX(), at.getZ() - before.getZ()));
        before = at;
        if (phase() == 2) carry();
        if (isOpen() || standing() == 0) return;
        if (now() >= volley && (crossing == null || !crossing.running())) { volley = now() + (long) (number("volley") * 20); order(); }
        if (now() >= soldier) {
            soldier = now() + (long) (number("soldiers") * 20);
            int wanted = many(1, 4);
            Flag flag = next();
            if (adds().size() < wanted) add(SOLDIERS[flag.army], place(flag.anchor.at()));
        }
    }

    // ---- banners

    private int standing() { int count = 0; for (Flag flag : flags) if (flag != null) count++; return count; }
    /** The banners take turns. */
    private Flag next() {
        do orders++; while (flags[orders % 3] == null);
        return flags[orders % 3];
    }
    private Location place(V at) { return new Location(arena.world(), at.x(), at.y(), at.z()); }
    /** He lifts his hand, and a little later the banner of his uniform stands there, or all three. */
    private void raise(Act act, int after, int ticks) {
        act.later(after, () -> kit.left.play(to(ticks - 2, UP_HIGH), snap(ticks, LOW), to(ticks + 6, LOW)));
        act.later(after + ticks, () -> {
            volley = now() + 70;
            soldier = now() + 100;
            if (phase() == 3) { for (int i = 0; i < 3; i++) plant(i, arena.at(turned + i * Math.PI * 2 / 3, Math.min(PLANTED, room - 4)), false); return; }
            if (phase() == 2) running = Math.atan2(center().getX() - at().getX(), center().getZ() - at().getZ());
            plant(kit.uniform, phase() == 2 ? arena.at(running, CARRIED) : arena.inside(ahead(-1.6).add(forward().getZ() * 1.4, 0, -forward().getX() * 1.4), 2), phase() == 2);
        });
    }
    private void plant(int army, Location to, boolean carried) {
        Location at = combat.floor(to);
        Flag flag = flags[army] = new Flag(army, fixture("banner" + army, at, NORTH, anchor -> new Banner(anchor, army, carried)));
        flag.spot = spot(at, 1.2, 2.2).tough(number("tough") / (phase() == 3 ? 2 : 1)).onHit((by, share) -> sound(at, "block.wood.hit", 1, .8)).onBreak((by, share) -> broken(flag));
    }
    private void strike(int army) {
        if (flags[army] == null) return;
        flags[army].spot.remove();
        flags[army].anchor.end();
        flags[army] = null;
        if (arrows != null) arrows.stop();
    }
    private void broken(Flag flag) {
        Location at = place(flag.anchor.at());
        strike(flag.army);
        sound(at, "entity.zombie.break_wooden_door", .8, .8);
        sound(at, "entity.sheep.shear", 1, .5);
        double length = number("open");
        if (phase() < 3) { kit.bare = true; show("torn", new Torn(kit.uniform, 70)); }
        else {
            awake[flag.army] = true;
            int understood = 0;
            for (boolean army : awake) if (army) understood++;
            length += number("army") * understood;
            if (standing() == 0) { kit.bare = true; show("torn", new Torn(ALL, 90)); }
            V from = VisualStage.v(arena.at(turned + flag.army * Math.PI * 2 / 3, room + 1));
            show("salute", new Salute(VfxMath.Frame.facing(VisualStage.v(at()), facing(), 0).local(from), flag.army, 60));
            say("army");
            // The spears arrive, and he feels every one of them.
            scene().later(Salute.FLIGHT, () -> kit.spine.play(snap(2, BACKWARD), to(6, STANDING), snap(8, BACKWARD), to(22, KNEELING)));
        }
        open((int) (length * 20));
    }
    @Override protected String weakness() { return phase() == 3 && standing() == 0 ? "empty" : "opening"; }
    /** Somebody runs around the field with the banner, away from whoever wants it, but slower than people walk. */
    private void carry() {
        for (Flag flag : flags) {
            if (flag == null) continue;
            Player near = nearest(place(flag.anchor.at()));
            double side = 1;
            if (near != null) side = Math.IEEEremainder(running - Math.atan2(near.getLocation().getX() - center().getX(), near.getLocation().getZ() - center().getZ()), Math.PI * 2) >= 0 ? 1 : -1;
            running += side * .07 / CARRIED;
            V at = VisualStage.v(combat.floor(arena.at(running, CARRIED)));
            flag.anchor.move(at).turn(new V(Math.cos(running) * side, 0, -Math.sin(running) * side));
            if (now() % 2 == 0) flag.spot.move(place(at));
        }
    }
    /** Arrows on one half of the field, or on the third that belongs to the banner. */
    private void order() {
        Flag flag = next();
        Player prey = aim();
        boolean third = phase() == 3;
        double toward = third ? turned + flag.army * Math.PI * 2 / 3 : prey == null ? 0 : Math.atan2(prey.getLocation().getX() - center().getX(), prey.getLocation().getZ() - center().getZ());
        V banner = flag.anchor.at().sub(VisualStage.v(center()));
        int aim = (int) (number("aim") * 20);
        var shot = new Volley(flag.army, room, toward, third ? Math.PI * 2 / 3 : Math.PI, aim, banner);
        arrows = scene();
        show(arrows, "volley", center(), NORTH, shot);
        Location middle = center();
        moving(arrows, aim, 1, i -> (x, z) -> shot.covers(x - middle.getX(), z - middle.getZ()), number("arrow"), player -> { if (flag.army == EMBER) burn(player, .3, 40); });
        // As long as the arrows are on their way they can be called back.
        arrows.later(aim + 20, () -> {});
    }

    // ---- what he does himself

    /** He takes the weapon the attack needs. */
    private void take(int weapon) {
        if (kit.weapon == weapon) return;
        kit.weapon = weapon;
        ready();
    }
    private Act thrust(Attack attack, Player prey) {
        take(DAWN);
        int w = attack.windup;
        kit.right.play(to(w - 4, SPEAR_BACK), snap(w, SPEAR_OUT), to(w + 10, SPEAR_OUT));
        kit.left.play(to(w - 4, SHIELD), to(w, SHIELD_WIDE), to(w + 10, SHIELD_WIDE));
        kit.spine.play(to(w - 4, BACKWARD), snap(w, LEANING), to(w + 10, LEANING));
        Act act = strike(attack, lane(at(), forward(), THRUST, 2.2), player -> shove(player, at(), .7)).later(w + 12, () -> {});
        show(act, "thrust", at(), forward(), new Thrust(w, THRUST));
        return act;
    }
    private Act hammer(Attack attack, Player prey) {
        take(DEEP);
        int w = attack.windup;
        kit.right.play(to(w - 5, HAMMER_UP), snap(w - 2, HAMMER_OVER), to(w, HAMMER_DOWN), to(w + QUAKE_AFTER + 8, HAMMER_DOWN));
        kit.spine.play(to(w - 5, BACKWARD), snap(w, LEANING), to(w + QUAKE_AFTER + 6, LEANING));
        Location goal = combat.floor(arena.inside(ahead(3), .5));
        Act act = strike(attack, circle(goal, HAMMER), player -> shove(player, at(), .5));
        // Whoever jumped back too far jumps in again: the hole is safe by then.
        moving(act, w + QUAKE_AFTER, 1, i -> ring(goal, HAMMER, QUAKE)::covers, attack.k * .8, player -> combat.slow(player, .3, 25));
        show(act, "hammer", goal, forward(), new Hammer(w, QUAKE_AFTER, HAMMER, QUAKE));
        return act.later(w + QUAKE_AFTER + 8, () -> {});
    }
    private Act cuts(Attack attack, Player prey) {
        take(EMBER);
        int w = attack.windup, second = w + CUT_AFTER;
        kit.right.play(to(w - 4, swung(-165)), snap(w - 1, swung(-110)), to(w + 2, swung(0)), to(second + 6, swung(25)));
        kit.left.play(to(w, mirrored(swung(-120))), to(second - 4, mirrored(swung(-165))), snap(second - 1, mirrored(swung(-110))), to(second + 2, mirrored(swung(0))), to(second + 10, mirrored(swung(25))));
        kit.spine.play(to(w - 4, BACKWARD), snap(w, STANDING), to(second - 4, BACKWARD), snap(second, LEANING), to(second + 10, LEANING));
        Act act = act();
        for (int i = 0; i < 2; i++) {
            int strike = i == 0 ? w : second, shown = i * 10;
            var cone = new Shape.Cone(VisualStage.v(at()), VfxMath.rotate(facing(), V.UP, Math.toRadians(i == 0 ? -75 : 75)), CUT, 150);
            if (shown == 0) warn(act, cone, strike); else act.later(shown, () -> warn(act, cone, strike - shown));
            act.later(strike, () -> hit(cone, attack.k, player -> burn(player, .3, 40)));
        }
        show(act, "cuts", at(), forward(), new Cuts(w, second, CUT));
        return act.later(second + 12, () -> {});
    }

    // ---- what his soldiers do

    private interface Local { boolean covers(int tick, double x, double z); }
    /** Something that crosses the whole field along a way; places are local to its middle. */
    private void across(Act act, Vector way, int delay, int ticks, Local where, double k) {
        var frame = VfxMath.Frame.facing(VisualStage.v(center()), VisualStage.v(way), 0);
        moving(act, delay, ticks, i -> (x, z) -> { V at = frame.local(new V(x, arena.floor(), z)); return where.covers(i, at.x(), at.z()); }, k, player -> combat.slow(player, .3, 20));
    }
    private Vector anyWay() { double a = random.nextDouble(Math.PI * 2); return new Vector(Math.sin(a), 0, Math.cos(a)); }
    private double beside(Vector way, Player prey) { return VfxMath.Frame.facing(VisualStage.v(center()), VisualStage.v(way), 0).local(VisualStage.v(prey.getLocation())).x(); }
    private void command(int windup, int weapon) {
        take(weapon);
        kit.right.play(to(windup - 4, weapon == DAWN ? SPEAR_BACK : weapon == DEEP ? HAMMER_UP : swung(-40)), snap(windup, weapon == DAWN ? SPEAR_OUT : weapon == DEEP ? HAMMER_DOWN : swung(5)), to(windup + 14, weapon == DAWN ? SPEAR_OUT : weapon == DEEP ? HAMMER_DOWN : swung(5)));
        kit.spine.play(to(windup - 4, BACKWARD), snap(windup, LEANING), to(windup + 12, LEANING));
    }
    private Act line(Attack attack, Player prey) {
        command(attack.windup, DAWN);
        Vector way = anyWay();
        // A squad comes straight at him who is meant, so he has to look for the gap.
        var line = new Line(room, attack.windup, beside(way, prey) - Line.SQUAD * random.nextDouble(.3, .7));
        Act act = crossing = act();
        show(act, "line", center(), way, line);
        across(act, way, attack.windup, line.ticks(), line::covers, attack.k);
        return act;
    }
    private Act trench(Attack attack, Player prey) {
        command(attack.windup, DEEP);
        Vector way = anyWay();
        var trench = new Trench(room, attack.windup, beside(way, prey) % Trench.APART);
        Act act = crossing = act();
        show(act, "trench", center(), way, trench);
        across(act, way, attack.windup, 1, (i, x, z) -> trench.covers(x), attack.k);
        return act.later(attack.windup + 20, () -> {});
    }
    private Act cavalry(Attack attack, Player prey) {
        command(attack.windup, EMBER);
        Vector way = anyWay();
        var riders = new Cavalry(room, attack.windup, beside(way, prey));
        Act act = crossing = act();
        show(act, "cavalry", center(), way, riders);
        for (int wave = 0; wave < 2; wave++) {
            int mine = wave;
            across(act, way, attack.windup + wave * Cavalry.BETWEEN, riders.ticks(), (i, x, z) -> riders.covers(mine, i, x, z), attack.k);
        }
        return act;
    }
}
