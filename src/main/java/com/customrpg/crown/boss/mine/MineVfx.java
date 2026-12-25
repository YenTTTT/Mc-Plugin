package com.customrpg.crown.boss.mine;

import com.customrpg.crown.boss.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.ArrayList;
import java.util.List;

import static com.customrpg.crown.boss.mine.MineParts.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Everything one sees and hears of the bell ringer. */
final class MineVfx {
    private MineVfx() {}
    private static final V X = new V(1, 0, 0);
    private static final int AMBER = 0xE0803A, SAFE = 0x58D68D, CYAN = 0x5FD3D3;

    /** One of the three old bells under the rim of the great one. */
    static final class Old {
        double angle, aside;
        boolean cracked;
        long hit = -1000, split;
        Old(double angle) { this.angle = angle; }
        void crack(long now) { cracked = true; hit = split = now; }
    }
    /** What he has with him and around him at the moment. The fight changes it, the picture follows. */
    static final class Kit {
        final List<Old> bells = new ArrayList<>();
        final Figure figure = new Figure(CLOTHES);
        final Motion arm;
        boolean head, pick, dizzy, loose, inviting, slipping;
        /** How far his head swings, 1 right after a stroke. */
        double swing;
        Kit(Motion arm) { this.arm = arm; }
    }
    /** His clothes, the bell he has for a head, and the pickaxe. */
    static final class Gear extends TrackedEffect {
        private final Kit kit;
        private final double floor;
        private V before;
        private double held;
        Gear(Anchor anchor, Kit kit, double floor) { super(anchor, VfxRuntime.MAX_DURATION, 2); this.kit = kit; this.floor = floor; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            V at = anchor.at();
            double moved = before == null ? 0 : Math.min(.5, Math.hypot(at.x() - before.x(), at.z() - before.z()));
            before = at;
            var pose = kit.arm.pose();
            var figure = kit.figure;
            // The left hand helps with the shaft, and holds the head when that hurts.
            boolean both = kit.pick && !kit.dizzy && pose.at().sub(IDLE.at()).length() > .25 && pose.at().x() > -1.2;
            held += ((both ? 1 : 0) - held) * .3;
            V free = kit.dizzy ? figure.neck().add(figure.torso().rotate(new V(.55, .45, .2))) : figure.chest(new V(.95, -.1, .25));
            figure.draw(c, 0, age, moved, at.y() - floor, pose.at(), free.lerp(pose.at().add(pose.way().mul(.75)), held));
            if (kit.pick) pick(c, 20, pose, 1);
            if (!kit.head) return;
            kit.swing *= .955;
            double ring = Math.sin(age * .55) * .42 * kit.swing, shiver = kit.dizzy ? Math.sin(age * 1.7) * .05 : 0;
            Quat turn = figure.torso().mul(Quat.axis(V.FORWARD, ring + shiver)).mul(Quat.axis(X, .06 + ring * .4));
            bell(c, 30, figure.neck().add(turn.rotate(new V(0, BELL * 1.12 - .08, 0))), turn, 1.12, SHINE, GOLD, LAMP, 1);
            if (kit.slipping) BossVfx.beckon(c, 40, figure.neck().add(new V(0, .6, 0)), 1.2, 1, age);
            if (kit.dizzy && age % 4 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.NOTE), figure.neck().add(VfxMath.polar(.9, age * .7, .9)));
            if (kit.swing > .8 && age % 2 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), figure.neck().add(VfxMath.polar(.8, age * 2, .5)));
            if (moved > .03 && age % 11 == 0) c.sound(Layer.BODY, "block.chain.step", .5f, .6f);
        }
    }
    /** Three old bells on long chains. A cracked one glows pale: that is where it will be quiet. */
    static final class Bells extends TrackedEffect {
        static final double HEIGHT = 4.35, SIZE = 1.55, RIM = 8;
        private final Kit kit;
        Bells(Anchor anchor, Kit kit) { super(anchor, VfxRuntime.MAX_DURATION, 2); this.kit = kit; }
        @Override public int modelBudget() { return 64; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            long now = kit.arm.clock();
            for (int i = 0; i < kit.bells.size(); i++) {
                Old old = kit.bells.get(i);
                double since = now - old.hit, swing = Math.exp(-since / 34) * Math.sin(since * .33) * .5 + old.aside + (kit.loose ? Math.sin(age * .07 + i) * .07 : 0);
                hanging(c, i * 20, VfxMath.polar(MineFight.HANGING, old.angle, 0), old.angle, 0, swing, old.cracked ? out(span(now - old.split, 0, 9)) : 0, out(span(age, i * 6, 16 + i * 6)));
                V at = VfxMath.polar(MineFight.HANGING, old.angle, HEIGHT - SIZE * BELL);
                if (kit.inviting && !old.cracked) BossVfx.beckon(c, i * 20 + 14, at, 1.15, 1, age);
                if (old.cracked && age % 6 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SCULK_SOUL, new V(0, -1, 0), .03), at);
                if (kit.loose && age % 24 == i * 8) c.soundAt(Layer.BODY, at, "block.chain.step", .5f, .5f);
            }
        }
    }
    /** 12 slots. A bell under the rim of the great one, swinging to and from the middle. Drawn up it hangs close to the rim. */
    private static void hanging(Canvas c, int slot, V place, double angle, double drawn, double swing, double crack, double size) {
        Quat turn = Quat.axis(V.UP, angle + Math.PI).mul(Quat.axis(X, swing));
        V rim = place.add(new V(0, Bells.RIM, 0)), top = rim.add(turn.rotate(new V(0, (Bells.HEIGHT - Bells.RIM) * size * (1 - drawn), 0)));
        bell(c, slot, top, turn, Bells.SIZE * size, COPPER, LIP, PALE, crack);
        chain(c, slot + 10, rim, top, 2, 0, 1.1);
    }

    // ---- entrance

    /** Clothes lie on the floor. A bell comes down from the dark, finds the collar, and they stand up with it. */
    record Arrival() implements Effect {
        static final int HEAD = 28, STAND = 34, PICK = 48, TICKS = 66;
        private static final V COLLAR = new V(0, 1.1, 1.55);
        @Override public int duration() { return TICKS; }
        @Override public void frame(int age, Canvas c) {
            if (age < HEAD) {
                double fall = in(span(age, 8, 20)), hop = span(age, 20, HEAD);
                V at = age < 20 ? new V(.9, 8 - 6.7 * fall, 2.3) : new V(.9, 1.3, 2.3).lerp(COLLAR.add(new V(0, 1, 0)), hop).add(new V(0, swell(hop) * 1.3, 0));
                bell(c, 0, at, Quat.axis(V.FORWARD, Math.sin(age * .4) * .3 * (1 - hop)), 1.12, SHINE, GOLD, LAMP, 1);
                if (age < 20) chain(c, 12, new V(.9, 9, 2.3), at, 3, 0, .7);
            }
            if (age >= PICK - 14 && age < PICK) {
                double q = span(age, PICK - 14, PICK);
                var flying = Motion.pose(new V(-4.5, 3, -1).lerp(SAGGING.at(), smooth(q)).add(new V(0, swell(q), 0)), VfxMath.rotate(V.UP, V.FORWARD, q * 13), V.FORWARD);
                pick(c, 20, flying, 1);
            }
            if (age == 2) c.sound(Layer.BODY, "block.chain.fall", .8f, .5f);
            if (age == 20) { c.soundAt(Layer.IMPACT, new V(.9, 0, 2.3), "block.bell.use", 1, .7f); plume(c, new V(.9, .1, 2.3), 14, .2); }
            if (age == HEAD) { c.sound(Layer.IMPACT, "block.bell.use", 1, .5f); c.sound(Layer.IMPACT, "item.armor.equip_leather", 1, .6f); burst(c, Layer.IMPACT, ParticleKind.WAX_ON, COLLAR, 18, .3); }
            if (age == PICK - 12) c.sound(Layer.BODY, "item.trident.return", .7f, .6f);
            if (age == PICK) c.sound(Layer.IMPACT, "item.armor.equip_gold", 1, .6f);
            if (age == PICK + 12) { c.soundAt(Layer.IMPACT, new V(0, 0, 2.4), "block.deepslate.break", 1, .5f); c.sound(Layer.IMPACT, "block.bell.resonate", .8f, .6f); plume(c, new V(0, .1, 2.6), 20, .26); }
            if (age >= PICK + 12) debris(c, 30, ROCK, 8, new V(0, .2, 2.6), .14, .32, age - PICK - 12, .3 * (1 - span(age, TICKS - 6, TICKS)) + .01);
        }
    }
    private static void plume(Canvas c, V at, int count, double speed) {
        for (int i = 0; i < count; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, Math.PI * 2 * i / count, .25), speed), at);
    }

    // ---- ordinary work

    record Swing(int windup, double range, double degrees) implements Effect {
        @Override public int duration() { return windup + 11; }
        @Override public void frame(int age, Canvas c) {
            if (age == 2) c.sound(Layer.BODY, "item.armor.equip_leather", 1, .5f);
            if (age == windup - 3) c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .5f);
            if (age == windup) c.sound(Layer.IMPACT, "item.mace.smash_air", .8f, .6f);
            double cut = out(span(age, windup - 3, windup + 2)), fade = 1 - span(age, windup + 3, windup + 11);
            if (cut <= 0 || fade <= 0) return;
            double wide = degrees * cut, middle = Math.toRadians(-degrees / 2 + wide / 2);
            for (int i = 0; i < 2; i++)
                crescent(c, i * 8, i == 0 ? SOUND : GOLD, new V(0, 1.5 - i * .14, 0), new V(0, 1, 0), VfxMath.polar(1, middle - i * .1, 0), range * (.93 - i * .1), wide * (1 - i * .2), 8, (.9 - i * .6) * fade);
            if (age < windup + 3) for (int i = 0; i < 7; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.CRIT), VfxMath.polar(range * .9, Math.toRadians(-degrees / 2) + Math.toRadians(wide) * i / 6, 1.4));
        }
    }
    /** It walks with the one he has chosen and stops where the blow will land. */
    static final class Mark extends TrackedEffect {
        private final int windup, land;
        private final double radius;
        Mark(Anchor anchor, int windup, int land, double radius) { super(anchor, windup + land + 2, 2); this.windup = windup; this.land = land; this.radius = radius; }
        @Override public double extent() { return 30; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            double grow = out(span(age, 0, 8)), tight = span(age, 0, windup), strike = in(span(age, windup + land - 8, windup + land));
            if (age < windup) for (int i = 0; i < 6; i++) {
                // Six strokes around the feet that close in: the place is still following.
                double a = i * Math.PI / 3 + age * .05, r = radius * (1.35 - .35 * tight) * grow;
                c.model(i, Look.sheet((int) (110 + 130 * tight) << 24 | AMBER), VfxMath.polar(r, a, .09), new V(r * .62, .2, 1), Quat.axis(V.UP, a).mul(Quat.axis(X, -Math.PI / 2)));
            }
            double bob = 3 + Math.sin(age * .3) * .12 - strike * 2.4;
            pick(c, 10, Motion.pose(new V(0, bob + 1.1, 0), new V(0, -1, 0), VfxMath.polar(1, age * .13, 0)), .62 * grow);
            if (age % Math.max(3, 9 - (int) (6 * tight)) == 0 && age < windup) c.sound(Layer.BODY, "block.note_block.cow_bell", .8f, .6f + (float) tight * .5f);
            if (age == windup) c.sound(Layer.IMPACT, "block.chain.hit", 1, .5f);
        }
    }
    /** The pickaxe comes down and the floor opens toward the rim. */
    record Blow(int strike, double radius) implements Effect {
        @Override public int duration() { return strike + 24; }
        @Override public void frame(int age, Canvas c) {
            if (age == strike - 12) c.sound(Layer.BODY, "entity.ravager.step", .9f, .5f);
            if (age < strike) return;
            int t = age - strike;
            double out = out(span(t, -1, 4)), gone = in(span(t, 12, 24));
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12 + jitter(7, i) * .16, reach = radius * (i % 2 == 0 ? .86 : .5) * out, size = (1 + .35 * noise(7, i)) * (1 - gone);
                if (size > .04) c.model(i, i % 4 == 0 ? GOLD : ROCK, VfxMath.polar(reach, a, .12 - gone * .3), new V(size * .9, .34 * size, size * .75), Quat.axis(V.UP, a).mul(Quat.axis(X, -.75 * out + jitter(3, i) * .15)));
            }
            debris(c, 14, ROCK, 8, new V(0, .2, 0), .2, .42, t, .28 * (1 - gone) + .01);
            if (t > 0) return;
            plume(c, new V(0, .1, 0), 24, .32);
            c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1, .7f);
            c.sound(Layer.IMPACT, "block.deepslate.break", 1, .5f);
        }
    }
    /** The old bell has a crack, and its echo goes through his head. */
    record Echo(V from, V to) implements Effect {
        @Override public int duration() { return 34; }
        @Override public void frame(int age, Canvas c) {
            V way = to.sub(from);
            for (int i = 0; i < 3; i++) {
                double q = span(age, 3 + i * 5, 17 + i * 5);
                if (q > 0 && q < 1) ring(c, i * 8, i == 1 ? PALE : SOUND, from.lerp(to, smooth(q)), way, 1.3 - .7 * q, 8, .1, age * .1 + i);
            }
            debris(c, 30, COPPER, 8, from.sub(new V(0, .8, 0)), .14, .16, age, .24 * (1 - span(age, 14, 30)) + .01);
            if (age == 0) {
                c.soundAt(Layer.IMPACT, from, "block.bell.use", 1, .5f);
                c.soundAt(Layer.IMPACT, from, "block.copper.break", 1, .5f);
                burst(c, Layer.IMPACT, ParticleKind.CRIT, from.sub(new V(0, .8, 0)), 22, .5);
                c.shake(10);
            }
            if (age == 17 || age == 22 || age == 27) c.soundAt(Layer.IMPACT, to, "block.bell.resonate", 1, age == 17 ? 1.2f : age == 22 ? 1 : .8f);
        }
    }
    /** Somebody has pushed his hand. The pickaxe finds his head after all. */
    record Slip() implements Effect {
        @Override public int duration() { return 16; }
        @Override public void frame(int age, Canvas c) {
            double q = out(span(age, 0, 14));
            for (int i = 0; i < 2; i++) ring(c, i * 8, i == 0 ? SOUND : PALE, new V(0, 3, 0), new V(1, .5 * i, 0), .6 + q * (1.2 + i * .5), 8, .12 * (1 - q) + .01, i);
            if (age > 0) return;
            c.sound(Layer.IMPACT, "block.bell.use", 1, 1.1f);
            c.sound(Layer.IMPACT, "block.anvil.land", .5f, 1.2f);
            burst(c, Layer.IMPACT, ParticleKind.CRIT, new V(-.5, 3.3, 0), 16, .4);
        }
    }
    record Stomp(int strike) implements Effect {
        @Override public int duration() { return strike + 22; }
        @Override public void frame(int age, Canvas c) {
            if (age < strike) return;
            debris(c, 0, ROCK, 8, new V(0, .1, 0), .13, .3, age - strike, .26 * (1 - span(age, strike + 10, strike + 22)) + .01);
            if (age > strike) return;
            c.sound(Layer.IMPACT, "item.mace.smash_ground", 1, .6f);
            c.sound(Layer.IMPACT, "entity.warden.dig", .6f, 1.4f);
            plume(c, V.ZERO, 14, .2);
        }
    }
    /** A shadow on the floor grows while the rock above it falls. */
    record Rock(int strike, double radius) implements Effect {
        @Override public int duration() { return strike + 14; }
        @Override public void frame(int age, Canvas c) {
            double near = span(age, 0, strike), fade = 1 - span(age, strike, strike + 4);
            for (int i = 0; i < 2; i++) if (fade > .05) {
                double wide = radius * 1.55 * out(span(age, -1, 5));
                mark(c, i, (int) ((70 + 80 * near) * fade) << 24 | AMBER, new V(0, .05 + i * .01, 0), wide, i * Math.PI / 4);
                mark(c, 2 + i, (int) ((60 + 130 * near) * fade) << 24, new V(0, .08 + i * .01, 0), Math.max(.1, wide * near), i * Math.PI / 4 + .2);
            }
            if (age < strike) {
                double high = 9.5 * (1 - in(near)) + .6;
                c.model(4, ROCK, new V(0, high, 0), 1.3, Quat.axis(scatter(c.seed(), 1), age * .12));
                c.model(5, IRON, new V(.35, high + .4, .2), .85, Quat.axis(scatter(c.seed(), 2), age * .12));
                if (age == 2) c.sound(Layer.BODY, "block.pointed_dripstone.fall", .8f, .6f);
                return;
            }
            debris(c, 6, ROCK, 5, new V(0, .3, 0), .17, .3, age - strike, .5 * (1 - span(age, strike + 6, strike + 14)) + .01);
            if (age == strike) { c.sound(Layer.IMPACT, "block.deepslate.break", 1, .6f); plume(c, new V(0, .1, 0), 10, .2); }
        }
    }
    /** Boards rattle and fly off. A lamp comes up, and somebody under it. */
    record Shaft(int strike) implements Effect {
        @Override public int duration() { return strike + 18; }
        @Override public void frame(int age, Canvas c) {
            double shake = span(age, 0, strike), open = out(span(age, strike - 3, strike + 6)), gone = 1 - in(span(age, strike + 8, strike + 18));
            for (int i = 0; i < 4; i++) {
                double side = i < 2 ? -1 : 1, x = (i % 2 == 0 ? .28 : .84) * side;
                V at = new V(x * (1 + open * 1.1), .1 + Math.abs(Math.sin(age * .8 + i)) * .12 * shake * (1 - open) + swell(open) * .8, jitter(3, i) * .1);
                c.model(i, PLANK, at, new V(.52, .12, 2).mul(Math.max(.02, gone * out(span(age, 0, 6)))), Quat.axis(V.FORWARD, -side * open * 2.4));
            }
            mark(c, 5, (int) (230 * open * gone) << 24, new V(0, .04, 0), 1.9, 0);
            double lift = out(span(age, strike - 6, strike + 4));
            if (lift > 0) c.model(6, Look.block("lantern"), new V(0, -.3 + lift * 2.6, .2), .7 * gone + .01, Quat.axis(V.UP, age * .2));
            if (age % 7 == 1 && age < strike) c.sound(Layer.BODY, "block.deepslate.hit", .9f, .6f);
            if (age == strike - 2) { c.sound(Layer.IMPACT, "block.wooden_trapdoor.open", 1, .5f); plume(c, new V(0, .1, 0), 12, .16); }
        }
    }

    // ---- counting

    /**
     * One stroke: a ring of sound that leaves the middle and has two silent lanes, opposite each other. The picture and
     * the blow use the same numbers. Places are local to the middle of the arena.
     */
    record Wave(double gap, double end) {
        private static final double START = 1, SPEED = .3, THICK = 1.1, HALF = .95, SPREAD = .2;
        int ticks() { return (int) Math.ceil((end - START) / SPEED); }
        double radius(double t) { return START + SPEED * t; }
        /** Half the width of a lane at a distance along it. */
        static double half(double along) { return HALF + SPREAD * along; }
        boolean covers(double x, double z, double t) {
            double far = Math.abs(Math.hypot(x, z) - radius(t));
            double along = Math.abs(x * Math.sin(gap) + z * Math.cos(gap)), across = Math.abs(x * Math.cos(gap) - z * Math.sin(gap));
            return far <= THICK / 2 && across > half(along);
        }
        /** Angle between the middle of a lane and the end of the wall beside it. */
        static double edge(double radius) { return Math.min(Math.PI / 2, Math.atan(SPREAD) + Math.asin(Math.min(1, HALF / (radius * Math.hypot(1, SPREAD))))); }
    }
    record Ringing(Wave wave, int lead) implements Effect {
        private static final int PIECES = 6;
        @Override public int duration() { return lead + wave.ticks() + 4; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            int t = age - lead;
            double in = out(span(age, 0, 8)), gone = 1 - span(t, wave.ticks() - 8, wave.ticks() + 4), front = t < 0 ? 0 : wave.radius(t);
            for (int i = 0; i < 2; i++) {
                // A lane: two green edges, and light on the floor between them that the wave eats up.
                double a = wave.gap + i * Math.PI, from = Math.max(1, front), to = 1 + (wave.end - 2) * in;
                V along = VfxMath.polar(1, a, 0), side = new V(along.z(), 0, -along.x());
                if (gone > .05 && to - from > .3) for (int j = -1; j < 2; j += 2) {
                    V near = along.mul(from).add(side.mul(j * Wave.half(from))), far = along.mul(to).add(side.mul(j * Wave.half(to)));
                    c.beam(40 + i * 4 + (j + 1) / 2, GREEN, near.add(new V(0, .06, 0)), far.add(new V(0, .06, 0)), .09 * gone);
                    double half = (from + to) / 2 + j * (to - from) / 4;
                    c.model(42 + i * 4 + (j + 1) / 2, Look.sheet((int) (75 * gone * in) << 24 | SAFE), along.mul(half).add(new V(0, .05, 0)), new V(Wave.half(j < 0 ? from : (from + to) / 2) * 2, (to - from) / 2, 1), Quat.look(V.UP, along));
                }
                if (t < 0 || gone < .05) continue;
                double edge = Wave.edge(front), span = (Math.PI - edge * 2) / PIECES, high = (1.1 + .25 * Math.sin(t * .6)) * gone * out(span(t, -1, 5));
                for (int j = 0; j < PIECES; j++) {
                    double b = a + edge + span * (j + .5), wide = 2 * front * Math.tan(span / 2) + .1;
                    if (wide < .15) continue;
                    c.model(i * 16 + j, SOUND, VfxMath.polar(front, b, high / 2), new V(wide, high, .22), Quat.axis(V.UP, b));
                    c.model(i * 16 + 8 + j, BRASS, VfxMath.polar(front, b, .09), new V(wide, .14 * gone, Wave.THICK * .75), Quat.axis(V.UP, b));
                }
            }
            if (age == 1) c.sound(Layer.BODY, "block.note_block.chime", .7f, .7f);
            if (t == 0) {
                c.sound(Layer.IMPACT, "block.bell.use", 1, .6f);
                c.sound(Layer.IMPACT, "block.bell.resonate", .6f, .7f);
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, AMBER), new V(0, 3.4, 0));
                VfxShapes.wave(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, .3, 0), 18, .5);
            }
        }
    }
    /** Thirteen lamps in a circle light up one after the other. Then the great bell rings, and only under a cracked one it is quiet. */
    record Thirteen(int strike, double radius, List<V> refuges, double room) implements Effect {
        private static final int LAMPS = 13;
        @Override public int duration() { return strike + 20; }
        @Override public int modelBudget() { return 64; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            double gone = 1 - in(span(age, strike + 6, strike + 20));
            int t = age - strike;
            for (int i = 0; i < LAMPS; i++) {
                double lit = span(age, (strike - 10.0) * i / LAMPS, (strike - 10.0) * i / LAMPS + 4), size = out(span(age, 0, 10)) * gone;
                if (size > .03) c.model(i, lit > 0 ? LAMP : IRON, VfxMath.polar(2.9, Math.PI * 2 * i / LAMPS, .25 + .25 * lit), new V(.3, .3 + .5 * lit, .3).mul(size * (1 + .5 * swell(lit))), Quat.axis(V.UP, Math.PI * 2 * i / LAMPS));
            }
            if (age % 3 == 0 && t < 0) for (int i = 0; i < 8; i++) c.point(Layer.WARNING, Paint.dust(AMBER, 1.6f), VfxMath.polar(radius * Math.sqrt(noise(c.seed(), age * 9 + i)), noise(c.seed(), age * 9 + i + 5000) * Math.PI * 2, .15));
            // The floor hums: a ring runs outward, faster every time.
            double beat = t < 0 ? Math.pow(span(age, 0, strike), 1.7) * 6 % 1 : 0, r = t < 0 ? 1.5 + beat * (radius - 1.5) : 1.5 + radius * 1.1 * out(span(t, 0, 10)), strength = t < 0 ? (.35 + .65 * span(age, 0, strike)) * (1 - beat * .5) : 1 - span(t, 4, 12);
            if (strength > .03) for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                V at = VfxMath.polar(r, a, t < 0 ? .08 : .7);
                if (t >= 0) c.model(16 + i, SOUND, at, new V(r * .4, 1.5 * strength, .3), Quat.axis(V.UP, a));
                else c.model(16 + i, Look.sheet((int) (200 * strength) << 24 | AMBER), at, new V(r * .4, .5, 1), Quat.axis(V.UP, a).mul(Quat.axis(X, -Math.PI / 2)));
            }
            for (int i = 0; i < refuges.size(); i++) {
                V at = refuges.get(i);
                for (int j = 0; j < 6; j++) {
                    double a = j * Math.PI / 3 + Math.PI / 6;
                    c.beam(34 + i * 8 + j, GREEN, at.add(VfxMath.polar(room, a, .08)), at.add(VfxMath.polar(room, a + Math.PI / 3, .08)), .13 * gone + .01);
                }
                mark(c, 40 + i * 8, (int) (105 * gone) << 24 | SAFE, at.add(new V(0, .06, 0)), room * 1.6, 0);
                if (age % 2 == 0 && t < 4) c.point(Layer.WARNING, Paint.moving(ParticleKind.GROWTH, V.UP, .05), at.add(VfxMath.polar(room * .9, age, .4)));
            }
            for (int i = 0; i < LAMPS; i++) if (age == (int) ((strike - 10.0) * i / LAMPS)) c.sound(Layer.BODY, "block.note_block.bell", 1, .5f + i * .06f);
            if (age == 4) c.sound(Layer.BODY, "block.beacon.ambient", 1, .5f);
            if (t != 0) return;
            c.sound(Layer.IMPACT, "block.bell.use", 1, .5f);
            c.sound(Layer.IMPACT, "entity.warden.sonic_boom", .7f, .6f);
            c.sound(Layer.IMPACT, "block.bell.resonate", 1, .5f);
            c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xFFD9A0), new V(0, 5, 0));
            for (int i = 0; i < 20; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .2), VfxMath.polar(radius * noise(5, i), i * 2.4, .2));
            c.shake(14);
        }
    }

    // ---- changes

    /** Three knocks with the pickaxe. Then three from below, all around. */
    record Knocks(double radius) implements Effect {
        static final int TICKS = 54;
        @Override public int duration() { return TICKS; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 3; i++) {
                int mine = age - 10 - i * 10, theirs = age - 36 - i * 5;
                if (mine == 0) { c.sound(Layer.IMPACT, "item.mace.smash_ground", 1, .6f); c.sound(Layer.IMPACT, "block.bell.use", .5f, .6f + i * .1f); plume(c, V.ZERO, 12, .18); }
                if (mine >= 0 && mine < 9) debris(c, i * 5, ROCK, 5, new V(0, .1, 0), .13, .26, mine, .24);
                if (theirs == 0) c.sound(Layer.IMPACT, "block.deepslate.hit", 1, .5f);
                if (theirs >= 0 && theirs < 8) for (int j = 0; j < 5; j++) {
                    double a = j * Math.PI * 2 / 5 + i;
                    c.model(20 + i * 5 + j, ROCK, VfxMath.polar(radius * .55, a, .1 + swell(span(theirs, 0, 8)) * .35), new V(.8, .25, .8), Quat.axis(VfxMath.polar(1, a, 0), jitter(4, j) * .3));
                }
            }
        }
    }
    /** He strikes the great bell from below. Its rim turns, and the old bells go with it. */
    record Loose() implements Effect {
        static final int TICKS = 44;
        @Override public int duration() { return TICKS; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            int t = age - 20;
            if (t < 0) return;
            double gone = 1 - span(t, 12, 24), r = MineFight.HANGING + .3;
            for (int i = 0; i < 18; i++) if (gone > .05) {
                double a = i * Math.PI / 9 + t * .03;
                c.model(i, i % 2 == 0 ? GOLD : BRASS, VfxMath.polar(r, a, Bells.RIM - .1), new V(r * .36, .22 * gone, .3 * gone), Quat.axis(V.UP, a));
            }
            if (t == 0) { c.sound(Layer.IMPACT, "block.bell.use", 1, .5f); c.sound(Layer.IMPACT, "block.copper.break", 1, .5f); c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xFFD9A0), new V(0, 5, 0)); c.shake(12); }
            if (t == 6 || t == 14) c.sound(Layer.IMPACT, "block.grindstone.use", 1, .5f);
            if (t % 5 == 1) c.sound(Layer.BODY, "block.chain.break", .7f, .5f);
        }
    }

    // ---- the end

    /** He lets go of the pickaxe. The bell rolls off his shoulders and rocks on the floor until it is quiet. */
    static final class Silence implements Effect {
        static final int TICKS = 96;
        private static final V LANDING = new V(0, BELL * 1.12 + .1, 1.5);
        private final List<V> hanging;
        private final Figure figure = new Figure(CLOTHES);
        private V collar = new V(0, 3, 0);
        Silence(List<V> hanging) { this.hanging = hanging; figure.kneel = 2; }
        @Override public int duration() { return TICKS; }
        @Override public int modelBudget() { return 64; }
        @Override public double extent() { return 30; }
        @Override public void frame(int age, Canvas c) {
            double size = 1 - in(span(age, TICKS - 9, TICKS));
            if (age == 26) figure.bow = 1.15;
            double slip = in(span(age, 4, 18));
            if (size > .5) figure.draw(c, 0, age, 0, 0, SAGGING.at().lerp(new V(-.75, .5, .7), slip), new V(.75, .6, .7));
            var lying = Motion.pose(new V(-1.5, .12, .9), new V(-.5, .02, 1), new V(1, 0, .5));
            pick(c, 20, SAGGING.blend(lying, slip), size);
            if (age < 24) collar = figure.neck().add(new V(0, BELL * 1.12 - .08, 0));
            double fall = span(age, 24, 34), rock = age < 34 ? 0 : Math.sin((age - 34) * .5) * .38 * Math.exp(-(age - 34) / 13.0);
            for (int i = 0; i < 3; i++) { int knock = age - Answer.FIRST - i * Answer.PAUSE; if (knock >= 0 && knock < 5) rock += (i % 2 == 0 ? .12 : -.12) * swell(knock / 5.0); }
            V at = collar.lerp(LANDING, in(fall)).add(new V(0, swell(fall) * .4, 0));
            bell(c, 30, at, Quat.axis(X, fall * .9 * (1 - fall) * 2).mul(Quat.axis(V.FORWARD, rock)), 1.12 * size, SHINE, GOLD, LAMP, 1 - span(age, 50, 60) * .99);
            for (int i = 0; i < hanging.size(); i++) {
                V place = hanging.get(i);
                hanging(c, 100 + i * 20, place, Math.atan2(place.x(), place.z()), .8 * smooth(span(age, 2, 30)), Math.sin(age * .2 + i) * .22 * Math.exp(-age / 30.0), 0, Math.max(.04, size));
            }
            if (age < 30 && age % 6 == 3) c.sound(Layer.BODY, "block.chain.step", .6f, .5f);
            if (age == 8) c.soundAt(Layer.IMPACT, new V(-1.5, 0, 1), "block.chain.fall", 1, .6f);
            if (age == 14) c.sound(Layer.IMPACT, "item.armor.equip_leather", 1, .5f);
            if (age == 34) { c.soundAt(Layer.IMPACT, LANDING, "block.bell.use", 1, .5f); plume(c, new V(0, .1, 1.5), 14, .14); }
            if (age == 41 || age == 47) c.soundAt(Layer.BODY, LANDING, "block.bell.use", age == 41 ? .5f : .25f, .55f);
            // The last wave is thin and harms nobody.
            double thin = span(age, 34, 60);
            if (thin > 0 && thin < 1) for (int i = 0; i < 20; i++) c.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), LANDING.add(VfxMath.polar(.8 + thin * 8, i * Math.PI / 10, -1)));
        }
    }
    /** Three knocks, from very far below. */
    record Answer() implements Effect {
        static final int FIRST = 62, PAUSE = 9;
        @Override public int duration() { return Silence.TICKS; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 3; i++) if (age == FIRST + i * PAUSE) { c.sound(Layer.IMPACT, "entity.warden.heartbeat", 1, .5f); c.sound(Layer.IMPACT, "block.bell.use", .25f, .5f); }
            if (age < FIRST) return;
            double beat = span((age - FIRST) % PAUSE, 0, PAUSE), last = 1 - span(age, FIRST + PAUSE * 3, Silence.TICKS), glow = last * (age < FIRST + PAUSE * 3 ? .35 + .65 * (1 - beat) : 1), open = out(span(age, FIRST, FIRST + PAUSE * 2));
            for (int i = 0; i < 7; i++) {
                double a = i * Math.PI * 2 / 7 + jitter(5, i) * .3;
                V near = VfxMath.polar(.55, a, .05), mid = VfxMath.polar(1.5, a + jitter(6, i) * .3, .05), far = VfxMath.polar(2.4 + noise(7, i) * 1.4, a + jitter(8, i) * .35, .05);
                c.beam(i * 2, PALE, near, near.lerp(mid, open), .15 * glow + .01);
                if (open > .4) c.beam(i * 2 + 1, PALE, mid, mid.lerp(far, span(open, .4, 1)), .09 * glow + .01);
            }
            if (age % 2 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SCULK_SOUL, V.UP, .04), VfxMath.polar(2.2 * noise(2, age), age, .1));
            c.model(20, Look.sheet((int) (120 * glow) << 24 | CYAN), new V(0, .04, 0), 2.6, flat(.4));
        }
    }
}
