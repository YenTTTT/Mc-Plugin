package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.vfx.VfxShapes.*;

/** The three living figures of the relics: a wolf, the head of a dragon, and an old man with a lamp. */
final class RelicBeasts {
    private RelicBeasts() {}

    /** From the holder to the target, a way in the world. */
    static Effect wolf(WeaponTheme theme, V goal, int bite, int[] shakes, int free) {
        Look fur = Look.block("light_gray_wool"), bone = Look.block(theme.block()), dark = Look.block("gray_wool"), eye = Look.block("shroomlight");
        return Clip.of(free + 14, (age, c) -> {
            V end = c.local(c.origin().add(goal)), way = v(end.x(), 0, end.z()).unit();
            double t = smooth(span(age, 1, bite)), size = 1.7 * out(span(age, 0, 5)) * (1 - in(span(age, free + 2, free + 14))), run = age < bite ? Math.sin(age * .75) : 0, shake = 0;
            if (size < .05) return;
            for (int at : shakes) if (age >= at - 2 && age <= at + 3) shake += .55 * Math.sin((age - at) * 1.9);
            V mouth = V.ZERO.lerp(end, t).sub(way.mul(.15)), face = VfxMath.rotate(way, V.UP, shake), left = leftOf(face);
            V neck = mouth.sub(face.mul(1.1 * size)).add(up(.05 + .25 * size + (1 - t) * .3 + 1.2 * span(age, free, free + 14)));
            V hips = neck.sub(way.mul(1.35 * size)).add(up(-.12 * size + (age < bite ? .5 * swell(t) : 0))), chest = neck.sub(way.mul(.25 * size)).sub(up(.12 * size)), skull = neck.add(face.mul(.42 * size)).add(up(.2 * size));
            Quat turn = orient(V.UP, face);
            double gape = age < bite - 3 ? .2 + .5 * span(age, 1, bite - 3) : age < free ? .7 * (1 - span(age, bite - 3, bite)) + .12 : .5;
            box(c, 0, fur, skull, v(.62, .55, .6).mul(size), turn);
            for (int s = 0; s < 2; s++) {
                boolean upper = s == 0; Quat jaw = turn.mul(Quat.axis(LEFT, upper ? -gape * .4 : gape)); V root = skull.add(face.mul(.28 * size)).add(up((upper ? .02 : -.18) * size));
                box(c, 1 + s, upper ? fur : dark, root.add(jaw.rotate(v(0, 0, .3 * size))), v(upper ? .36 : .3, upper ? .24 : .14, .62).mul(size), jaw);
                for (int f = 0; f < 2; f++) column(c, 3 + s * 2 + f, bone, root.add(jaw.rotate(v(f == 0 ? .12 : -.12, upper ? -.1 : .05, .52).mul(size))), jaw.rotate(up(upper ? -1 : 1)), .24 * size, .08 * size, 0);
            }
            for (int s = -1; s <= 1; s += 2) {
                int i = (s + 1) / 2; V side = skull.add(left.mul(s * .2 * size));
                column(c, 7 + i, dark, side.add(up(.2 * size)).sub(face.mul(.1 * size)), V.UP.sub(face.mul(age < bite ? .7 : .1)), .34 * size, .16 * size, 0);
                cube(c, 9 + i, eye, side.add(up(.08 * size)).add(face.mul(.29 * size)), .1 * size, turn);
            }
            c.beam(11, fur, hips, chest, .62 * size); c.beam(12, dark, hips.add(up(.26 * size)), neck.add(up(.22 * size)), .42 * size); c.beam(13, fur, chest, skull, .56 * size);
            c.beam(14, bone, chest.sub(up(.1 * size)), chest.add(face.mul(.32 * size)).add(up(.1 * size)), .5 * size);
            for (int l = 0; l < 4; l++) {
                boolean front = l < 2; double step = (l % 2 == 0 ? 1 : -1) * (front ? run : -run);
                V hip = (front ? chest : hips).add(left.mul((l % 2 == 0 ? .22 : -.22) * size)).sub(up(.1 * size)), knee = hip.add(DOWN.add(way.mul(step * .8)).unit().mul(.48 * size));
                c.beam(15 + l * 2, fur, hip, knee, .24 * size); c.beam(16 + l * 2, dark, knee, knee.add(DOWN.add(way.mul(step * .3 - .15)).unit().mul(.45 * size)), .17 * size);
            }
            V tail = hips.sub(way.mul(.3 * size)), bend = tail.sub(way.mul(.5 * size)).add(up(.2 * size));
            c.beam(23, fur, tail, bend, .26 * size); c.beam(24, dark, bend, tail.sub(way.mul(.95 * size)).add(up((.1 + .1 * Math.sin(age)) * size)), .2 * size);
            for (int i = 0; i < 2; i++) c.point(Layer.BODY, Paint.dust(theme.accent(), 1.3f), hips.lerp(chest, noise(c.seed(), age * 2 + i)).add(up(.3 * size)));
            if (age == 0) { burst(c, Layer.BODY, ParticleKind.CLOUD, up(1), 12, .1); c.sound(Layer.IMPACT, "entity.wolf_big.growl", 1, .5f); }
            if (age == bite) {
                burst(c, Layer.IMPACT, ParticleKind.DAMAGE, end, 8, .2); burst(c, Layer.IMPACT, ParticleKind.CRIT, end, 12, .35);
                sound(c, Layer.IMPACT, "entity.ravager.attack", end, 1, 1.2); sound(c, Layer.IMPACT, "entity.evoker_fangs.attack", end, .8, .7);
            }
            for (int at : shakes) if (age == at) { burst(c, Layer.IMPACT, ParticleKind.DAMAGE, end, 5, .25); sound(c, Layer.IMPACT, "entity.wolf.shake", end, 1, .6); sound(c, Layer.IMPACT, "entity.wolf_angry.growl", end, 1, .6); }
            if (age == free) c.sound(Layer.BODY, "entity.wolf_big.ambient", 1, .5f);
        });
    }

