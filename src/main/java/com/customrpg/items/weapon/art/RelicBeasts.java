package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.items.weapon.art.ArtShapes.*;
import static com.customrpg.items.weapon.art.EmberRelicArts.HANDED_ON;
import static com.customrpg.vfx.VfxShapes.*;

/** The three living figures of the relics: a wolf, the head of a dragon, and an old man with a lamp. */
final class RelicBeasts {
    private RelicBeasts() {}

    /** Leaps at whoever carries the prey anchor and turns by the veer on the way, so that it does not stand between him and the holder; bites, shakes him, lets go, and watches him for a while. */
    static Effect wolf(WeaponTheme theme, Anchor prey, double tall, double veer, int bite, int[] shakes, int free, int waits) {
        Look fur = Look.block("light_gray_wool"), bone = Look.block(theme.block()), dark = Look.block("gray_wool"), eye = Look.block("shroomlight");
        int gone = free + waits;
        return Clip.of(gone + 14, (age, c) -> {
            V end = c.local(prey.at()); double t = smooth(span(age, 1, bite)); V way = VfxMath.rotate(v(end.x(), 0, end.z()).unit(), V.UP, veer * t);
            double back = waits == 0 ? 0 : smooth(span(age, free, free + 8)), size = tall * out(span(age, waits == 0 ? -2 : 0, 5)) * (1 - in(span(age, gone + 2, gone + 14))), run = age < bite ? Math.sin(age * .75) : 0, shake = 0;
            if (size < .05 || prey.phase == HANDED_ON) return;
            for (int at : shakes) if (age >= at - 2 && age <= at + 3) shake += .55 * Math.sin((age - at) * 1.9);
            V mouth = V.ZERO.lerp(end, t).sub(way.mul(.15 + 1.3 * back)).sub(up(.25 * back - .04 * back * Math.sin(age * .5))), face = VfxMath.rotate(way, V.UP, shake), left = leftOf(face);
            V neck = mouth.sub(face.mul(1.1 * size)).add(up(.05 + .25 * size + (1 - t) * .3 + 1.2 * span(age, gone, gone + 14)));
            V hips = neck.sub(way.mul(1.35 * size)).add(up(-.12 * size + (age < bite ? .5 * swell(t) : 0))), chest = neck.sub(way.mul(.25 * size)).sub(up(.12 * size)), skull = neck.add(face.mul(.42 * size)).add(up(.2 * size));
            Quat turn = orient(V.UP, face);
            double gape = age < bite - 3 ? .2 + .5 * span(age, 1, bite - 3) : age < free ? .7 * (1 - span(age, bite - 3, bite)) + .12 : waits == 0 ? .5 : .22 + .1 * Math.sin(age * .5);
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
            if (age == free) c.sound(Layer.BODY, "entity.wolf_big.ambient", 1, .5f); if (age > free && age < gone && age % 16 == 0) sound(c, Layer.DECORATION, "entity.wolf_big.growl", end, .4, .6);
        });
    }

