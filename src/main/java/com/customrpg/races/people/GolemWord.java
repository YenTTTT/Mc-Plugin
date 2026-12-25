package com.customrpg.races.people;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.races.people.PeopleShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Everything a golem has to say, in stone. */
final class GolemWord {
    private GolemWord() {}
    static final int HALT = 0, BEGONE = 1, WELL = 2;
    /** Ticks from the breath to the word. */
    static final int SAID = 9;
    private static final Look STONE = Look.block("polished_andesite"), PALE = Look.block("smooth_stone"), ROUGH = Look.block("cobblestone");
    /** The strokes of 停, 滾 and 嗯 as they are written: from x, y to x, y on a square of ten, y upwards. */
    private static final double[][][] STROKES = {
            {{2.5, 9.7, .3, 5.9}, {1.5, 7.4, 1.5, .1}, {6.6, 10, 6.6, 8.9}, {3.2, 8.6, 10, 8.6}, {4.5, 7.5, 8.7, 7.5}, {4.5, 5.9, 8.7, 5.9}, {4.5, 7.5, 4.5, 5.9}, {8.7, 7.5, 8.7, 5.9},
                    {3, 4.7, 10, 4.7}, {3, 4.7, 2.8, 3.4}, {10, 4.7, 9.8, 3.4}, {4.3, 3, 8.9, 3}, {6.6, 3, 6.6, .1}, {6.6, .1, 5.2, .8}},
            {{.5, 9.4, 1.8, 8.4}, {0, 6.7, 1.3, 5.8}, {.2, .4, 1.8, 3.8}, {6.2, 10.2, 6.2, 9.1}, {2.6, 8.8, 10, 8.8}, {5, 8.2, 3.2, 6.7}, {7.4, 8.2, 9.4, 6.7}, {4.7, 6.7, 7.9, 6.7}, {4.7, 5.1, 7.9, 5.1}, {4.7, 6.7, 4.7, 5.1}, {7.9, 6.7, 7.9, 5.1},
                    {5.5, 4.6, 2.3, 2.3}, {4.4, 3.4, 4.4, .2}, {4.4, .2, 6.3, 1.2}, {9.2, 4, 7.2, 2.8}, {5.9, 4.4, 10, .1}},
            {{0, 7.6, 2.5, 7.6}, {0, 4, 2.5, 4}, {0, 7.6, 0, 4}, {2.5, 7.6, 2.5, 4}, {3.9, 9.9, 9.7, 9.9}, {3.9, 4.3, 9.7, 4.3}, {3.9, 9.9, 3.9, 4.3}, {9.7, 9.9, 9.7, 4.3},
                    {5, 7.9, 8.6, 7.9}, {6.8, 9.2, 6.7, 7.6}, {6.7, 7.6, 5, 5.4}, {6.9, 7.6, 8.7, 5.4}, {3.7, 2.9, 3.1, 1.1}, {4.9, 3.3, 5.3, .8}, {5.3, .8, 8.3, .5}, {8.3, .5, 8.7, 1.8}, {6.5, 3.4, 7, 2.3}, {9, 3.1, 10, 1.7}}};
    /** Where a word stands: over the heads of the enemies, ahead of the golem, and how large one tenth of it is. */
    static final double HIGH = 3.45, AHEAD = 7.4, UNIT = .215, EYES = 1.62;

