package com.customrpg.talents.series.tech;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.tech.TechVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * The copper walker. All places are written for a pilot 1.3 times as large as usual, whose eyes are at y 2.1:
 * nothing stands in front of them higher than the elbows, so the pilot sees two arms and nothing else.
 */
final class WalkerVfx extends Machine {
    /** Copper turns green where the shield has been eaten away. */
    private static final Look[] SKIN = {PLATE, Look.block("waxed_exposed_copper"), Look.block("waxed_weathered_copper"), Look.block("waxed_oxidized_copper")};
    private static final int AMBER = 0xFFB347;
    private static final V LEFT = new V(1, 0, 0), EYE = new V(0, 2.1, 0);
    private final Walker walker; private final double k;
    private V last, stride = V.FORWARD, gun = V.FORWARD, tool = V.FORWARD, sparkAt;
    private double pace, phase, spin, turning, drilling, air;
    private int skin, wornAt = -99, sparks, sparkedAt = -99, leftAt = -1;
    private final boolean[] raised = new boolean[2];

    WalkerVfx(Rig rig, int duration) { super(rig, duration); walker = rig.walker; k = walker.size / Walker.FULL; }
    @Override boolean crate() { return false; }
    @Override public int modelBudget() { return 64; }
    @Override V heart() { return new V(0, 1.4 * k, 0); }
    @Override double size() { return 2.6; }

