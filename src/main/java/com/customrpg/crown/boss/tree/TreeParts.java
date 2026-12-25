package com.customrpg.crown.boss.tree;

import com.customrpg.crown.boss.BossVfx;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** The creature itself: a hollow trunk on roots, a face that wanders around it, and three hearts. It never turns, it only looks. */
final class TreeParts {
    static final int RESIN = 0xE07A3A, PALE = 0xFFD9A0, HEALTHY = 0x7BD66A;
    static final Look BARK = Look.block("dark_oak_wood").light(11), BARK2 = Look.block("mangrove_wood").light(10), ROOT = Look.block("mangrove_roots").light(12), DRY = Look.block("pale_oak_wood"),
            FLESH = Look.block("resin_block"), CORE = Look.block("shroomlight"), BLACK = Look.block("black_concrete"), THORN = Look.block("mangrove_log[axis=y]");
    static final V X = new V(1, 0, 0);
    static final int HEARTS = 3;
    static final double WIDTH = 2.6, HEART_HEIGHT = 1.35;

    private TreeParts() {}

    /** What the tree is doing. The fight changes it, the picture follows. */
    static final class Kit {
        /** Where it looks, as an angle; where it comes out of the ground, 0 to 1. */
        double look;
        boolean rooted, slumped, thrashing;
        /** The heart that is bare, or -1. */
        int heart = -1;
        private double risen, slump, turned, thrash;
        private final double[] bare = new double[HEARTS];
    }
    static double angle(int heart) { return .5 + heart * Math.PI * 2 / HEARTS; }

