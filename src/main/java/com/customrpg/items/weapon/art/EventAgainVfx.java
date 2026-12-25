package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the second presses of the weapons from world events look like. */
final class EventAgainVfx {
    private EventAgainVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }

    /** On the ground below a crescent that stands still: how far it cuts. */
    static Effect hover(WeaponTheme theme, double reach) {
        int ticks = EventVfx.HOVER; Look glass = Look.block("red_stained_glass");
        return Clip.of(ticks + 4, (age, c) -> {
            double open = envelope(age, 5, ticks + 4, 6);
            ring(c, 0, block(theme), up(.08), V.UP, reach * open + .01, 16, .1 * open + .005, age * .05);
            for (int i = 0; i < 6; i++) { double t = (age * .055 + i / 6.0) % 1, a = i * 1.047 + age * .28; V at = VfxMath.polar(reach * (1 - .7 * t), a, .1 + 1.1 * t), next = VfxMath.polar(reach * (.92 - .7 * t), a + .35, .2 + 1.1 * t); c.beam(16 + i, glass, at, next, .13 * swell(t) * open + .005); }
            if (age >= 2 && age < ticks && (age - 2) % 4 == 0) { burst(c, Layer.IMPACT, ParticleKind.CRIT, up(1), 5, .3); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .8f, 1.1f + age * .03f); c.sound(Layer.BODY, "block.grindstone.use", .35f, 1.4f + age * .02f); }
            if (age == 0) c.sound(Layer.IMPACT, "block.amethyst_block.resonate", 1, 1.3f);
        });
    }

    static final int HOME = 9;
    /** From where the axe stuck to the hand of the holder, with a rope of light that is pulled tight. Local +z points away from the holder. */
    static Effect axeBack(WeaponTheme theme, Anchor hand) {
        return Clip.of(HOME + 8, (age, c) -> {
            V home = c.local(hand.at()), from = v(0, 1.2, -.6); double t = in(span(age, 0, HOME)), gone = 1 - span(age, HOME, HOME + 8); V at = from.lerp(home, Math.min(.75, t)), way = VfxMath.rotate(V.UP, LEFT, -age * .95);
            if (age < HOME) { axe(c, way, at, theme); thread(c, 4, Look.block("amethyst_block"), home, at, 5, age < 2 ? .5 : 0, .09); for (int i = 0; i < 4; i++) cube(c, 9 + i, Look.block(i % 2 == 0 ? "purple_stained_glass" : "magenta_stained_glass"), at.lerp(from, .12 + i * .13), (.42 - i * .08) * span(age, 1, 3), Quat.axis(V.FORWARD, age + i)); }
            for (int i = 0; i < 3; i++) { double rip = span(age, i, i + 7); if (rip > 0 && rip < 1) ring(c, 13 + i * 8, Look.block("purple_stained_glass"), from.lerp(home, .06 + i * .2), home.sub(from).unit(), .3 + .9 * out(rip), 8, .12 * (1 - rip) + .005, i); }
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.CRIT, from, 12, .35); c.sound(Layer.IMPACT, "item.trident.return", 1, .7f); c.sound(Layer.IMPACT, "entity.fishing_bobber.retrieve", 1, .6f); c.sound(Layer.BODY, "block.amethyst_cluster.break", .7f, 1.3f); }
            if (age == HOME) sound(c, Layer.IMPACT, "item.armor.equip_iron", home, 1, .8);
        });
    }
    private static void axe(Canvas c, V way, V at, WeaponTheme theme) { EventVfx.axe(c, 0, block(theme), at, way, LEFT.cross(way), 1.25); }

    /** How long the wheel stands before the holder until it flies. */
    static final int GATHER = 7;
    /** Moves with all stars at once: a wheel that rolls through the air on its side, and one great star where it arrives. */
    static Effect wheel(WeaponTheme theme, Anchor anchor, int stars, double radius) {
        Look glow = block(theme), glass = Look.block("purple_stained_glass");
        return Clip.on(anchor, 60, 14, (age, closing, c) -> {
            if (closing == 0) {
                double wide = 2 - 1.2 * out(span(age, 0, GATHER)), spin = .05 * age * Math.min(age, 2 * GATHER);
                for (int i = 0; i < stars; i++) { double a = i * 2 * Math.PI / stars + spin; V at = around(V.ZERO, V.FORWARD, stars == 1 ? 0 : wide, a); EventVfx.star(c, i * 4, glow, at, .6, age * .3 + i); c.beam(24 + i, glass, at, around(v(0, 0, -1.5), V.FORWARD, stars == 1 ? .1 : wide * .7, a - .8), .13); }
                cube(c, 30, WHITE, V.ZERO, .15 + .05 * stars, Quat.axis(v(1, 1, 1), age * .6)); c.point(Layer.BODY, Paint.dust(theme.color(), 1.5f), v(0, 0, -1)); c.point(Layer.BODY, Paint.of(ParticleKind.END_ROD), v(0, 0, -.5));
                if (age % 2 == 0) c.sound(Layer.BODY, "block.amethyst_block.chime", .8f, .8f + age * .05f);
            } else {
                double go = out(closing), thin = 1 - in(closing);
                for (int i = 0; i < 10; i++) { V way = around(V.ZERO, v(0, .25, 1).unit(), 1, i * Math.PI / 5); double far = (i % 2 == 0 ? 1 : .55) * radius * (.4 + stars * .1); c.beam(31 + i, i % 2 == 0 ? glow : WHITE, way.mul(far * go * .35), way.mul(far * go + .05), .2 * thin + .01); }
                for (int i = 0; i < 2; i++) cube(c, 41 + i, i == 0 ? WHITE : glass, V.ZERO, (i == 0 ? .8 : 1.2) * thin, Quat.axis(scatter(c.seed(), i), closing * 2)); ring(c, 0, glow, V.ZERO, V.FORWARD, .3 + (radius - .3) * go, 14, .2 * thin + .01, closing);
            }
            if (age == 0) c.sound(Layer.BODY, "entity.illusioner.cast_spell", .8f, 1.3f); if (age == GATHER) c.sound(Layer.IMPACT, "item.trident.riptide_2", .6f, 1.6f);
            if (closing > 0 && closing < .08) { burst(c, Layer.IMPACT, ParticleKind.END_ROD, V.ZERO, 6 + stars * 3, .25); c.sound(Layer.IMPACT, "entity.firework_rocket.large_blast", 1, .9f); c.sound(Layer.IMPACT, "block.amethyst_cluster.break", 1, .7f); }
        });
    }

    static final int SNAP = 8;
    /** Moves and turns with the one who has to wear them. The masks come from where they hung beside the holder. */
    static Effect worn(WeaponTheme theme, Anchor face, List<V> from, double height, double width, int ticks) {
        return Clip.on(face, ticks + 8, 8, (age, closing, c) -> {
            double size = .55 * Math.clamp(width / .6, .9, 2.2), away = width * .5 + .12;
            for (int m = 0; m < 3; m++) {
                int snap = SNAP + m * 3; double t = in(span(age, m * 3, snap)), a = m == 0 ? 0 : m == 1 ? 1.75 : -1.75, bite = age > snap && (age - snap) % 10 < 4 ? .12 * swell((age - snap) % 10 / 4.0) : 0;
                V seat = VfxMath.polar(away + bite, a, height * .9), out = VfxMath.polar(1, a, 0); V at = c.local(from.get(m)).lerp(seat, t).add(up(.6 * swell(t))).sub(up(closing * closing * height * .8));
                Quat turn = Quat.axis(V.UP, a * t).mul(Quat.axis(LEFT, closing * 1.4)); EventVfx.mask(c, m * 10, block(theme), at.add(out.mul(.25 * closing)), turn, (1 - .45 * t) * (size / .55) * (age >= snap ? 1 + .3 * (1 - span(age, snap, snap + 4)) : 1) * (1 - in(closing)), m);
                if (age == snap) { burst(c, Layer.IMPACT, ParticleKind.CRIT, seat, 6, .2); sound(c, Layer.IMPACT, "block.bone_block.place", seat, 1, .7 + m * .15); sound(c, Layer.IMPACT, m == 0 ? "entity.witch.celebrate" : m == 1 ? "entity.ghast.scream" : "entity.villager.ambient", seat, .5, 1.5); }
            }
            if (age > SNAP + 6 && closing == 0) { for (int i = 0; i < 3; i++) { double a = age * .16 + i * 2.094; cube(c, 30 + i, Look.block("red_concrete"), VfxMath.polar(away + .45, a, height + .35 + .06 * Math.sin(age * .3 + i)), .13, Quat.axis(v(1, 1, 0), age * .2)); } if (age % 20 == 0) c.sound(Layer.BODY, "entity.illusioner.ambient", .5f, 1.5f); }
            if (age == 0) c.sound(Layer.IMPACT, "entity.illusioner.mirror_move", .9f, 1.3f);
        });
    }

    /** When the first feathers arrive; the others follow in two more groups. */
    static final int ARRIVE = 10;
    /** From where the wings opened. The feathers leave the ground, turn to one enemy and stay in him for a moment. */
    static Effect volley(WeaponTheme theme, Anchor goal, long seed, double length) {
        return Clip.of(ARRIVE + 30, (age, c) -> {
            V end = c.local(goal.at());
            for (int i = 0; i < EventVfx.FEATHERS; i++) {
                int go = ARRIVE - 4 + i % 3 * 4; double t = span(age, go, go + 4), rise = out(span(age, i % 3, 6)), gone = 1 - in(span(age, ARRIVE + 20, ARRIVE + 30)); V start = EventVfx.feather(seed, i, length), hang = start.add(up(1.5 + .6 * noise(seed, i + 80))), at = start.lerp(hang, rise), to = end.sub(at).unit();
                V stuck = scatter(seed, i).add(v(0, .35, 0)).unit(); if (t >= 1) { EventVfx.feather(c, i * 2, block(theme), end.add(stuck.mul(.12)), stuck, v(0, 0, 1), .75 * gone); continue; }
                V back = EventVfx.quill(seed, i).lerp(to.mul(-1), rise).unit(); EventVfx.feather(c, i * 2, block(theme), at.lerp(end, in(t)), back, v(Math.sin(i), 0, Math.cos(i)), 1);
                if (t > 0) c.beam(24 + i, Look.block("yellow_stained_glass"), at.lerp(end, in(t) * .4), at.lerp(end, in(t) + .01), .1);
            }
            if (age == 0) { c.sound(Layer.BODY, "item.trident.return", .8f, 1.6f); c.sound(Layer.BODY, "entity.chicken.ambient", .7f, .7f); }
            for (int g = 0; g < 3; g++) { if (age == ARRIVE - 4 + g * 4) sound(c, Layer.IMPACT, "entity.arrow.shoot", end, .7, 1.4 + g * .15); if (age == ARRIVE + g * 4) { burst(c, Layer.IMPACT, ParticleKind.CRIT, end, 8, .3); c.point(Layer.IMPACT, Paint.of(ParticleKind.WAX_ON), end); sound(c, Layer.IMPACT, "item.trident.hit", end, .8, 1.2 + g * .2); } }
        });
    }
    /** Behind the holder a fan of feathers opens, and shuts again. */
    static Effect pose(WeaponTheme theme) {
        return Clip.of(20, (age, c) -> {
            double open = envelope(age, 6, 20, 5);
            for (int i = 0; i < 9; i++) { double a = (i - 4) * .33 * open; V way = v(Math.sin(a), Math.cos(a), -.25).unit(); EventVfx.feather(c, i * 2, block(theme), v(0, .9, -.45).add(way.mul(.35)), way, V.FORWARD, 1.05 * open); }
            if (age == 0) c.sound(Layer.BODY, "entity.chicken.ambient", .6f, .5f); if (age == 5) c.sound(Layer.IMPACT, "block.note_block.chime", .8f, 1.6f);
        });
    }
}