    /** A part comes down from the sky, stops dead and rings. Null before its time. */
    private V fall(Canvas c, int age, int start, V place, V from) {
        if (age < start) return null;
        double t = span(age, start, start + 5);
        if (age == start + 5) {
            c.soundAt(Layer.IMPACT, place, "block.copper.place", .8f, .6f + start * .04f);
            c.soundAt(Layer.BODY, place, "block.anvil.land", .16f, 1.2f + start * .05f);
            for (int i = 0; i < 5; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed() + start, i)), place);
        }
        return place.add(from.mul(1 - in(t)));
    }
    private void box(Canvas c, int slot, Look look, V at, V scale, Quat turn, double shrink) { if (at != null && shrink > .02) c.model(slot, look, at.mul(k), scale.mul(k * shrink), turn); }
    private void rod(Canvas c, int slot, Look look, V from, V to, double width, double shrink) { if (shrink > .02) c.beam(slot, look, from.mul(k), to.mul(k), width * k * shrink); }

    @Override void draw(int age, int since, double fold, double shrink, double heat, Canvas c) {
        boolean empty = heat > 0 || rig.critical;
        if (empty && leftAt < 0) leftAt = age;
        double keep = shrink * (1 - .5 * fold);
        V sky = new V(0, 9, 0);
        move(age, c);
        // It sinks into its knees when the last part locks, and again when it is left.
        double dip = .26 * swell(span(age, Walker.SHUT - 1, Walker.SHUT + 7)) + .5 * fold + (leftAt < 0 ? 0 : .22 * out(span(age, leftAt, leftAt + 4)));
        double bob = Math.abs(Math.sin(phase)) * .07 * pace - dip;
        wear(age, c);
        Look plate = SKIN[skin];
        int s = age - shotAt;

        // Two legs with their knees behind, like a bird's.
        for (int i = 0; i < 2; i++) {
            double side = i == 0 ? 1 : -1, step = phase + i * Math.PI;
            if (age < i * 2) continue;
            V drop = sky.mul(1 - in(span(age, i * 2, i * 2 + 5)));
            if (age == i * 2 + 5) fall(c, age, i * 2, new V(side * .6, .1, 0), sky);
            V foot = new V(side * (.62 + .06 * dip), .09 + .34 * Math.max(0, Math.sin(step)) * pace + .16 * air, 0).add(stride.mul(Math.cos(step) * .48 * pace)).add(new V(0, 0, side * .07 * (1 - pace)));
            V hip = new V(side * .5, 1.06 + bob, -.08), knee = hip.lerp(foot, .52).add(new V(side * .1, .06, -.34 - .25 * Math.max(0, dip)));
            foot = foot.add(drop); hip = hip.add(drop); knee = knee.add(drop);
            rod(c, i * 3, plate, hip, knee, .38, keep);
            rod(c, i * 3 + 1, IRON, knee, foot.add(new V(0, .1, -.05)), .25, keep);
            box(c, i * 3 + 2, DARK, foot.add(new V(0, .02, .08)), new V(.52, .22, .84), Quat.axis(LEFT, .5 * air), keep);
            boolean up = Math.sin(step) > .1 && pace > .3;
            if (raised[i] && !up && air < .3) {
                V place = foot.mul(k);
                c.soundAt(Layer.BODY, place, "block.copper.step", .8f, .55f); c.soundAt(Layer.BODY, place, "entity.iron_golem.step", .5f, .8f);
                for (int n = 0; n < 4; n++) c.point(Layer.DECORATION, Paint.moving(ParticleKind.POOF, VfxMath.polar(1, n * 1.6, .1), .05), new V(place.x(), .05, place.z()));
            }
            raised[i] = up;
        }
        V lift = new V(0, bob, 0);
        box(c, 6, DARK, add(fall(c, age, 4, new V(0, 1.06, -.04), sky), lift), new V(1.12, .34, .62), Quat.IDENTITY, keep);
        // The back: boiler, one pipe on each side, and the pod for the rockets over the left shoulder.
        box(c, 7, COPPER, add(fall(c, age, 6, new V(0, 1.56, -.56), sky), lift), new V(1.14, .94, .48), Quat.IDENTITY, keep);
        for (int i = 0; i < 2; i++) if (age >= 8) {
            V foot = new V(i == 0 ? -.3 : .16, 1.7, -.84).add(lift).add(sky.mul(1 - in(span(age, 8, 13))));
            rod(c, 8 + i, IRON, foot, foot.add(new V(0, .7, -.16)), .17, keep);
        }
        boolean loaded = !walker.working(Walker.SALVO);
        box(c, 10, DARK, add(fall(c, age, 11, new V(.74, 2.2, -.5), sky), lift), new V(.62, .48, .7), Quat.axis(LEFT, loaded ? -.12 : -.75), keep);
        // The breast plate swings up from below, not down past the eyes of the pilot. It hangs open when the walker is empty.
        double open = leftAt < 0 ? 1 - out(span(age, 9, 15)) : pop(span(age, leftAt, leftAt + 6));
        if (age >= 9) {
            V hinge = new V(0, 1.12, .4).add(lift); Quat swing = Quat.axis(LEFT, 1.9 * open - .12);
            box(c, 11, plate, hinge.add(swing.rotate(new V(0, .3, 0))), new V(1.08, .66, .14), swing, keep);
            boolean lit = empty ? age % 4 < 2 : age > Walker.SHUT - 3 && (walker.shield > 0 || age % 10 < 5);
            box(c, 12, !lit ? OFF : empty || walker.shield <= 0 ? HOT : rig.hot ? CORE : LAMP, hinge.add(swing.rotate(new V(0, .34, .06))), new V(.34, .34, .14), swing.mul(Quat.axis(V.FORWARD, Math.PI / 4)), keep);
            if (age == 14) { c.sound(Layer.IMPACT, "block.iron_door.close", .8f, .6f); c.sound(Layer.BODY, "block.piston.contract", .6f, .7f); }
        }
        // Shoulders: gone together with the shield.
        for (int i = 0; i < 2; i++) if (walker.shield > 0 || age < Walker.SHUT || age - wornAt < 3)
            box(c, 13 + i, plate, add(fall(c, age, 9 + i, new V(i == 0 ? .95 : -.95, 1.78, -.08), sky), lift), new V(.58, .46, .7), Quat.axis(V.FORWARD, i == 0 ? -.2 : .2), keep);

        gun(c, age, s, lift, sky, plate, keep, empty);
        tool(c, age, lift, sky, plate, keep, empty);
        if (!empty && fold == 0) field(c, age);
        breath(c, age, lift, empty);
        if (age == Walker.SHUT) {
            c.sound(Layer.IMPACT, "entity.iron_golem.attack", 1f, .5f); c.sound(Layer.IMPACT, "item.mace.smash_ground", .8f, .7f); c.sound(Layer.BODY, "block.beacon.activate", .5f, 1.5f);
            wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .15, 0), 22, .4);
        }
        int stomp = age - Walker.SHUT;
        if (stomp >= 0 && stomp < 11) square(c, 92, stomp < 3 ? CORE : PLATE, new V(0, .08, 0), Walker.STOMP * .9 * out(span(stomp, -1, 7)), .15 * (1 - in(span(stomp, 3, 11))), Math.PI / 4);
        if (age == 0) { c.sound(Layer.WARNING, "entity.firework_rocket.launch", .8f, .6f); c.sound(Layer.WARNING, "block.beacon.power_select", .5f, .8f); }
        if (age == leftAt) {
            c.sound(Layer.IMPACT, "entity.breeze.jump", 1f, .8f); c.sound(Layer.IMPACT, "block.piston.extend", 1f, .7f); c.sound(Layer.BODY, "entity.firework_rocket.launch", .8f, 1.2f);
            for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.CLOUD, scatter(c.seed(), i).add(new V(0, 1.6, 0)), .3), new V(0, 1.6 * k, 0));
        }
    }
    private static V add(V at, V more) { return at == null ? null : at.add(more); }
    /** Reads from the way of the anchor how fast and where to the walker goes. */
    private void move(int age, Canvas c) {
        V here = rig.anchor.at(), way = last == null ? V.ZERO : local(here.add(here.sub(last)));
        last = here;
        double speed = Math.hypot(way.x(), way.z());
        if (speed > .02 && speed < 2) stride = stride.lerp(new V(way.x(), 0, way.z()).unit(), .4).unit();
        pace += ((speed < .02 ? 0 : Math.min(1, speed / .13)) - pace) * .35;
        phase += Math.min(.55, speed * 1.9 + (speed > .02 ? .08 : 0));
        air += ((Math.abs(way.y()) > .1 ? 1 : 0) - air) * .4;
    }
    private void wear(int age, Canvas c) {
        int now = walker.shield > .66 ? 0 : walker.shield > .33 ? 1 : walker.shield > 0 ? 2 : 3;
        if (now > skin && age > 1 && !rig.critical) {
            wornAt = age;
            c.sound(Layer.IMPACT, "block.copper.break", 1f, .6f); if (now == 3) c.sound(Layer.IMPACT, "item.shield.break", .8f, .7f);
            for (int i = 0; i < 14; i++) c.point(Layer.BODY, Paint.textured(ParticleKind.BLOCK, now == 1 ? "exposed_copper" : "weathered_copper"), new V(jitter(c.seed(), i) * k, (1.2 + .8 * noise(c.seed(), i + 20)) * k, .3 * k));
        }
        skin = age < 2 ? 0 : now;
        int t = age - wornAt;
        if (t < 12) debris(c, 50, SKIN[Math.max(0, skin - 1)], 3, new V(0, 1.6 * k, 0), .2, .3, t, .3 * (1 - span(t, 8, 12)) + .01);
    }
    /** The right arm: three barrels that turn faster the longer they fire. */
    private void gun(Canvas c, int age, int s, V lift, V sky, Look plate, double keep, boolean empty) {
        V elbow = new V(-1.08, 1.24, .1).add(lift);
        V wish = empty ? new V(-.1, -.9, .5) : rig.look != null ? local(rig.look).mul(1 / k).sub(elbow) : aimed().sub(elbow);
        gun = gun.lerp(wish.unit(), .45).unit();
        turning += ((s < 8 ? 1.05 : 0) - turning) * (s < 8 ? .5 : .12); spin += turning;
        if (age < 11) return;
        V drop = sky.mul(1 - in(span(age, 11, 16))), at = elbow.add(drop);
        if (age == 16) fall(c, age, 11, elbow, sky);
        double kick = s < 3 ? .07 * (1 - s / 3.0) : 0;
        Quat turn = Quat.look(gun);
        rod(c, 15, IRON, new V(-1, 1.68, -.04).add(lift).add(drop), at, .2, keep);
        box(c, 16, DARK, at.add(gun.mul(.18 - kick)), new V(.36, .36, .62), turn, keep);
        box(c, 17, plate, at.add(gun.mul(.1 - kick)).add(turn.rotate(new V(-.05, .1, 0))), new V(.38, .24, .4), turn, keep);
        for (int i = 0; i < 3; i++) box(c, 18 + i, IRON, at.add(gun.mul(.82 - kick)).add(turn.rotate(VfxMath.rotate(new V(.1, 0, 0), V.FORWARD, spin + i * Math.PI * 2 / 3))), new V(.11, .11, .72), turn.mul(Quat.axis(V.FORWARD, spin)), keep);
        box(c, 21, rig.hot && age % 4 < 2 ? CORE : COPPER, at.add(gun.mul(1.02 - kick)), new V(.3, .3, .08), turn.mul(Quat.axis(V.FORWARD, spin)), keep);
        if (empty) return;
        tracer(c, 22, s, at.add(gun.mul(1.24)).mul(k), .07);
        if (s == 0) {
            c.sound(Layer.IMPACT, "item.crossbow.shoot", .3f, 1.5f + .1f * (shots % 3)); c.sound(Layer.BODY, "block.copper.hit", .35f, 1.7f);
            // Empty cases.
            c.point(Layer.DECORATION, Paint.moving(ParticleKind.WAX_ON, new V(-1, .6, -.2), .2), at.mul(k));
        }
    }
    private V aimed() { return EYE.add(local(rig.anchor.at().add(walker.aim.mul(14))).mul(1 / k)); }
    /** The left arm: the drill, and under it the nozzle of the flame. */
    private void tool(Canvas c, int age, V lift, V sky, Look plate, double keep, boolean empty) {
        V elbow = new V(1.08, 1.24, .1).add(lift);
        boolean bore = walker.working(Walker.DRILL), burn = walker.working(Walker.FLAME);
        drilling += ((bore ? 1 : 0) - drilling) * (bore ? .6 : .2);
        V wish = empty ? new V(.1, -.9, .5) : bore ? new V(-.1, .05, 1) : burn ? aimed().sub(elbow) : aimed().sub(elbow).add(new V(0, -3, 0));
        tool = tool.lerp(wish.unit(), .45).unit();
        if (age < 13) return;
        V drop = sky.mul(1 - in(span(age, 13, 18))), at = elbow.add(drop).add(new V(0, 0, .3 * drilling));
        if (age == 18) fall(c, age, 13, elbow, sky);
        Quat turn = Quat.look(tool);
        rod(c, 24, IRON, new V(1, 1.68, -.04).add(lift).add(drop), at, .2, keep);
        box(c, 25, plate, at.add(tool.mul(.2)), new V(.4, .4, .6), turn, keep);
        double large = 1 + .55 * drilling, twist = age * (bore ? 1.3 : .07);
        V root = at.add(tool.mul(.46));
        for (int i = 0; i < 3; i++) {
            double length = (.36 + i * .27) * large, width = (.38 - i * .125) * large;
            box(c, 26 + i, i == 0 ? DARK : i == 1 ? IRON : WHITE, root.add(tool.mul(length / 2)), new V(width, length, width), Quat.stand(tool).mul(Quat.axis(V.UP, twist + i * .5)), keep);
        }
        V tip = root.add(tool.mul(.9 * large)).mul(k);
        if (bore) {
            int t = Walker.WORK[Walker.DRILL] - walker.work[Walker.DRILL];
            if (t <= 1) { c.sound(Layer.IMPACT, "entity.breeze.charge", .9f, 1.3f); c.sound(Layer.IMPACT, "block.grindstone.use", 1f, 1.4f); }
            if (t % 2 == 0) c.sound(Layer.BODY, "block.copper_grate.hit", .5f, .7f + .1f * t);
            for (int i = 0; i < 6; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed() + age, i).sub(tool.mul(1.2))), tip);
            for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, new V(jitter(c.seed() + age, i), .4, -1), .15), new V(i % 2 == 0 ? .6 : -.6, .1, -.3));
        }
        // Clods of earth fly up behind while it ploughs.
        double furrow = drilling;
        if (furrow > .15) for (int i = 0; i < 6; i++) {
            double u = (age * .16 + i / 6.0) % 1;
            if (u < .32) continue;
            box(c, 80 + i, SOIL, new V((i % 2 == 0 ? .75 : -.75) * (1 + u * .8), .1 + 1.5 * u * (1 - u) * 2, .2 - 2.6 * u), new V(.24, .24, .24).mul((1 - u) * 1.5), Quat.axis(scatter(c.seed(), i), age * .5), Math.min(1, furrow * 1.4));
        }
        if (burn && !empty) flame(c, age, at.add(tool.mul(.7)).add(new V(0, -.18, 0)));
    }
    /** Lumps of fire that swell, cool and go out on their way. */
    private void flame(Canvas c, int age, V mouth) {
        int t = Walker.WORK[Walker.FLAME] - walker.work[Walker.FLAME];
        V goal = aimed().sub(mouth).unit();
        double speed = .09, reach = Walker.FLAME_REACH / k;
        for (int i = 0; i < 10; i++) {
            double u = t * speed - i * .1;
            // Not yet out of the nozzle, or just started over, which must not be seen flying back.
            if (u < 0 || (int) Math.floor(u) != (int) Math.floor(u - 2 * speed) && u > 2 * speed) continue;
            double own = u % 1; int round = i * 7 + (int) u * 31;
            V off = scatter(c.seed(), round).mul(1.15 * own);
            V at = mouth.add(goal.mul(.3 + (reach - .3) * own * (1.3 - .3 * own))).add(new V(off.x(), off.y() * .7 + .5 * own * own, off.z()));
            Look look = own < .1 ? WHITE : own < .27 ? CORE : own < .6 ? ORANGE : own < .82 ? RED : FUME;
            box(c, 60 + i, look, at, new V(.8, .62, 1.25).mul((.2 + .95 * own) * (1 - in(span(own, .8, 1.05)))), Quat.axis(scatter(c.seed(), round + 3), own * 4 + i), 1);
        }
        for (int i = 0; i < 7; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.FLAME, goal.add(scatter(c.seed() + age, i).mul(.17)), .42), mouth.add(goal.mul(.3)).mul(k));
        if (t % 5 == 0) c.sound(Layer.BODY, "item.firecharge.use", .5f, (float) (.8 + .1 * noise(c.seed(), age)));
        if (t <= 1) c.sound(Layer.IMPACT, "entity.blaze.shoot", .7f, .7f);
    }
    /** Six panes of light at the height of the arms. Whoever strikes them gets a spark back. */
    private void field(Canvas c, int age) {
        int left = walker.work[Walker.FIELD], t = Walker.WORK[Walker.FIELD] - left;
        if (left > 0) {
            if (t <= 1) { c.sound(Layer.IMPACT, "block.beacon.activate", .7f, 1.8f); c.sound(Layer.IMPACT, "entity.breeze.deflect", .7f, .8f); }
            double open = pop(span(t, 0, 5)) * Math.min(1, left / 5.0), r = 1.75 * k, spent = age - sparkedAt < 5 ? 1 - (age - sparkedAt) / 5.0 : 0;
            if (open > .05) for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + Math.PI / 6;
                V low = VfxMath.polar(r * open, a, .5 * k), next = VfxMath.polar(r * open, a + Math.PI / 3, .5 * k), rise = new V(0, 1.05 * k * open, 0), out = VfxMath.polar(1, a + Math.PI / 6, 0);
                    c.beam(42 + i, i % 2 == 0 ? CORE : PLATE, low, low.add(rise), .06);
                c.beam(86 + i, spent > 0 ? WHITE : CORE, low.add(rise), next.add(rise), .035 + .04 * spent);
                boolean struck = spent > 0 && sparkAt != null && out.dot(new V(sparkAt.x(), 0, sparkAt.z()).unit()) > .85;
                int alpha = (int) (struck ? 70 + 150 * spent : 46 + 14 * Math.sin(age * .5 + i * 2));
                c.model(34 + i, Look.sheet(alpha << 24 | (struck ? 0xFFF3D8 : AMBER)), low.lerp(next, .5).add(rise.mul(.5)), new V(r * open * .97, rise.y(), 1), Quat.look(out));
            }
        }
        if (walker.sparks != sparks) {
            if (walker.sparks > sparks && walker.spark != null) {
                sparkAt = local(walker.spark); sparkedAt = age;
                c.sound(Layer.IMPACT, "entity.breeze.deflect", .8f, 1.5f); c.sound(Layer.IMPACT, "entity.firework_rocket.blast", .5f, 1.8f);
                VfxShapes.burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, sparkAt, 12, .4);
            }
            sparks = walker.sparks;
        }
        int s = age - sparkedAt;
        if (s < 5 && sparkAt != null) {
            V from = new V(sparkAt.x(), 0, sparkAt.z()).unit().mul(1.7 * k).add(new V(0, 1.1 * k, 0));
            path(c, 54, s < 2 ? WHITE : CORE, trace(from, sparkAt, c.seed() + sparks * 5L + s / 2), .13 * (1 - s / 6.0));
        }
    }
    private void breath(Canvas c, int age, V lift, boolean empty) {
        if (age < 14) return;
        V pipe = new V(age % 2 == 0 ? -.3 : .16, 2.45, -1).add(lift).mul(k);
        if (empty || skin >= 2) { if (age % 2 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.LARGE_SMOKE, new V(0, 1, -.3), .08), pipe); }
        else if (rig.hot) c.point(Layer.BODY, Paint.moving(ParticleKind.SMALL_FLAME, new V(0, 1, -.3), .09), pipe);
        else if (age % 6 == 0) c.point(Layer.DECORATION, Paint.moving(ParticleKind.WHITE_SMOKE, new V(0, 1, -.3), .06), pipe);
        if (age % 40 == 20 && !empty) c.sound(Layer.BODY, "block.copper_bulb.turn_on", .25f, .5f);
    }

    /** The boiler goes: a ball of fire, the shock wave, and the walker in pieces. */
    @Override void burst(int t, Canvas c) {
        V at = heart(); double fade = 1 - in(span(t, 6, 15));
        blast(c, 100, 9, at, 2.1, t / 17.0, WHITE, CORE, ORANGE, RED, SOOT);
        rays(c, 112, 8, at, 5, t);
        square(c, 122, t < 4 ? CORE : PLATE, new V(0, .1, 0), Walker.BLAST * .92 * out(span(t, -1, 7)), .22 * fade, Math.PI / 4 * out(span(t, 0, 9)));
        square(c, 126, WHITE, new V(0, .14, 0), Walker.BLAST * .6 * out(span(t, 0, 6)), .12 * (1 - in(span(t, 2, 9))), 0);
        double left = 1 - in(span(t, 12, 18));
        // The pieces are the ones it was built of.
        V[] speed = {new V(.3, .5, -.12), new V(-.34, .56, .08), new V(-.2, .7, .22), new V(.16, .62, .26), new V(.02, .78, -.3), new V(-.12, .44, -.32)};
        V[] scale = {new V(.42, .34, .54), new V(.42, .34, .54), new V(.12, .12, .9), new V(.4, .9, .4), new V(.9, .7, .36), new V(.9, .6, .13)};
        Look[] look = {COPPER, SKIN[skin], IRON, DARK, COPPER, SKIN[skin]};
        for (int i = 0; i < speed.length; i++) {
            V place = at.add(new V(speed[i].x() * t, Math.max(-1.25 * k, speed[i].y() * t - .045 * t * t), speed[i].z() * t));
            c.model(130 + i, look[i], place, scale[i].mul(k * left + .01), Quat.axis(scatter(c.seed(), i), t * (.3 + .08 * i)));
        }
        // The feet stay where they were for a moment, smoking.
        for (int i = 0; i < 2; i++) {
            double side = i == 0 ? .62 : -.62;
            c.model(136 + i, DARK, new V(side, .1, .08).mul(k), new V(.4, .18, .66).mul(k * left + .01), Quat.IDENTITY);
            if (left > .1) rod(c, 138 + i, IRON, new V(side, .15, 0), new V(side * 1.15, .15 + .55 * left, -.25), .19, left);
            if (t % 3 == 0) c.point(Layer.DECORATION, Paint.moving(ParticleKind.LARGE_SMOKE, V.UP, .05), new V(side * k, .3, 0));
        }
        c.model(140, SOOT, new V(0, .03, 0), new V(3.2 * left + .01, .03, 2.8 * left + .01), Quat.axis(V.UP, .6));
        if (t == 0) {
            c.shake(12);
            c.point(Layer.IMPACT, Paint.of(ParticleKind.FLASH, 0xFFE2B0), at);
            VfxShapes.burst(c, Layer.IMPACT, ParticleKind.ELECTRIC, at, 26, .7); VfxShapes.burst(c, Layer.BODY, ParticleKind.LAVA, at, 12, .3); VfxShapes.burst(c, Layer.BODY, ParticleKind.LARGE_SMOKE, at, 16, .16);
            wave(c, Layer.IMPACT, ParticleKind.CLOUD, new V(0, .2, 0), 30, .6);
            c.sound(Layer.IMPACT, "entity.generic.explode", 1f, .7f); c.sound(Layer.IMPACT, "entity.iron_golem.death", .8f, .6f); c.sound(Layer.BODY, "block.copper_bulb.break", 1f, .5f); c.sound(Layer.BODY, "item.mace.smash_ground_heavy", .8f, .7f);
        }
        if (t == 7) c.sound(Layer.DECORATION, "block.anvil.land", .3f, 1.3f);
        if (t == 11) c.sound(Layer.DECORATION, "block.copper.fall", .8f, .6f);
    }

    /** Six rockets, each on its own way. The combat clock puts an anchor in place when one leaves the pod. */
    static final class Salvo implements Effect {
        final Anchor[] rockets;
        private final Frame stage; private final V[] last; private final int[] burst; private int done;
        Salvo(V origin, V facing, int count) { stage = Frame.facing(origin, facing, 0); rockets = new Anchor[count]; last = new V[count]; burst = new int[count]; Arrays.fill(burst, -1); }
        @Override public int duration() { return 80; }
        @Override public boolean done(int age) { return done >= rockets.length; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            done = 0;
            for (int i = 0; i < rockets.length; i++) {
                if (rockets[i] == null) { if (age > 40) done++; continue; }
                V at = stage.local(rockets[i].at()); int slot = i * 7;
                if (rockets[i].ended()) {
                    if (burst[i] < 0) burst[i] = age;
                    int t = age - burst[i];
                    if (t > 9) { done++; continue; }
                    blast(c, slot, 3, at, .75, t / 10.0, WHITE, CORE, ORANGE, FUME);
                    // It strikes as a small cross.
                    for (int n = 0; n < 2; n++) { V way = VfxMath.rotate(n == 0 ? LEFT : V.UP, V.FORWARD, .6 + i); double wide = 1.1 * out(span(t, 0, 4)); c.beam(slot + 4 + n, t < 2 ? WHITE : CORE, at.sub(way.mul(wide)), at.add(way.mul(wide)), .1 * (1 - span(t, 1, 7)) + .005); }
                    if (t == 0) {
                        VfxShapes.burst(c, Layer.IMPACT, ParticleKind.SMOKE, at, 6, .12);
                        c.soundAt(Layer.IMPACT, at, "entity.generic.explode", .35f, 1.5f + i * .08f); c.soundAt(Layer.BODY, at, "entity.firework_rocket.blast", .5f, .8f);
                    }
                    continue;
                }
                V way = last[i] == null ? new V(0, 1, .3).unit() : at.sub(last[i]).length() < .05 ? V.FORWARD : at.sub(last[i]).unit();
                if (last[i] == null) { c.soundAt(Layer.BODY, at, "entity.firework_rocket.launch", .5f, 1.3f + i * .1f); for (int n = 0; n < 4; n++) c.point(Layer.BODY, Paint.moving(ParticleKind.CLOUD, new V(0, -.3, -1).add(scatter(c.seed(), n).mul(.4)), .15), at); }
                last[i] = at;
                Quat turn = Quat.look(way).mul(Quat.axis(V.FORWARD, age * .4));
                c.model(slot, IRON, at, new V(.15, .15, .46), turn);
                c.model(slot + 1, HOT, at.add(way.mul(.27)), new V(.11, .11, .16), turn);
                c.model(slot + 2, COPPER, at.sub(way.mul(.17)), new V(.34, .04, .16), turn);
                c.beam(slot + 3, age % 2 == 0 ? CORE : ORANGE, at.sub(way.mul(.24)), at.sub(way.mul(.55 + .15 * (age % 2))), .1);
                c.point(Layer.BODY, Paint.moving(ParticleKind.SMOKE, way.mul(-1), .03), at.sub(way.mul(.5)));
            }
        }
    }
}
