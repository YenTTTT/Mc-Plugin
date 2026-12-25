package com.customrpg.talents.series.frost;

import com.customrpg.talents.runtime.TalentRuntime.Preview;
import com.customrpg.talents.series.frost.FrostVfx.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;

import java.util.*;
import java.util.function.*;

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
    /** Somebody nobody sees walks about; the frost at his feet shows where he is. */
    private record Walker(int ticks, IntFunction<V> at, IntUnaryOperator layers, MarkField.Spot spot) implements VfxRuntime.Effect {
        Walker(int ticks, IntFunction<V> at, IntUnaryOperator layers) { this(ticks, at, layers, new MarkField.Spot(V.ZERO, 42)); }
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, VfxRuntime.Canvas c) {
            int count = layers.applyAsInt(age);
            if (count > spot.count) { spot.count = count; spot.since = 0; } else spot.since++;
            if (count > 0) FrostVfx.frost(c.child(0, at.apply(age), null), spot, age);
        }
    }
    /** A bit of wall for light to come back from. */
    private record Wall(int ticks, V at) implements VfxRuntime.Effect {
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, VfxRuntime.Canvas c) {
            double up = VfxShapes.pop(VfxShapes.span(age, 0, 6)) * (1 - VfxShapes.in(VfxShapes.span(age, ticks - 8, ticks)));
            for (int i = 0; i < 6 && up > .05; i++) c.model(i, VfxRuntime.Look.block(i % 4 == 1 ? "cracked_stone_bricks" : "stone_bricks"), at.add(new V(i % 3 - 1, (i / 3 + .5) * up, 0)), new V(1, up, .5), VfxMath.Quat.IDENTITY);
        }
    }
    /** An effect at a place that is known only when it begins. */
    private record Moved(VfxRuntime.Effect effect, Supplier<V> at) implements VfxRuntime.Effect {
        @Override public int duration() { return effect.duration(); }
        @Override public V offset() { return at.get(); }
        @Override public void frame(int age, VfxRuntime.Canvas c) { effect.frame(age, c); }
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
            case "frost_block" -> {
                Rays answer = new Rays(); V heart = new V(0, Kind.BLOCK.heart, 0);
                yield new Preview(stage.play(84, t -> {
                    if (t == 20 || t == 36) anchor.phase++;
                    if (t == 21) answer.ray(heart, new V(1.8, 1, 5), 0, .75).ray(heart, new V(-3, 1, 4), 0, .75);
                    if (t == 50) anchor.end();
                }).add(0, new Casing(anchor, 60)).add(21, answer).add(50, new Thaw(3)), AHEAD);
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
            case "frost_zero" -> {
                double radius = 8; int stop = Stasis.SPREAD + 70;
                Stasis stasis = new Stasis(radius, stop); Rays rays = new Rays();
                V[] foes = {new V(-1.6, 0, 2.4), new V(2.8, 0, 1)};
                List<Anchor> held = new ArrayList<>();
                yield new Preview(Timeline.of(stop + 44).each(t -> {
                    if (t == 3) for (V foe : foes) { Anchor ice = new Anchor(foe); held.add(ice); stasis.close(ice, foe, .6, 1.8); }
                    if (t == 14) stasis.drop(new V(2, 2.4, -3));
                    if (t == 28) rays.ray(foes[0].add(new V(0, 1, 0)), foes[1].add(new V(0, 1, 0)), 0, .9);
                    if (t > 20) for (int i = 0; i < held.size(); i++) held.get(i).value = Math.min(1, Math.max(0, (t - 20 - i * 6) / (34.0 + i * 14)));
                    if (t == stop) stasis.end();
                }).add(0, stasis).add(28, rays).add(stop, new Onward(radius, 4)).add(stop, new Shatter(Arrays.stream(foes).map(foe -> new Shatter.Block(foe, 1, 1.8, List.of())).toList())), AHEAD);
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
            case "frost_slide" -> {
                List<FrostLane.Piece> pieces = new ArrayList<>();
                for (int i = 0; i < 12; i++) pieces.add(new FrostLane.Piece(0, FrostLane.HALF, FrostLane.HALF));
                FrostLane.View lane = new FrostLane.View(anchor, V.FORWARD, pieces, 104);
                Rays rays = new Rays(); V hand = new V(-.45, 1.24, .95);
                IntFunction<V> slides = t -> new V(.3, 0, Math.min(11.4, 2.5 + .5 * Math.max(0, t - 16)));
                yield new Preview(Timeline.of(118).each(t -> {
                    lane.laid = t * 1.5; lane.wakes.clear();
                    if (t == 16) lane.slip(slides.apply(t));
                    if (t > 16 && t < 34) lane.wakes.add(slides.apply(t));
                    if (t == 34) lane.thud(slides.apply(t));
                    if (t == 62) rays.lens(hand, new V(.05, -.05, 1));
                    if (t == 64) { rays.ray(hand, new V(.2, .7, 12), 0, 1); lane.shine(); }
                    if (t == 104) anchor.end();
                }).add(0, lane).add(10, new Walker(68, t -> slides.apply(t + 10), t -> t < 8 ? 0 : Math.min(5, 1 + (t - 8) / 4))).add(62, rays).add(78, new Shatter(List.of(new Shatter.Block(new V(.3, 0, 11.4), .6, 1.8, List.of())))), FEET);
            }
            case "frost_snowball" -> {
                V start = new V(0, 0, 1.4); Anchor roll = new Anchor(start);
                FrostSnowball.View ball = new FrostSnowball.View(roll, 72);
                Crystal glass = stage.add(Kind.CLUSTER, 3.2, 8.4, 0, 37);
                Rays rays = new Rays(); V[] place = {start}; double[] heading = {0, 0}; V[] end = {V.ZERO};
                Timeline line = stage.play(110, t -> {
                    if (t < 72) {
                        double size = Math.min(1, heading[1] / 18), pace = .3 + .12 * size;
                        heading[0] = t < 14 ? 0 : t < 30 ? heading[0] + .075 : heading[0] - .085; heading[1] += pace;
                        V way = VfxMath.polar(1, heading[0], 0); place[0] = place[0].add(way.mul(pace));
                        ball.move(place[0], FrostSnowball.radius(size), way, pace);
                        if (t == 12 || t == 52) { ball.legs++; ball.taken = true; heading[1] += 2; }
                        if (t == 37) { ball.glass++; heading[1] += 4; }
                        end[0] = place[0].add(new V(0, 1.2, 0));
                    }
                    if (t == 72) roll.end();
                    if (t == 74) rays.ray(end[0], end[0].add(new V(-4, -.4, 3)), 0, 1);
                }).add(0, ball, start).add(74, rays);
                yield new Preview(line.add(72, new Moved(new FrostSnowball.Splash(FrostSnowball.LARGE, FrostSnowball.LARGE + FrostSnowball.SPLASH), () -> place[0])), FEET);
            }
            case "frost_ring" -> {
                double radius = 5; FrostRing.View ring = new FrostRing.View(anchor, radius, new double[10], 116);
                Rays rays = new Rays().plain(); V far = new V(-1, 1.4, -8), bend = new V(-.7, 1.1, -4.95);
                IntFunction<V> walk = t -> new V(1.4, 0, Math.max(4.6, 8 - .12 * Math.max(0, t - 14)));
                yield new Preview(Timeline.of(130).each(t -> {
                    if (t == 40) ring.snap(walk.apply(t), .6, 32);
                    if (t == 82) rays.lens(far, bend.sub(far));
                    if (t == 84) rays.ray(far, new V(.6, .5, 4.6), 0, 1);
                    if (t == 86) { ring.flash(5); rays.ray(bend, new V(-3, 1, 1.5), 0, .75).ray(bend, new V(3, 1, -1), 0, .75); }
                    if (t == 116) anchor.end();
                }).add(0, ring).add(20, new Walker(62, t -> walk.apply(t + 20), t -> t < 2 ? 0 : t < 20 ? 1 : 3)).add(82, rays), AHEAD);
            }
            case "frost_shard_echo" -> {
                Rays wall = new Rays(), floor = new Rays(); V hand = new V(-.45, 1.24, .95), hit = new V(-2.4, 1, 8.7), dip = new V(1.6, .06, 6);
                yield new Preview(Timeline.of(84).each(t -> {
                    if (t == 14) wall.lens(hand, hit.sub(hand));
                    if (t == 16) wall.ray(hand, hit, 0, 1).pane(hit, new V(0, 0, -1));
                    if (t == 18) wall.ray(hit, new V(-5.6, 1, 1.4), 0, .8);
                    if (t == 46) floor.lens(hand, dip.sub(hand));
                    if (t == 48) floor.ray(hand, dip, 0, 1).pane(dip, V.UP);
                    if (t == 50) floor.ray(dip, new V(3.4, 1.3, 11.4), 0, .8);
                }).add(0, new Wall(78, new V(-2.4, 0, 9))).add(14, wall).add(46, floor), FEET);
            }
            case "frost_block_gift" -> new Preview(Timeline.of(84).each(t -> { if (t == 24 || t == 38) anchor.phase++; if (t == 50) anchor.end(); })
                    .add(0, new Handed(new V(0, 1.1, -5.2), new V(0, 1, 0))).add(3, new Casing(anchor, 60)).add(50, new Thaw(3)), AHEAD);
            case "frost_step_twin" -> {
                Crystal statue = stage.add(Kind.STATUE, 3.4, .6, 0, 58); statue.lens = true;
                Rays rays = new Rays(), twin = new Rays().plain(); V hand = new V(-.45, 1.24, .95), held = statue.at.add(FrostVfx.LENS_HAND), foe = new V(-.6, 1, 8);
                yield new Preview(stage.play(74, t -> {
                    for (int shot : new int[]{20, 44}) {
                        if (t == shot) { rays.ray(hand, foe, 0, 1); statue.lit = statue.age; twin.ray(held, foe, 0, .8); }
                    }
                }).add(18, rays.lens(hand, foe.sub(hand))).add(20, twin).add(58, new Burst(3), statue.at), FEET);
            }
            default -> null;
        };
    }
    private static void fan(Rays rays, V from, double turn) { for (int i = 0; i < 3; i++) rays.ray(from, VfxMath.polar(4.6, turn + (i - 1) * .62, 1), i + 1, .75); }
}
