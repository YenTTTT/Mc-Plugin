package com.customrpg.crown.boss.mill;

import com.customrpg.crown.boss.Motion;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.crown.boss.Motion.pose;
import static com.customrpg.vfx.VfxShapes.*;

/** What the scout captain is made of: the helmet, the halberd and the millstone, built from blocks. */
final class MillParts {
    static final int COLD = 0x5FD3D3;
    static final Look IRON = Look.block("iron_block"), STEEL = Look.block("light_gray_concrete"), DARK = Look.block("polished_deepslate"), BLACK = Look.block("black_concrete"), GLOW = Look.block("diamond_block"),
            EYE = Look.block("sea_lantern"), SHAFT = Look.block("stripped_dark_oak_log[axis=y]"), STONE = Look.block("smooth_stone"), RIM = Look.block("polished_andesite"),
            GROOVE = Look.block("cobbled_deepslate"), HUB = Look.block("dark_oak_planks"), CREST = Look.block("cyan_concrete");
    static final double STONE_RADIUS = .95;
    static final V X = new V(1, 0, 0), NECK = new V(0, 2.2, 0), BACK = new V(0, 1.45, -.66);

    static final Motion.Pose IDLE = pose(new V(-.68, 1.15, .3), new V(-.1, 1, .14), V.FORWARD),
            RAISED = pose(new V(-.1, 2.25, .1), new V(0, .7, -.7), new V(0, .7, .7)), OVER = pose(new V(-.1, 2.1, .5), new V(0, 1, .35), new V(0, -.35, 1)),
            DOWN = pose(new V(-.1, 1, .8), new V(0, -.3, 1), new V(0, -1, -.3)),
            DRAWN = pose(new V(-.62, 1.2, -.5), new V(0, .05, 1), new V(0, -1, .05)), THRUST = pose(new V(-.4, 1.15, .75), new V(.08, 0, 1), new V(0, -1, 0)),
            LIFTED = pose(new V(-.7, 1.95, .35), new V(0, 1, .05), V.FORWARD), PLANTED = pose(new V(-.7, 1.02, .35), new V(0, 1, .05), V.FORWARD),
            SAGGING = pose(new V(-.5, .8, .55), new V(-.8, .35, .5), new V(.4, -.2, .9));

    private MillParts() {}

    /** Held level and swung around: -110 degrees is behind its right shoulder, 0 is in front. */
    static Motion.Pose swung(double degrees) {
        double a = Math.toRadians(degrees);
        V way = new V(Math.sin(a), .03, Math.cos(a));
        return pose(way.mul(.6).add(new V(-.15, 1.15, 0)), way, new V(Math.cos(a), 0, -Math.sin(a)));
    }
    /** 8 slots. */
    static void helmet(Canvas c, int slot, V at, Quat turn, double size, double eyes) {
        part(c, slot, STEEL, at, turn, size, new V(0, 0, 0), new V(.66, .62, .66));
        part(c, slot + 1, DARK, at, turn, size, new V(0, -.3, 0), new V(.78, .12, .78));
        part(c, slot + 2, STEEL, at, turn, size, new V(0, .35, 0), new V(.48, .16, .5));
        part(c, slot + 3, CREST, at, turn, size, new V(0, .45, -.08), new V(.08, .3, .78));
        part(c, slot + 4, BLACK, at, turn, size, new V(0, .06, .33), new V(.56, .15, .03));
        part(c, slot + 5, DARK, at, turn, size, new V(0, -.06, .35), new V(.08, .46, .06));
        if (eyes < .05) return;
        part(c, slot + 6, EYE, at, turn, size, new V(.15, .06, .345), new V(.13, .09 * eyes, .03));
        part(c, slot + 7, EYE, at, turn, size, new V(-.15, .06, .345), new V(.13, .09 * eyes, .03));
    }
    private static void part(Canvas c, int slot, Look look, V at, Quat turn, double size, V place, V scale) {
        c.model(slot, look, at.add(turn.rotate(place.mul(size))), scale.mul(size), turn);
    }
    /** 7 slots. Two thirds of it stand out beyond the hand. */
    static void halberd(Canvas c, int slot, Motion.Pose pose, double size) {
        V way = pose.way(), edge = pose.face().sub(way.mul(pose.face().dot(way))).unit(), hand = pose.at();
        Quat turn = Quat.look(edge, way);
        column(c, slot, SHAFT, hand.sub(way.mul(1.05 * size)), way, 2.7 * size, .1 * size, 0);
        column(c, slot + 1, IRON, hand.add(way.mul(1.6 * size)), way, .62 * size, .11 * size, Math.PI / 4);
        c.model(slot + 2, IRON, hand.add(way.mul(1.28 * size)).add(edge.mul(.3 * size)), new V(.07, .52, .5).mul(size), turn);
        c.model(slot + 3, GLOW, hand.add(way.mul(1.28 * size)).add(edge.mul(.58 * size)), new V(.05, .86, .12).mul(size), turn);
        column(c, slot + 4, DARK, hand.add(way.mul(1.3 * size)), edge.mul(-1).sub(way.mul(.35)), .46 * size, .1 * size, 0);
        c.model(slot + 5, DARK, hand.add(way.mul(1.25 * size)), new V(.17, .36, .17).mul(size), turn);
        c.model(slot + 6, DARK, hand.sub(way.mul(1.05 * size)), new V(.15, .2, .15).mul(size), turn);
    }
    /** 7 slots. A thick round stone with a wooden hub; the grooves show that it turns. */
    static void millstone(Canvas c, int slot, V center, V axis, double spin, double size) {
        if (size < .05) return;
        Quat turn = Quat.look(axis, Math.abs(axis.unit().y()) > .9 ? V.FORWARD : V.UP).mul(Quat.axis(V.FORWARD, spin));
        double wide = STONE_RADIUS * 2 * size;
        for (int i = 0; i < 4; i++)
            c.model(slot + i, i % 2 == 0 ? STONE : RIM, center, new V(wide * .97, wide * .42, (.46 - i * .012) * size), turn.mul(Quat.axis(V.FORWARD, i * Math.PI / 4)));
        for (int i = 0; i < 2; i++)
            c.model(slot + 4 + i, GROOVE, center, new V(wide * .88, wide * .055, (.49 + i * .006) * size), turn.mul(Quat.axis(V.FORWARD, Math.PI / 8 + i * Math.PI / 2)));
        c.model(slot + 6, HUB, center, new V(wide * .2, wide * .2, .58 * size), turn);
    }
    /** Between one direction and another, for things that tip over. */
    static V tip(V from, V to, double t) { return from.lerp(to, t).unit(); }
    static void dust(Canvas c, V at, int count, double speed) {
        for (int i = 0; i < count; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, Math.PI * 2 * i / count, .25), speed), at);
    }
}
