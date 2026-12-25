package com.customrpg.talents.series.sukuna;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * Cuts are dead straight and thinner than anything else in the game. They appear at once and at full length; what
 * moves afterwards is only what they have separated.
 */
final class SukunaVfx {
    private SukunaVfx() {}
    static final V BACK = new V(0, 0, -1);
    static final V LEFT = new V(1, 0, 0);
    static final Look WHITE = Look.block("snow_block"), RED = Look.block("fire_coral_block"), SLIT = Look.block("black_concrete"),
            BRICK = Look.block("nether_bricks"), CRIMSON = Look.block("red_nether_bricks"), BONE = Look.block("bone_block[axis=y]"),
            WART = Look.block("nether_wart_block"), WOOD = Look.block("dark_oak_planks"), STEEL = Look.block("polished_blackstone");

    // ---- the line

    /** 2 slots. The sign of this branch: a white core that reaches beyond its red rim. Its flat side shows toward the face. */
    static void stroke(Canvas c, int slot, V at, V way, V face, double length, double width) {
        if (length < .04 || width < .004) return;
        Quat turn = Quat.look(way, face);
        c.model(slot, WHITE, at, new V(width, width * .8, length), turn);
        c.model(slot + 1, RED, at, new V(width * 2.9, width * .4, length * .86), turn);
    }
    /** 2 slots. A cut that is there at once and then leaves along its own direction. */
    static void flash(Canvas c, int slot, V at, V way, V face, double length, double width, double t, double life) {
        if (t < 0 || t >= life) return;
        double gone = in(span(t, life * .2, life));
        stroke(c, slot, at.add(way.mul(length * gone / 2)), way, face, length * (1 - gone), width * (1 - .5 * t / life));
    }
    /** 1 slot. A flat plate across a cut: the line runs along the way, the plate reaches deep along the face. */
    static void plate(Canvas c, int slot, Look look, V at, V way, V face, double length, double deep, double thick) {
        if (length < .03 || thick < .003) return;
        c.model(slot, look, at, new V(thick, deep, length), Quat.look(way, face));
    }
    /** 1 slot, two entities. A translucent plane between two lines. */
    static void veil(Canvas c, int slot, Look look, V middle, V across, V along, double wide, double length) {
        if (wide < .02 || length < .02) return;
        c.model(slot, look, middle, new V(wide, length, 1), Quat.look(across.cross(along), along));
    }

    /** One line on a body that stands at the origin. The sleeping line and the wound it becomes share it. */
    record Cut(V at, V way, V part, double length) {
        private static final double[] HEIGHT = {.6, .44, .75, .29, .52, .88, .18}, TILT = {.34, -.46, .2, .5, -.14, -.3, -.62}, TURN = {.3, -.45, .6, -.25, .5, -.6, .15}, LENGTH = {1.25, 1, .8, 1.1, .7, .75, 1.4};
        /** Toward is level and points from the body to whoever cut it. Every body has its own set, mirrored on half of them. */
        static Cut on(long seed, int i, double width, double height, V toward) {
            V side = V.UP.cross(toward).unit();
            int k = i % HEIGHT.length;
            double tilt = (TILT[k] + .12 * jitter(seed, i)) * (noise(seed, 99) < .5 ? 1 : -1), y = height * (HEIGHT[k] + .03 * jitter(seed, i + 9));
            return new Cut(side.mul(width * .12 * jitter(seed, i + 30)).add(new V(0, y, 0)),
                    side.mul(Math.cos(tilt)).add(V.UP.mul(Math.sin(tilt))), side.mul(-Math.sin(tilt)).add(V.UP.mul(Math.cos(tilt))), LENGTH[k]);
        }
        /** An open wound also runs in depth, so that it is no flat picture from the side. */
        V open(int i) { return VfxMath.rotate(way, V.UP, TURN[i % TURN.length]); }
    }
    /** A body with open lines: where it stands, which way the cutter is, its size, how many lines. */
    record Site(V feet, V toward, double width, double height, int lines, long seed) {}

    /** Hair-thin lines on everybody who has been cut and does not know it yet. The newest is still bright; all of them pale just before they open. */
    static final class Sleeping implements MarkField.Painter {
        private static final int CLOSE = 6;
        private long field; private int frame = -1, bodies; private boolean rung;
        @Override public void draw(Canvas c, MarkField.Spot spot, int age) {
            if (field != c.seed() || frame != age) { field = c.seed(); frame = age; bodies = 0; rung = false; }
            V to = c.local(c.origin()), flat = new V(to.x(), 0, to.z());
            // Nothing more fits on this one.
            if (spot.count >= SukunaSeries.FULL && spot.since == 0 && !rung) { rung = true; c.sound(Layer.BODY, "item.trident.return", .4f, 2f); }
            // Among many bodies only the first ones show every line.
            lines(c, spot.width, spot.height, flat.length() < .3 ? BACK : flat.unit(), bodies++ < CLOSE ? spot.count : 1, spot.count >= SukunaSeries.FULL, spot.seed, spot.since, spot.left, flat.length(), age);
        }
        static void lines(Canvas c, double width, double height, V toward, int count, boolean full, long seed, int since, double left, double distance, int age) {
            double wake = 1 - span(left, 0, .26), hair = .009 + .001 * Math.min(distance, 18);
            for (int i = 0; i < count; i++) {
                Cut cut = Cut.on(seed, i, width, height, toward);
                double fresh = i >= count - 2 ? 1 - span(since, 1, 6) : 0, bright = Math.max(fresh, wake);
                // On a full body a glint runs from line to line.
                boolean glint = full && age / 2 % 16 == i;
                c.model(i, bright > .25 || glint ? WHITE : RED, cut.at.add(toward.mul(width * .5 + .07)), new V(hair * (1 + bright), .008, width * (.8 + .3 * cut.length) + .6 * fresh + .3 * wake), Quat.look(cut.way, toward));
            }
        }
    }

