package com.customrpg.crown.quest.play.kinds;

import com.customrpg.crown.quest.play.PlayVfx;
import com.customrpg.crown.quest.play.Scope.Draw;
import com.customrpg.crown.quest.play.kinds.Thrones.Throne;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.crown.CrownVfx.star;
import static com.customrpg.crown.quest.play.kinds.Thrones.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Kings of light, a star with thirteen points on the floor, and three heavy rings of stone over the way down. */
final class ThronesVfx {
    /** Ticks after somebody has knelt: the star is closed, the kings bow, the rings turn, the first one sinks, the way is open. */
    static final int CLOSED = 34, BOW = 100, TURN = 124, SINK = 172, APART = 10, OPEN = 196;
    private static final int COLD = 0x5FD3D3, WARM = 0xFFE9A8, SLOTS = 19;
    private static final Look GOLDEN = Look.block("ochre_froglight"), TEAL = Look.block("verdant_froglight"), CROWN = Look.block("gold_block"), DARK = Look.block("polished_deepslate").shaded(), DEEP = Look.block("chiseled_deepslate").shaded();
    private enum Trait { SHOULDERS, EARS, TUFTS, HORNS, WINGS, BEARD, EYES }
    /** @param glass colour of its light; @param stone what its lock on the seal is made of; @param size, broad its build */
    private record King(String glass, String stone, double size, double broad, Trait trait) {}
    private static final List<King> KINGS = List.of(new King("light_blue", "blue_concrete", 1.05, 1, Trait.SHOULDERS), new King("lime", "moss_block", 1.15, .85, Trait.EARS), new King("orange", "red_sandstone", 1.25, 1.3, Trait.SHOULDERS),
            new King("cyan", "waxed_cut_copper", .82, 1.35, Trait.BEARD), new King("light_gray", "mud_bricks", 1.08, .8, Trait.EYES), new King("red", "nether_bricks", 1.25, 1, Trait.HORNS), new King("white", "smooth_quartz", 1.2, .9, Trait.WINGS),
            new King("pink", "red_nether_bricks", 1.3, 1.1, Trait.HORNS), new King("brown", "stripped_jungle_log", 1.15, 1.1, Trait.TUFTS), new King("purple", "purpur_block", 1.08, .8, Trait.EARS), new King("yellow", "hay_block", .7, 1.1, Trait.TUFTS), new King("gray", "polished_tuff", 1.35, 1.5, Trait.EYES));
    private static final double POINT = 15.2, VALLEY = 9.2, INNER = 7.9, DAIS = 1, SEAT = 17.35, GREAT = 1.45;
    private ThronesVfx() {}

    /** When the light that runs around from the gap reaches a throne. */
    static int rises(int number) { return CLOSED + 8 + 7 * Math.min(number, SEATS - number); }

