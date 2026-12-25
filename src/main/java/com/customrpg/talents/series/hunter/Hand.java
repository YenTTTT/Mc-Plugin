package com.customrpg.talents.series.hunter;

import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * A hand of aura: palm, cuff, four fingers with two joints and a thumb. It can close to a fist, open, or point.
 * Directions: the fingers point along one axis, the palm faces another; the thumb sits on the side of fingers x palm,
 * which makes it a right hand, or on the other side for a left one.
 */
final class Hand {
    /** Slots one hand takes. */
    static final int SLOTS = 12;
    private static final double[] LENGTH = {.43, .48, .44, .35};
    /** What a hand is made of. The knuckle is the first joint of every finger: the part that hits when the hand is a fist. */
    record Skin(Look palm, Look knuckle, Look tip, Look cuff) {}
    private Hand() {}

    /** All fingers bent alike: 0 is flat, 1 a fist. */
    static void draw(Canvas c, int slot, Skin skin, V at, V fingers, V palm, double size, double curl, double spread, int side) {
        draw(c, slot, skin, at, fingers, palm, size, new double[]{curl, curl, curl, curl, curl}, spread, side);
    }
    /** Curl holds the thumb first, then index finger to little finger. Size is about the length from wrist to fingertip. */
    static void draw(Canvas c, int slot, Skin skin, V at, V fingers, V palm, double size, double[] curl, double spread, int side) {
        if (size < .03) return;
        Quat turn = orient(fingers, palm);
        c.model(slot, skin.palm, at, new V(.52, .5, .19).mul(size), turn);
        c.model(slot + 1, skin.cuff, at.add(turn.rotate(new V(0, -.31, 0).mul(size))), new V(.44, .16, .26).mul(size), turn);
        for (int i = 0; i < 4; i++) {
            double bend = .06 + curl[i + 1] * 1.48, fold = bend + .04 + curl[i + 1] * 1.6, fan = (1.5 - i) * spread * (1 - curl[i + 1]) * side, length = LENGTH[i] * size;
            V root = new V((.195 - .13 * i) * side, .23, .01).mul(size);
            V first = new V(Math.sin(fan) * Math.cos(bend), Math.cos(fan) * Math.cos(bend), Math.sin(bend)), second = new V(Math.sin(fan) * Math.cos(fold), Math.cos(fan) * Math.cos(fold), Math.sin(fold));
            V joint = root.add(first.mul(length * .54));
            bone(c, slot + 2 + i * 2, skin.knuckle, at, turn, root, first, length * .6, .126 * size, .15 * size);
            // Folded fingertips press into the palm, so a fist has no hollow in it.
            double full = Math.max(0, curl[i + 1] - .5) * 2;
            bone(c, slot + 3 + i * 2, skin.tip, at, turn, joint.add(new V(0, -.02, -.075).mul(size * full)), second, length * (.5 + .12 * full), .118 * size, (.12 + .13 * full) * size);
        }
        double t = curl[0];
        V root = new V(.25 * side, -.13, .03).mul(size);
        // Closed, the thumb lies across the folded fingers.
        V first = new V(.66 * side, .74, .12).lerp(new V(.1 * side, .5, .9), t).unit(), second = new V(.4 * side, .9, .14).lerp(new V(-1 * side, .34, .05), t).unit();
        bone(c, slot + 10, skin.knuckle, at, turn, root, first, .28 * size, .15 * size, .15 * size);
        bone(c, slot + 11, skin.tip, at, turn, root.add(first.mul(.24 * size)), second, (.25 + .07 * t) * size, .13 * size, .13 * size);
    }
    /** 6 slots. A plain hand for a crowd of hands: palm, four straight fingers, thumb. */
    static void plain(Canvas c, int slot, Look palm, Look finger, V at, V fingers, V face, double size, double bend, double spread, int side) {
        if (size < .03) return;
        Quat turn = orient(fingers, face);
        c.model(slot, palm, at, new V(.54, .52, .22).mul(size), turn);
        for (int i = 0; i < 4; i++) {
            double fan = (1.5 - i) * spread * side;
            bone(c, slot + 1 + i, finger, at, turn, new V((.2 - .133 * i) * side, .22, .01).mul(size), new V(Math.sin(fan) * Math.cos(bend), Math.cos(fan) * Math.cos(bend), Math.sin(bend)), LENGTH[i] * 1.02 * size, .125 * size, .16 * size);
        }
        bone(c, slot + 5, finger, at, turn, new V(.24 * side, -.14, .03).mul(size), new V(.6 * side, .78, .12).unit(), .46 * size, .15 * size, .16 * size);
    }
    /** 4 slots. The least that still reads as a hand: palm, two pairs of fingers, thumb. */
    static void small(Canvas c, int slot, Look palm, Look finger, V at, V fingers, V face, double size, double spread, int side) {
        if (size < .03) return;
        Quat turn = orient(fingers, face);
        c.model(slot, palm, at, new V(.54, .52, .22).mul(size), turn);
        for (int i = 0; i < 2; i++) bone(c, slot + 1 + i, finger, at, turn, new V((.13 - .26 * i) * side, .22, .01).mul(size), new V(Math.sin((.5 - i) * 2 * spread * side), Math.cos(spread), .05).unit(), .48 * size, .22 * size, .16 * size);
        bone(c, slot + 3, finger, at, turn, new V(.24 * side, -.14, .03).mul(size), new V(.6 * side, .78, .12).unit(), .46 * size, .15 * size, .16 * size);
    }
    private static void bone(Canvas c, int slot, Look look, V at, Quat turn, V from, V way, double length, double wide, double thick) {
        // The back of a finger keeps facing away from the palm while it bends.
        V face = new V(0, -way.z(), way.y());
        c.model(slot, look, at.add(turn.rotate(from.add(way.mul(length / 2)))), new V(wide, length, thick), turn.mul(orient(way, face.length() < .05 ? V.FORWARD : face)));
    }
}
