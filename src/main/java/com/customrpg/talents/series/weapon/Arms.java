package com.customrpg.talents.series.weapon;

import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * The armoury: what the weapons are made of, how they move, and the one effect that shows all weapons of a player.
 * Local axes of every weapon: +y toward the business end, +x where the edge cuts, +z its flat side.
 */
final class Arms {
    private Arms() {}
    static final Look STEEL = Look.block("iron_block"), PLATE = Look.block("polished_andesite"), WHITE = Look.block("quartz_block"), BLACK = Look.block("netherite_block"),
            GOLD = Look.block("gold_block"), VEIN = Look.block("gilded_blackstone"), HAFT = Look.block("stripped_dark_oak_log"), WOOD = Look.block("stripped_spruce_log"),
            WRAP = Look.block("black_terracotta"), TASSEL = Look.block("red_wool"), GEM = Look.block("diamond_block"), LINK = Look.block("iron_chain[axis=y]");
    private static final V FLAT = new V(0, 0, 1);

    /** How much of a weapon is shown. A player may own 128 models, so only the weapon of the moment shows everything. */
    enum Detail {
        WHOLE(0), STANDING(2), TRAVELLING(1), WAITING(4);
        private final int bit;
        Detail(int bit) { this.bit = bit; }
    }
    /** @param sparse the thriftier details this part still belongs to, by their bits */
    record Part(Look look, V at, V size, Quat turn, int sparse) {
        /** Only in the skill that brought the weapon. */
        Part fine() { return new Part(look, at, size, turn, 0); }
        /** Out of sight while the weapon is stuck in the ground. */
        Part buried() { return new Part(look, at, size, turn, 1); }
        /** Too small to miss on a weapon that flies by. */
        Part still() { return new Part(look, at, size, turn, 2); }
        /** Enough of these make the outline of a small weapon that waits for its turn. */
        Part core() { return new Part(look, at, size, turn, 7); }
        boolean in(Detail detail) { return detail == Detail.WHOLE || (sparse & detail.bit) != 0; }
    }
    private static Part part(Look look, double x, double y, double z, double w, double h, double d, V axis, double degrees) { return new Part(look, new V(x, y, z), new V(w, h, d), Quat.axis(axis, Math.toRadians(degrees)), 3); }
    private static Part box(Look look, double x, double y, double z, double w, double h, double d) { return part(look, x, y, z, w, h, d, FLAT, 0); }
    private static Part box(Look look, double x, double y, double z, double w, double h, double d, double degrees) { return part(look, x, y, z, w, h, d, FLAT, degrees); }
    /** Turned around the long axis, so a square pole shows its corner. */
    private static Part pole(Look look, double y, double w, double h) { return part(look, 0, y, 0, w, h, w, V.UP, 45); }
    private static Part wing(Look look, double x, double y, double z, double w, double h, double d, double degrees) { return part(look, x, y, z, w, h, d, V.UP, degrees); }

