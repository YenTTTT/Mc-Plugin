package com.customrpg.items.weapon.art;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.vfx.VfxShapes.*;

/** Solid figures that several weapon skills share. Like those of VfxShapes, each one fills a run of slots from the one it is given. */
final class ArtShapes {
    private ArtShapes() {}
    static final V LEFT = new V(1, 0, 0), DOWN = new V(0, -1, 0);
    static final Look BLACK = Look.block("black_concrete"), WHITE = Look.block("white_concrete"), DUST = Look.block("coarse_dirt");

    static V v(double x, double y, double z) { return new V(x, y, z); }
    static V up(double y) { return new V(0, y, 0); }
    static V leftOf(V face) { return V.UP.cross(face).unit(); }
    static void box(Canvas c, int slot, Look look, V at, V size, Quat turn) {
        if (Math.min(size.x(), Math.min(size.y(), size.z())) > .008) c.model(slot, look, at, size, turn);
    }
    static void cube(Canvas c, int slot, Look look, V at, double size, Quat turn) { box(c, slot, look, at, v(size, size, size), turn); }
    static void dust(Canvas c, Layer layer, int color, V at, double spread, int count, int salt) {
        for (int i = 0; i < count; i++) c.point(layer, Paint.dust(color, 1.2f), at.add(scatter(c.seed() + salt, i).mul(spread)));
    }
    static void sound(Canvas c, Layer layer, String id, V at, double volume, double pitch) { c.soundAt(layer, at, id, (float) volume, (float) Math.clamp(pitch, .5, 2)); }
    static void crumbs(Canvas c, String block, V at, double spread, int count) {
        for (int i = 0; i < count; i++) c.point(Layer.DECORATION, Paint.textured(ParticleKind.BLOCK, block), at.add(VfxMath.polar(spread * noise(c.seed(), i + 300), i * 2.4, .1)));
    }

