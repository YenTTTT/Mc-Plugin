package com.customrpg.crown.npc;

import com.customrpg.vfx.VfxMath;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** What somebody does while nobody talks to them. Tools and sparks are drawn as an effect; a few only move their body, see {@link Actor}. */
enum Habit {
    NONE(0), HAMMER(140), WRITE(240), WIPE(160), COIN(150), MUNCH(260), SOW(200), CANDLE(200), SMOKE(180), SCALES(240), WHISPER(300),
    PECK(0), CHEER(0), SHAKE(0), FLOWER(0);

    private static final Look WOOD = Look.block("stripped_spruce_wood"), IRON = Look.block("iron_block");
    /** Ticks of one round. It is started again as long as somebody is near. */
    private final int round;
    Habit(int round) { this.round = round; }

    /** They look at their work until somebody comes close. */
    boolean busy() { return this == HAMMER || this == WRITE || this == WIPE || this == SOW; }
    /** One round of the work in front of the character, or null when there is nothing to draw. */
    Effect work(double scale) {
        if (round == 0) return null;
        return new Effect() {
            @Override public int duration() { return round; }
            @Override public double extent() { return 6; }
            @Override public void frame(int age, Canvas canvas) { draw(age, canvas, scale); }
        };
    }
    private void draw(int age, Canvas canvas, double s) {
        switch (this) {
            case HAMMER -> hammer(age, canvas);
            case WRITE -> write(age, canvas);
            case WIPE -> wipe(age, canvas);
            case COIN -> coin(age, canvas);
            case MUNCH -> munch(age, canvas, s);
            case SOW -> sow(age, canvas);
            case CANDLE -> candles(age, canvas);
            case SMOKE -> smoke(age, canvas, s);
            case SCALES -> scales(age, canvas);
            case WHISPER -> count(age, canvas);
            default -> {}
        }
    }

