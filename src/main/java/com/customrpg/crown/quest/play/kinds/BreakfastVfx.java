package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayVfx;
import com.customrpg.crown.quest.play.Scope.Draw;
import com.customrpg.crown.quest.play.kinds.Breakfast.Cake;
import com.customrpg.crown.quest.play.kinds.Breakfast.Plate;
import com.customrpg.crown.quest.play.kinds.Breakfast.Pot;
import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.Location;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

import static com.customrpg.vfx.VfxShapes.*;

/** A stove, a table, pancakes with butter, and a helmet that nobody has ever worn. */
final class BreakfastVfx {
    /** Ticks the helmet flies. After the lid is off: when they begin to eat, and when the empty thing rises. */
    static final int SERVED = 46, EAT = 40, RISE = 112;
    private static final double TOP = .86, BIG = 1.15, PAN = 1.06;
    private static final V SIDE = new V(1, 0, 0);
    private static final Look CAKE = Look.block("yellow_terracotta").shaded(), RIM = Look.block("birch_planks").shaded(), BUTTER = Look.block("yellow_wool"), CHINA = Look.block("quartz_block").shaded(),
            BRICK = Look.block("bricks").shaded(), IRON = Look.block("iron_block").shaded(), DARK = Look.block("polished_blackstone").shaded(), GILT = Look.block("gold_block").shaded(), WOOD = Look.block("spruce_planks").shaded(), CLOTH = Look.block("white_wool").shaded(),
            BROTH = Look.block("orange_terracotta"), NIGHT = Look.block("black_concrete").shaded(), CARROT = Look.block("orange_concrete"), LEEK = Look.block("lime_concrete");
    private BreakfastVfx() {}

    /** 2 slots. Something round and flat. @param at its middle */
    private static void disc(Canvas canvas, int slot, Look look, V at, double wide, double thick, Quat turn) {
        for (int i = 0; i < 2; i++) canvas.model(slot + i, look, at, new V(wide * .84, thick * (1 - .06 * i), wide * .84), turn.mul(Quat.axis(V.UP, i * Math.PI / 4)));
    }
    /** 3 slots. Golden on top, pale at the edge. */
    private static void pancake(Canvas canvas, int slot, V at, double wide, double thick, Quat turn) {
        disc(canvas, slot, CAKE, at, wide, thick, turn);
        canvas.model(slot + 2, RIM, at, new V(wide * .9, thick * .5, wide * .9), turn.mul(Quat.axis(V.UP, Math.PI / 8)));
    }

