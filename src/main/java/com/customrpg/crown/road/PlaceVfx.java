package com.customrpg.crown.road;

import com.customrpg.crown.road.RoadVfx.Scene;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.crown.CrownVfx.*;
import static com.customrpg.crown.road.RoadVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Carts, stones, graves, wells, statues and hens. The origin is where one stands in the middle of a place. */
final class PlaceVfx {
    private static final V SIDE = new V(1, 0, 0);
    private PlaceVfx() {}

    // ---- cart
    /** 17 slots. A cart wheel. @param axle direction of its axis */
    static void wheel(Canvas canvas, int slot, V at, V axle, double radius, double turn) {
        Look wood = Look.block("stripped_spruce_log").shaded(), iron = Look.block("iron_block").shaded();
        ring(canvas, slot, Look.block("spruce_planks").shaded(), at, axle, radius, 12, .17, turn);
        for (int i = 0; i < 4; i++) {
            V rim = around(at, axle, radius, turn + i * Math.PI / 4).sub(at);
            column(canvas, slot + 12 + i, wood, at.sub(rim), rim.unit(), radius * 2, .1, 0);
        }
        canvas.model(slot + 16, iron, at, .3, orient(axle, V.UP.equals(axle.unit()) ? V.FORWARD : V.UP));
    }
    static final double MUD_X = -.4, MUD_Z = 2.9;
    /** The wheel lies in the mud and comes up with every pull. @param lifted 0 to 1 */
    static void lifting(Canvas canvas, V mud, int age, double lifted) {
        double angle = smooth(lifted) * Math.PI / 2, strain = .03 * Math.sin(age * .9) * (lifted > 0 ? 1 : 0);
        V axle = new V(0, Math.cos(angle), Math.sin(angle)), middle = mud.add(new V(strain, .12 + .95 * Math.sin(angle), .95 * Math.cos(angle) - .95));
        wheel(canvas, 0, middle, axle, 1, .2);
        // A pole under it bends with the weight.
        column(canvas, 20, Look.block("stripped_oak_log").shaded(), mud.add(new V(1.9, .05, .4)), new V(-1.6, .2 + 1.1 * lifted, -.5).unit(), 2.6, .11, 0);
        for (int i = 0; i < 5; i++) {
            V clump = mud.add(VfxMath.polar(1.05, i * 1.256 + .4, .04));
            canvas.model(22 + i, Look.block("mud").shaded(), clump, new V(.42, .16 + .1 * noise(3, i), .42), Quat.axis(V.UP, i));
        }
    }
    /** Upright at last, the wheel rolls to its cart and strikes home. */
    static Effect wheelHome(V mud) {
        return new Scene(44) {
            @Override public void frame(int age, Canvas canvas) {
                double roll = smooth(span(age, 0, 20)), hit = span(age, 20, 30), gone = in(span(age, 34, 44));
                V at = mud.add(new V(0, 1.07 - .06 * swell(hit), -.8)).add(new V(1.8 * Math.sin(roll * Math.PI) * .6, 0, 0)).lerp(new V(-1.5, mud.y() + 1.07, 1.95), roll);
                wheel(canvas, 0, at, new V(.18 * swell(hit), 0, 1), 1 - gone * .99, -roll * 5);
                if (age == 0) canvas.soundAt(Layer.BODY, at, "block.wood.step", 1, .6f);
                if (age == 20) {
                    canvas.soundAt(Layer.IMPACT, at, "block.anvil.place", .35f, 1.5f);
                    canvas.soundAt(Layer.IMPACT, at, "block.wood.place", 1, .6f);
                    burst(canvas, Layer.IMPACT, ParticleKind.CRIT, at, 10, .3);
                }
                if (age >= 20) debris(canvas, 20, Look.block("mud").shaded(), 6, at.add(new V(0, -.6, .2)), .16, .28, age - 20, .16);
            }
        };
    }
    /** Barrels that should not move begin to, harder and harder, and burst. */
    static Effect ambush(List<V> from) {
        return new Scene(52) {
            @Override public void frame(int age, Canvas canvas) {
                for (int i = 0; i < from.size(); i++) {
                    V at = from.get(i);
                    double angry = span(age, 0, 34), hop = age < 34 ? .34 * angry * Math.abs(Math.sin(age * (.25 + .22 * angry) + i * 1.3)) : 0;
                    if (age < 34) {
                        canvas.model(i, Look.block("barrel[facing=up]").shaded(), at.add(new V(0, .45 + hop, 0)), .85 * pop(span(age, 0, 6)) + .001,
                                Quat.axis(new V(Math.cos(i), 0, Math.sin(i)), .22 * angry * Math.sin(age * .8 + i)));
                        if (age % 8 == i * 2) canvas.soundAt(Layer.BODY, at, "block.barrel.close", .5f, .8f + age * .02f);
                    } else {
                        debris(canvas, 10 + i * 7, Look.block("spruce_planks").shaded(), 7, at.add(new V(0, .5, 0)), .2, .34, age - 34, .3 * (1 - span(age, 46, 52)) + .01);
                        if (age == 34) { canvas.soundAt(Layer.IMPACT, at, "entity.zombie.break_wooden_door", .35f, 1.5f); burst(canvas, Layer.IMPACT, ParticleKind.CLOUD, at.add(new V(0, .5, 0)), 6, .12); }
                    }
                }
            }
        };
    }

