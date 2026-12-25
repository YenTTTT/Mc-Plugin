package com.customrpg.crown.road;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static com.customrpg.vfx.VfxShapes.*;

/** Fire, gifts and everything else that burns or glitters beside the road. The origin is where one stands in the middle of a place. */
final class RoadVfx {
    static final int GOLD = 0xFFD97A, SOUL = 0x5FD3D3;
    private RoadVfx() {}

    abstract static class Scene implements Effect {
        private final int ticks;
        Scene(int ticks) { this.ticks = ticks; }
        @Override public int duration() { return ticks; }
        @Override public double extent() { return 32; }
    }
    /** Draws the state of an encounter until that is over. @param shift age at which this stretch begins */
    static Effect live(int ticks, BooleanSupplier over, int shift, Encounter.Draw draw) {
        return new Scene(ticks) {
            @Override public boolean done(int age) { return over.getAsBoolean(); }
            @Override public void frame(int age, Canvas canvas) { if (!over.getAsBoolean()) draw.frame(age + shift, canvas); }
        };
    }

    // ---- small things several places share
    /** 6 slots. A flame of tilted lumps that lick upwards one after the other. */
    static void flame(Canvas canvas, int slot, V at, double size, int age, boolean soul) {
        if (size < .03) return;
        String[] looks = soul ? new String[]{"sea_lantern", "light_blue_stained_glass", "cyan_stained_glass"} : new String[]{"ochre_froglight", "shroomlight", "orange_stained_glass"};
        for (int i = 0; i < 6; i++) {
            double life = (age * .055 + i / 6.0 + noise(7, i) * .1) % 1, wide = size * (.44 - .1 * (i % 3)) * (1 - life * .7);
            V spot = at.add(new V(Math.sin(age * .21 + i * 2.1) * .13 * size * (1 + life), size * (.15 + 1.15 * life), Math.cos(age * .17 + i * 1.7) * .13 * size * (1 + life)));
            canvas.model(slot + i, Look.block(looks[life < .3 ? 0 : life < .65 ? 1 : 2]), spot, new V(wide, wide * 2.3, wide), Quat.axis(new V(.12, 1, .08), age * .09 + i));
        }
    }
    /** 2 slots. A four-pointed star. */
    static void star(Canvas canvas, int slot, V at, double size, double turn, Look look) {
        if (size < .02) return;
        canvas.model(slot, look, at, new V(size * .15, size, size * .15), Quat.axis(V.UP, turn));
        canvas.model(slot + 1, look, at, new V(size * .15, size, size * .15), Quat.axis(V.UP, turn).mul(Quat.axis(V.FORWARD, Math.PI / 2)));
    }
    /** Two motes that circle where something can be done. Nearly nothing, on purpose. */
    static Effect glimmer(V at) {
        return new Scene(40) {
            @Override public void frame(int age, Canvas canvas) {
                double size = .13 * envelope(age, 10, 40, 12);
                for (int i = 0; i < 2; i++) {
                    V spot = at.add(VfxMath.polar(.55, age * .09 + i * Math.PI, .35 * Math.sin(age * .12 + i * 2)));
                    star(canvas, i * 2, spot, size * 2, age * .1, Look.block("ochre_froglight"));
                }
                if (age == 12) canvas.point(Layer.DECORATION, Paint.of(ParticleKind.END_ROD), at);
            }
        };
    }
    /** A small chest hops out, opens, and what was in it flies to whoever earned it. */
    static Effect gift(V from, V to, String item) {
        return new Scene(50) {
            @Override public void frame(int age, Canvas canvas) {
                double up = pop(span(age, 0, 8)), open = out(span(age, 12, 18)), fly = smooth(span(age, 22, 38)), gone = in(span(age, 40, 50));
                double hop = .35 * swell(span(age, 0, 9)) , size = .62 * up * (1 - gone) + .001;
                V at = from.add(new V(0, size * .35 + hop, 0));
                Look wood = Look.block("stripped_spruce_wood").shaded(), band = Look.block("gold_block").shaded();
                canvas.model(0, wood, at, new V(size, size * .6, size * .72), Quat.IDENTITY);
                canvas.model(1, band, at, new V(size * .16, size * .64, size * .76), Quat.IDENTITY);
                // The lid turns around its back edge.
                Quat lid = Quat.axis(new V(1, 0, 0), -1.9 * open);
                V hinge = at.add(new V(0, size * .3, -size * .36));
                canvas.model(2, wood, hinge.add(lid.rotate(new V(0, size * .14, size * .36))), new V(size, size * .26, size * .72), lid);
                canvas.model(3, band, hinge.add(lid.rotate(new V(0, size * .14, size * .36))), new V(size * .16, size * .3, size * .76), lid);
                if (age == 2) canvas.soundAt(Layer.BODY, from, "block.wood.place", .8f, 1.2f);
                if (age == 13) { canvas.soundAt(Layer.IMPACT, from, "block.chest.open", .6f, 1.4f); burst(canvas, Layer.IMPACT, ParticleKind.WAX_ON, at.add(new V(0, .5, 0)), 8, .5); }
                if (age >= 14 && fly < 1) {
                    double rise = out(span(age, 14, 24));
                    V high = from.add(new V(0, .6 + 1.1 * rise, 0));
                    canvas.model(4, Look.item(item), high.lerp(to.add(new V(0, 1, 0)), fly), .55 * rise * (1 - .6 * fly), Quat.axis(V.UP, age * .2));
                    star(canvas, 5, high.lerp(to.add(new V(0, 1, 0)), fly), .9 * rise * (1 - fly), age * .08, Look.sheet(0x66FFD97A));
                }
                if (age == 38) canvas.soundAt(Layer.IMPACT, to, "entity.item.pickup", .6f, 1.1f);
            }
        };
    }

