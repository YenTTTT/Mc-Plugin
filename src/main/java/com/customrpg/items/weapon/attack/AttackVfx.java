package com.customrpg.items.weapon.attack;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Ordinary attacks come by the dozen: few parts, short, and in the colours of the weapon. */
final class AttackVfx {
    private AttackVfx() {}

    static Effect bolt(Anchor anchor, WeaponTheme theme) {
        Look look = Look.block(theme.block());
        return Clip.on(anchor, 24, 2, (age, closing, c) -> {
            double size = out(span(age, -1, 3)) * (1 - closing);
            crystal(c, 0, look, new V(0, 0, -.35), V.FORWARD, .75 * size, .22 * size, age * .5);
            for (int i = 0; i < 2; i++) c.model(2 + i, look, VfxMath.rotate(new V(.24, 0, 0), V.FORWARD, age * .7 + i * Math.PI).add(new V(0, 0, -.35)), .1 * size, Quat.axis(new V(1, 1, 0), age * .6));
            c.point(Layer.OUTLINE, Paint.fade(theme.accent(), theme.color(), 1f), new V(0, 0, -.6));
            c.point(Layer.BODY, Paint.dust(theme.color(), .7f), new V(0, 0, -1.3));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.illusioner.cast_spell", .3f, 1.7f); c.sound(Layer.BODY, "block.amethyst_block.hit", .4f, 1.2f); }
        });
    }
    static Effect splash(WeaponTheme theme) {
        Look look = Look.block(theme.block());
        return Clip.of(8, (age, c) -> {
            double left = 1 - age / 8.0;
            debris(c, 0, look, 5, V.ZERO, .14, .12, age, .16 * left);
            ring(c, 6, look, V.ZERO, V.FORWARD, .15 + .5 * out(age / 8.0), 6, .05 * left, 0);
            if (age == 0) { circle(c, Layer.IMPACT, Paint.dust(theme.accent(), 1f), V.ZERO, V.FORWARD, .35, 8, 0); c.sound(Layer.IMPACT, "block.amethyst_cluster.break", .5f, 1.3f); }
        });
    }
    /** Flash, smoke and a streak that races along the line of fire. Local +z is that line, and the origin is the eye. */
    static Effect gunshot(WeaponTheme theme, double length, boolean hit, boolean silent) {
        V muzzle = new V(-.28, -.22, 1), end = new V(0, 0, Math.max(1.2, length));
        Look streak = Look.block(silent ? "white_stained_glass" : "shroomlight");
        return Clip.of(8, (age, c) -> {
            if (age < 5) c.beam(0, streak, muzzle.lerp(end, out(span(age, 0, 5)) * .95), muzzle.lerp(end, out(span(age, -1, 3))), .05 * (1 - age / 6.0));
            if (age < 4 && !silent) for (int i = 0; i < 5; i++)
                column(c, 1 + i, Look.block(i % 2 == 0 ? "shroomlight" : theme.block()), muzzle, VfxMath.rotate(new V(0, 1, .6), V.FORWARD, i * Math.PI * .4 + .3), .34 * (1 - age / 5.0), .08, 0);
            if (age == 1) { burst(c, Layer.IMPACT, hit ? ParticleKind.CRIT : ParticleKind.POOF, end, hit ? 7 : 3, .12); if (hit && !silent) c.soundAt(Layer.BODY, end, "entity.arrow.hit", .5f, .8f); }
            if (age > 0) return;
            for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.SMOKE, new V(jitter(c.seed(), i) * .4, .5, .7), .05), muzzle.add(new V(0, 0, .2)));
            if (silent) c.sound(Layer.IMPACT, "block.wool.hit", .4f, .7f);
            else { c.sound(Layer.IMPACT, "entity.firework_rocket.blast", .55f, 1.5f); c.sound(Layer.BODY, "entity.generic.explode", .18f, 1.9f); }
        });
    }
}