    /** 10 slots. An empty suit of armour standing at a point; inside the helmet is nothing. Returns where its right hand is. */
    static V armour(Canvas c, int slot, Look metal, Look trim, V feet, V face, double size, V arm, double stride) {
        if (size < .05) return feet;
        V left = leftOf(face); Quat turn = orient(V.UP, face);
        V hip = feet.add(up(.85 * size)), neck = feet.add(up(1.5 * size)), right = neck.sub(left.mul(.42 * size)).sub(up(.08 * size));
        cube(c, slot, metal, neck.add(up(.25 * size)), .4 * size, turn);
        box(c, slot + 1, BLACK, neck.add(up(.24 * size)).add(face.mul(.18 * size)), v(.3, .1, .08).mul(size), turn);
        box(c, slot + 2, metal, hip.lerp(neck, .55), v(.6, .62, .34).mul(size), turn);
        for (int side = -1; side <= 1; side += 2) {
            int at = slot + (side < 0 ? 3 : 4);
            cube(c, at, trim, neck.add(left.mul(.42 * size * side)), .28 * size, turn.mul(Quat.axis(V.FORWARD, .3 * side)));
            column(c, at + 2, metal, hip.add(left.mul(.16 * size * side)), DOWN.add(face.mul(side * stride * .8)), .85 * size, .2 * size, 0);
        }
        box(c, slot + 7, trim, hip, v(.5, .22, .36).mul(size), turn);
        column(c, slot + 8, metal, neck.add(left.mul(.42 * size)).sub(up(.08 * size)), DOWN.add(face.mul(.5 - stride * .5)), .62 * size, .15 * size, 0);
        column(c, slot + 9, metal, right, arm, .66 * size, .16 * size, 0);
        return right.add(arm.unit().mul(.7 * size));
    }
    /** 4 slots. A solid eight-sided disc: millstones, seals, lakes. The axis is its flat side's normal. */
    static void disc(Canvas c, int slot, Look look, V center, V axis, double radius, double thick, double spin) {
        if (radius < .05) return;
        Quat turn = Quat.stand(axis).mul(Quat.axis(V.UP, spin));
        for (int i = 0; i < 4; i++) box(c, slot + i, look, center, v(radius * 2, thick * (1 - i * .03), radius * .82), turn.mul(Quat.axis(V.UP, i * Math.PI / 4)));
    }
    /** 6 slots. A bell that hangs from a point and swings to one side. */
    static void bell(Canvas c, int slot, Look metal, Look trim, V top, double size, double swing) {
        if (size < .05) return;
        Quat turn = Quat.axis(LEFT, swing); V down = turn.rotate(DOWN);
        for (int i = 0; i < 2; i++) {
            Quat q = turn.mul(Quat.axis(V.UP, i * Math.PI / 4));
            box(c, slot + i, trim, top.add(down.mul(size * .94)), v(.98, .13 - i * .01, .98).mul(size), q);
            box(c, slot + 2 + i, metal, top.add(down.mul(size * .56)), v(.72, .66 + i * .01, .72).mul(size), q);
        }
        box(c, slot + 4, metal, top.add(down.mul(size * .17)), v(.46, .2, .46).mul(size), turn);
        box(c, slot + 5, trim, top.add(down.mul(size * .03)), v(.16, .12, .16).mul(size), turn);
    }
    /** 5 slots. A pole with a cloth that waves; the cloth hangs to the left of its face. */
    static void banner(Canvas c, int slot, Look cloth, V base, V face, double height, double age) {
        if (height < .05) return;
        V left = leftOf(face), top = base.add(up(height * .74));
        column(c, slot, Look.block("stripped_spruce_log"), base, V.UP, height, .09, 0);
        V from = top;
        for (int i = 0; i < 4; i++) {
            double bend = .5 * Math.sin(age * .35 - i * .9) * (.4 + i * .25);
            V along = left.add(face.mul(bend)).unit(), to = from.add(along.mul(height * .17));
            box(c, slot + 1 + i, cloth, from.lerp(to, .5).sub(up(i * .02 * height)), v(height * .18, height * .42, .05), orient(V.UP, along.cross(V.UP)));
            from = to;
        }
    }
    /** 3 slots. A tall shield: a field, a rim that shows around it, and a boss in its middle. */
    static void shield(Canvas c, int slot, Look field, Look rim, V center, V face, double height) {
        if (height < .05) return;
        Quat turn = orient(V.UP, face);
        box(c, slot, rim, center, v(.62, 1, .08).mul(height), turn);
        box(c, slot + 1, field, center, v(.52, .9, .1).mul(height), turn);
        cube(c, slot + 2, rim, center.add(face.mul(.05 * height)), .2 * height, turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
    }
    /** 6 slots. An arm with a hand; curl closes the fingers from 0 to 1. */
    static void hand(Canvas c, int slot, Look look, V elbow, V toward, V palm, double size, double curl) {
        if (size < .05) return;
        V way = toward.unit(), side = way.cross(palm).unit(), wrist = elbow.add(way.mul(size));
        column(c, slot, look, elbow, way, size, size * .22, 0);
        box(c, slot + 1, look, wrist.add(way.mul(size * .18)), v(.42, .4, .16).mul(size), orient(way, palm));
        for (int i = 0; i < 4; i++) {
            boolean thumb = i == 3;
            V root = wrist.add(side.mul(size * (thumb ? .24 : (i - 1) * .14))).add(way.mul(size * (thumb ? .1 : .36)));
            V finger = way.mul(1 - .8 * curl).add(palm.mul(.15 + curl)).add(side.mul(thumb ? .7 * (1 - curl) : 0));
            column(c, slot + 2 + i, look, root, finger, size * (thumb ? .26 : .36), size * .1, 0);
        }
    }
    /** Three slots for each crack. They run outward along the ground. */
    static void cracks(Canvas c, int slot, Look look, V center, int count, double radius, double width) {
        if (radius < .1 || width < .01) return;
        for (int i = 0; i < count; i++) {
            V end = center.add(VfxMath.polar(radius * (.7 + .3 * noise(c.seed(), i)), i * Math.PI * 2 / count + .3, .03));
            path(c, slot + i * 3, look, VfxMath.jagged(center.add(up(.03)), end, 3, .3, c.seed() + i), width);
        }
    }
    /** 2 slots. The mark that says where something will land. */
    static void warn(Canvas c, int slot, int argb, double radius, double angle) {
        for (int i = 0; i < 2; i++) mark(c, slot + i, argb, up(.06 + i * .01), radius * 1.75, angle + i * Math.PI / 4);
    }
    /** 2 slots. An arrow or a bolt with a head, its tip at the point. */
    static void arrow(Canvas c, int slot, Look shaft, Look head, V tip, V way, double length) {
        if (length < .05) return;
        V back = way.unit().mul(-1);
        column(c, slot, shaft, tip, back, length, length * .07, 0);
        column(c, slot + 1, head, tip, back, length * .24, length * .15, Math.PI / 4);
    }
    /** 3 slots. A lantern with a glow under it on the ground. */
    static void lamp(Canvas c, int slot, String block, int glow, V at, double size, double floor) {
        if (size < .05) return;
        cube(c, slot, Look.block(block), at, size, Quat.IDENTITY);
        for (int i = 0; i < 2; i++) mark(c, slot + 1 + i, (i == 0 ? 0x50 : 0x38) << 24 | glow, v(at.x(), floor + .05 + i * .012, at.z()), size * (2.2 + i), i * Math.PI / 4);
    }
    /** One slot per bead, and one for the last. A line between two points that looks stretched and wet. */
    static void thread(Canvas c, int slot, Look look, V from, V to, int parts, double sag, double width) {
        V previous = from;
        for (int i = 1; i <= parts; i++) {
            double t = i / (double) parts; V at = from.lerp(to, t).sub(up(sag * Math.sin(Math.PI * t)));
            if (at.sub(previous).length() > .01) c.beam(slot + i - 1, look, previous, at, width * (1 - .5 * Math.sin(Math.PI * t)));
            previous = at;
        }
    }
    /** A ring that runs outward on the ground and thins as it goes. One slot per side. */
    static void shock(Canvas c, int slot, Look look, V center, double radius, int sides, double progress) {
        if (progress <= 0 || progress >= 1) return;
        ring(c, slot, look, center.add(up(.08)), V.UP, .3 + (radius - .3) * out(progress), sides, .22 * (1 - progress) + .03, progress);
    }
    static List<V> bolt(Canvas c, V from, V to, int parts, double wild, int age) { return VfxMath.jagged(from, to, parts, wild, c.seed() + age / 2); }
    /** Height of something that falls from this high and arrives at the tick. */
    static double fall(double age, double start, double end, double height) { return height * (1 - in(span(age, start, end))); }
}
