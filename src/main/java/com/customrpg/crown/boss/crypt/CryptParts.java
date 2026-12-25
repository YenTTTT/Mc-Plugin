package com.customrpg.crown.boss.crypt;

import com.customrpg.crown.boss.Figure;
import com.customrpg.crown.boss.Motion;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import com.customrpg.vfx.VfxShapes;

import static com.customrpg.crown.boss.Motion.pose;

/** What the king of the tomb is made of, and his doors. */
final class CryptParts {
    static final Look GOLD = Look.block("gold_block"), BONE = Look.block("bone_block[axis=y]"), BLACK = Look.block("black_concrete"), EYE = Look.block("sea_lantern"), CLOTH = Look.block("cyan_wool"), CLOTH_DARK = Look.block("gray_wool"),
            SLAB = Look.block("polished_deepslate"), SEAL = Look.block("chiseled_deepslate"), FRAME = Look.block("deepslate_tiles"), LID = Look.block("deepslate_tiles"), PAPER = Look.block("white_concrete"), ROD = Look.block("stripped_dark_oak_log[axis=y]"),
            GREEN = Look.block("emerald_block"), PALE = Look.block("light_blue_stained_glass"), DUST = Look.block("cobbled_deepslate");
    static final VfxShapes.Blade SWORD = VfxShapes.Blade.of("netherite_block", "netherite_block", "gold_block", "polished_blackstone");
    static final Figure.Suit ARMOUR = new Figure.Suit(Look.block("gold_block"), Look.block("gilded_blackstone"), Look.block("polished_blackstone"), Look.block("raw_gold_block"),
            Look.block("polished_blackstone"), Look.block("bone_block[axis=y]"), Look.block("polished_blackstone"), Look.block("gold_block"), Look.block("raw_gold_block"));
    static final double LENGTH = 3.3;
    private static final V X = new V(1, 0, 0);

    static final Motion.Pose IDLE = pose(new V(-1.02, 1.55, .5), new V(-.12, 1, .16), V.FORWARD),
            TIRED = pose(new V(-1.02, 1.3, .05), new V(-.3, -.36, -.95), new V(0, 1, -.3)),
            PLANTED = pose(new V(-.12, 2.35, .95), new V(0, -1, .04), V.FORWARD), LEANING = pose(new V(-.5, 1.8, 1), new V(.05, -1, .12), V.FORWARD),
            RAISED = pose(new V(-.35, 3.05, .1), new V(.05, 1, -.2), V.FORWARD),
            DRAWN = pose(new V(-.95, 1.7, -.55), new V(.1, .03, 1), X), THRUST = pose(new V(-.35, 1.75, 1.3), new V(.05, -.04, 1), X),
            POINT = pose(new V(-.75, 2.35, 1.05), new V(.12, .06, 1), V.UP);

    private CryptParts() {}

