package com.customrpg.talents.series.necromancer;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.necromancer.Bones.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Single bones with a will of their own: around the caster, at enemies, back home. */
final class BonesVfx {
    private BonesVfx() {}
    /** The most bones anybody wears. */
    static final int MOST = 5;

    /** 3 slots. A thigh bone: a shaft and two thick ends. */
    private static void femur(Canvas c, int slot, V at, V along, double length) {
        if (length < .05) return;
        V half = along.unit().mul(length * .5);
        Quat turn = Quat.stand(along);
        c.model(slot, BONE, at, new V(length * .2, length * .9, length * .2), turn);
        c.model(slot + 1, PALE, at.add(half), new V(length * .38, length * .17, length * .27), turn);
        c.model(slot + 2, PALE, at.sub(half), new V(length * .35, length * .17, length * .27), turn.mul(Quat.axis(V.UP, .7)));
    }

    /** Bones that fly in from graves and servants and circle at the hips. The anchor's value is how many are whole. */
    static final class Girdle extends TrackedEffect {
        static final int FLY = 10;
        private static final int LATE = 2, TAIL = 14;
        private final List<V> from; private final int[] broken = new int[MOST];
        Girdle(Anchor caster, List<V> from, int ticks) { super(caster, ticks + TAIL + 2, TAIL); this.from = List.copyOf(from); Arrays.fill(broken, -1); }
        /** Where a bone is, seen from the caster's feet, unturned. */
        static V place(int index, double age) { return VfxMath.polar(1.6, index * Math.PI * 2 / MOST - age * .1, .62 + .07 * Math.sin(age * .17 + index * 2)); }
        @Override public double extent() { return 26; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double drop = in(Math.min(1, closing * 1.5)), melt = in(span(closing, .55, 1));
            for (int i = 0; i < from.size(); i++) {
                int slot = i * 6;
                V home = place(i, age);
                if (i >= anchor.value) {
                    if (broken[i] < 0) broken[i] = age;
                    shatter(c, slot, i, home, age - broken[i]);
                    continue;
                }
                double t = smooth(span(age, i * LATE, i * LATE + FLY));
                V start = from.get(i).sub(anchor.start()), at = start.lerp(home, t).add(new V(0, .4 * swell(t), 0));
                V tangent = new V(-home.z(), 0, home.x()).unit(), axis = V.UP.mul(.85).add(tangent.mul(.55));
                Quat tumble = Quat.axis(new V(home.z(), .3, -home.x()), (1 - t) * 7);
                at = new V(at.x(), at.y() + (.12 - at.y()) * drop, at.z());
                femur(c, slot, at, tumble.rotate(axis.lerp(tangent, drop)), .66 * Math.min(1, age / 4.0 + .3) * (1 - melt));
                if (t < 1 && age % 2 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SOUL_FLAME), at);
                if (age == i * LATE + FLY) { burst(c, Layer.BODY, ParticleKind.SOUL_FLAME, at, 4, .04); c.soundAt(Layer.BODY, at, "block.bone_block.place", .9f, .8f + i * .1f); }
            }
            if (age == 0) { c.sound(Layer.WARNING, "entity.skeleton.ambient", .8f, .5f); c.sound(Layer.WARNING, "block.soul_soil.break", 1f, .6f); }
            if (closing > 0 && closing <= 1.01 / TAIL && anchor.value > 0) c.sound(Layer.BODY, "block.bone_block.fall", .9f, .7f);
        }
        /** Half of it turns into the splinter; these are the crumbs. */
        private static void shatter(Canvas c, int slot, int index, V at, int t) {
            if (t > 12) return;
            V out = new V(at.x(), 0, at.z()).unit();
            for (int i = 0; i < 4; i++) {
                V way = out.mul(.12 + .05 * i).add(new V(.1 * jitter(index, i), .16 - .03 * t + .05 * noise(index, i + 5), .1 * jitter(index, i + 9)));
                V now = at.add(way.mul(t));
                c.model(slot + i, i % 2 == 0 ? BONE : PALE, new V(now.x(), Math.max(.06, now.y()), now.z()), new V(.1, .3, .12).mul(1 - in(span(t, 6, 12))), Quat.axis(scatter(index, i), t * .6 + i));
            }
            if (t == 0) {
                for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "bone_block"), at.add(scatter(index, i).mul(.3)));
                c.soundAt(Layer.IMPACT, at, "block.bone_block.break", 1f, .8f); c.soundAt(Layer.IMPACT, at, "item.shield.block", .5f, .7f);
            }
        }
    }
    /** What a broken bone sends back. */
    static final class Splinter extends TrackedEffect {
        Splinter(Anchor shot) { super(shot, 40, 5); }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing == 0) {
                spike(c, 0, BONE, new V(0, 0, -.45), V.FORWARD, 1.05, .22);
                c.model(3, PALE, new V(0, 0, -.42), new V(.3, .3, .12), Quat.axis(V.FORWARD, age * .9));
                c.point(Layer.BODY, Paint.of(ParticleKind.SOUL_FLAME), new V(0, 0, -.6));
            } else {
                for (int i = 0; i < 4; i++) c.model(4 + i, i % 2 == 0 ? BONE : PALE, VfxMath.polar(.6 * out(closing), i * 1.6, .3 * swell(closing) - .1), new V(.1, .26, .1).mul(1 - closing), Quat.axis(scatter(3, i), age));
                if (closing < .25) { burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 6, .2); c.sound(Layer.IMPACT, "entity.skeleton.hurt", .7f, 1.3f); }
            }
        }
    }
    /** Spines that break out of graves and meet in one body. The anchor is his heart, the graves are places like it. */
    static final class Spines extends TrackedEffect {
        static final int GROW = 6, STEP = 2, MOST = 3;
        private static final int LINKS = 7, FALL = 12;
        private final List<V> from;
        Spines(Anchor heart, List<V> from) { super(heart, GROW + STEP * MOST + FALL, 1); this.from = List.copyOf(from); }
        @Override public double extent() { return 24; }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int n = 0; n < from.size(); n++) {
                int t = age - n * STEP, slot = n * 16;
                if (t < 0 || t > GROW + FALL) continue;
                V start = from.get(n).sub(anchor.at()), top = start.lerp(V.ZERO, .35).add(new V(0, 1.2 + start.length() * .12, 0));
                double grown = Math.min(1, (t + 1.0) / GROW), loose = Math.max(0, t - GROW - 2);
                for (int i = 0; i < LINKS; i++) {
                    double place = (i + .5) / LINKS;
                    if (place > grown) break;
                    V at = VfxMath.bezier(start, start.add(new V(0, 1.1, 0)), top, V.ZERO, place), next = VfxMath.bezier(start, start.add(new V(0, 1.1, 0)), top, V.ZERO, place + 1.0 / LINKS);
                    double fall = Math.max(0, loose - (LINKS - i) * .3), size = 1 - in(span(fall, 3, 8));
                    V along = next.sub(at);
                    at = at.sub(new V(0, .045 * fall * fall, 0));
                    Quat turn = Quat.look(along).mul(Quat.axis(V.FORWARD, .5 * Math.sin(i + n)));
                    c.model(slot + i * 2, BONE, at, new V(.25, .25, Math.max(.3, along.length() * .92)).mul(size), turn);
                    c.model(slot + i * 2 + 1, PALE, at, new V(.62 - .05 * i, .1, .16).mul(size), turn);
                }
                if (t == 0) { for (int i = 0; i < 6; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "soul_soil"), start.add(VfxMath.polar(.4, i, .2))); c.soundAt(Layer.WARNING, start, "block.rooted_dirt.break", .8f, .7f); }
                if (t == GROW) { burst(c, Layer.IMPACT, ParticleKind.SOUL_FLAME, V.ZERO, 6, .12); c.sound(Layer.IMPACT, "block.bone_block.break", .8f, .8f + n * .15f); }
            }
        }
    }
    /** An archer's arrow: a thin bone with a pale head. */
    static final class Arrow extends TrackedEffect {
        Arrow(Anchor shot) { super(shot, 20, 3); }
        @Override protected void draw(int age, double closing, Canvas c) {
            double size = 1 - closing;
            c.model(0, BONE, V.ZERO, new V(.1, .1, 1.1).mul(size), Quat.IDENTITY);
            c.model(1, PALE, new V(0, 0, .6 * size), new V(.24, .07, .28).mul(size), Quat.axis(V.FORWARD, age * .5));
            c.model(2, DARK, new V(0, 0, -.45 * size), new V(.28, .04, .24).mul(size), Quat.axis(V.FORWARD, age * .5));
            if (closing == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.SOUL_FLAME), new V(0, 0, -.5));
            if (age == 0) c.sound(Layer.BODY, "entity.skeleton.shoot", .5f, .7f);
            if (closing > 0 && closing < .4) c.sound(Layer.IMPACT, "entity.arrow.hit", .5f, .8f);
        }
    }
    /** The bow in the hands of a figure of a demonstration; real archers carry a real one. */
    static final class Bow implements Effect {
        private final int ticks;
        Bow(int ticks) { this.ticks = ticks; }
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, Canvas c) {
            double size = envelope(age, 4, ticks, 8), drawn = age < 9 ? age / 9.0 : (age - 9) % 20 / 20.0;
            for (int side = -1; side <= 1; side += 2) {
                bone(c, side < 0 ? 0 : 1, BONE, new V(0, 0, .34), new V(0, side * .82 * size, 0), .1 * size);
                bone(c, side < 0 ? 2 : 3, PALE, new V(0, side * .82 * size, 0), new V(0, 0, -.5 * drawn * size), .03);
            }
        }
    }
    /** Bones that come home from where servants and graves went off, and close over the ribs. */
    static final class Harvest extends TrackedEffect {
        static final int FLY = 9;
        private static final int BONES = 4, HOLD = 9;
        private final List<V> from = new ArrayList<>(); private final int[] sent = new int[BONES];
        Harvest(Anchor caster) { super(caster, 100, 1); }
        /** False when it has sent enough of them already. */
        boolean send(V at) { if (from.size() >= BONES) return false; sent[from.size()] = -1; from.add(at); return true; }
        @Override public double extent() { return 26; }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < from.size(); i++) {
                if (sent[i] < 0) sent[i] = age;
                int t = age - sent[i], side = i % 2 == 0 ? 1 : -1;
                if (t > FLY + HOLD) continue;
                double done = smooth(span(t, 0, FLY)), gone = in(span(t, FLY + 3, FLY + HOLD));
                V start = from.get(i).add(new V(0, .8, 0)).sub(anchor.at()), home = VfxMath.polar(.62, side * (i < 2 ? .9 : 1.9), i < 2 ? 1.02 : .8);
                V at = start.lerp(home, done).add(new V(0, 1.2 * swell(done), 0)), lying = new V(home.z(), .25, -home.x());
                Quat tumble = Quat.axis(new V(1, .4, .2), (1 - done) * 8);
                femur(c, i * 3, at, tumble.rotate(lying), (.8 - .25 * done) * (1 - gone));
                if (t < FLY) c.point(Layer.BODY, Paint.of(ParticleKind.SOUL_FLAME), at);
                if (t == FLY) { burst(c, Layer.IMPACT, ParticleKind.SOUL_FLAME, at, 5, .06); c.sound(Layer.IMPACT, "block.bone_block.place", .9f, .9f + i * .12f); c.sound(Layer.BODY, "item.armor.equip_chain", .6f, .8f); }
            }
        }
    }
}
