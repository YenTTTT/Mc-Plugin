package com.customrpg.crown.travel;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** How people leave and arrive: by waystone, by boat, by lamplight; and what the seal answers. */
final class TravelVfx {
    private static final int STARLIGHT = 0xFFE9A8, SOUL = 0x5FD3D3;
    private TravelVfx() {}

    abstract static class Scene implements Effect {
        private final int ticks;
        Scene(int ticks) { this.ticks = ticks; }
        @Override public int duration() { return ticks; }
        @Override public double extent() { return 30; }
    }

    // ---- the waystone

    /** Eight shards break out of the ground, circle ever closer, and become one star that shoots into the sky. */
    static Effect depart() {
        return new Scene(54) {
            @Override public void frame(int age, Canvas canvas) {
                double close = in(span(age, 14, 34)), turn = age * .05 + in(span(age, 0, 36)) * 7;
                if (age < 36) {
                    for (int i = 0; i < 8; i++) {
                        double born = out(span(age, i, i + 9));
                        if (born <= 0) continue;
                        double angle = turn + i * Math.PI / 4, radius = 1.7 - 1.25 * close;
                        V at = VfxMath.polar(radius, angle, -.5 + .7 * born + 1.1 * close);
                        V lean = new V(-at.x() * .25 * (1 - close), 1, -at.z() * .25 * (1 - close)).unit();
                        crystal(canvas, i * 2, Look.block(i % 2 == 0 ? "amethyst_block" : "purple_stained_glass"), at, lean, 1.3 + .5 * close, .3, angle);
                    }
                    if (age > 4) runes(canvas, 16, "starroad", (int) (230 * out(span(age, 4, 14))) << 24 | STARLIGHT, new V(0, .06, 0), 2.1 - .6 * close, -age * .04, .4);
                    if (age == 0) canvas.sound(Layer.BODY, "block.respawn_anchor.charge", .6f, 1.5f);
                    if (age % 9 == 4) canvas.sound(Layer.BODY, "block.amethyst_block.chime", .7f, .7f + age * .03f);
                    return;
                }
                double fly = in(span(age, 36, 47)), wave = out(span(age, 36, 50));
                if (age == 36) {
                    canvas.sound(Layer.IMPACT, "entity.firework_rocket.launch", .8f, .8f);
                    canvas.sound(Layer.IMPACT, "block.beacon.deactivate", .5f, 1.8f);
                    burst(canvas, Layer.IMPACT, ParticleKind.END_ROD, new V(0, 1.2, 0), 12, .18);
                }
                for (int i = 0; i < 6 && fly < 1; i++) {
                    double late = in(span(age - i * .7, 36, 47));
                    canvas.model(20 + i, Look.block(i < 2 ? "shroomlight" : "sea_lantern"), new V(0, 1.2 + 24 * late, 0), new V(.5 - i * .07, .5 - i * .07 + fly * 1.4, .5 - i * .07), Quat.axis(V.UP, age * .4 + i));
                }
                if (wave < 1) ring(canvas, 30, Look.block("amethyst_block"), new V(0, .1, 0), V.UP, .5 + 2.6 * wave, 12, .12 * (1 - wave) + .01, 0);
                debris(canvas, 44, Look.block("amethyst_block"), 4, new V(0, .5, 0), .14, .2, age - 36, .16 * (1 - span(age, 44, 54)) + .01);
            }
        };
    }
    /** The star comes down, the shards stand for a moment around whoever was inside, and sink. */
    static Effect arrive() {
        return new Scene(40) {
            @Override public void frame(int age, Canvas canvas) {
                if (age < 7) {
                    for (int i = 0; i < 5; i++) canvas.model(i, Look.block(i < 2 ? "shroomlight" : "sea_lantern"), new V(0, 1 + 20 * (1 - in(span(age - i * .6, 0, 7))), 0), new V(.5 - i * .07, 1.5, .5 - i * .07), Quat.axis(V.UP, age * .4));
                    return;
                }
                if (age == 7) {
                    canvas.sound(Layer.IMPACT, "block.amethyst_cluster.break", 1, .7f);
                    canvas.sound(Layer.IMPACT, "block.amethyst_block.resonate", 1, 1.1f);
                    burst(canvas, Layer.IMPACT, ParticleKind.END_ROD, new V(0, .4, 0), 12, .16);
                }
                double stand = pop(span(age, 7, 13)), sink = in(span(age, 24, 40)), wave = out(span(age, 7, 20));
                for (int i = 0; i < 8; i++) {
                    V foot = VfxMath.polar(1.3, i * Math.PI / 4, -.1 - 1.2 * sink);
                    crystal(canvas, 10 + i * 2, Look.block(i % 2 == 0 ? "amethyst_block" : "purple_stained_glass"), foot, new V(foot.x() * .5, 1, foot.z() * .5).unit(), (1 + noise(3, i) * .9) * stand + .01, .32, i);
                }
                if (wave < 1) ring(canvas, 26, Look.block("sea_lantern"), new V(0, .1, 0), V.UP, .6 + 2.4 * wave, 12, .1 * (1 - wave) + .01, .2);
            }
        };
    }