    /**
     * All lines of one caster open in the same instant, on every body at once: the two lips of each wound part, the
     * light between them slides away. A full body is cut through a last time from side to side.
     */
    static final class Opening implements Effect {
        static final int ROOM = 60;
        /** Nearer than this a body hides the shape of light behind itself, and its wounds open thinner and close sooner. */
        private static final double CLOSE = 3;
        private final List<Site> sites; private final boolean burning; private final int room;
        Opening(List<Site> sites, boolean burning, int room) { this.sites = sites.size() > 15 ? sites.subList(0, 15) : sites; this.burning = burning; this.room = room; }
        @Override public int duration() { return 24; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return room; }
        @Override public void frame(int age, Canvas c) {
            for (int b = 0; b < sites.size(); b++) wound(age, c.child(b, sites.get(b).feet, null), sites.get(b), room / sites.size());
            if (age > 0) return;
            int most = sites.stream().mapToInt(Site::lines).max().orElse(1), total = sites.stream().mapToInt(Site::lines).sum();
            c.soundAt(Layer.IMPACT, sites.getFirst().feet, "item.trident.hit", .8f, (float) (1.9 - .06 * most));
            c.soundAt(Layer.IMPACT, sites.getFirst().feet, "entity.player.attack.sweep", (float) Math.min(1, .5 + .05 * total), 1.55f);
            c.soundAt(Layer.BODY, sites.getFirst().feet, "block.glass.break", (float) Math.min(.7, .15 + .05 * total), 2f);
            if (most >= SukunaSeries.FULL) { c.soundAt(Layer.IMPACT, sites.getFirst().feet, "item.mace.smash_ground", .8f, 1.5f); c.soundAt(Layer.BODY, sites.getFirst().feet, "block.amethyst_block.resonate", .9f, .6f); }
        }
        /** Draws the parts of one wound by importance, as many as fit into its share of the models. */
        private void wound(int t, Canvas c, Site s, int room) {
            int n = s.lines;
            boolean full = n >= SukunaSeries.FULL, close = Math.hypot(s.feet.x(), s.feet.z()) - s.width * .5 < CLOSE;
            V side = V.UP.cross(s.toward).unit(), front = s.toward.mul(s.width * .5 + .09);
            Cut[] cuts = new Cut[n];
            for (int i = 0; i < n; i++) cuts[i] = Cut.on(s.seed, i, s.width, s.height, s.toward);
            for (int i = 0; i < n && t < 11; i++) {
                Cut cut = cuts[i];
                double whole = (s.width * 2.2 + .9) * cut.length * (t == 0 ? .9 : 1.05), gone = in(span(t, close ? 1 : 2 + i * .25, close ? 6 + i * .2 : 9 + i * .2)), left = whole * (1 - gone);
                double part = .03 + .13 * out(span(t, 1, 7)), thick = (t < 2 ? .06 : .036 - .016 * span(t, 2, 8)) * (close ? .6 : 1);
                V at = cut.at.add(front), way = cut.open(i), away = way.mul(whole * gone * .5 * (i % 2 == 0 ? 1 : -1));
                // The two lips part and leave in opposite directions.
                if (i < room) plate(c, i, WHITE, at.add(cut.part.mul(t < 2 ? 0 : part)).add(away), way, s.toward, left, thick, thick);
                if (n + i < room) plate(c, n + i, RED, at.sub(cut.part.mul(t < 2 ? 0 : part)).sub(away), way, s.toward, left * .9, thick * .5, thick * (t < 2 ? 2.8 : 1.5));
            }
            // Right in front of the one who cut, the white shape stands at the back of the body, or it would be all he sees.
            slices(t, c, s, cuts, 2 * n + 4, room, close ? front.mul(-1) : front);
            for (int i = 0; i < n; i++) {
                Cut cut = cuts[i];
                int chip = 2 * n + 10 + i;
                if (chip < room && t > 0 && t < 10) {
                    double way = (i % 2 == 0 ? -1 : 1) * (.4 + 1.4 * out(span(t, 0, 10)));
                    V at = cut.at.add(front).add(cut.way.mul(way * (s.width + .2))).add(new V(0, .05 * t - .014 * t * t, 0));
                    c.model(chip, i % 3 == 0 ? RED : WHITE, at, new V(.045, .018, .2 * (1 - span(t, 3, 10)) + .02), Quat.look(cut.way.add(scatter(s.seed, i).mul(.14 * t)), s.toward));
                }
                if (burning && i < Math.min(5, (room - 3 * n - 10) / 3)) jet(c, 40 + i * 3, cut, s.toward, t);
            }
            if (!full) return;
            // The last one leaves toward both sides, and the body shows again between its ends.
            double far = (1.9 + s.width * 1.6) * (.85 + .35 * out(span(t, 0, 6))), near = far * in(span(t, 1, 9)), thin = (.075 - .055 * span(t, 0, 8)) * (close ? .6 : 1);
            V waist = new V(0, s.height * .55, 0).add(front);
            for (int k = 0; k < 2 && 2 * n + 3 < room && t < 9; k++) {
                V half = side.mul(k == 0 ? 1 : -1);
                stroke(c, 2 * n + k * 2, waist.add(half.mul((near + far) / 2)), half, s.toward, far - near, thin);
            }
            if (3 * n + 12 > room) return;
            double groove = far * 1.5 * (1 - in(span(t, 14, 24)));
            plate(c, 3 * n + 10, SLIT, new V(0, .012, 0), side, V.UP, groove, .012, .07 * (1 - .6 * span(t, 8, 24)) + .01);
            plate(c, 3 * n + 11, RED, new V(0, .008, 0), side, V.UP, groove * .95, .012, .15 * (1 - .8 * span(t, 4, 20)));
        }
        /** Up to 5 slots. For one instant the body is a shape of white light; then it lies in slices, and each slides off along the cut it rests on. */
        private static void slices(int t, Canvas c, Site s, Cut[] cuts, int slot, int room, V front) {
            if (t >= 9) return;
            Cut[] sorted = cuts.clone();
            Arrays.sort(sorted, Comparator.comparingDouble(cut -> cut.at.y()));
            int parts = Math.min(Math.min(sorted.length, 4), room - slot - 1);
            if (parts < 0) return;
            double fade = 1 - span(t, 1, 9), low = 0;
            for (int k = 0; k <= parts; k++) {
                Cut floor = k == 0 ? null : sorted[(int) ((k - .5) * sorted.length / parts)];
                double high = k == parts ? s.height : sorted[(int) ((k + .5) * sorted.length / parts)].at.y(), band = high - low, dir = k % 2 == 0 ? -1 : 1;
                V along = floor == null || t < 2 ? V.UP.cross(s.toward).unit() : floor.way, up = floor == null || t < 2 ? V.UP : floor.part;
                double off = floor == null ? 0 : (.16 + .1 * k) * out(span(t, 1, 8)), lean = dir * .3 * in(span(t, 2, 9)) * (k == parts ? 1.6 : 1);
                V at = new V(0, low + band / 2, 0).add(front).add(along.mul(dir * off * (1 + s.width))).sub(new V(0, .25 * in(span(t, 3, 9)) * k / Math.max(1, parts), 0));
                if (band > .03) veil(c, slot + k, Look.panel((int) ((0x50 + 0x14 * Math.min(cuts.length, 7)) * fade) << 24 | 0xFFFFFF), at, VfxMath.rotate(along, s.toward, lean), VfxMath.rotate(up, s.toward, lean), s.width * 1.3, band * (t < 2 ? 1 : .82));
                low = high;
            }
        }
        /** Dark fire that shoots out of a wound. */
        private static void jet(Canvas c, int slot, Cut cut, V toward, int t) {
            double length = 1.7 * out(span(t, -1, 3)) * (1 - in(span(t, 3, 11)));
            V way = cut.way.mul(slot % 2 == 0 ? 1 : -1).add(toward.mul(.5)).add(new V(0, .45 + .05 * t, 0)).unit();
            flare(c, slot, cut.at.add(toward.mul(.3)).add(way.mul(.06 * t)), way, toward, length, .15, (t + 1) / 12.0);
        }
    }

