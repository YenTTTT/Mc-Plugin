package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayVfx;
import com.customrpg.crown.quest.play.Scope.Draw;
import com.customrpg.crown.quest.play.kinds.Drill.Sign;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.Location;
import org.bukkit.entity.Mob;

import java.util.List;

import static com.customrpg.vfx.VfxShapes.*;

/** Straw that rolls, bounces, bursts and gets promoted. */
final class DrillVfx {
    /** Where a hat sits on the trainer. */
    static final double TRAINER = 1.98;
    private static final Look HAY = Look.block("hay_block[axis=x]").shaded(), BUNDLE = Look.block("hay_block[axis=y]").shaded(), BOARD = Look.block("stripped_oak_log[axis=x]").shaded(), FRAME = Look.block("spruce_planks").shaded(),
            HEAD = Look.block("jack_o_lantern[facing=south]"), BAND = Look.block("red_wool").shaded(), TICK = Look.block("spruce_planks"), ROPE = Look.block("stripped_spruce_wood").shaded();
    private static final double ROUND = .85;
    private static final V SIDE = new V(1, 0, 0);
    private DrillVfx() {}

    /** 3 slots. A round bale lying on its side. */
    private static void bale(Canvas canvas, int slot, V at, double size, Quat turn) {
        for (int i = 0; i < 3; i++) canvas.model(slot + i, HAY, at, new V((1.9 - .03 * i) * size, 1.22 * size, 1.22 * size), turn.mul(Quat.axis(SIDE, i * Math.PI / 6)));
    }
    /** 3 slots. @param at its lower edge */
    private static void hat(Canvas canvas, int slot, V at, double size, Quat turn) {
        canvas.model(slot, BUNDLE, at.add(turn.rotate(new V(0, .05 * size, 0))), new V(1.5, .1, 1.5).mul(size), turn);
        canvas.model(slot + 1, BUNDLE, at.add(turn.rotate(new V(0, .3 * size, 0))), new V(.8, .45, .8).mul(size), turn);
        canvas.model(slot + 2, BAND, at.add(turn.rotate(new V(0, .15 * size, 0))), new V(.86, .14, .86).mul(size), turn);
    }
    private static void crash(Canvas canvas, V at) {
        burst(canvas, Layer.IMPACT, ParticleKind.POOF, at, 8, .16);
        canvas.soundAt(Layer.IMPACT, at, "block.grass.break", 1f, .6f);
        canvas.soundAt(Layer.IMPACT, at, "entity.goat.ram_impact", .5f, .8f);
    }

    /** Three boards above the scarecrows. Whichever lesson is over turns around once and is ticked off. */
    static Draw signs(List<Sign> signs, V middle) {
        return (age, canvas) -> {
            for (int i = 0; i < signs.size(); i++) {
                Sign sign = signs.get(i);
                int slot = i * 9, since = sign.done < 0 ? -1 : age - sign.done;
                V at = sign.at.sub(middle);
                double in = pop(span(age, 4 + i * 6, 14 + i * 6));
                if (in < .02) continue;
                double turned = since < 0 ? .04 * Math.sin(age * .07 + i) : Math.PI * 2 * out(span(since, 0, 22));
                boolean learnt = since >= 6;
                Quat turn = Quat.axis(V.UP, turned);
                canvas.model(slot, FRAME, at, new V(2.3, 1.3, .1).mul(in), turn);
                canvas.model(slot + 1, learnt ? PlayVfx.GOLD : BOARD, at, new V(2.1, 1.1, .14).mul(in), turn);
                column(canvas, slot + 2, ROPE, at.add(new V(0, -1.05, 0)), V.UP, .5, .14, 0);
                if (learnt) {
                    double tick = pop(span(since, 12, 20));
                    V low = at.add(new V(-.12, -.3, .14));
                    if (tick > .02) { canvas.beam(slot + 3, TICK, low, low.add(new V(-.3, .3, 0).mul(tick)), .15); canvas.beam(slot + 4, TICK, low, low.add(new V(.55, .66, 0).mul(tick)), .15); }
                    if (since == 14) burst(canvas, Layer.IMPACT, ParticleKind.WAX_ON, at.add(new V(0, 0, .4)), 12, .5);
                    continue;
                }
                canvas.model(slot + 5, Look.glyph(sign.name, 0xFF3A2410), at.add(turn.rotate(new V(0, .24, .09))), .46 * in, turn);
                canvas.model(slot + 6, Look.glyph(sign.key, 0xFF8A1F14), at.add(turn.rotate(new V(0, -.26, .09))), .5 * in, turn);
            }
            Sign next = signs.stream().filter(sign -> sign.done < 0).findFirst().orElse(null);
            if (next != null) PlayVfx.arrow(canvas, 28, next.at.sub(middle).add(new V(0, .95, 0)), .8, age);
        };
    }