    // ---- camp: what the fire shows
    private static final Map<String, List<String>> FIGURES = Map.of(
            "crown", List.of("o..o..o", "o..o..o", "oo.o.oo", "ooowooo", "wowowow"),
            "bell", List.of("...o...", "..ooo..", ".ooooo.", ".ooooo.", "ooooooo", "...w..."),
            "boat", List.of("...o...", "...oo..", "...ooo.", "...o...", "ooooooo", ".ooooo."),
            "hen", List.of(".ro....", ".ook...", "woo...o", "..ooooo", "..oooo.", "...w.w."),
            "lamp", List.of("..ooo..", ".o...o.", ".oooo..", "o.ww.o.", "o.ww.o.", ".oooo.."),
            "door", List.of("ooooo", "o...o", "o...o", "o..wo", "o...o", "ooooo"),
            "giant", List.of("..oo..", "..oo..", "oooooo", "o.oo.o", "o.oo.o", "..oo..", ".o..o."));
    static java.util.Set<String> figures() { return FIGURES.keySet(); }
    /** Embers rise out of the camp fire and put themselves together to a picture that slowly turns, then crumbles. */
    static Effect figure(String name) {
        var rows = FIGURES.get(name);
        int cells = rows.stream().mapToInt(row -> (int) row.chars().filter(c -> c != '.').count()).sum();
        return new Scene(170) {
            @Override public void frame(int age, Canvas canvas) {
                double turn = .5 * Math.sin(age * .035);
                int slot = 0;
                for (int y = 0; y < rows.size(); y++) for (int x = 0; x < rows.get(y).length(); x++) {
                    char kind = rows.get(y).charAt(x);
                    if (kind == '.') continue;
                    int i = slot++;
                    double come = out(span(age, 6 + 30 * noise(3, i), 34 + 30 * noise(3, i))), fall = in(span(age, 138 + 14 * noise(5, i), 168));
                    if (come <= 0 || fall >= 1) continue;
                    double px = (x - (rows.get(y).length() - 1) / 2.0) * .27, py = 1.7 + (rows.size() - 1 - y) * .27;
                    V goal = new V(px * Math.cos(turn), py + .04 * Math.sin(age * .1 + x), px * Math.sin(turn));
                    V born = VfxMath.polar(.25, i * 2.4, .4);
                    V way = VfxMath.bezier(born, born.add(new V(jitter(9, i) * 1.4, 1.2, jitter(10, i) * 1.4)), goal.add(new V(0, .8, 0)), goal, come);
                    V at = way.add(new V(jitter(11, i) * .5 * fall, -1.4 * fall, jitter(12, i) * .5 * fall));
                    String look = fall > .25 ? "magma_block" : kind == 'w' ? "ochre_froglight" : kind == 'k' ? "coal_block" : kind == 'r' ? "red_concrete" : "shroomlight";
                    canvas.model(i, Look.block(look), at, (.1 + .13 * come) * (1 - .8 * fall), Quat.axis(new V(.4, 1, .2), (1 - come) * 5 + turn * -1 + fall * 4));
                }
                flame(canvas, 60, new V(0, .25, 0), .5 + .7 * swell(span(age, 0, 60)), age, false);
                if (age == 0) canvas.sound(Layer.BODY, "item.firecharge.use", .35f, .7f);
                if (age % 24 == 8) canvas.sound(Layer.BODY, "block.campfire.crackle", .9f, 1);
                if (age == 60) canvas.sound(Layer.IMPACT, "block.amethyst_block.chime", .5f, .8f);
                if (age < 60 && age % 3 == 0) canvas.point(Layer.BODY, Paint.trail(0xFFB347, new V(jitter(4, age) * .6, 1.6, jitter(6, age) * .6), 18), new V(0, .5, 0));
                if (age == 150) canvas.sound(Layer.BODY, "block.fire.extinguish", .25f, 1.4f);
            }
            @Override public int modelBudget() { return Math.min(64, cells + 8); }
        };
    }
    /** A pot over the fire; something falls in, it boils over in its colour. */
    static Effect pot(String item, String colour) {
        return new Scene(90) {
            @Override public void frame(int age, Canvas canvas) {
                double there = pop(span(age, 0, 9)) * (1 - in(span(age, 78, 90))), shake = age > 26 && age < 70 ? Math.sin(age * 1.6) * .03 : 0;
                for (int i = 0; i < 3; i++) {
                    V foot = VfxMath.polar(.95, i * 2.094 + .5, 0);
                    column(canvas, i, Look.block("stripped_spruce_log").shaded(), foot, new V(-foot.x(), 2.3, -foot.z()).unit(), 2.5 * there + .01, .09, 0);
                }
                V pot = new V(shake, 1.05, 0);
                canvas.model(3, Look.block("cauldron").shaded(), pot, .8 * there + .001, Quat.axis(V.FORWARD, shake));
                canvas.model(4, Look.block(colour + "_stained_glass"), pot.add(new V(0, .22, 0)), new V(.6 * there + .001, .12 + .1 * span(age, 26, 34), .6 * there + .001), Quat.IDENTITY);
                canvas.model(5, Look.block("iron_chain[axis=y]").shaded(), new V(0, 1.75, 0), new V(.5 * there + .001, .6, .5 * there + .001), Quat.IDENTITY);
                double drop = in(span(age, 12, 24));
                if (age >= 8 && drop < 1) canvas.model(6, Look.item(item), new V(0, 2.9 - 1.6 * drop, .35 * (1 - drop)), .5, Quat.axis(new V(1, .3, 0), age * .3));
                if (age == 24) {
                    canvas.sound(Layer.IMPACT, "entity.generic.splash", .5f, 1.5f);
                    burst(canvas, Layer.IMPACT, ParticleKind.SPLASH, new V(0, 1.6, 0), 12, .2);
                }
                for (int i = 0; i < 8; i++) {
                    double t = ((age - 26 - i * 5) / 22.0);
                    if (t < 0 || age > 80) continue;
                    t %= 1;
                    double grown = swell(t);
                    canvas.model(10 + i, Look.block(colour + "_stained_glass"), new V(jitter(3, i) * .3 * (1 + t), 1.3 + 1.1 * t, jitter(5, i) * .3 * (1 + t)), .05 + .24 * grown, Quat.axis(scatter(2, i), age * .1));
                }
                flame(canvas, 24, new V(0, .1, 0), .55 * there, age, false);
                if (age > 24 && age % 12 == 0) canvas.sound(Layer.BODY, "block.bubble_column.upwards_ambient", .6f, 1.2f);
            }
        };
    }

