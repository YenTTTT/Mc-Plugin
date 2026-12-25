package com.customrpg.talents.series.sukuna;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;
import static com.customrpg.talents.series.sukuna.SukunaVfx.*;

/** A hair on the ground around its maker, with a breath of red standing on it. Nothing moves until somebody crosses it. */
final class CircleVfx extends TrackedEffect {
    /** What the line has done. The combat side adds, the effect reads. Places are seen from the middle, along the axes of the world. */
    static final class Scene {
        private static final class Touch { final V body; final int place; int since = -1; Touch(V body, int place) { this.body = body; this.place = place; } }
        private final Deque<Touch> touches = new ArrayDeque<>(); private int made;
        void touch(V body) { if (touches.size() == TOUCHES) touches.poll(); touches.add(new Touch(body, made++ % TOUCHES)); }
    }
    private static final int PARTS = 16, TOUCHES = 4, LIFE = 11;
    private static final Look GLOW = Look.sheet(0x30FF4358), LIT = Look.sheet(0x60FFFFFF);
    private final double radius; private final Scene scene;

    CircleVfx(Anchor middle, double radius, int ticks, Scene scene) { super(middle, ticks + 10, 8); this.radius = radius; this.scene = scene; }
    @Override public V direction() { return null; }
    @Override public int modelBudget() { return PARTS * 2 + 4 + TOUCHES * 6; }
    @Override protected void draw(int age, double closing, Canvas c) {
        scene.touches.removeIf(touch -> touch.since >= 0 && age - touch.since >= LIFE);
        for (var touch : scene.touches) if (touch.since < 0) {
            touch.since = age;
            c.soundAt(Layer.IMPACT, touch.body, "item.trident.hit", .7f, 1.7f); c.soundAt(Layer.IMPACT, touch.body, "item.shears.snip", 1f, 1.3f);
        }
        // Two ends run around and meet; when it is over the line comes apart at its joints.
        double drawn = smooth(span(age, -1, Circle.DRAWN)) * Math.PI, gone = in(closing), chord = 2 * radius * Math.sin(Math.PI / PARTS);
        for (int i = 0; i < PARTS; i++) {
            double a = (i + .5) * Math.PI * 2 / PARTS, along = Math.min(a, Math.PI * 2 - a);
            if (along > drawn + .1) continue;
            double lit = age < Circle.DRAWN && drawn - along < .5 ? 1 : lit(age, a);
            V out = VfxMath.polar(1, a, 0), way = V.UP.cross(out), at = out.mul(radius * Math.cos(Math.PI / PARTS));
            double length = chord * (1 - gone), high = .3 + .16 * lit;
            c.model(i, WHITE, at.add(new V(0, .035 + .02 * lit, 0)), new V(.018 + .03 * lit, .05 + .05 * lit, length), Quat.look(way));
            c.model(PARTS + i, lit > .5 ? LIT : GLOW, at.add(new V(0, high / 2, 0)), new V(length, high, 1), Quat.look(out.mul(-1), V.UP));
        }
        // Four notches wander around it as slowly as the hands of a clock.
        for (int i = 0; i < 4; i++) {
            V out = VfxMath.polar(1, i * Math.PI / 2 + age * .012, .03);
            double size = .32 * pop(span(age, Circle.DRAWN - 1, Circle.DRAWN + 5)) * (1 - gone);
            if (size > .02) c.beam(PARTS * 2 + i, SLIT, out.scale(new V(radius - size, 1, radius - size)), out.scale(new V(radius + size, 1, radius + size)), .035);
        }
        int slot = PARTS * 2 + 4;
        for (var touch : scene.touches) {
            int t = age - touch.since, own = slot + 6 * touch.place;
            V flat = new V(touch.body.x(), 0, touch.body.z()), out = flat.length() < .1 ? V.FORWARD : flat.unit(), side = V.UP.cross(out);
            // In front of his chest, as his maker sees him.
            V line = out.mul(radius).add(new V(0, touch.body.y(), 0)), chest = touch.body.sub(out.mul(Math.min(.4, flat.length() * .5)));
            // Two strokes where he is, and one that reaches out of the line when he is not standing on it.
            flash(c, own, chest, side.add(new V(0, .3, 0)).unit(), out, 3, .045, t, LIFE);
            flash(c, own + 2, chest, side.add(new V(0, -.75, 0)).unit(), out, 2.2, .035, t - 1, LIFE - 2);
            V in = touch.body.sub(line);
            if (in.length() > .7 && t < 8) flash(c, own + 4, new V(line.x(), .3, line.z()).lerp(chest, .5), chest.sub(new V(line.x(), .3, line.z())).unit(), V.UP, in.length() + .6, .03, t, 8);
        }
        if (age == 0) c.sound(Layer.WARNING, "item.trident.return", .7f, .8f);
        if (age == Circle.DRAWN) c.sound(Layer.BODY, "block.amethyst_block.resonate", .7f, 1.8f);
    }
    /** A glint leaves every crossing to both sides and runs out on the far side. */
    private double lit(int age, double angle) {
        double most = 0;
        for (var touch : scene.touches) {
            int t = age - touch.since;
            double turn = Math.abs(Math.IEEEremainder(angle - Math.atan2(touch.body.x(), touch.body.z()), Math.PI * 2));
            most = Math.max(most, Math.max(0, 1 - Math.abs(turn - t * .3) / .5) * (1 - t / (double) LIFE));
        }
        return most;
    }
}