    /** Loose straw is pulled together into something the size of a man. */
    record Weave() implements Effect {
        static final int READY = 18;
        @Override public int duration() { return READY + 14; }
        @Override public void frame(int age, Canvas canvas) {
            if (age == 0) canvas.sound(Layer.BODY, "block.grass.step", 1f, .6f);
            if (age == READY) { canvas.sound(Layer.IMPACT, "block.grass.place", 1f, .8f); burst(canvas, Layer.IMPACT, ParticleKind.POOF, new V(0, 1, 0), 6, .1); }
            if (age >= READY) { debris(canvas, 0, BUNDLE, 9, new V(0, 1.2, 0), .1, .24, age - READY, .2); return; }
            for (int i = 0; i < 10; i++) {
                double t = in(span(age, i * .6, READY)), turn = i * 2.4 + t * 5, far = 2.3 * (1 - t) + .22;
                V at = VfxMath.polar(far, turn, .1 + t * (.2 + i * .17));
                canvas.model(i, BUNDLE, at, new V(.34 + .2 * t, .16 + .2 * t, .34 + .2 * t), Quat.axis(scatter(4, i), (1 - t) * 6));
            }
        }
    }

    /** Heaved over the fence, rocking on the spot, then away along the lane until it goes to pieces. Straw stays behind. */
    record Bale(int start, double speed, double length) implements Effect {
        private static final int HOP = 14, TRAIL = 10;
        private int end() { return start + (int) Math.ceil(length / speed); }
        @Override public int duration() { return end() + 36; }
        @Override public double extent() { return 28; }
        @Override public void frame(int age, Canvas canvas) {
            int end = end();
            double way = Math.max(0, age - start) * speed;
            for (int i = 0; i < TRAIL; i++) {
                double mark = length * (i + .6) / TRAIL, size = 1 - in(span(age, end + 10 + i, end + 32));
                if (way > mark && size > .02) canvas.model(3 + i, BUNDLE, new V(jitter(8, i) * .7, .03, mark), new V(.55 * size, .05, .22 * size), Quat.axis(V.UP, i * 1.9));
            }
            if (age >= end) {
                if (age == end) crash(canvas, new V(0, ROUND, length));
                debris(canvas, 14, BUNDLE, 14, new V(0, .7, length), .2, .38, age - end, .42);
                return;
            }
            if (age < HOP) {
                double t = age / (double) HOP;
                bale(canvas, 0, VfxMath.bezier(new V(0, .6, -4), new V(0, 4.4, -3), new V(0, 4, -.6), new V(0, ROUND, 0), t), .7 + .3 * t, Quat.axis(SIDE, t * 4));
                return;
            }
            if (age == HOP) { canvas.sound(Layer.BODY, "block.grass.fall", 1f, .5f); burst(canvas, Layer.BODY, ParticleKind.DUST_PLUME, new V(0, .2, 0), 6, .1); }
            // It rocks further and further back before it lets go.
            double rock = age < start ? .45 * Math.sin((age - HOP) * .42) * span(age, HOP, start) : 0;
            double hop = .32 * Math.abs(Math.sin(way * .8)) * span(way, 0, 2);
            bale(canvas, 0, new V(0, ROUND + hop, way + rock * ROUND), 1, Quat.axis(SIDE, 4 + way / ROUND + rock));
            if (age >= start && age % 4 == 0) { canvas.point(Layer.BODY, Paint.of(ParticleKind.DUST_PLUME), new V(0, .1, way - .8)); canvas.soundAt(Layer.BODY, new V(0, .5, way), "block.grass.step", 1f, .5f); }
        }
    }

