package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** The relative of the dragonkin, and what it leaves on the ground. */
final class DragonVfx {
    private DragonVfx() {}
    private static final Look HIDE = Look.block("red_nether_bricks"), SKIN = Look.block("nether_wart_block"), CLAW = Look.block("polished_blackstone"), FIRE = Look.block("fire");
    private static final Look SHADE = Look.sheet(0x78000000);

    /** Head, neck, body, wings and tail hang on the way it has flown, so they follow through every bend. */
    static final class Dragon extends TrackedEffect {
        private static final double SHOULDERS = 3.5, HIPS = 6.6, END = 12.4;
        private static final V SUN = new V(0, 0, 9);
        private final Flyover flight;
        private Frame frame;
        Dragon(Flyover flight, double length) { super(flight.head, Flyover.ticks(length) + 9, 9); this.flight = flight; }
        @Override public double extent() { return 30; }
        private V on(double behind, int age, double wave) { return frame.local(flight.back(behind)).add(new V(wave * Math.sin(age * .3 - behind * .55), wave * .7 * Math.sin(age * .24 - behind * .5), 0)); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = 1 - in(closing); if (size < .05) return;
            frame = Frame.facing(anchor.at(), anchor.direction(), 0);
            boolean breathing = flight.breathes(); double beat = Math.sin(age * .36), rise = -.28 * Math.cos(age * .36);
            // The body goes up and down with the wings, the head stays calm.
            V[] spine = {V.ZERO, on(1.1, age, .06).add(new V(0, .28, 0)), on(2.3, age, .06).add(new V(0, .3 + rise * .5, 0)), on(SHOULDERS, age, 0).add(new V(0, rise, 0)), on(5, age, 0).add(new V(0, rise - .06, 0)), on(HIPS, age, 0).add(new V(0, rise * .6, 0))};
            double[] thick = {.5, .62, .78, 1.22, 1.08};
            for (int i = 0; i < 5; i++) bone(c, i, HIDE, spine[i], spine[i + 1], thick[i] * size, thick[i] * (i > 2 ? .92 : 1) * size);
            // A hot belly is what the one below sees of it.
            for (int i = 0; i < 2; i++) bone(c, 5 + i, MAGMA, spine[3 + i].sub(new V(0, .5 * size, 0)), spine[4 + i].sub(new V(0, .46 * size, 0)), .74 * size, .22);
            V before = spine[5];
            for (int i = 0; i < 4; i++) {
                V next = on(HIPS + (END - HIPS) * (i + 1) / 4, age, .1 + .14 * i); bone(c, 7 + i, HIDE, before, next, (.72 - .16 * i) * size, (.66 - .15 * i) * size);
                if (i == 3) { V way = next.sub(before).unit(); c.model(11, CLAW, next.add(way.mul(.4)), new V(.95, .1, .95).mul(size), Quat.look(way).mul(Quat.axis(V.UP, Math.PI / 4))); }
                before = next;
            }
            for (int i = 0; i < 3; i++) { V at = spine[2 + i]; column(c, 12 + i, BONE, at.add(new V(0, .3 * size, 0)), new V(0, 1, -.75), (i == 0 ? .75 : .95) * size, .2 * size, 0); }
            for (int s = -1; s <= 1; s += 2) { V hip = spine[5].add(side(s, .42, -.3, .2)); c.beam(s < 0 ? 16 : 17, CLAW, hip, hip.add(side(s, .16, -.55, -.95).mul(size)), .24 * size); wing(c, s < 0 ? 20 : 28, s, spine[3].add(side(s, .5, .32, -.1)), beat, size); }
            head(c, breathing, age, size);
            shade(c, beat, size);
            sounds(age, breathing, c);
        }
        private static void bone(Canvas c, int slot, Look look, V from, V to, double wide, double high) {
            V along = to.sub(from); if (along.length() < .05 || wide < .02) return;
            c.model(slot, look, from.lerp(to, .5), new V(wide, high, along.length() * 1.1), Quat.look(along));
        }
        /** Arm, forearm, three fingers and three skins, each side. */
        private static void wing(Canvas c, int slot, int s, V root, double beat, double size) {
            V elbow = root.add(side(s, 1.9, .55 + .55 * beat, .5).mul(size)), wrist = elbow.add(side(s, 1.9, -.1 + 1.0 * beat, .1).mul(size));
            V[] tips = {wrist.add(side(s, 2.5, -.15 + 1.5 * beat, -1.1).mul(size)), wrist.add(side(s, 1.25, -.3 + .95 * beat, -2.5).mul(size)), elbow.add(side(s, .3, -.35 + .3 * beat, -3).mul(size))};
            c.beam(slot, CLAW, root, elbow, .3 * size); c.beam(slot + 1, CLAW, elbow, wrist, .22 * size);
            c.beam(slot + 2, CLAW, wrist, tips[0], .14 * size); c.beam(slot + 3, CLAW, wrist, tips[1], .12 * size); c.beam(slot + 4, CLAW, elbow, tips[2], .12 * size);
            skin(c, slot + 5, wrist, tips[0], tips[1]); skin(c, slot + 6, elbow.lerp(wrist, .6), tips[1], tips[2]); skin(c, slot + 7, root.lerp(elbow, .5), tips[2], root.add(new V(0, -.1, -3 * size)));
        }
        private static void skin(Canvas c, int slot, V root, V one, V two) {
            V middle = one.lerp(two, .5), down = middle.sub(root), across = two.sub(one);
            if (down.length() > .1 && across.length() > .1) c.model(slot, SKIN, root.lerp(middle, .5), new V(across.length() * .8, down.length() * .96, .06), orient(down, across.cross(down)));
        }
        private void head(Canvas c, boolean breathing, int age, double size) {
            double gape = breathing ? .55 + .05 * Math.sin(age * 2.1) : .08; Quat look = Quat.axis(LEFT, breathing ? .42 : .1), jaw = look.mul(Quat.axis(LEFT, gape));
            part(c, 40, HIDE, look, new V(0, .12, .3), new V(.98, .72, .95), size); part(c, 41, HIDE, look, new V(0, .1, 1.15), new V(.66, .4, 1.0), size);
            part(c, 42, SKIN, jaw, new V(0, -.2, .95), new V(.6, .18, 1.35), size);
            for (int s = -1; s <= 1; s += 2) {
                int k = s < 0 ? 43 : 46; V horn = look.rotate(side(s, .34, .42, .05).mul(size));
                c.beam(k, BONE, horn, horn.add(look.rotate(side(s, .3, .5, -1.05).mul(size))), .18 * size);
                part(c, k + 1, GLOW, look, side(s, .46, .28, .6), new V(.12, .16, .24), size); part(c, k + 2, BONE, look, side(s, .26, -.14, 1.5), new V(.1, .24, .1), size);
            }
            if (!breathing) return;
            V mouth = look.rotate(new V(0, -.2, 1.4)), ground = new V(0, flight.floor() - anchor.at().y(), Flyover.LEAD + .3), way = ground.sub(mouth);
            for (int i = 0; i < 2; i++) { double t = (age * .24 + i / 2.0) % 1; c.model(49 + i, FIRE, mouth.lerp(ground, t), .5 + t, Quat.axis(V.UP, i * 1.2 + age * .4)); }
            for (int i = 0; i < 16; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.FLAME, way.unit().add(scatter(c.seed() + age, i).mul(.16)), .55), mouth);
            for (int i = 0; i < 4; i++) c.point(Layer.DECORATION, Paint.of(ParticleKind.LARGE_SMOKE), ground.add(new V(jitter(c.seed() + age, i) * 2.2, .4, jitter(c.seed() - age, i))));
        }
        private static void part(Canvas c, int slot, Look look, Quat turn, V at, V scale, double size) { c.model(slot, look, turn.rotate(at.mul(size)), scale.mul(size), turn); }
        /** The sun stands behind it: its shadow comes over the caller before it does. */
        private void shade(Canvas c, double beat, double size) {
            double low = flight.floor() - anchor.at().y() + .06, faint = size * Math.clamp(1.25 + low / 14, .3, 1); V body = frame.local(flight.back(4.5)).add(SUN), wings = frame.local(flight.back(SHOULDERS + .8)).add(SUN);
            c.model(52, SHADE, new V(body.x(), low, body.z()), new V(1.5, 11, 1).mul(faint), flat(0)); c.model(53, SHADE, new V(wings.x(), low + .01, wings.z()), new V((11 - 1.6 * Math.abs(beat)) * faint, 3.2 * faint, 1), flat(0));
        }
        private void sounds(int age, boolean breathing, Canvas c) {
            if (age == 0) { c.sound(Layer.WARNING, "entity.ender_dragon.growl", .8f, .75f); c.sound(Layer.WARNING, "item.elytra.flying", .25f, .6f); }
            if (age > 0 && age % 17 == 0) c.sound(Layer.BODY, "entity.ender_dragon.flap", 1f, .6f);
            if (breathing && age % 6 == 0) c.sound(Layer.IMPACT, "entity.blaze.shoot", .8f, .5f);
        }
    }
    /** The wind of the wings, at the feet of the one who called it. */
    static final class Wind implements Effect {
        @Override public int duration() { return 18; }
        @Override public int sampleBudget() { return 30; }
        @Override public void frame(int age, Canvas c) { if (age % 3 == 0) for (int i = 0; i < 5; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.CLOUD, V.FORWARD, .35), new V(jitter(c.seed() + age, i) * 3.4, .25 + noise(c.seed(), age + i), -2.5 + noise(c.seed(), i + age * 3) * 3)); }
    }
    /** Every piece burns for itself, and the fire goes out where it began. Nothing on it is higher than a knee, so whoever stands in it can be seen. */
    static final class Strip extends TrackedEffect {
        private final Flyover flight; private final double width; private final int burns, flames;
        Strip(Anchor start, Flyover flight, double width, int burns, int flames, int ticks) { super(start, ticks, 6); this.flight = flight; this.width = width; this.burns = burns; this.flames = flames; }
        @Override public double extent() { return 32; }
        @Override public int sampleBudget() { return 60; }
        @Override protected void draw(int age, double closing, Canvas c) {
            Frame frame = Frame.facing(anchor.at(), anchor.direction(), 0);
            for (int i = 0; i < flight.fires.size(); i++) {
                Flyover.Fire fire = flight.fires.get(i); int old = flight.age() - fire.born(); double here = envelope(old, 3, burns, 9) * (1 - closing);
                if (here < .04) continue;
                V at = frame.local(fire.at()), way = frame.local(frame.origin().add(fire.way())), aside = V.UP.cross(way);
                c.model(i * 3, Look.sheet(old < 4 ? 0xC8FF9A2E : 0x90B83A10), at.add(new V(0, .04 + .002 * i, 0)), new V(width, Flyover.PIECE * 1.04, 1).mul(Math.min(1, here * 1.4)), Quat.look(V.UP, way));
                for (int k = 0; k < flames; k++) {
                    double lick = (.46 + .12 * Math.sin(age * .7 + i * 2 + k) + .7 * swell(span(old, 0, 7))) * here * (i == 0 ? .6 : 1);
                    c.model(i * 3 + 1 + k, FIRE, at.add(aside.mul((flames == 1 ? 0 : k == 0 ? -.27 : .27) * width + .3 * jitter(c.seed(), i * 2 + k))).add(way.mul(.7 * jitter(c.seed(), i * 2 + k + 50))).add(new V(0, lick / 2, 0)), new V(width * (flames == 1 ? .6 : .36), lick, width * .36), Quat.axis(V.UP, i * 1.7 + k));
                }
                if (old == 0) c.sound(Layer.IMPACT, "item.firecharge.use", .5f, .7f);
                if (age % 4 == i % 4) c.point(Layer.BODY, Paint.moving(ParticleKind.SMALL_FLAME, V.UP, .05), at.add(aside.mul(width * .45 * jitter(c.seed() + age, i))).add(new V(0, .3, 0)));
            }
        }
    }
}