    enum Kind {
        SPEAR(new V(0, 1.96, 0), 152, 90, pole(HAFT, -.6, .12, 3.2).core(), pole(TASSEL, .84, .3, .36), pole(GOLD, 1.08, .22, .16).fine(), box(STEEL, 0, 1.42, 0, .44, .44, .08, 45).core(), box(STEEL, 0, 1.76, 0, .34, .7, .08).core(),
                box(STEEL, 0, 2.11, 0, .24, .24, .078, 45).buried(), box(BLACK, 0, 1.62, 0, .07, 1, .12).still()),
        AXE(new V(.86, 1.1, 0), 128, 0, pole(HAFT, -.35, .15, 3.2).core(), box(BLACK, .1, 1.1, 0, .46, .6, .24), box(PLATE, .58, 1.205, 0, .78, .5, .13, 20).core(), box(PLATE, .58, .995, 0, .78, .5, .13, -20).core(),
                box(STEEL, 1.0, 1.4, 0, .14, .66, .08, 20).buried(), box(STEEL, 1.0, .8, 0, .14, .66, .08, -20), box(GOLD, -.24, 1.1, 0, .26, .26, .18, 45).fine()),
        SILVER(new V(0, 1.45, 0), 172, 90, box(STEEL, 0, .92, 0, .26, 1.72, .08).core(), box(STEEL, 0, 1.78, 0, .184, .184, .078, 45).buried(), box(BLACK, 0, .84, 0, .07, 1.4, .11).still(), box(GOLD, 0, 0, 0, .78, .13, .18).core(), pole(WRAP, -.28, .11, .5).core(), pole(GOLD, -.58, .17, .17)),
        SHADOW(new V(0, 1.45, 0), 172, 90, box(BLACK, 0, .92, 0, .26, 1.72, .08).core(), box(BLACK, 0, 1.78, 0, .184, .184, .078, 45).buried(), box(STEEL, 0, .84, 0, .07, 1.4, .11).still(), box(GOLD, 0, 0, 0, .78, .13, .18).core(), pole(WRAP, -.28, .11, .5).core(), pole(GOLD, -.58, .17, .17)),
        HAMMER(new V(.55, 1.3, 0), 142, 0, pole(HAFT, -.45, .17, 2.9).core(), box(VEIN, 0, 1.15, 0, 1.15, .7, .7).core(), box(STEEL, .68, 1.15, 0, .24, .86, .86).core(), box(STEEL, -.68, 1.15, 0, .24, .86, .86).core(), box(GOLD, 0, 1.15, 0, .2, .78, .78), pole(STEEL, 1.6, .28, .24).fine(), pole(GOLD, -1.92, .26, .2).still()),
        // Stands on its butt, or nobody would know it for a crossbow.
        CROSSBOW(new V(0, -.74, 0), 14, 90, box(WOOD, 0, -.05, 0, .18, 1.7, .22).core(), box(STEEL, .42, .62, 0, .88, .12, .16, -24).core(), box(STEEL, -.42, .62, 0, .88, .12, .16, 24).core(), box(HAFT, 0, .08, .24, .24, .66, .28), box(WHITE, .38, .18, 0, .9, .045, .045, 30).still(), box(WHITE, -.38, .18, 0, .9, .045, .045, -30).still(), box(GOLD, 0, .86, 0, .24, .18, .28).fine()),
        // Cross and boss go right through: its owner mostly sees the back.
        SHIELD(new V(0, -.8, 0), 0, 0, wing(PLATE, 0, 0, .06, .96, 2.1, .14, 0).core(), wing(PLATE, .74, 0, -.06, .62, 2, .14, 24).core(), wing(PLATE, -.74, 0, -.06, .62, 2, .14, -24).core(), box(STEEL, 0, 0, .06, .17, 2.1, .3), box(GOLD, 0, .34, .06, .46, .46, .42, 45).core(), box(STEEL, 0, 1.06, .04, 1.02, .14, .28).still(), box(STEEL, 0, .34, .06, 1, .16, .26).fine()),
        // The blade bends back toward the hand, and the chain hangs from the other end.
        SICKLE(new V(1.3, .05, 0), 64, 0, pole(HAFT, .05, .13, 1.8).core(), pole(WRAP, -.5, .17, .62).still(), pole(GOLD, .96, .25, .22), box(BLACK, .17, 1.11, 0, .76, .34, .1, 18.7).core(), box(STEEL, .75, 1.1, 0, .62, .31, .09, -25.6).core(), box(STEEL, 1.14, .74, 0, .6, .24, .085, -59.7).core(),
                box(STEEL, 1.3, .22, 0, .56, .15, .08, -87.5).core(), box(LINK, 0, -1.2, 0, .7, .7, .7).still(), pole(BLACK, -1.66, .3, .3).still()),
        // Broad enough to stand on.
        GREAT(new V(0, 1.45, 0), 168, 90, box(STEEL, 0, .4, 0, .48, 2.2, .1).core(), box(STEEL, 0, 1.5, 0, .339, .339, .098, 45), box(STEEL, 0, 1.5, 0, .26, .9, .094).buried(), box(STEEL, 0, 1.95, 0, .184, .184, .092, 45).fine(), box(GEM, 0, .42, 0, .1, 2.1, .13).core(),
                box(GOLD, .32, -.68, 0, .68, .17, .2, 22).core(), box(GOLD, -.32, -.68, 0, .68, .17, .2, -22).core(), pole(WRAP, -1.06, .15, .62).core(), pole(GOLD, -1.42, .23, .2), pole(TASSEL, -1.75, .13, .5).still());

