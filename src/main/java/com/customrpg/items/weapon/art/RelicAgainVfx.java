package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** What the second presses of the relics in RelicArts look like. */
final class RelicAgainVfx {
    static final int SWING = 4, ROLL = 14, SWORDS = 7, THRUST = 6, APART = 3, PULL = 5, REMARKS = 3, REMARK = 8, UP = 6, DROP = 7;
    /** Radius of what the thumb hits. */
    static final double THUMB = 1.6;
    /** From the middle of the spear to its end. */
    static final double HALF = 1.9;
    private static final String[] WORDS = {"還有", "而且", "算了"};
    private RelicAgainVfx() {}
    private static Look block(WeaponTheme theme) { return Look.block(theme.block()); }

    /** The pan as a racket, as high as the holder looks. */
    static Effect batter(WeaponTheme theme, int hit, double rise) {
        Look iron = Look.block("polished_blackstone"), inside = Look.block("gray_concrete"), wood = Look.block("stripped_dark_oak_log"), hot = Look.block("orange_stained_glass");
        return Clip.of(hit + 12, (age, c) -> {
            // The handle turns from the lower right to the upper left; the flat side always looks at the ball.
            double go = in(span(age, 0, hit)), after = out(span(age, hit, hit + 7)), a = -2 + 2.5 * go + 1.3 * after, size = pop(span(age, 0, 3)) * (1 - in(span(age, hit + 2, hit + 9)));
            V handle = v(Math.sin(a), Math.cos(a), 0), grip = v(-.8, .9 + (3 * rise - .6) * go - .5 * after, 2.2 + go - .5 * after), center = grip.add(handle.mul(1.7)), face = v(.25 - .5 * go, .25 * go, 1).unit();
            disc(c, 0, iron, center, face, size, .16, 0); disc(c, 4, inside, center.add(face.mul(-.07)), face, .84 * size, .12, 0);
            column(c, 8, wood, grip, handle, .75 * size, .16, 0);
            crescent(c, 10, hot, grip, V.FORWARD, v(Math.sin(a - .7), Math.cos(a - .7), 0), 1.9, 80 * size, 7, .8 * size);
            if (age == 1) c.sound(Layer.BODY, "entity.player.attack.sweep", 1, .6f);
            if (age == hit) { burst(c, Layer.IMPACT, ParticleKind.CRIT, v(0, 1.4, 3), 12, .4); c.sound(Layer.IMPACT, "block.bell.use", .7f, 1.7f); c.sound(Layer.IMPACT, "block.anvil.land", .7f, 1.5f); }
        });
    }
    /** Around the body that flies. An egg sticks to it; the head of a boss only rings. */
    static Effect ball(WeaponTheme theme, Anchor body, boolean heavy, double half) {
        Look white = Look.block("white_concrete"), yolk = Look.block("shroomlight"), streak = Look.block("orange_stained_glass"), gold = Look.block("gold_block");
        return Clip.on(body, ROLL + 14, 6, (age, closing, c) -> {
            double size = pop(span(age, 0, 3)) * (1 - closing);
            if (heavy) {
                V head = up(half + .5);
                for (int i = 0; i < 2; i++) ring(c, i * 12, i == 0 ? gold : streak, head, V.UP, .5 + (1.6 + i * .5) * out(span(age, i * 3, 12 + i * 3)), 12, .16 * (1 - span(age, i * 3, 13 + i * 3)) + .005, i);
                for (int i = 0; i < 4; i++) cube(c, 24 + i, gold, head.add(VfxMath.polar(.95, age * .35 + i * Math.PI / 2, .25)), .24 * size, Quat.axis(v(1, 1, 0), age * .3));
                if (age % 4 == 0 && age < 9) c.point(Layer.BODY, Paint.of(ParticleKind.NOTE), head.add(up(.6)));
                if (age == 0) c.sound(Layer.BODY, "block.bell.resonate", .8f, 1.5f);
                return;
            }
            Quat turn = Quat.axis(LEFT, .5 + age * .32); V flat = turn.rotate(V.UP), at = flat.mul(.7);
            disc(c, 0, white, at, flat, .58 * size, .1, 0); box(c, 4, white, at.add(turn.rotate(v(.5, 0, .3)).mul(size)), v(.6, .09, .5).mul(size), turn); box(c, 5, yolk, at.add(flat.mul(.12)), v(.5, .28, .5).mul(size), turn.mul(Quat.axis(V.UP, .6)));
            for (int i = 0; i < 3; i++) { double fade = (1 - span(age, 2 + i, ROLL)) * size; ring(c, 6 + i * 8, streak, v(0, 0, -.9 - i * .8 * span(age, 0, 4)), V.FORWARD, .75 - i * .16, 8, .12 * fade + .004, i * .4 + age * .1); }
            if (age < ROLL) { c.point(Layer.BODY, Paint.of(ParticleKind.SMALL_FLAME), v(jitter(c.seed(), age) * .4, jitter(c.seed(), age + 40) * .4, -.6)); c.point(Layer.DECORATION, Paint.of(ParticleKind.WHITE_SMOKE), v(0, 0, -1)); }
            if (age == 1) c.sound(Layer.BODY, "entity.egg.throw", 1, .6f);
        });
    }

