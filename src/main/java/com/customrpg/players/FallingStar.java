package com.customrpg.players;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import com.customrpg.vfx.VisualStage;
import org.bukkit.Location;
import org.bukkit.entity.Entity;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * A star comes down to somebody, bursts above their head, and its shards stand around their feet as a
 * constellation before they go out. With more than five shards they grow into the points of a crown.
 * It follows until it bursts, then it stays where it fell.
 */
final class FallingStar implements Effect {
    static final int SMALL = 5;
    static final int IMPACT = 12, LANDED = 20, DRAWN = 28;
    private static final int STAR = 0, SHARDS = 12, LINES = 40, WAVE = 56, BAND = 70;
    private static final V APEX = new V(0, 2.9, 0), SKY = new V(4.5, 15, -8);
    private static final Look CORE = Look.block("sea_lantern"), GOLD = Look.block("ochre_froglight"), RAY = Look.block("gold_block"), LINE = Look.block("white_stained_glass");
    private final Entity whose;
    private final V start;
    private final int shards, duration;
    private V offset = V.ZERO;

    FallingStar(Entity whose, Location at, int shards) {
        this.whose = whose; this.shards = shards;
        start = VisualStage.v(at);
        duration = shards > SMALL ? 56 : 40;
    }
    @Override public int duration() { return duration; }
    @Override public int modelBudget() { return 64; }
    @Override public V offset() { return offset; }
    private boolean great() { return shards > SMALL; }

    @Override public void frame(int age, Canvas canvas) {
        if (age <= IMPACT && whose.isValid()) offset = VisualStage.v(whose.getLocation()).sub(start);
        if (age < IMPACT) fall(age, canvas); else { burst(age, canvas); constellation(age, canvas); }
    }
    private void fall(int age, Canvas canvas) {
        if (age == 0) canvas.sound(Layer.BODY, "entity.firework_rocket.launch", .25f, 1.7f);
        double size = great() ? .62 : .46;
        V head = SKY.lerp(APEX, in(span(age, -3, IMPACT)));
        Quat spin = Quat.axis(new V(.3, 1, .2), age * .5);
        canvas.model(STAR, CORE, head, size, spin);
        canvas.model(STAR + 1, GOLD, head, size * .92, spin.mul(Quat.axis(new V(1, 0, 1), Math.PI / 4)));
        // Four long rays make it a star and not a lump.
        for (int i = 0; i < 2; i++) canvas.model(STAR + 2 + i, CORE, head, i == 0 ? new V(size * .22, size * 4, size * .22) : new V(size * 4, size * .22, size * .22), spin);
        V before = head;
        for (int i = 0; i < 6; i++) {
            V behind = SKY.lerp(APEX, in(span(age - (i + 1) * 1.1, -3, IMPACT)));
            if (before.sub(behind).length() > .05) canvas.beam(STAR + 4 + i, i < 2 ? CORE : GOLD, before, behind, size * (.6 - i * .09));
            before = behind;
        }
    }
    private void burst(int age, Canvas canvas) {
        if (age == IMPACT) {
            canvas.sound(Layer.IMPACT, "block.amethyst_block.break", .5f, 1.3f);
            canvas.sound(Layer.IMPACT, "block.amethyst_block.chime", .5f, great() ? .8f : 1.1f);
            com.customrpg.vfx.VfxShapes.burst(canvas, Layer.IMPACT, ParticleKind.END_ROD, APEX, great() ? 16 : 9, .16);
        }
        // The rays shoot out once more and are gone.
        double flash = 1 - span(age, IMPACT, IMPACT + 5);
        if (flash > 0) for (int i = 0; i < 4; i++) {
            double reach = (great() ? 5.6 : 4.2) * (1.15 - flash * .5) * (i % 2 == 0 ? 1 : .6);
            canvas.model(STAR + i, i % 2 == 0 ? CORE : RAY, APEX, new V(.22 * flash, reach, .22 * flash), Quat.axis(V.FORWARD, i * Math.PI / 4 + .2));
        }
        double wave = out(span(age, LANDED - 2, LANDED + 9));
        if (great() && wave > 0 && wave < 1) ring(canvas, WAVE, LINE, new V(0, .06, 0), V.UP, 2 + 2.6 * wave, 12, .32 * (1 - wave) + .01, .2);
    }
    private V foot(int i) { return VfxMath.polar(great() ? 2.3 : 1.9, i * Math.PI * 2 / shards, 0); }

    private void constellation(int age, Canvas canvas) {
        double fade = 1 - in(span(age, duration - 10, duration)), crown = great() ? smooth(span(age, DRAWN - 4, DRAWN + 8)) : 0;
        for (int i = 0; i < shards; i++) {
            double lands = LANDED - 3 + 5.0 * i / shards, fly = span(age, IMPACT, lands);
            V foot = foot(i);
            if (fly < 1) {
                V at = APEX.lerp(foot, fly).add(new V(0, 1.1 * swell(fly) * (1 - fly), 0));
                canvas.model(SHARDS + i * 2, GOLD, at, great() ? .26 : .32, Quat.axis(new V(1, .4, .6), age * .7 + i));
                continue;
            }
            if (age - lands < 1 && i % 2 == 0) canvas.soundAt(Layer.BODY, foot, "block.amethyst_block.hit", .3f, .9f + i * .1f);
            double stand = pop(span(age, lands, lands + 5)), pulse = 1 + .08 * Math.sin(age * .5 + i);
            V lean = foot.unit().mul(.22 + .1 * crown).add(V.UP);
            crystal(canvas, SHARDS + i * 2, i % 2 == 0 ? GOLD : CORE, foot.sub(new V(0, .1 + .5 * (1 - fade), 0)), lean, (great() ? .62 + 1.5 * crown : .9) * stand * pulse * fade, (great() ? .22 : .27) * fade, i);
        }
        // From every shard to one nearly opposite: five shards draw a star, thirteen a wheel of light.
        int skip = (shards - 1) / 2;
        for (int i = 0; i < shards; i++) {
            double drawn = smooth(span(age, LANDED + 4.0 * i / shards, DRAWN + 2.0 * i / shards));
            if (drawn <= .02 || fade <= .02) continue;
            V from = foot(i).add(new V(0, .07, 0)), to = foot((i + skip) % shards).add(new V(0, .07, 0));
            canvas.beam(LINES + i, i % 2 == 0 ? CORE : GOLD, from, from.lerp(to, drawn), .07 * fade);
        }
        // The band that makes a crown of the points.
        double band = smooth(span(age, DRAWN + 2, DRAWN + 10)) * fade;
        if (great() && band > .02) for (int i = 0; i < shards; i++) {
            V lift = new V(0, .62 * fade, 0), from = foot(i).mul(1.05).add(lift), to = foot((i + 1) % shards).mul(1.05).add(lift);
            canvas.beam(BAND + i, RAY, from, from.lerp(to, band), .13 * fade);
        }
        if (age > DRAWN && age < duration - 10 && age % 4 == 0) canvas.point(Layer.DECORATION, Paint.moving(ParticleKind.END_ROD, V.UP, .05), foot(age / 4 % shards).add(new V(0, .8, 0)));
    }
}
