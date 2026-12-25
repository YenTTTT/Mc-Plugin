package com.customrpg.talents.series.frost;

import com.customrpg.talents.runtime.TalentRuntime.Preview;
import com.customrpg.talents.series.frost.FrostVfx.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;

import java.util.*;
import java.util.function.IntConsumer;

import static com.customrpg.talents.runtime.TalentRuntime.Stand.*;

/** Acts out every talent for the menu, with the effects of the real casts. All places are local to the stage. */
final class FrostDemo {
    private FrostDemo() {}

    /** A handful of crystals on a stage, told by a script when they begin, are lit and end. */
    private static final class Stage {
        final List<Crystal> crystals = new ArrayList<>();
        Crystal add(Kind kind, double x, double z, int born, int life) {
            Crystal crystal = new Crystal(kind, new V(x, 0, z), V.FORWARD, 11 + crystals.size() * 7L, born, life);
            crystal.age = -1; crystals.add(crystal);
            return crystal;
        }
        /** Draws only what has been born; the real crystals are kept the same way by the combat clock. */
        Timeline play(int duration, IntConsumer script) {
            Set<Crystal> live = new LinkedHashSet<>();
            return Timeline.of(duration).each(t -> {
                for (Crystal crystal : crystals) {
                    crystal.age = t - (int) crystal.born;
                    crystal.left = Math.clamp(1 - crystal.age / (double) crystal.life, 0, 1);
                    if (crystal.age >= crystal.life && crystal.ended < 0) crystal.ended = crystal.age;
                    if (crystal.age >= 0 && (crystal.ended < 0 || crystal.age - crystal.ended <= Crystal.BREAK)) live.add(crystal); else live.remove(crystal);
                }
                script.accept(t);
            }).add(0, new Field(null, live));
        }
    }
    /** Ice that closes around somebody nobody sees. */
    private static final class Frozen implements VfxRuntime.Effect {
        private final int ticks; private final MarkField.Spot spot = new MarkField.Spot(V.ZERO, 42);
        Frozen(int ticks) { this.ticks = ticks; }
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, VfxRuntime.Canvas c) {
            int count = Math.min(5, 1 + age / 4);
            if (count > spot.count) { spot.count = count; spot.since = 0; } else spot.since++;
            FrostVfx.frost(c, spot, age);
        }
    }
    private static V heart(Crystal crystal) { return crystal.at.add(new V(0, crystal.kind.heart, 0)); }

    static Preview of(String skill, long seed) {
        Stage stage = new Stage();
        Anchor anchor = new Anchor(V.ZERO);
        return switch (skill) {
            case "frost_shard" -> {
                Crystal a = stage.add(Kind.CLUSTER, 0, 6, 0, 46), b = stage.add(Kind.CLUSTER, 3.4, 8.5, 3, 44);
                Rays rays = new Rays(); V hand = new V(-.45, 1.24, .95);
                yield new Preview(stage.play(62, t -> {
                    if (t == 18) rays.lens(hand, heart(a).sub(hand));
                    if (t == 20) rays.ray(hand, heart(a), 0, 1);
                    if (t == 22) { a.lit = a.age; rays.ray(heart(a), heart(b), 0, .85).ray(heart(a), new V(-2.6, 1, 8), 0, .75).ray(heart(a), new V(-.6, 1, 10), 0, .75); }
                    if (t == 24) { b.lit = b.age; rays.ray(heart(b), new V(5.6, 1, 6.8), 0, .75); }
                }).add(18, rays), FEET);
            }
            case "frost_nova" -> {
                Thorns thorns = new Thorns(); stage.add(Kind.CLUSTER, 1.9, 9.3, 10, 40);
                yield new Preview(stage.play(66, t -> {
                    if (t >= 1 && t <= 8) { double z = t; thorns.grow(new V(Math.max(0, z - 3) * .34, 0, z)); }
                    if (t == 9) thorns.bloom(new V(1.8, 0, 8.6));
                }).add(0, thorns), FEET);
            }
            case "frost_step" -> {
                stage.add(Kind.STATUE, 0, 0, 0, 34);
                List<V> track = new ArrayList<>();
                for (int i = 0; i < 8; i++) track.add(new V(0, 0, .5 + i * Slide.PACE));
                yield new Preview(stage.play(66, t -> {}).add(0, new Slide(track)).add(34, new Burst(3)), AHEAD);
            }
            case "frost_mirror" -> {
                Mirrors mirrors = new Mirrors(anchor, 90); V goal = new V(0, 0, 1.8);
                Rays first = new Rays(), second = new Rays(); V foe = new V(1.6, 1, 6), other = new V(-3, 1, 4.6);
                stage.add(Kind.CLUSTER, 0, 1.8, 78, 30);
                yield new Preview(stage.play(124, t -> {
                    if (t == 30) anchor.phase |= 1; if (t == 32) first.ray(Mirrors.place(0, 30), foe, 0, .9);
                    if (t == 50) anchor.phase |= 1 << 3; if (t == 52) second.ray(Mirrors.place(3, 50), other, 0, .9);
                    if (t == 70) { mirrors.gather(goal); anchor.end(); }
                }).add(0, mirrors).add(32, first).add(52, second), FEET);
            }
            case "frost_lance" -> {
                Crystal a = stage.add(Kind.CLUSTER, 4, 2, 0, 60);
                yield new Preview(stage.play(86, t -> { if (t == 14) a.lit = a.age; }).add(14, new Cross(anchor, 34, .6, List.of(heart(a)))), AHEAD);
            }
            case "frost_blizzard" -> {
                stage.add(Kind.CLUSTER, 1.6, 1.2, 8, 70);
                yield new Preview(stage.play(108, t -> {}).add(0, new Frostwork(4, 4)), AHEAD);
            }
            case "frost_prism" -> {
                Crystal big = stage.add(Kind.PRISM, 0, 0, 0, 78);
                Rays rise = new Rays(), shot = new Rays(); V far = new V(0, 1.3, -6);
                yield new Preview(stage.play(94, t -> {
                    if (t == Crystal.PRISM_RISE) { big.lit = big.age; fan(rise, heart(big), 0); }
                    if (t == 44) shot.lens(far, heart(big).sub(far));
                    if (t == 46) shot.ray(far, heart(big), 0, 1);
                    if (t == 48) { big.lit = big.age; fan(shot, heart(big), .3); }
                }).add(Crystal.PRISM_RISE, rise).add(44, shot), AHEAD);
            }
            case "frost_crown" -> {
                // A demonstration has fewer models to spend than a fight, so the crystal waits for the star to melt.
                stage.add(Kind.CLUSTER, 0, 0, Crown.FALL + 27, 60);
                yield new Preview(stage.play(162, t -> {}).add(0, new Crown(7)), AHEAD);
            }
            case "frost_facets" -> {
                Crystal[] ring = new Crystal[5]; Rays rays = new Rays();
                for (int i = 0; i < 5; i++) { double a = i * Math.PI * 2 / 5; ring[i] = stage.add(Kind.CLUSTER, Math.sin(a) * 3, Math.cos(a) * 3, i * 4, 76 - i * 4); }
                yield new Preview(stage.play(92, t -> {
                    for (int i = 0; i < 5; i++) if (t == 36 + i * 2) { ring[i].lit = ring[i].age; rays.ray(heart(ring[i]), heart(ring[(i + 2) % 5]), 0, .9); }
                }).add(36, rays), AHEAD);
            }
            case "frost_splinter" -> new Preview(Timeline.of(76).add(0, new Frozen(24))
                    .add(24, new Shatter(List.of(new Shatter.Block(V.ZERO, .6, 1.8, List.of(new V(3, .4, 1), new V(-2.4, .4, 2.4), new V(.8, .4, -3.2)))))), AHEAD);
            case "frost_remnant" -> {
                stage.add(Kind.CLUSTER, 0, 0, 26, 50);
                yield new Preview(stage.play(94, t -> {}).add(0, new Frozen(24)).add(24, new Shatter(List.of(new Shatter.Block(V.ZERO, .6, 1.8, List.of())))), AHEAD);
            }
            default -> null;
        };
    }
    private static void fan(Rays rays, V from, double turn) { for (int i = 0; i < 3; i++) rays.ray(from, VfxMath.polar(4.6, turn + (i - 1) * .62, 1), i + 1, .75); }
}