    /** 14 slots: eight boards of trunk and six roots. */
    static void trunk(Canvas c, int slot, Look bark, Look other, double up, double width) {
        for (int i = 0; i < 4; i++) {
            Quat turn = Quat.axis(V.UP, i * Math.PI / 4 + .12);
            c.model(slot + i, i % 2 == 0 ? bark : other, new V(0, 2.1 + up, 0), new V(WIDTH * width, 4.5 - i * .03, WIDTH * .42 * width), turn);
            c.model(slot + 4 + i, i % 2 == 0 ? other : bark, new V(0, 6.6 + up, 0), new V(WIDTH * .78 * width, 5 - i * .03, WIDTH * .33 * width), turn);
        }
        for (int i = 0; i < 6; i++) {
            double a = angle(0) + Math.PI / 6 + i * Math.PI / 3, reach = 2.7 + jitter(4, i) * .4;
            c.beam(slot + 8 + i, i % 2 == 0 ? other : bark, VfxMath.polar(.95, a, 1.5 + up), VfxMath.polar(reach, a + jitter(5, i) * .25, Math.min(.1, .1 + up)), .52 * width);
        }
    }
    static final class Trunk extends TrackedEffect {
        private final Kit kit;
        Trunk(Anchor anchor, Kit kit) { super(anchor, VfxRuntime.MAX_DURATION, 2); this.kit = kit; }
        @Override public int modelBudget() { return 64; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            kit.risen += kit.rooted ? (1 - kit.risen) * .2 + .004 : .034;
            kit.risen = Math.min(1, kit.risen);
            kit.slump += ((kit.slumped ? 1 : 0) - kit.slump) * .18;
            kit.thrash += ((kit.thrashing ? 1 : 0) - kit.thrash) * .25;
            kit.turned += Math.IEEEremainder(kit.look - kit.turned, Math.PI * 2) * .14;
            double up = -10.5 * (1 - smooth(kit.risen)), breath = Math.sin(age * .07), shake = kit.thrash * Math.sin(age * 1.3) * .12;
            trunk(c, 0, BARK, BARK2, up, 1 + breath * .012 + (kit.risen < 1 ? jitter(3, age) * .03 : 0));
            // Branches: they hang when it is weak and lash when it is angry.
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + .3, high = 10.2 + jitter(6, i) * .7 + Math.sin(age * .05 + i) * .15 - kit.slump * 3.6 + shake * 6 * (i % 2 == 0 ? 1 : -1);
                c.beam(14 + i, i % 2 == 0 ? BARK : ROOT, new V(0, 8.2 + up, 0).add(VfxMath.polar(.5, a, 0)), VfxMath.polar(3.5 + jitter(7, i) * .6, a + shake, high + up), .42);
            }
            face(c, 20, up, age);
            double beat = heartbeat(age);
            for (int i = 0; i < HEARTS; i++) {
                kit.bare[i] += ((kit.heart == i || kit.slumped ? 1 : 0) - kit.bare[i]) * .2;
                heart(c, 28 + i * 5, angle(i), up, kit.bare[i], beat);
            }
            if (kit.heart >= 0 && kit.bare[kit.heart] > .3) BossVfx.beckon(c, 50, VfxMath.polar(1.75, angle(kit.heart), HEART_HEIGHT), .8, kit.bare[kit.heart], age);
            if (age % 60 == 0) c.sound(Layer.DECORATION, "block.creaking_heart.idle", .6f, .6f);
            if (age % 5 == 0) c.point(Layer.DECORATION, Paint.of(ParticleKind.CRIMSON_SPORE), VfxMath.polar(2 + noise(1, age) * 2, age, 3 + noise(2, age) * 6));
        }
        /** 8 slots: brows, eyes, a mouth with two teeth. */
        private void face(Canvas c, int slot, double up, int age) {
            Quat turn = Quat.axis(V.UP, kit.turned);
            double open = (age % 80 < 4 ? .15 : 1) * (1 - kit.slump * .65) * span(kit.risen, .9, 1), mouth = .35 + kit.thrash * .5 + kit.slump * .25;
            for (int i = -1; i < 2; i += 2) {
                int n = slot + (i + 1) / 2;
                c.model(n, BLACK, turn.rotate(new V(i * .47, 3.35 + up, 1.3)), new V(.62, .46, .12), turn);
                c.model(n + 2, CORE, turn.rotate(new V(i * .45, 3.33 + up, 1.33)), new V(.34, .03 + .3 * open, .14), turn);
                c.model(n + 4, BARK2, turn.rotate(new V(i * .5, 3.68 + up - kit.slump * .12, 1.38)), new V(.86, .2, .3), turn.mul(Quat.axis(V.FORWARD, i * (.32 - kit.slump * .6))));
            }
            c.model(slot + 6, BLACK, turn.rotate(new V(0, 2.5 + up, 1.3)), new V(1, mouth, .14), turn);
            c.model(slot + 7, BARK, turn.rotate(new V(.12, 2.5 + mouth * .28 + up, 1.36)), new V(.2, mouth * .5, .12), turn.mul(Quat.axis(V.FORWARD, .12)));
        }
    }
    static double heartbeat(int age) { int t = age % 26; return Math.max(swell(span(t, 0, 6)), .7 * swell(span(t, 7, 13))); }
    /** 5 slots: a lump of resin between lips of bark that open like a wound. */
    static void heart(Canvas c, int slot, double angle, double up, double bare, double beat) {
        Quat turn = Quat.axis(V.UP, angle);
        V at = VfxMath.polar(1.3, angle, HEART_HEIGHT + up);
        double size = .55 + bare * .35 + beat * (.05 + .16 * bare);
        c.model(slot, bare > .4 ? CORE : FLESH, at.add(turn.rotate(new V(0, 0, bare * .28))), new V(size, size * 1.15, size), turn.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
        c.model(slot + 1, FLESH, at.add(turn.rotate(new V(0, 0, bare * .12))), new V(size * 1.25, size * 1.05, size * .9), turn);
        for (int i = -1; i < 2; i += 2)
            c.model(slot + 3 + i, BARK, at.add(turn.rotate(new V(i * (.2 + bare * .42), 0, .3 + bare * .1))), new V(.46, 1.35, .2), turn.mul(Quat.axis(V.UP, i * (.2 + bare * .75))).mul(Quat.axis(V.FORWARD, i * -.1)));
        c.model(slot + 3, ROOT, at.add(turn.rotate(new V(0, -.75, .1))), new V(.9, .4, .7), turn);
    }
    /** One translucent board that lies on the floor. */
    static void sheet(Canvas c, int slot, int argb, double radius, double angle, double height, double wide, double deep) {
        c.model(slot, Look.sheet(argb), VfxMath.polar(radius, angle, height), new V(wide, deep, 1), Quat.axis(V.UP, angle).mul(Quat.axis(X, -Math.PI / 2)));
    }
    /** A ring of boards between two distances from the middle. */
    static void band(Canvas c, int slot, int argb, double inner, double outer, int boards, double height) {
        if (outer - inner < .03) return;
        double middle = (inner + outer) / 2;
        for (int i = 0; i < boards; i++) sheet(c, slot + i, argb, middle, Math.PI * 2 * i / boards, height, (middle + outer) * Math.tan(Math.PI / boards), outer - inner);
    }
    static int argb(double alpha, int rgb) { return (int) (Math.clamp(alpha, 0, 1) * 255) << 24 | rgb; }
}