    // ---- hut: three pots
    /** @param lift how high each is held, 0 to 1; @param under number of the pot that has something below it */
    static void pots(Canvas canvas, List<V> at, double[] lift, int under, String item, int age) {
        canvas.model(0, Look.block("stripped_spruce_wood").shaded(), new V((at.get(0).x() + at.get(1).x() + at.get(2).x()) / 3, at.getFirst().y() - .06, at.getFirst().z()), new V(4.2, .1, 1.2), Quat.IDENTITY);
        for (int i = 0; i < 3; i++) {
            V spot = at.get(i);
            double up = lift[i];
            Quat tilt = Quat.axis(SIDE, -.45 * up);
            canvas.model(1 + i * 3, Look.block("terracotta").shaded(), spot.add(new V(0, .36 + .9 * up, -.15 * up)), new V(.62, .68, .62), tilt);
            canvas.model(2 + i * 3, Look.block("brown_terracotta").shaded(), spot.add(new V(0, .36 + .9 * up, -.15 * up)).add(tilt.rotate(new V(0, .4, 0))), new V(.4, .16, .4), tilt);
            canvas.model(3 + i * 3, Look.block("white_terracotta").shaded(), spot.add(new V(0, .36 + .9 * up, -.15 * up)), new V(.65, .12, .65), tilt);
        }
        if (lift[under] > .05) canvas.model(12, Look.item(item), at.get(under).add(new V(0, .28, 0)), .45, Quat.axis(V.UP, age * .1));
    }

    // ---- stones
    /** 14 slots from slot on. One standing stone sings: a sign on its inner side, light along its foot. */
    static void singing(Canvas canvas, int slot, int stone, double bright, int colour) {
        if (bright < .03) return;
        V foot = Place.stone(stone), in = foot.mul(-1).unit();
        V face = foot.add(in.mul(.62)).add(new V(0, 1.45, 0));
        canvas.model(slot, Look.rune("starlit".substring(stone, stone + 1), (int) (255 * Math.min(1, bright)) << 24 | colour), face.add(in.mul(.05)), 1.15 * (.8 + .2 * bright), Quat.look(in));
        canvas.model(slot + 1, Look.sheet((int) (110 * Math.min(1, bright)) << 24 | colour), face, 1.15 * bright, Quat.look(in));
        ring(canvas, slot + 2, Look.block("amethyst_block"), foot.add(new V(0, .08, 0)), V.UP, .78 + .2 * bright, 8, .1 * bright, .39);
    }
    /** Light runs from all seven to the middle, where the crystal opens like a flower. */
    static Effect chorus() {
        return new Scene(80) {
            @Override public void frame(int age, Canvas canvas) {
                for (int i = 0; i < 7; i++) {
                    V from = Place.stone(i).add(new V(0, 1.6, 0)), to = new V(0, 1.2, 0);
                    double go = smooth(span(age, i * 3, 22 + i * 3));
                    if (go > 0 && go < 1) {
                        V at = from.lerp(to, go).add(new V(0, 1.7 * swell(go), 0));
                        star(canvas, i * 2, at, .8, age * .2, Look.block("pearlescent_froglight"));
                        canvas.point(Layer.BODY, Paint.dust(0xC79BFF, 1), at);
                    }
                    if (age == i * 3) canvas.soundAt(Layer.BODY, from, "block.note_block.chime", .7f, (float) Math.pow(2, (new int[]{0, 2, 4, 7, 9, 12, 14}[i] - 7) / 12.0));
                }
                double bloom = pop(span(age, 38, 50)) * (1 - in(span(age, 66, 80)));
                if (age >= 38) for (int i = 0; i < 10; i++) {
                    V way = VfxMath.polar(1, i * .628, 0).mul(.75 + .35 * (i % 2)).add(new V(0, 1.15 - .5 * (i % 2), 0)).unit();
                    crystal(canvas, 16 + i * 2, Look.block(i % 2 == 0 ? "amethyst_block" : "pink_stained_glass"), new V(0, .4, 0), way, (1.5 + .6 * noise(2, i)) * bloom + .01, .32, i);
                }
                if (age == 38) {
                    canvas.sound(Layer.IMPACT, "block.amethyst_cluster.break", 1, .6f);
                    canvas.sound(Layer.IMPACT, "block.amethyst_block.resonate", 1, 1);
                    burst(canvas, Layer.IMPACT, ParticleKind.END_ROD, new V(0, 1.2, 0), 14, .16);
                }
                double wave = span(age, 38, 56);
                if (age >= 38 && wave < 1) ring(canvas, 38, Look.block("pearlescent_froglight"), new V(0, .12, 0), V.UP, .5 + 5 * out(wave), 10, .12 * (1 - wave) + .005, 0);
            }
        };
    }

