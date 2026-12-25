package com.customrpg.crown.boss.nameless;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.crown.boss.nameless.KingParts.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * What the pieces of the crown remember: every one repeats a lesson of an earlier fight in a new form and in the colour of
 * its people. Each lesson knows where it hurts and how it looks, so the two cannot drift apart. Places are local to the
 * middle of the hall unless a comment says otherwise; ticks of the blow count from the end of the wind-up.
 */
final class Lessons {
    private Lessons() {}
    private static final int GREEN = 0x58D68D;
    private static final V X = new V(1, 0, 0);
    private static Look glow(double alpha, int rgb) { return Look.sheet((int) (255 * Math.clamp(alpha, 0, 1)) << 24 | rgb); }
    private static void dust(Canvas c, V at, int count, double speed) {
        for (int i = 0; i < count; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, Math.PI * 2 * i / count, .25), speed), at);
    }

    /** 5 slots. The border of a lane along local +z, and a line that reaches its end when it strikes; cheaper than the common warning. */
    private static void lane(Canvas c, int slot, double width, double from, double to, double near, double shown) {
        if (shown < .03) return;
        double half = (to - from) / 2;
        for (int i = 0; i < 4; i++) c.model(slot + i, glow((.5 + .4 * near) * shown, SOUL), new V((i % 2 == 0 ? .5 : -.5) * width, .06, from + half * (i / 2 + .5)), new V(.12 + .1 * near, half, 1), flat(0));
        if (near < 1) c.model(slot + 4, glow(.8 * shown, WARM), new V(0, .08, from + (to - from) * near), new V(width, .24, 1), flat(0));
    }

    /**
     * Mill: a millstone as high as the king. It rolls through the whole hall, stops at the wall, turns toward whoever
     * dodged it and comes back. One effect is one way; local +z is the way, and the effect stands in its middle.
     */
    record Stone(int windup, double length, boolean first) implements Effect {
        static final double RADIUS = 1.6;
        static final double SPEED = .95;
        static int ticks(double length) { return (int) Math.ceil(length / SPEED); }
        static double along(double t, double length) { return Math.min(length, t * SPEED); }
        @Override public int duration() { return windup + ticks(length) + (first ? 1 : 16); }
        @Override public double extent() { return 26; }
        @Override public void frame(int age, Canvas canvas) { draw(age, canvas.child(0, new V(0, 0, -length / 2), V.FORWARD)); }
        private void draw(int age, Canvas c) {
            int t = age - windup, end = ticks(length);
            double size = first ? pop(span(age, 0, 10)) : 1, gone = first ? 0 : in(span(t, end, end + 9));
            lane(c, 20, RADIUS * 2, -RADIUS, length + RADIUS, span(age, 0, windup), out(span(age, 0, 5)) * (1 - span(t, end - 4, end)));
            double way = along(Math.max(0, t), length), spin = way / RADIUS + (t < 0 ? -in(span(age, 8, windup)) * 9 : 0);
            V at = new V(0, RADIUS * size + (t < 0 ? jitter(5, age) * .05 : Math.abs(Math.sin(t * .8)) * .07), way);
            if (gone < 1) {
                double wide = RADIUS * 2 * size * (1 - gone);
                for (int i = 0; i < 4; i++) c.model(i, i % 2 == 0 ? PEOPLE[HALFLING] : IRON, at, new V(.85 - i * .015, wide * .97, wide * .42), Quat.axis(X, spin + i * Math.PI / 4));
                for (int i = 0; i < 2; i++) c.model(4 + i, DARK, at, new V(.9, wide * .9, wide * .06), Quat.axis(X, spin + Math.PI / 8 + i * Math.PI / 2));
                c.model(6, GOLD, at, new V(1.1, wide * .2, wide * .2), Quat.axis(X, spin));
            }
            if (age == 2 && first) c.soundAt(Layer.IMPACT, at, "block.anvil.land", .7f, .5f);
            if (t < 0 && age % 5 == 0) c.soundAt(Layer.BODY, at, "block.grindstone.use", .7f, .5f + .6f * (float) span(age, 0, windup));
            if (t < 0) for (int i = -1; i < 2; i += 2) c.point(Layer.BODY, Paint.moving(ParticleKind.CRIT, new V(i * .4, .5, -1), .5), new V(0, .1, 0));
            if (t >= 0 && t < end) {
                if (t % 6 == 0) c.soundAt(Layer.BODY, at, "entity.ravager.step", .9f, .5f);
                for (int i = -1; i < 2; i += 2) c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .08), new V(i * .6, .1, way - 1.2));
            }
            if (t == end) {
                c.soundAt(Layer.IMPACT, at, "block.anvil.land", .8f, first ? .6f : .5f);
                if (!first) c.soundAt(Layer.IMPACT, at, "block.deepslate.break", 1, .5f);
                dust(c, new V(0, .1, way), 16, .22);
            }
            if (gone > 0) debris(c, 8, PEOPLE[HALFLING], 8, new V(0, 1.3, way), .18, .34, t - end, .4 * (1 - gone) + .01);
        }
    }

    /** Tree: the floor is year rings. First the dark years burst, then the light ones: one step, and one step back. */
    record Years(double room, int windup, int gap) implements Effect {
        static final int RINGS = 5;
        private static final int[] PARTS = {6, 10, 13, 15, 18};
        private static final Look BARK = Look.block("oak_wood[axis=y]"), RING = Look.block("stripped_oak_log[axis=y]");
        double edge(int i) { return i == 0 ? 0 : i == RINGS ? room + 2 : 4.2 + (room - 4.2) * (i - 1) / (RINGS - 1); }
        /** @param beat 0 for the first burst, 1 for the second */
        boolean covers(int beat, double x, double z) {
            double far = Math.hypot(x, z);
            for (int i = beat; i < RINGS; i += 2) if (far >= edge(i) && far < edge(i + 1)) return true;
            return false;
        }
        @Override public int duration() { return windup + gap + 14; }
        @Override public double extent() { return 26; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            for (int beat = 0; beat < 2; beat++) {
                int strike = windup + beat * gap, shown = beat == 0 ? 0 : windup - 4, t = age - strike;
                if (age < shown || t > 13) continue;
                double near = span(age, shown, strike), heave = t < 0 ? 0 : swell(span(t, -2, 13)), gone = 1 - in(span(t, 7, 13));
                int slot = beat * 100;
                for (int i = beat; i < RINGS; i += 2) {
                    double inner = edge(i), outer = Math.min(edge(i + 1), room + .6), middle = i == 0 ? outer * .55 : (inner + outer) / 2, wide = i == 0 ? outer * .8 : outer - inner - .35;
                    int parts = PARTS[i];
                    for (int j = 0; j < parts; j++) {
                        double a = Math.PI * 2 * (j + (i % 4) * .25) / parts, grow = out(Math.clamp(near * 2.2 - noise(i, j) * .8, 0, 1)) * gone;
                        if (grow < .04) continue;
                        // Before it bursts every block trembles a little higher out of the floor.
                        double lift = t < 0 ? .04 + .1 * near + (near > .6 ? .05 * noise(age / 2, j) : 0) : .15 + heave * (.7 + .8 * noise(3, i * 20 + j));
                        c.model(slot++, (i + j) % 2 == 0 ? BARK : t >= 0 ? PEOPLE[ELF] : RING, VfxMath.polar(middle, a, lift), new V(Math.PI * 2 * middle / parts * .86 * grow, t < 0 ? .12 : .5, wide * grow),
                                Quat.axis(V.UP, a).mul(Quat.axis(X, t < 0 ? 0 : -.35 * heave * jitter(8, j))));
                    }
                }
                if (age == shown) c.sound(Layer.IMPACT, beat == 0 ? "block.azalea_leaves.place" : "block.roots.place", 1, .5f);
                if (t < 0 && t >= -15 && t % 5 == 0) c.sound(Layer.BODY, "block.wood.hit", .9f, .6f + .04f * (15 + t));
                if (t == 0) {
                    c.sound(Layer.IMPACT, "block.wood.break", 1, .5f);
                    c.sound(Layer.IMPACT, "entity.evoker_fangs.attack", .7f, .6f);
                    for (int i = beat; i < RINGS; i += 2) circle(c, Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .2), new V(0, .2, 0), V.UP, (edge(i) + Math.min(room, edge(i + 1))) / 2, 12, i);
                }
            }
        }
    }

    /** Mine: two strokes of a bell. The sound rolls over the floor as a wall, and in every wall there are two silent places, face to face. */
    record Toll(double room, int windup, int apart, double[] gaps) implements Effect {
        static final double START = 1, SPEED = .34, THICK = 1.2, SILENT = Math.toRadians(30);
        private static final int PARTS = 20;
        int ticks() { return (int) Math.ceil((room + 2 - START) / SPEED); }
        static double radius(double t) { return START + t * SPEED; }
        boolean covers(int wave, int t, double x, double z) {
            if (t < 0 || t >= ticks()) return false;
            return Math.abs(Math.hypot(x, z) - radius(t)) < THICK / 2 && Math.abs(Math.IEEEremainder(Math.atan2(x, z) - gaps[wave], Math.PI)) > SILENT;
        }
        @Override public int duration() { return windup + apart * (gaps.length - 1) + ticks() + 4; }
        @Override public double extent() { return 26; }
        @Override public int modelBudget() { return 56; }
        @Override public void frame(int age, Canvas c) {
            double in = pop(span(age, 0, 9)), bell = in * (1 - in(span(age, windup + apart + 14, windup + apart + 24)));
            double swing = 0;
            for (int wave = 0; wave < gaps.length; wave++) {
                int t = age - windup - wave * apart;
                swing += t < 0 ? -.5 * in(span(t, -16, -3)) : Math.sin(t * .45) * .6 * Math.exp(-t * .06);
                double shown = out(span(t, -windup, -windup + 10)), gone = in(span(t, ticks() - 6, ticks() + 3));
                if (shown <= 0 || gone >= 1) continue;
                double r = radius(Math.max(0, t)), rise = t < 0 ? .25 * shown : 1, length = (Math.PI - SILENT * 2) * r * 2 / PARTS;
                for (int i = 0; i < PARTS && r < room + 1.2; i++) {
                    double a = gaps[wave] + i % 2 * Math.PI + SILENT + (Math.PI - SILENT * 2) * (i / 2 + .5) * 2 / PARTS, tall = (1 + .35 * Math.sin(i * 1.9 + age * .5)) * rise * (1 - gone);
                    c.model(wave * 24 + i, i % 4 == 0 ? GOLD : PEOPLE[DWARF], VfxMath.polar(r, a, tall / 2), new V(length * 1.02, tall, t < 0 ? .2 : .42), Quat.axis(V.UP, a).mul(Quat.axis(X, .35)));
                }
                // The silent way out, as a strip of green light.
                double far = room + 1, from = Math.max(1.2, r);
                if (from < far - .5) for (int i = 0; i < 2; i++) c.model(wave * 24 + 22 + i, glow((.16 + .2 * shown) * (1 - gone), GREEN), VfxMath.polar((from + far) / 2, gaps[wave] + i * Math.PI, .05), new V(1.5, far - from, 1), flat(gaps[wave] + i * Math.PI));
                if (t == 0) {
                    c.sound(Layer.IMPACT, "block.bell.use", 1, wave == 0 ? .5f : .6f);
                    c.sound(Layer.IMPACT, "block.bell.resonate", .9f, .6f);
                    wave(c, Layer.IMPACT, ParticleKind.WAX_ON, new V(0, .4, 0), 20, .6);
                }
                if (t > 0 && t < ticks() && t % 12 == 0) c.soundAt(Layer.BODY, VfxMath.polar(r, gaps[wave] + Math.PI / 2, 0), "block.bell.resonate", .4f, .8f);
            }
            if (bell > .04) {
                V hang = new V(0, 7.3, 0);
                V down = new V(Math.sin(swing), -Math.cos(swing), 0);
                Quat turn = Quat.axis(V.FORWARD, swing);
                double[][] shape = {{.35, .7, .4}, {.95, 1.15, .95}, {1.65, 1.6, .5}, {2, 1.95, .24}};
                for (int i = 0; i < 4; i++) c.model(50 + i, i == 3 ? GOLD : PEOPLE[DWARF], hang.add(down.mul(shape[i][0] * bell)), new V(shape[i][1], shape[i][2], shape[i][1]).mul(bell), turn);
                c.model(54, DARK, hang.add(new V(Math.sin(swing * 1.6), -Math.cos(swing * 1.6), 0).mul(2.15 * bell)), .42 * bell, turn);
            }
        }
    }

    /** Crypt: a row of stone doors goes through the hall from wall to wall. Some of them stand open. Local +z is their way. */
    record Doors(double room, int windup, boolean[] open) implements Effect {
        static final double WIDTH = 4, SPEED = .5, THICK = 1;
        /** Half the width of an open door, between its posts. */
        static final double CLEAR = 1.7;
        private static final Look STONE = Look.block("deepslate_tiles"), FRAME = Look.block("polished_deepslate"), SKULL = Look.block("chiseled_deepslate");
        static int count(double room) { return (int) Math.ceil((room + 1) * 2 / WIDTH); }
        double across(int door) { return (door - (open.length - 1) / 2.0) * WIDTH; }
        int door(double x) { return Math.clamp(Math.round(x / WIDTH + (open.length - 1) / 2.0), 0, open.length - 1); }
        /** How far it is to the next door that stands open. */
        double nearest(double x) {
            double best = 99;
            for (int i = 0; i < open.length; i++) if (open[i]) best = Math.min(best, Math.abs(across(i) - x));
            return best;
        }
        int ticks() { return (int) Math.ceil((room * 2 + 2) / SPEED); }
        double along(double t) { return -room - 1 + t * SPEED; }
        boolean covers(int t, double x, double z) {
            if (Math.abs(z - along(t)) > THICK / 2 + .25) return false;
            for (int i = 0; i < open.length; i++) if (open[i] && Math.abs(x - across(i)) < CLEAR) return false;
            return true;
        }
        @Override public int duration() { return windup + ticks() + 2; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            int t = age - windup;
            double z = along(Math.max(0, t));
            for (int i = 0; i < open.length; i++) {
                double x = across(i), edge = Math.max(0, Math.abs(x) - WIDTH / 2), half = Math.sqrt(Math.max(0, (room + 1.2) * (room + 1.2) - edge * edge));
                // A door waits at the wall until the row reaches it, and sinks into the floor at the other wall.
                double up = Math.min(out(span(age, i * 1.2, 12 + i * 1.2)), 1 - span(z, half - 1, half));
                if (up < .04) continue;
                double tall = 4.4 * up;
                V foot = new V(x, 0, Math.max(z, -half));
                int slot = i * 5;
                for (int j = -1; j < 2; j += 2) c.model(slot + (j + 1) / 2, FRAME, foot.add(new V(j * (WIDTH / 2 - .14), tall / 2, 0)), new V(.3, tall, .66), Quat.IDENTITY);
                c.model(slot + 2, FRAME, foot.add(new V(0, tall, 0)), new V(WIDTH, .42, .7), Quat.IDENTITY);
                if (!open[i]) {
                    c.model(slot + 3, STONE, foot.add(new V(0, tall / 2, 0)), new V(WIDTH - .5, tall - .2, .4), Quat.IDENTITY);
                    c.model(slot + 4, SKULL, foot.add(new V(0, tall * .62, 0)), new V(1.1, 1.1 * up, .56), Quat.IDENTITY);
                } else {
                    double far = half, from = foot.z();
                    if (far - from > .5) { double ahead = Math.min(23, far - from); c.model(slot + 3, glow(.3, GREEN), new V(x, .05, from + ahead / 2), new V(CLEAR * 2, ahead, 1), flat(0)); }
                    c.model(slot + 4, EYE, foot.add(new V(0, tall - .45, 0)), .34);
                }
            }
            if (age == 1) c.soundAt(Layer.IMPACT, new V(0, 1, z), "block.deepslate.place", 1, .5f);
            if (age < 14 && age % 3 == 0) c.soundAt(Layer.BODY, new V(0, 1, z), "block.stone.place", .8f, .5f);
            if (t == 0) c.soundAt(Layer.IMPACT, new V(0, 1, z), "entity.ender_dragon.flap", .7f, .5f);
            if (t >= 0 && t % 7 == 0) c.soundAt(Layer.BODY, new V(0, 1, z), "block.grindstone.use", .8f, .5f);
            if (t >= 0 && t % 2 == 0) for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .08), new V(jitter(age, i) * room * .7, .1, z));
            if (t == ticks() - 4) c.soundAt(Layer.IMPACT, new V(0, 1, z), "block.iron_door.close", 1, .5f);
        }
    }

    /** Forge: molten gold runs in channels from the middle to the wall, and the channels turn. Walk along with them. */
    record Melt(double room, int windup, int ticks, double start, int way) implements Effect {
        static final int CHANNELS = 5;
        static final double WIDTH = 1.9, FROM = 1.6, POOL = 2.2, TURN = .0115;
        private static final Look HOT = Look.block("magma_block"), CRUST = Look.block("raw_gold_block"), FLOW = Look.block("ochre_froglight[axis=z]");
        /** It starts to turn slowly. */
        double angle(double t) { double q = Math.max(0, t), soft = 14; return start + way * TURN * (q < soft ? q * q / (2 * soft) : q - soft / 2); }
        boolean covers(int t, double x, double z) {
            if (t < 0 || t >= ticks) return false;
            if (Math.hypot(x, z) < POOL) return true;
            double turned = angle(t);
            for (int i = 0; i < CHANNELS; i++) {
                double a = turned + i * Math.PI * 2 / CHANNELS, along = x * Math.sin(a) + z * Math.cos(a), off = x * Math.cos(a) - z * Math.sin(a);
                if (along > FROM && Math.abs(off) < WIDTH / 2) return true;
            }
            return false;
        }
        @Override public int duration() { return windup + ticks + 12; }
        @Override public int modelBudget() { return 56; }
        @Override public double extent() { return 26; }
        @Override public void frame(int age, Canvas c) {
            int t = age - windup;
            double run = smooth(span(age, 3, windup - 4)), full = out(span(t, -5, 1)), gone = in(span(t, ticks, ticks + 12)), turned = angle(Math.min(t, ticks));
            for (int i = 0; i < CHANNELS; i++) {
                double a = turned + i * Math.PI * 2 / CHANNELS, reach = room + .8, wide = (.26 + (WIDTH - .26) * full) * (1 - gone);
                Quat turn = Quat.axis(V.UP, a);
                for (int j = 0; j < 4; j++) {
                    double from = FROM + (reach - FROM) * j / 4, to = FROM + (reach - FROM) * Math.min(run, (j + 1) / 4.0);
                    if (to - from < .05 || wide < .04) continue;
                    c.model(i * 8 + j, t < 0 ? CRUST : j % 2 == 0 ? HOT : PEOPLE[DRAGON], VfxMath.polar((from + to) / 2, a, .05 + .06 * full + .03 * Math.sin(age * .3 + j)), new V(wide, .12 + .12 * full, to - from), turn);
                }
                if (full > .1 && gone < .9) {
                    // The bright core, and crusts that swim outward on it.
                    c.model(i * 8 + 4, FLOW, VfxMath.polar((FROM + reach) / 2, a, .14 + .06 * full), new V(WIDTH * .34 * (1 - gone), .14, reach - FROM), turn);
                    double q = (age * .03 + i * .37) % 1;
                    c.model(i * 8 + 5, CRUST, VfxMath.polar(FROM + (reach - FROM) * q, a, .22), new V(.8, .12, .6).mul(swell(q) * (1 - gone)), turn.mul(Quat.axis(V.UP, i + age * .05)));
                }
                if (t < 0 && run > .2) {
                    // Which way it will turn.
                    double step = (age * .06) % 1;
                    V side = new V(Math.cos(a) * way, 0, -Math.sin(a) * way);
                    c.model(i * 8 + 6, glow(.75 * swell(step), WARM), VfxMath.polar(6.5, a, .06).add(side.mul(.5 + step * 1.3)), new V(2.6, .16, 1), flat(a + Math.PI / 2));
                }
                if (t >= 0 && t < ticks && (age + i) % 3 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SMALL_FLAME, V.UP, .05), VfxMath.polar(FROM + room * noise(age, i), a, .3));
            }
            for (int i = 0; i < 3; i++) if (run > .05 && gone < .95) c.model(45 + i, i == 2 ? FLOW : HOT, new V(0, .08 + i * .03, 0), new V(POOL * 1.55, .16, POOL * 1.55).mul(Math.min(1, run * 2) * (1 - gone) * (i == 2 ? .6 : 1)), Quat.axis(V.UP, turned + i * Math.PI / 4));
            if (age == 3) c.sound(Layer.IMPACT, "item.bucket.empty_lava", 1, .6f);
            if (t < 0 && age % 10 == 5) c.sound(Layer.BODY, "block.lava.ambient", .9f, .8f);
            if (t == 0) { c.sound(Layer.IMPACT, "item.firecharge.use", 1, .5f); c.sound(Layer.IMPACT, "block.lava.extinguish", .6f, .5f); }
            if (t > 0 && t < ticks && t % 12 == 0) c.sound(Layer.BODY, "block.lava.pop", 1, .6f);
        }
    }

    /** Front: spears of a line that stands behind the wall. They come through where somebody stands. Local +z is the way, from behind the victim. */
    record Spears(int windup, double length, double width) implements Effect {
        private static final Look SHAFT = Look.block("stripped_spruce_log[axis=y]");
        @Override public int duration() { return windup + 14; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            int t = age - windup;
            double ready = smooth(span(age, 2, windup - 4)), thrust = out(span(t, -2, 2)), back = in(span(t, 6, 14));
            for (int i = 0; i < 3; i++) {
                double x = (i - 1) * width * .34, tip = -3.2 + 1.6 * ready - .5 * swell(span(age, windup - 7, windup - 2)) + (length + 1.6) * thrust * (1 - back), size = out(span(age, i * 2, 8 + i * 2)) * (1 - back);
                if (size < .04) continue;
                V point = new V(x, 1.05 + (i == 1 ? .35 : 0), tip), way = V.FORWARD;
                column(c, i * 4, SHAFT, point.sub(way.mul(6.2)), way, 5.4 * size, .13, 0);
                c.model(i * 4 + 1, IRON, point.sub(way.mul(.3)), new V(.42 * size, .05, .42), Quat.axis(X, 0).mul(Quat.axis(V.UP, Math.PI / 4)));
                if (i == 1) c.model(i * 4 + 2, PEOPLE[HUMAN], point.sub(way.mul(1.5)).add(new V(0, -.3, 0)), new V(.05, .55 * size, .9), Quat.axis(X, .1 * Math.sin(age * .6 + i)));
            }
            lane(c, 20, width, 0, length, span(age, 0, windup), out(span(age, 0, 4)) * (1 - span(t, 2, 8)));
            if (age == 2) c.soundAt(Layer.IMPACT, V.ZERO, "item.armor.equip_chain", 1, .7f);
            if (t == -2) c.soundAt(Layer.IMPACT, V.ZERO, "item.trident.throw", 1, .6f);
            if (t == 0) { c.soundAt(Layer.IMPACT, new V(0, 1, length * .5), "entity.player.attack.sweep", 1, .6f); for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.CRIT), new V(jitter(3, i) * width * .4, 1.1, length * i / 8)); }
        }
    }
}