    /** Where the head looks, from left to right. */
    static double breath(double age, int first, int ticks, double half) { return half * (1 - 2 * smooth(span(age, first, first + ticks))); }
    private static final Look SCALE = Look.block("red_nether_bricks"), HIDE = Look.block("netherrack"), HORN = Look.block("basalt"), TOOTH = Look.block("bone_block"), GLOW = Look.block("shroomlight");
    /** 26 slots. The head of the dragon with its horns and teeth. Returns the root of its jaws. */
    private static V dragonHead(Canvas c, int slot, V head, V face, double size, double open) {
        V left = leftOf(v(face.x(), 0, face.z())); Quat turn = Quat.look(face, V.UP), up = turn.mul(Quat.axis(LEFT, -open * .45)), low = turn.mul(Quat.axis(LEFT, open)); V jaw = head.add(turn.rotate(v(0, -.05, .35).mul(size)));
        box(c, slot, SCALE, head, v(.86, .66, .8).mul(size), turn);
        box(c, slot + 1, SCALE, jaw.add(up.rotate(v(0, .08, .5).mul(size))), v(.64, .34, 1.05).mul(size), up); box(c, slot + 2, HIDE, jaw.add(up.rotate(v(0, .26, .85).mul(size))), v(.4, .16, .3).mul(size), up);
        box(c, slot + 3, HIDE, jaw.add(low.rotate(v(0, -.2, .45).mul(size))), v(.56, .18, .95).mul(size), low);
        for (int i = 0; i < 6; i++) column(c, slot + 4 + i, TOOTH, jaw.add(up.rotate(v(i % 2 == 0 ? .25 : -.25, -.06, .35 + i / 2 * .28).mul(size))), up.rotate(DOWN), .24 * size, .09 * size, 0);
        for (int i = 0; i < 4; i++) column(c, slot + 10 + i, TOOTH, jaw.add(low.rotate(v(i % 2 == 0 ? .22 : -.22, -.12, .35 + i / 2 * .45).mul(size))), low.rotate(V.UP), .2 * size, .08 * size, 0);
        for (int s = -1; s <= 1; s += 2) {
            int b = slot + 14 + (s + 1) / 2 * 4; V from = head.add(left.mul(s * .3 * size)).add(up(.3 * size)).sub(face.mul(.2 * size)), bend = from.sub(face.mul(.6 * size)).add(up(.35 * size)).add(left.mul(s * .15 * size));
            c.beam(b, HORN, from, bend, .2 * size); c.beam(b + 1, TOOTH, bend, bend.sub(face.mul(.45 * size)).add(up(.35 * size)), .12 * size);
            cube(c, b + 2, GLOW, head.add(left.mul(s * .4 * size)).add(up(.12 * size)).add(face.mul(.25 * size)), .16 * size, turn);
            box(c, b + 3, HIDE, head.add(left.mul(s * .42 * size)).add(up(.26 * size)).add(face.mul(.2 * size)), v(.16, .14, .5).mul(size), turn.mul(Quat.axis(LEFT, .3)));
        }
        for (int i = 0; i < 4; i++) box(c, slot + 22 + i, HORN, head.add(up((.38 - i * .05) * size)).sub(face.mul((i * .38 - .15) * size)), v(.1, .34, .3).mul(size), turn.mul(Quat.axis(LEFT, -.5)));
        return jaw;
    }
    private static final V TAIL = v(.9, .2, -2.6), SHOULDER = v(1.3, 2.4, -3.2), ROOT = v(1.5, 2.6, -.9);
    private static void neck(Canvas c, int slot, int parts, V throat, V nape, double size) {
        for (int i = 0; i < parts; i++) c.beam(slot + i, i % 2 == 0 ? SCALE : HIDE, VfxMath.bezier(TAIL, SHOULDER, throat, nape, i / (double) parts), VfxMath.bezier(TAIL, SHOULDER, throat, nape, (i + 1.25) / (parts + .25)), (.8 - .24 * i / parts) * size);
    }
    /** Over the left shoulder of the holder. When it has breathed out it looks where he looks, and waits. */
    static Effect dragon(WeaponTheme theme, Anchor anchor, int first, int ticks, double half, double range, int waits) {
        Look fire = Look.block(theme.block()), glass = Look.block("orange_stained_glass"); int last = first + ticks;
        return Clip.on(anchor, last + waits + 11, 11, (age, closing, c) -> {
            double size = 1.25 * pop(span(age, 0, 7)) * (1 - in(closing)), look = age < first ? half * span(age, 2, first) : breath(age, first, ticks, half) * (1 - smooth(span(age, last, last + 8))), idle = span(age, last, last + 8);
            if (size < .05 || anchor.phase == HANDED_ON) return;
            double open = .1 + .65 * span(age, first - 4, first) * (1 - span(age, last, last + 5)) + .06 * idle * (1 + Math.sin(age * .3));
            V face = v(Math.sin(look), -.16, Math.cos(look)).unit(), head = ROOT.add(up(.1 + .08 * idle * Math.sin(age * .2))).add(face.mul(1.15 * size));
            neck(c, 0, 4, ROOT.sub(face.mul(.9)), head.sub(face.mul(.2 * size)), size);
            V mouth = dragonHead(c, 4, head, face, size, open).add(face.mul(.8 * size)); boolean breathing = age >= first && age < last;
            if (age >= first && age < last + 6) for (int i = 0; i < 14; i++) {
                double t = (age * .16 + i / 14.0) % 1, then = breath(age - t * 3, first, ticks, half);
                if (!breathing && t < span(age, last, last + 6)) continue;
                V way = v(Math.sin(then), -.3 + .06 * jitter(c.seed(), i), Math.cos(then)).unit(), at = mouth.add(way.mul(range * t)).add(leftOf(v(way.x(), 0, way.z())).mul(jitter(c.seed(), i + 30) * 1.5 * t));
                cube(c, 30 + i, i % 3 == 0 ? GLOW : i % 3 == 1 ? fire : glass, v(at.x(), Math.max(.3, at.y()), at.z()), (.2 + 1.15 * t) * (1 - in(t)) + .02, Quat.axis(scatter(c.seed(), i), age * .3));
            }
            if (breathing) {
                for (int i = 0; i < 14; i++) c.point(Layer.BODY, Paint.moving(i % 4 == 0 ? ParticleKind.LARGE_SMOKE : ParticleKind.FLAME, face.add(v(jitter(c.seed() + age, i) * .22, -.12 + jitter(c.seed() + age, i + 20) * .1, 0)), .5 + .25 * noise(c.seed() + age, i)), mouth);
                if (age % 4 == 0) c.sound(Layer.IMPACT, "entity.blaze.shoot", .8f, .55f);
            } else if (age > last && age % 5 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SMOKE, V.UP, .04), mouth);
            if (age == 0) { burst(c, Layer.BODY, ParticleKind.SMOKE, ROOT, 12, .06); c.sound(Layer.BODY, "entity.ender_dragon.growl", .4f, 1.1f); }
            if (age == first) c.sound(Layer.IMPACT, "entity.ender_dragon.shoot", .8f, .8f);
        });
    }
    /** The head draws back, snaps at the prey, lifts it when it is light enough, and throws it away with a swing of the neck. */
    static Effect dragonBite(WeaponTheme theme, Anchor prey, int bite, int fling, boolean lifts) {
        Look fire = Look.block(theme.block()); V rest = ROOT.add(v(-.1, .1, 1.4));
        return Clip.of(fling + 17, (age, c) -> {
            V goal = c.local(prey.at()), way = goal.sub(rest).unit(); double size = 1.25 * (1 - in(span(age, fling + 7, fling + 17))), snap = in(span(age, 2, bite)), away = smooth(span(age, fling - 2, fling + 3)), home = smooth(span(age, fling + 2, fling + 11));
            if (size < .05) return;
            V hold = goal.sub(way.mul(.75 * size)), ready = rest.sub(way.mul(1.1 * out(span(age, 0, 2)))).add(up(.5 * out(span(age, 0, 2))));
            V thrown = v(hold.x() * .3, 2.9, 3.2), head = age < bite ? ready.lerp(hold, snap) : hold.add(v(lifts ? .22 * Math.sin(age * 1.9) : 0, 0, 0)).lerp(lifts ? thrown : ready, away).lerp(rest, home);
            V face = (age < fling - 2 ? way : way.lerp(v(0, .5, 1).unit(), lifts ? away * (1 - home) : 0).lerp(v(0, -.16, 1), home)).unit(); double open = age < bite ? .15 + 1.05 * span(age, 0, 3) - .95 * span(age, bite - 1, bite) : age < fling ? .3 : .3 + .45 * (away - home);
            neck(c, 26, 7, ROOT.sub(face.mul(.6)).add(up(.4)), head.sub(face.mul(.2 * size)), size); dragonHead(c, 0, head, face, size, Math.max(.08, open));
            if (age >= bite) for (int i = 0; i < 7; i++) { double t = span(age, bite, bite + 9); V out = scatter(c.seed(), i); if (t < 1) crystal(c, 33 + i * 2, i % 2 == 0 ? fire : GLOW, goal.add(out.mul(.3 + 1.3 * out(t))), out, .7 * (1 - t), .16 * (1 - t), i); }
            if (age == 0) c.sound(Layer.BODY, "entity.ender_dragon.growl", .5f, 1.4f);
            if (age == bite) {
                burst(c, Layer.IMPACT, ParticleKind.FLAME, goal, 14, .16); burst(c, Layer.IMPACT, ParticleKind.CRIT, goal, 12, .4); burst(c, Layer.IMPACT, ParticleKind.DAMAGE, goal, 6, .2);
                sound(c, Layer.IMPACT, "entity.evoker_fangs.attack", goal, 1, .5); sound(c, Layer.IMPACT, "entity.ravager.attack", goal, 1, .7);
            }
            if (age == fling && lifts) { c.sound(Layer.IMPACT, "entity.ender_dragon.flap", 1, .8f); sound(c, Layer.IMPACT, "entity.player.attack.sweep", goal, 1, .5); burst(c, Layer.IMPACT, ParticleKind.LARGE_SMOKE, head.add(face), 8, .1); }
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
    /**
     * Local +z looks at the holder. He sits on a stump beside a second one that stays empty, with the lamp between the two. Towards the end
     * he puts his hat on that one, turns pale and is gone before the light is.
     */
    static Effect resting(WeaponTheme theme, int ticks, double radius) {
        Look robe = Look.block("ochre_froglight"), pale = Look.block("white_stained_glass"), beard = Look.block("white_wool"), wood = Look.block("stripped_oak_log"), bark = Look.block("oak_log"), glow = Look.block("yellow_stained_glass");
        return Clip.of(ticks + 32, (age, c) -> {
            double here = smooth(span(age, 0, 10)), light = here * (1 - in(span(age, ticks + 20, ticks + 32))), shown = age < ticks ? here : 0, breath = .02 * Math.sin(age * .13), nod = .22 + .12 * Math.sin(age * .06);
            if (light < .03) return;
            V seat = v(.75, 0, 0), empty = v(-.85, 0, .1), hip = seat.add(up(.55)), neck = hip.add(v(0, .68 + breath, .12)); double left = 1 - in(span(age, ticks + 22, ticks + 32));
            column(c, 0, bark, seat, V.UP, .45 * here * left, .58, 0); column(c, 1, wood, seat.add(up(.45 * here * left)), V.UP, .03, .5, 0); column(c, 2, bark, empty, V.UP, .45 * here * left, .58, .3); column(c, 3, wood, empty.add(up(.45 * here * left)), V.UP, .03, .5, .3);
            lamp(c, 4, "lantern", theme.color(), v(0, .4, .75), .8 * light, 0);
            for (int i = 0; i < 3; i++) mark(c, 8 + i, i == 2 ? 0x30FF9A3C : theme.color(i == 0 ? 0x30 : 0x16), v(0, .03 + i * .012, i == 1 ? 0 : .75), (i == 0 ? 3.2 : i == 1 ? radius * 1.1 : 4.6) * light, i * .39 + age * .002);
            ring(c, 11, glow, up(.05), V.UP, radius * light, 12, .06 * light, 0);
            Quat bow = Quat.axis(LEFT, nod); V brim = neck.add(v(0, .56, .06)), lies = empty.add(up(.53)); double laid = smooth(span(age, ticks - 26, ticks - 14)); Look skin = age < ticks - 10 ? robe : pale;
            box(c, 27, wood, brim.lerp(lies, laid), v(.66, .07, .66).mul(here * left), laid > 0 ? Quat.IDENTITY : bow); cube(c, 28, wood, brim.lerp(lies, laid).add(up(.1)), .32 * here * left, laid > 0 ? Quat.IDENTITY : bow);
            if (shown > .04) {
                c.beam(29, skin, hip, neck, .46 * shown); c.beam(30, pale, hip.sub(up(.12)), neck.add(up(.05)), .62 * shown); cube(c, 31, skin, neck.add(v(0, .25, .1)), .4 * shown, bow); box(c, 32, beard, neck.add(v(0, .02, .33)), v(.3, .46, .1).mul(shown), bow);
                for (int s = -1; s <= 1; s += 2) {
                    int b = 33 + (s + 1) / 2 * 3; V knee = hip.add(v(s * .17, .02, .52)), hand = v(.75 + s * .1, .68, .5);
                    c.beam(b, skin, hip.add(v(s * .13, 0, 0)), knee, .19 * shown); c.beam(b + 1, skin, knee, v(knee.x(), .05, knee.z() + .06), .17 * shown); c.beam(b + 2, skin, neck.add(v(s * .27, -.08, 0)), hand, .14 * shown);
                }
                c.beam(39, wood, v(1.35, .02, -.1), v(1.2, 1.5, -.35), .08 * shown);
            }
            if (age >= 10 && age < ticks + 8) shock(c, 40, glow, up(.08), radius, 12, (age - 10) % 20 / 20.0);
            if (age == ticks) for (int i = 0; i < 14; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.FIREFLY, V.UP, .05), hip.add(v(jitter(c.seed(), i) * .35, 1.1 * noise(c.seed(), i + 40), jitter(c.seed(), i + 80) * .3)));
            if (age % 2 == 0 && age < ticks + 20) c.point(Layer.BODY, Paint.of(ParticleKind.FIREFLY), VfxMath.polar(radius * noise(c.seed(), age), age, .4 + 1.6 * noise(c.seed(), age + 9)));
            if (age % 6 == 0 && age < ticks + 20) c.point(Layer.BODY, Paint.moving(ParticleKind.FLAME, V.UP, .015), v(0, .95, .75));
            if (age == 0) { c.sound(Layer.IMPACT, "block.lantern.place", 1, .6f); c.sound(Layer.BODY, "block.beacon.power_select", .4f, 1.2f); }
            if (age == 6) c.sound(Layer.BODY, "block.wood.step", .6f, .6f);
            if (age >= 10 && age < ticks && (age - 10) % 20 == 0) c.sound(Layer.BODY, "block.amethyst_block.chime", .8f, .5f + .06f * ((age - 10) / 20 % 3));
            if (age % 24 == 12 && age < ticks + 16) c.sound(Layer.DECORATION, "block.campfire.crackle", .5f, .8f);
            if (age == ticks + 20) c.sound(Layer.IMPACT, "block.candle.extinguish", 1, .6f);
        });
    }
}