    // ---- lookout
    /** A kite with its tail, on a string that hangs through. @param pull 0 to 1, how well it stands in the wind */
    static void kite(Canvas canvas, V hand, V at, double pull, int age) {
        V away = at.sub(hand).unit();
        Quat turn = Quat.look(away.mul(-1)).mul(Quat.axis(V.FORWARD, .785 + .25 * Math.sin(age * .13) * (1.4 - pull)));
        canvas.model(0, Look.block("red_wool"), at, new V(1.9, 1.9, .06), turn);
        canvas.model(1, Look.block("yellow_wool"), at.sub(away.mul(.05)), new V(.95, .95, .07), turn);
        canvas.model(2, Look.block("stripped_spruce_log"), at.sub(away.mul(.1)), new V(2.6, .07, .05), turn.mul(Quat.axis(V.FORWARD, .785)));
        V before = at.add(new V(0, -1.2, 0));
        for (int i = 0; i < 7; i++) {
            V next = before.add(new V(.28 * Math.sin(age * .16 - i * .8), -.42, .12 * Math.cos(age * .12 - i)).add(away.mul(.1)));
            canvas.model(4 + i, Look.block(i % 2 == 0 ? "yellow_wool" : "white_wool"), next, new V(.3, .16, .05), Quat.axis(V.FORWARD, Math.sin(age * .16 - i * .8) * .8));
            before = next;
        }
        List<V> string = VfxMath.curve(t -> hand.lerp(at, t).add(new V(0, -(2.2 - 1.9 * pull) * Math.sin(Math.PI * t), 0)), 9);
        path(canvas, 12, Look.block("white_concrete"), string, .035);
    }

    // ---- graves
    /** The name comes out of the stone letter by letter, and whoever it belongs to goes up as lights. */
    static Effect remembered(V stone, V ghost, String name) {
        return new Scene(96) {
            @Override public void frame(int age, Canvas canvas) {
                for (int i = 0; i < name.length(); i++) {
                    double come = out(span(age, i * 5, 16 + i * 5)), go = in(span(age, 74, 94));
                    V at = stone.add(new V((i - (name.length() - 1) / 2.0) * .72, .9 + .75 * come + 1.2 * go, .3 * come));
                    canvas.model(i, Look.glyph(name.substring(i, i + 1), (int) (250 * come * (1 - go)) << 24 | 0xD9FFFF), at, .7 * come + .01, Quat.look(V.FORWARD));
                    if (age == i * 5) canvas.soundAt(Layer.BODY, stone, "block.stone.hit", .7f, 1.2f + i * .2f);
                }
                if (age == 24) { canvas.soundAt(Layer.IMPACT, ghost, "block.bell.resonate", .4f, 1.3f); canvas.soundAt(Layer.IMPACT, ghost, "entity.allay.ambient_without_item", .5f, .7f); }
                for (int i = 0; i < 9; i++) {
                    double t = span(age, 24 + i * 3, 84 + i);
                    if (t <= 0 || t >= 1) continue;
                    V at = ghost.add(VfxMath.polar(.35 + .5 * t, i * 2.4 + age * .03, .3 + i * .2 + 4.5 * in(t)));
                    canvas.model(10 + i, Look.block("soul_lantern"), at, .55 * swell(Math.min(.75, t * 1.5)) * (1 - span(t, .75, 1)) + .01, Quat.axis(V.UP, i + age * .03));
                    if (age % 6 == i % 6) canvas.point(Layer.BODY, Paint.dust(SOUL, .7f), at);
                }
            }
        };
    }