    /** Bales from all sides that come down together. */
    record Rain(List<V> spots, int ticks) implements Effect {
        @Override public int duration() { return ticks + 26; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas canvas) {
            for (int i = 0; i < spots.size(); i++) {
                V spot = spots.get(i), from = spot.unit().mul(13);
                int slot = i * 5;
                if (age >= ticks) {
                    if (age == ticks && i % 3 == 0) crash(canvas, spot.add(new V(0, .6, 0)));
                    debris(canvas, slot, BUNDLE, 5, spot.add(new V(0, .6, 0)), .17, .36, age - ticks, .5);
                    continue;
                }
                double t = span(age, 6 + i % 3 * 3, ticks);
                if (t <= 0) continue;
                if (age == 6 + i % 3 * 3 + 2 && i < 3) canvas.soundAt(Layer.BODY, from, "entity.ender_dragon.flap", .5f, 1.4f);
                bale(canvas, slot, VfxMath.bezier(from, from.add(new V(0, 9, 0)), spot.add(new V(0, 10, 0)), spot.add(new V(0, ROUND, 0)), t), .85, Quat.axis(V.UP, i * 1.1).mul(Quat.axis(SIDE, t * 7)));
            }
        }
    }
    /** Somebody has straw in the hair now. */
    record Struck() implements Effect {
        @Override public int duration() { return 22; }
        @Override public void frame(int age, Canvas canvas) {
            if (age == 0) { canvas.sound(Layer.IMPACT, "block.grass.break", 1f, .8f); canvas.sound(Layer.IMPACT, "entity.player.attack.knockback", .6f, .8f); burst(canvas, Layer.IMPACT, ParticleKind.POOF, new V(0, .5, 0), 5, .12); }
            debris(canvas, 0, BUNDLE, 10, new V(0, .7, 0), .2, .34, age, .22);
        }
    }