    // ---- shrine
    /** The gift sinks into the altar, its four candle flames wind up to a star over the roof, and the star comes down to the giver. */
    static Effect offering(V to) {
        V altar = new V(0, 2.55, 0), top = new V(0, 5.3, 0);
        return new Scene(74) {
            @Override public void frame(int age, Canvas canvas) {
                double sink = in(span(age, 6, 16));
                if (sink < 1) canvas.model(0, Look.item("emerald"), to.add(new V(0, 1.2, 0)).lerp(altar.add(new V(0, .5, 0)), out(span(age, 0, 9))).add(new V(0, -.4 * sink, 0)), .5 * (1 - .7 * sink), Quat.axis(V.UP, age * .4));
                if (age == 0) canvas.sound(Layer.BODY, "block.chain.place", .5f, 1.4f);
                if (age == 16) { canvas.sound(Layer.IMPACT, "item.flintandsteel.use", .5f, 1.2f); canvas.sound(Layer.IMPACT, "block.amethyst_block.resonate", .8f, .8f); }
                double rise = smooth(span(age, 16, 42)), close = in(span(age, 30, 42));
                if (age >= 16 && age < 42) for (int i = 0; i < 4; i++) {
                    double radius = .12 + 1.9 * swell(span(age, 16, 44)) * (1 - .3 * close);
                    V at = altar.lerp(top, rise).add(VfxMath.polar(radius, i * Math.PI / 2 + age * .23, 0));
                    flame(canvas, 10 + i * 6, at, .34, age + i * 9, false);
                    if (age % 2 == 0) canvas.point(Layer.BODY, Paint.dust(GOLD, .8f), at);
                }
                if (age >= 42) {
                    double born = pop(span(age, 42, 49)), fall = in(span(age, 52, 62)), gone = span(age, 62, 74);
                    V at = top.lerp(to.add(new V(0, .9, 0)), fall);
                    if (age == 42) { canvas.soundAt(Layer.IMPACT, top, "block.bell.resonate", .5f, 1.6f); burst(canvas, Layer.IMPACT, ParticleKind.END_ROD, top, 12, .12); }
                    if (gone == 0) { star(canvas, 40, at, 1.5 * born * (1 - .5 * fall), age * .12, Look.block("ochre_froglight")); star(canvas, 42, at, 1.1 * born * (1 - .5 * fall), age * .12 + .785, Look.block("shroomlight")); }
                    else {
                        if (age == 62) { canvas.soundAt(Layer.IMPACT, to, "block.amethyst_cluster.break", .8f, 1.2f); canvas.soundAt(Layer.IMPACT, to, "block.note_block.chime", .8f, 1.6f); }
                        ring(canvas, 44, Look.block("ochre_froglight"), to.add(new V(0, .1, 0)), V.UP, .5 + 1.7 * out(gone), 12, .12 * (1 - gone) + .005, 0);
                    }
                }
            }
        };
    }
    /** Three votive lights before the altar, as many of them burning as bows were made. */
    static Encounter.Draw bows(java.util.function.IntSupplier lit) {
        return (age, canvas) -> {
            for (int i = 0; i < 3; i++) {
                V at = new V((i - 1) * .9, 1.02, 1.2);
                canvas.model(i, Look.block("candle[candles=1]").shaded(), at.add(new V(0, .32, 0)), 1.1, Quat.IDENTITY);
                if (i < lit.getAsInt()) flame(canvas, 6 + i * 6, at.add(new V(0, .35, 0)), .42, age + i * 7, false);
            }
        };
    }