    /** The strokes come out of the ground, join, and the word is said. 停 stands still and crumbles, 滾 rolls away over whoever is in its way, 嗯 comes back and lays itself around the golem. */
    static final class Letter implements Effect {
        private static final int GO = SAID + 9;
        private final int word; private final double range, angle, room;
        /** The angle is the whole opening, in radians. Room is 1 under the open sky and less where a wall is nearer: then the word is smaller and closer, and looks the same to the golem. */
        Letter(int word, double range, double angle, double room) { this.word = word; this.range = range; this.angle = angle; this.room = room; }
        @Override public int duration() { return SAID + (word == BEGONE ? 18 : 28); }
        @Override public void frame(int age, Canvas c) {
            double[][] strokes = STROKES[word]; double near = room * (word == WELL ? .55 : 1), size = UNIT * near, high = EYES + (HIGH - EYES) * near, ahead = AHEAD * near;
            double press = age < SAID ? 0 : .22 * Math.max(0, 1 - (age - SAID) / 4.0), leave = span(age, word == BEGONE ? SAID + 2 : GO, word == BEGONE ? SAID + 13 : GO + 12);
            V middle = new V(0, high, ahead); Quat roll = Quat.IDENTITY; double shrink = 1;
            if (word == BEGONE && leave > 0) { middle = new V(0, high + (size * 5.5 - high) * out(Math.min(1, leave * 2)), ahead + Math.max(2, range + 1.5 - ahead) * room * leave); roll = Quat.axis(LEFT, leave * Math.PI * 2.5); shrink = 1 - in(span(leave, .55, 1)); }
            for (int i = 0; i < strokes.length; i++) {
                double[] s = strokes[i]; double t = out(span(age, i * 2.0 / strokes.length, SAID - 4)), width = size * .86 * (1 + press) * shrink, grow = (1 + press) * size * shrink;
                V from = new V(5 - s[0], s[1] - 5, 0).mul(grow), to = new V(5 - s[2], s[3] - 5, 0).mul(grow), centre = from.lerp(to, .5), way = to.sub(from);
                V start = VfxMath.polar(1.5 + 2.4 * noise(c.seed(), i), (noise(c.seed(), i + 30) - .5) * 1.6, -.4).add(new V(0, 0, ahead * .5));
                V at = start.lerp(middle.add(roll.rotate(centre)), t); Quat turn = roll.mul(Quat.axis(scatter(c.seed(), i), (1 - t) * 3)).mul(Quat.stand(way));
                double length = way.length() + width * .9, thick = width * (.4 + .6 * t);
                if (word == HALT && leave > 0) { double fall = Math.max(0, age - GO - 4 * noise(c.seed(), i + 60)); at = at.add(new V(0, -.05 * fall * fall, 0)); turn = Quat.axis(scatter(c.seed(), i), fall * .12).mul(turn); thick *= 1 - in(leave); length *= 1 - .5 * leave; if (at.y() < 0) continue; }
                if (word == WELL && leave > 0) { double a = i * Math.PI * 2 / strokes.length, home = smooth(span(leave, 0, .6)); V place = VfxMath.polar(1.1, a, .95 - .7 * span(leave, .6, 1)); at = at.lerp(place, home); turn = turn.slerp(Quat.IDENTITY, home); length = length * (1 - home) + .42 * home; thick *= 1 - in(span(leave, .6, 1)); }
                if (thick < .015 || length < .02) continue;
                c.model(i, i % 4 == 3 ? ROUGH : i % 2 == 0 ? PALE : STONE, at, new V(thick, length * (.5 + .5 * t), thick), turn);
            }
            if (word != WELL) ground(c, age - SAID);
            if (age == 0) c.sound(Layer.WARNING, "block.stone.break", .6f, .5f);
            if (age != SAID) return;
            c.sound(Layer.IMPACT, word == WELL ? "entity.villager.ambient" : "entity.villager.no", 1f, .5f); c.sound(Layer.IMPACT, word == BEGONE ? "entity.ravager.roar" : "block.anvil.land", word == BEGONE ? .7f : .35f, .5f);
            c.sound(Layer.BODY, word == HALT ? "entity.iron_golem.damage" : "block.stone.place", .8f, .5f);
            for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "stone"), middle.add(new V(jitter(c.seed(), i) * size * 5, jitter(c.seed(), i + 20) * size * 5, -.2)));
        }
        /** Slabs along the edge of what the word reaches: 停 makes them stand up all at once, with 滾 they run outwards. */
        private void ground(Canvas c, int t) {
            if (t < 0) return;
            for (int i = 0; i < 13; i++) {
                double a = i < 8 ? (i % 2 == 0 ? -.5 : .5) * angle : ((i - 8) / 4.0 - .5) * angle * .8, far = i < 8 ? range * (.3 + .22 * (i / 2)) : range;
                double wait = word == HALT ? 0 : far * .9, up = out(span(t, wait, wait + 2)) * (1 - in(span(t, wait + (word == HALT ? 13 : 4), wait + (word == HALT ? 20 : 9))));
                if (up < .03) continue;
                c.model(20 + i, i % 3 == 0 ? ROUGH : STONE, VfxMath.polar(far, a, .3 * up - .1), new V(.7, .62 * up, .2), Quat.look(VfxMath.polar(1, a, 0)).mul(Quat.axis(LEFT, word == HALT ? 0 : .5)));
            }
            if (t == 0) for (int i = 0; i < 20; i++) c.point(Layer.OUTLINE, Paint.of(ParticleKind.CLOUD), VfxMath.polar(range, (i / 19.0 - .5) * angle, .15));
        }
    }
    /** Stone closes around the feet of whoever heard 停. */
    static final class Stones implements Effect {
        private static final int MOST = 10;
        private final List<V> feet; private final V from, facing; private final int ticks;
        Stones(List<V> feet, V from, V facing, int ticks) { this.feet = feet; this.from = from; this.facing = facing; this.ticks = ticks; }
        @Override public int duration() { return ticks + 8; }
        @Override public void frame(int age, Canvas c) {
            Frame golem = Frame.facing(from, facing, 0); double up = pop(span(age, 0, 4)) * (1 - in(span(age, ticks, ticks + 8)));
            if (up < .03) return;
            for (int i = 0; i < Math.min(MOST, feet.size()); i++) for (int k = 0; k < 4; k++) {
                double a = k * Math.PI / 2 + i;
                c.model(i * 4 + k, k % 2 == 0 ? ROUGH : STONE, golem.local(feet.get(i)).add(VfxMath.polar(.42, a, .16 * up)), new V(.46, .42 * up, .2), Quat.look(VfxMath.polar(1, a, 0)).mul(Quat.axis(LEFT, -.35)));
            }
        }
    }
}
