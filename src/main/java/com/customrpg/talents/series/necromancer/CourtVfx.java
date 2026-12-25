package com.customrpg.talents.series.necromancer;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.necromancer.Bones.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * Everything lasting around one necromancer in a single thin effect: six places for flames, the graves, and a
 * small light in the chest of every servant. The series tells it what exists, the effect decides how it moves.
 */
final class CourtVfx {
    static final int LIFE = 5900, SINK = 12;
    static final class Grave {
        final Object key; final V at; final double turn; final long born; final int place;
        long gone = -1; double left = 1;
        Grave(Object key, V at, long born, int place) { this.key = key; this.at = at; this.born = born; this.place = place; turn = noise(Math.round(at.x() * 31 + at.z() * 17), 3) * 1.2 - .6; }
    }
    record Servant(Anchor at, boolean strong) {}
    long now;
    final List<Grave> graves = new ArrayList<>();
    final List<Servant> servants = new ArrayList<>();
    private final long[] fresh = new long[NecromancerSeries.FLAMES], spent = new long[NecromancerSeries.FLAMES];
    private int burning;

    void burn(int count) {
        while (burning < Math.min(count, NecromancerSeries.FLAMES)) fresh[burning++] = now;
        while (burning > count) spent[--burning] = now;
    }
    void dig(Object key, V at, long born) {
        int place = 0;
        for (int i = 0; i < graves.size(); i++) if (graves.get(i).place == place) { place++; i = -1; }
        graves.add(new Grave(key, at, born, place));
    }
    boolean empty() { return burning == 0 && graves.isEmpty() && servants.isEmpty(); }
    Effect effect(Anchor caster) { return new Court(caster); }

    private final class Court extends TrackedEffect {
        Court(Anchor caster) { super(caster, LIFE, 8); }
        @Override public double extent() { return 30; }
        @Override public int modelBudget() { return 50; }
        @Override protected void draw(int age, double closing, Canvas c) {
            graves.removeIf(grave -> grave.gone >= 0 && now - grave.gone > SINK);
            double open = 1 - closing;
            for (int i = 0; i < NecromancerSeries.FLAMES; i++) {
                double a = age * .075 + i * Math.PI / 3, bob = Math.sin(age * .16 + i * 2.1) * .09;
                if (i < burning) {
                    double grown = pop(span(now - fresh[i], 0, 7));
                    // It rises out of the ground and swings onto its orbit.
                    V at = VfxMath.polar(1.3 + .5 * (1 - grown), a, .1 + .62 * grown + bob);
                    flame(c, i, at.sub(new V(0, .2, 0)), (.52 + .07 * Math.sin(age * .7 + i)) * grown * open, age * .11 + i);
                    if (now == fresh[i]) { burst(c, Layer.BODY, ParticleKind.SOUL_FLAME, at, 5, .05); c.sound(Layer.BODY, "particle.soul_escape", .7f, 1.1f + i * .08f); }
                } else if (spent[i] > 0 && now - spent[i] < 7) {
                    double t = span(now - spent[i], 0, 7);
                    flame(c, i, VfxMath.polar(1.3 + .9 * t, a, .5 + 1.1 * in(t)), .6 * (1 - t), age * .3);
                }
            }
            for (Grave grave : graves) {
                V at = grave.at.sub(anchor.at());
                if (at.length() > 27) continue;
                int slot = 10 + grave.place * 3;
                double up = pop(span(now - grave.born, 0, 9)), down = grave.gone < 0 ? 0 : in(span(now - grave.gone, 0, SINK)), size = Math.min(up, 1 - down) * open;
                if (size < .03) continue;
                Quat turn = Quat.axis(V.UP, grave.turn);
                double tilt = .12 + .1 * jitter(Math.round(grave.turn * 1000), 1) + down * 1.1;
                c.model(slot, EARTH, at.add(new V(0, .05 * size, 0)), new V(.82, .2 * size, 1.45 * (.4 + .6 * size)), turn);
                c.model(slot + 1, DARK, at.add(turn.rotate(new V(0, -.5 + .94 * size, .62))), new V(.66, .95, .17), turn.mul(Quat.axis(LEFT, tilt)).mul(Quat.axis(V.FORWARD, .08 * jitter(7, grave.place))));
                // The flame is the clock: it burns down with the grave.
                flame(c, slot + 2, at.add(turn.rotate(new V(0, .1, -.1))), (.26 + .5 * grave.left) * size, age * .06 + grave.place);
                if (now - grave.born == 1) { for (int i = 0; i < 8; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, "soul_soil"), at.add(VfxMath.polar(.5, i, .2))); c.soundAt(Layer.BODY, at, "block.rooted_dirt.break", .8f, .6f); }
            }
            for (int i = 0; i < Math.min(5, servants.size()); i++) {
                Servant servant = servants.get(i);
                V at = servant.at.at().sub(anchor.at());
                if (at.length() > 27) continue;
                flame(c, 100 + i, at.add(new V(0, servant.strong ? 1.25 : .98, 0)), (servant.strong ? .7 : .5) * open, age * .2 + i);
                if (servant.strong && (age + i * 5) % 12 == 0) c.point(Layer.DECORATION, Paint.moving(ParticleKind.SOUL_FLAME, V.UP, .03), at.add(new V(0, 2.2, 0)));
            }
        }
    }
}