    /** Where the head looks, from left to right. */
    static double breath(double age, int first, int ticks, double half) { return half * (1 - 2 * smooth(span(age, first, first + ticks))); }
    /** Over the left shoulder of the holder. */
    static Effect dragon(WeaponTheme theme, int first, int ticks, double half, double range) {
        Look scale = Look.block("red_nether_bricks"), dark = Look.block("netherrack"), horn = Look.block("basalt"), tooth = Look.block("bone_block"), fire = Look.block(theme.block()), hot = Look.block("shroomlight"), glass = Look.block("orange_stained_glass");
        int last = first + ticks;
        return Clip.of(last + 16, (age, c) -> {
            double size = 1.25 * pop(span(age, 0, 7)) * (1 - in(span(age, last + 5, last + 16))), look = age < first ? half * span(age, 2, first) : breath(age, first, ticks, half);
            if (size < .05) return;
            double open = .1 + .65 * span(age, first - 4, first) * (1 - span(age, last, last + 5));
            V root = v(1.5, 2.6, -.9), face = v(Math.sin(look), -.16, Math.cos(look)).unit(), head = root.add(up(.1)).add(face.mul(1.15 * size)), left = leftOf(v(face.x(), 0, face.z()));
            V tail = v(.9, .2, -2.6), shoulder = v(1.3, 2.4, -3.2), throat = root.sub(face.mul(.9)), nape = head.sub(face.mul(.2 * size));
            for (int i = 0; i < 4; i++) c.beam(i, i % 2 == 0 ? scale : dark, VfxMath.bezier(tail, shoulder, throat, nape, i / 4.0), VfxMath.bezier(tail, shoulder, throat, nape, (i + 1.25) / 4.25), (.8 - .06 * i) * size);
            Quat turn = Quat.look(face, V.UP), up = turn.mul(Quat.axis(LEFT, -open * .45)), low = turn.mul(Quat.axis(LEFT, open)); V jaw = head.add(turn.rotate(v(0, -.05, .35).mul(size)));
            box(c, 4, scale, head, v(.86, .66, .8).mul(size), turn);
            box(c, 5, scale, jaw.add(up.rotate(v(0, .08, .5).mul(size))), v(.64, .34, 1.05).mul(size), up); box(c, 6, dark, jaw.add(up.rotate(v(0, .26, .85).mul(size))), v(.4, .16, .3).mul(size), up);
            box(c, 7, dark, jaw.add(low.rotate(v(0, -.2, .45).mul(size))), v(.56, .18, .95).mul(size), low);
            for (int i = 0; i < 6; i++) column(c, 8 + i, tooth, jaw.add(up.rotate(v(i % 2 == 0 ? .25 : -.25, -.06, .35 + i / 2 * .28).mul(size))), up.rotate(DOWN), .24 * size, .09 * size, 0);
            for (int i = 0; i < 4; i++) column(c, 14 + i, tooth, jaw.add(low.rotate(v(i % 2 == 0 ? .22 : -.22, -.12, .35 + i / 2 * .45).mul(size))), low.rotate(V.UP), .2 * size, .08 * size, 0);
            for (int s = -1; s <= 1; s += 2) {
                int b = 18 + (s + 1) / 2 * 4; V from = head.add(left.mul(s * .3 * size)).add(up(.3 * size)).sub(face.mul(.2 * size)), bend = from.sub(face.mul(.6 * size)).add(up(.35 * size)).add(left.mul(s * .15 * size));
                c.beam(b, horn, from, bend, .2 * size); c.beam(b + 1, tooth, bend, bend.sub(face.mul(.45 * size)).add(up(.35 * size)), .12 * size);
                cube(c, b + 2, hot, head.add(left.mul(s * .4 * size)).add(up(.12 * size)).add(face.mul(.25 * size)), .16 * size, turn);
                box(c, b + 3, dark, head.add(left.mul(s * .42 * size)).add(up(.26 * size)).add(face.mul(.2 * size)), v(.16, .14, .5).mul(size), turn.mul(Quat.axis(LEFT, .3)));
            }
            for (int i = 0; i < 4; i++) box(c, 26 + i, horn, head.add(up((.38 - i * .05) * size)).sub(face.mul((i * .38 - .15) * size)), v(.1, .34, .3).mul(size), turn.mul(Quat.axis(LEFT, -.5)));
            V mouth = jaw.add(face.mul(.8 * size)); boolean breathing = age >= first && age < last;
            if (age >= first && age < last + 6) for (int i = 0; i < 14; i++) {
                double t = (age * .16 + i / 14.0) % 1, then = breath(age - t * 3, first, ticks, half);
                if (!breathing && t < span(age, last, last + 6)) continue;
                V way = v(Math.sin(then), -.3 + .06 * jitter(c.seed(), i), Math.cos(then)).unit(), at = mouth.add(way.mul(range * t)).add(leftOf(v(way.x(), 0, way.z())).mul(jitter(c.seed(), i + 30) * 1.5 * t));
                cube(c, 30 + i, i % 3 == 0 ? hot : i % 3 == 1 ? fire : glass, v(at.x(), Math.max(.3, at.y()), at.z()), (.2 + 1.15 * t) * (1 - in(t)) + .02, Quat.axis(scatter(c.seed(), i), age * .3));
            }
            if (breathing) {
                for (int i = 0; i < 14; i++) c.point(Layer.BODY, Paint.moving(i % 4 == 0 ? ParticleKind.LARGE_SMOKE : ParticleKind.FLAME, face.add(v(jitter(c.seed() + age, i) * .22, -.12 + jitter(c.seed() + age, i + 20) * .1, 0)), .5 + .25 * noise(c.seed() + age, i)), mouth);
                if (age % 4 == 0) c.sound(Layer.IMPACT, "entity.blaze.shoot", .8f, .55f);
            }
            if (age == 0) { burst(c, Layer.BODY, ParticleKind.SMOKE, root, 12, .06); c.sound(Layer.BODY, "entity.ender_dragon.growl", .4f, 1.1f); }
            if (age == first) c.sound(Layer.IMPACT, "entity.ender_dragon.shoot", .8f, .8f);
        });
    }