    /** Held level and swung around: negative angles are on his right. */
    static Motion.Pose swung(double degrees) {
        double a = Math.toRadians(degrees);
        V way = new V(Math.sin(a), -.05, Math.cos(a));
        return pose(way.mul(.95).add(new V(-.15, 1.75, .05)), way, V.UP);
    }
    /** 12 slots. A skull that has kept its crown. */
    static void skull(Canvas c, int slot, V at, Quat turn, double size, double eyes, boolean crown) {
        part(c, slot, BONE, at, turn, size, new V(0, .1, 0), new V(.84, .66, .84));
        part(c, slot + 1, BONE, at, turn, size, new V(0, -.32, .04), new V(.56, .24, .66));
        for (int i = 0; i < 2; i++) {
            double side = i == 0 ? -1 : 1;
            part(c, slot + 2 + i, BLACK, at, turn, size, new V(side * .2, .08, .41), new V(.24, .22, .04));
            if (eyes > .05) part(c, slot + 4 + i, EYE, at, turn, size, new V(side * .2, .07, .43), new V(.1, .1 * eyes, .04));
        }
        part(c, slot + 6, BLACK, at, turn, size, new V(0, -.14, .42), new V(.1, .12, .03));
        if (crown) crown(c, slot + 7, at.add(turn.rotate(new V(0, .46, 0).mul(size))), turn, size);
    }
    /** 5 slots. */
    static void crown(Canvas c, int slot, V at, Quat turn, double size) {
        part(c, slot, GOLD, at, turn, size, V.ZERO, new V(.94, .16, .94));
        for (int i = 0; i < 4; i++) {
            V corner = new V(i % 2 == 0 ? .41 : -.41, .2, i < 2 ? .41 : -.41);
            part(c, slot + 1 + i, GOLD, at, turn, size, corner, new V(.14, .34, .14));
        }
    }
    private static void part(Canvas c, int slot, Look look, V at, Quat turn, double size, V place, V scale) {
        if (size > .02) c.model(slot, look, at.add(turn.rotate(place.mul(size))), scale.mul(size), turn);
    }
    /** 2 slots. It hangs from his shoulders and stays behind when he moves. */
    static void cloak(Canvas c, int slot, Figure figure, double drag, double wave) {
        V top = figure.chest(new V(0, 1.38, -.34)), mid = top.add(new V(Math.sin(wave) * .05, -1.15, -.22 - drag * .5)), low = mid.add(new V(Math.sin(wave + 1) * .09, -1.05, -.14 - drag * .6));
        if (low.y() < .1) low = new V(low.x(), .1, low.z() - .3);
        if (mid.y() < .25) mid = new V(mid.x(), .25, mid.z());
        sheet(c, slot, CLOTH, top, mid, 1.02);
        sheet(c, slot + 1, CLOTH_DARK, mid, low, 1.2);
    }
    private static void sheet(Canvas c, int slot, Look look, V from, V to, double wide) {
        V d = to.sub(from);
        c.model(slot, look, from.lerp(to, .5), new V(wide, .09, d.length() + .06), Quat.look(d, V.FORWARD.mul(-1)));
    }
    /** 4 slots. A rolled sheet of paper, or an open one, with a word on both sides. */
    static void scroll(Canvas c, int slot, V at, Quat turn, double wide, double open, String word) {
        double high = Math.max(.14, open * wide * 1.25);
        c.model(slot, PAPER, at, new V(wide * .86, high, .05), turn);
        for (int i = 0; i < 2; i++) c.model(slot + 1 + i, ROD, at.add(turn.rotate(new V(0, (i == 0 ? .5 : -.5) * high, 0))), new V(.12, wide * 1.15, .12), turn.mul(Quat.axis(V.FORWARD, Math.PI / 2)));
        if (open > .6 && !word.isEmpty()) c.model(slot + 3, Look.glyph(word, 0xFF8A1A1A), at.add(turn.rotate(new V(0, 0, .05))), wide * .8, turn);
    }
    /** 6 slots. A gate of stone that stands up out of the floor; its leaves open away from the one who looks at it from local +z. */
    static void gate(Canvas c, int slot, V at, double rise, double open) {
        if (rise < .03) return;
        double high = 5 * rise;
        for (int i = 0; i < 2; i++) {
            double side = i == 0 ? -1 : 1, a = side * open * 1.75;
            c.model(slot + i, FRAME, at.add(new V(side * 1.95, high / 2, 0)), new V(.6, high, .8), Quat.IDENTITY);
            V hinge = new V(side * 1.65, high * .46, 0), half = VfxMath.rotate(new V(-side * .8, 0, 0), V.UP, -a);
            c.model(slot + 2 + i, SLAB, at.add(hinge).add(half), new V(1.6, high * .92, .3), Quat.axis(V.UP, -a));
        }
        c.model(slot + 4, SEAL, at.add(new V(0, high + .25 * rise, 0)), new V(4.6, .6 * rise, .9), Quat.IDENTITY);
        if (open > .05) c.model(slot + 5, EYE, at.add(new V(0, high * .46, -.35)), new V(3.2 * open, high * .9, .05), Quat.IDENTITY);
    }
}
