package com.customrpg.crown.boss.mine;

import com.customrpg.crown.boss.Figure;
import com.customrpg.crown.boss.Motion;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.crown.boss.Motion.pose;
import static com.customrpg.vfx.VfxShapes.*;

/** What the bell ringer is made of: working clothes nobody wears, a bell, and a pickaxe of gold. */
final class MineParts {
    static final Look GOLD = Look.block("raw_gold_block"), SHINE = Look.block("gold_block"), LAMP = Look.block("ochre_froglight[axis=y]"), WOOD = Look.block("stripped_spruce_log[axis=y]"), IRON = Look.block("polished_deepslate"),
            COPPER = Look.block("waxed_exposed_copper"), LIP = Look.block("waxed_exposed_cut_copper"), PALE = Look.block("sea_lantern"), ROCK = Look.block("cobbled_deepslate"), PLANK = Look.block("spruce_planks"),
            SOUND = Look.block("orange_stained_glass"), BRASS = Look.block("waxed_copper_block"), GREEN = Look.block("emerald_block");
    static final Figure.Suit CLOTHES = new Figure.Suit(Look.block("packed_mud"), Look.block("stripped_dark_oak_wood[axis=y]"), Look.block("dark_oak_planks"), Look.block("polished_deepslate"),
            Look.block("packed_mud"), Look.block("gray_terracotta"), Look.block("gray_terracotta"), Look.block("gray_terracotta"), Look.block("black_terracotta"));
    /** From the place where a bell hangs down to its lip. */
    static final double BELL = 1.08;
    
    static final Motion.Pose IDLE = pose(new V(-1.02, 1.6, .5), new V(-.1, 1, -.42), new V(0, .42, 1)),
            RAISED = pose(new V(-.35, 3.05, -.05), new V(.12, .55, -.85), new V(0, .85, .55)), OVER = pose(new V(-.3, 2.9, .75), new V(.05, 1, .35), new V(0, -.35, 1)),
            DOWN = pose(new V(-.25, 1.35, 1.15), new V(.05, -.4, 1), new V(0, -1, -.4)),
            COCKED = pose(new V(-1.55, 2.05, .35), new V(-.75, .62, .1), new V(.62, .75, 0)), RING = pose(new V(-1.3, 1.85, .55), new V(.36, .92, -.2), new V(.9, -.36, 0)),
            ALMOST = pose(new V(-1.5, 2, .5), new V(-.08, 1, -.05), new V(1, .1, 0)),
            LOW = pose(new V(-.6, 1.2, .7), new V(-.35, -.45, .85), new V(0, .88, .45)), UP = pose(new V(-.2, 3.1, .5), new V(.08, 1, -.1), new V(0, .1, 1)),
            SAGGING = pose(new V(-.85, 1.35, .95), new V(-.12, -1, .1), new V(1, -.1, 0));

    private MineParts() {}

    /** Held level and swung around: negative angles are on its right. */
    static Motion.Pose swung(double degrees) {
        double a = Math.toRadians(degrees);
        V way = new V(Math.sin(a), -.06, Math.cos(a));
        return pose(way.mul(.8).add(new V(-.2, 1.65, .1)), way, new V(Math.cos(a), 0, -Math.sin(a)));
    }
    /** 5 slots, 3 more when it is cracked (0 to 1). It hangs from a point and swings around it. */
    static void bell(Canvas c, int slot, V top, Quat turn, double size, Look body, Look lip, Look light, double crack) {
        if (size < .05) return;
        part(c, slot, lip, top, turn, size, new V(0, -.05, 0), new V(.26, .2, .26));
        part(c, slot + 1, body, top, turn, size, new V(0, -.26, 0), new V(.6, .28, .6));
        part(c, slot + 2, body, top, turn, size, new V(0, -.6, 0), new V(.78, .5, .78));
        part(c, slot + 3, lip, top, turn, size, new V(0, -.94, 0), new V(1, .26, 1));
        part(c, slot + 4, crack > 0 ? light : IRON, top, turn, size, new V(0, -1.1, 0), new V(.24, .24, .24));
        if (crack <= 0) return;
        V[] line = {new V(.16, -.18, .3), new V(-.1, -.46, .415), new V(.12, -.74, .415), new V(-.04, -1.05, .52)};
        for (int i = 0; i < 3; i++) {
            double q = span(crack, i / 3.0, (i + 1) / 3.0);
            if (q > .02) c.beam(slot + 5 + i, light, top.add(turn.rotate(line[i].mul(size))), top.add(turn.rotate(line[i].lerp(line[i + 1], q).mul(size))), .09 * size);
        }
    }
    private static void part(Canvas c, int slot, Look look, V at, Quat turn, double size, V place, V scale) {
        c.model(slot, look, at.add(turn.rotate(place.mul(size))), scale.mul(size), turn);
    }
    /** 7 slots. The hand holds it in the lower half; the face is the side of the point that strikes. */
    static void pick(Canvas c, int slot, Motion.Pose pose, double size) {
        V way = pose.way(), edge = pose.face().sub(way.mul(pose.face().dot(way))).unit(), hand = pose.at(), head = hand.add(way.mul(1.75 * size));
        Quat turn = Quat.look(edge, way);
        column(c, slot, WOOD, hand.sub(way.mul(.9 * size)), way, 2.75 * size, .13 * size, 0);
        c.model(slot + 1, IRON, head, new V(.27, .36, .34).mul(size), turn);
        for (int i = 0; i < 2; i++) {
            V side = edge.mul(i == 0 ? 1 : -1), bend = head.add(side.mul(.58 * size)).sub(way.mul(.07 * size)), tip = head.add(side.mul(1.12 * size)).sub(way.mul(.34 * size));
            limb(c, slot + 2 + i * 2, GOLD, head, bend, way, .28 * size, .2 * size);
            limb(c, slot + 3 + i * 2, SHINE, bend.sub(side.mul(.05 * size)), tip, way, .17 * size, .14 * size);
        }
        c.model(slot + 6, IRON, hand.sub(way.mul(.9 * size)), new V(.2, .2, .2).mul(size), turn);
    }
    private static void limb(Canvas c, int slot, Look look, V from, V to, V up, double high, double wide) {
        V d = to.sub(from);
        c.model(slot, look, from.lerp(to, .5), new V(wide, high, d.length()), Quat.look(d, up));
    }
}