    /** Moves with the holder and walks at the left side. */
    static Effect lampman(WeaponTheme theme, Anchor anchor, int ticks, double radius) {
        Look robe = Look.block("ochre_froglight"), pale = Look.block("white_stained_glass"), beard = Look.block("white_wool"), wood = Look.block("stripped_oak_log"), glow = Look.block("yellow_stained_glass");
        return Clip.on(anchor, ticks + 14, 14, (age, closing, c) -> {
            double shown = out(span(age, 0, 12)) * (1 - closing), step = Math.sin(age * .28);
            if (shown < .05) return;
            V at = v(1.6, .04 * Math.abs(step), .5 - .6 * (1 - shown)), hip = at.add(up(.5)), neck = at.add(v(0, 1.28, .16)), hand = neck.add(v(-.3, -.35, .55)), crook = hand.add(v(0, 1.1, .2));
            for (int s = -1; s <= 1; s += 2) column(c, (s + 1) / 2, robe, at.add(v(s * .13, .55, 0)), v(0, -1, s * step * .45), .55 * shown, .18, 0);
            Quat bow = Quat.axis(LEFT, .25);
            c.beam(2, robe, hip, neck, .46 * shown); c.beam(3, pale, at.add(up(.12)), neck.add(up(.05)), .62 * shown); cube(c, 4, robe, neck.add(v(0, .25, .1)), .4 * shown, bow);
            box(c, 5, beard, neck.add(v(0, .04, .32)), v(.3, .42, .1).mul(shown), bow); box(c, 6, beard, neck.add(v(0, .47, .07)), v(.44, .1, .44).mul(shown), bow); box(c, 7, wood, neck.add(v(0, .56, .06)), v(.66, .07, .66).mul(shown), bow);
            c.beam(8, robe, neck.add(v(-.27, -.06, 0)), hand, .15 * shown); c.beam(9, wood, hand.sub(up(.8)), crook, .08 * shown + .01); c.beam(10, wood, crook, crook.add(v(0, .05, .5)), .07 * shown + .01);
            lamp(c, 11, "lantern", theme.color(), crook.add(v(0, -.3 + .04 * step, .5)), .55 * shown, 0); c.beam(14, robe, neck.add(v(.27, -.06, 0)), neck.add(v(.3, -.6, .1 - .2 * step)), .15 * shown);
            for (int i = 0; i < 2; i++) mark(c, 15 + i, theme.color(i == 0 ? 0x22 : 0x18), up(.04 + i * .01), radius * (i == 0 ? 1.1 : 1.7) * shown, i * .78 + age * .004);
            if (age >= 10) shock(c, 18, glow, up(.1), radius, 14, (age - 10) % 20 / 20.0);
            if (age % 2 == 0) {
                c.point(Layer.BODY, Paint.of(ParticleKind.FIREFLY), VfxMath.polar(radius * noise(c.seed(), age), age, .5 + 1.5 * noise(c.seed(), age + 9)));
                c.point(Layer.DECORATION, Paint.dust(theme.color(), 1), at.add(v(jitter(c.seed(), age) * .4, 1.7 * noise(c.seed(), age + 3), 0)));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.beacon.power_select", .6f, 1.5f); c.sound(Layer.BODY, "block.lantern.place", 1, .7f); }
            if (age >= 10 && (age - 10) % 20 == 0) { c.sound(Layer.BODY, "block.bell.resonate", .4f, 1.4f); c.sound(Layer.BODY, "block.amethyst_block.chime", .8f, .7f); }
            if (age % 11 == 5) c.sound(Layer.DECORATION, "block.wood.step", .5f, .8f);
        });
    }
}