    // ---- well
    /** An emerald turns over in the air, falls, and the water thinks about it. */
    static Effect coin(boolean kind) {
        return new Scene(58) {
            @Override public void frame(int age, Canvas canvas) {
                double up = span(age, 0, 18);
                if (up < 1) canvas.model(0, Look.item("emerald"), new V(0, 1.2 + 1.3 * Math.sin(up * Math.PI * .93) - 1.9 * in(up), 1.1 * (1 - up)), .5, Quat.axis(SIDE, age * .75));
                if (age == 0) canvas.sound(Layer.BODY, "entity.experience_orb.pickup", .25f, 1.8f);
                if (age == 18) {
                    canvas.sound(Layer.IMPACT, "entity.fishing_bobber.splash", .5f, .9f);
                    burst(canvas, Layer.IMPACT, ParticleKind.SPLASH, new V(0, .2, 0), 14, .25);
                }
                if (age < 18) return;
                for (int i = 0; i < 2; i++) {
                    double t = span(age, 18 + i * 6, 34 + i * 6);
                    if (t > 0 && t < 1) ring(canvas, 2 + i * 8, Look.block("light_blue_stained_glass"), new V(0, -.04, 0), V.UP, .1 + .34 * out(t), 8, .05 * (1 - t) + .005, i * .3);
                }
                for (int i = 0; i < 9; i++) {
                    double t = age - 18 - (i % 3);
                    if (t < 0) continue;
                    double a = i * .698, y = .1 + (.24 + .1 * noise(4, i)) * t - .017 * t * t;
                    if (y > -.2) canvas.model(20 + i, Look.block(i % 3 == 0 ? "ice" : "light_blue_stained_glass"), VfxMath.polar(.12 + .018 * t, a, y), .16 * (1 - span(t, 14, 24)) + .02, Quat.axis(scatter(6, i), t * .3));
                }
                if (kind && age >= 34) {
                    double come = pop(span(age, 34, 42)), go = in(span(age, 48, 58));
                    star(canvas, 32, new V(0, 1.1 + .9 * come + go, 0), 1.2 * come * (1 - go), age * .1, Look.block("ochre_froglight"));
                    if (age == 34) canvas.sound(Layer.IMPACT, "block.note_block.chime", .7f, 1.5f);
                }
            }
        };
    }
    /** @param up 0 to 1 how high the bucket hangs; @param beat 1 in the moment to pull, falling off to 0 */
    static void bucket(Canvas canvas, double up, double beat, int age) {
        double swing = .06 * Math.sin(age * .14), y = -2.2 + 3.1 * up;
        V at = new V(swing, y, 0);
        double rope = Math.max(.05, 2.4 - y);
        canvas.model(0, Look.block("stripped_oak_log").shaded(), new V(swing / 2, y + .3 + rope / 2, 0), new V(.06, rope, .06), Quat.axis(V.FORWARD, -swing * .4));
        canvas.model(1, Look.block("spruce_planks").shaded(), at, new V(.52, .46, .52), Quat.axis(V.UP, age * .02));
        canvas.model(2, Look.block("iron_block").shaded(), at.add(new V(0, .12, 0)), new V(.56, .07, .56), Quat.axis(V.UP, age * .02));
        canvas.model(3, Look.block("light_blue_stained_glass"), at.add(new V(0, .24, 0)), new V(.44, .04, .44), Quat.axis(V.UP, age * .02));
        // The windlass light says when.
        ring(canvas, 6, Look.block(beat > .6 ? "ochre_froglight" : "shroomlight"), new V(0, 1.05, 0), V.UP, 1.28 + .35 * (1 - beat), 12, .04 + .09 * beat, 0);
        if (age % 10 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.SPLASH), at.sub(new V(0, .3, 0)));
    }

    // ---- statue
    private static final double EYES = 9.5;
    /** Eyes that are shut, or very open. */
    static void eyes(Canvas canvas, double open, int age) {
        for (int side = -1; side <= 1; side += 2) {
            V at = new V(side, EYES, 1.62);
            canvas.model(side + 1, Look.block("stone").shaded(), at.add(new V(0, .3 * open, 0)), new V(.92, .96 - .7 * open, .14), Quat.IDENTITY);
            if (open < .05) continue;
            canvas.model(side + 4, Look.block("redstone_block"), at, new V(.8, .8 * open, .1), Quat.IDENTITY);
            canvas.model(side + 7, Look.block("ochre_froglight"), at.add(new V(.1 * Math.sin(age * .3), 0, .06)), new V(.28, .5 * open, .1), Quat.IDENTITY);
        }
    }
    /** @param left how many times each of the three clumps still has to be wiped, of four */
    static void moss(Canvas canvas, int[] left) {
        for (int i = 0; i < 3; i++) for (int k = 0; k < 4; k++) {
            if (k >= left[i]) continue;
            V at = new V((i - 1) * 1.4 + jitter(i + 3L, k) * .34, .35 + .22 * k, 2.56 + .05 * k);
            canvas.model(i * 4 + k, Look.block(k % 2 == 0 ? "moss_block" : "mossy_cobblestone").shaded(), at, new V(.62 - .05 * k, .36, .2), Quat.axis(V.FORWARD, jitter(i + 9L, k) * .7));
        }
    }
    static Effect wiped(int clump) {
        return new Scene(18) {
            @Override public void frame(int age, Canvas canvas) {
                V at = new V((clump - 1) * 1.4, .7, 2.8);
                debris(canvas, 0, Look.block("moss_block").shaded(), 5, at, .09, .16, age, .15);
                if (age == 0) canvas.soundAt(Layer.BODY, at, "block.moss.break", .9f, .9f + .2f * clump);
            }
        };
    }
    /** Gold runs through the letters of the plate, from left to right, and stays for a breath. */
    static Effect plate() {
        return new Scene(70) {
            @Override public void frame(int age, Canvas canvas) {
                for (int i = 0; i < 11; i++) {
                    double lit = out(span(age, i * 2, i * 2 + 8)) * (1 - in(span(age, 52, 70)));
                    if (lit <= 0) continue;
                    V at = new V((i - 5) * .37, .55 + .05 * Math.sin(age * .1 + i), 2.6);
                    canvas.model(i, Look.rune("rememberthe".substring(i, i + 1), (int) (255 * lit) << 24 | GOLD), at, .46, Quat.look(V.FORWARD));
                    if (age == i * 2) canvas.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), at.add(new V(0, 0, .1)));
                }
                double line = out(span(age, 0, 26)) * (1 - in(span(age, 52, 70)));
                for (int side = 0; side < 2; side++) canvas.model(12 + side, Look.block("ochre_froglight"), new V(-2.1 + 2.1 * line, side == 0 ? .15 : .95, 2.56), new V(4.2 * line + .01, .045, .04), Quat.IDENTITY);
                if (age == 0) canvas.sound(Layer.BODY, "block.amethyst_block.resonate", .9f, .7f);
                if (age == 26) canvas.sound(Layer.IMPACT, "block.bell.resonate", .4f, 1.1f);
            }
        };
    }

    // ---- hen
    /** An egg on its way down. @param high 1 when it starts, 0 on the ground */
    static void egg(Canvas canvas, int slot, V ground, double high, int age) {
        canvas.model(slot, Look.item("egg"), ground.add(new V(0, .3 + 9 * high, 0)), .75, Quat.axis(new V(.3, 0, 1), age * .18));
        mark(canvas, slot + 1, 0x88FFF3CF, ground.add(new V(0, .06, 0)), .5 + .9 * (1 - high), age * .05);
    }
    static Effect splat(V at, boolean caught) {
        return new Scene(20) {
            @Override public void frame(int age, Canvas canvas) {
                if (caught) star(canvas, 0, at.add(new V(0, 1 + age * .05, 0)), .9 * swell(span(age, 0, 20)), age * .2, Look.block("ochre_froglight"));
                else {
                    double flat = pop(span(age, 0, 4)) * (1 - in(span(age, 12, 20)));
                    canvas.model(0, Look.block("white_concrete"), at.add(new V(0, .04, 0)), new V(.9 * flat + .01, .04, .75 * flat + .01), Quat.axis(V.UP, 1));
                    canvas.model(1, Look.block("yellow_concrete"), at.add(new V(0, .08, 0)), new V(.35 * flat + .01, .1, .35 * flat + .01), Quat.axis(V.UP, .4));
                    debris(canvas, 2, Look.block("white_terracotta"), 5, at.add(new V(0, .1, 0)), .1, .16, age, .1);
                }
                if (age == 0) canvas.soundAt(Layer.IMPACT, at, caught ? "entity.item.pickup" : "entity.turtle.egg_crack", .8f, caught ? 1.3f : .8f);
            }
        };
    }
    /** A golden egg grows, trembles, and opens into six feathers that turn in the air; the largest one comes down. */
    static Effect golden(V at, V to) {
        return new Scene(120) {
            @Override public void frame(int age, Canvas canvas) {
                double grown = pop(span(age, 0, 14)), angry = span(age, 18, 50);
                if (age < 52) {
                    Quat tilt = Quat.axis(new V(Math.cos(age * .5), 0, Math.sin(age * .5)), .16 * angry * Math.sin(age * .9));
                    for (int i = 0; i < 9; i++) {
                        double y = .1 + i * .19, h = (i - 3.4) / (i < 3.4 ? 4.2 : 6.1), wide = 1.05 * Math.sqrt(1 - h * h) * grown;
                        Look shell = Look.block(i == 3 || i == 5 ? "raw_gold_block" : "gold_block");
                        for (int k = 0; k < 2; k++) canvas.model(i * 2 + k, shell, at.add(tilt.rotate(new V(0, y * grown, 0))), new V(wide, .2 * grown, wide), tilt.mul(Quat.axis(V.UP, .785 * k)));
                    }
                    if (age == 0) canvas.soundAt(Layer.BODY, at, "entity.chicken.egg", 1, .5f);
                    if (age >= 18 && age % 8 == 0) canvas.soundAt(Layer.BODY, at, "entity.turtle.egg_crack", .8f, .7f + age * .01f);
                    return;
                }
                int t = age - 52;
                if (t == 0) {
                    canvas.soundAt(Layer.IMPACT, at, "entity.turtle.egg_hatch", 1, .6f);
                    canvas.soundAt(Layer.IMPACT, at, "block.bell.use", .8f, 1.6f);
                    canvas.soundAt(Layer.IMPACT, at, "entity.chicken.ambient", 1, .5f);
                    burst(canvas, Layer.IMPACT, ParticleKind.WAX_ON, at.add(new V(0, 1, 0)), 20, .9);
                }
                debris(canvas, 12, Look.block("gold_block"), 10, at.add(new V(0, .9, 0)), .24, .42, t, .3 * (1 - span(t, 18, 30)) + .01);
                double open = out(span(t, 0, 16)), close = in(span(t, 34, 52));
                for (int i = 0; i < 6; i++) {
                    V root = at.add(new V(0, 1.2 + 1.6 * open, 0)), way = VfxMath.polar(1, i * 1.047 + t * .05, .75).unit();
                    if (i == 0) root = root.lerp(to.add(new V(0, 1.2, 0)), close);
                    double size = (i == 0 ? 1 : 1 - close) * open * (1 - in(span(t, 56, 68)));
                    if (size < .02) continue;
                    crystal(canvas, 24 + i * 3, Look.block("gold_block"), root, way, 1.9 * size, .12, 0);
                    canvas.model(26 + i * 3, Look.block("yellow_stained_glass"), root.add(way.mul(1.1 * size)), new V(.5 * size, 1.4 * size, .05), orient(way, V.UP));
                }
            }
        };
    }
}