    static Draw kings(List<Throne> thrones, Thrones scene) {
        return (age, canvas) -> {
            int since = scene.knelt < 0 ? -1 : age - scene.knelt;
            for (int i = 0; i < thrones.size(); i++) {
                Throne throne = thrones.get(i);
                int slot = i * SLOTS;
                if (throne.spoken != -1) {
                    int spoken = age - throne.spoken;
                    spike(canvas, slot, throne.number, spoken - 14, GOLDEN, since);
                    king(canvas, slot + 3, throne, spoken, since, age);
                } else if (throne.near) throne.hold.draw(canvas, slot, seat(throne.number, 14.4, .02), age);
                else star(canvas, slot, seat(throne.number, 14.4, .9 + .08 * Math.sin(age * .1 + i)), .55, age * .05, PlayVfx.SHINE);
            }
        };
    }
    /** 3 slots. One point of the star: two edges that run from the throne to its neighbours, and a ray to the middle. */
    private static void spike(Canvas canvas, int slot, int number, int age, Look look, int since) {
        double run = smooth(span(age, 0, 26));
        if (run <= 0) return;
        double width = .27 + .25 * (since < 0 ? 0 : swell(span(since, rises(number) - 8, rises(number) + 14)));
        V tip = seat(number, POINT, .07);
        for (int side = 0; side < 2; side++) canvas.beam(slot + side, look, tip, tip.lerp(seat(number + side - .5, VALLEY, .07), run), width);
        canvas.beam(slot + 2, look, tip, tip.lerp(seat(number, INNER, .07), run), width * .6);
        if (run < 1 && age % 2 == 0) canvas.point(Layer.BODY, Paint.of(ParticleKind.END_ROD), tip.lerp(seat(number, INNER, .2), run));
    }
    /** 14 slots. It comes out of the seat as light, speaks, and lowers its head. In the end it stands up and bows to the gap. */
    private static void king(Canvas canvas, int slot, Throne throne, int spoken, int since, int age) {
        King king = KINGS.get(throne.number - 1);
        double size = GREAT * king.size, shown = out(span(spoken, 0, 16)), up = since < 0 ? 0 : smooth(span(since, rises(throne.number), rises(throne.number) + 18)), bow = since < 0 ? 0 : smooth(span(since, BOW, BOW + 22));
        double nod = .45 * smooth(span(spoken, 74, 96)) * (1 - up) + .05 * Math.sin(age * .07 + throne.number), lean = .95 * bow + .12 * smooth(span(spoken, 74, 96)) * (1 - up);
        V feet = seat(throne.number, SEAT, DAIS), gap = seat(0, POINT, DAIS);
        double middle = Math.atan2(-feet.x(), -feet.z()), aside = Math.atan2(gap.x() - feet.x(), gap.z() - feet.z()), turn = Math.IEEEremainder(aside - middle, Math.PI * 2) * smooth(span(since, BOW - 14, BOW + 4)) * (since < 0 ? 0 : 1);
        var body = new Body(canvas, feet, Quat.axis(V.UP, middle + turn), size, king.broad, shown);
        Look light = Look.block("ochre_froglight"), veil = Look.block(king.glass + "_stained_glass");
        // Sitting: hips on the seat behind, shins before it. Standing: straight above the feet.
        V hip = new V(0, .62 / size * (1 - up) + .84 * up, -.95 / size * (1 - up)), foot = new V(0, 0, -.38 / size * (1 - up)), knee = new V(0, .56 / size * (1 - up) + .42 * up, -.36 / size * (1 - up) + .03 * up);
        V spine = new V(0, Math.cos(lean), Math.sin(lean)), neck = hip.add(spine.mul(.66)), head = neck.add(new V(0, Math.cos(lean + nod), Math.sin(lean + nod)).mul(.27));
        Quat bent = Quat.axis(new V(1, 0, 0), lean), bowed = Quat.axis(new V(1, 0, 0), lean + nod);
        body.box(slot, light, hip.add(spine.mul(.33)), new V(.46, .7, .24), bent);
        body.box(slot + 1, veil, hip.add(spine.mul(.26)), new V(.64, .96, .42), bent);
        body.box(slot + 2, light, head, new V(.36, .38, .36), bowed);
        body.box(slot + 3, CROWN, head.add(bowed.rotate(new V(0, .24, 0))), new V(.42, .13, .42), bowed);
        for (int side = -1; side <= 1; side += 2) {
            int leg = slot + 4 + (side + 1) / 2 * 3;
            body.limb(leg, light, hip.add(new V(.15 * side, 0, 0)), knee.add(new V(.16 * side, 0, 0)), .2);
            body.limb(leg + 1, light, knee.add(new V(.16 * side, 0, 0)), foot.add(new V(.16 * side, 0, 0)), .17);
            V hand = side > 0 ? knee.add(new V(.2, .12, 0)).lerp(neck.add(spine.mul(-.25)).add(new V(-.04, 0, .24)), Math.max(up, 0)) : knee.add(new V(-.2, .12, 0)).lerp(hip.add(new V(-.38, -.08, .06)), up);
            body.limb(leg + 2, light, neck.add(new V(.33 * side, -.08, 0)), hand, .15);
        }
        trait(body, slot + 10, king, light, veil, neck, head, bowed, side -> bent.rotate(new V(.36 * side, .02, 0)), age);
        // The name of the ancestor stays over the seat, for everybody to read.
        double read = span(spoken, 10, 30) * (1 - .55 * span(spoken, 200, 260));
        canvas.model(slot + 12, Look.glyph(throne.ancestor, (int) (255 * read) << 24 | WARM), seat(throne.number, 17.3, 6.7), 1.05, Quat.axis(V.UP, middle));
        if (spoken < 16 && spoken % 2 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.END_ROD, V.UP, .06), feet.add(new V(jitter(3, spoken) * .5, .4, jitter(4, spoken) * .5)));
    }
    private interface Beside { V at(int side); }
    /** 2 slots. What one recognizes a people by. */
    private static void trait(Body body, int slot, King king, Look light, Look veil, V neck, V head, Quat bowed, Beside shoulder, int age) {
        for (int side = -1; side <= 1; side += 2) {
            int own = slot + (side + 1) / 2;
            V ear = head.add(bowed.rotate(new V(.19 * side, .02, 0)));
            switch (king.trait) {
                case SHOULDERS -> body.box(own, CROWN, neck.add(shoulder.at(side)), new V(.2, .14, .36), bowed);
                case EARS -> body.limb(own, light, ear, ear.add(bowed.rotate(new V(.26 * side, .12, -.1))), .07);
                case TUFTS -> body.limb(own, veil, head.add(bowed.rotate(new V(.13 * side, .18, 0))), head.add(bowed.rotate(new V(.2 * side, .42, 0))), .11);
                case HORNS -> body.limb(own, Look.block("bone_block"), head.add(bowed.rotate(new V(.15 * side, .2, 0))), head.add(bowed.rotate(new V(.34 * side, .56, -.12))), .09);
                case WINGS -> body.box(own, Look.block("white_stained_glass"), neck.add(new V(.62 * side, .1, -.3)), new V(.95, 1.25, .05), Quat.axis(V.FORWARD, (-.5 + .06 * Math.sin(age * .06)) * side).mul(Quat.axis(V.UP, .35 * side)));
                case BEARD -> body.box(own, Look.block("smooth_quartz"), head.add(bowed.rotate(new V(.06 * side, -.24, .16))), new V(.14, .34, .1), bowed);
                case EYES -> body.box(own, Look.block("sea_lantern"), head.add(bowed.rotate(new V(.08 * side, .02, .18))), new V(.07, .05, .03), bowed);
            }
        }
    }
    /** Places on a figure: +y up, +z where it looks. */
    private record Body(Canvas canvas, V feet, Quat turn, double size, double broad, double shown) {
        V at(V place) { return feet.add(turn.rotate(new V(place.x() * broad, place.y(), place.z()).mul(size))); }
        void box(int slot, Look look, V place, V scale, Quat bent) { if (shown > .02) canvas.model(slot, look, at(place), new V(scale.x() * broad * shown, scale.y(), scale.z() * shown).mul(size), turn.mul(bent)); }
        void limb(int slot, Look look, V from, V to, double width) { if (shown > .02) canvas.beam(slot, look, at(from), at(to), width * size * shown); }
    }

    /** Thirteen locks, one of them without a people, around two more rings. Lit locks belong to kings who have spoken. */
    static Draw seal(List<Throne> thrones, Thrones scene) {
        return (age, canvas) -> {
            int since = scene.knelt < 0 ? -1 : age - scene.knelt;
            for (int i = 0; i < SEATS; i++) {
                boolean open = i > 0 && thrones.get(i - 1).spoken != -1 && age - thrones.get(i - 1).spoken > 36;
                stone(canvas, i, i == 0 ? since > CLOSED ? TEAL : DEEP : open ? Look.block(KINGS.get(i - 1).stone) : DARK, i, SEATS, 5.5, 1.7, since, 0, 1);
            }
            for (int i = 0; i < 9; i++) stone(canvas, 13 + i, i % 2 == 0 ? DARK : DEEP, i, 9, 3.6, 1.6, since, 1, -1.6);
            for (int i = 0; i < 6; i++) stone(canvas, 22 + i, DARK, i, 6, 1.75, 1.5, since, 2, 2.4);
            if (since < 0) { if (thrones.stream().allMatch(throne -> throne.spoken != -1)) kneel(canvas, age); return; }
            spike(canvas, 28, 0, since - 6, TEAL, since);
            // What has been waiting below: a cold light, and very slowly something rises in it.
            double lit = out(span(since, OPEN - 14, OPEN + 24));
            if (lit > 0) {
                for (int i = 0; i < 16; i++) {
                    boolean inner = i >= 8;
                    double a = i * Math.PI / 4 + age * (inner ? -.01 : .006), wide = inner ? 2 : 4.2, high = (inner ? 22 : 15) * lit;
                    canvas.model(32 + i, Look.sheet((int) ((inner ? 60 : 34) * lit) << 24 | COLD), new V(Math.sin(a) * wide, high / 2 - 2, Math.cos(a) * wide), new V(wide * .83, high, 1), Quat.axis(V.UP, a));
                }
                if (age % 3 == 0) canvas.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .07), new V(jitter(5, age) * 3, .5, jitter(6, age) * 3));
            }
        };
    }
    private static void kneel(Canvas canvas, int age) {
        V place = seat(0, 15.4, .05);
        PlayVfx.dial(canvas, 32, place, 1.7, 0, age);
        PlayVfx.arrow(canvas, 50, place.add(new V(0, 1.1, 0)), .9, age);
    }
    /** 1 slot. A block of a ring that lies over the shaft. The rings turn against each other, stop, and go down one after the other. */
    private static void stone(Canvas canvas, int slot, Look look, int number, int count, double radius, double wide, int since, int ring, double turns) {
        double turned = since < 0 ? 0 : Math.PI / 2 * turns * smooth(span(since, TURN, SINK - 6)), fall = in(span(since, SINK + (2 - ring) * APART, SINK + (2 - ring) * APART + 34));
        if (fall >= 1) return;
        double a = Math.PI - Math.PI * 2 * number / count + turned + fall * turns * .5, long_ = 2 * radius * Math.tan(Math.PI / count) * .97;
        double shake = since >= TURN && since < SINK ? .03 * Math.sin(since * 2.3 + number) : 0;
        canvas.model(slot, look, new V(Math.sin(a) * radius, 1.25 + shake - 15 * fall, Math.cos(a) * radius), new V(long_, .42 - .04 * ring, wide), Quat.axis(V.UP, a));
    }
}
