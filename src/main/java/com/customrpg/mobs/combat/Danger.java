package com.customrpg.mobs.combat;

import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;
import java.util.function.DoubleBinaryOperator;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * Where an attack will land and when. The border stays, a second line travels through the area and reaches it on the
 * tick of the strike. Every monster, boss and event uses this one language, so players learn it once.
 */
public final class Danger implements Effect {
    public enum Tone {
        /** Get out. Drawn in the colours of the monster. */
        HARM,
        /** Stand here to be safe. */
        SAFE,
        /** Somebody has to stand here. */
        SOAK
    }
    private static final int FADE = 4, FRONT_SLOT = 42;
    private final Shape shape;
    private final int ticks, color, front;
    private final DoubleBinaryOperator ground;
    private final List<List<V>> borders;
    private final V left, origin;
    private final Map<Long, Double> heights = new HashMap<>();

    /** @param ground height of the floor at a world x and z; the lines are laid on it */
    public Danger(Shape shape, int ticks, Theme theme, Tone tone, DoubleBinaryOperator ground) {
        if (ticks < 2 || ticks > 400) throw new IllegalArgumentException("地上的預警要在 2 到 400 刻之間，現在是 " + ticks);
        this.shape = shape;
        this.ticks = ticks;
        this.ground = ground;
        color = switch (tone) { case HARM -> theme.color(); case SAFE -> 0x58D68D; case SOAK -> 0xF5C542; };
        front = switch (tone) { case HARM -> theme.accent(); case SAFE -> 0xD6FFE4; case SOAK -> 0xFFF3C4; };
        left = new V(shape.direction().z(), 0, -shape.direction().x());
        origin = origin(shape);
        borders = shape.borders().stream().map(line -> line.stream().map(this::lay).toList()).toList();
    }
    /** Where the drawing is anchored: a lane in its middle, because the engine shows nothing farther than 32 blocks from there. */
    public static V origin(Shape shape) {
        return shape instanceof Shape.Lane lane ? lane.at().add(lane.direction().mul(lane.length() / 2)) : shape.at();
    }
    @Override public int duration() { return ticks + FADE; }
    @Override public V direction() { return shape.direction(); }
    @Override public double extent() {
        double reach = shape instanceof Shape.Lane lane ? Math.hypot(lane.length(), lane.width()) / 2 : shape.reach();
        return Math.clamp(reach + 4.5, 1, 32);
    }
    @Override public int modelBudget() { return 64; }

    /** Puts a local point onto the floor. */
    private V lay(V local) {
        V world = shape.at().add(left.mul(local.x())).add(shape.direction().mul(local.z()));
        long cell = (long) Math.floor(world.x() * 2) << 32 ^ (long) Math.floor(world.z() * 2) & 0xFFFFFFFFL;
        double height = heights.computeIfAbsent(cell, key -> Math.clamp(ground.applyAsDouble(world.x(), world.z()) - shape.at().y(), -4, 4));
        return new V(local.x(), height + .06, local.z() - origin.sub(shape.at()).length());
    }
    private static int line(Canvas canvas, int slot, List<V> points, int argb, double width) {
        for (int i = 1; i < points.size(); i++) {
            V along = points.get(i).sub(points.get(i - 1));
            if (along.length() < .02) continue;
            canvas.model(slot++, Look.sheet(argb), points.get(i - 1).lerp(points.get(i), .5),
                    new V(width, along.length() + width * .6, 1), orient(along, V.UP));
        }
        return slot;
    }
    @Override public void frame(int age, Canvas canvas) {
        double progress = span(age, 0, ticks - 1), gone = span(age, ticks, ticks + FADE);
        boolean struck = age >= ticks;
        int alpha = (int) ((struck ? 230 : 130 + 110 * progress) * (1 - gone) * out(span(age, -1, 3)));
        int slot = 0;
        for (List<V> border : borders)
            slot = line(canvas, slot, border, alpha << 24 | (struck ? 0xFFFFFF : color), (.14 + .1 * progress) * (1 - gone * .7));
        if (struck) return;
        List<V> moving = shape.front(progress).stream().map(this::lay).map(p -> p.add(new V(0, .02, 0))).toList();
        line(canvas, FRONT_SLOT, moving, (int) (90 + 130 * progress) << 24 | front, .1 + .12 * progress);
    }
}
