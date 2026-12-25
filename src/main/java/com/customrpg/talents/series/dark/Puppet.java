package com.customrpg.talents.series.dark;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxShapes;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

/**
 * A figure cut out of black paper. Its parts are thin slabs that turn around their joints in one plane. Every
 * part may have a thinner and slightly larger violet slab inside: it shows only where it sticks out, so together
 * they outline the whole cut-out, however the parts overlap.
 *
 * Paper coordinates: x to the side, y up from the feet, both in heights of the figure.
 */
final class Puppet {
    private final Canvas canvas; private final V feet, side, up, face; private final double wide, tall; private int slot;
    Look paper = DarkVfx.INK, rim = DarkVfx.SEAM; double thick = .05, edge = .035; boolean bare;

    /** The plane's +Z is the side to look at, its +Y points from the feet to the head. */
    Puppet(Canvas canvas, int slot, V feet, Quat plane, double wide, double tall) {
        this.canvas = canvas; this.slot = slot; this.feet = feet; this.wide = wide; this.tall = tall;
        side = plane.rotate(new V(1, 0, 0)); up = plane.rotate(V.UP); face = plane.rotate(V.FORWARD);
    }
    static Quat upright(V face) { return Quat.look(face, V.UP); }
    /** On the ground with the head toward a direction. */
    static Quat lying(V head) { return Quat.look(V.UP, head); }

    V at(double x, double y) { return at(x, y, 0); }
    /** A place in front of the paper by some blocks. */
    V at(double x, double y, double front) { return feet.add(side.mul(x * wide)).add(up.mul(y * tall)).add(face.mul(front)); }
    /** 2 slots, the second one for the rim. A straight piece between two points of the paper. */
    void piece(double x1, double y1, double x2, double y2, double width, boolean outlined) { slab(at(x1, y1), at(x2, y2), width * wide, outlined); }
    /** 2 slots. The same between two points in space, for limbs that leave the paper. */
    void slab(V from, V to, double width, boolean outlined) {
        V along = to.sub(from); double length = Math.max(.02, along.length()); int own = slot; slot += 2;
        // Every piece is drawn from the first frame on, however small: pieces that appear later would move a tick behind the others.
        if (width < .01) return;
        Quat turn = VfxShapes.orient(along.length() < .001 ? up : along, face);
        canvas.model(own, paper, from.lerp(to, .5), new V(width, length, thick), turn);
        if (outlined && !bare) canvas.model(own + 1, rim, from.lerp(to, .5), new V(width + edge * 2, length + edge * 2, thick * .45), turn);
    }
    /** 2 slots. A limb from a joint: angle 0 hangs down, positive swings to +x. Returns its other end. */
    V limb(V joint, double angle, double length, double width, boolean outlined) {
        V end = joint.add(new V(Math.sin(angle) * length, -Math.cos(angle) * length, 0));
        piece(joint.x(), joint.y(), end.x(), end.y(), width, outlined);
        return end;
    }
    void skip(int slots) { slot += slots; }

    /** 8 slots, 6 models. The flat shadow of any creature on two legs. */
    void shade(double nod) {
        piece(0, .75, Math.sin(nod) * -.25, .75 + Math.cos(nod) * .25, .25, true);
        piece(0, .36, 0, .76, .45, true);
        for (int s = -1; s <= 1; s += 2) piece(s * .105, .38, s * .12, 0, .15, false);
    }
    /** 4 slots, 3 models with an outline. The same from afar. */
    void blot(boolean outlined) { piece(0, 0, 0, 1, .26, false); piece(0, .36, 0, .76, .45, outlined); }
    /** 12 slots. Whoever stood there: head, trunk, arms and legs like any creature on two legs. The limbs may go without an outline. */
    void body(double nod, double left, double right, double stride, boolean outlined) {
        V neck = new V(0, .75, 0), crown = neck.add(new V(Math.sin(nod) * -.25, Math.cos(nod) * .25, 0));
        piece(neck.x(), neck.y(), crown.x(), crown.y(), .25, true);
        piece(0, .36, 0, .75, .26, true);
        limb(new V(.17, .74, 0), left, .37, .11, outlined);
        limb(new V(-.17, .74, 0), -right, .37, .11, outlined);
        limb(new V(.066, .38, 0), stride, .38, .115, outlined);
        limb(new V(-.066, .38, 0), -stride, .38, .115, outlined);
    }