        /** The point of the weapon that rests on the ground once it stands. */
        final V bite;
        private final double tilt, roll;
        final List<Part> parts;
        /** Tilt is the angle of the head from straight up, toward where the weapon flew; roll turns its flat side to the viewer. */
        Kind(V bite, double tilt, double roll, Part... parts) { this.bite = bite; this.tilt = Math.toRadians(tilt); this.roll = Math.toRadians(roll); this.parts = List.of(parts); }
        boolean blade() { return this == SILVER || this == SHADOW || this == GREAT; }
        int count(Detail detail) { return (int) parts.stream().filter(part -> part.in(detail)).count(); }
        /** The twin blades are two weapons, but not two different ones. */
        Kind family() { return this == SHADOW ? SILVER : this; }
        /** The part that leaves a trail in the air. */
        V heel() { return bite.mul(.5); }
        V tip() { return bite.mul(1.14); }
    }

    /** Where a weapon is, how it is turned, and how large it is. */
    record Pose(V at, Quat turn, double size) {
        Pose mix(Pose other, double share) { return new Pose(at.lerp(other.at, share), turn.slerp(other.turn, share), size + (other.size - size) * share); }
        /** A point of the weapon, given in its own axes. */
        V point(V local) { return at.add(turn.rotate(local.mul(size))); }
        /** The same pose seen from a local frame. */
        Pose local(Frame frame) { Quat q = frame.rotation(); return new Pose(frame.local(at), new Quat(-q.x(), -q.y(), -q.z(), q.w()).mul(turn), size); }
    }
    /** One slot per part. */
    static void draw(Canvas c, int slot, List<Part> parts, Pose pose, Detail detail) {
        if (pose.size < .03) return;
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            if (!part.in(detail)) continue;
            c.model(slot + i, part.look, pose.point(part.at), part.size.mul(pose.size), pose.turn.mul(part.turn));
        }
    }

    // ---- turning

    /** A weapon held in an upright plane. Angle 0 points straight up, 90 degrees straight along the way; the edge leads the swing. */
    static Quat swing(V way, double angle) {
        V flat = new V(way.x(), 0, way.z()).unit(), axis = V.UP.mul(Math.cos(angle)).add(flat.mul(Math.sin(angle))), edge = V.UP.mul(-Math.sin(angle)).add(flat.mul(Math.cos(angle)));
        return orient(axis, edge.cross(axis));
    }
    static Quat along(V axis) { return orient(axis, Math.abs(axis.unit().y()) > .95 ? V.FORWARD : V.UP); }
    /** How a weapon stands in the ground after it came flying along a way. */
    static Pose rest(Kind kind, V ground, V way, double size) {
        Quat turn = kind == Kind.SHIELD ? orient(V.UP.add(way.unit().mul(-.14)), way) : swing(way, kind.tilt).mul(Quat.axis(V.UP, kind.roll));
        return new Pose(ground.sub(turn.rotate(kind.bite.mul(size))), turn, size);
    }
    /** The weapon rocks around the point it is stuck with. */
    static Pose rock(Kind kind, Pose rest, double angle) {
        V pivot = rest.point(kind.bite);
        Quat turn = Quat.axis(rest.turn.rotate(kind.roll == 0 ? FLAT : new V(1, 0, 0)), angle);
        return new Pose(pivot.add(turn.rotate(rest.at.sub(pivot))), turn.mul(rest.turn), rest.size);
    }

    // ---- motion

    /** Where a weapon is, some ticks after the motion began. */
    interface Motion {
        Pose at(double t);
        /** The same motion seen from a local frame. */
        default Motion in(Frame frame) { Quat turn = frame.rotation(); return t -> { Pose p = at(t); return new Pose(frame.point(p.at), turn.mul(p.turn), p.size); }; }
        /** Finds its way from another pose into this motion. */
        default Motion from(Pose start, double ticks) { return t -> t >= ticks ? at(t) : start.mix(at(t), smooth(span(t, 0, ticks))); }
        default Motion then(double tick, Motion next) { return t -> t < tick ? at(t) : next.at(t - tick); }
    }
    /** Stands still; right after landing it still trembles. */
    static Motion stand(Kind kind, Pose rest, double tremble) { return t -> t > 16 ? rest : rock(kind, rest, tremble * Math.cos(t * 1.5) * Math.exp(-t * .26)); }
    /** Shakes harder and harder before it is torn out. */
    static Motion rattle(Kind kind, Pose rest, double ticks) {
        return t -> { double pull = Math.clamp(t / ticks, 0, 1); Pose p = rock(kind, rest, ((int) (t / 2) % 2 == 0 ? 1 : -1) * (.03 + .13 * pull)); return new Pose(p.at.add(V.UP.mul(.4 * in(pull))), p.turn, p.size); };
    }
    static final int HOP = 12, CHOP = 8;
    /**
     * Leaps out of the ground, turns over once and comes down through a point, then stands again.
     * @param near its owner stands right behind it: it turns like a wheel seen from the front, so that no end swings through his eyes
     */
    static Motion hop(Kind kind, Pose from, V through, Pose to, V way, boolean near) {
        V top = through.add(V.UP.mul(2.1));
        V ahead = new V(way.x(), 0, way.z()).unit(), side = near ? ahead : V.UP.cross(ahead);
        return t -> {
            if (t >= HOP) return stand(kind, to, .12).at(t - HOP);
            double u = t / HOP, w = smooth(u);
            V at = VfxMath.bezier(from.at, from.at.lerp(top, .7).add(V.UP.mul(.9)), top, to.at, w);
            return new Pose(at, Quat.axis(side, Math.PI * 2 * w).mul(from.turn.slerp(to.turn, w)), from.size + (to.size - from.size) * w);
        };
    }
    /** Thrown in an arc, turning over as often as told, and stands where it comes down. */
    static Motion toss(Kind kind, Pose from, Pose to, double ticks, double height, V spin, int turns) {
        V top = from.at.lerp(to.at, .55).add(V.UP.mul(height));
        return t -> {
            if (t >= ticks) return stand(kind, to, .2).at(t - ticks);
            double u = t / ticks;
            return new Pose(from.at.lerp(top, u).lerp(top.lerp(to.at, u), u), Quat.axis(spin, Math.PI * 2 * turns * u).mul(from.turn.slerp(to.turn, smooth(u))), from.size + (to.size - from.size) * u);
        };
    }
    /** Follows an anchor; every kind has its own way of flying. */
    static Motion fly(Kind kind, Anchor path, int hand) {
        return t -> {
            V way = path.direction() == null ? V.FORWARD : path.direction();
            Quat turn = switch (kind) {
                case SPEAR -> along(way).mul(Quat.axis(V.UP, t * .5));
                case AXE, HAMMER -> swing(way, t * .58);
                case SHIELD -> orient(VfxMath.polar(1, t * .55 * hand, 0), new V(.15, 1, .1));
                case GREAT -> orient(way, V.UP);
                default -> orient(VfxMath.polar(1, t * .6 * hand, .12), V.UP);
            };
            return new Pose(path.at(), turn, 1 - .2 * span(t, 0, 10));
        };
    }
    static Frame stance(Anchor body) { return Frame.facing(body.at(), body.direction() == null ? V.FORWARD : body.direction(), 0); }
    /** Spread behind the back like the wheel of a peacock. */
    static Motion fan(Anchor body, int index, int count) {
        double a = (index - (count - 1) / 2.0) * Math.min(.52, 2.6 / Math.max(1, count));
        return t -> {
            // Snaps open past its place, swings back, and keeps breathing.
            double open = a * (.35 + .65 * pop(span(t, 1, 9))) + .025 * Math.sin(t * .22 + index), far = .95 + .12 * swell(span(t, 2, 10));
            V axis = new V(Math.sin(open), Math.cos(open), -.16).unit();
            return new Pose(stance(body).point(new V(0, .95, -.6).add(axis.mul(far))), stance(body).rotation().mul(orient(axis, FLAT)), .52);
        };
    }
    static final double ORBIT = 1.6;
    /** Leans into its way around the body, low enough to stay out of the owner's sight. */
    static Motion orbit(Anchor body, int index, int count, double phase) {
        return t -> {
            double a = phase + t * .12 + index * Math.PI * 2 / count;
            V out = VfxMath.polar(1, a, 0), ahead = VfxMath.polar(1, a + Math.PI / 2, 0);
            return new Pose(body.at().add(out.mul(ORBIT)).add(V.UP.mul(.72 + .07 * Math.sin(t * .2 + index * 2))), orient(V.UP.mul(.62).add(ahead.mul(.8)), out), .5);
        };
    }
    static final int FADE = 7;
    /** Sinks away. */
    static Motion fade(Pose last) { return t -> { double u = in(span(t, 0, FADE)); return new Pose(last.at.add(V.UP.mul(-.5 * u)), last.turn, last.size * (1 - u)); }; }

    /** One weapon on stage. The combat side tells it what to do; the stage only looks. */
    static final class Arm {
        final Kind kind; final Cast cast; final int place;
        /** Set while it stands in the ground. */
        Placed.Item<Arm> item;
        /** Busy until it can act again, until when it may stay in the air, and when a leaving one is out of sight. */
        long busy, until = Long.MAX_VALUE, gone = Long.MAX_VALUE;
        Detail detail = Detail.WHOLE;
        private Motion motion, shown; private long since; private int began, last;
        Arm(Kind kind, Cast cast, int place, Motion motion, long now) { this.kind = kind; this.cast = cast; this.place = place; this.motion = motion; since = now; }
        int count() { return kind.count(detail); }
        void play(Motion next, long now) { motion = next; since = now; }
        /** Where it is by the combat clock. */
        Pose pose(long now) { return motion.at(Math.max(0, now - since)); }
        private Pose frame(int age) {
            // A younger age than last time means a new stage: the motion goes on where it was.
            if (shown != motion) { shown = motion; began = age; } else if (age < began + last) began = age - last - 1;
            return motion.at(last = age - began);
        }
    }
    /** A picture that travels with its owner but keeps the axes of the world. Without a body it plays in the space of a demonstration. */
    abstract static class Stage implements Effect {
        private final Anchor body; private final V start; private final int ticks;
        /** Ends the picture before its time. */
        boolean over;
        /** Show it where the body is now. */
        Stage(Anchor body, int ticks) { this.body = body; this.ticks = ticks; start = body == null ? V.ZERO : body.at(); }
        @Override public int duration() { return ticks; }
        @Override public double extent() { return 32; }
        @Override public V offset() { return body == null ? V.ZERO : body.at().sub(start); }
        @Override public V direction() { return body == null ? null : V.FORWARD; }
        @Override public boolean done(int age) { return over; }
        V here(Canvas c, V at) { return body == null ? at : c.local(at); }
    }
    /** Shows every weapon of one player for as long as there are any. */
    static final class Arsenal extends Stage {
        static final int BUDGET = 64;
        private final Collection<Arm> arms;
        /** Frames drawn so far. When it stops growing the stage was taken away and has to be set up again. */
        int beat;
        Arsenal(Anchor body, Collection<Arm> arms) { super(body, VfxRuntime.MAX_DURATION); this.arms = arms; }
        Arsenal(Collection<Arm> arms, int ticks) { super(null, ticks); this.arms = arms; }
        @Override public int modelBudget() { return BUDGET; }
        @Override public void frame(int age, Canvas c) {
            beat++;
            for (Arm arm : arms) {
                Pose pose = arm.frame(age);
                V at = here(c, pose.at);
                draw(c, arm.place * 10, arm.kind.parts, new Pose(at, pose.turn, pose.size), arm.detail);
                if (arm.item != null && (age + arm.place * 7) % 24 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.WAX_OFF), at.add(pose.turn.rotate(new V(0, -.5, 0))).add(V.UP.mul(.3)));
            }
        }
    }
}
