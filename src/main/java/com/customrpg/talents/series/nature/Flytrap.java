package com.customrpg.talents.series.nature;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.nature.NatureVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Two hinged lobes with teeth that lie open on the ground. They fold up around whoever comes, chew, and let him go with a burp. */
final class Flytrap extends TrackedEffect {
    /** Ticks until it can bite, and from the first twitch until the teeth meet. */
    static final int SPROUT = 10, SHUT = 2;
    private static final int TAIL = 14;
    private static final double[] SIZE = {0, .9, 1.15, 1.4};
    private static final Look SHELL = Look.block("lime_terracotta"), RIM = Look.block("moss_block"), EDGE = Look.block("lime_concrete_powder"), FLESH = Look.block("red_concrete"), GUM = Look.block("red_concrete_powder"), SPIT = Look.block("lime_stained_glass");

    /** One mouth. The first is the trap itself, the others shoot up around whoever a harvest shows them. */
    private static final class Mouth {
        V at; final int since; final double high; final boolean giant; int chewed = -99, spat = -1;
        Mouth(V at, int since, double high, boolean giant) { this.at = at; this.since = since; this.high = high; this.giant = giant; }
    }
    private final Map<Integer, Mouth> mouths = new LinkedHashMap<>();
    private final double reach;
    private int stage = 1, grown = -99, age;
    Flytrap(Anchor anchor, int duration, double reach) { super(anchor, duration, TAIL); this.reach = reach; }
    @Override public int modelBudget() { return 64; }

    void grow(int next) { if (next > stage) { stage = next; grown = age; } }
    /** Goes for somebody at a local place. A giant is only nibbled at. */
    void snap(int index, V local, double height, boolean giant) { mouths.put(index, new Mouth(local, age, height, giant)); }
    void move(int index, V local) { Mouth mouth = mouths.get(index); if (mouth != null) mouth.at = local; }
    void chew(int index) { Mouth mouth = mouths.get(index); if (mouth != null) mouth.chewed = age; }
    void spit(int index) { Mouth mouth = mouths.get(index); if (mouth != null && mouth.spat < 0) mouth.spat = age; }