    /** @param swing age at which the pan is swung */
    static Draw stove(IntSupplier swing) {
        return (age, canvas) -> {
            canvas.model(0, BRICK, new V(0, .45, .15), new V(.9, .9, 1.9), Quat.IDENTITY);
            canvas.model(1, Look.block("smoker[facing=east,lit=true]"), new V(.06, .42, -.3), new V(.84, .8, .84), Quat.IDENTITY);
            canvas.model(2, DARK, new V(0, .93, .15), new V(1, .07, 2), Quat.IDENTITY);
            canvas.model(3, BRICK, new V(-.1, 1.5, .82), new V(.42, 1.2, .42), Quat.IDENTITY);
            canvas.model(4, DARK, new V(-.1, 2.12, .82), new V(.52, .1, .52), Quat.IDENTITY);
            // Down, then up with a jerk, and back.
            int since = age - swing.getAsInt();
            double dip = swell(span(since, 0, Breakfast.SWING)), flip = since < Breakfast.SWING ? 0 : 1 - out(span(since, Breakfast.SWING, Breakfast.SWING + 14));
            Quat tilt = Quat.axis(V.FORWARD, -.35 * dip + .75 * flip);
            V pan = new V(.05, PAN - .02 + .3 * flip - .04 * dip, -.3);
            disc(canvas, 5, DARK, pan, .85, .09, tilt);
            canvas.beam(7, DARK, pan.add(tilt.rotate(new V(-.38, .02, 0))), pan.add(tilt.rotate(new V(-.95, .08, 0))), .09);
            if (since < 0 || since > 26) pancake(canvas, 8, pan.add(new V(0, .06, 0)), .6 * (since < 0 ? 1 : pop(span(since, 26, 36))), .06, Quat.IDENTITY);
            if (age % 8 == 0) canvas.point(Layer.DECORATION, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .06), new V(-.1, 2.3, .82));
            if (age % 40 == 0) canvas.soundAt(Layer.DECORATION, pan, "block.furnace.fire_crackle", .5f, 1.3f);
        };
    }
    static Draw table() {
        return (age, canvas) -> {
            disc(canvas, 0, WOOD, new V(0, .76, 0), 1.7, .1, Quat.IDENTITY);
            canvas.model(2, WOOD, new V(0, .38, 0), new V(.26, .72, .26), Quat.IDENTITY);
            canvas.model(3, WOOD, new V(0, .05, 0), new V(.8, .1, .8), Quat.axis(V.UP, .4));
            canvas.model(4, CLOTH, new V(0, .825, 0), new V(1.04, .03, 1.04), Quat.axis(V.UP, Math.PI / 8));
        };
    }

    /** Where it comes down stands on the ground from the beginning, and a second ring closes until it does. */
    static Draw cake(Cake cake, V stove) {
        V from = stove.sub(cake.spot).add(new V(.05, PAN + .1, -.3));
        return (age, canvas) -> {
            double t = age / (double) cake.flight;
            Quat spin = Quat.axis(new V(.3, 0, 1), age * .34);
            if (t < 1) {
                V end = new V(0, 1.1, 0), up = new V(0, cake.high * 1.33, 0);
                pancake(canvas, 0, VfxMath.bezier(from, from.add(up), end.add(up), end, t), .8 + .5 * swell(Math.min(1, t * 1.2)), .15, spin);
                PlayVfx.dial(canvas, 4, new V(0, 0, 0), 1.45 * pop(span(age, 0, 8)), t, age);
                double close = 1.6 + 2.6 * (1 - t);
                for (int i = 0; i < 12; i++) canvas.model(20 + i, PlayVfx.SHINE, VfxMath.polar(close, Math.PI / 6 * i, .05), new V(close * .53, .05, .1), Quat.axis(V.UP, Math.PI / 6 * i));
                return;
            }
            // Nobody there. It slaps down, trembles, and waits for the hen.
            double fallen = age - cake.flight, down = in(span(fallen, 0, 5)), slap = 1 + .35 * Math.exp(-Math.max(0, fallen - 5) * .25) * Math.cos((fallen - 5) * .9), left = Math.max(0, cake.left);
            if (left < .02) return;
            double wide = 1.05 * (down < 1 ? 1 : slap) * Math.sqrt(left);
            pancake(canvas, 0, new V(0, 1.1 - 1.05 * down, 0), wide, .1, down < 1 ? spin.slerp(Quat.IDENTITY, down) : Quat.axis(V.UP, cake.flight));
            if (left > .3) canvas.model(3, BUTTER, new V(.1, 1.18 - 1.05 * down, .05), new V(.2, .1, .2), Quat.axis(V.UP, .5));
            if (age - cake.flight == 5) burst(canvas, Layer.IMPACT, ParticleKind.POOF, new V(0, .1, 0), 6, .1);
        };
    }

    /**
     * Held out in front, low enough to see over it. It runs ahead a little, because what is drawn arrives late.
     * @param held whether the owner is there; @param now age of the stage
     */
    static Draw plate(Plate plate, V middle, BooleanSupplier held, IntSupplier now) {
        return (age, canvas) -> {
            if (!held.getAsBoolean()) return;
            Location at = plate.owner.getLocation();
            double yaw = Math.toRadians(at.getYaw());
            V front = new V(-Math.sin(yaw), 0, Math.cos(yaw));
            V hand = new V(at.getX(), at.getY(), at.getZ()).sub(middle).add(plate.pace.mul(2.5)).add(front.mul(.78)).add(new V(0, plate.owner.isSneaking() ? .6 : .82, 0));
            Quat turn = Quat.axis(V.UP, -yaw);
            disc(canvas, 0, CHINA, hand, .7, .05, turn);
            int shown = Math.min(9, plate.cakes), since = now.getAsInt() - plate.last;
            double hit = 1 - out(span(since, 0, 12)), thick = .075;
            for (int i = 0; i < shown; i++) {
                double high = i + 1;
                boolean top = i == shown - 1;
                // Tall ones lag behind whoever runs, and sway a little when they stand.
                V lean = plate.pace.mul(-.045 * high * high).add(front.cross(V.UP).mul(.004 * high * high * Math.sin(age * .15)));
                V spot = hand.add(new V(jitter(3, i) * .035, .03 + thick * (i + .5) * (1 - .3 * hit) + (top ? .18 * hit : 0), jitter(4, i) * .035)).add(lean);
                pancake(canvas, 2 + i * 3, spot, .56 * (1 + (top ? .25 : .08) * hit), thick * .92, turn.mul(Quat.axis(V.UP, i * 1.3)));
                if (top) canvas.model(30, BUTTER, spot.add(new V(0, .07, 0)), new V(.13, .07, .13), turn.mul(Quat.axis(V.UP, .5)));
            }
        };
    }
    /** Right on the plate. */
    record Butter() implements Effect {
        @Override public int duration() { return 18; }
        @Override public void frame(int age, Canvas canvas) {
            if (age == 0) burst(canvas, Layer.IMPACT, ParticleKind.WAX_ON, new V(0, 1.1, 0), 8, .5);
            debris(canvas, 0, BUTTER, 5, new V(0, 1.1, 0), .13, .24, age, .1);
        }
    }

    // ---- the soup

    private record Piece(Look look, V at, V size) {}
    /** Upright, open at the bottom, looking along +z, with holes where the eyes would be. */
    private static final Piece[] HELMET = {
            new Piece(IRON, new V(0, .36, -.29), new V(.64, .72, .06)), new Piece(IRON, new V(-.29, .36, 0), new V(.06, .72, .58)), new Piece(IRON, new V(.29, .36, 0), new V(.06, .72, .58)),
            new Piece(IRON, new V(0, .16, .29), new V(.64, .32, .06)), new Piece(IRON, new V(0, .655, .29), new V(.64, .13, .06)), new Piece(GILT, new V(0, .38, .315), new V(.09, .66, .05)),
            new Piece(IRON, new V(0, .75, 0), new V(.54, .08, .54)), new Piece(GILT, new V(0, .84, -.02), new V(.08, .12, .56)), new Piece(GILT, new V(0, .6, .31), new V(.6, .05, .05))};
    /** 3 slots from 36. Black inside, so the holes are holes. */
    private static final Piece[] LINING = {new Piece(NIGHT, new V(0, .4, -.25), new V(.5, .6, .03)), new Piece(NIGHT, new V(-.25, .4, 0), new V(.03, .6, .5)), new Piece(NIGHT, new V(.25, .4, 0), new V(.03, .6, .5))};
    private static final V HEART = new V(0, .38, 0);

    /** Served through the air, opened, eaten, and then it hangs there and looks at everybody with nothing. @param stove from the table */
    static Draw helmet(Pot pot, V stove) {
        V from = stove.add(new V(.05, PAN + .4, -.3)), stands = new V(0, TOP + .46 * BIG, 0);
        return (age, canvas) -> {
            double t = span(age, 0, SERVED);
            int since = pot.opened < 0 ? -1 : age - pot.opened;
            double up = smooth(span(since, RISE, RISE + 40)), about = smooth(span(since, RISE + 30, RISE + 180));
            double jolt = since < 0 ? .16 * swell(span(age, SERVED, SERVED + 10)) : 0;
            V arc = new V(0, 12, 0), at = t < 1 ? VfxMath.bezier(from, from.add(arc), stands.add(arc), stands, t) : stands.add(new V(0, jolt + .72 * up + .04 * Math.sin(age * .08) * up, 0));
            // Opening upwards as a bowl. Afterwards it turns over, looks at the mayor, and then slowly at whoever opened it.
            Quat turn = Quat.axis(V.UP, -Math.PI / 2 + (pot.turn + Math.PI * 2.5) * about).mul(Quat.axis(SIDE, Math.PI * (1 - up))).mul(Quat.axis(V.FORWARD, t < 1 ? .3 * Math.sin(age * .5) : 0));
            build(canvas, 0, HELMET, at, turn);
            build(canvas, 36, LINING, at, turn);
            if (age == SERVED) {
                burst(canvas, Layer.IMPACT, ParticleKind.POOF, new V(0, TOP, 0), 8, .14);
                canvas.sound(Layer.IMPACT, "block.anvil.land", .3f, 1.5f); canvas.sound(Layer.IMPACT, "item.bucket.empty", .8f, 1.2f);
            }
            if (age >= SERVED && age < SERVED + 16) debris(canvas, 30, BROTH, 6, new V(0, TOP + .9, 0), .12, .26, age - SERVED, .12);
            if (up < .02) soup(canvas, at, turn, since);
            plugs(canvas, at, turn, since);
            lid(canvas, at, turn, since);
            if (age > SERVED && since < 0) PlayVfx.arrow(canvas, 24, new V(0, TOP + 1.35, 0), .7, age);
            steam(canvas, at, turn, age, since, up);
        };
    }
    private static void build(Canvas canvas, int slot, Piece[] pieces, V at, Quat turn) {
        for (int i = 0; i < pieces.length; i++) canvas.model(slot + i, pieces[i].look, at.add(turn.rotate(pieces[i].at.sub(HEART).mul(BIG))), pieces[i].size.mul(BIG), turn);
    }
    /** 10 to 14. It sinks spoon by spoon. */
    private static void soup(Canvas canvas, V at, Quat turn, int since) {
        double level = 1 - smooth(span(since, EAT, RISE - 14));
        if (level < .03) return;
        double deep = .06 + .5 * (1 - level);
        V surface = at.add(turn.rotate(new V(0, deep, 0).sub(HEART).mul(BIG)));
        canvas.model(10, BROTH, surface, new V(.52, .04, .52).mul(BIG), turn);
        for (int i = 0; i < 4; i++) canvas.model(11 + i, i % 2 == 0 ? CARROT : LEEK, surface.add(VfxMath.polar(.17 * BIG, i * 1.7, .03)), new V(.11, .06, .11), Quat.axis(V.UP, i));
    }
    /** 21 and 22. Somebody has thought of the eyes. The carrots drop out when it is lifted. */
    private static void plugs(Canvas canvas, V at, Quat turn, int since) {
        double t = span(since, RISE - 10, RISE + 6);
        if (t >= 1) return;
        for (int i = 0; i < 2; i++) {
            V out = turn.rotate(new V(i == 0 ? -.15 : .15, .455, .33).sub(HEART).mul(BIG)), away = turn.rotate(new V(0, 0, 1));
            canvas.model(21 + i, CARROT, at.add(out).add(away.mul(.5 * t)).sub(new V(0, .9 * in(t), 0)), new V(.2, .24, .24).mul(BIG), turn.mul(Quat.axis(SIDE, t * 5)));
        }
    }
    /** 16 to 19. */
    private static void lid(Canvas canvas, V at, Quat turn, int since) {
        V closed = at.add(turn.rotate(HEART.mul(-BIG)));
        double t = span(since, 0, 14), ring = since < 14 ? 0 : .22 * Math.exp(-(since - 14) * .12) * Math.sin((since - 14) * .9);
        // Off it goes, over the edge of the table and into the grass.
        V lies = new V(.9, .05, 1.1), spot = since < 0 ? closed.add(turn.rotate(new V(0, -.04, 0))) : VfxMath.bezier(closed, closed.add(new V(.2, 1.3, .2)), lies.add(new V(0, 1.6, 0)), lies, t);
        Quat tilt = since < 0 ? Quat.IDENTITY : Quat.axis(SIDE, t < 1 ? t * Math.PI * 2 : ring);
        disc(canvas, 16, DARK, spot, .86, .07, tilt);
        canvas.model(18, GILT, spot.add(tilt.rotate(new V(0, .08, 0))), new V(.14, .12, .14), tilt);
        if (since == 14) canvas.soundAt(Layer.BODY, lies, "block.copper.place", .7f, 1.6f);
    }
    private static void steam(Canvas canvas, V at, Quat turn, int age, int since, double up) {
        if (since >= 0 && since < 12 && since % 2 == 0) for (int i = 0; i < 3; i++) canvas.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .13), at.add(new V(jitter(age, i) * .3, .5, jitter(age, i + 5) * .3)));
        else if (since >= 12 && since < RISE && age % 6 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .06), at.add(new V(jitter(age, 1) * .25, .5, jitter(age, 2) * .25)));
        // The last warmth leaves through the eyes.
        if (up >= 1 && age % 16 == 0) for (int i = -1; i <= 1; i += 2) canvas.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, turn.rotate(new V(0, .5, 1)).unit(), .035), at.add(turn.rotate(new V(.15 * i, .05, .36).mul(BIG))));
    }
}
