package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of the weapons of the faceless marshal look like: three armies that had to agree on something once. */
final class MarshalVfx {
    private MarshalVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }
    private static final String[] SIDES = {"gold_block", "purple_concrete", "red_concrete"};
    private static final int[] SIDE_COLORS = {0xF0C24A, 0x9A5CE0, 0xE8452E};
    static final int SHIELDS = 9;
    private static final double RING = 2.7;
    /** Where a shield of the ring is, from the place where the sword was planted. */
    static V shieldAt(int i, double age) { return VfxMath.polar(RING, i * Math.PI * 2 / SHIELDS + age * .045, .8 + .06 * Math.sin(age * .1 + i)); }
    /** The phase of the anchor counts the shields that have been thrown; then nobody claps any more. */
    static Effect truce(Anchor ring, WeaponTheme theme, int ticks, double blow) {
        Look rim = Look.block("iron_block"), field = block(theme);
        return new Effect() {
            private int closed = -1;
            @Override public int duration() { return ticks + 34; }
            @Override public boolean done(int age) { return closed >= 0 && age - closed >= 14; }
            @Override public void frame(int age, Canvas c) {
                boolean thrown = ring.phase > 0; if (ring.ended() && closed < 0) closed = age;
                double since = closed < 0 ? 0 : age - closed, gone = 1 - in(span(since, 3, 13)), drop = fall(age, 0, 5, 2.5), open = pop(span(age, 4, 14)), clap = thrown ? 0 : in(span(age, ticks - 5, ticks));
                sword(c, 0, new Blade(field, WHITE, Look.block("gold_block"), BLACK), v(-1.35, 1.8 + drop, 1.1), DOWN, v(-.5, 0, 1), 2.1 * gone);
                double r = (RING + (thrown ? 0 : .5 * swell(span(age, ticks - 12, ticks - 4)))) * (1 - clap) + 1.45 * clap;
                for (int i = ring.phase; i < SHIELDS; i++) { V at = shieldAt(i, age), out = v(at.x(), 0, at.z()).unit(); shield(c, 5 + i * 3, Look.block(SIDES[i % 3]), rim, out.mul(r).add(up(at.y())), out, 1.4 * open * gone); }
                if (!thrown && closed < 0) ring(c, 32, Look.block("quartz_block"), up(.05), V.UP, RING * open, 12, .07, 0); else if (!thrown) shock(c, 32, WHITE, up(.6), blow, 12, span(since, 0, 12));
                if (age == 5) { crumbs(c, "stone", v(-1.35, 0, 1.1), .8, 10); wave(c, Layer.BODY, ParticleKind.END_ROD, up(.2), 12, .12); c.sound(Layer.IMPACT, "item.trident.hit_ground", 1, .6f); c.sound(Layer.BODY, "block.bell.resonate", .7f, 1.3f); }
                if (age == 8) c.sound(Layer.BODY, "item.shield.block", 1, .7f);
                if (age == closed && !thrown) { burst(c, Layer.IMPACT, ParticleKind.CRIT, up(1.1), 24, .45); wave(c, Layer.IMPACT, ParticleKind.CLOUD, up(.5), 20, .25); c.sound(Layer.IMPACT, "item.shield.break", 1, .6f); c.sound(Layer.IMPACT, "block.anvil.land", .7f, .8f); }
            }
        };
    }
    /** From its place in the ring: a shield thrown flat, over the head of whoever stands in the middle. The last one hits like a door. */
    static Effect flyingShield(WeaponTheme theme, V goal, int flight, int nth) {
        Look rim = Look.block("iron_block"), field = Look.block(SIDES[nth % 3]); int color = SIDE_COLORS[nth % 3]; boolean last = nth == SHIELDS - 1;
        return Clip.of(flight + 12, (age, c) -> {
            V end = c.local(c.origin().add(goal)); double side = nth % 2 == 0 ? 1 : -1, t = span(age, 0, flight), size = last ? 2 : 1.45;
            V over = up(1.9).add(v(side * 1.2, 0, end.z() * .25)), beyond = end.lerp(V.ZERO, .3).add(v(side * 1.4, 1, 0)), at = VfxMath.bezier(V.ZERO, over, beyond, end, t);
            if (age < flight) {
                V ahead = VfxMath.bezier(V.ZERO, over, beyond, end, Math.min(1, t + .1)).sub(at), way = ahead.length() < .01 ? V.FORWARD : ahead.unit(), flat = v(side * .35, 1, 0);
                shield(c, 0, field, rim, at, flat, size); // It lies in the air like a plate and spins.
                for (int i = 0; i < 2; i++) { V back = VfxMath.bezier(V.ZERO, over, beyond, end, Math.max(0, t - .22)); if (t > .1) c.beam(3 + i, i == 0 ? field : rim, back.add(leftOf(way).mul(i == 0 ? .3 : -.3)), at.add(leftOf(way).mul(i == 0 ? .3 : -.3)), i == 0 ? .16 : .08); }
                for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.dust(color, 1.1f), at.sub(way.mul(i * .4)));
            } else {
                double since = age - flight, gone = 1 - in(span(since, 3, 12)); V back = v(side * .1, .22, -.12);
                shield(c, 0, field, rim, end.add(back.mul(since)).sub(up(.02 * since * since)), VfxMath.rotate(V.FORWARD.mul(-1), scatter(c.seed(), 3), since * .5), size * .8 * gone);
                ring(c, 5, last ? WHITE : rim, end, V.FORWARD, .3 + (last ? 1.8 : .8) * out(span(since, 0, 8)), 10, .12 * (1 - span(since, 0, 9)) + .004, nth);
            }
            if (age == 0) { sound(c, Layer.BODY, "item.trident.throw", V.ZERO, .7, .8 + nth * .07); sound(c, Layer.BODY, "item.armor.equip_iron", V.ZERO, .7, 1.2); }
            if (age == flight) { burst(c, Layer.IMPACT, ParticleKind.CRIT, end, last ? 18 : 6, .4); if (last) c.point(Layer.IMPACT, Paint.of(ParticleKind.EXPLOSION), end); sound(c, Layer.IMPACT, last ? "item.shield.break" : "item.shield.block", end, 1, last ? .6 : .8 + nth * .08); if (last) sound(c, Layer.IMPACT, "block.anvil.land", end, .8, .7); }
        });
    }
    private static final String[] ARMIES = {"blue_concrete", "purple_concrete", "red_concrete"};
    static final int[] ARMY_COLORS = {0x4C78E0, 0x9A5CE0, 0xE8452E};
    /** Around the place they meet. */
    static Effect threeVolleys(WeaponTheme theme, int first, int apart, double radius) {
        Look shaft = Look.block("stripped_birch_log");
        return Clip.of(first + apart * 2 + 14, (age, c) -> {
            warn(c, 0, 0x44000000 | ARMY_COLORS[Math.clamp((age - first) / apart + (age >= first ? 1 : 0), 0, 2)], radius * out(span(age, 0, 6)) * (1 - span(age, first + apart * 2, first + apart * 2 + 10)), age * .02);
            for (int g = 0; g < 3; g++) {
                int land = first + apart * g, base = 2 + g % 2 * 14; V from = VfxMath.polar(1, g * 2.094 + .6, 0);
                if (age >= land - 8 && age < land + (g == 2 ? 12 : 8)) for (int i = 0; i < 7; i++) {
                    V goal = VfxMath.polar(radius * .8 * Math.sqrt(noise(c.seed(), g * 8 + i)), i * 2.4 + g, .15), way = from.mul(-9).add(up(-8)).unit(); double t = span(age, land - 8 + i * .3, land);
                    V tip = age >= land ? goal : goal.sub(way.mul(12 * (1 - t)));
                    arrow(c, base + i * 2, shaft, Look.block(ARMIES[g]), tip, way, 1.5 * (1 - span(age, land + 5, land + 12)));
                    if (age < land) c.point(Layer.BODY, Paint.dust(ARMY_COLORS[g], 1.2f), tip.sub(way.mul(1.4)));
                }
                if (age <= first + apart * 2 + 2) banner(c, 30 + g * 5, Look.block(ARMIES[g]), from.mul(radius + 1), from.mul(-1), 2.6 * out(span(age, 0, 6)), age + g);
                if (age == land - 8) sound(c, Layer.BODY, "entity.arrow.shoot", from.mul(6).add(up(3)), 1, .6f + g * .15f);
                if (age != land) continue;
                c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, ARMY_COLORS[g]), up(.6)); wave(c, Layer.IMPACT, g == 0 ? ParticleKind.SNOWFLAKE : g == 1 ? ParticleKind.WITCH : ParticleKind.FLAME, up(.3), 16, .18); dust(c, Layer.BODY, ARMY_COLORS[g], up(.7), radius * .6, 16, g);
                c.sound(Layer.IMPACT, "entity.arrow.hit", 1, .6f); c.sound(Layer.IMPACT, g == 0 ? "block.glass.break" : g == 1 ? "entity.illusioner.cast_spell" : "item.firecharge.use", .7f, .9f);
            }
        });
    }
    /** How long each army has its flag up. */
    static final int TURN = 20;
    /** Around the place they all hit: the three flags still stand there, and one after the other is raised. */
    static Effect quarrel(Anchor flags, Anchor holder, int ticks, double radius) {
        return Clip.on(flags, ticks + 8, 8, (age, closing, c) -> {
            int turn = age / TURN % 3, in = age % TURN; V me = c.local(holder.at());
            warn(c, 0, (int) (0x3C * (1 - closing)) << 24 | ARMY_COLORS[turn], radius * (1 - .5 * closing) * (.7 + .3 * out(span(in, 0, 5))), age * .02);
            for (int g = 0; g < 3; g++) {
                double up = g == turn ? age < TURN ? 1 : out(span(in, 0, 5)) : age >= TURN && g == (turn + 2) % 3 ? 1 - out(span(in, 0, 5)) : 0;
                V from = VfxMath.polar(1, g * 2.094 + .6, 0), base = from.mul(radius + 1); double high = (1.7 + 2.6 * up) * (1 - in(closing));
                banner(c, 2 + g * 5, Look.block(ARMIES[g]), base, from.mul(-1), high, age * (g == turn ? 1.6 : .6) + g);
                // A gem on the pole of the one whose turn it is, for those who stand far away.
                if (up > .3 && closing == 0) cube(c, 17 + g, Look.block(ARMY_GEMS[g]), base.add(VfxMath.polar(0, 0, high + .45 + .1 * Math.sin(age * .5))), .5 * up, Quat.axis(V.UP, age * .15).mul(Quat.axis(v(1, 0, 1), .95)));
            }
            // One drum for blue, two for purple, three for red; they are heard where the bow is.
            if (in <= turn * 4 && in % 4 == 0 && closing == 0) { sound(c, Layer.IMPACT, "block.note_block.basedrum", me, 1, .8 + .25 * turn); sound(c, Layer.IMPACT, "block.note_block.pling", me, .7, DRUMS[turn]); }
            if (in == 0 && closing == 0) c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, ARMY_COLORS[turn]), VfxMath.polar(radius + 1, turn * 2.094 + .6, 3.5));
        });
    }
    private static final double[] DRUMS = {.63, .94, 1.41};
    private static final String[] ARMY_GEMS = {"lapis_block", "amethyst_block", "redstone_block"};
    /** Around the place that is hit. Blue sets a fence, purple comes from all sides at once, red has brought one arrow, but a large one. */
    static Effect volley(int army, int land, double radius) {
        Look shaft = Look.block("stripped_birch_log"), cloth = Look.block(ARMIES[army]), gem = Look.block(ARMY_GEMS[army]); int color = ARMY_COLORS[army];
        return Clip.of(land + 28, (age, c) -> {
            double t = span(age, 0, land), since = age - land, gone = 1 - in(span(since, 18, 28)); if (age < land) warn(c, 0, 0x50000000 | color, radius * out(t), 0);
            if (army == 0) {
                for (int i = 0; i < 9; i++) { double late = i % 3; V foot = VfxMath.polar(radius * .86, i * Math.PI * 2 / 9, 0); column(c, 2 + i * 2, shaft, foot.add(up(-.2 + 9 * (1 - in(span(age, late, land))))), V.UP.add(foot.mul(.05)), 2.3 * gone, .16, 0); column(c, 3 + i * 2, cloth, foot.add(up(2.1 * gone - .2 + 9 * (1 - in(span(age, late, land))))), V.UP.add(foot.mul(.05)), .55 * gone, .34, .78); }
                if (since >= 0) for (int k = 0; k < 2; k++) ring(c, 20 + k * 9, k == 0 ? gem : Look.block("light_blue_stained_glass"), up(.55 + k * .75), V.UP, radius * .86 * out(span(since, 0, 4)), 9, .1 * gone + .004, Math.PI / 2);
            } else if (army == 1) {
                double stuck = 1 - in(span(since, 5, 13));
                for (int i = 0; i < 8; i++) { V way = VfxMath.polar(1, i * Math.PI / 4 + .2, i % 2 == 0 ? .35 : .05); arrow(c, 2 + i * 2, shaft, cloth, up(1).add(way.mul(.15 + 9 * (1 - in(t)))), way.mul(-1), 2.1 * stuck); if (age < land) c.point(Layer.BODY, Paint.dust(color, 1.2f), up(1).add(way.mul(2.2 + 9 * (1 - in(t))))); }
                if (since >= 0) for (int k = 0; k < 2; k++) ring(c, 18 + k * 12, k == 0 ? gem : Look.block("purple_stained_glass"), up(.12), V.UP, radius * (k == 0 ? 1 : .55) * out(span(since, 0, 5)), 12, .13 * gone + .004, (k == 0 ? 1 : -1) * age * .04);
            } else {
                V way = v(.25, -1, .3).unit(), tip = way.mul(-15 * (1 - in(t)));
                arrow(c, 2, Look.block("stripped_dark_oak_log"), Look.block("magma_block"), tip.add(up(.1)), way, 5 * gone);
                for (int i = 0; i < 4; i++) { V out = VfxMath.rotate(leftOf(way), way, i * Math.PI / 2); box(c, 4 + i, cloth, tip.sub(way.mul(4.6 * gone)).add(out.mul(.45 * gone)), v(.75, 1.1, .1).mul(gone), orient(way, out.cross(way))); }
                if (age < land) for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.of(ParticleKind.FLAME), tip.sub(way.mul(i * .9)));
                if (since >= 0) { blast(c, 8, 14, up(.6), radius * .75, span(since, 0, 16), WHITE, Look.block("shroomlight"), Look.block("orange_stained_glass"), Look.block("gray_stained_glass")); shock(c, 22, gem, V.ZERO, radius, 12, span(since, 0, 12)); debris(c, 34, Look.block("coarse_dirt"), 8, up(.3), .26, .5, since, .4 * gone); }
            }
            if (age == 0) sound(c, Layer.BODY, "entity.arrow.shoot", up(3), 1, army == 2 ? .5 : .9);
            if (age != land) return;
            wave(c, Layer.IMPACT, army == 0 ? ParticleKind.SNOWFLAKE : army == 1 ? ParticleKind.WITCH : ParticleKind.FLAME, up(.3), 20, .2);
            c.sound(Layer.IMPACT, army == 0 ? "item.trident.hit_ground" : army == 1 ? "entity.illusioner.cast_spell" : "entity.generic.explode", .9f, army == 2 ? .7f : .8f); c.sound(Layer.IMPACT, army == 0 ? "block.chain.place" : army == 1 ? "block.amethyst_block.break" : "item.firecharge.use", 1, .7f);
        });
    }
}