    @Override protected void draw(int age, double closing, Canvas c) {
        this.age = age;
        double up = pop(span(age, 0, SPROUT)), wilt = in(closing), size = (SIZE[stage] - (stage > 1 ? (SIZE[stage] - SIZE[stage - 1]) * (1 - pop(span(age - grown, 0, 10))) : 0)) * up * (1 - .9 * wilt);
        if (size < .05) return;
        Mouth own = mouths.get(0);
        if (own == null) {
            // Wide open and patient: a slow breath, and a twitch now and then.
            double breath = .06 * Math.sin(age * .09) + (age % 50 > 45 ? .12 : 0);
            lobes(c, 0, V.ZERO, size, age < SPROUT ? .15 + .85 * span(age, 3, SPROUT) : 1 - Math.max(0, breath), 0, true);
            // A drop gathers on a tooth and falls.
            double u = age % 34 / 34.0, fall = span(u, .6, 1), drop = .13 * size * out(span(u, 0, .5));
            if (drop > .02 && age > SPROUT) c.model(26, SPIT, new V(.72 * size, .95 * size * (1 - in(fall)) + .06, .3 * size), new V(drop, drop * (1.3 + 1.6 * swell(span(u, .3, .8))), drop), Quat.IDENTITY);
            if (age % 20 == 12) circle(c, Layer.OUTLINE, Paint.dust(0xE0483A, .8f), new V(0, .1, 0), V.UP, reach, 16, age);
        } else bite(c, 0, own, size, age);
        for (var entry : mouths.entrySet()) if (entry.getKey() > 0) bite(c, 27 + (entry.getKey() - 1) * 9, entry.getValue(), size * .85, age);
        // The rosette stays where it was planted.
        for (int i = 0; i < 4; i++) petal(c, 22 + i, i % 2 == 0 ? DEEP : LEAF, new V(0, .06 + .01 * i, 0), Math.PI / 4 + i * Math.PI / 2, 1.42 - .12 * wilt, (.75 + .25 * size) * up * (1 - wilt));
        if (age == 0) { c.sound(Layer.WARNING, "block.rooted_dirt.break", .8f, .8f); c.sound(Layer.BODY, "block.big_dripleaf.tilt_up", .9f, .6f); for (int i = 0; i < 10; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "moss_block"), VfxMath.polar(.4, i * .63, .1)); }
        if (age == SPROUT) c.sound(Layer.IMPACT, "block.honey_block.place", .7f, .8f);
        if (age == grown) { c.sound(Layer.BODY, "block.big_dripleaf.tilt_up", .7f, .7f + .15f * stage); for (int i = 0; i < 6; i++) c.point(Layer.OUTLINE, Paint.dust(FRESH, 1f), VfxMath.polar(size, i, .5)); }
    }
    private void bite(Canvas c, int slot, Mouth m, double size, int age) {
        int t = age - m.since, chew = age - m.chewed, out = m.spat < 0 ? -1 : age - m.spat;
        double shut = in(span(t, 0, SHUT)), rebound = t <= SHUT + 6 ? .16 * Math.sin((t - SHUT) * 1.4) * (1 - span(t, SHUT, SHUT + 6)) : 0;
        // Between two bites the mouth opens a little; a giant keeps it open further.
        double gape = 1 - shut + Math.max(0, rebound) * shut + (t > SHUT ? (m.giant ? .5 : .34) * swell(span(chew, 2, 9)) + (m.giant && chew > 9 ? .3 : 0) : 0);
        double wag = chew < 8 ? .1 * Math.sin(chew * 1.6) * (1 - chew / 8.0) : .02 * Math.sin(age * .7), left = 1;
        if (out >= 0) { gape = 1.1 * pop(span(out, 0, 4)); left = slot == 0 ? 1 : 1 - in(span(out, 4, 12)); }
        // It lunges from its root to the prey.
        V home = slot == 0 ? m.at.mul(out < 0 ? out(span(t, 0, SHUT + 1)) : 1 - span(out, 0, 8)) : m.at;
        if (left < .05) return;
        // Tall prey gets a taller mouth, within reason.
        double grow = (m.giant ? 1.15 : Math.clamp(m.high / 1.8, .8, 1.25)) * (1 + (chew < 6 ? .1 * Math.sin(chew * 1.1) : 0));
        lobes(c, slot, home, size * grow * left * (slot == 0 ? 1 : pop(span(t, -1, 4))), gape, wag, slot == 0);
        if (home.length() > .5) c.beam(slot == 0 ? 27 + 36 : slot + 8, STEM, new V(0, .08, 0), home.add(new V(0, .08, 0)), .16 * left);
        V middle = home.add(new V(0, .7 * size, 0));
        if (t == SHUT) {
            c.soundAt(Layer.IMPACT, middle, "entity.evoker_fangs.attack", .8f, .8f); c.soundAt(Layer.IMPACT, middle, "block.honey_block.fall", 1f, .7f);
            for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "moss_block"), home.add(VfxMath.polar(.8 * size, i * .63, .2)));
        }
        if (chew == 0) {
            c.soundAt(Layer.IMPACT, middle, "entity.generic.eat", 1f, .6f); c.soundAt(Layer.BODY, middle, "entity.slime.squish_small", .8f, .6f);
            for (int i = 0; i < 6; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "slime_block"), middle.add(scatter(c.seed() + age, i).scale(new V(.5, .3, .8)).mul(size)));
        }
        if (out == 0) {
            if (slot == 0) c.soundAt(Layer.IMPACT, middle, "entity.player.burp", 1f, .55f);
            c.soundAt(Layer.BODY, middle, "block.honey_block.slide", 1f, 1.2f);
            for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "slime_block"), middle.add(scatter(c.seed(), i).mul(.6 * size)));
            for (int i = 0; i < 5; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, new V(.3 * jitter(c.seed(), i), 1, .3 * jitter(c.seed(), i + 9)), .1), middle.add(new V(0, .5 * size, 0)));
        }
    }
    /** 22 slots, or 8 for a simple one. Gape 1 lies open like a book, 0 stands closed with crossed teeth. */
    private void lobes(Canvas c, int slot, V hinge, double r, double gape, double wag, boolean whole) {
        double low = Math.toRadians(36 + 48 * gape), high = low - Math.toRadians(64 - 24 * gape), thick = .13 * r;
        for (int k = 0; k < 2; k++) {
            double side = k == 0 ? 1 : -1;
            int at = slot + k * (whole ? 11 : 4);
            // Three slabs, each narrower and further bent: a round lobe with a hollow.
            V a = way(side, low + side * wag), b = way(side, high + side * wag), top = way(side, high + side * wag - .35);
            V foot = hinge.add(new V(side * .1 * r, .1, 0)), knee = foot.add(a.mul(.6 * r)), rim = knee.add(b.mul(.5 * r)), edge = rim.add(top.mul(whole ? .16 * r : 0));
            c.model(at, SHELL, foot.lerp(knee, .5), new V(thick, .66 * r, 1.2 * r), orient(a, V.FORWARD));
            c.model(at + 1, RIM, knee.lerp(rim, .5), new V(thick * .95, .54 * r, 1.36 * r), orient(b, V.FORWARD));
            V teeth = way(side, high + side * wag - Math.toRadians(20 + 25 * (1 - gape)));
            int count = whole ? 5 : 2;
            for (int i = 0; i < count; i++) {
                // They fan out along the curve, the outer ones lower.
                double u = count == 1 ? 0 : i / (count - 1.0) * 2 - 1, z = u * .56 * r + side * .06 * r;
                V from = (Math.abs(u) > .8 ? rim : edge).add(new V(0, 0, z));
                column(c, at + (whole ? 5 : 2) + i, BLOOM[stage], from.sub(teeth.mul(.05 * r)), teeth.add(new V(0, 0, u * .45)), (whole ? .46 : .5) * r, (whole ? .075 : .12) * r, .78);
            }
            if (!whole) continue;
            V inner = new V(-side * a.y(), side * a.x(), 0), upper = new V(-side * b.y(), side * b.x(), 0);
            c.model(at + 2, FLESH, foot.lerp(knee, .52).add(inner.mul(thick * .55)), new V(thick * .5, .58 * r, 1.04 * r), orient(a, V.FORWARD));
            c.model(at + 3, GUM, knee.lerp(rim, .45).add(upper.mul(thick * .55)), new V(thick * .5, .44 * r, 1.18 * r), orient(b, V.FORWARD));
            c.model(at + 4, EDGE, rim.lerp(edge, .5), new V(thick * .85, .26 * r, .92 * r), orient(top, V.FORWARD));
        }
    }
    private static V way(double side, double angle) { return new V(side * Math.sin(angle), Math.cos(angle), 0); }
}