    /** Where the wall stood: the shields beside the gap lean aside, seven swords come through it. The aims are world directions, filled in as the holder looks. */
    static Effect gap(WeaponTheme theme, double at, double height, V[] aims, double reach) {
        Look field = block(theme), rim = Look.block("iron_block"); Blade blade = Blade.of("iron_block", "white_concrete", "gold_block", theme.block()); int last = THRUST + APART * (SWORDS - 1);
        return Clip.large(last + 14, (age, c) -> {
            double open = out(span(age, 0, 5)), gone = 1 - in(span(age, last + 2, last + 12));
            for (int i = 0; i < 7; i++) {
                double x = i - 3, off = x * 1.02 - at, side = off >= 0 ? 1 : -1, near = Math.max(0, 1 - Math.abs(off) / 3.2), lean = side * open * (.2 + .5 * near);
                V foot = v(x * 1.02 + side * open * (.35 + .8 * near), 0, 1.6 - .07 * x * x), stand = VfxMath.rotate(V.UP, V.FORWARD, -lean), face = v(x * .12, 0, 1).unit();
                V middle = foot.add(stand.mul(-.7 + 1.35 * gone)); Quat turn = Quat.axis(V.FORWARD, -lean).mul(orient(V.UP, face));
                box(c, i * 2, rim, middle, v(.78, RelicVfx.WALL, .1), turn); box(c, i * 2 + 1, field, middle, v(.65, .9 * RelicVfx.WALL, .125), turn);
            }
            for (int i = 0; i < SWORDS; i++) {
                int hit = THRUST + APART * i;
                if (age < hit - 2 || age > hit + 5 || aims[i] == null) continue;
                V way = c.local(c.origin().add(aims[i])).unit(), side = leftOf(way); double go = age < hit ? .45 * span(age, hit - 3, hit) : 1, size = 1 - in(span(age, hit + 1, hit + 6)), length = 3;
                V from = v(at, height, 1.6).add(side.mul((i % 2 == 0 ? 1 : -1) * .1 * (i % 3))).add(up((i % 3 - 1) * .28)), tip = from.add(way.mul(reach * go));
                sword(c, 14 + i * 5, blade, tip.sub(way.mul(length * .88)), way, i % 2 == 0 ? side : V.UP, length * (.3 + .7 * size));
                if (age >= hit) c.beam(49 + i, WHITE, from, tip.sub(way.mul(length)), .1 * size * size + .004);
                if (age == hit) {
                    for (int k = 0; k < 5; k++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.CRIT, way, .4), from.add(way.mul(1 + k * reach / 5)));
                    sound(c, Layer.IMPACT, "item.trident.throw", from, .7, 1 + i * .09); sound(c, Layer.IMPACT, i == SWORDS - 1 ? "entity.player.attack.crit" : "entity.player.attack.sweep", tip, .7, i == SWORDS - 1 ? .7 : 1.4);
                }
            }
            if (age == 0) { c.sound(Layer.BODY, "item.shield.block", 1, .8f); c.sound(Layer.BODY, "block.piston.contract", .8f, .7f); }
            if (age == last + 4) c.sound(Layer.BODY, "item.armor.equip_iron", 1, .6f);
        });
    }

    /** A breath from behind that takes hold of the leaves: three bows of wind that run through the place toward where they shall go. */
    static Effect gust(WeaponTheme theme, double radius) {
        Look clear = Look.block("white_stained_glass"), leaf = block(theme);
        return Clip.of(18, (age, c) -> {
            for (int i = 0; i < 3; i++) {
                double t = span(age, i * 2, 10 + i * 2), thin = swell(t);
                if (t > 0 && t < 1) crescent(c, i * 9, i == 1 ? leaf : clear, v(0, .5 + i * .8, -radius * 1.4 + radius * 1.9 * out(t)), V.UP, V.FORWARD, radius * (.75 + i * .1), 110, 9, .55 * thin);
            }
            if (age < 8) for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.PALE_LEAF, V.FORWARD, .5), v(jitter(c.seed() + age, i) * radius, .4 + 2 * noise(c.seed() + age, i + 9), -radius));
            if (age == 0) { c.sound(Layer.IMPACT, "entity.breeze.shoot", .8f, 1.1f); c.sound(Layer.BODY, "block.cherry_leaves.break", 1, .7f); }
        });
    }

    /** Follows the spear: first it is pulled out of the ground, then it flies with its wings folded. */
    static Effect recall(WeaponTheme theme, Anchor spear, int arrives) {
        Look gold = Look.block("gold_block"), marble = block(theme), light = Look.block("yellow_stained_glass");
        return Clip.on(spear, arrives + 12, 4, (age, closing, c) -> {
            boolean flies = age >= PULL; double size = 1 - in(closing), shake = flies ? 0 : .09 * Math.sin(age * 2.6);
            // Until it flies the shaft stands upright; from then on it lies along its way, the blade behind.
            V way = flies ? V.FORWARD : v(shake, 1, 0).unit(); V middle = flies ? V.ZERO : up(.5 * in(span(age, 0, PULL)) + .3), blade = middle.sub(way.mul(1.5 * size));
            column(c, 0, gold, blade, way, 3.4 * size, .16, 0);
            box(c, 1, marble, blade.sub(way.mul(.3)), v(.42, 1.1, .12).mul(size), orient(way, flies ? V.UP : V.FORWARD)); box(c, 2, marble, blade.sub(way.mul(.85)), v(.3, .3, .11).mul(size), orient(way, flies ? V.UP : V.FORWARD).mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            double fold = flies ? 1 : span(age, 0, PULL);
            for (int s = -1; s <= 1; s += 2) for (int f = 0; f < 3; f++) column(c, 3 + (s + 1) / 2 * 3 + f, WHITE, middle.add(way.mul(.3 - f * .25)), LEFT.mul(s).sub(way.mul(.2 + fold * (.6 + f * .3))), (1.5 - f * .3) * size, .13, 0);
            cube(c, 9, gold, middle.add(way.mul(2 * size)), .28 * size, Quat.axis(v(1, 1, 0), age * .3));
            if (flies) for (int i = 0; i < 2; i++) column(c, 10 + i, light, blade.sub(way.mul(.6)), way.mul(-1), (3.2 - i * 1.4) * size, .22 + i * .16, age * .3 + i);
            if (flies && closing == 0) { c.point(Layer.BODY, Paint.of(ParticleKind.END_ROD), blade); for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.dust(theme.color(), 1.3f), v(jitter(c.seed() + age, i) * .5, jitter(c.seed() + age, i + 5) * .5, -1.8)); }
            if (age == 0) { c.sound(Layer.BODY, "block.grindstone.use", .6f, 1.6f); crumbs(c, "quartz_block", up(-1), .7, 8); }
            if (age == PULL) { burst(c, Layer.IMPACT, ParticleKind.FIREWORK, V.ZERO, 14, .25); crumbs(c, "quartz_block", up(-1), 1, 12); c.sound(Layer.IMPACT, "item.trident.return", 1, .8f); c.sound(Layer.IMPACT, "item.trident.riptide_1", .7f, 1.3f); }
            if (age == arrives) { burst(c, Layer.IMPACT, ParticleKind.END_ROD, V.ZERO, 8, .08); c.sound(Layer.IMPACT, "item.armor.equip_gold", 1, 1.2f); c.sound(Layer.IMPACT, "block.amethyst_block.chime", 1, 1.4f); }
        });
    }

    /** Around the anvil: a smaller hammer from the next side, and the word with which he begins. The top is where it strikes. */
    static Effect remark(WeaponTheme theme, int nth, double top, double radius) {
        Look copper = Look.block("cut_copper"), hot = Look.block("shroomlight"), wood = Look.block("stripped_spruce_log");
        return Clip.of(REMARK + 16, (age, c) -> {
            double side = nth == 0 ? Math.PI : nth == 1 ? Math.PI * .5 : 0, size = .72, shown = pop(span(age, 0, 4)) * (1 - in(span(age, REMARK + 6, REMARK + 14)));
            double a = age < REMARK ? 1.75 * (1 - in(span(age, 3, REMARK))) : .45 * swell(span(age, REMARK, REMARK + 8));
            V outward = v(Math.cos(side), 0, Math.sin(side)), hinge = outward.mul(2.4).add(up(top + .65)), arm = outward.mul(-Math.cos(a)).add(up(Math.sin(a))), face = outward.mul(Math.sin(a)).add(up(Math.cos(a))), head = hinge.add(arm.mul(2.35)); Quat turn = orient(face, arm);
            column(c, 0, wood, hinge, arm, 2.4 * shown, .15, 0);
            box(c, 1, copper, head, v(.85, 1.35, .85).mul(size * shown), turn); box(c, 2, hot, head.sub(face.mul(.66 * size)), v(.8, .1, .8).mul(size * shown), turn);
            double said = pop(span(age, 1, 5)) * (1 - in(span(age, REMARK + 1, REMARK + 5)));
            if (said > .02) c.model(3, Look.glyph(WORDS[nth % WORDS.length], 0xFF000000 | theme.accent()), v(nth == 2 ? -1.35 : 1.35, top + .8 + .015 * age, 0), .9 * said, Quat.look(V.FORWARD.mul(-1), V.UP));
            shock(c, 4, nth % 2 == 0 ? hot : copper, V.ZERO, radius, 12, span(age, REMARK, REMARK + 10));
            if (age == 1) c.sound(Layer.BODY, "entity.villager.ambient", .8f, .5f);
            if (age != REMARK) return;
            for (int s = 0; s < 12; s++) { V way = scatter(c.seed(), s); c.point(Layer.IMPACT, Paint.spark(v(way.x(), Math.abs(way.y()) + .1, way.z())), up(top)); }
            for (int s = 0; s < 3; s++) c.point(Layer.BODY, Paint.of(ParticleKind.LAVA), up(top));
            c.sound(Layer.IMPACT, "block.anvil.use", 1, 1.15f + nth * .2f); c.sound(Layer.IMPACT, "block.smithing_table.use", 1, .9f);
        });
    }

    /** Around the one who is praised: a fist breaks out of the ground, its thumb straight up under him. */
    static Effect thumb(WeaponTheme theme) {
        Look stone = block(theme), dark = Look.block("polished_andesite"), moss = Look.block("moss_block"), glow = Look.block("verdant_froglight");
        return Clip.of(UP + 30, (age, c) -> {
            double rise = age < UP ? -2.6 + .5 * span(age, 0, UP - 1) : -2.1 + 3.3 * pop(span(age, UP - 1, UP + 5)), sink = in(span(age, UP + 18, UP + 29)), y = rise - 3.4 * sink, g = 1 - .5 * sink;
            box(c, 0, stone, up(y), v(1.5, 1.35, 1.3).mul(g), Quat.IDENTITY);
            for (int f = 0; f < 4; f++) box(c, 1 + f, f % 2 == 0 ? dark : stone, v(-.1, y + .5 - f * .34, -.62), v(1.35, .31, .45).mul(g), Quat.IDENTITY);
            // The thumb bends back a little, as thumbs do that mean it.
            double bend = .16 + .12 * swell(span(age, UP + 4, UP + 14)); V root = v(.35, y + .6, 0), way = v(Math.sin(bend) * .4, 1, 0).unit(), joint = root.add(way.mul(.85 * g)), end = v(Math.sin(bend) * 1.5, 1, 0).unit();
            column(c, 5, stone, root, way, .95 * g, .66 * g, 0); column(c, 6, dark, joint, end, .8 * g, .6 * g, 0); box(c, 7, WHITE, joint.add(end.mul(.52)).add(v(0, 0, .29)), v(.34, .4, .06).mul(g), orient(end, V.FORWARD));
            box(c, 8, moss, v(-.35, y + .7, .1), v(.75, .14, .9).mul(g), Quat.IDENTITY); column(c, 9, stone, v(-.1, y - .5, .1), DOWN, 2.2, 1.15 * g, 0);
            for (int l = 0; l < 2; l++) box(c, 10 + l, glow, v(-.3 + l * .5, y - .1, -.88), v(.34, .08, .08).mul(g), Quat.axis(V.FORWARD, l == 0 ? .8 : -.8));
            if (age < UP) warn(c, 12, theme.accent(0x60), THUMB * out(span(age, 0, UP)), 0);
            cracks(c, 14, dark, V.ZERO, 5, THUMB * out(span(age, 1, UP + 2)), .12 * (1 - in(span(age, UP + 14, UP + 28))));
            if (age >= UP) debris(c, 30, Look.block("cobblestone"), 8, up(.2), .16, .4, age - UP, .3 * (1 - sink));
            if (age == 0) { c.sound(Layer.BODY, "block.grindstone.use", .8f, .5f); crumbs(c, "stone", V.ZERO, 1, 8); }
            if (age == UP) { burst(c, Layer.IMPACT, ParticleKind.DUST_PLUME, up(.3), 16, .25); crumbs(c, "stone", V.ZERO, 1.6, 14); c.sound(Layer.IMPACT, "entity.iron_golem.attack", 1, .6f); c.sound(Layer.IMPACT, "block.stone.break", 1, .5f); c.sound(Layer.IMPACT, "entity.generic.explode", .4f, 1); }
            if (age == UP + 8) c.sound(Layer.BODY, "block.note_block.bell", .8f, 1.5f);
        });
    }

    /** Where the holder began: his shadow has stayed and waits for him. */
    static Effect shade(WeaponTheme theme, Anchor home, int ticks) {
        Look dark = Look.block("purple_stained_glass"), violet = block(theme);
        return Clip.on(home, ticks + 12, 8, (age, closing, c) -> {
            double size = span(age, 21, 28) * (1 - closing);
            if (size <= 0) return;
            column(c, 0, dark, V.ZERO, V.UP, 1.35 * size, .42 * size, 0); cube(c, 1, dark, up(1.6 * size), .42 * size, Quat.axis(V.UP, .3 * Math.sin(age * .1)));
            for (int i = 0; i < 2; i++) cube(c, 2 + i, violet, v(i == 0 ? .1 : -.1, 1.64 * size, .22), .07 * size, Quat.IDENTITY);
            for (int i = 0; i < 2; i++) mark(c, 4 + i, theme.color(0x58), up(.05 + i * .012), 1.7 * size, age * .02 + i * Math.PI / 4);
            if (age % 6 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.WITCH), up(1));
        });
    }
    /** Around the feet of the target: a blade as long as a tree falls through him, and the ground splits in the shape of a moon. */
    static Effect sixth(WeaponTheme theme, double height) {
        Look violet = block(theme), dark = Look.block("purple_concrete"), shadow = Look.block("black_stained_glass"); Blade blade = new Blade(violet, WHITE, dark, Look.block("black_concrete"));
        return Clip.of(DROP + 20, (age, c) -> {
            double gone = 1 - in(span(age, DROP + 7, DROP + 18)), tip = age < DROP ? 7 + 1.2 * swell(span(age, 0, 4)) - 7 * in(span(age, 3, DROP)) : 0;
            sword(c, 0, blade, up(Math.max(0, tip) + 3.4), DOWN, V.FORWARD, 4 * pop(span(age, 0, 3)) * (age < DROP ? 1 : gone) + .001);
            if (age < DROP) { warn(c, 5, theme.color(0x70), 2 * span(age, 0, DROP), 0); if (age > 3) for (int s = -1; s <= 1; s += 2) column(c, 8 + s, shadow, v(s * .2, tip + 4.5, 0), V.UP, 3, .16, 0); }
            else {
                double open = out(span(age, DROP, DROP + 4));
                for (int s = 0; s < 2; s++) crescent(c, 10 + s * 9, s == 0 ? violet : dark, up(.08 + s * .03), V.UP, s == 0 ? LEFT : LEFT.mul(-1), 2 * open, 150, 9, (.5 - s * .1) * gone);
                box(c, 28, WHITE, up(height / 2 + .4), v(.05, (height + 2) * (1 - span(age, DROP + 2, DROP + 7)) + .01, .5 * (1 - span(age, DROP, DROP + 5)) + .01), Quat.IDENTITY);
            }
            if (age == 0) { sound(c, Layer.BODY, "entity.illusioner.mirror_move", V.ZERO, .9, .6); burst(c, Layer.BODY, ParticleKind.SMOKE, up(7), 8, .05); }
            if (age != DROP) return;
            burst(c, Layer.IMPACT, ParticleKind.REVERSE_PORTAL, up(.4), 22, .4); for (int i = 0; i < 8; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.WITCH, V.UP, .3), up(i * .4)); crumbs(c, "amethyst_block", V.ZERO, 1.4, 12);
            sound(c, Layer.IMPACT, "entity.player.attack.crit", V.ZERO, 1, .5); sound(c, Layer.IMPACT, "block.amethyst_cluster.break", V.ZERO, 1, .5); sound(c, Layer.IMPACT, "item.trident.hit_ground", V.ZERO, .8, .7);
        });
    }
}