    // ---- tower
    /** A fire in the bowl. @param size 0 to 1.3; @param band null, or what is right, drawn as a ring that says whether it is */
    static void beacon(Canvas canvas, int age, double size, Boolean right) {
        V bowl = new V(0, 5.95, 0);
        flame(canvas, 0, bowl, .5 + 1.6 * size, age, false);
        flame(canvas, 6, bowl.add(new V(.18, 0, .1)), .3 + 1.0 * size, age + 11, false);
        flame(canvas, 12, bowl.add(new V(-.15, 0, -.14)), .3 + .9 * size, age + 23, false);
        if (right != null) ring(canvas, 20, Look.block(right ? "ochre_froglight" : "redstone_block"), new V(0, 5.5, 0), V.UP, .78, 10, right ? .07 : .04, age * .03);
        if (age % 4 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.LARGE_SMOKE, V.UP, .08), bowl.add(new V(0, 1.6 + size, 0)));
        if (age % 22 == 0) canvas.soundAt(Layer.BODY, bowl, "block.campfire.crackle", (float) Math.min(1, .5 + size * .4), .8f);
    }
    /** A light far away. */
    static void answer(Canvas canvas, int slot, V at, double bright, int age) {
        if (bright < .03) return;
        star(canvas, slot, at, 2.6 * bright, age * .02, Look.block("ochre_froglight"));
        canvas.model(slot + 2, Look.block("shroomlight"), at, .75 * bright, Quat.axis(new V(.5, 1, .3), age * .05));
    }
    /** The beacon leaps up, and one after the other lights answer all along the horizon. */
    static Effect relay(double first) {
        return new Scene(90) {
            @Override public void frame(int age, Canvas canvas) {
                beacon(canvas, age, 1.3 * envelope(age, 6, 90, 20), null);
                for (int i = 0; i < 6; i++) {
                    double size = envelope(age - 10 - i * 8, 6, 60, 20);
                    if (age < 10 + i * 8) continue;
                    V at = VfxMath.polar(26, first + i * .62, 9 + 2 * noise(8, i));
                    answer(canvas, 30 + i * 3, at, size, age);
                    if (age == 10 + i * 8) canvas.soundAt(Layer.BODY, at.mul(.5), "block.bell.use", .5f, .8f + i * .12f);
                }
                if (age == 0) { canvas.sound(Layer.IMPACT, "item.firecharge.use", .8f, .6f); canvas.sound(Layer.IMPACT, "entity.blaze.shoot", .3f, .6f); }
            }
        };
    }
}