    // ---- the ferry

    /** A small boat with a lantern on the bow, rocking under whoever crosses. It comes up out of the mist and goes back into it. */
    static Effect boat(boolean arriving) {
        int ticks = arriving ? 34 : 48;
        return new Scene(ticks) {
            @Override public void frame(int age, Canvas canvas) {
                double there = arriving ? 1 - in(span(age, 18, 34)) : out(span(age, 0, 12)), gone = arriving ? 1 : 1 - in(span(age, 40, 48));
                double size = Math.max(.02, there * gone), rock = Math.sin(age * .28) * .09;
                Quat tilt = Quat.axis(V.FORWARD, rock);
                Look plank = Look.block("spruce_planks").shaded(), dark = Look.block("dark_oak_planks").shaded();
                canvas.model(0, dark, tilt.rotate(new V(0, .06, 0)), new V(1.3 * size, .12, 2.6 * size), tilt);
                for (int side = -1; side <= 1; side += 2) {
                    canvas.model(side + 2, plank, tilt.rotate(new V(.7 * side * size, .32, 0)), new V(.12, .5 * size, 2.6 * size), tilt.mul(Quat.axis(V.FORWARD, -.22 * side)));
                    // Bow and stern meet in a point.
                    canvas.model(side + 5, plank, tilt.rotate(new V(.36 * side * size, .36, 1.6 * size)), new V(.12, .5 * size, 1 * size), tilt.mul(Quat.axis(V.UP, -.75 * side)));
                    canvas.model(side + 8, plank, tilt.rotate(new V(.36 * side * size, .36, -1.6 * size)), new V(.12, .5 * size, 1 * size), tilt.mul(Quat.axis(V.UP, .75 * side)));
                }
                canvas.model(12, Look.block("stripped_spruce_log").shaded(), tilt.rotate(new V(0, .9, 1.95 * size)), new V(.1, 1.5 * size, .1), tilt);
                canvas.model(13, Look.block("lantern"), tilt.rotate(new V(0, 1.5 * size, 1.7 * size)), .6 * size, tilt.mul(Quat.axis(new V(1, 0, 0), rock * 2)));
                // The pole goes in, pushes, comes out.
                double push = Math.sin(age * .2);
                column(canvas, 14, Look.block("stripped_oak_log").shaded(), new V(1.05, 0, -.9 - push * .8), new V(0, 1, .5 * push).unit(), 3 * size, .09, 0);
                for (int i = 0; i < 2; i++) {
                    double out = (age / 24.0 + i * .5) % 1;
                    ring(canvas, 20 + i * 12, Look.block("light_blue_stained_glass"), new V(0, .03, 0), V.UP, 1.5 + 1.6 * out, 12, .09 * (1 - out) * size + .01, i * .2);
                }
                if (age == 0) { canvas.sound(Layer.BODY, "entity.boat.paddle_water", 1, .8f); canvas.sound(Layer.BODY, "block.wood.hit", .6f, .6f); }
                if (age % 14 == 7) canvas.sound(Layer.BODY, "entity.boat.paddle_water", .8f, .9f);
                if (age % 4 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.CLOUD, new V(0, 0, -1), .04), new V(jitter(age, 1) * 1.5, .15, -1.8));
            }
        };
    }

    // ---- the short way below

    /** Two rows of lamps light up one after the other along a way nobody else sees, then they go out from behind. */
    static Effect lamps() {
        return new Scene(50) {
            @Override public void frame(int age, Canvas canvas) {
                for (int i = 0; i < 6; i++) for (int side = -1; side <= 1; side += 2) {
                    double lit = pop(span(age, i * 5, i * 5 + 7)) * (1 - in(span(age, 34 + i * 2, 40 + i * 2)));
                    int slot = i * 4 + (side + 1);
                    if (lit <= .02) continue;
                    V foot = new V(1.2 * side, 0, .2 + i * 1.1);
                    column(canvas, slot, Look.block("polished_blackstone").shaded(), foot, V.UP, 1 * lit, .16, 0);
                    canvas.model(slot + 1, Look.block("soul_lantern"), foot.add(new V(0, 1 * lit + .25, 0)), .6 * lit, Quat.axis(V.UP, Math.sin(age * .1 + i) * .2));
                    if (age == i * 5 + 1 && side < 0) canvas.soundAt(Layer.BODY, foot, "block.lantern.place", .7f, .7f + i * .08f);
                    if (age == i * 5 + 5) canvas.point(Layer.BODY, Paint.moving(ParticleKind.SOUL_FLAME, V.UP, .03), foot.add(new V(0, 1.3, 0)));
                }
                if (age == 36) canvas.sound(Layer.BODY, "block.candle.extinguish", .9f, .6f);
            }
        };
    }

    /** A single lamp beside a way that only some can see. */
    static Effect lamp() {
        return new Scene(44) {
            @Override public void frame(int age, Canvas canvas) {
                canvas.model(0, Look.block("polished_blackstone").shaded(), new V(.8, .5, 0), new V(.18, 1, .18), Quat.IDENTITY);
                canvas.model(1, Look.block("soul_lantern"), new V(.8, 1.25, 0), .62, Quat.axis(V.UP, .15 * Math.sin(age * Math.PI / 20)));
                if (age % 11 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.SOUL_FLAME, V.UP, .02), new V(.8, 1.6, 0));
            }
        };
    }

    // ---- the seal

    /** Twelve locks in a circle and one hole. The wheel turns, finds nothing that fits, and stops hard. */
    static Effect sealed() {
        return new Scene(36) {
            @Override public void frame(int age, Canvas canvas) {
                double shown = envelope(age, 5, 36, 10), turn = age < 14 ? smooth(age / 14.0) * .6 : .6 - .12 * Math.sin((age - 14) * 1.4) * Math.exp(-(age - 14) * .25);
                wheel(canvas, shown, turn, 0);
                if (age == 0) canvas.sound(Layer.BODY, "block.grindstone.use", .5f, .5f);
                if (age == 14) { canvas.sound(Layer.IMPACT, "block.vault.reject_rewarded_player", 1, .6f); canvas.sound(Layer.IMPACT, "block.chain.place", 1, .5f); }
            }
        };
    }
    /** The thirteenth lock lights up. The wheel turns once around, and every lock flies apart. */
    static Effect opened() {
        return new Scene(70) {
            @Override public void frame(int age, Canvas canvas) {
                if (age < 44) {
                    wheel(canvas, out(span(age, 0, 6)), smooth(span(age, 14, 44)) * Math.PI * 2, out(span(age, 6, 14)));
                    if (age == 6) canvas.sound(Layer.BODY, "particle.soul_escape", 1, .8f);
                    if (age == 14) canvas.sound(Layer.BODY, "block.iron_door.open", 1, .5f);
                    if (age > 14 && age % 6 == 0) canvas.sound(Layer.BODY, "block.chain.step", .9f, .6f);
                    return;
                }
                if (age == 44) {
                    canvas.sound(Layer.IMPACT, "block.vault.open_shutter", 1, .5f);
                    canvas.sound(Layer.IMPACT, "block.bell.resonate", 1, .6f);
                    burst(canvas, Layer.IMPACT, ParticleKind.SOUL_FLAME, new V(0, 2.4, 0), 18, .2);
                }
                double t = age - 44, small = 1 - in(span(age, 52, 70));
                for (int i = 0; i < 13; i++) {
                    V way = spoke(i, Math.PI * 2);
                    V at = new V(0, 2.4, 0).add(way.mul(2.1 + t * .16)).add(new V(0, t * .05 - t * t * .009, jitter(5, i) * t * .06));
                    canvas.model(i, Look.block(i == 12 ? "soul_lantern" : "chiseled_deepslate"), at, .5 * small + .01, Quat.axis(new V(jitter(1, i), 1, jitter(2, i)), t * .2));
                }
            }
        };
    }
    private static V spoke(int i, double turn) { double a = Math.PI / 2 + i * Math.PI * 2 / 13 + turn + Math.PI * 2 / 13; return new V(Math.cos(a), Math.sin(a), 0); }
    private static void wheel(Canvas canvas, double shown, double turn, double thirteenth) {
        V middle = new V(0, 2.4, 0);
        if (shown <= .02) return;
        for (int i = 0; i < 13; i++) {
            double size = i < 12 ? shown : thirteenth;
            V at = middle.add(spoke(i, turn).mul(2.1 * (.6 + .4 * shown)));
            Quat spin = Quat.axis(V.FORWARD, turn + i * Math.PI * 2 / 13);
            if (i == 12 && size <= .02) { canvas.model(12, Look.glyph("？", (int) (200 * shown) << 24 | SOUL), at, .7, Quat.IDENTITY); continue; }
            canvas.model(i, Look.block(i == 12 ? "soul_lantern" : "chiseled_deepslate"), at, .5 * size, spin);
            if (i < 12) canvas.model(14 + i, Look.rune(String.valueOf((char) ('a' + i * 2)), (int) (230 * shown) << 24 | SOUL), at.add(new V(0, 0, .3)), .4, Quat.IDENTITY);
        }
        ring(canvas, 28, Look.block("polished_deepslate"), middle, V.FORWARD, 1.5 * shown, 12, .12, turn);
        canvas.model(42, Look.block("sculk"), middle, new V(.7 * shown, .7 * shown, .12), Quat.axis(V.FORWARD, -turn));
    }
}
