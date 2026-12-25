package com.customrpg.crown.boss.mill;

import com.customrpg.crown.boss.BossVfx;
import com.customrpg.crown.boss.Motion;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.crown.boss.mill.MillParts.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Everything one sees and hears of the scout captain. Local +z is where it looks. */
final class MillVfx {
    private MillVfx() {}
    private static final Look BARREL = Look.block("barrel[facing=up]"), PLANK = Look.block("spruce_planks"), ALE = Look.block("honey_block"), FOAM = Look.block("honeycomb_block"),
            CHIP = Look.block("cobblestone"), CRACK = Look.block("polished_andesite"), BLADE = Look.block("light_blue_stained_glass"), WHITE = Look.block("white_stained_glass");

    /** What the armour has with it at the moment. The fight changes it, the picture follows. */
    static final class Kit {
        boolean helmet, halberd, stone, running;
        final Motion arm;
        Kit(Motion arm) { this.arm = arm; }
    }
    /** Helmet, halberd and the stone on its back. */
    static final class Gear extends TrackedEffect {
        private final Kit kit;
        private int bareSince = -1;
        Gear(Anchor anchor, Kit kit) { super(anchor, VfxRuntime.MAX_DURATION, 2); this.kit = kit; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            double breath = Math.sin(age * .12) * .025;
            var pose = kit.arm.pose();
            if (kit.halberd) halberd(c, 0, new Motion.Pose(pose.at().add(new V(0, breath, 0)), pose.way(), pose.face()), 1.12);
            if (kit.helmet) { helmet(c, 8, NECK.add(new V(0, breath * 1.4, 0)), Quat.axis(X, .08), 1.12, age % 90 < 3 ? .2 : 1); bareSince = -1; }
            else if (kit.halberd) {
                // Nothing looks out of the collar: cold light in an empty armour.
                if (bareSince < 0) bareSince = age;
                for (int i = 0; i < 3; i++) {
                    double tall = (.2 + .22 * noise(c.seed(), (age / 3) * 3 + i)) * out(span(age, bareSince, bareSince + 10));
                    column(c, 16 + i, i == 0 ? EYE : BLADE, VfxMath.polar(.1 * i, i * 2.4, 1.92), new V(jitter(5, i + age / 4) * .25, 1, jitter(9, i + age / 4) * .25), tall + .05, .17 - i * .03, age * .2 + i);
                }
                if (age % 4 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .04), new V(0, 2.1, 0));
            }
            if (kit.stone) millstone(c, 20, BACK.add(new V(0, breath, 0)), new V(0, .12, 1), .4, 1);
            if (kit.running && age % 2 == 0) {
                c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .06), new V(jitter(3, age) * .4, .1, -.3));
                c.point(Layer.BODY, Paint.of(ParticleKind.SOUL_FLAME), pose.at().add(pose.way().mul(1.9)));
            }
        }
    }

    // ---- entrance

    /** Pieces of armour on the cellar floor stand up one after the other. Its stone comes last, from above. */
    record Arrival() implements Effect {
        static final int BOOTS = 16, LEGS = 20, CHEST = 24, HALBERD = 34, HELMET = 46, STONE = 56, TICKS = 64;
        private static final V LYING = new V(1.5, .36, 1.6);
        @Override public int duration() { return TICKS; }
        @Override public void frame(int age, Canvas c) {
            if (age < HALBERD) {
                var floor = Motion.pose(new V(-1.1, .08, .9), new V(.75, 0, .66), new V(.66, 0, -.75));
                double up = smooth(span(age, HALBERD - 9, HALBERD));
                var pose = floor.blend(IDLE, up);
                halberd(c, 0, new Motion.Pose(pose.at().add(new V(0, swell(up) * .8, 0)), pose.way(), pose.face()), 1.12);
            }
            if (age < HELMET) {
                // It lies on its side, opens its eyes, rolls home and jumps.
                double roll = smooth(span(age, 24, 37)), jump = span(age, 37, HELMET);
                V at = LYING.lerp(new V(.35, .36, .5), roll).lerp(NECK, smooth(jump)).add(new V(0, swell(jump) * .9, 0));
                Quat turn = Quat.axis(V.FORWARD, (1 - roll) * -1.45 + roll * -Math.PI * 2).mul(Quat.axis(V.UP, .5 * (1 - jump)));
                helmet(c, 8, at, turn, 1.12, span(age, 6, 11));
            }
            if (age >= STONE - 9 && age < STONE) millstone(c, 16, new V(0, 1.45 + 5.5 * (1 - in(span(age, STONE - 9, STONE))), -.66), V.FORWARD, .4 + (STONE - age) * .2, 1);
            if (age < CHEST + 4) for (int i = 0; i < 6; i++) {
                // Rivets and rings gather where the body will be.
                double t = in(span(age, 8 + i * 2, 18 + i * 2));
                if (t > 0 && t < 1) c.model(24 + i, i % 2 == 0 ? IRON : DARK, VfxMath.polar(2.4 * (1 - t), i * 1.05 + t * 2, .15 + t * (.5 + i * .25)), .2, Quat.axis(scatter(4, i), age * .4));
            }
            if (age >= 8 && age < HELMET && age % 2 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .05), VfxMath.polar(.55, age * .8, .2 + (age - 8) * .05));
            if (age == 6) c.sound(Layer.IMPACT, "block.beacon.ambient", .7f, 1.7f);
            if (age == BOOTS || age == LEGS || age == CHEST) c.sound(Layer.IMPACT, "item.armor.equip_chain", 1, .6f + (age - BOOTS) * .03f);
            if (age == HALBERD) c.sound(Layer.IMPACT, "item.trident.return", .8f, .7f);
            if (age == 26) c.sound(Layer.BODY, "block.grindstone.use", .4f, 1.4f);
            if (age == HELMET) { c.sound(Layer.IMPACT, "item.armor.equip_netherite", 1, .8f); burst(c, Layer.IMPACT, ParticleKind.CRIT, NECK, 12, .3); }
            if (age == STONE - 20) c.sound(Layer.BODY, "block.chain.break", .9f, .5f);
            if (age == STONE) {
                c.sound(Layer.IMPACT, "block.anvil.land", .8f, .5f);
                c.sound(Layer.IMPACT, "entity.generic.explode", .5f, .6f);
                dust(c, new V(0, .1, 0), 22, .24);
            }
            if (age >= STONE) debris(c, 40, CHIP, 7, new V(0, .2, -.4), .12, .3, age - STONE, .2 * (1 - span(age, STONE + 4, TICKS)) + .01);
        }
    }

    // ---- attacks

    /** The halberd cuts from its right to its left. */
    record Sweep(int windup, double range, double degrees) implements Effect {
        @Override public int duration() { return windup + 11; }
        @Override public void frame(int age, Canvas c) {
            if (age == 2) c.sound(Layer.BODY, "block.grindstone.use", .5f, .6f);
            if (age == windup - 3) c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .5f);
            if (age == windup) c.sound(Layer.IMPACT, "item.trident.riptide_1", .6f, .6f);
            double cut = out(span(age, windup - 3, windup + 2)), fade = 1 - span(age, windup + 3, windup + 11);
            if (cut <= 0 || fade <= 0) return;
            double wide = degrees * cut, middle = Math.toRadians(-degrees / 2 + wide / 2);
            for (int i = 0; i < 3; i++)
                crescent(c, i * 8, i == 0 ? WHITE : BLADE, new V(0, 1.15 - i * .22, 0), new V(0, 1, .06 * i), VfxMath.polar(1, middle - i * .12, 0), range * (.94 - i * .2), wide * (1 - i * .16), 8, (.85 - i * .2) * fade);
            if (age < windup + 3) for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.CRIT), VfxMath.polar(range * .92, Math.toRadians(-degrees / 2) + Math.toRadians(wide) * i / 7, 1.1));
        }
    }
    /** It comes down. The floor breaks open toward the rim. */
    record Slam(int strike, double radius) implements Effect {
        @Override public int duration() { return strike + 24; }
        @Override public void frame(int age, Canvas c) {
            if (age == 3) c.sound(Layer.BODY, "item.armor.equip_chain", .8f, .5f);
            if (age == strike - 12) c.sound(Layer.BODY, "entity.ravager.step", .9f, .6f);
            if (age < strike) return;
            int t = age - strike;
            double out = out(span(t, -1, 4)), gone = in(span(t, 12, 24));
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12 + jitter(7, i) * .16, reach = radius * (i % 2 == 0 ? .86 : .52) * out, size = (.95 + .3 * noise(7, i)) * (1 - gone);
                if (size > .04) c.model(i, i % 3 == 0 ? CHIP : CRACK, VfxMath.polar(reach, a, .12 - gone * .3), new V(size * .9, .34 * size, size * .75), Quat.axis(V.UP, a).mul(Quat.axis(X, -.75 * out + jitter(3, i) * .15)));
            }
            debris(c, 14, CHIP, 9, new V(0, .2, 0), .2, .42, t, .26 * (1 - gone) + .01);
            if (t > 0) return;
            dust(c, new V(0, .1, 0), 26, .32);
            wave(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 18, .5);
            c.sound(Layer.IMPACT, "block.anvil.land", .7f, .5f);
            c.sound(Layer.IMPACT, "entity.iron_golem.damage", 1, .5f);
            c.sound(Layer.IMPACT, "block.deepslate.break", 1, .5f);
        }
    }
    /** Where the millstone is, for the picture and for the blow. Ticks count from the moment it is let go. */
    static final class Path {
        static final int OUT = 22, HOLD = 9, BACK_AGAIN = 14, STOW = 12;
        static final double START = 1.5, RADIUS = 1.15;
        static final int TICKS = OUT + HOLD + BACK_AGAIN;
        private Path() {}
        static double along(double t, double length) {
            if (t < OUT) { double q = span(t, 0, OUT); return START + (length - START) * (.6 * q + .4 * q * (2 - q)); }
            if (t < OUT + HOLD) return length - .18 * Math.abs(Math.sin((t - OUT) * 1.1)) * (1 - span(t, OUT, OUT + HOLD));
            return length - (length - START) * Math.pow(span(t, OUT + HOLD, TICKS), 1.6);
        }
    }
    /** Over the shoulder, onto the floor, spun up, let go, and pulled back by its chain. */
    static final class Rolling extends TrackedEffect {
        private final int windup;
        private final double length;
        Rolling(Anchor anchor, int windup, double length) { super(anchor, windup + Path.TICKS + Path.STOW + 12, 10); this.windup = windup; this.length = length; }
        @Override public double extent() { return 26; }
        @Override protected void draw(int age, double closing, Canvas c) {
            int t = age - windup, landed = windup * 2 / 5;
            if (t >= Path.TICKS + Path.STOW) return;
            V at, axis = X;
            double spin, size = 1 - in(Math.clamp(closing, 0, 1));
            if (age < landed) {
                double q = smooth(span(age, 2, landed));
                at = VfxMath.bezier(BACK, new V(1.5, 2.9, -.4), new V(1.1, 3, 1.2), new V(0, STONE_RADIUS, Path.START), q);
                axis = tip(V.FORWARD, X, q);
                spin = .4;
            } else if (t < 0) {
                // It stands and is spun faster and faster before it is let go.
                double q = span(age, landed, windup);
                at = new V(jitter(3, age) * .04 * q, STONE_RADIUS + swell(span(age, landed, landed + 5)) * .12, Path.START - .25 * q);
                spin = .4 - q * q * 14;
            } else if (t < Path.TICKS) {
                double way = Path.along(t, length);
                at = new V(0, STONE_RADIUS + Math.abs(Math.sin(t * .9)) * .06, way);
                spin = (way - Path.START) / STONE_RADIUS;
            } else {
                double q = smooth(span(t, Path.TICKS, Path.TICKS + Path.STOW));
                at = VfxMath.bezier(new V(0, STONE_RADIUS, Path.START), new V(1.1, 3, 1.2), new V(1.5, 2.9, -.4), BACK, q);
                axis = tip(X, V.FORWARD, q);
                spin = .4;
            }
            millstone(c, 0, at, axis, spin, size);
            if (age >= landed && t < Path.TICKS && size > .5) {
                double far = at.z();
                boolean tight = t >= Path.OUT - 2;
                chain(c, 10, new V(.5, 1.15, .45), at.add(new V(0, 0, -.2)), Math.clamp((int) Math.round(far * 1.1), 3, 14), tight ? .04 : Math.min(.8, far * .12), .55);
            }
            if (closing > 0) return;
            if (age == 2) c.sound(Layer.BODY, "block.chain.place", 1, .6f);
            if (age == landed) { c.soundAt(Layer.IMPACT, at, "block.anvil.land", .6f, .6f); dust(c, at.sub(new V(0, .8, 0)), 14, .16); }
            if (t < 0 && age > landed && age % 6 == 0) c.sound(Layer.BODY, "block.grindstone.use", .6f, .5f + .7f * (float) span(age, landed, windup));
            if (t < 0 && age > landed) for (int i = 0; i < 2; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.CRIT, new V(jitter(age, i) * .5, .6, -1), .4), at.sub(new V(0, .85, 0)));
            if (t == 0) { c.sound(Layer.IMPACT, "entity.ravager.attack", .8f, .6f); c.soundAt(Layer.IMPACT, at, "entity.iron_golem.attack", 1, .5f); }
            if (t > 0 && t < Path.TICKS && t % 5 == 0) c.soundAt(Layer.BODY, at, "entity.minecart.riding", .5f, .7f);
            if (t > 0 && t < Path.TICKS && (t < Path.OUT || t > Path.OUT + Path.HOLD)) for (int i = -1; i < 2; i += 2) c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .05), at.add(new V(i * .4, -.85, t < Path.OUT ? -.7 : .7)));
            if (t == Path.OUT) { c.soundAt(Layer.IMPACT, at, "block.chain.hit", 1, .5f); c.soundAt(Layer.IMPACT, at, "block.anvil.place", .7f, .7f); dust(c, at.sub(new V(0, .8, 0)), 12, .2); }
            if (t == Path.OUT + Path.HOLD) c.sound(Layer.IMPACT, "entity.fishing_bobber.retrieve", 1, .5f);
            if (t == Path.TICKS) c.sound(Layer.IMPACT, "item.shield.block", 1, .5f);
        }
    }
    /** Nobody caught it. It runs over its owner, stands on its edge for a moment and falls flat. */
    record RunOver(int ticks) implements Effect {
        @Override public int duration() { return ticks + 10; }
        @Override public void frame(int age, Canvas c) {
            double fly = span(age, 0, 14), fall = in(span(age, 20, 28)), home = smooth(span(age, ticks, ticks + 10));
            V rest = new V(1.7, .26 + (1 - fall) * .7, -.9);
            V at = new V(0, 1.5, .6).lerp(rest, out(fly)).add(new V(0, swell(fly) * 1.9, 0)).lerp(BACK, home).add(new V(0, swell(home) * 1.3, 0));
            millstone(c, 0, at, tip(tip(new V(1, .1, .2), V.UP, fall), V.FORWARD, home), fly * 9, 1);
            debris(c, 8, CHIP, 9, new V(0, 1.2, .3), .18, .34, age, .22 * (1 - span(age, 12, 22)) + .01);
            if (age == 0) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, 1.3, .3), 26, .6);
                c.sound(Layer.IMPACT, "block.anvil.land", 1, .7f);
                c.sound(Layer.IMPACT, "entity.zombie.break_wooden_door", .6f, .6f);
                c.sound(Layer.IMPACT, "item.shield.break", .8f, .5f);
            }
            if (age == 14 || age == 28) { dust(c, rest.sub(new V(0, .2, 0)), 12, .14); c.soundAt(Layer.IMPACT, rest, "block.deepslate.place", 1, age == 14 ? .6f : .5f); }
            if (age == ticks + 8) c.sound(Layer.IMPACT, "item.armor.equip_chain", .9f, .6f);
        }
    }
    /** Barrels hop from the racks along the walls and burst where they come down. Places are local to the effect. */
    record Barrels(List<V> racks, List<V> goals, int stomp, int strike, double radius) implements Effect {
        @Override public int duration() { return strike + 16; }
        @Override public double extent() { return 28; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < goals.size(); i++) {
                V from = racks.get(i), to = goals.get(i);
                if (age < strike) {
                    double q = span(age, stomp, strike), shake = age < stomp ? span(age, 0, stomp) : 0;
                    V at = from.lerp(to, q).add(new V(jitter(i, age) * .05 * shake, .55 + swell(q) * 2.9 + Math.abs(Math.sin(age * .9)) * .12 * shake, 0));
                    Quat turn = Quat.axis(to.sub(from).cross(V.UP), -q * 9 - i * .4 * q);
                    double grow = out(span(age, 0, 5)) * 1.1;
                    c.model(i * 6, BARREL, at, new V(.82, 1.02, .82).mul(grow), turn);
                    for (int j = -1; j < 2; j += 2) c.model(i * 6 + 2 + j, DARK, at.add(turn.rotate(new V(0, j * .3, 0))), new V(.9, .09, .9).mul(grow), turn);
                } else {
                    int t = age - strike;
                    debris(c, i * 6, i % 2 == 0 ? PLANK : BARREL, 5, to.add(new V(0, .3, 0)), .2, .3, t, .34 * (1 - span(t, 8, 16)) + .01);
                    if (t > 0) continue;
                    for (int j = 0; j < 14; j++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "honey_block"), to.add(VfxMath.polar(radius * noise(i, j), j * 1.7, .3)));
                    c.soundAt(Layer.IMPACT, to, "block.wood.break", 1, .6f);
                    c.soundAt(Layer.IMPACT, to, "block.honey_block.break", 1, .6f);
                }
            }
            if (age == stomp) { c.sound(Layer.IMPACT, "block.anvil.place", .7f, .5f); dust(c, new V(0, .1, 0), 10, .16); }
        }
    }
    /** Ale that has seen better years. It holds whoever walks through it. */
    record Puddle(double radius, int ticks) implements Effect {
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, Canvas c) {
            double grow = pop(span(age, 0, 7)) * (1 - in(span(age, ticks - 20, ticks)));
            if (grow < .03) return;
            for (int i = 0; i < 4; i++) {
                double size = radius * (i == 3 ? .95 : 1.46) * grow;
                c.model(i, i == 3 ? FOAM : ALE, new V(jitter(c.seed(), i) * .08, .03 + i * .01, jitter(c.seed(), i + 5) * .08), new V(size, .05, size), Quat.axis(V.UP, i * Math.PI / 6 + noise(c.seed(), 9)));
            }
            if (age % 9 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.WAX_ON), VfxMath.polar(radius * .7 * noise(c.seed(), age), age, .15));
            if (age % 40 == 5) c.sound(Layer.DECORATION, "block.bubble_column.bubble_pop", .4f, .6f);
        }
    }

    // ---- without a head

    /** The head comes off, hops twice and notices that it can fly. */
    record HeadOff(V goal) implements Effect {
        static final int TICKS = 40;
        @Override public int duration() { return TICKS; }
        @Override public void frame(int age, Canvas c) {
            double up = span(age, 4, 18), hop = span(age, 18, 27), lift = smooth(span(age, 29, TICKS));
            V first = new V(goal.x() * .7, .4, goal.z() * .7), second = new V(goal.x(), .4, goal.z());
            V at = NECK.lerp(first, up).add(new V(0, swell(up) * 1.5, 0));
            if (up >= 1) at = first.lerp(second, hop).add(new V(0, swell(hop) * .6, 0)).lerp(goal, lift);
            helmet(c, 0, at, Quat.axis(X, up * 7.5 + hop * 4.98 + .08).mul(Quat.axis(V.UP, lift * Math.PI * 2)), 1.12, age > 27 ? 1 : .4);
            if (age == 4) { c.sound(Layer.IMPACT, "item.shield.break", 1, .6f); burst(c, Layer.IMPACT, ParticleKind.SOUL, NECK, 18, .3); }
            if (age == 18 || age == 27) { c.soundAt(Layer.IMPACT, at, "block.anvil.place", .7f, age == 18 ? 1.3f : 1.6f); burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 6, .2); }
            if (age == 30) c.soundAt(Layer.BODY, at, "block.beacon.activate", .6f, 1.8f);
            if (age > 29) c.point(Layer.BODY, Paint.of(ParticleKind.SOUL_FLAME), at.add(VfxMath.polar(.5, age, -.3)));
        }
    }
    /** The helmet floats about. With golden splinters around it, it wants to be hit: the anchor says when. */
    static final class Floating extends TrackedEffect {
        private int ripe = -1;
        Floating(Anchor anchor) { super(anchor, VfxRuntime.MAX_DURATION, 2); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            V at = new V(0, Math.sin(age * .13) * .1, 0);
            helmet(c, 0, at, Quat.axis(V.FORWARD, Math.sin(age * .09) * .16).mul(Quat.axis(X, Math.sin(age * .07) * .12)), 1.12, age % 70 < 3 ? .2 : 1);
            if (anchor.phase > 0) {
                if (ripe < 0) { ripe = age; c.sound(Layer.IMPACT, "block.note_block.bell", .7f, .9f); }
                BossVfx.beckon(c, 8, at.sub(new V(0, .15, 0)), .85, out(span(age, ripe, ripe + 10)), age);
            }
            if (age % 3 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL_FLAME, new V(0, -1, 0), .04), at.sub(new V(0, .5, 0)));
            if (age % 50 == 10) c.sound(Layer.BODY, "block.amethyst_block.chime", .6f, .6f);
        }
    }
    /** Struck once too often: it spins home and lands badly. */
    record Home(V from) implements Effect {
        static final int TICKS = 16;
        @Override public int duration() { return TICKS; }
        @Override public void frame(int age, Canvas c) {
            double q = span(age, 0, TICKS - 1);
            V at = from.lerp(NECK, smooth(q)).add(new V(0, swell(q) * 1.6, 0));
            helmet(c, 0, at, Quat.axis(from.cross(V.UP), q * 12), 1.12, 1);
            debris(c, 8, IRON, 5, from, .16, .26, age, .13 * (1 - q) + .01);
            c.point(Layer.BODY, Paint.of(ParticleKind.SOUL_FLAME), at);
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.CRIT, from, 18, .5); c.soundAt(Layer.IMPACT, from, "block.bell.use", 1, .6f); }
            if (age == TICKS - 2) c.sound(Layer.IMPACT, "item.armor.equip_netherite", 1, .6f);
        }
    }
    /** It has heard something there. */
    record Noise() implements Effect {
        @Override public int duration() { return 22; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 3; i++) {
                double q = out(span(age, i * 4 - 1, i * 4 + 14));
                if (q <= 0 || q >= 1) continue;
                int alpha = (int) (210 * (1 - q));
                for (int j = 0; j < 3; j++) {
                    double a = j * Math.PI * 2 / 3 + i * .5, r = .4 + q * 1.3;
                    c.model(i * 3 + j, Look.sheet(alpha << 24 | COLD), VfxMath.polar(r, a, .1), new V(r * 1.1, .13, 1), Quat.axis(V.UP, a).mul(Quat.axis(X, -Math.PI / 2)));
                }
            }
            if (age == 0) { c.sound(Layer.BODY, "block.sculk_sensor.clicking", .9f, .8f); c.point(Layer.BODY, Paint.of(ParticleKind.NOTE), new V(0, 2.3, 0)); }
        }
    }

    // ---- the end

    /** Nobody wears it any longer. The armour falls, the stone rolls off and comes to rest, and the helmet keeps looking for a while. */
    record Collapse() implements Effect {
        static final int TICKS = 90;
        private static final V HELMET = new V(.15, .42, 1.1);
        @Override public int duration() { return TICKS; }
        @Override public void frame(int age, Canvas c) {
            double size = 1 - in(span(age, TICKS - 10, TICKS));
            // The stone: off the back, a curve over the floor, then round and round on its edge like a coin.
            double roll = span(age, 4, 44), wobble = span(age, 44, 66), a = Math.PI + roll * 3.4;
            V curve = VfxMath.polar(.7 + roll * 1.9, a, 0), side = new V(Math.sin(a), 0, Math.cos(a));
            V axis = wobble <= 0 ? tip(V.FORWARD.mul(-1), side, span(age, 4, 12)) : tip(VfxMath.rotate(side, V.UP, wobble * wobble * 26), V.UP, wobble < 1 ? .1 + .6 * in(wobble) : 1);
            double flat = Math.abs(axis.y()), high = STONE_RADIUS * Math.sqrt(Math.max(0, 1 - flat * flat)) + .23 * flat;
            millstone(c, 0, new V(curve.x(), high + (1 - span(age, 0, 10)) * .45, curve.z()), axis, roll * 9, size);
            // The armour: the legs give in first, the chest sits down on them.
            double sink = in(span(age, 2, 13)), burst = out(span(age, 11, 18));
            for (int i = 0; i < 7; i++) {
                V place = i < 2 ? new V(i == 0 ? .22 : -.22, .45, 0) : i < 4 ? new V(i == 2 ? .6 : -.6, 1.45, 0) : new V(0, 1.2 + (i - 4) * .28, 0);
                V rest = VfxMath.polar(.45 + .35 * noise(8, i), i * .95, .13);
                V at = place.lerp(new V(place.x(), rest.y(), place.z()), sink).lerp(rest, burst);
                V shape = i < 2 ? new V(.34, .8, .36) : i < 4 ? new V(.34, .34, .4) : new V(.82, .3, .46);
                if (size > .03) c.model(8 + i, i % 2 == 0 ? STEEL : DARK, at, shape.mul(size * .95), Quat.axis(scatter(6, i), burst * 1.5));
            }
            double tilt = in(span(age, 6, 22));
            if (size > .03) halberd(c, 16, IDLE.blend(Motion.pose(new V(-1.2, .1, .2), new V(-.8, .02, .6), V.FORWARD), tilt), 1.12 * size);
            double drop = span(age, 3, 13), hop = span(age, 13, 22);
            V head = NECK.lerp(new V(.1, .42, .8), in(drop)).lerp(HELMET, hop).add(new V(0, swell(hop) * .5, 0));
            if (size > .03) helmet(c, 24, head, Quat.axis(X, hop * Math.PI * 2).mul(Quat.axis(V.UP, .25)), 1.12 * size, 0);
            // First one eye goes out, then the other.
            for (int i = 0; i < 2; i++) {
                double open = hop < 1 ? 0 : 1 - span(age, i == 0 ? 60 : 72, i == 0 ? 66 : 80);
                if (open > .05) c.model(32 + i, EYE, head.add(Quat.axis(V.UP, .25).rotate(new V(i == 0 ? .17 : -.17, .067, .39))), new V(.15, .1 * open, .03), Quat.axis(V.UP, .25));
            }
            if (age == 0) c.sound(Layer.IMPACT, "entity.armor_stand.break", 1, .5f);
            if (age == 13) { c.sound(Layer.IMPACT, "item.armor.equip_chain", 1, .5f); c.sound(Layer.IMPACT, "block.anvil.place", .6f, .8f); dust(c, new V(0, .1, 0), 18, .18); burst(c, Layer.IMPACT, ParticleKind.SOUL, new V(0, 1, 0), 18, .25); }
            if (age == 22) c.soundAt(Layer.IMPACT, new V(-1.5, 0, .5), "block.anvil.land", .5f, 1.3f);
            if (age > 4 && age < 44 && age % 7 == 0) c.soundAt(Layer.BODY, curve, "block.grindstone.use", .4f, .6f);
            if (age >= 44 && age < 66 && (age - 44) % Math.max(2, 8 - (age - 44) / 3) == 0) c.soundAt(Layer.BODY, curve, "block.deepslate.place", .8f, 1 + .03f * (age - 44));
            if (age == 66) { c.soundAt(Layer.IMPACT, curve, "block.anvil.land", .6f, .5f); dust(c, curve, 14, .14); }
            if (age == 60 || age == 74) c.soundAt(Layer.BODY, head, "block.candle.extinguish", 1, age == 60 ? .8f : .6f);
            if (age == 74) c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .05), head);
        }
    }
}