    /** Four blows on the table in front, then the piece goes into the water. */
    private static void hammer(int age, Canvas canvas) {
        int t = age % 24;
        boolean working = age < 96;
        double lift = !working ? .5 : t < 15 ? .06 + 1.2 * smooth(t / 15.0) : t < 19 ? 1.26 * (1 - in((t - 15) / 4.0)) : .06 * span(t, 19, 23);
        V grip = new V(-.2, 1.14, .4), along = new V(0, Math.sin(lift), Math.cos(lift)), head = grip.add(along.mul(.5));
        canvas.beam(0, WOOD, grip.sub(along.mul(.14)), head, .06);
        canvas.model(1, IRON, head, new V(.16, .28, .16), Quat.look(along));
        double heat = age < 100 ? 1 : 1 - span(age, 100, 112);
        V piece = new V(-.2, 1.04, .9);
        canvas.model(2, heat > .5 ? Look.block("shroomlight") : Look.block("iron_block").shaded(), piece, new V(.14, .06, .34), Quat.IDENTITY);
        if (working && t == 20) {
            burst(canvas, Layer.IMPACT, ParticleKind.CRIT, piece.add(new V(0, .08, 0)), 7, .22);
            canvas.point(Layer.IMPACT, Paint.of(ParticleKind.LAVA), piece.add(new V(0, .06, 0)));
            canvas.sound(Layer.IMPACT, "block.anvil.place", .16f, age < 24 ? 1.5f : 1.6f + age % 3 * .05f);
        }
        if (age == 100) canvas.sound(Layer.BODY, "block.fire.extinguish", .18f, 1.4f);
        if (age > 100 && age < 116 && age % 3 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.WHITE_SMOKE, V.UP, .05), piece);
    }
    /** A book that floats where the arms would hold it; the feather writes, dips and the page turns. */
    private static void write(int age, Canvas canvas) {
        V book = new V(0, 1.08, .52);
        Quat slope = Quat.axis(new V(1, 0, 0), -.5);
        for (int side = -1; side <= 1; side += 2) {
            Quat leaf = slope.mul(Quat.axis(V.FORWARD, side * .16));
            canvas.model(side + 1, Look.block("spruce_planks"), book.add(slope.rotate(new V(side * .15, -.025, 0))), new V(.31, .02, .4), leaf);
            canvas.model(side + 2, Look.block("white_wool"), book.add(slope.rotate(new V(side * .145, 0, 0))), new V(.28, .03, .36), leaf);
        }
        double turn = span(age, 200, 214);
        if (turn > 0 && turn < 1) canvas.model(6, Look.block("white_concrete"), book.add(slope.rotate(new V(-Math.cos(Math.PI * turn) * .14, .02 + Math.sin(Math.PI * turn) * .14, 0))),
                new V(.28, .01, .35), slope.mul(Quat.axis(V.FORWARD, -Math.PI * turn)));
        if (age == 202) canvas.sound(Layer.BODY, "item.book.page_turn", .3f, 1.1f);
        boolean dip = age >= 190 || age % 70 > 56;
        V tip = dip ? new V(-.26, .12, .02) : new V(-.22 + .12 * Math.abs(age % 14 / 7.0 - 1) , .02 + .015 * Math.abs(Math.sin(age * 1.7)), .12 - .24 * (age % 70) / 56);
        canvas.model(7, Look.item("feather"), book.add(slope.rotate(tip)).add(new V(-.07, .13, 0)), .3, Quat.axis(V.FORWARD, .25));
        if (!dip && age % 14 == 3) canvas.sound(Layer.BODY, "item.brush.brushing.generic", .05f, 1.9f);
    }
    private static void wipe(int age, Canvas canvas) {
        V mug = new V(.02, 1.12, .48);
        double a = age * .28, hold = age % 80 < 60 ? 1 : 0;
        canvas.model(0, Look.block("light_gray_stained_glass"), mug.add(new V(0, hold == 0 ? .12 : 0, 0)), new V(.17, .22, .17), Quat.axis(V.UP, age * .05));
        canvas.model(1, Look.block("white_wool"), mug.add(new V(Math.cos(a) * .12 * hold - (1 - hold) * .25, -.02, .03 + Math.sin(a) * .06)), new V(.16, .1, .07), Quat.axis(V.UP, a * .2));
        if (hold == 1 && age % 22 == 0) canvas.sound(Layer.BODY, "block.wool.step", .08f, 1.6f);
        if (age % 80 == 62) canvas.point(Layer.BODY, Paint.of(ParticleKind.WAX_ON), mug.add(new V(0, .2, 0)));
    }
    private static void coin(int age, Canvas canvas) {
        double t = span(age % 75, 10, 34);
        V at = new V(-.3, 1.05 + 4 * t * (1 - t) * .8, .45);
        canvas.model(0, Look.block("gold_block"), at, new V(.14, .14, .025), t > 0 && t < 1 ? Quat.axis(new V(1, 0, 0), t * Math.PI * 7) : Quat.axis(new V(1, 0, 0), Math.PI / 2));
        if (age % 75 == 10) canvas.sound(Layer.BODY, "block.amethyst_block.chime", .25f, 1.9f);
        if (age % 75 == 34) canvas.sound(Layer.BODY, "block.chain.hit", .12f, 1.9f);
    }
    /** Second breakfast. */
    private static void munch(int age, Canvas canvas, double s) {
        if (age >= 90) return;
        V bread = new V(0, 1.42 + .05 * Math.sin(age * .8), .5).mul(s);
        double left = 1 - .25 * (age / 24);
        if (left > 0) canvas.model(0, Look.item("bread"), bread, .42 * s * (.5 + left / 2), Quat.axis(new V(1, 0, 0), -.4));
        if (age % 8 == 4 && age < 76) {
            canvas.sound(Layer.BODY, "entity.generic.eat", .22f, 1.2f);
            for (int i = 0; i < 2; i++) canvas.point(Layer.BODY, Paint.textured(ParticleKind.ITEM, "bread"), bread.add(new V((i - .5) * .15, 0, .05)));
        }
        if (age == 86) canvas.sound(Layer.BODY, "entity.player.burp", .2f, 1.5f);
    }
    /** Two small hens hop after the grain he throws. */
    private static void sow(int age, Canvas canvas) {
        int t = age % 100;
        if (t == 6 || t == 10) {
            canvas.sound(Layer.BODY, "item.crop.plant", .3f, 1.5f);
            for (int i = 0; i < 4; i++) canvas.point(Layer.BODY, Paint.textured(ParticleKind.ITEM, "wheat_seeds"), new V((i - 1.5) * .2, .75, .75));
        }
        for (int hen = 0; hen < 2; hen++) {
            double way = smooth(span(t, 14 + hen * 9, 40 + hen * 9)) - smooth(span(t, 76 + hen * 5, 98)), hop = way > 0 && way < 1 ? Math.abs(Math.sin(t * .7)) * .12 : 0;
            V from = new V(hen == 0 ? 1.7 : -1.5, 0, 1.5), to = new V(hen == 0 ? .35 : -.3, 0, 1.15), at = from.lerp(to, way).add(new V(0, hop, 0));
            Quat facing = Quat.look(t < 76 ? to.sub(from) : from.sub(to));
            double peck = way >= 1 ? Math.max(0, Math.sin(t * .55 + hen * 2)) * .9 : 0;
            V head = at.add(facing.rotate(new V(0, .42 - .2 * peck, .16 + .08 * peck)));
            canvas.model(hen * 5, Look.block("white_wool"), at.add(new V(0, .22, 0)), new V(.22, .2, .3), facing);
            canvas.model(hen * 5 + 1, Look.block("white_concrete"), head, new V(.13, .16, .12), facing);
            canvas.model(hen * 5 + 2, Look.block("orange_concrete"), head.add(facing.rotate(new V(0, 0, .09))), new V(.09, .05, .07), facing);
            canvas.model(hen * 5 + 3, Look.block("red_concrete"), head.add(facing.rotate(new V(0, -.06, .07))), new V(.05, .06, .04), facing);
            canvas.model(hen * 5 + 4, Look.block("orange_concrete"), at.add(new V(0, .06, 0)), new V(.12, .12, .04), facing);
            if (t == 52 + hen * 14) canvas.soundAt(Layer.BODY, at, "entity.chicken.ambient", .25f, 1.3f + hen * .2f);
        }
    }
    /** Five candles around the dead, and what rises from them. */
    private static void candles(int age, Canvas canvas) {
        for (int i = 0; i < 5; i++) {
            V at = VfxMath.polar(1.05, Math.PI * 2 * i / 5 + .63, 0);
            canvas.model(i, Look.block("cyan_candle[candles=" + (i % 3 + 1) + ",lit=true]"), at.add(new V(0, .5, 0)), 1);
            if ((age + i * 8) % 40 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.SOUL_FLAME, V.UP, .02), at.add(new V(0, .5, 0)));
        }
        if (age % 50 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .04), VfxMath.polar(.6, age * .37, .3));
    }
    private static void smoke(int age, Canvas canvas, double s) {
        V mouth = new V(0, 1.62, .55).mul(s);
        if (age % 60 < 8 && age % 2 == 0) for (int side = -1; side <= 1; side += 2)
            canvas.point(Layer.BODY, Paint.moving(ParticleKind.SMOKE, new V(side * .15, .25, 1), .06), mouth.add(new V(side * .1, 0, 0)));
        if (age >= 120 && age < 130) canvas.point(Layer.BODY, Paint.moving(ParticleKind.SMALL_FLAME, new V(0, .1, 1), .05), mouth);
        if (age == 120) canvas.sound(Layer.BODY, "block.fire.ambient", .4f, .7f);
    }
    /** Weighs what was said. */
    private static void scales(int age, Canvas canvas) {
        double tilt = .22 * Math.sin(Math.PI * 2 * age / 240) + .06 * Math.sin(Math.PI * 2 * age / 40);
        V middle = new V(0, 1.35, 1.25), arm = new V(Math.cos(tilt), Math.sin(tilt), 0).mul(.75);
        canvas.beam(0, Look.block("gold_block"), middle.sub(arm), middle.add(arm), .06);
        canvas.model(1, Look.block("gold_block"), middle.add(new V(0, .12, 0)), new V(.1, .28, .1), Quat.axis(V.UP, .78));
        for (int side = -1; side <= 1; side += 2) {
            V end = middle.add(arm.mul(side)), plate = end.sub(new V(0, .5, 0));
            canvas.model(3 + side, Look.block("iron_chain"), plate.lerp(end, .5), new V(.5, .5, .5), Quat.IDENTITY);
            canvas.model(7 + side, Look.block("gold_block"), plate, new V(.42, .04, .42), Quat.axis(V.UP, .4));
        }
        canvas.model(10, Look.block("white_wool"), middle.sub(arm).sub(new V(0, .38, 0)), new V(.18, .06, .08), Quat.axis(V.UP, age * .01));
        if (age == 60 || age == 180) canvas.sound(Layer.BODY, "block.chain.step", .15f, 1.5f);
    }
    /** Somebody counts to twelve in the empty hall. The thirteenth place stays a question. */
    private static void count(int age, Canvas canvas) {
        String numbers = "一二三四五六七八九十";
        for (int i = 0; i < 13; i++) {
            double shown = span(age, i * 15, i * 15 + 8) * (1 - span(age, 250, 290));
            if (shown <= 0) continue;
            double angle = Math.PI * 2 * i / 13 + .2;
            V at = VfxMath.polar(1.3, angle, 1.1 + .06 * Math.sin(age * .08 + i));
            String text = i == 12 ? "？" : i < 10 ? numbers.substring(i, i + 1) : "十" + numbers.charAt(i - 10);
            canvas.model(i, Look.glyph(text, (int) (shown * 200) << 24 | (i == 12 ? 0x5FD3D3 : 0xB8BCC6)), at, .42, Quat.look(VfxMath.polar(1, angle, 0)));
            if (age == i * 15) canvas.soundAt(Layer.BODY, at, "block.amethyst_block.chime", .16f, i == 12 ? .5f : .9f);
        }
    }
}