    /** What the bales have left rolls together, climbs onto itself, puts a head on and then a hat. +z is where it looks. */
    record Rise() implements Effect {
        static final int READY = 84;
        private record Part(V to, V size, int leaves) {}
        private static final List<Part> PARTS = List.of(new Part(new V(-.28, .5, 0), new V(.42, 1, .42), 22), new Part(new V(.28, .5, 0), new V(.42, 1, .42), 26), new Part(new V(0, 1.4, 0), new V(1.05, .85, .62), 33),
                new Part(new V(-.75, 1.4, 0), new V(.3, .95, .3), 42), new Part(new V(.75, 1.4, 0), new V(.3, .95, .3), 46));
        private static final int FLIGHT = 10, SKULL = 54, HAT = 64;
        @Override public int duration() { return READY + 20; }
        @Override public void frame(int age, Canvas canvas) {
            if (age >= READY) {
                if (age == READY) { burst(canvas, Layer.IMPACT, ParticleKind.POOF, new V(0, 1.3, 0), 14, .2); canvas.sound(Layer.IMPACT, "item.goat_horn.sound.2", .5f, 1.3f); }
                debris(canvas, 0, BUNDLE, 16, new V(0, 1.4, 0), .24, .34, age - READY, .28);
                return;
            }
            // Awake: it trembles, straightens up and looks around.
            double awake = span(age, HAT + FLIGHT, READY), shake = .05 * Math.sin(age * 2.1) * swell(awake);
            for (int i = 0; i < PARTS.size(); i++) part(canvas, i, PARTS.get(i), age, shake);
            if (age >= SKULL) {
                double t = in(span(age, SKULL, SKULL + 8)), bounce = .3 * swell(span(age, SKULL + 8, SKULL + 14));
                V at = new V(shake, 2.2 + 3.2 * (1 - t) + bounce, 0);
                double look = .7 * Math.sin(awake * Math.PI * 2);
                canvas.model(6, HEAD, at, .8, Quat.axis(V.UP, look + (1 - t) * 5));
                if (age == SKULL + 8) canvas.sound(Layer.BODY, "block.wood.place", 1f, .7f);
                double down = in(span(age, HAT, HAT + FLIGHT)), sway = .5 * Math.sin(age * .5) * (1 - down);
                if (age >= HAT) hat(canvas, 7, new V(shake + sway, 2.6 + 2 * (1 - down), 0), .9, Quat.axis(V.UP, look).mul(Quat.axis(V.FORWARD, -sway * .6 + .1 * down)));
                if (age == HAT + FLIGHT) canvas.sound(Layer.BODY, "item.armor.equip_leather", 1f, .8f);
            }
        }
        private static void part(Canvas canvas, int slot, Part part, int age, double shake) {
            double a = slot * Math.PI * 2 / PARTS.size() + .5, rolled = out(span(age, 0, part.leaves - 4)), far = 6 - 4.2 * rolled;
            V ground = VfxMath.polar(far, a, .35);
            double t = span(age, part.leaves, part.leaves + FLIGHT), settle = 1 + .2 * swell(span(age, part.leaves + FLIGHT, part.leaves + FLIGHT + 6));
            V at = VfxMath.bezier(ground, ground.add(new V(0, 2.4, 0)), part.to.add(new V(0, 2, 0)), part.to, smooth(t)).add(new V(shake * part.to.y(), 0, 0));
            Quat rolling = Quat.axis(V.UP, a).mul(Quat.axis(SIDE, -far / .35 * (1 - t)));
            canvas.model(slot, BUNDLE, at, new V(.7, .7, .7).lerp(new V(part.size.x() * settle, part.size.y() * (2 - settle), part.size.z() * settle), t), t >= 1 ? Quat.IDENTITY : rolling);
            if (age < part.leaves && age % 8 == slot % 4 * 2) canvas.soundAt(Layer.BODY, at, "block.grass.step", .7f, .7f);
            if (age == part.leaves + FLIGHT) { canvas.soundAt(Layer.BODY, at, "block.grass.place", 1f, .6f + .1f * slot); canvas.point(Layer.BODY, Paint.of(ParticleKind.POOF), at); }
        }
    }
    /** The hat on the captain, wherever he goes. */
    static Draw worn(Mob captain, Location from) {
        return (age, canvas) -> {
            Location at = captain.getLocation();
            hat(canvas, 0, new V(at.getX() - from.getX(), at.getY() - from.getY() + 2.62, at.getZ() - from.getZ()), .9, Quat.axis(V.UP, -Math.toRadians(at.getYaw())).mul(Quat.axis(V.FORWARD, .1)));
        };
    }
    /** Straw snows, and the hat finds a new owner. @param to the head it lands on, seen from where the captain fell */
    record HatFlies(V to) implements Effect {
        static final int LANDS = 44;
        private static final int LAST = 190, STRAWS = 26;
        @Override public int duration() { return LAST; }
        @Override public double extent() { return 28; }
        @Override public void frame(int age, Canvas canvas) {
            V from = new V(0, 2.6, 0);
            double t = span(age, 0, LANDS), size = .9 * (1 - in(span(age, LAST - 10, LAST)));
            V at = VfxMath.bezier(from, from.add(new V(0, 6.5, 0)), to.add(new V(0, 6, 0)), to, t);
            double landed = span(age, LANDS, LANDS + 14), wobble = .28 * Math.sin((age - LANDS) * .8) * (1 - landed);
            hat(canvas, 0, at, size, age < LANDS ? Quat.axis(V.UP, t * 14).mul(Quat.axis(SIDE, .35 * swell(t))) : Quat.axis(V.UP, 14).mul(Quat.axis(V.FORWARD, .12 + wobble)));
            if (age == LANDS) canvas.soundAt(Layer.IMPACT, to, "item.armor.equip_leather", 1f, .7f);
            if (age < 16) debris(canvas, 3, BUNDLE, 12, new V(0, 1.3, 0), .22, .4, age, .4);
            for (int i = 0; i < STRAWS; i++) {
                double up = out(span(age, 0, 20)), high = 3.5 + 3 * noise(5, i), fall = Math.max(0, age - 20) * (.05 + .03 * noise(6, i)), y = 1.3 + high * up - fall;
                double rest = 1 - span(age, 120, 150);
                if (rest <= 0) continue;
                V out = VfxMath.polar((1 + 4.5 * noise(7, i)) * up, i * 2.4, Math.max(.03, y)).add(new V(y > .05 ? .35 * Math.sin(age * .13 + i) : 0, 0, 0));
                canvas.model(16 + i, i % 5 == 0 ? BAND : BUNDLE, out, new V(.42, .04, .1).mul(rest), y > .05 ? Quat.axis(scatter(9, i), age * .12 + i) : Quat.axis(V.UP, i));
            }
        }
    }
}