    /** Dark fire cools from white over red to black. */
    private static final Look[] HEAT = {WHITE, RED, RED, WART, WART, SLIT, SLIT};
    /** 3 slots. A flame as straight as a blade: two strips lean against each other, the darker one runs out into a thin tip. Heat runs from 0, white, to 1, burnt out. */
    private static void flare(Canvas c, int slot, V root, V way, V face, double length, double width, double heat) {
        if (length < .06 || width < .008) return;
        V wide = way.cross(face).unit().mul(width * .5), tip = root.add(way.mul(length * .8));
        int cool = (int) (Math.clamp(heat, 0, .999) * (HEAT.length - 2));
        ribbon(c, slot, HEAT[cool], root.add(wide), tip, face, width * .85);
        ribbon(c, slot + 1, HEAT[cool + 1], root.sub(wide).add(way.mul(length * .12)), root.add(way.mul(length * .93)), face, width * .6);
        ribbon(c, slot + 2, HEAT[cool + 2], root.add(way.mul(length * .4)), root.add(way.mul(length * 1.12)), face, width * .26);
    }
    /** 1 slot. A strip between two points whose flat side looks toward the side. */
    private static void ribbon(Canvas c, int slot, Look look, V from, V to, V side, double width) {
        V way = to.sub(from);
        c.model(slot, look, from.lerp(to, .5), new V(width, .035, way.length()), Quat.look(way, side));
    }

    // ---- skills

    /** Cuts thrown at a distance. Nobody sees a blade, only the plane it leaves in the air. */
    static final class Dismantle implements Effect {
        static final int GAP = 3;
        private static final double START = 2;
        private static final double[] TILT = {-.5, .9, -1.3};
        static int flight(double distance) { return (int) Math.clamp(Math.ceil(distance / 6), 1, 4); }
        private final double distance; private final int times, flight;
        Dismantle(double distance, int times) { this.distance = distance; this.times = times; flight = flight(distance); }
        @Override public int duration() { return flight + (times - 1) * GAP + 11; }
        @Override public double extent() { return Math.min(32, distance + 6); }
        @Override public void frame(int age, Canvas c) {
            double near = Math.min(START, distance * .5);
            for (int i = 0; i < times; i++) {
                int t = age - i * GAP, slot = i * 10;
                if (t < 0) continue;
                // It flies along the line of sight, so its maker sees a line and everybody else a plane.
                V way = VfxMath.rotate(LEFT, V.FORWARD, TILT[i]);
                double flown = span(t, 0, flight), past = span(t, flight, flight + 6), head = near + (distance - near) * flown + 3 * out(past), tail = near + (head - near) * smooth(span(t, flight * .5, flight + 6));
                double wide = (.9 + 1.5 * flown) * (1 - in(past));
                V front = new V(0, 0, head), end = new V(0, 0, tail);
                stroke(c, slot, front, way, BACK, wide, (.005 + .0045 * head) * (1 - .6 * past));
                for (int k = 0; k < 2; k++) {
                    // The plane is dense behind its edge and thins out toward its tail.
                    double from = tail + (head - tail) * (k == 0 ? .45 : 0), to = tail + (head - tail) * (k == 0 ? 1 : .45);
                    veil(c, slot + 2 + k, Look.panel((int) ((k == 0 ? 0x50 : 0x22) * (1 - past)) << 24 | 0xFF3347), new V(0, 0, (from + to) / 2), way, V.FORWARD, wide * .9, to - from);
                    if (head - tail > .1 && wide > .1) c.beam(slot + 4 + k, WHITE, end.add(way.mul(wide * (k == 0 ? .45 : -.45))), front.add(way.mul(wide * (k == 0 ? .45 : -.45))), .012);
                }
                flash(c, slot + 6, new V(0, 0, distance - .4), way.mul(i % 2 == 0 ? 1 : -1), BACK, 3.6, .03 + .003 * distance, t - flight, 8);
                if (t == 0) c.sound(Layer.IMPACT, "entity.player.attack.sweep", .55f, 1.7f + .12f * i);
                if (t == flight) { c.soundAt(Layer.IMPACT, new V(0, 0, distance), "item.trident.hit", .4f, 1.8f + .08f * i); c.soundAt(Layer.BODY, new V(0, 0, distance), "item.shears.snip", .6f, 1.5f); }
            }
        }
    }