    /** How a tailor stands or runs. Angles of arms and legs are measured from hanging straight down, forward is +x. */
    record Pose(double lean, double nod, double armA, double foreA, double armB, double foreB, double legA, double shinA, double legB, double shinB, double flare, double wind) {
        static Pose stand(double t) { return new Pose(0, .04 * Math.sin(t * .09), -.16 - .03 * Math.sin(t * .11), .1, .16 + .03 * Math.sin(t * .11 + 1), .1, -.07, 0, .07, 0, .17 + .02 * Math.sin(t * .13), .1 * Math.sin(t * .1)); }
        /** One stride takes a turn of the phase. */
        static Pose run(double phase) {
            double s = Math.sin(phase), k = Math.cos(phase);
            return new Pose(.34, .1, -.95 * s, 1.25, .95 * s, 1.25, .85 * s, -.55 + .5 * k, -.85 * s, -.55 - .5 * k, .12 + .05 * k, -1.15 + .18 * Math.sin(phase * 2));
        }
        Pose toward(Pose o, double t) {
            return new Pose(mix(lean, o.lean, t), mix(nod, o.nod, t), mix(armA, o.armA, t), mix(foreA, o.foreA, t), mix(armB, o.armB, t), mix(foreB, o.foreB, t),
                    mix(legA, o.legA, t), mix(shinA, o.shinA, t), mix(legB, o.legB, t), mix(shinB, o.shinB, t), mix(flare, o.flare, t), mix(wind, o.wind, t));
        }
        private static double mix(double a, double b, double t) { return a + (b - a) * t; }
    }
    /** 30 slots, 21 models. The caster's own shadow: a pointed hood, a long coat with split tails, a violet scarf in the wind. */
    void tailor(Pose p) {
        V hip = new V(0, .44, 0), neck = hip.add(new V(Math.sin(p.lean) * .36, Math.cos(p.lean) * .36, 0));
        V kneeA = limb(hip.add(new V(.045, 0, 0)), p.legA, .22, .085, false), kneeB = limb(hip.add(new V(-.045, 0, 0)), p.legB, .22, .085, false);
        limb(kneeA, p.legA + p.shinA, .23, .075, false); limb(kneeB, p.legB + p.shinB, .23, .075, false);
        // The coat hangs from the shoulders: a straight middle and two tails that flare.
        piece(neck.x(), neck.y(), hip.x(), hip.y() - .02, .2, false);
        limb(neck.add(new V(.055, -.01, 0)), -p.lean + p.flare, .5, .12, true); limb(neck.add(new V(-.055, -.01, 0)), -p.lean - p.flare, .54, .12, true);
        V shoulder = neck.sub(new V(0, .03, 0));
        V elbowA = limb(shoulder.add(new V(.1, 0, 0)), p.armA, .19, .085, false), elbowB = limb(shoulder.add(new V(-.1, 0, 0)), p.armB, .19, .085, false);
        limb(elbowA, p.armA + p.foreA, .2, .07, true); limb(elbowB, p.armB + p.foreB, .2, .07, true);
        // A square head and a square on its corner make a hood.
        double tilt = p.lean * .5 + p.nod;
        V way = new V(Math.sin(tilt), Math.cos(tilt), 0), head = neck.add(way.mul(.105)), brow = head.add(way.mul(.05)), tip = VfxMath.rotate(way, V.FORWARD, Math.PI / 4).mul(.085);
        piece(head.x() - way.x() * .09, head.y() - way.y() * .09, head.x() + way.x() * .09, head.y() + way.y() * .09, .175, true);
        piece(brow.x() - tip.x(), brow.y() - tip.y(), brow.x() + tip.x(), brow.y() + tip.y(), .17, true);
        Look cloth = paper; paper = DarkVfx.THREAD; thick += .015;
        V scarf = limb(neck, p.wind - .25, .2, .055, false);
        limb(scarf, p.wind - .75, .19, .045, false);
        paper = cloth; thick -= .015;
    }
}
