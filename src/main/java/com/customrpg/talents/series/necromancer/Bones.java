package com.customrpg.talents.series.necromancer;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;


/** The parts every skill of the necromancer is built from: real bones out of a few scaled blocks. */
final class Bones {
    private Bones() {}
    static final Look BONE = Look.block("bone_block[axis=y]"), PALE = Look.block("calcite"), DARK = Look.block("deepslate_tiles"), SLATE = Look.block("polished_deepslate"),
            VOID = Look.block("black_concrete"), SOUL = Look.block("soul_fire"), GHOST = Look.block("light_blue_stained_glass"), LIGHT = Look.block("sea_lantern"), EARTH = Look.block("soul_soil"), GRAVEL = Look.block("rooted_dirt");
    static final int CYAN = 0x54E6E8, DEEP = 0x14707E;
    static final V LEFT = new V(1, 0, 0);

    /** 1 slot. A slim tongue of soul fire standing on a point. */
    static void flame(Canvas c, int slot, V at, double height, double turn) {
        if (height > .03) c.model(slot, SOUL, at.add(new V(0, height * .5, 0)), new V(height * .52, height, height * .52), Quat.axis(V.UP, turn));
    }
    /** How large the sign of friendship is over a servant from bare earth and over one from a grave. */
    static final double SMALL = .3, LARGE = .44;
    /** 1 slot. A flame just above somebody's head tells the necromancer's dead from all the others. */
    static void sign(Canvas c, int slot, V feet, double size, double height, int age) { flame(c, slot, feet.add(new V(0, 2.16 * size + .04 * Math.sin(age * .15), 0)), height * (1 + .08 * Math.sin(age * .7)), age * .12); }
    /** 2 slots. A vanilla arrow: its picture twice, crosswise, with the point ahead. */
    static void arrow(Canvas c, int slot, V at, V way, double length) {
        if (length < .05 || way.length() < 1e-6) return;
        // In the picture it lies from the lower left to the upper right.
        Quat ahead = Quat.axis(LEFT, Math.PI / 2).mul(Quat.axis(V.FORWARD, ARROW_TILT));
        for (int i = 0; i < 2; i++) c.model(slot + i, ARROW, at, length * .75, Quat.look(way).mul(Quat.axis(V.FORWARD, Math.PI / 4 + i * Math.PI / 2)).mul(ahead));
    }
    private static final Look ARROW = Look.item("arrow").shaded();
    private static final double ARROW_TILT = Math.PI / 4;
    /** 10 slots. A skull with sockets, burning pupils, nose and a jaw that opens by an angle. Size is its height. */
    static void skull(Canvas c, int slot, Look bone, V at, Quat turn, double size, double jaw, double glow) {
        part(c, slot, bone, at, turn, size, 0, .06, -.04, .94, .46, .94, Quat.IDENTITY);
        part(c, slot + 9, bone, at, turn, size, 0, .33, -.1, .74, .3, .78, Quat.IDENTITY);
        part(c, slot + 1, PALE, at, turn, size, 0, -.17, .2, .72, .4, .5, Quat.IDENTITY);
        part(c, slot + 2, PALE, at, turn, size, 0, .13, .42, .9, .17, .2, Quat.axis(LEFT, .25));
        for (int side = -1; side <= 1; side += 2) {
            part(c, slot + (side < 0 ? 3 : 4), VOID, at, turn, size, side * .21, -.05, .42, .29, .24, .12, Quat.axis(V.FORWARD, side * .18));
            double eye = .13 * glow;
            if (eye > .01) part(c, slot + (side < 0 ? 5 : 6), LIGHT, at, turn, size, side * .2, -.04, .48, eye, eye, .04, Quat.axis(V.FORWARD, .78));
        }
        part(c, slot + 7, VOID, at, turn, size, 0, -.22, .44, .13, .14, .06, Quat.axis(V.FORWARD, .78));
        Quat open = Quat.axis(LEFT, jaw);
        V hinge = new V(0, -.36, -.12);
        V middle = hinge.add(open.rotate(new V(0, -.06, .34)));
        part(c, slot + 8, bone, at, turn, size, middle.x(), middle.y(), middle.z(), .62, .17, .72, open);
    }
    /** 4 slots: what is left of the skull when it is small or far away. */
    static void head(Canvas c, int slot, Look bone, V at, Quat turn, double size, double jaw) {
        part(c, slot, bone, at, turn, size, 0, .1, -.02, .92, .74, .92, Quat.IDENTITY);
        for (int side = -1; side <= 1; side += 2) part(c, slot + (side < 0 ? 1 : 2), VOID, at, turn, size, side * .22, .02, .42, .28, .26, .1, Quat.IDENTITY);
        Quat open = Quat.axis(LEFT, jaw);
        V middle = new V(0, -.3, -.1).add(open.rotate(new V(0, -.08, .3)));
        part(c, slot + 3, bone == DARK ? SLATE : PALE, at, turn, size, middle.x(), middle.y(), middle.z(), .64, .2, .68, open);
    }
    private static void part(Canvas c, int slot, Look look, V at, Quat turn, double size, double x, double y, double z, double w, double h, double d, Quat own) {
        if (size > .03) c.model(slot, look, at.add(turn.rotate(new V(x, y, z).mul(size))), new V(w, h, d).mul(size), turn.mul(own));
    }
    /** 1 slot. A bone between two points. Its grain runs along it. */
    static void bone(Canvas c, int slot, Look look, V from, V to, double width) {
        V way = to.sub(from);
        if (way.length() > .02 && width > .01) c.model(slot, look, from.lerp(to, .5), new V(width, way.length() + width * .4, width * .86), Quat.stand(way));
    }
    /** One slot per segment. A curved, tapering bone, drawn up to a share of its length. */
    static void rib(Canvas c, int slot, Look look, V a, V b, V d, V e, int segments, double width, double grown) {
        V before = a;
        for (int i = 0; i < segments; i++) {
            if (grown * segments <= i) return;
            V next = VfxMath.bezier(a, b, d, e, Math.min(grown, (i + 1.0) / segments));
            bone(c, slot + i, look, before, next, width * (1 - .55 * i / Math.max(1, segments - 1)));
            before = next;
        }
    }
    /** 5 slots. A skeletal hand: palm, three fingers and a thumb. Fingers point along +z of the turn, curl bends them down. */
    static void hand(Canvas c, int slot, Look look, V wrist, Quat turn, double size, double curl, int side) {
        c.model(slot, look, wrist.add(turn.rotate(new V(0, 0, .2 * size))), new V(.46, .16, .42).mul(size), turn);
        for (int i = 0; i < 3; i++) {
            Quat bend = turn.mul(Quat.axis(V.UP, (i - 1) * .22)).mul(Quat.axis(LEFT, curl));
            V root = wrist.add(turn.rotate(new V((i - 1) * .17 * size, 0, .4 * size)));
            bone(c, slot + 1 + i, PALE, root, root.add(bend.rotate(new V(0, 0, (i == 1 ? .62 : .54) * size))), .115 * size);
        }
        V thumb = wrist.add(turn.rotate(new V(side * .2 * size, 0, .12 * size)));
        bone(c, slot + 4, PALE, thumb, thumb.add(turn.mul(Quat.axis(V.UP, side * .9)).mul(Quat.axis(LEFT, curl * .8)).rotate(new V(0, 0, .42 * size))), .11 * size);
    }
}