    /** One level cut as wide as a house. It opens to its full width at once, crosses the whole field and leaves toward both sides. */
    static final class Row implements Effect {
        static final double SPEED = 4, START = 1.5;
        private static final int RUNGS = 4;
        private final double length, half;
        /** It starts at the eye and looks along the way of the cut. */
        Row(double length, double half) { this.length = length; this.half = half; }
        @Override public int duration() { return (int) Math.ceil(length / SPEED) + 12; }
        @Override public double extent() { return Math.min(32, length + half + 4); }
        @Override public void frame(int age, Canvas c) {
            double flown = START + (age + 1) * SPEED, head = Math.min(length, flown), past = span(flown, length, length + 8 * SPEED), tail = START + (head - START) * in(span(flown, START + 2 * SPEED, length + 5 * SPEED));
            double wide = 2 * half * (.45 + .55 * out(span(age, -1, 2))), thin = (.02 + .0045 * head) * (1 - .6 * past);
            // Below the eye that looks along it, or its maker would see nothing but an edge.
            double low = -.45;
            for (int k = 0; k < 2 && past < 1; k++) {
                V side = LEFT.mul(k == 0 ? 1 : -1);
                double from = half * in(past), to = wide / 2 + half * .35 * in(past);
                stroke(c, k * 2, side.mul((from + to) / 2).add(new V(0, low * (1 - head / length), head)), side, V.UP, to - from, thin);
                // Its ends bend back like the tips of a drawn bow.
                V tip = side.mul(to).add(new V(0, low * (1 - head / length), head));
                c.beam(4 + k, WHITE, tip, tip.add(side.mul(.35)).add(new V(0, 0, -1.7 * (1 - past))), thin * .7);
            }
            if (head - tail > .2) veil(c, 6, Look.panel((int) (0x38 * (1 - past)) << 24 | 0xFF3347), new V(0, low * .5, (head + tail) / 2), LEFT, V.FORWARD, wide * .96, head - tail);
            for (int i = 0; i < RUNGS; i++) {
                double z = START + (length - START) * (i + .5) / RUNGS;
                flash(c, 8 + i * 2, new V(0, low * (1 - z / length), z), LEFT.mul(i % 2 == 0 ? 1 : -1), V.UP, 2 * half, .012 + .003 * z, age + 1 - (z - START) / SPEED, 8);
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1f, .55f); c.sound(Layer.IMPACT, "item.trident.throw", .8f, .7f); }
            if (age == (int) (length / SPEED)) c.soundAt(Layer.BODY, new V(0, 0, length), "item.shears.snip", 1f, .6f);
        }
    }

    /** A body is measured on a chopping board, then one stroke goes through body, board and floor at once. */
    static final class Cleave implements Effect {
        static final int CUT = 5;
        private final Anchor board; private final int lines; private final double width, height;
        /** The board stays under the body until the anchor ends, which is when the stroke falls. */
        Cleave(Anchor board, int lines, double width, double height) { this.board = board; this.lines = lines; this.width = width; this.height = height; }
        @Override public int duration() { return 34; }
        @Override public V offset() { return board.offset(); }
        @Override public void frame(int age, Canvas c) {
            double pitch = width * 1.6 / (lines + 1), front = -(width * .5 + .12), t = age - CUT;
            if (age <= CUT) {
                double near = out(age / (double) CUT), x = width * .7 + .14 + .8 * (1 - near), high = height + .1 + .6 * (1 - near), arm = .26;
                for (int i = 0; i < 4; i++) {
                    double sx = i % 2 == 0 ? 1 : -1, sy = i < 2 ? 1 : -1;
                    V corner = new V(sx * x, i < 2 ? .2 : high, front);
                    c.beam(i * 2, WHITE, corner, corner.add(new V(-sx * arm, 0, 0)), .02);
                    c.beam(i * 2 + 1, WHITE, corner, corner.add(new V(0, sy * arm, 0)), .02);
                }
                for (int i = 0; i < lines; i++) {
                    V top = new V(at(i, pitch), high, front);
                    double down = (high - .2) * out(span(age, i * .5, CUT - 1));
                    if (down > .02) c.beam(8 + i, RED, top, top.sub(new V(0, down, 0)), .01);
                }
            }
            // The board is whole until the stroke; then its strips jump, tilt and sink.
            double up = pop(span(age, 0, 4)), sink = in(span(t, 16, 28)), jolt = t < 0 ? 0 : out(span(t, 0, 3));
            for (int i = 0; i <= lines; i++) {
                // The outer strips are wider, so that the board reaches beyond the body.
                double side = (i - lines / 2.0) / (lines / 2.0), odd = i % 2 == 0 ? 1 : -1, rim = i == 0 || i == lines ? .34 : 0;
                V strip = new V((i - lines / 2.0) * pitch + side * (rim / 2 + .16 * jolt), .075 * up - .12 * (1 - up) + odd * .05 * jolt - .3 * sink, .14 * jolt * odd + .05);
                c.model(16 + i, WOOD, strip, new V((pitch + rim) * (1 - .06 * jolt), .14, width + 1), Quat.axis(V.FORWARD, -side * .24 * jolt).mul(Quat.axis(LEFT, odd * .05 * jolt)));
            }
            if (t >= 0) for (int i = 0; i < lines; i++) {
                double x = at(i, pitch), top = (height * 1.2 + .35 + .35 * noise(c.seed(), i)) * (1 - in(span(t, i % 2, 4 + i % 2)));
                stroke(c, 24 + i * 2, new V(x, top / 2, front), V.UP, BACK, top, .017);
                double start = width * .5 + .5, groove = (1.1 + 1.1 * noise(c.seed(), i + 9)) * out(span(t, 0, 3)), closed = groove * in(span(t, 14, 26));
                if (groove - closed > .03) c.beam(40 + i, SLIT, new V(x * 1.4, .012, start + closed), new V(x * 1.8, .012, start + groove), .05);
            }
            // The shape of light falls apart behind the body: whoever cuts stands right in front of it and wants to see him.
            if (t >= 0 && t < 8) for (int i = 0; i <= lines; i++) {
                double odd = i % 2 == 0 ? 1 : -1, shift = .36 * out(span(t, 0, 7)), fade = 1 - span(t, 0, 8);
                veil(c, 50 + i, Look.panel((int) (0xC8 * fade) << 24 | 0xFFFFFF), new V((i - lines / 2.0) * pitch * (1 + .5 * shift), height * .52 + odd * shift, -front), LEFT, V.UP, pitch * .9 * (1 - .35 * span(t, 2, 8)), height);
            }
            if (age == 0) { c.sound(Layer.WARNING, "block.wood.place", .9f, .6f); c.sound(Layer.WARNING, "ui.stonecutter.select_recipe", .8f, .8f); }
            if (t == 0) {
                c.sound(Layer.IMPACT, "item.axe.strip", 1f, .7f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .9f, .75f);
                c.sound(Layer.BODY, "item.trident.hit_ground", .8f, 1.2f);
            }
            if (t == 3) c.sound(Layer.BODY, "item.shears.snip", .6f, .7f);
        }
        private double at(int i, double pitch) { return (i - (lines - 1) / 2.0) * pitch; }
    }

    /** One cut as wide as a door races level over the ground, and the ground opens along its way like a seam. */
    static final class Pierce implements Effect {
        static final int DRAW = 6;
        static final double HEIGHT = 1.1, SPEED = 2.5, HALF = 1.1, START = 1.6, SLAB = 1.4;
        private static final int SLABS = 12;
        private final double length; private final List<V> floor; private final int seam;
        /** The floor holds the middle of every slab, in the space of the effect. */
        Pierce(double length, List<V> floor, int seam) { this.length = length; this.floor = floor.size() > SLABS ? floor.subList(0, SLABS) : floor; this.seam = seam; }
        @Override public int duration() { return DRAW + (int) Math.ceil(length / SPEED) + seam + 14; }
        @Override public double extent() { return Math.min(32, length + 6); }
        @Override public int modelBudget() { return 56; }
        @Override public void frame(int age, Canvas c) {
            int t = age - DRAW;
            double wide = 2 * HALF + .4;
            if (t < 0) {
                // Drawn like a blade from its sheath, then pulled back a little.
                double pull = smooth(age / (double) DRAW);
                stroke(c, 0, new V(0, HEIGHT, 1.9 - .5 * pull), LEFT, V.UP, .2 + (wide - .2) * out(pull), .012 + .012 * pull);
                if (age == 0) c.sound(Layer.WARNING, "item.trident.return", .5f, 1.6f);
                return;
            }
            double flown = (t + 1) * SPEED, head = Math.min(length, flown), past = span(flown, length, length + 12), tail = head * in(span(flown, 3, length + 12));
            if (past < 1) {
                stroke(c, 0, new V(0, HEIGHT, head), LEFT, V.UP, wide * (1 - in(past)), (.02 + .003 * head) * (1 - .5 * past));
                veil(c, 2, Look.panel((int) (0x2A * (1 - past)) << 24 | 0xFF3347), new V(0, HEIGHT, (head + tail) / 2), LEFT, V.FORWARD, wide * .94, head - tail);
            }
            // What it passed hangs in the air as a ladder of fading lines.
            for (int i = 0; i < 5; i++) {
                double z = length * (i + .6) / 5;
                flash(c, 4 + i * 2, new V(0, HEIGHT, z), LEFT.mul(i % 2 == 0 ? 1 : -1), V.UP, wide + .5, .014 + .0024 * z, t + 1 - z / SPEED, 9);
            }
            int close = (int) Math.ceil(length / SPEED) + seam;
            for (int i = 0; i < floor.size(); i++) {
                V base = floor.get(i);
                double passed = t + 1 - base.z() / SPEED;
                if (passed < 0) continue;
                double lift = pop(span(passed, 0, 5)), sink = in(span(t, close + i * .3, close + 9 + i * .3)), open = lift * (1 - sink), gape = (.1 + .07 * noise(c.seed(), i + 40)) * open;
                for (int k = 0; k < 2; k++) {
                    int n = i * 2 + k;
                    double s = k == 0 ? 1 : -1, size = .2 + .34 * noise(c.seed(), n), tilt = (.35 + .6 * noise(c.seed(), n + 60)) * open, run = SLAB * (.55 + .4 * noise(c.seed(), n + 90));
                    c.model(16 + n, n % 5 < 2 ? CRIMSON : BRICK, base.add(new V(s * (gape + size * .5 * Math.cos(tilt)), size * .5 * Math.sin(tilt) - .04 - .25 * sink, (SLAB - run) * .5 * jitter(c.seed(), n + 30))),
                            new V(size, .13, run), Quat.axis(V.UP, .22 * jitter(c.seed(), n + 120) * open).mul(Quat.axis(V.FORWARD, s * tilt)));
                }
                // The seam glows while it tears and is black afterwards.
                c.model(42 + i, passed < 2 ? WHITE : passed < 9 ? RED : SLIT, base.add(new V(0, .014, 0)), new V((passed < 9 ? .07 : .02) + gape * 1.5, .016, SLAB * (1 - sink)), Quat.IDENTITY);
            }
            if (t == 0) { c.sound(Layer.IMPACT, "item.trident.throw", .9f, .8f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1f, .6f); }
            if (t == 2) c.soundAt(Layer.IMPACT, new V(0, 0, 5), "block.nether_bricks.break", 1f, .7f);
            if (t == 4) c.soundAt(Layer.BODY, new V(0, 0, length * .7), "block.nether_bricks.break", .9f, .55f);
            if (t == close) c.soundAt(Layer.DECORATION, new V(0, 0, length * .5), "block.nether_bricks.place", .6f, .6f);
        }
    }

    /** The runner draws one hair behind him and nothing else. It hangs in the air while he stands still. */
    static final class Streak extends TrackedEffect {
        Streak(Anchor runner) { super(runner, 30, Reveal.PAUSE + 1); }
        @Override public double extent() { return 24; }
        @Override protected void draw(int age, double closing, Canvas c) {
            V gone = anchor.offset();
            double length = Math.hypot(gone.x(), gone.z());
            if (length > .3) c.beam(0, closing > .8 ? WHITE : RED, new V(0, 1 - gone.y(), -length), new V(0, 1, closing > 0 ? .4 : -.4), .012);
            if (age == 0) c.sound(Layer.IMPACT, "item.trident.riptide_1", .35f, 1.7f);
        }
    }
    /** Only now the cuts show: the hair parts from end to end, and crossing cuts run along it up to the runner's back. */
    static final class Reveal implements Effect {
        static final int PAUSE = 6;
        private static final double[] TILT = {.75, -.5, 1.25, 2.6, .3, -1.1, 2.2, -.2, 1.6, -.8};
        private final double length; private final List<V> met;
        Reveal(double length, List<V> met) { this.length = length; this.met = met.size() > 6 ? met.subList(0, 6) : met; }
        @Override public int duration() { return 20; }
        @Override public double extent() { return 24; }
        @Override public int modelBudget() { return 56; }
        @Override public void frame(int age, Canvas c) {
            V middle = new V(0, 1, length / 2);
            double gap = .95 * out(span(age, 0, 9)), thin = .05 - .035 * span(age, 0, 14), gone = in(span(age, 3, 14)), whole = length + 3;
            // The hair parts like a curtain and runs out past the runner on both sides.
            if (age < 14) for (int s = -1; s <= 1; s += 2)
                c.model(1 + s, s > 0 ? WHITE : RED, new V(s * gap, 1 + s * .06, length / 2 + 1 + whole * gone / 2), new V(thin, s > 0 ? thin : thin * 1.5, whole * (1 - gone)), Quat.IDENTITY);
            double groove = length * (1 - in(span(age, 9, 20)));
            c.model(1, SLIT, new V(0, .012, length - groove / 2), new V(.06, .014, groove), Quat.IDENTITY);
            int steps = Math.clamp((int) Math.round(length), 2, 10);
            for (int i = 0; i < steps; i++) {
                double tilt = TILT[i % TILT.length] + .2 * jitter(c.seed(), i);
                flash(c, 4 + i * 2, new V(.25 * jitter(c.seed(), i + 5), 1 + .2 * jitter(c.seed(), i + 9), length * (i + .4) / steps), VfxMath.rotate(LEFT, V.FORWARD, tilt), BACK, 2.6 + 1.6 * noise(c.seed(), i + 20), .05, age - i * .5, 9);
            }
            for (int i = 0; i < met.size(); i++) for (int k = 0; k < 2; k++)
                flash(c, 26 + i * 4 + k * 2, met.get(i), VfxMath.rotate(LEFT, V.FORWARD, k == 0 ? .85 : 2.4), BACK, 3.4, .075, age, 11);
            if (age == 0) { c.soundAt(Layer.IMPACT, middle, "entity.player.attack.sweep", 1f, 1.1f); c.soundAt(Layer.IMPACT, middle, "item.trident.hit", .7f, 1.5f); }
            if (age == 2) c.soundAt(Layer.BODY, middle, "item.shears.snip", .9f, 1.2f);
            if (age == 4) c.soundAt(Layer.BODY, new V(0, 1, length), "block.amethyst_block.resonate", .6f, 1.6f);
        }
    }

    /** A long blade held across the body. Four corners hang at the edge of the holder's sight and close in while the time runs out. */
    static final class Stance extends TrackedEffect {
        private static final int LEAVE = 6;
        private final int window;
        /** The anchor stands at the feet; its value is how far the holder looks down, its phase 1 once the blade has met a blow. */
        Stance(Anchor body, int window) { super(body, window + Parried.STILL + LEAVE + 2, LEAVE); this.window = window; }
        @Override protected void draw(int age, double closing, Canvas c) {
            boolean met = anchor.phase > 0;
            double up = pop(span(age, 0, 4)), gone = in(closing);
            // From the right hip over the left shoulder, so close to the chest that the holder looks over it. The blow turns it level.
            V hip = met ? new V(-1, 1.04, .6) : new V(-.62, .15 + .3 * up, .44), way = (met ? new V(1, .04, 0) : new V(.75, .15 + .72 * up, -.18)).unit(), face = new V(0, .25, 1);
            blade(c, 0, hip.add(way.mul(1.2 * gone)), way, face, 2 * out(span(age, -1, 3)) * (1 - gone));
            if (met || closing > 0) return;
            double wait = span(age, 0, window), wide = 1.42 - .2 * wait, high = .86 - .14 * wait, arm = .3 * out(span(age, 1, 5));
            for (int i = 0; i < 4; i++) {
                double x = i % 2 == 0 ? 1 : -1, y = i < 2 ? 1 : -1;
                c.beam(8 + i * 2, WHITE, eye(x * wide, y * high), eye(x * (wide - arm), y * high), .011);
                c.beam(9 + i * 2, WHITE, eye(x * wide, y * high), eye(x * wide, y * (high - arm)), .011);
            }
            if (age == 0) { c.sound(Layer.WARNING, "item.trident.return", .7f, 1.2f); c.sound(Layer.WARNING, "item.axe.strip", .5f, .6f); }
        }
        /** A point of the frame, on the pane the eyes look through. */
        private V eye(double x, double y) { return VfxMath.rotate(new V(x, y, 1.65), LEFT, anchor.value).add(new V(0, 1.62, 0)); }
        /** 5 slots. */
        private static void blade(Canvas c, int slot, V grip, V way, V face, double length) {
            if (length < .1) return;
            V edge = way.cross(face).unit();
            plate(c, slot, STEEL, grip.add(way.mul(.32 + length * .42)), way, edge, length * .84, .035, .17);
            plate(c, slot + 1, WHITE, grip.add(way.mul(.36 + length * .44)).add(edge.cross(way).mul(.095)), way, edge, length * .9, .04, .035);
            plate(c, slot + 2, CRIMSON, grip.add(way.mul(.3)), way, edge, .07, .1, .3);
            plate(c, slot + 3, WART, grip.add(way.mul(.12)), way, edge, .34, .07, .07);
        }
    }
    /** One flash where the blow was met. Then nothing moves for half a second, and only after that everything slides off its line. */
    static final class Parried implements Effect {
        static final int STILL = 10;
        static final double HEIGHT = 1.12;
        private static final double[] TURN = {.7, -.55, 1.35, .1};
        private final double distance; private final int cuts; private final boolean missile;
        /** It looks from the chest of whoever parried toward the attacker. */
        Parried(double distance, int cuts, boolean missile) { this.distance = distance; this.cuts = cuts; this.missile = missile; }
        @Override public int duration() { return STILL + 10; }
        @Override public double extent() { return Math.min(32, distance + 6); }
        @Override public void frame(int age, Canvas c) {
            double gone = in(span(age, STILL, STILL + 9)), bright = age < 2 ? 2.4 : 1;
            V met = new V(0, 0, Math.min(1.1, distance * .5));
            for (int k = 0; k < 2; k++) {
                V way = VfxMath.rotate(LEFT, V.FORWARD, k == 0 ? .5 : 2.25);
                double length = (k == 0 ? 3 : 2) * (1 - gone);
                stroke(c, k * 2, met.add(way.mul((3 - length) * .5 * (k == 0 ? 1 : -1) * gone)), way, BACK, length, .018 * bright * (1 - .5 * gone));
            }
            // The cuts are already where they belong; their way there hangs in the air as a hair.
            if (cuts > 0 && distance > 1.4) for (int i = 0; i < Math.min(cuts, TURN.length); i++) {
                V side = VfxMath.rotate(LEFT, V.FORWARD, TURN[i]), goal = new V(.12 * TURN[i] - .1, .42 - .26 * i, distance - .4), from = met.lerp(goal, .12 + .85 * gone);
                c.beam(4 + i, age < 2 ? WHITE : RED, from.add(side.mul(.12 * (i + 1))), goal, .014);
                stroke(c, 10 + i * 2, new V(.12 * TURN[i] - .1, .42 - .26 * i, distance - .4), side, BACK, 1.9 * (1 - gone), .022 * bright);
            }
            // What was flying is in two halves.
            if (missile) for (int k = 0; k < 2; k++) {
                double s = k == 0 ? 1 : -1, drop = span(age, STILL, STILL + 9);
                V at = met.add(new V(s * (.13 + .5 * drop), s * .05 - 1.1 * in(drop), .25));
                c.model(20 + k, WOOD, at, new V(.05, .05, .5), Quat.axis(V.UP, s * (.35 + 1.4 * drop)));
            }
            if (age == 0) { for (int i = 0; i < 6; i++) c.point(Layer.IMPACT, Paint.spark(VfxMath.polar(1, i * 1.05, .3)), met); c.sound(Layer.IMPACT, "item.trident.hit_ground", 1f, 1.8f); }
            if (age == STILL) c.sound(Layer.BODY, "item.shears.snip", .5f, 1f);
        }
    }
    /** Nobody struck, so the blade falls: two level cuts, one behind the other, as far as an arm and a blade reach. */
    static final class Sweep implements Effect {
        static final double REACH = 4;
        @Override public int duration() { return 16; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 2; i++) {
                double t = age - i * 3, side = i == 0 ? 1 : -1, far = REACH - .4 - i * 1.3, past = span(t, 1, 9);
                if (t < 0 || t > 9) continue;
                V way = new V(side, .16, 0).unit(), at = new V(0, 1.05 - .15 * i, far);
                flash(c, i * 5, at, way, V.UP, 6.2 - i * 1.6, .05, t, 9);
                veil(c, i * 5 + 2, Look.panel((int) (0x40 * (1 - past)) << 24 | 0xFF3347), new V(0, at.y() - .1, far * .62), way, V.FORWARD, (4.6 - i) * (1 - .4 * past), far * .72);
            }
            if (age == 0) c.sound(Layer.IMPACT, "entity.player.attack.sweep", .9f, .9f);
            if (age == 3) c.sound(Layer.IMPACT, "entity.player.attack.sweep", .8f, 1.3f);
        }
    }

    /** A bow that is only a bent cut, and an arrow that begins to burn while it is drawn. */
    static final class Nock extends TrackedEffect {
        static final int DRAW = 18;
        Nock(Anchor hand) { super(hand, DRAW + 8, 4); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double p = smooth(span(age, 2, DRAW - 2)), open = out(span(age, 0, 5)), left = 1 - closing;
            boolean loose = closing > 0;
            // Held low at the right side, out of the line of sight.
            V grip = new V(-.6, -.56, 1.4), nock = grip.add(new V(0, 0, -.35 - (loose ? .12 * Math.sin(age * 2.6) * left : .8 * p)));
            for (int k = 0; k < 2; k++) {
                double s = k == 0 ? 1 : -1;
                V mid = grip.add(new V(0, s * .55 * open, .06)), tip = grip.add(new V(0, s * 1.02 * open, -.3 - .24 * p * (loose ? 0 : 1)));
                limb(c, k * 5, grip.add(new V(0, s * .05, .07)), mid, .026 * left); limb(c, k * 5 + 2, mid, tip, .018 * left);
                c.beam(k * 5 + 4, WHITE, tip, nock, .007 * left + .002);
            }
            if (!loose) {
                V head = nock.add(new V(0, 0, 1.9));
                c.beam(12, SLIT, nock, head, .03);
                spike(c, 13, SLIT, head.sub(new V(0, 0, .12)), V.FORWARD, .5, .085);
                for (int i = 0; i < 4; i++) {
                    V way = VfxMath.rotate(new V(0, .3, -1).unit(), V.FORWARD, i * 1.57 + age * .3);
                    flare(c, 18 + i * 3, head.add(new V(0, 0, .14 - i * .16 * p)), way, VfxMath.rotate(V.UP, V.FORWARD, i * 1.57 + age * .3), (.2 + .6 * p) * p * (1 + .3 * Math.sin(age * .9 + i * 2)), .075 * p, .2 + .13 * i);
                }
                if (age >= DRAW - 2) flash(c, 34, head.add(new V(0, 0, .42)), VfxMath.rotate(LEFT, V.FORWARD, .7), BACK, .8, .012, age - DRAW + 2, 4);
            }
            if (age == 0) c.sound(Layer.WARNING, "item.crossbow.loading_start", .9f, .6f);
            if (age == 7) { c.sound(Layer.WARNING, "item.crossbow.loading_middle", .9f, .6f); c.sound(Layer.BODY, "block.fire.ambient", .6f, .5f); }
            if (age == DRAW - 2) c.sound(Layer.WARNING, "item.crossbow.loading_end", .9f, .7f);
            if (loose && closing < .3) { c.sound(Layer.IMPACT, "item.crossbow.shoot", .9f, .6f); c.sound(Layer.IMPACT, "entity.blaze.shoot", .5f, .6f); }
        }
        private static void limb(Canvas c, int slot, V from, V to, double width) { V way = to.sub(from); stroke(c, slot, from.lerp(to, .5), way, BACK, way.length() * 1.06, width); }
    }
    /** A black head with a long thin tail of dark flame. */
    static final class Arrow extends TrackedEffect {
        static final double SPEED = 2.4;
        private static final int STRIPS = 11;
        Arrow(Anchor anchor) { super(anchor, 30, 3); }
        @Override public double extent() { return 32; }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            // Nothing is drawn in the face of the archer.
            double flown = anchor.offset().length(), left = 1 - closing, tail = Math.min(6, flown - 1.6) * left;
            if (flown < 1.5) return;
            // The head is inside its target once it closes; only the tail still runs after it.
            if (closing == 0) {
                spike(c, 0, SLIT, new V(0, 0, -.15), V.FORWARD, 1, .17);
                c.beam(3, SLIT, new V(0, 0, -1.2), new V(0, 0, .1), .054);
                for (int k = 0; k < 2; k++) ribbon(c, 4 + k, RED, new V(0, 0, .5), LEFT.mul(k == 0 ? .22 : -.22).add(new V(0, 0, -.35)), V.UP, .074);
            }
            int strips = (int) (STRIPS * left * left);
            if (tail > .3) for (int i = 0; i < strips; i++) {
                double a = i / (double) strips, b = (i + 1.6) / strips;
                V from = sway(age, a, tail), to = sway(age, b, tail);
                ribbon(c, 8 + i, i % 4 == 3 ? SLIT : i % 4 == 1 ? RED : WART, from, to, i % 2 == 0 ? V.UP : LEFT, (.24 * (1 - a) * (1 - a) + .045) * left + .004);
            }
            if (closing == 0 && tail > 3) c.point(Layer.BODY, Paint.moving(ParticleKind.SMOKE, BACK, .05), new V(0, 0, -tail * .8));
        }
        private static V sway(int age, double t, double tail) { return new V(Math.sin(age * 1.5 + t * 8) * .22 * t, Math.cos(age * 1.2 + t * 7) * .18 * t, -.2 - tail * t); }
    }
    /** Dark fire bursts from where the arrow struck, every flame as straight as a cut. The longest ones end where its reach ends. */
    static final class Blaze implements Effect {
        private static final int SCARS = 7;
        private final double radius; private final int flames;
        Blaze(double radius, int flames) { this.radius = radius; this.flames = flames; }
        @Override public int duration() { return 34; }
        @Override public int modelBudget() { return 3 + flames * 3 + SCARS; }
        @Override public void frame(int age, Canvas c) {
            V heart = new V(0, .3, 0);
            // One stands upright, two of three lie low and reach to the border, the rest leans.
            burst(c, 0, heart, new V(.05 * Math.sin(age * .8), 1, 0).unit(), 4.4, .3, age, 15);
            for (int i = 0; i < flames; i++) {
                boolean low = i % 3 != 2;
                double a = (i + .5 * jitter(c.seed(), i)) * Math.PI * 2 / flames;
                // Heat rises: the star closes like a hand while it burns out.
                double lift = (low ? .12 + .14 * noise(c.seed(), i + 20) : .8 + .4 * noise(c.seed(), i + 20)) + .5 * smooth(span(age, 3, 16));
                burst(c, 3 + i * 3, heart, VfxMath.polar(1, a, Math.tan(Math.min(1.4, lift))).unit(), radius * (low ? .85 + .15 * noise(c.seed(), i + 40) : .62), low ? .2 : .24, low ? age : age - 1, 13 + 4 * noise(c.seed(), i + 60));
            }
            for (int i = 0; i < SCARS && age > 0; i++) {
                double a = (i + .6 * jitter(c.seed(), i + 80)) * Math.PI * 2 / SCARS, scar = radius * (.6 + .4 * noise(c.seed(), i + 90)), shut = in(span(age, 20, 34));
                c.beam(3 + flames * 3 + i, SLIT, VfxMath.polar(scar * shut, a, .012), VfxMath.polar(scar * Math.max(shut + .02, out(span(age, 0, 4))), a, .012), .05);
            }
            if (age == 1) for (int i = 0; i < 12; i++) c.point(Layer.BODY, Paint.trail(0xE0243A, scatter(c.seed(), i).mul(1.6).add(new V(0, 2.2, 0)), 12 + i % 5 * 3), VfxMath.polar(radius * .6 * noise(c.seed(), i + 90), i * 2.4, .2));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.blaze.shoot", .8f, .55f); c.sound(Layer.IMPACT, "item.trident.hit_ground", .9f, .7f); c.sound(Layer.BODY, "item.firecharge.use", .7f, .55f); }
        }
        /** One flame leaves the middle at full speed; its root follows until nothing is left. */
        private static void burst(Canvas c, int slot, V heart, V way, double length, double width, double t, double life) {
            if (t < 0 || t >= life) return;
            double head = length * out(span(t, -1, 4)), root = length * .9 * in(span(t, 2, life));
            flare(c, slot, heart.add(way.mul(root)), way, BACK, head - root, width * (1 - .6 * in(span(t, 2, life))) * (1 + .18 * Math.sin(t * 1.9 + slot)), (t + 1) / (life + 1));
        }
    }

    /** The opening played backwards: wounds around the body shrink to nothing from the feet up, and its slices slide home. */
    static final class Reverse extends TrackedEffect {
        static final int CLOSED = 12;
        private static final int WOUNDS = 7;
        Reverse(Anchor body) { super(body, CLOSED + 10, 8); }
        @Override public V direction() { return null; }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < WOUNDS; i++) {
                double t = age - i * .9, shut = smooth(span(t, 1, 6.5)), a = i * 2.3 + .4, length = 2.5 * out(span(age, -2, 2)) * (1 - shut);
                V out = VfxMath.polar(1, a, 0), way = VfxMath.rotate(V.UP.cross(out), out, i % 2 == 0 ? .42 : -.5), part = out.cross(way).mul(.15 * (1 - shut));
                V at = out.mul(.4).add(new V(0, .12 + .17 * i, 0));
                // Red as long as it is open, white where it closes.
                plate(c, i * 2, WHITE, at.add(part), way, out, length, .014, .02);
                plate(c, i * 2 + 1, t < 3 ? RED : BONE, at.sub(part), way, out, length * .9, .014, .028);
            }
            // Two halves of light close like a book on a white line.
            double apart = 1 - in(span(age, 3, CLOSED)), glow = age < CLOSED ? .25 + .35 * (1 - apart) : .95 * (1 - closing);
            int alpha = (int) (0xE0 * glow * span(age, 1, 6));
            if (alpha > 4) for (int k = 0; k < 4; k++) {
                V out = VfxMath.polar(1, k * Math.PI / 2, 0);
                c.model(20 + k, Look.panel(alpha << 24 | 0xFFFFFF), out.mul(.27 + .95 * apart).add(new V(0, .72, 0)), new V(.52 * (1 - .7 * closing), 1.36, 1), Quat.look(V.UP.cross(out), V.UP));
            }
            double seam = out(span(age, CLOSED - 3, CLOSED)), gone = in(closing);
            if (seam > gone) c.beam(26, WHITE, new V(0, 2.1 * gone, 0), new V(0, 2.1 * seam, 0), .03 * (1 - gone) + .004);
            if (age == 0) c.sound(Layer.WARNING, "item.trident.return", .6f, 1.9f);
            if (age == 5 || age == 8) c.sound(Layer.BODY, "item.shears.snip", .4f, 1.8f);
            if (age == CLOSED) { c.sound(Layer.IMPACT, "block.amethyst_block.resonate", 1f, 1.5f); c.sound(Layer.BODY, "item.bone_meal.use", .9f, .8f); }
        }
    }
    /** White threads run from opened wounds to the one who is mending. */
    static final class Threads implements Effect {
        private static final int RUN = 8;
        private final List<Site> sites; private final int count; private final V patient;
        /** The patient is where the threads go, at the feet. */
        Threads(List<Site> sites, int count, V patient) { this.sites = sites; this.count = count; this.patient = patient; }
        @Override public int duration() { return RUN + 6; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < count; i++) {
                Site site = sites.get(i % sites.size());
                double t = age - 1 - i * .6, head = in(span(t, 0, RUN)), tail = in(span(t, 2.5, RUN + 2));
                if (t < 0 || tail >= 1) continue;
                V from = site.feet.add(new V(0, site.height * (.3 + .5 * noise(site.seed, i)), 0)), to = patient.add(new V(0, .6 + .1 * i, 0)), bow = V.UP.cross(to.sub(from)).unit().mul(.7 * jitter(site.seed, i + 4));
                V a = arc(from, to, bow, tail), b = arc(from, to, bow, (tail + head) / 2), d = arc(from, to, bow, head);
                c.beam(i * 2, WHITE, a, b, .02); c.beam(i * 2 + 1, WHITE, b, d, .03);
            }
            if (age == 2) c.sound(Layer.BODY, "block.amethyst_block.resonate", .6f, 1.9f);
        }
        private static V arc(V from, V to, V bow, double t) { return from.lerp(to, t).add(bow.mul(Math.sin(Math.PI * t))); }
    }

    /** A white thread is sewn through the air to a friend, stitch by stitch; its other end comes back. */
    static final class Stitch implements Effect {
        private static final int STITCHES = 9, RUN = 9;
        private final V friend;
        /** Seen from the feet of the healer to those of the friend. */
        Stitch(V friend) { this.friend = friend; }
        @Override public int duration() { return Reverse.CLOSED + 14; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            V side = V.UP.cross(friend).unit(), from = new V(0, .95, 0).add(friend.unit().mul(.9)).sub(side.mul(.5)), to = friend.add(new V(0, 1.05, 0)), way = to.sub(from);
            for (int i = 0; i < STITCHES; i++) {
                double at = (i + .5) / STITCHES, born = age - 1 - at * RUN, back = age - Reverse.CLOSED - (1 - at) * RUN;
                double size = pop(span(born, -1, 3)) * (1 - in(span(back, 0, 4)));
                if (born < 0 || size < .03) continue;
                // Above and below the thread by turns, as a needle goes.
                V dip = new V(0, (i % 2 == 0 ? .13 : -.13) + .25 * Math.sin(Math.PI * at), 0), run = way.mul(.62 / STITCHES * size);
                V middle = from.add(way.mul(at)).add(dip), tilt = new V(0, i % 2 == 0 ? -.1 : .1, 0);
                stroke(c, i * 2, middle, run.add(tilt), side, run.length(), (.007 + .0022 * middle.length()) * (back > -2 || born < 3 ? 2 : 1));
            }
            if (age == 2 || age == 5 || age == 8) c.sound(Layer.BODY, "block.wool.place", .7f, 1.5f + .1f * age / 2);
            if (age == Reverse.CLOSED + RUN) c.sound(Layer.BODY, "block.amethyst_block.resonate", .6f, 1.9f);
        }
    }

    /** Lines that have no body left jump to the next ones. */
    static final class Spread implements Effect {
        static final int REACH = 5;
        private final List<V> goals;
        /** Seen from the heart of the dead body. */
        Spread(List<V> goals) { this.goals = goals; }
        @Override public int duration() { return REACH + 8; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < goals.size(); i++) {
                V way = goals.get(i);
                // Stretched to the next body at once; then its end is pulled in after it.
                double head = out(span(age, -1, 2)), tail = in(span(age, 1, REACH + 3));
                V from = way.mul(tail), to = way.mul(Math.max(head, tail));
                stroke(c, i * 4, from.lerp(to, .5), way, V.UP, to.sub(from).length(), .05 - .02 * tail);
                if (age >= REACH) stroke(c, i * 4 + 2, goals.get(i), VfxMath.rotate(V.UP.cross(way).unit(), way, .5 - i * .4), way.mul(-1), 1.5 * (1 - in(span(age, REACH, REACH + 8))), .05);
            }
            if (age == 1) c.sound(Layer.IMPACT, "item.trident.throw", .6f, 1.7f);
            if (age == REACH) c.sound(Layer.IMPACT, "item.shears.snip", .9f, 1.1f);
        }
    }

    // ---- demonstrations

    /** A wool figure that takes a line at each of the given ticks, and comes apart when they open. */
    static final class Dummy implements Effect {
        static final long SEED = 20;
        private static final Look WOOL = Look.block("gray_wool"), HEAD = Look.block("light_gray_wool"), POST = Look.block("stripped_spruce_log[axis=y]");
        private final int duration, open; private final int[] cuts;
        Dummy(int duration, int open, int... cuts) { this.duration = duration; this.open = open; this.cuts = cuts; }
        @Override public int duration() { return duration; }
        @Override public void frame(int age, Canvas c) {
            double t = age - open, apart = out(span(t, 0, 8)), fall = in(span(t, 3, 14));
            c.model(0, POST, new V(0, .4, 0), new V(.16, .8, .16), Quat.IDENTITY);
            c.model(1, WOOL, new V(-.1 * apart, .9, 0), new V(.5, .36, .28), Quat.IDENTITY);
            c.model(2, WOOL, new V(.3 * apart, 1.26 - 1.05 * fall, .5 * fall), new V(.5, .36, .28), Quat.axis(V.FORWARD, -.3 * apart - 1.2 * fall));
            c.model(3, HEAD, new V(-.45 * apart, 1.66 - 1.45 * fall, -.3 * fall), .42, Quat.axis(V.FORWARD, .4 * apart + 1.2 * fall));
            int count = 0, last = 0;
            for (int at : cuts) if (at <= age) { count++; last = at; }
            if (t < 0 && count > 0) Sleeping.lines(c.child(0, V.ZERO, null), .6, 1.8, BACK, count, count >= SukunaSeries.FULL, SEED, age - last, (open - age) / (double) SukunaSeries.DORMANT, 8, age);
        }
    }
}
