package com.customrpg.crown.boss;

import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * A suit of armour from blocks with joints: say where its hips are, where its spine points and where its hands are, and
 * knees and elbows follow. Move the poses with {@link Motion}. All places are measured on a figure of about five blocks
 * that looks along +z; the scale makes it smaller. A fight adds a head, clothes and weapons with {@link #part}.
 */
public final class Puppet {
    /**
     * One moment. The pose of the spine is where the hips are, where the spine points and where the chest looks.
     * Stride is the phase of the steps in radians; dissolve takes the figure away from the feet upward, 0 to 1.
     */
    public record Stance(Motion.Pose spine, V right, V left, double stride, double breath, double dissolve) {}
    /** What every piece is made of. */
    public record Suit(Look thigh, Look shin, Look boot, Look belt, Look waist, Look chest, Look shoulder, Look upper, Look fore) {}

    /** Slots that {@link #body} uses. */
    public static final int SLOTS = 15;
    private static final double THIGH = .98, SHIN = .98, UPPER = .82, FORE = .92;
    private final Canvas canvas;
    private final double scale;
    private final Stance stance;
    public final V hips, up, front, side;
    /** Local +y along the spine and +z to the front. */
    public final Quat turn;

    public Puppet(Canvas canvas, double scale, Stance stance) {
        this.canvas = canvas;
        this.scale = scale;
        this.stance = stance;
        up = stance.spine().way();
        hips = stance.spine().at().add(new V(0, stance.breath() * .3, 0));
        front = stance.spine().face().sub(up.mul(stance.spine().face().dot(up))).unit();
        side = up.cross(front).unit();
        turn = Quat.look(front, up);
    }
    /** A place on the spine, this far above the hips. */
    public V spine(double height) { return hips.add(up.mul(height)); }
    /** What is left at a height while the figure dissolves. */
    public double size(double height) {
        double low = Math.clamp(height / 5, 0, 1) * .55;
        return 1 - smooth(span(stance.dissolve(), low, low + .45));
    }
    public void part(int slot, Look look, V at, V shape, Quat rotation) {
        double size = size(at.y()) * scale;
        if (size > .03) canvas.model(slot, look, at.mul(scale), shape.mul(size), rotation);
    }
    public void limb(int slot, Look look, V from, V to, double width) {
        V along = to.sub(from);
        part(slot, look, from.lerp(to, .5), new V(width, along.length() + width * .5, width), Quat.stand(along));
    }
    /** Legs, trunk and arms. With low hips it goes down on one knee, with very low hips on both. */
    public void body(int slot, Suit suit) {
        boolean low = hips.y() < 1.5;
        for (int i = 0; i < 2; i++) {
            double hand = i == 0 ? 1 : -1, swing = stance.stride() + (i == 0 ? 0 : Math.PI);
            V hip = hips.add(side.mul(.34 * hand));
            V foot = low ? i == 0 && hips.y() > 1 ? new V(.45, .17, .8) : new V(.42 * hand, .2, -1.05) : new V(.46 * hand, .17 + Math.max(0, Math.cos(swing)) * .3, Math.sin(swing) * .62 - .05);
            V knee = low && foot.z() < 0 ? new V(.46 * hand, .24, .35) : joint(hip, foot, THIGH, SHIN, front);
            limb(slot + i, suit.thigh, hip, knee, .42);
            limb(slot + 2 + i, suit.shin, knee, foot, .46);
            part(slot + 4 + i, suit.boot, foot.add(new V(0, 0, .1)), new V(.5, .32, .78), Quat.IDENTITY);
        }
        double breath = stance.breath();
        part(slot + 6, suit.belt, spine(.12), new V(1.12, .2, .74), turn);
        part(slot + 7, suit.waist, spine(.5), new V(.94, .62, .62), turn);
        part(slot + 8, suit.chest, spine(1.12 + breath), new V(1.5, .78, .86), turn);
        for (int i = 0; i < 2; i++) {
            double hand = i == 0 ? 1 : -1;
            V shoulder = shoulder(hand), reach = i == 0 ? stance.left() : stance.right(), elbow = joint(shoulder, reach, UPPER, FORE, new V(hand * .7, -.6, -.5));
            part(slot + 9 + i, suit.shoulder, shoulder.add(up.mul(.14)), new V(.68, .4, .84), tilt(hand));
            limb(slot + 11 + i, suit.upper, shoulder, elbow, .34);
            limb(slot + 13 + i, suit.fore, elbow, reach, .4);
        }
    }
    /** @param hand 1 for the left, -1 for the right */
    public V shoulder(double hand) { return spine(1.36 + stance.breath()).add(side.mul(.88 * hand)); }
    public Quat tilt(double hand) { return turn.mul(Quat.axis(V.FORWARD, -.3 * hand)); }

    /** The knee or elbow between two ends of a limb. It bends toward the pole, and a limb that is too short stretches. */
    public static V joint(V from, V to, double first, double second, V pole) {
        V way = to.sub(from);
        double far = Math.max(.05, way.length()), stretch = Math.max(1, far / (first + second) * 1.001), a = first * stretch, b = second * stretch;
        double along = Math.clamp((a * a - b * b + far * far) / (2 * far), -a, a), off = Math.sqrt(Math.max(0, a * a - along * along));
        V unit = way.unit(), out = pole.sub(unit.mul(pole.dot(unit)));
        return from.add(unit.mul(along)).add(out.unit().mul(off));
    }
}
