package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the skills of the weapons from world events look like. A goal is a way in the world from where the effect starts. */
final class EventVfx {
    private EventVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }

    /** Where the crescent is: out on one side, home on the other. */
    static V orbit(double t, double length) { double far = t < .5 ? out(t * 2) : 1 - in(t * 2 - 1); return v(1.3 * Math.sin(2 * Math.PI * t), 1.1, .8 + (length - .8) * far); }
    /** How long it stands still when it is told to. */
    static final int HOVER = 26;
    /** The anchor stays where it was thrown from. Its value is how much of the way is done; while its phase counts down the crescent stands and grows two more blades. */
    static Effect redCrescent(WeaponTheme theme, Anchor moon, int ticks, double length) {
        Look red = block(theme), glass = Look.block("red_stained_glass"), bright = Look.block("pink_concrete");
        return Clip.on(moon, ticks + HOVER + 12, 10, (age, closing, c) -> {
            boolean stands = moon.phase > 0 && closing == 0; double saw = stands ? envelope(HOVER - moon.phase, 5, HOVER, 4) : 0;
            double size = pop(span(age, 0, 5)) * (1 - in(closing)), spin = age * .75; V at = orbit(moon.value, length), tilt = v(.18 * (1 - saw), 1, 0);
            crescent(c, 0, red, at, tilt, VfxMath.polar(1, spin, 0), (1.7 + .6 * saw) * size + .01, 200 - 90 * saw, 10, 1.05 * size); crescent(c, 10, bright, at.add(up(.03)), tilt, VfxMath.polar(1, spin, 0), (2.05 + .6 * saw) * size + .01, 170 - 80 * saw, 10, .2 * size);
            if (saw > .05) for (int i = 1; i <= 2; i++) crescent(c, 10 + i * 10, i == 1 ? bright : red, at, tilt, VfxMath.polar(1, spin + i * 2.094, 0), 2.3 * saw + .01, 110, 10, .9 * saw);
            else for (int i = 1; i <= 3; i++) { double back = moon.value - i * 1.6 / ticks; if (back > 0 && closing == 0) crescent(c, 20 + (i - 1) * 7, glass, orbit(back, length), tilt, VfxMath.polar(1, spin - i * 1.2, 0), 1.6, 170, 7, .7 - i * .16); }
            if (closing == 0) { for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.dust(i % 2 == 0 ? theme.color() : theme.accent(), 1.3f), at.add(VfxMath.polar(1.8, spin + i * .8, 0))); if (age % 5 == 0) sound(c, Layer.BODY, "entity.player.attack.sweep", at, .8, .6 + .5 * moon.value + .5 * saw); }
            if (age == 0) { c.sound(Layer.IMPACT, "item.trident.throw", 1, .6f); c.sound(Layer.BODY, "block.amethyst_block.resonate", .8f, .6f); } if (moon.phase == 1) sound(c, Layer.IMPACT, "item.trident.riptide_1", at, .7, 1.3); if (closing == .1) c.sound(Layer.BODY, "item.trident.return", 1, .8f);
        });
    }

    /** The moon grows until it is full, stays so for a moment, and falls by itself in the end. */
    static final int FULL = 30, WINDOW = 6, FALLS = 42, DROP = 5;
    /** Where it hangs, seen from the holder. */
    static final V SKY = v(0, 3.9, 7.2);
    /** Moves and turns with the holder. A shadow slides off the moon; a ring closes in on it and touches it when it is full. */
    static Effect growingMoon(WeaponTheme theme, Anchor anchor) {
        Look red = Look.block("redstone_block"), pale = Look.block("pearlescent_froglight"), flesh = block(theme);
        return Clip.on(anchor, FALLS + 5, 3, (age, closing, c) -> {
            double grown = span(age, 0, FULL), waning = span(age, FULL + WINDOW, FALLS); boolean full = age >= FULL && age <= FULL + WINDOW;
            double size = 1.5 * (.3 + .7 * grown) * pop(span(age, 0, 6)) * (1 - closing) * (full ? 1 + .14 * swell(span(age, FULL, FULL + WINDOW)) : 1); V face = v(0, 1.6, 0).sub(SKY).unit(), side = leftOf(face), top = face.cross(side); if (size < .05) return;
            disc(c, 0, full ? pale : red, SKY, face, size, .2, 0);
            for (int i = 0; i < 3; i++) { V at = SKY.add(side.mul(size * (i == 0 ? .35 : i == 1 ? -.4 : .05))).add(top.mul(size * (i == 0 ? .3 : i == 1 ? .1 : -.45))).add(face.mul(.1)); disc3(c, 4 + i, flesh, at, face, size * (.24 - i * .04)); }
            double off = age <= FULL ? grown : 1 - .55 * waning, dark = full ? 0 : size * (1.03 - .1 * off);
            disc(c, 8, BLACK, SKY.add(face.mul(.22)).add(side.mul((age <= FULL ? 1 : -1) * 2.05 * off * size)), face, dark, .12, 0);
            if (age < FULL) ring(c, 12, pale, SKY, face, size * 1.1 + 3.1 * (1 - grown), 12, .05 + .07 * grown, .26);
            else if (full) { double open = out(span(age, FULL, FULL + 3)); ring(c, 24, WHITE, SKY, face, size * (1.05 + .25 * open), 12, .12, .26); for (int i = 0; i < 8; i++) { V base = around(SKY, face, size * 1.45, i * Math.PI / 4 + age * .03); column(c, 36 + i, i % 2 == 0 ? pale : red, base, base.sub(SKY), (i % 2 == 0 ? 1.1 : .6) * open, .13, 0); } }
            if (age < FULL && age % 2 == 0) gather(c, Layer.BODY, theme.accent(), SKY, 3, 2, age, 10);
            if (age == 0) { c.sound(Layer.BODY, "entity.warden.sonic_charge", .5f, .6f); c.sound(Layer.BODY, "block.beacon.deactivate", .7f, .6f); }
            for (int beat = 1; beat <= 3; beat++) if (age == FULL - 28 + beat * 7) c.sound(Layer.BODY, "block.note_block.bell", .8f, .5f + .13f * beat);
            if (age == FULL) { c.sound(Layer.IMPACT, "block.note_block.bell", 1, 1.8f); c.sound(Layer.IMPACT, "block.beacon.activate", .8f, 1.6f); burst(c, Layer.IMPACT, ParticleKind.END_ROD, SKY, 14, .16); }
            if (age == FULL + WINDOW + 1) c.sound(Layer.BODY, "block.beacon.deactivate", .5f, 1.2f);
        });
    }
    /** One slot. A small flat patch on something round. */
    private static void disc3(Canvas c, int slot, Look look, V at, V axis, double radius) { box(c, slot, look, at, v(radius * 2, .1, radius * 2), Quat.stand(axis).mul(Quat.axis(V.UP, .5))); }
    /** Around the place it falls on; the goal says where it hung. */
    static Effect moonFall(WeaponTheme theme, V sky, double radius, boolean full) {
        Look red = Look.block("redstone_block"), pale = Look.block("pearlescent_froglight"), flesh = block(theme);
        return Clip.large(DROP + 24, (age, c) -> {
            V from = c.local(c.origin().add(sky)), face = v(0, 1.6, 0).sub(SKY).unit(); double down = in(span(age, 0, DROP)), gone = 1 - in(span(age, DROP + 4, DROP + 15)), size = (1.5 + (radius * .62 - 1.5) * down) * gone;
            V at = from.lerp(up(.3), down), way = face.lerp(V.UP, down).unit();
            disc(c, 0, full ? pale : red, at, way, size, .24, 0); ring(c, 4, full ? red : BLACK, at, way, size * 1.06 + .01, 12, .22 * gone + .005, age * .04);
            if (age < DROP) { warn(c, 16, 0x70500008, radius, 0); return; }
            shock(c, 18, red, V.ZERO, radius + .3, 14, span(age, DROP, DROP + 11)); double rise = pop(span(age, DROP, DROP + 5)) * gone;
            for (int i = 0; i < 6; i++) { V base = VfxMath.polar(radius * .72, i * 1.047, 0); spike(c, 32 + i * 3, i % 2 == 0 ? flesh : red, base, VfxMath.polar(.5, i * 1.047, 1), (1.1 + .5 * noise(c.seed(), i)) * rise, .3); }
            if (full) for (int i = 0; i < 9; i++) { double a = i * .698 + .3, t = span(age, DROP + 1, DROP + 16); column(c, 50 + i, pale, VfxMath.polar(radius * (.3 + .6 * out(t)), a, 0), V.UP, 3.4 * swell(t), .16 * (1 - t) + .02, a); }
            if (age == DROP) {
                burst(c, Layer.IMPACT, ParticleKind.CRIMSON_SPORE, up(.6), 20, .2); crumbs(c, "crimson_hyphae", V.ZERO, radius * .7, 18); c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, full ? theme.accent() : 0x80101A), up(1));
                c.sound(Layer.IMPACT, "item.mace.smash_ground_heavy", 1, full ? .7f : .5f); c.sound(Layer.IMPACT, "entity.wither.break_block", .4f, .6f); if (full) { c.sound(Layer.IMPACT, "block.bell.use", 1, .6f); c.sound(Layer.BODY, "block.bell.resonate", .7f, .9f); }
            }
        });
    }

    /** 4 slots. An axe about a point in the middle of its handle: the head sits where the handle points, the edge to one side. */
    static void axe(Canvas c, int slot, Look metal, V center, V handle, V edge, double size) {
        if (size < .05) return;
        V way = handle.unit(), side = edge.sub(way.mul(edge.dot(way))).unit(), head = center.add(way.mul(.36 * size)); Quat turn = orient(way, side);
        column(c, slot, Look.block("stripped_dark_oak_log"), center.sub(way.mul(.5 * size)), way, size, .09 * size, 0);
        box(c, slot + 1, metal, head.add(side.mul(.14 * size)), v(.13, .3, .34).mul(size), turn); box(c, slot + 2, metal, head.add(side.mul(.3 * size)), v(.1, .5, .16).mul(size), turn); box(c, slot + 3, Look.block("amethyst_block"), head.add(side.mul(.4 * size)), v(.06, .56, .07).mul(size), turn);
    }
    /** Moves with the thrown axe, which turns over and over. */
    static Effect thrownAxe(WeaponTheme theme, Anchor anchor) {
        return Clip.on(anchor, 40, 2, (age, closing, c) -> {
            if (closing > 0) return;
            V way = VfxMath.rotate(V.UP, LEFT, age * .85); axe(c, 0, block(theme), V.ZERO, way, LEFT.cross(way), 1.25);
            for (int i = 0; i < 3; i++) cube(c, 4 + i, Look.block(i % 2 == 0 ? "purple_stained_glass" : "magenta_stained_glass"), v(0, 0, -.6 - i * .45), .36 - i * .09, Quat.axis(V.FORWARD, age + i));
            c.point(Layer.BODY, Paint.dust(theme.accent(), 1.2f), v(0, 0, -.8)); if (age == 0) { c.sound(Layer.IMPACT, "item.trident.throw", 1, .8f); c.sound(Layer.BODY, "block.amethyst_block.chime", .8f, 1.4f); } if (age % 3 == 0) c.sound(Layer.BODY, "entity.player.attack.sweep", .4f, 1.4f);
        });
    }
    /** How long the star needs once the axe sticks, and how long the axe sticks after that. */
    static final int LAND = 26, STUCK = 40;
    /** Moves with whoever wears the axe until the star has fallen. Phase 1: the axe is gone. */
    static Effect marked(WeaponTheme theme, Anchor anchor, boolean worn, double radius) {
        Look rock = block(theme), glow = Look.block("amethyst_block"), glass = Look.block("magenta_stained_glass"), hot = Look.block("shroomlight");
        return Clip.on(anchor, LAND + STUCK + 4, 4, (age, closing, c) -> {
            V way = v(-.6, 1, .4).unit(); double gone = 1 - in(span(age, LAND + 8, LAND + 18)), t = span(age, LAND - 18, LAND), down = worn ? span(age, LAND, LAND + 4) : 1;
            if (anchor.phase == 0) axe(c, 44, rock, v(.3, 1.45 - .8 * down, -.45 + .35 * down), v(-.75, -.45, .5), v(-.2, -.9, .5), 1.45 * (1 - closing) + (age < 4 ? .12 * Math.sin(age * 2) : 0));
            if (age < LAND) {
                warn(c, 0, theme.accent(0x50), radius * out(span(age, 0, LAND)), age * .05); star(c, 14, glow, up(2.75 + .1 * Math.sin(age * .4)), .5 * pop(span(age, 2, 8)) * (1 - span(age, LAND - 4, LAND)), age * .15);
                if (t > 0) {
                    V at = way.mul(21 * (1 - t * t)).add(up(.5));
                    for (int i = 0; i < 3; i++) cube(c, 2 + i, i == 1 ? glow : rock, at, 1.35 - i * .12, Quat.axis(scatter(c.seed(), i), age * .3 + i)); for (int i = 0; i < 9; i++) cube(c, 5 + i, i < 2 ? hot : i % 2 == 0 ? glass : Look.block("purple_stained_glass"), at.add(way.mul(.8 + i * .55)).add(scatter(c.seed() + age / 2, i).mul(.05 * i)), 1.15 * (1 - i / 10.0), Quat.axis(way, age * .4 + i));
                    c.point(Layer.BODY, Paint.moving(ParticleKind.FIREWORK, way, .1), at.add(way)); c.point(Layer.BODY, Paint.dust(theme.accent(), 1.6f), at.add(way.mul(2)));
                }
            } else if (gone > 0) {
                for (int i = 0; i < 2; i++) cube(c, 2 + i, i == 1 ? glow : rock, up(.25), (1.3 - i * .1) * gone, Quat.axis(v(1, .5, .3), 1 + i)); for (int i = 0; i < 7; i++) crystal(c, 5 + i * 2, i % 2 == 0 ? glow : Look.block("purple_stained_glass"), VfxMath.polar(radius * .45, i * .9, 0), VfxMath.polar(.8, i * .9, 1), (.7 + .6 * noise(c.seed(), i)) * pop(span(age, LAND, LAND + 5)) * gone, .36, i);
                shock(c, 20, glow, V.ZERO, radius + .3, 12, span(age, LAND, LAND + 10)); cracks(c, 32, hot, V.ZERO, 4, radius * out(span(age, LAND, LAND + 4)), .13 * gone);
            }
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.CRIT, up(1.2), 8, .25); c.sound(Layer.IMPACT, worn ? "item.axe.strip" : "item.trident.hit_ground", 1, .7f); c.sound(Layer.IMPACT, "entity.arrow.hit", .8f, .6f); c.sound(Layer.BODY, "block.amethyst_block.resonate", 1, .7f); }
            if (age == LAND - 18) c.soundAt(Layer.BODY, up(8), "entity.firework_rocket.launch", 1, .5f);
            if (age == LAND) { burst(c, Layer.IMPACT, ParticleKind.END_ROD, up(.5), 18, .25); c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, theme.accent()), up(.8)); wave(c, Layer.IMPACT, ParticleKind.POOF, up(.2), 18, .25); c.sound(Layer.IMPACT, "entity.generic.explode", .9f, .8f); c.sound(Layer.IMPACT, "block.amethyst_cluster.break", 1, .6f); }
        });
    }

    /** Moves with the holder. The array says how many stars are still there. */
    static Effect sixStars(WeaponTheme theme, Anchor anchor, int ticks, int[] left) {
        Look glow = block(theme);
        return Clip.on(anchor, ticks, 8, (age, closing, c) -> {
            for (int i = 0; i < left[0]; i++) { V at = starAt(i, age); star(c, i * 4, glow, at, .62 * pop(span(age, i * 2, i * 2 + 6)) * (1 - closing), age * .12 + i); if (age % 2 == 0) c.point(Layer.BODY, Paint.dust(theme.color(), 1), at); }
            if (left[0] > 0) ring(c, 24, Look.block("purple_stained_glass"), up(1.25), v(.15, 1, .1), 1.75, 14, .04 * (1 - closing) + .005, age * .02);
            if (age < 12 && age % 2 == 0) c.sound(Layer.BODY, "block.amethyst_block.chime", .9f, .7f + age * .08f);
        });
    }
    static V starAt(int i, double age) { double a = i * Math.PI / 3 + age * .09; return VfxMath.polar(1.75, a, 1.35 + .25 * Math.sin(a * 2 + age * .03)); }
    /** 4 slots. */
    static void star(Canvas c, int slot, Look look, V at, double size, double spin) {
        Quat turn = Quat.axis(V.UP, spin); cube(c, slot, WHITE, at, size * .42, turn.mul(Quat.axis(v(1, 1, 0), .9)));
        box(c, slot + 1, look, at, v(.2, 1.15, .2).mul(size), turn); box(c, slot + 2, look, at, v(1.15, .2, .2).mul(size), turn); box(c, slot + 3, look, at, v(.2, .2, 1.15).mul(size), turn);
    }
    /** Moves with one star. */
    static Effect starShot(WeaponTheme theme, Anchor anchor) {
        return Clip.on(anchor, 60, 7, (age, closing, c) -> {
            if (closing == 0) { star(c, 0, block(theme), V.ZERO, .75, age * .5); for (int i = 0; i < 4; i++) cube(c, 4 + i, Look.block("purple_stained_glass"), v(0, 0, -.35 - i * .35), .34 - i * .07, Quat.axis(V.FORWARD, age + i)); c.point(Layer.BODY, Paint.dust(theme.color(), 1.2f), v(0, 0, -1)); }
            else ring(c, 0, block(theme), V.ZERO, V.UP, .3 + 1.2 * closing, 8, .12 * (1 - closing) + .005, age);
            if (age == 0) { c.sound(Layer.IMPACT, "entity.illusioner.cast_spell", .5f, 1.6f); c.sound(Layer.BODY, "entity.arrow.shoot", .5f, 1.5f); } if (closing > 0 && closing < .2) { burst(c, Layer.IMPACT, ParticleKind.END_ROD, V.ZERO, 8, .15); c.sound(Layer.IMPACT, "block.amethyst_block.break", .9f, 1.2f); }
        });
    }

    /** The empty armour that stands there for the holder. Phase 1: it runs. It is gone the moment the anchor ends. */
    static Effect falseFlag(WeaponTheme theme, Anchor anchor, int ticks, double radius) {
        Look iron = Look.block("iron_block"), dark = Look.block("polished_deepslate");
        return Clip.on(anchor, ticks + 24, 1, (age, closing, c) -> {
            if (closing > 0) return;
            boolean runs = anchor.phase > 0; double up = pop(span(age, 0, 5)), hurt = !runs && age % 9 < 2 ? .08 : 0, step = runs ? Math.sin(age * 1.1) : 0; V lean = runs ? v(0, .1 * Math.abs(step), 0) : v(hurt, 0, -hurt);
            V hand = armour(c, 0, iron, dark, lean, V.FORWARD, 1.2 * up, runs ? v(-.15, .5, 1) : v(-.4, -.4, .8), step); banner(c, 10, block(theme), runs ? hand.sub(up(1.3)) : hand.sub(up(1.1)), V.FORWARD, 3.5 * up, age * (runs ? 2 : 1)); warn(c, 15, runs ? 0x60902020 : 0x30551515, radius * (runs ? 1 : .8 * up), age * .02);
            if (!runs) for (int i = 0; i < 2; i++) ring(c, 17 + i * 8, Look.block("red_stained_glass"), up(.07), V.UP, 5 * (1 - (age * .03 + i * .5) % 1) + .05, 8, .07, i);
            else { for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.CLOUD, v(jitter(c.seed() + age, i) * .3, .3, -1), .1), v(0, .1, -.3)); if (age % 3 == 0) c.sound(Layer.BODY, "entity.iron_golem.step", .9f, 1.5f); if (age % 6 == 0) c.sound(Layer.BODY, "item.armor.equip_iron", .8f, 1.3f); }
            if (!runs && age % 9 == 0 && age > 3) { burst(c, Layer.BODY, ParticleKind.CRIT, up(1.2), 6, .2); c.sound(Layer.BODY, "item.shield.block", .6f, 1.2f); }
            if (age == 0) { c.sound(Layer.IMPACT, "item.armor.equip_iron", 1, .7f); c.sound(Layer.BODY, "entity.illusioner.mirror_move", .8f, 1); c.sound(Layer.BODY, "item.goat_horn.sound.3", .4f, 1); }
        });
    }
    /** What becomes of it. */
    static Effect blades(WeaponTheme theme, double radius) {
        Look iron = Look.block("iron_block"), dark = Look.block("polished_deepslate");
        return Clip.of(20, (age, c) -> {
            for (int i = 0; i < 12; i++) {
                double go = out(span(age, 0, 8)), gone = 1 - in(span(age, 8, 20)), a = i * Math.PI / 6 + .1; V way = VfxMath.polar(1, a, i % 3 * .18).unit(), at = way.mul(.4 + (radius - .4) * go).add(up(1.1 - .5 * go));
                box(c, i * 3, i % 4 == 0 ? dark : iron, at, v(.3, .06, 1.15).mul(gone), Quat.look(way, V.UP)); if (i < 4) spike(c, 36 + i * 3, iron, at, way, 1.1 * gone, .25); box(c, i * 3 + 1, WHITE, at.add(way.mul(.75 * gone)), v(.14, .05, .5).mul(gone), Quat.look(way, V.UP));
            }
            if (age == 0) { burst(c, Layer.IMPACT, ParticleKind.CRIT, up(1), 24, .5); burst(c, Layer.IMPACT, ParticleKind.WHITE_SMOKE, up(1), 12, .12); c.sound(Layer.IMPACT, "item.shield.break", 1, .7f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .5f); c.sound(Layer.BODY, "block.chain.break", 1, .6f); }
        });
    }

    static final V[] MASKS = {v(1.9, 1.9, -.1), v(-1.9, 1.9, -.1), v(0, 3.5, -.5)};
    /** Moves with the holder. */
    static Effect threeMasks(WeaponTheme theme, Anchor anchor, int ticks) {
        return Clip.on(anchor, ticks + 10, 10, (age, closing, c) -> {
            if (closing > 0 && anchor.ended()) return;
            for (int m = 0; m < 3; m++) {
                double size = pop(span(age, m * 3, m * 3 + 7)) * (1 - closing), kick = age > 8 && (age - 10) / 10 % 3 == m ? .3 * (1 - span((age - 10) % 10, 0, 6)) : 0; V at = MASKS[m].add(v(0, .08 * Math.sin(age * .12 + m * 2), -kick));
                mask(c, m * 10, block(theme), at, Quat.IDENTITY, size, m); if (age % 5 == m) c.point(Layer.DECORATION, Paint.dust(theme.color(), 1), at.sub(v(0, .5, .2)));
            }
            if (age == 0 || age == 3 || age == 6) { c.sound(Layer.BODY, "block.bone_block.place", 1, .8f + age * .06f); c.sound(Layer.BODY, "entity.illusioner.prepare_mirror", .4f, 1.4f); }
        });
    }
    /** 10 slots. One of three faces: it laughs, it weeps, it wonders. Looks along local +z; what is painted on it goes through, so it reads from behind too. */
    static void mask(Canvas c, int slot, Look white, V at, Quat turn, double size, int m) {
        if (size < .05) return;
        Look red = Look.block("red_concrete"); double lean = m == 0 ? .35 : m == 1 ? -.35 : 0;
        part(c, slot, white, at, turn, v(0, 0, 0), v(.85, .75, .14), size, 0); part(c, slot + 1, white, at, turn, v(0, -.5, 0), v(.6, .4, .13), size, 0); part(c, slot + 2, white, at, turn, v(0, -.1, .12), v(.12, .34, .14), size, 0);
        for (int s = -1; s <= 1; s += 2) {
            int k = (s + 1) / 2; part(c, slot + 3 + k, BLACK, at, turn, v(s * .21, .1, 0), v(.24, m == 2 ? .22 : .11, .18), size, s * lean); part(c, slot + 5 + k, red, at, turn, v(s * .28, -.18, 0), v(.07, .34, .18), size, 0);
            part(c, slot + 7 + k, BLACK, at, turn, v(s * .12, -.46 + (m == 1 ? -.03 : .03), 0), v(.24, .07, .18), size, s * (m == 0 ? .45 : m == 1 ? -.45 : 0));
        }
        part(c, slot + 9, red, at, turn, v(0, .49, 0), v(.1, .28, .1), size, 0);
    }
    private static void part(Canvas c, int slot, Look look, V at, Quat turn, V place, V box, double size, double lean) { box(c, slot, look, at.add(turn.rotate(place.mul(size))), box.mul(size), turn.mul(Quat.axis(V.FORWARD, lean))); }
    /** From a mask to whoever it looked at. */
    static Effect maskArrow(WeaponTheme theme, V goal, int ticks) {
        return Clip.of(ticks + 8, (age, c) -> {
            V end = c.local(c.origin().add(goal)), tip = end.mul(Math.min(1, (age + 1.0) / ticks)), way = end.unit(); double thin = 1 - span(age, ticks, ticks + 8);
            arrow(c, 0, Look.block("bone_block"), Look.block("red_concrete"), tip, way, 1.4 * thin); if (age < ticks) c.beam(2, Look.block("white_stained_glass"), tip.sub(way.mul(Math.min(tip.length() - .02, 2.6))), tip, .09);
            if (age == 0) c.sound(Layer.IMPACT, "entity.arrow.shoot", .6f, 1.5f); if (age == ticks) { burst(c, Layer.IMPACT, ParticleKind.CRIT, end, 6, .25); sound(c, Layer.IMPACT, "entity.arrow.hit", end, .7, 1.3); }
        });
    }

    /** Wings that move with the holder. */
    static Effect goldWings(WeaponTheme theme, Anchor anchor, int ticks) {
        Look gold = block(theme), light = Look.block("yellow_stained_glass"), pale = Look.block("ochre_froglight");
        return Clip.on(anchor, ticks + 12, 12, (age, closing, c) -> {
            double open = pop(span(age, 0, 5)) * (1 - closing), beat = .5 * Math.sin(age * .55); if (open < .05) return;
            for (int s = -1; s <= 1; s += 2) {
                int b = (s + 1) / 2 * 18; V root = v(s * .25, 1.35, -.25), joint = root.add(v(s * 1.15, .55 + beat * .5, -.15).mul(open)), end = joint.add(v(s * 1.35, .1 + beat, -.45).mul(open)); c.beam(b, gold, root, joint, .2); c.beam(b + 1, gold, joint, end, .16);
                for (int i = 0; i < 8; i++) { double t = i / 7.0; V from = t < .5 ? root.lerp(joint, t * 2) : joint.lerp(end, t * 2 - 1), way = v(s * (.15 + t * .75), -.9 + t * .6 + beat * .3 * t, -.45 - .25 * t).unit(); box(c, b + 2 + i, i % 2 == 0 ? gold : pale, from.add(way.mul(.55 * open)), v(.3, (1.05 + .55 * t) * open, .05), orient(way, v(0, .3, 1))); if (i > 0 && i < 8) box(c, b + 10 + i % 8, light, from.add(way.mul(.3 * open)).add(v(0, .03, .07)), v(.34, .6 * open, .05), orient(way, v(0, .3, 1))); }
            }
            for (int i = 0; i < 2; i++) c.point(Layer.BODY, Paint.dust(theme.color(), 1.2f), v(jitter(c.seed() + age, i) * 2, 1.2, -.6));
            if (age == 0) { c.sound(Layer.IMPACT, "item.elytra.flying", .3f, 1.5f); c.sound(Layer.IMPACT, "entity.ender_dragon.flap", .5f, 1.5f); c.sound(Layer.BODY, "entity.chicken.ambient", .5f, .6f); }
        });
    }
    /** How long the feathers wait in the ground, how many they are, and where each of them stands. */
    static final int WAIT = 64, FEATHERS = 12;
    static V feather(long seed, int i, double length) { return v(jitter(seed, i) * 1.7, 0, length * (i + .5) / FEATHERS); }
    static V quill(long seed, int i) { return v(jitter(seed, i + 20) * .35, 1, -.25 + jitter(seed, i + 40) * .2).unit(); }
    /** 2 slots. A feather by its tip. */
    static void feather(Canvas c, int slot, Look gold, V tip, V way, V face, double size) { box(c, slot, gold, tip.add(way.mul(.85 * size)), v(.36, 1.15, .05).mul(size), orient(way, face)); box(c, slot + 1, Look.block("ochre_froglight"), tip.add(way.mul(.9 * size)), v(.12, 1.75, .07).mul(size), orient(way, face)); }
    /** They come down along the way that was flown and stay until the anchor, which does not move, ends. */
    static Effect featherRain(WeaponTheme theme, Anchor anchor, long seed, int first, int apart, int wait, double length) {
        return Clip.on(anchor, first + apart + wait + 8, 8, (age, closing, c) -> {
            if (closing > 0 && anchor.ended()) return;
            for (int i = 0; i < FEATHERS; i++) {
                double land = first + apart * i / (double) FEATHERS; if (age < land - 8) continue;
                V at = feather(seed, i, length).add(up(fall(age, land - 8, land, 6))); double spin = age < land ? (land - age) * .5 : .08 * Math.sin(age * .15 + i) * span(age, land, land + 10);
                feather(c, i * 2, block(theme), at, quill(seed, i), v(Math.sin(spin + i), 0, Math.cos(spin + i)), 1 - in(closing));
                if (age == (int) Math.ceil(land)) { c.point(Layer.IMPACT, Paint.of(ParticleKind.WAX_ON), at.add(up(.3))); c.point(Layer.IMPACT, Paint.of(ParticleKind.CRIT), at.add(up(.5))); if (i % 2 == 0) sound(c, Layer.IMPACT, "item.trident.hit_ground", at, .6, 1.5 + i * .03); }
            }
        });
    }

    /** The anchor stands still. Value 1: the small eggs shall hatch and do not go off; phase 1: now they do. */
    static Effect bigEgg(WeaponTheme theme, Anchor anchor, V goal, int land, int pop, double radius) {
        Look shell = Look.block("bone_block"), pale = block(theme), yolk = Look.block("yellow_concrete"), clear = Look.block("white_stained_glass");
        int[] open = {-1};
        return Clip.on(anchor, pop + 22, 1, (age, closing, c) -> {
            boolean kept = anchor.value > 0; if (anchor.phase > 0 && open[0] < 0) open[0] = age; double hatched = open[0] < 0 ? 0 : span(age, open[0], open[0] + 12);
            V end = c.local(c.origin().add(goal)), from = v(0, 1.1, 1.5); double t = span(age, 0, land), gone = 1 - in(span(age, pop + 10, pop + 22));
            if (age < land) { V at = from.lerp(end.add(up(.6)), t).add(up(3.2 * swell(t))); double size = .3 + .7 * out(span(age, 0, 7)); Quat turn = Quat.axis(LEFT, age * .35); box(c, 0, shell, at, v(1.15, 1.5, 1.15).mul(size), turn); box(c, 1, pale, at, v(.9, 1.8, .9).mul(size), turn); box(c, 2, shell, at, v(1.3, 1.05, 1.3).mul(size), turn.mul(Quat.axis(V.UP, .78))); c.point(Layer.BODY, Paint.of(ParticleKind.POOF), at); warnAt(c, 3, 0x48FFB84A, end, radius * t); }
            else {
                disc(c, 0, yolk, end.add(up(.05)), V.UP, radius * .5 * out(span(age, land, land + 5)) * gone, .08, .1); disc(c, 4, clear, end.add(up(.03)), V.UP, radius * .72 * out(span(age, land, land + 6)) * gone, .05, .4);
                for (int i = 0; i < 6; i++) { double a = i * 1.047 + .52, fly = span(age, land, land + 8); V at = end.add(VfxMath.polar(radius * .6 * out(fly), a, .3 + .8 * swell(fly))); double shake = age > land + 8 ? (kept ? .3 : .12) * Math.sin(age * 2.4 + i) : 0;
                    if (open[0] >= 0) shells(c, 8 + i * 2, 28 + i, shell, pale, at, a, hatched); else if (age < pop) { box(c, 8 + i * 2, shell, at, v(.46, .62, .46), Quat.axis(V.FORWARD, shake + fly * 6)); box(c, 9 + i * 2, pale, at, v(.36, .74, .36), Quat.axis(V.FORWARD, shake + fly * 6)); } }
                if (age < land + 14) debris(c, 20, shell, 8, end.add(up(.6)), .16, .34, age - land, .4); if (!kept) for (int i = 0; i < 6; i++) if (age >= pop) { V at = end.add(VfxMath.polar(radius * .6, i * 1.047 + .52, .5)); for (int k = 0; k < 3; k++) { V way = scatter(c.seed() + i, k); double p = span(age, pop, pop + 12); cube(c, 28 + i * 3 + k, k == 0 ? yolk : k == 1 ? pale : shell, at.add(way.mul(1 * out(p))), (k == 0 ? .8 : .42) * (1 - in(p)), Quat.axis(way, p * 4)); } }
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.chicken.egg", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .4f, 1.6f); c.sound(Layer.BODY, "entity.chicken.hurt", .7f, .7f); }
            if (age == land) { burst(c, Layer.IMPACT, ParticleKind.POOF, end.add(up(.6)), 14, .2); sound(c, Layer.IMPACT, "entity.turtle.egg_break", end, 1, .6); sound(c, Layer.IMPACT, "entity.slime.squish", end, .8, .9); }
            if (age == open[0]) for (int i = 0; i < 6; i++) { V at = end.add(VfxMath.polar(radius * .6, i * 1.047 + .52, .4)); burst(c, Layer.IMPACT, ParticleKind.POOF, at, 3, .1); sound(c, Layer.IMPACT, "entity.turtle.egg_hatch", at, .8, 1.2 + i * .1); sound(c, Layer.IMPACT, "entity.chicken.ambient", at, .7, 1.7 + i * .05); }
            if (age == pop && !kept) { for (int i = 0; i < 6; i++) burst(c, Layer.IMPACT, i % 2 == 0 ? ParticleKind.POOF : ParticleKind.FIREWORK, end.add(VfxMath.polar(radius * .6, i * 1.047 + .52, .5)), 5, .18); sound(c, Layer.IMPACT, "entity.generic.explode", end, .6, 1.5); sound(c, Layer.IMPACT, "entity.chicken.ambient", end, 1, 1.5); sound(c, Layer.BODY, "entity.turtle.egg_hatch", end, 1, 1.2); }
        });
    }
    /** Two slots for the lower half, one for the upper: it pops off, flies up and turns over. */
    private static void shells(Canvas c, int slot, int lid, Look shell, Look pale, V at, double a, double t) {
        double left = 1 - in(span(t, .5, 1)); V low = v(at.x(), at.y() - .1, at.z());
        box(c, slot, shell, low, v(.46, .3, .46).mul(left), Quat.IDENTITY); box(c, slot + 1, pale, low.add(up(.12)), v(.36, .12, .36).mul(left), Quat.IDENTITY);
        box(c, lid, shell, at.add(VfxMath.polar(.5 * t, a, .25 + .7 * swell(t))), v(.46, .3, .46).mul(left), Quat.axis(VfxMath.polar(1, a + 1.57, 0), t * 5));
    }
    private static void warnAt(Canvas c, int slot, int argb, V at, double radius) { for (int i = 0; i < 2; i++) mark(c, slot + i, argb, at.add(up(.06 + i * .01)), radius * 1.75, i * Math.PI / 4); }
}
