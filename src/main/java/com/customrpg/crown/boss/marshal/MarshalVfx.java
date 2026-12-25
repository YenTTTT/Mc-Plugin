package com.customrpg.crown.boss.marshal;

import com.customrpg.crown.boss.Motion;
import com.customrpg.crown.boss.Puppet;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.ArrayList;
import java.util.List;

import static com.customrpg.crown.boss.marshal.MarshalParts.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * What one sees and hears of the marshal and his war. Whatever crosses the field knows where it hurts as well as how it
 * looks. Places are local to the middle of the field unless a comment says otherwise.
 */
final class MarshalVfx {
    private MarshalVfx() {}
    private static final V X = new V(1, 0, 0);
    private static final Look DIRT = Look.block("coarse_dirt"), STONE = Look.block("cobbled_deepslate"), ASH = Look.block("gray_concrete_powder"), EMBERS = Look.block("magma_block"), PALE = Look.block("white_stained_glass");
    private static Look glow(double alpha, int rgb) { return Look.sheet((int) (255 * Math.clamp(alpha, 0, 1)) << 24 | rgb); }
    private static void dust(Canvas c, V at, int count, double speed) {
        for (int i = 0; i < count; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(1, Math.PI * 2 * i / count, .2), speed), at);
    }
    /** How far one sees along a line that lies this far beside the middle of a round field. */
    static double half(double room, double beside) { return Math.sqrt(Math.max(0, room * room - beside * beside)); }

    // ---- uniforms

    /** An armour puts itself together while three uniforms dance around it. The blue one wins. */
    record Arrival() implements Effect {
        static final int STANDS = 24, DRESSED = 46, ARMED = 54, TICKS = 68;
        @Override public int duration() { return TICKS; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 3; i++) {
                double in = out(span(age, 8 + i * 4, 20 + i * 4)), home = i == DAWN ? in(span(age, 36, DRESSED)) : 0, gone = i == DAWN ? home >= 1 ? 1 : 0 : in(span(age, 44, 56)), size = in * (1 - gone);
                double a = i * Math.PI * 2 / 3 + age * .07, far = 2.6 * (1 - home);
                if (size > .05) coat(c, i * 3, i, VfxMath.polar(far, a, 1.9 + .15 * Math.sin(age * .2 + i)), a * (1 - home), size, age);
                if (age == 8 + i * 4) c.sound(Layer.IMPACT, "entity.ender_dragon.flap", .5f, 1.1f + i * .15f);
            }
            if (age < STANDS && age % 4 == 0) c.sound(Layer.BODY, "item.armor.equip_chain", .8f, .5f + age * .015f);
            if (age < STANDS) c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .05), VfxMath.polar(.6, age, age * .1));
            if (age == DRESSED) { c.sound(Layer.IMPACT, "item.armor.equip_leather", 1, .6f); c.sound(Layer.IMPACT, "item.armor.equip_netherite", .8f, .7f); dust(c, new V(0, .1, 0), 14, .18); }
            if (age == ARMED) { c.sound(Layer.IMPACT, "item.trident.return", .8f, .7f); c.sound(Layer.IMPACT, "item.shield.block", .6f, .6f); }
        }
    }
    /** 3 slots. A uniform without anybody in it. */
    private static void coat(Canvas c, int slot, int army, V at, double angle, double size, int age) {
        Quat turn = Quat.axis(V.UP, angle);
        c.model(slot, WOOL[army], at, new V(.95, 1.25, .34).mul(size), turn);
        for (int i = 0; i < 2; i++) {
            double hand = i == 0 ? 1 : -1, wave = .5 + .25 * Math.sin(age * .3 + i * 2);
            c.model(slot + 1 + i, CLOTH[army], at.add(turn.rotate(new V(hand * (.62 + .1 * wave), .12, 0)).mul(size)), new V(.26, 1, .28).mul(size), turn.mul(Quat.axis(V.FORWARD, hand * wave)));
        }
    }
    /** The uniform falls off him in pieces and stays on the ground. */
    record Torn(int army, int ticks) implements Effect {
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, Canvas c) {
            double gone = in(span(age, ticks - 12, ticks));
            for (int i = 0; i < 9; i++) {
                int mine = army == ALL ? i % 3 : army;
                double a = i * .7 + noise(5, i), q = out(span(age, 0, 16 + i % 4 * 3)), fall = span(age, 2, 18 + i % 4 * 3), sway = Math.sin(age * .35 + i) * (1 - fall) * .3;
                V at = VfxMath.polar(.5 + (.9 + noise(6, i)) * q, a, 2.5 - (i % 3) * .5).lerp(VfxMath.polar(1.4 + noise(6, i) * 1.1, a, .06), in(fall)).add(new V(sway, 0, sway));
                c.model(i, i % 2 == 0 ? WOOL[mine] : CLOTH[mine], at, new V(.62, .05, .5 + .3 * noise(7, i)).mul(1 - gone), Quat.axis(V.UP, a).mul(Quat.axis(X, (1 - fall) * (1.4 + Math.sin(age * .3 + i)))));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.sheep.shear", 1, .6f); c.sound(Layer.IMPACT, "item.armor.equip_leather", 1, .5f); c.sound(Layer.IMPACT, "entity.armor_stand.hit", 1, .5f); }
        }
    }
    /** He has another one. */
    record Dressed(int army) implements Effect {
        @Override public int duration() { return 18; }
        @Override public void frame(int age, Canvas c) {
            double q = span(age, 0, 10), gone = in(span(age, 10, 18));
            for (int i = 0; i < 3; i++) coat(c, i * 3, army == ALL ? i : army, VfxMath.polar(1.6 * (1 - smooth(q)), i * 2.1 + q * 3, 1.9 + swell(q)), q * 5 + i * 2.1, (1 - .4 * q) * (1 - gone), age);
            if (age == 0) c.sound(Layer.IMPACT, "entity.ender_dragon.flap", .8f, 1.2f);
            if (age == 9) c.sound(Layer.IMPACT, "item.armor.equip_leather", 1, .7f);
        }
    }

    // ---- the volley

    /**
     * A banner gives an order, and arrows come down on its side of the field, never on all of it: blue ones in bands around
     * the middle, purple ones in rays, red ones like a chess board.
     */
    static final class Volley implements Effect {
        private record Cell(double near, double far, double from, double to) {}
        private final int army, aim;
        private final List<Cell> cells = new ArrayList<>();
        private final V banner;
        /** @param toward the middle of the side it covers, @param wide how much of the circle that is */
        Volley(int army, double room, double toward, double wide, int aim, V banner) {
            this.army = army;
            this.aim = aim;
            this.banner = banner;
            double start = toward - wide / 2;
            switch (army) {
                case DAWN -> { for (double near = 2.4; near < room; near += 5) cells.add(new Cell(near, Math.min(room + 1, near + 2.6), start, start + wide)); }
                case DEEP -> {
                    int rays = (int) Math.round(wide / Math.toRadians(45));
                    for (int i = 0; i < rays; i++) { double a = start + wide * (i + .3) / rays; cells.add(new Cell(2.2, room + 1, a, a + wide * .4 / rays)); }
                }
                default -> {
                    double[] edges = {2.2, 5.8, 9.4, 13, room + 1};
                    for (int ring = 0; ring < 4; ring++) {
                        int parts = Math.max(2, (int) Math.round(wide * (edges[ring] + 1.8) / 3.9));
                        for (int i = ring % 2; i < parts; i += 2) cells.add(new Cell(edges[ring], edges[ring + 1], start + wide * i / parts, start + wide * (i + 1) / parts));
                    }
                }
            }
        }
        boolean covers(double x, double z) {
            double far = Math.hypot(x, z), a = Math.atan2(x, z);
            for (Cell cell : cells) if (far >= cell.near && far < cell.far && Math.abs(Math.IEEEremainder(a - (cell.from + cell.to) / 2, Math.PI * 2)) < (cell.to - cell.from) / 2) return true;
            return false;
        }
        @Override public int duration() { return aim + 22; }
        @Override public double extent() { return 26; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            double near = span(age, 0, aim), gone = in(span(age, aim + 12, aim + 22)), shown = out(span(age, 0, 6)) * (1 - span(age, aim, aim + 6));
            int slot = 0;
            for (Cell cell : cells) {
                double middle = (cell.near + cell.far) / 2, arc = cell.to - cell.from;
                // Short pieces lie better on a curve; a long ray needs several because it widens.
                int across = Math.max(1, (int) Math.ceil(arc / .62)), along = cell.far - cell.near > 5 ? 3 : 1;
                for (int i = 0; i < across; i++) for (int j = 0; j < along; j++, slot++) {
                    double a = cell.from + arc * (i + .5) / across, deep = (cell.far - cell.near) / along, r = cell.near + deep * (j + .5), wide = 2 * r * Math.tan(arc / across / 2);
                    if (shown > .03) c.model(slot * 2, glow((.16 + .34 * near) * shown, RGB[army]), VfxMath.polar(along > 1 ? r : middle, a, .05), new V(wide, deep, 1), flat(a));
                    // One arrow stands for many.
                    double drop = in(span(age, aim - 7 + slot % 3, aim + slot % 2)), lean = .25 * jitter(4, slot);
                    if (drop <= 0 || gone >= 1 || slot % 2 == 1) continue;
                    V at = VfxMath.polar(r + jitter(5, slot) * deep * .25, a + jitter(6, slot) * arc / across * .25, .55 + 9 * (1 - drop)), way = new V(lean, 1, jitter(7, slot) * .25).unit();
                    column(c, slot * 2 + 1, j % 2 == 0 ? WOOD : TRIM[army], at.sub(way.mul(.7)), way, 1.7 * (1 - gone), .16, slot);
                    if (age == aim) c.point(Layer.IMPACT, Paint.moving(army == EMBER ? ParticleKind.FLAME : ParticleKind.DUST_PLUME, V.UP, .12), at);
                }
            }
            if (age == 1) c.soundAt(Layer.IMPACT, banner, "item.goat_horn.sound.1", .5f, army == DAWN ? 1.2f : army == DEEP ? .8f : 1);
            if (age == aim - 16) for (int i = 0; i < 3; i++) c.soundAt(Layer.BODY, banner, "item.crossbow.loading_end", .8f, .7f + i * .1f);
            if (age == aim - 8) c.soundAt(Layer.IMPACT, banner, "item.crossbow.shoot", 1, .6f);
            if (age == aim) { c.sound(Layer.IMPACT, "entity.arrow.hit", 1, .6f); c.sound(Layer.IMPACT, "entity.arrow.hit", 1, .8f); if (army == EMBER) c.sound(Layer.IMPACT, "item.firecharge.use", .7f, .7f); }
        }
    }

    // ---- blue

    /** Two steps and a thrust. Local to him. */
    record Thrust(int windup, double length) implements Effect {
        @Override public int duration() { return windup + 10; }
        @Override public void frame(int age, Canvas c) {
            if (age == 2) c.sound(Layer.BODY, "item.shield.block", .8f, .7f);
            if (age == windup - 2) c.sound(Layer.IMPACT, "item.trident.throw", 1, .6f);
            double out = out(span(age, windup - 2, windup + 2)), gone = span(age, windup + 2, windup + 10);
            if (out <= 0 || gone >= 1) return;
            for (int i = 0; i < 3; i++) c.beam(i, i == 0 ? EYE : PALE, new V((i - 1) * .34, 1.5, 1.6), new V((i - 1) * .2, 1.25, 1.6 + (length - 2) * out * (i == 1 ? 1 : .8)), (i == 1 ? .22 : .12) * (1 - gone));
            if (age == windup) for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.CRIT, V.FORWARD, .5), new V(0, 1.3, 2 + i * (length - 2) / 8));
        }
    }
    /** A line of shields goes over the field: step, stand, step. Between the squads one can slip through. Local +z is their way. */
    record Line(double room, int windup, double shift) implements Effect {
        static final double SQUAD = 4.6, GAP = 2.7, THICK = .9;
        static final int BEAT = 12, STRIDE = 6;
        private static final double STEP = 3.4;
        double along(double t) {
            if (t <= 0) return -room - .5;
            int beats = (int) (t / BEAT);
            return -room - .5 + STEP * (beats + smooth(span(t - beats * BEAT, 0, STRIDE)));
        }
        int ticks() { return (int) Math.ceil((room * 2 + 1) / STEP) * BEAT; }
        boolean covers(int t, double x, double z) {
            if (Math.abs(z - along(t)) > THICK && Math.abs(z - along(t - 1)) > THICK) return false;
            double place = Math.floorMod((long) Math.floor((x - shift) * 1000), (long) ((SQUAD + GAP) * 1000)) / 1000.0;
            return place < SQUAD;
        }
        @Override public int duration() { return windup + ticks() + 8; }
        @Override public double extent() { return 26; }
        @Override public int modelBudget() { return 56; }
        @Override public void frame(int age, Canvas c) {
            int t = age - windup, slot = 0;
            double z = along(t), step = t > 0 && t % BEAT < STRIDE ? Math.sin(Math.PI * (t % BEAT) / STRIDE) * .12 : 0;
            for (double from = shift - Math.ceil((room + shift) / (SQUAD + GAP)) * (SQUAD + GAP); from < room; from += SQUAD + GAP) {
                double x = from + SQUAD / 2, half = half(room + .5, Math.max(0, Math.abs(x) - SQUAD / 2)), up = Math.min(out(span(age, 2, 14)), 1 - span(z, half - 1, half + 1));
                if (half < 2) continue;
                V foot = new V(x, step, Math.max(z, -half));
                if (up > .04) {
                    c.model(slot, CLOTH[DAWN], foot.add(new V(0, .85 * up, .15)), new V(SQUAD, 1.5 * up, .18), Quat.axis(X, -.12));
                    c.model(slot + 1, TRIM[DAWN], foot.add(new V(0, 1.5 * up, .2)), new V(SQUAD, .16, .16), Quat.IDENTITY);
                    c.model(slot + 2, IRON, foot.add(new V(0, 1.85 * up, -.15)), new V(SQUAD * .92, .42 * up, .42), Quat.IDENTITY);
                    c.model(slot + 3, BLACK, foot.add(new V(0, 1.86 * up, .08)), new V(SQUAD * .86, .1 * up, .05), Quat.IDENTITY);
                    for (int i = 0; i < 2; i++) column(c, slot + 4 + i, WOOD, foot.add(new V((i - .5) * SQUAD * .6, 1.3 * up, -.6)), new V(0, t < 0 ? 1 - .8 * span(age, 10, windup) : .2, 1), 3 * up, .12, 0);
                }
                // The way through.
                double beside = from + SQUAD + GAP / 2, open = half(room, beside), lit = out(span(age, 4, 12)) * (1 - span(t, ticks() - 10, ticks()));
                double start = Math.max(z, -open);
                if (open > 3 && lit > .05 && open - start > .6) { double far = Math.min(23, open - start); c.model(slot + 6, glow(.22 * lit, 0x58D68D), new V(beside, .05, start + far / 2), new V(GAP - .5, far, 1), flat(0)); }
                slot += 8;
            }
            if (age == 2) c.soundAt(Layer.IMPACT, new V(0, 1, z), "item.shield.block", 1, .5f);
            if (age == windup - 8) c.soundAt(Layer.IMPACT, new V(0, 1, z), "item.goat_horn.sound.2", .5f, 1.1f);
            if (t >= 0 && t < ticks() && t % BEAT == STRIDE) { c.soundAt(Layer.BODY, new V(0, 1, z), "entity.ravager.step", 1, .5f); c.soundAt(Layer.BODY, new V(0, 1, z), "item.armor.equip_chain", 1, .6f); for (int i = -3; i < 4; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .08), new V(i * room / 4, .1, z)); }
        }
    }

    // ---- purple

    /** The hammer comes down, and one moment later the ground around it. Local to the place it hits. */
    record Hammer(int strike, int after, double radius, double outer) implements Effect {
        @Override public int duration() { return strike + after + 20; }
        @Override public int modelBudget() { return 56; }
        @Override public void frame(int age, Canvas c) {
            double near = span(age, 8, strike + after), shown = out(span(age, 8, 14)) * (1 - span(age, strike + after, strike + after + 4));
            if (shown > .03) for (int i = 0; i < 12; i++)
                c.model(60 + i, glow((.14 + .34 * near) * shown, RGB[DEEP]), VfxMath.polar((radius + outer) / 2, i * Math.PI / 6, .05), new V((radius + outer) * Math.tan(Math.PI / 12), outer - radius, 1), flat(i * Math.PI / 6));
            if (age == 3) c.sound(Layer.BODY, "entity.iron_golem.step", 1, .5f);
            if (age == strike - 4) c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .5f);
            for (int ring = 0; ring < 2; ring++) {
                int t = age - strike - ring * after, count = ring == 0 ? 8 : 16;
                if (t < 0) continue;
                double up = out(span(t, -1, 4)), gone = in(span(t, 9, 20));
                for (int i = 0; i < count && gone < .96; i++) {
                    double a = Math.PI * 2 * i / count + ring * .2, r = ring == 0 ? radius * (i % 2 == 0 ? .45 : .8) : radius + (outer - radius) * (i % 2 == 0 ? .35 : .75);
                    c.model(ring * 20 + i, i % 3 == 0 ? TRIM[DEEP] : i % 3 == 1 ? STONE : DIRT, VfxMath.polar(r, a, .1 + .18 * up - .4 * gone), new V(1.1, .4, .85).mul(1 - gone * .6), Quat.axis(V.UP, a).mul(Quat.axis(X, -.6 * up + jitter(3, i) * .2)));
                }
                if (t > 0) continue;
                dust(c, new V(0, .1, 0), ring == 0 ? 16 : 24, ring == 0 ? .25 : .5);
                c.sound(Layer.IMPACT, "block.anvil.land", .7f, ring == 0 ? .5f : .6f);
                c.sound(Layer.IMPACT, "block.deepslate.break", 1, .5f);
                if (ring == 0) { c.sound(Layer.IMPACT, "entity.generic.explode", .5f, .6f); c.shake(6); }
            }
        }
    }
    /** The ground gives way along four old trenches. Local +z is the way they run. */
    record Trench(double room, int windup, double shift) implements Effect {
        static final double WIDTH = 2.3, APART = 5.4;
        boolean covers(double x) { return Math.abs(Math.IEEEremainder(x - shift, APART)) < WIDTH / 2; }
        @Override public int duration() { return windup + 34; }
        @Override public double extent() { return 26; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            int t = age - windup, slot = 0;
            double near = span(age, 0, windup), open = out(span(t, -1, 4)), gone = smooth(span(t, 20, 34));
            for (double x = shift - Math.ceil((room + shift) / APART) * APART; x < room; x += APART) {
                double half = half(room, x);
                if (half < 3) continue;
                double wide = WIDTH * (t < 0 ? .15 + .2 * near : .35 + .65 * open) * (1 - gone);
                for (int i = -1; i < 2; i += 2) {
                    c.model(slot++, t < 0 ? glow(.75, 0x1A1208) : glow(.95 * (1 - gone), 0x0C0806), new V(x, .05, i * half / 2), new V(Math.max(.05, wide), half, 1), flat(0));
                    if (t < 0) c.model(slot++, glow(.35 + .5 * near, RGB[DEEP]), new V(x + i * WIDTH / 2, .06, 0), new V(.12 + .08 * near, Math.min(24, half * 2), 1), flat(0)); else slot++;
                }
                // Boards and beams break out along the edges.
                for (int i = 0; i < 5; i++, slot++) {
                    double z = -half + half * 2 * (i + .5) / 5, side = i % 2 == 0 ? 1 : -1, crack = t < 0 ? span(near, .5, 1) * .12 : open;
                    if (crack < .03 || gone > .95) continue;
                    c.model(slot, i % 3 == 0 ? WOOD : i % 3 == 1 ? DIRT : STONE, new V(x + side * WIDTH * .5, .06 + .32 * crack - .4 * gone, z), new V(.85, .26, half * .3), Quat.axis(V.FORWARD, -side * .75 * crack).mul(Quat.axis(V.UP, jitter(5, i) * .25)));
                }
            }
            if (t < 0 && age % 9 == 3) c.sound(Layer.BODY, "block.gravel.break", .9f, .5f);
            if (t == 0) { c.sound(Layer.IMPACT, "block.wood.break", 1, .5f); c.sound(Layer.IMPACT, "block.gravel.fall", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .5f, .5f); c.shake(10); }
            if (t == 0) for (int i = 0; i < 24; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .25), new V(shift + (i % 4 - 2) * APART, .1, jitter(2, i) * room * .8));
        }
    }

    // ---- red

    /** First the right blade, then the left one. Each takes one side. Local to him. */
    record Cuts(int first, int second, double range) implements Effect {
        @Override public int duration() { return second + 10; }
        @Override public void frame(int age, Canvas c) {
            if (age == 2) c.sound(Layer.BODY, "block.grindstone.use", .6f, 1.2f);
            for (int i = 0; i < 2; i++) {
                int strike = i == 0 ? first : second;
                double hand = i == 0 ? -1 : 1, cut = out(span(age, strike - 2, strike + 2)), gone = span(age, strike + 2, strike + 10);
                if (age == strike - 2) c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .7f + i * .2f);
                if (cut <= 0 || gone >= 1) continue;
                crescent(c, i * 10, TRIM[EMBER], new V(0, 1.25, 0), new V(hand * .06, 1, 0), VfxMath.polar(1, hand * Math.toRadians(75) * (2 - cut), 0), range * .93, 150 * cut, 8, .7 * (1 - gone));
                if (age < strike + 2) for (int j = 0; j < 7; j++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.SMALL_FLAME, V.UP, .05), VfxMath.polar(range * .9, hand * Math.toRadians(150.0 * j / 7), 1));
            }
        }
    }
    /** Ash riders cross the field: every other lane first, then the lanes between. Local +z is their way. */
    record Cavalry(double room, int windup, double shift) implements Effect {
        static final double WIDTH = 2.5, APART = 5.1, SPEED = .85, LONG = 1.3;
        static final int BETWEEN = 30;
        int ticks() { return (int) Math.ceil((room * 2 + 3) / SPEED); }
        double along(double t) { return -room - 1 + t * SPEED; }
        /** Six lanes at most, there is no room for more riders. The outermost would only cut a corner. */
        private boolean rides(long lane) { return Math.abs(shift + lane * APART) < 2.97 * APART; }
        /** @param wave 0 for the first riders, 1 for the second */
        boolean covers(int wave, int t, double x, double z) {
            long lane = Math.round((x - shift) / APART);
            return rides(lane) && Math.floorMod(lane, 2) == wave && Math.abs(x - shift - lane * APART) < WIDTH / 2 && Math.abs(z - along(t)) < LONG;
        }
        @Override public int duration() { return windup + BETWEEN + ticks(); }
        @Override public double extent() { return 26; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            int first = (int) Math.ceil((-room - shift) / APART), slot = 0;
            for (int lane = first; shift + lane * APART < room; lane++) {
                int wave = Math.floorMod(lane, 2), start = windup + wave * BETWEEN, t = age - start;
                double x = shift + lane * APART, half = half(room + .6, x), z = Math.max(along(Math.max(0, t)), -half);
                if (half < 3 || !rides(lane)) continue;
                double near = span(age, wave * 16, start), lit = out(span(age, wave * 16, wave * 16 + 8)) * (1 - span(z, half - 2, half));
                if (lit > .04) for (int i = -1; i < 2; i += 2) c.model(slot + (i + 1) / 2, glow((.14 + .3 * near) * lit, RGB[EMBER]), new V(x, .05, i * half / 2), new V(WIDTH, half, 1), flat(0));
                double up = Math.min(out(span(age, start - 13, start - 4)), 1 - span(z, half - 1, half + .5));
                if (up > .05 && t < ticks()) {
                    rider(c, slot + 2, new V(x, 0, z), t < 0 ? 0 : t, up, t < 0 && age > start - 8);
                    if (t >= 0 && age % 2 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.ASH), new V(x, .4, z - 1.2));
                    if (t >= 0 && t % 4 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SMALL_FLAME, V.UP, .04), new V(x + jitter(lane, t) * .4, .2, z - 1));
                }
                slot += 12;
            }
            for (int wave = 0; wave < 2; wave++) {
                int t = age - windup - wave * BETWEEN;
                if (t == -14) c.soundAt(Layer.IMPACT, new V(0, 1, -room), "entity.horse.angry", .8f, .6f);
                if (t == 0) c.soundAt(Layer.IMPACT, new V(0, 1, -room), "item.goat_horn.sound.3", .5f, 1.1f);
                if (t >= 0 && t < ticks() && t % 4 == 0) c.soundAt(Layer.BODY, new V(0, 0, along(t)), "entity.horse.gallop", .9f, .6f);
            }
        }
    }
    /** 8 slots. Horse and rider of ash, with embers inside. */
    private static void rider(Canvas c, int slot, V at, int t, double size, boolean rears) {
        double beat = t * .75, hop = Math.abs(Math.sin(beat)) * .22, pitch = rears ? -.45 : Math.sin(beat) * .1;
        Quat turn = Quat.axis(X, pitch);
        Look[] looks = {ASH, ASH, ASH, EMBERS, EMBERS, CLOTH[EMBER], IRON, WOOD};
        V[] places = {new V(0, 1.15, 0), new V(0, 1.65, .85), new V(0, 1.95, 1.2), new V(0, .42, .55 + Math.sin(beat) * .35), new V(0, .42, -.55 - Math.sin(beat) * .35), new V(0, 1.95, -.1), new V(0, 2.5, -.05), new V(-.42, 1.8, .9)};
        V[] shapes = {new V(.7, .7, 1.7), new V(.34, .9, .42), new V(.34, .36, .75), new V(.52, .84, .2), new V(.52, .84, .2), new V(.6, .7, .36), new V(.44, .44, .44), new V(.1, .1, 3)};
        for (int i = 0; i < 8; i++) {
            Quat mine = i == 1 ? turn.mul(Quat.axis(X, .5)) : i == 3 ? turn.mul(Quat.axis(X, -Math.sin(beat) * .7)) : i == 4 ? turn.mul(Quat.axis(X, Math.sin(beat) * .7)) : turn;
            c.model(slot + i, looks[i], at.add(turn.rotate(places[i].mul(size)).add(new V(0, hop, 0))), shapes[i].mul(size), mine);
        }
    }

    // ---- the armies

    /** Three armies stand around the field. Their spears point up, until they understand. */
    static final class Armies extends TrackedEffect {
        private static final int SPEARS = 4;
        private final double room, turned;
        private final boolean[] awake;
        private final double[] lean = new double[3];
        Armies(Anchor anchor, double room, double turned, boolean[] awake) { super(anchor, VfxRuntime.MAX_DURATION, 10); this.room = room; this.turned = turned; this.awake = awake; }
        @Override public double extent() { return 26; }
        @Override protected void draw(int age, double closing, Canvas c) {
            for (int i = 0; i < 3; i++) {
                lean[i] += ((awake[i] ? 1 : 0) - lean[i]) * .1;
                army(c, i * 6, i, turned + i * Math.PI * 2 / 3, room + 1.2, out(span(age, i * 5, i * 5 + 14)) * (1 - closing), lean[i] * .95, age);
            }
        }
    }
    /** 6 slots. A row of shields, a row of spears and eyes between them. Lean 0 is upright, 1 points at the middle. */
    private static void army(Canvas c, int slot, int army, double angle, double far, double up, double lean, int age) {
        if (up < .05) return;
        Quat turn = Quat.axis(V.UP, angle);
        c.model(slot, WOOL[army], VfxMath.polar(far, angle, .75 * up), new V(5.4, 1.4 * up, .24), turn);
        c.model(slot + 1, IRON, VfxMath.polar(far + .4, angle, 1.75 * up), new V(5, .42 * up, .42), turn);
        for (int i = 0; i < 4; i++) {
            V foot = VfxMath.polar(far + .6, angle, .9).add(turn.rotate(new V((i - 1.5) * 1.35, 0, 0)));
            column(c, slot + 2 + i, WOOD, foot, VfxMath.polar(1, angle + Math.PI, 0).mul(Math.sin(lean * 1.5)).add(new V(0, Math.cos(lean * 1.5) + .02, 0)), (3.4 + .1 * Math.sin(age * .1 + i)) * up, .13, 0);
        }
    }
    /** An army throws its spears, and for the first time it throws them at him. They stick around him. From is local to him. */
    record Salute(V from, int army, int ticks) implements Effect {
        static final int FLIGHT = 16;
        @Override public int modelBudget() { return 32; }
        @Override public int duration() { return ticks; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            double gone = in(span(age, ticks - 10, ticks));
            V way = new V(-from.x(), 0, -from.z()).unit(), side = new V(way.z(), 0, -way.x());
            for (int i = 0; i < 7; i++) {
                double q = span(age, i * .7, FLIGHT + i * .7), off = (i - 3) * .42;
                // He may stand at the other end of the field, and an effect does not reach further than 32 blocks.
                V start = from.mul(Math.min(1, 26 / from.length())).add(side.mul((i - 3) * .9)).add(new V(0, 2, 0)), goal = way.mul(i % 3 * .5 - .9).add(side.mul(off)).add(new V(0, i % 2 == 0 ? .5 : 1.5, 0));
                V at = start.lerp(goal, q).add(new V(0, swell(q) * 4, 0)), next = start.lerp(goal, Math.min(1.05, q + .05)).add(new V(0, Math.sin(Math.PI * (q + .05)) * 4, 0));
                V point = q < 1 ? next.sub(at).unit() : way.add(new V(0, -.7, 0)).unit();
                column(c, i * 4, WOOD, at.sub(point.mul(2.6)), point, 2.7 * (1 - gone), .17, 0);
                c.model(i * 4 + 1, IRON, at, new V(.26, .55, .26).mul(1 - gone), Quat.stand(point));
                // A pennant on every spear, so one sees whose it is, and a trail as long as it flies.
                c.model(i * 4 + 2, CLOTH[army], at.sub(point.mul(.95)).add(new V(0, -.1, 0)), new V(.07, .85, .55).mul(1 - gone), Quat.stand(point));
                if (q > 0 && q < 1) c.beam(i * 4 + 3, glow(.5, RGB[army]), start.lerp(goal, Math.max(0, q - .22)).add(new V(0, swell(Math.max(0, q - .22)) * 4, 0)), at.sub(point.mul(2.4)), .16);
            }
            if (age == 1) { c.soundAt(Layer.IMPACT, from, "item.trident.throw", 1, .7f); c.soundAt(Layer.IMPACT, from, "entity.ravager.roar", .5f, 1.3f); }
            if (age == FLIGHT || age == FLIGHT + 3) { c.sound(Layer.IMPACT, "item.trident.hit", 1, .7f); burst(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, 1.3, 0), 12, .4); }
        }
    }

    // ---- the end

    /**
     * His helmet falls off and rolls to the feet of the armies, and there is nobody in it. The armour stands for a moment as
     * if it had not noticed. Then it is very quiet, and somebody puts down a sword. Local to him, who looks at a player.
     */
    record Truce(Kit kit) implements Effect {
        static final int SPEAKS = 34, FIRST = 56, TICKS = 100;
        @Override public int duration() { return TICKS; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            double left = 1 - in(span(age, 90, TICKS));
            var spine = KNEELING.blend(STANDING, smooth(span(age, 0, 8))).blend(KNEELING, smooth(span(age, 36, 46))).blend(SUNKEN, smooth(span(age, 46, 52)));
            V right = PROPPED.at().lerp(new V(-1, 1.7, .2), smooth(span(age, 0, 10))).lerp(new V(-.8, .5, .8), smooth(span(age, 36, 50)));
            body(c, new Puppet.Stance(spine, right, new V(-right.x(), right.y(), right.z()), 0, 0, 1 - left), kit, age < 8, age * .12);
            if (age >= 8) {
                // Off the shoulders, one hop, and a long slow roll.
                double drop = span(age, 8, 15), hop = span(age, 15, 22), roll = out(span(age, 22, 44));
                V at = new V(0, 2.7, .3).lerp(new V(.1, .28, 1.1), in(drop)).lerp(new V(.2, .28, 2), hop).add(new V(0, swell(hop) * .5, 0)).add(new V(.5 * roll, 0, 1.7 * roll));
                var p = new Puppet(c, SCALE * left, new Puppet.Stance(STANDING, V.ZERO, V.ZERO, 0, 0, 0));
                Quat turn = Quat.axis(X, hop * Math.PI + roll * Math.PI * 2.9).mul(Quat.axis(V.FORWARD, .25 * roll));
                if (left > .06) helm(p, 30, at.mul(1 / (SCALE * left)), turn, GREY);
                if (age == 15 || age == 22) c.soundAt(Layer.IMPACT, at, "block.anvil.place", age == 15 ? .7f : .4f, age == 15 ? 1.1f : 1.4f);
                if (age > 22 && age < 42 && age % 6 == 0) c.soundAt(Layer.BODY, at, "block.netherite_block.hit", .4f, 1.2f);
            }
            if (age == 48) c.sound(Layer.IMPACT, "item.armor.equip_chain", .6f, .5f);
            // Nothing is heard now. Then the first sword, and after it the others.
            for (int i = 0; i < 3; i++) {
                int at = FIRST + i * 11;
                double down = smooth(span(age, at, at + 10));
                if (age < at) continue;
                V place = VfxMath.polar(2.4, (i - 1) * .75, 0).add(new V(0, 1.1 * (1 - down) + .08, 1.6));
                sword(c, 40 + i * 5, Blade.of("iron_block", "iron_block", i == 0 ? "gold_block" : i == 1 ? "waxed_copper_block" : "orange_concrete", i == 0 ? "blue_concrete" : i == 1 ? "purple_concrete" : "red_concrete"), place, VfxMath.polar(1, (i - 1) * .75 + 2.6, 0), V.UP, 2 * left);
                if (age == at + 9) c.soundAt(Layer.IMPACT, place, i == 0 ? "block.chain.place" : "block.wool.place", i == 0 ? .6f : .8f, .7f);
            }
        }
    }
    private static final Motion.Pose PROPPED = Motion.pose(new V(-.7, 2, .9), V.UP, V.FORWARD);
    /** The three armies at the end: they let their spears sink. Local to the middle of the field. */
    record Standing(double room, double turned) implements Effect {
        @Override public int duration() { return Truce.TICKS; }
        @Override public double extent() { return 26; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 3; i++) {
                double tired = smooth(span(age, Truce.FIRST + i * 11, Truce.FIRST + 14 + i * 11));
                army(c, i * 6, i, turned + i * Math.PI * 2 / 3, room + 1.2, 1 - in(span(age, 90, Truce.TICKS)), .12 + .88 * tired, 0);
            }
        }
    }
}
