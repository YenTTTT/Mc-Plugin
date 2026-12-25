package com.customrpg.talents.series.chicken;

import com.customrpg.talents.series.chicken.Poultry.Pose;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.chicken.ChickenVfx.*;
import static com.customrpg.talents.series.chicken.Poultry.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Household discipline, a curse and a children's game, together with what rots or shines in the hen house. */
final class GamesVfx {
    private GamesVfx() {}

    // ---- the feather duster

    /** One duster for all three smacks. The phase of the anchor says which one is on its way; in between it waits at the edge of the view. */
    static final class Duster extends TrackedEffect {
        static final int HIT = 4, GAP = 9;
        private static final Look CANE = Look.block("stripped_bamboo_block[axis=y]"), RUST = Look.block("brown_wool"), FIRE = Look.block("orange_terracotta"), INK = Look.block("black_wool"), LOOP = RED;
        /** Where the stick points, from the hand: waiting, drawn back, at the cheek, past it. */
        private static final V READY = new V(-.62, .3, .72);
        private static final V[][] SWINGS = {
                {new V(-.95, .3, .1), new V(-.02, .2, 1), new V(.95, .02, .42)},
                {new V(.95, .3, .1), new V(.02, .2, 1), new V(-.95, .02, .42)},
                {new V(-.75, -.45, -.35), new V(-.05, -.12, 1), new V(.1, .95, .5)}};
        private static final V[] AFTER = {new V(.85, .12, .55), READY, new V(-.5, .8, .3)};
        private int seen; private int since; private V from = READY;
        Duster(Anchor anchor) { super(anchor, 140, 7); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { from = seen == 0 ? READY : AFTER[seen - 1]; seen = anchor.phase; since = age; }
            if (seen == 0) return;
            int t = age - since, n = seen - 1;
            V[] swing = SWINGS[n];
            V way = t < 2 ? from.lerp(swing[0], out(span(t, -1, 2))) : t < HIT ? around(swing[0], swing[1], in(span(t, 1, HIT - 1))) : t < 7 ? around(swing[1], swing[2], smooth(span(t, HIT - .5, 7))) : swing[2].lerp(AFTER[n], smooth(span(t, 7, 12)));
            // Between two smacks it cannot wait.
            double itch = t > 12 && n < 2 ? Math.sin(age * 1.5) * .06 : 0;
            way = way.add(new V(itch, Math.abs(itch), 0)).unit();
            V hand = new V(-.34 + way.x() * .25, 1.02 + (n == 2 ? .12 : 0) * swell(span(t, 0, 9)), .42);
            double size = pop(span(age, -1, 4)) * (1 - in(closing)), lag = t < 2 || t > 8 ? 0 : (n == 1 ? -1 : 1) * .5 * swell(span(t, 2, 9));
            if (size > .04) stick(c, hand, way, size, lag, age);
            if (t >= HIT - 1 && t < HIT + 3) {
                V normal = n == 2 ? new V(1, .05, 0) : new V(n == 0 ? .1 : -.1, 1, -.15);
                crescent(c, 24, FOAM, hand, normal, swing[1], 2.25, 130 * swell(span(t, HIT - 3, HIT + 4)), 6, .3 * (1 - span(t, HIT, HIT + 4)));
            }
            if (t == 1) { c.sound(Layer.BODY, "item.brush.brushing.generic", .5f, 1.4f); c.sound(Layer.BODY, "entity.player.attack.sweep", .45f, n == 2 ? .8f : 1.5f); }
            if (t == HIT) fluff(c, hand.add(way.mul(1.6)), n == 2 ? 9 : 5, .14);
        }
        /** Turns one direction into another along the arc between them. */
        private static V around(V a, V b, double t) { V from = a.unit(), to = b.unit(); double turn = Math.acos(Math.clamp(from.dot(to), -1, 1)); return VfxMath.rotate(from, from.cross(to), turn * t); }
        /** 22 slots: a cane with a red loop, a plume that swells and tapers, and loose feathers that lag behind the swing. */
        private static void stick(Canvas c, V hand, V way, double size, double lag, int age) {
            column(c, 0, CANE, hand.sub(way.mul(.22 * size)), way, 1.05 * size, .085, .3);
            Quat stand = Quat.stand(way);
            c.model(1, LOOP, hand.sub(way.mul(.3 * size)), new V(.05, .2, .16).mul(size), stand);
            double[][] rows = {{.72, .26, .2}, {.98, .44, .3}, {1.24, .54, .32}, {1.5, .46, .3}, {1.74, .27, .26}};
            Look[] colours = {FIRE, RUST, INK, RUST, FIRE};
            for (int i = 0; i < rows.length; i++) for (int k = 0; k < 2; k++)
                c.model(2 + i * 2 + k, k == 0 ? colours[i] : i == 2 ? RUST : INK, hand.add(way.mul(rows[i][0] * size)), new V(rows[i][1] * (k == 0 ? 1 : .8), rows[i][2] * (k == 0 ? 1 : 1.25), rows[i][1] * (k == 0 ? .62 : 1)).mul(size), stand.mul(Quat.axis(V.UP, i * .7 + k * .5)));
            for (int i = 0; i < 9; i++) {
                double a = i * 2.4, along = .8 + i * .115, wide = i < 7 ? .27 : .2;
                Quat turn = stand.mul(face(a)).mul(Quat.axis(SIDE, 1.05 + lag * Math.cos(a) + Math.sin(age * .6 + i) * .08));
                c.model(12 + i, FEATHER, hand.add(way.mul(along * size)).add(stand.rotate(VfxMath.polar(wide * size, a, .06))), .52 * size, turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            }
        }
    }
    /** What a smack leaves on somebody: a star, feathers, and a cheek that swells and throbs. The third one leaves only smoke where he stood. */
    static final class Slap extends TrackedEffect {
        private final int smack; private final double width, height;
        Slap(Anchor anchor, int smack, double width, double height) { super(anchor, 44, 8); this.smack = smack; this.width = width; this.height = height; }
        @Override public V direction() { return null; }
        @Override protected void draw(int t, double closing, Canvas c) {
            int side = smack == 0 ? -1 : 1;
            double head = Math.clamp(width * .42, .24, .7);
            V place = smack == 2 ? new V(0, height * .42, 0) : new V(side * head, height * .84, -.06);
            pow(c, 0, place.add(new V(0, 0, -width / 2 - .1)), smack == 2 ? 1.15 : .72, t);
            if (smack < 2) {
                double swollen = pop(span(t, 1, 7)) * (1 - in(closing)) * (1 + .1 * Math.sin(t * .9)), s = head * .95 * swollen;
                if (s > .03) {
                    V at = place.add(new V(side * s * .25, 0, 0));
                    c.model(4, Look.block("pink_concrete"), at, new V(s * .8, s, s * 1.05), Quat.IDENTITY); c.model(5, Look.block("red_concrete"), at.add(new V(side * s * .16, 0, 0)), new V(s * .62, s * .62, s * .66), Quat.IDENTITY);
                }
                feathers(c, 6, 4, place, 1.1, .5, t, .5, .03);
            } else {
                feathers(c, 6, 9, place, 1.9, 1.4, t, .6, .03 - anchor.offset().y());
                // He trails smoke like a rocket.
                if (t < 14) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, scatter(c.seed() + t, i), .03), new V(jitter(t, i) * .2, height * .35, 0));
            }
            if (t == 0) {
                fluff(c, place, smack == 2 ? 14 : 6, .16);
                c.sound(Layer.IMPACT, "entity.player.attack.crit", .5f, smack == 0 ? 1.5f : smack == 1 ? 1.7f : .8f); c.sound(Layer.IMPACT, "block.bamboo.hit", 1f, smack == 2 ? .6f : 1.5f + smack * .2f);
                if (smack == 2) { c.sound(Layer.IMPACT, "block.wool.break", 1f, .6f); c.sound(Layer.BODY, "entity.chicken.hurt", .7f, .7f); }
            }
        }
    }

    // ---- the curse

    /** Feathers and smoke hide the moment when one thing becomes another. */
    static final class Puff implements Effect {
        private final double size; private final boolean blow;
        Puff(double size, boolean blow) { this.size = size; this.blow = blow; }
        @Override public int duration() { return 34; }
        @Override public void frame(int age, Canvas c) {
            V heart = new V(0, .75 * size, 0);
            // Lumps from the feet to the head, each a little later than the one below.
            for (int i = 0; i < 11 && age < 11; i++) {
                double t = age - i * .15, s = size * (.34 + .24 * noise(c.seed(), i)) * out(span(t, -2, 2)) * (1 - in(span(t, 2, 9)));
                V way = VfxMath.polar(size * (.24 + .42 * out(span(t, -1, 6))), i * 2.4 + noise(c.seed(), 30), size * (.15 + i * .14));
                if (s > .03) c.model(30 + i, i % 3 == 0 ? FOAM : WHITE, way, s, Quat.axis(scatter(c.seed(), i + 9), 1 + i + age * .12));
            }
            feathers(c, 8, blow ? 13 : 7, heart, (blow ? 2.3 : 1.3) * size, (blow ? 1.5 : .8) * size, age, .55, .03);
            if (blow) pow(c, 24, heart.add(new V(0, .3, -.7)), 1.1, age);
            if (age == 0) {
                for (int i = 0; i < 14; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.POOF, scatter(c.seed(), i), .12), heart);
                fluff(c, heart, blow ? 16 : 6, .2);
                c.sound(Layer.IMPACT, "entity.illusioner.mirror_move", .7f, 1.4f); c.sound(Layer.IMPACT, "block.wool.break", .8f, .8f); if (blow) c.sound(Layer.BODY, "entity.chicken.hurt", .9f, .7f);
            }
        }
    }
    /** Somebody who used to be dangerous. He looks himself over, cannot believe it, and goes for a walk. The brows are all that is left of him. */
    static final class Fowl extends TrackedEffect {
        /** Never farther from the body than this. */
        static final double YARD = .55;
        private static final int SHOCK = 16, PACE = 15;
        private final double size; private final int ticks;
        Fowl(Anchor anchor, double height, int ticks) { super(anchor, ticks + 6, 6); size = Math.clamp(height * .56, .85, 1.5); this.ticks = ticks; }
        @Override public V direction() { return null; }
        private V spot(Canvas c, int step) { return step < 0 ? V.ZERO : VfxMath.polar(YARD * (.55 + .45 * noise(c.seed(), step)), step * 2.3 + noise(c.seed(), step + 50) * 1.4, 0); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double s = size * pop(span(age, 0, 6)) * (1 - in(closing));
            if (s < .04) return;
            Pose pose = new Pose().cross();
            V at = V.ZERO; double yaw = Math.PI;
            int left = ticks - age;
            if (age < SHOCK) {
                // Left wing, right wing, and a look at whoever did this.
                pose.squash(key(age, 0, .35, 4, -.2, 7, 0)).turn(key(age, 5, 0, 7, 1.2, 9, 1.2, 11, -1.2, 13, -1.2, 15, 0)).nod(key(age, 5, 0, 7, .4, 13, .4, 15, -.1)).wings(age < 5 ? 1.8 : key(age, 5, .3, 8, 1.1, 13, 1.1, 15, 0)).gape(age > 13 ? 1 : 0).neck(age > 13 ? .12 : 0);
            } else if (left < 14 && closing == 0) {
                // Something is coming.
                int step = (ticks - 14 - SHOCK) / PACE;
                at = spot(c, step); pose.squash(.25 * smooth(span(age, ticks - 14, ticks - 9)) + Math.sin(age * 2.2) * .05).wings(.5 + Math.sin(age * 2.1) * .25).eyes(.3).gape(left < 5 ? 1 : 0).nod(-.2);
                yaw = heading(c, step);
            } else {
                int step = (age - SHOCK) / PACE; double t = (age - SHOCK) % PACE, go = smooth(span(t, 0, 7)), stride = Math.sin(t * 1.4);
                at = spot(c, step - 1).lerp(spot(c, step), go); yaw = step == 0 ? key(t, 0, Math.PI, 4, heading(c, 0)) : heading(c, step);
                boolean pecks = noise(c.seed(), step + 90) < .62;
                if (t < 7) pose.legs(stride * .8, -stride * .8).neck(.06 * Math.abs(stride)).nod(.18 * Math.cos(t * 1.8)).wings(.12);
                else if (pecks) { double down = Math.max(swell(span(t, 7, 11)), swell(span(t, 11, 15))); pose.lean(.62 * down).nod(.95 * down).wings(.15); }
                else pose.turn(key(t, 7, 0, 8, .9, 11, .9, 12, -.8, 15, -.8)).neck(.08).eyes(t == 9 || t == 13 ? 0 : 1);
            }
            hen(c, 0, at.add(new V(0, jump(age, 1, 6, .4), 0)), face(yaw), s, pose);
            if (age == SHOCK - 2) c.sound(Layer.IMPACT, "entity.chicken.hurt", .8f, .55f);
            if (age > SHOCK && age % 22 == 3 && closing == 0) c.sound(Layer.BODY, "entity.chicken.ambient", .6f, .75f);
            if (age > SHOCK && age % 5 == 0 && closing == 0) c.sound(Layer.DECORATION, "entity.chicken.step", .25f, .9f);
        }
        private double heading(Canvas c, int step) { V way = spot(c, step).sub(spot(c, step - 1)); return Math.atan2(way.x(), way.z()); }
    }
    /** She sits on a head that is too large for the curse and hangs both wings over its eyes. At the end she pecks once, hard. */
    static final class Blind extends TrackedEffect {
        private final double height, size; private final int ticks;
        Blind(Anchor anchor, double width, double height, int ticks) { super(anchor, ticks + 14, 14); this.height = height; size = Math.clamp(width * .62, .6, 1.5); this.ticks = ticks; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double drop = 1 - in(span(age, 0, 6)), land = age - 6, windup = smooth(span(age, ticks - 9, ticks - 3)), strike = age >= ticks - 2 ? 1 - smooth(span(age, ticks + 1, ticks + 7)) : 0, up = in(span(closing, .5, 1));
            Pose pose = new Pose().sitting().squash(land < 0 ? -.2 : .45 * Math.exp(-land * .3) * Math.cos(land * .8) + Math.sin(age * .5) * .02).lean(-.45 * windup * (1 - strike) + .75 * strike).nod(-.5 * windup * (1 - strike) + 1.1 * strike).neck(.18 * strike)
                    .wings(land < 0 || up > 0 ? 1.8 + Math.sin(age * 2) * .9 : .25).turn(windup > 0 ? 0 : Math.sin(age * .22) * .7).eyes(age % 31 < 2 ? 0 : 1);
            double s = size * out(span(age, -1, 3)) * (1 - in(span(closing, .6, 1)));
            if (s < .04) return;
            // Her keel is inside the head, or she would float.
            V seat = new V(0, height - .27 * s + drop * 3 + up * 2.5, 0);
            hen(c, 0, seat, Quat.IDENTITY, s, pose);
            double cover = pop(span(land, 2, 8)) * (1 - windup);
            for (int i = 0; i < 2; i++) {
                int side = i == 0 ? 1 : -1;
                double slip = Math.abs(Math.sin(age * .17 + i * 1.6)) * .1;
                if (cover > .04) {
                    Quat turn = Quat.axis(V.FORWARD, side * (.16 + slip)).mul(Quat.axis(SIDE, -.12));
                    c.model(26 + i * 2, WING, new V(side * .24 * s, height - (.22 + slip) * s, .62 * s), new V(.46, .72 * cover, .1).mul(s), turn); c.model(27 + i * 2, WHITE, new V(side * .26 * s, height - (.5 + slip) * s * cover, .64 * s), new V(.32, .36 * cover, .08).mul(s), turn);
                }
            }
            if (land >= 0) feathers(c, 31, 4, new V(0, height, 0), .9, .6, land, .45, .03);
            if (age >= ticks) pow(c, 36, new V(0, height - .1, .8 * s), 1.2, age - ticks);
            if (land == 0) { c.sound(Layer.IMPACT, "block.wool.fall", .8f, .7f); c.sound(Layer.BODY, "entity.chicken.hurt", .7f, .8f); }
            if (land > 0 && age % 21 == 0 && age < ticks) c.sound(Layer.BODY, "entity.chicken.ambient", .55f, .8f);
            if (age == ticks) { c.sound(Layer.IMPACT, "block.bamboo.hit", 1f, .6f); c.sound(Layer.IMPACT, "entity.player.attack.crit", .7f, .9f); fluff(c, new V(0, height, 0), 8, .15); }
        }
    }

    // ---- the line of chicks

    /** Everybody holds on to the one in front. The places come from the way itself, so the picture is what counts. */
    static final class Queue extends TrackedEffect {
        private static final int FEATHERS = 7;
        private final Conga conga;
        Queue(Anchor anchor, Conga conga, int ticks) { super(anchor, ticks + 12, 12); this.conga = conga; }
        @Override public double extent() { return 24; }
        @Override protected void draw(int age, double closing, Canvas c) {
            Frame here = Frame.facing(anchor.at(), anchor.direction(), 0);
            int t = conga.pounced;
            boolean busy = conga.busy();
            V tail = conga.chick(conga.chicks - 1), gap = tail.sub(conga.head());
            boolean close = !busy && conga.opening() < 3.4;
            for (int i = 0; i < conga.chicks; i++) {
                double far = Conga.distance(i), size = .98 * pop(span(age, i * 1.2, i * 1.2 + 6)) * (1 - in(span(closing, i * .05, .6 + i * .05)));
                if (size < .04) continue;
                V place = conga.behind(far), way = conga.behind(far - .25).sub(conga.behind(far + .25)), at = place;
                double step = age * 1.25 + i * 1.7, hop = Math.abs(Math.sin(step)) * .16;
                Pose pose = new Pose().wings(.5 + .5 * Math.sin(step * 2)).lean(.12).squash(Math.sin(step * 2) * .06);
                double yaw = Math.atan2(way.x(), way.z()), flip = 0;
                if (busy) {
                    V victim = conga.prey.get(i % conga.prey.size());
                    double a = i * 2.4, late = i % 3 * .5;
                    V seat = victim.add(VfxMath.polar(.34 + i % 2 * .2, a, .35 + i / 2 * .34));
                    double jump = smooth(span(t, late, Conga.LAND)), home = smooth(span(t, Conga.STAY + late, Conga.BACK));
                    at = place.lerp(seat, jump * (1 - home)); hop = Math.sin(Math.PI * jump) * 1.6 + Math.sin(Math.PI * home) * 1.1;
                    V to = home > 0 ? place.sub(seat) : victim.sub(place); yaw = jump < 1 || home > 0 ? Math.atan2(to.x(), to.z()) : a + Math.PI;
                    double peck = jump == 1 && home == 0 ? Math.max(0, Math.sin(t * 1.9 + i)) : 0;
                    pose = new Pose().wings(2 + Math.sin(age * 2.6 + i) * 2.6).gape(jump < 1 ? 1 : 0).lean(peck * .5).nod(peck * .9); flip = home > 0 ? -Math.PI * 2 * home : 0;
                    if (jump == 1 && home == 0) hop = Math.abs(Math.sin(t * 1.3 + i)) * .12;
                } else if (close && i == conga.chicks - 1) {
                    // The last one sees you coming and waves.
                    pose.wings(3 + Math.sin(age * 2.4) * 2).gape(1).neck(.1); hop = Math.abs(Math.sin(age * .9)) * .5; yaw = Math.atan2(-gap.x(), -gap.z());
                }
                V local = here.local(at.add(new V(0, hop, 0))), look = here.local(anchor.at().add(new V(Math.sin(yaw), 0, Math.cos(yaw))));
                Quat turn = face(Math.atan2(look.x(), look.z())).mul(Quat.axis(V.FORWARD, busy ? 0 : Math.sin(step) * .16));
                if (flip != 0) { turn = turn.mul(Quat.axis(SIDE, flip)); local = about(local.add(new V(0, .4 * size, 0)), turn, .4 * size); }
                duckling(c, i * DUCKLING, local, turn, size, pose);
            }
            // Lost feathers show how far back the line still closes. They stand up when it is about to.
            double last = Conga.distance(conga.chicks - 1);
            if (!busy && closing == 0) for (int i = 0; i < FEATHERS; i++) {
                double far = last + (i + 1) * (conga.length() - last) / FEATHERS;
                c.model(40 + i, FEATHER, here.local(conga.behind(far)).add(new V(0, close ? .3 : .07, 0)), (close ? .7 : .55) * smooth(span(age, i, i + 8)), face(i * 2.1).mul(Quat.axis(SIDE, close ? -.2 : -1.5)));
            }
            if (close && age % 6 == 0) c.point(Layer.OUTLINE, Paint.of(ParticleKind.NOTE), here.local(tail).add(new V(0, 1.4, 0)));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.chicken.ambient", .7f, 1.8f); c.sound(Layer.IMPACT, "block.note_block.flute", .6f, 1.2f); }
            if (age < conga.chicks * 2 && age % 2 == 1) c.sound(Layer.BODY, "entity.chicken.ambient", .35f, 1.5f + age * .03f);
            if (age % 4 == 0 && !busy && closing == 0) c.soundAt(Layer.BODY, here.local(conga.chick(1)), "entity.chicken.step", .35f, 1.7f);
            if (t == 1 && busy) c.sound(Layer.IMPACT, "entity.chicken.hurt", .9f, 1.7f);
            if (closing > 0 && closing < .09) c.sound(Layer.BODY, "entity.chicken.ambient", .5f, 1.4f);
        }
    }
    /** The ring snaps shut: a rope of straw along the way that was run, pulled together until there is no way out. Origin at its middle. */
    static final class Round implements Effect {
        private static final int SIDES = 10;
        private final List<V> ring;
        /** The points are seen from the middle of the ring, in its own directions. */
        Round(List<V> points) {
            ring = new ArrayList<>();
            for (int i = 0; i < SIDES; i++) ring.add(points.get(i * points.size() / SIDES));
        }
        @Override public int duration() { return 30; }
        @Override public void frame(int age, Canvas c) {
            double shut = 1 - .62 * in(span(age, 2, Conga.LAND)), gone = 1 - in(span(age, Conga.LAND - 2, Conga.LAND)), wide = .28 * pop(span(age, -2, 2)) * gone;
            if (wide > .01) for (int i = 0; i < SIDES; i++) {
                V a = ring.get(i).scale(new V(shut, 1, shut)), b = ring.get((i + 1) % SIDES).scale(new V(shut, 1, shut));
                double y = .16 + .5 * swell(span(age, 0, Conga.LAND));
                c.beam(i, i % 2 == 0 ? HAY : YOLK, new V(a.x(), y, a.z()), new V(b.x(), y, b.z()), wide);
                if (age < 2) c.point(Layer.IMPACT, Paint.of(ParticleKind.WAX_ON), new V(a.x(), .4, a.z()));
            }
            double t = age - Conga.LAND;
            pow(c, 12, new V(0, 1.2, -.6), 1.5, t);
            if (t >= 0) feathers(c, 16, 6, new V(0, .9, 0), 2, 1.2, t, .5, .03);
            if (age == 0) { c.sound(Layer.IMPACT, "block.note_block.bell", .8f, 1.2f); c.sound(Layer.IMPACT, "item.lead.tied", 1f, .8f); }
            if (age == 2) c.sound(Layer.IMPACT, "block.note_block.bell", .8f, 1.6f);
            if (t == 0) { fluff(c, new V(0, 1, 0), 14, .18); dust(c, V.ZERO, 10, .16); c.sound(Layer.IMPACT, "entity.player.attack.strong", .8f, 1f); c.sound(Layer.IMPACT, "block.wool.fall", .9f, .8f); }
        }
    }
    /** The mother of the line, only for demonstrations. */
    static final class Mother extends TrackedEffect {
        Mother(Anchor anchor, int ticks) { super(anchor, ticks, 6); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double s = Math.sin(age * 1.1);
            runner(c, 0, new V(0, Math.abs(s) * .1, 0), Quat.axis(V.FORWARD, s * .08), 1.15 * out(span(age, -1, 4)) * (1 - in(closing)), new Pose().lean(.2).wings(1.3 + s * .3).gape(.6), age * 1.1);
        }
    }

    // ---- what rots and what shines

    /** A puddle that should have been thrown away last summer. */
    static final class Stench extends TrackedEffect {
        static final Look ROT = Look.block("lime_terracotta"), SLIME = Look.block("green_terracotta"), FUME = Look.block("lime_concrete_powder"), FLY = BLACK;
        private final double radius;
        Stench(Anchor anchor, double radius, int ticks) { super(anchor, ticks, 10); this.radius = radius; }
        @Override public V direction() { return null; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double open = pop(span(age, 0, 6)) * (1 - in(closing));
            if (open < .04) return;
            for (int i = 0; i < 3; i++) c.model(i, i == 1 ? SLIME : ROT, new V(0, .03 + i * .012, 0), new V(1.5 - i * .3, .05, .95 + i * .16).mul(open), face(i * 1.1));
            shell(c, 3, SHELL, new V(.18, .03, 0), face(.6).mul(Quat.axis(V.FORWARD, -.5)), .42 * open, false);
            // Stink rises in wavy lines, as everybody knows from comics.
            for (int line = 0; line < 4; line++) {
                double a = line * Math.PI / 2 + .5, far = radius * (line % 2 == 0 ? .42 : .66), rise = (age * .03 + line * .27) % 1, fade = Math.sqrt(swell(rise)) * open;
                // Too small to be seen while it goes back to the ground.
                V foot = VfxMath.polar(far, a, .2 + rise * .9);
                for (int k = 0; k < 3; k++) {
                    double lean = (k % 2 == 0 ? .62 : -.62);
                    c.model(7 + line * 3 + k, FUME, foot.add(new V(0, k * .36 * fade, 0)), new V(.13, .46, .13).mul(.02 + .98 * fade), face(a).mul(Quat.axis(V.FORWARD, lean)));
                }
            }
            for (int i = 0; i < 3; i++) {
                V at = VfxMath.polar(.5 + .3 * Math.sin(age * .17 + i * 2), age * (.33 + i * .06) + i * 2.1, .7 + .3 * Math.sin(age * .41 + i));
                c.model(19 + i, FLY, at, .085 * open, face(age * .4));
            }
            if (age % 5 == 0 && closing == 0) circle(c, Layer.WARNING, Paint.dust(0x8FA83A, 1.3f), new V(0, .15, 0), V.UP, radius, 14, age * .13);
            if (age % 2 == 0 && closing == 0) c.point(Layer.BODY, Paint.dust(0x9DB53C, 1.6f), VfxMath.polar(radius * Math.sqrt(noise(c.seed(), age)), noise(c.seed(), age + 500) * TAU, .2 + noise(c.seed(), age + 900)));
            if (age < 15) debris(c, 22, ROT, 6, new V(0, .3, 0), .14, .26, age, .2 * (1 - in(span(age, 8, 15))) + .01);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.turtle.egg_break", .7f, .6f); c.sound(Layer.IMPACT, "block.slime_block.place", .8f, .5f); c.sound(Layer.BODY, "entity.player.burp", .4f, .5f); }
            if (age % 17 == 9) c.sound(Layer.BODY, "entity.bee.loop", .18f, 1.8f);
        }
    }
    /** Golden eggs on the places where people sat. Each bit of the phase is one that has been eaten. */
    static final class Clutch extends TrackedEffect {
        static final int FALL = 12;
        private final List<V> eggs; private final double drop; private final int[] taken;
        /** Places are seen from the middle of the nest, in its own directions. */
        Clutch(Anchor anchor, List<V> eggs, double drop, int ticks) { super(anchor, ticks, 10); this.eggs = eggs; this.drop = drop; taken = new int[eggs.size()]; Arrays.fill(taken, -1); }
        @Override public V direction() { return null; }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < eggs.size(); i++) {
                V at = eggs.get(i);
                if (taken[i] < 0 && (anchor.phase >> i & 1) != 0) taken[i] = age;
                int gone = taken[i] < 0 ? -1 : age - taken[i];
                if (gone < 0) {
                    double fall = in(span(age, i, FALL - 3 + i)), late = age - (FALL - 3 + i), wobble = late < 0 ? 0 : Math.sin(late * .8) * .35 * Math.exp(-late * .12) + Math.sin(age * .11 + i) * .06;
                    // An egg that nobody fetches hops now and then, so that somebody looks down.
                    double beat = late < 24 ? -1 : (late - 24 + i * 11) % 44;
                    if (beat >= 0) wobble += Math.sin(beat * .9) * .3 * (1 - span(beat, 6, 16));
                    Quat turn = face(i * 1.3).mul(Quat.axis(V.FORWARD, wobble));
                    egg(c, i * 6, GOLD, at.add(new V(0, drop * (1 - fall) + jump(late, 0, 6, .28) + jump(beat, 0, 7, .34), 0)), turn, .62 * out(span(age, i - 1, i + 3)) * (1 - in(closing)), late < 0 ? -.1 : .3 * Math.exp(-late * .4) + (beat < 7 ? 0 : .22 * Math.exp(-(beat - 7) * .5)));
                    if ((age + i * 5) % 18 == 0 && late > 0) c.point(Layer.OUTLINE, Paint.of(ParticleKind.WAX_ON), at.add(new V(jitter(age, i) * .3, .5, jitter(age, i + 7) * .3)));
                    if (late == 0) c.soundAt(Layer.IMPACT, at, "block.note_block.chime", .45f, 1.1f + i * .15f);
                    if (beat == 7) c.soundAt(Layer.BODY, at, "block.note_block.chime", .2f, 1.5f + i * .15f);
                } else if (gone < 12) {
                    double left = 1 - in(span(gone, 5, 12));
                    Quat spin = face(i).mul(Quat.axis(SIDE, -gone * .5));
                    shell(c, i * 6, GOLD, about(at.add(new V(0, .3 + gone * .12 - .008 * gone * gone, 0)), spin, .2), spin, .6 * left, true);
                    if (gone == 0) { burst(c, Layer.IMPACT, ParticleKind.WAX_ON, at.add(new V(0, .4, 0)), 9, .12); for (int k = 0; k < 4; k++) c.point(Layer.BODY, Paint.of(ParticleKind.HEART), at.add(VfxMath.polar(.4, k * 1.6, .8 + k * .12))); c.soundAt(Layer.IMPACT, at, "entity.turtle.egg_break", .6f, 1.2f); c.soundAt(Layer.BODY, at, "entity.player.burp", .3f, 1.5f); }
                }
            }
        }
    }
}
