package com.customrpg.mobs.ability;

import com.customrpg.mobs.combat.*;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;
import java.util.function.*;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * Where an attack would land if it were fixed now. Only a thin wire, so that everybody sees the difference when the
 * real warning takes its place.
 */
final class Outline implements Effect {
    private final Supplier<Shape> area;
    private final V origin;
    private final int ticks;
    private final Look wire;
    private final DoubleBinaryOperator ground;

    Outline(Supplier<Shape> area, V origin, int ticks, Theme theme, DoubleBinaryOperator ground) {
        this.area = area;
        this.origin = origin;
        this.ticks = ticks;
        this.ground = ground;
        wire = Palette.of(theme).glass();
    }
    @Override public int duration() { return ticks; }
    @Override public double extent() { return 32; }
    @Override public int modelBudget() { return 64; }
    @Override public void frame(int age, Canvas canvas) {
        Shape shape = area.get();
        V along = shape.direction(), left = new V(along.z(), 0, -along.x());
        double width = .035 + .035 * out(span(age, 0, 5)) + .012 * Math.sin(age * .9);
        int slot = 0;
        for (List<V> border : shape.borders()) {
            List<V> points = new ArrayList<>();
            for (V point : border) {
                V at = shape.at().add(left.mul(point.x())).add(along.mul(point.z()));
                points.add(new V(at.x(), Math.clamp(ground.applyAsDouble(at.x(), at.z()), at.y() - 4, at.y() + 4) + .05, at.z()).sub(origin));
            }
            path(canvas, slot, wire, points, width);
            slot += points.size();
        }
    }
}
