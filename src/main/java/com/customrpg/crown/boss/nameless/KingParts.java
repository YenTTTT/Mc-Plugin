package com.customrpg.crown.boss.nameless;

import com.customrpg.crown.boss.Motion;
import com.customrpg.crown.boss.Puppet;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.crown.boss.Motion.pose;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * The king is built from blocks and has joints: three motions move his spine, his sword and his left hand, and knees and
 * elbows follow by themselves. Above him turns the crown, twelve pieces that each belong to a people.
 */
final class KingParts {
    static final int PIECES = 12;
    static final int SOUL = 0x8FD6DE, WARM = 0xFFD27A;
    static final Look PLATE = Look.block("netherite_block"), CLOTH = Look.block("dark_prismarine"), DARK = Look.block("polished_blackstone"), BLACK = Look.block("black_concrete"), GOLD = Look.block("gold_block"),
            DULL = Look.block("gilded_blackstone"), EYE = Look.block("sea_lantern"), LAMP = Look.block("ochre_froglight[axis=y]"), SCRAPED = Look.block("chiseled_polished_blackstone"), IRON = Look.block("iron_block");
    static final Blade SWORD = Blade.of("iron_block", "iron_block", "gold_block", "polished_blackstone");
    /** One colour for every people, in the order in which they swore: dawn, deep, ember. */
    static final Look[] PEOPLE = {Look.block("blue_concrete"), Look.block("lime_concrete"), Look.block("white_concrete"), Look.block("yellow_concrete"), Look.block("waxed_copper_block"), Look.block("light_gray_concrete"),
            Look.block("purple_concrete"), Look.block("bone_block[axis=y]"), Look.block("orange_concrete"), Look.block("green_concrete"), Look.block("magma_block"), Look.block("red_concrete")};
    static final int HUMAN = 0, ELF = 1, HALFLING = 3, DWARF = 4, UNDEAD = 7, ORC = 9, DRAGON = 10;
    static final double BLADE_LENGTH = 4.3;
    private static final V X = new V(1, 0, 0);

    // ---- poses: where the hips are, where the spine points and where the chest looks; where a hand is and where its sword points

    static final Motion.Pose STANDING = pose(new V(0, 2.05, 0), V.UP, V.FORWARD), BOWED = pose(new V(0, 1.95, .1), new V(0, 1, .42), V.FORWARD), LEANING = pose(new V(0, 1.85, .25), new V(0, 1, .55), V.FORWARD),
            BACKWARD = pose(new V(0, 1.98, -.2), new V(0, 1, -.2), V.FORWARD), KNEELING = pose(new V(0, 1.12, -.1), new V(0, 1, .34), V.FORWARD), SUNKEN = pose(new V(0, .88, -.25), new V(0, 1, .3), V.FORWARD);
    static final Motion.Pose DRAGGED = pose(new V(-1.12, 1.85, .1), new V(-.22, -.36, -1), X), RAISED = pose(new V(-.3, 4.5, .1), new V(0, .5, -.9), X), OVER = pose(new V(-.2, 4.1, .95), new V(0, 1, .45), X),
            STRUCK = pose(new V(-.15, 1.75, 1.45), new V(0, -.3, 1), X), PLANTED = pose(new V(-.15, 2.75, 1.15), new V(0, -1, .04), V.FORWARD), PROPPED = pose(new V(-.55, 2.35, 1.15), new V(0, -1, .08), V.FORWARD),
            GUARDED = pose(new V(-.2, 2.35, 1.2), new V(.12, 1, .05), V.FORWARD), LOWERED = pose(new V(-1.1, 2, .6), new V(-.1, -.4, 1), X), LEVELLED = pose(new V(-.9, 2.5, .6), new V(.05, .02, 1), X),
            LYING = pose(new V(-1.9, .12, .6), new V(-.35, 0, 1), V.UP);
    static final Motion.Pose HANGING = hand(1.05, 1.75, .2), CALLING = hand(.85, 4.75, .55), COMMANDING = hand(.5, 3.2, 1.75), TO_FACE = hand(.28, 3.75, .95), OPEN = hand(.75, 1.35, 1.05);

    private KingParts() {}
    private static Motion.Pose hand(double x, double y, double z) { return pose(new V(x, y, z), V.UP, V.FORWARD); }
    /** The sword held level and swung around him: -120 degrees is behind his right shoulder, 0 is in front. */
    static Motion.Pose swung(double degrees) {
        double a = Math.toRadians(degrees);
        V way = new V(Math.sin(a), -.12, Math.cos(a));
        return pose(new V(Math.sin(a) * 1.15 - .15, 2.5, Math.cos(a) * 1.05), way, V.UP);
    }

    /** Everything about him that changes. The fight writes, the picture reads. */
    static final class Kit {
        final Motion spine, sword, left;
        /** Both hands on the sword. */
        boolean both;
        /** Runs: he leans into it and horns of light stand before him. */
        boolean rushing;
        /** How far his head hangs, 0 to 1. */
        double nod;
        /** Turns of the crown a minute, how far its pieces stand from him, and how many of them have risen yet. */
        double speed = 6, spread = 1, risen;
        /** The people whose piece burns right now, or -1. */
        int lit = -1;
        final boolean[] away = new boolean[PIECES], broken = new boolean[PIECES];
        /** Pieces that are left, counted only at the very end. */
        int whole = PIECES;
        /** Distance he has walked. */
        double walked;
        private double turn, pace = 6, wide = 1, hanging, hold, sway, before;

        Kit(java.util.function.LongSupplier clock) {
            spine = new Motion(clock, KNEELING);
            sword = new Motion(clock, PLANTED);
            left = new Motion(clock, HANGING);
        }
        /** Once a tick: things with weight follow slowly. */
        private void settle() {
            pace += (speed - pace) * .07;
            wide += (spread - wide) * .12;
            hanging += (nod - hanging) * .12;
            hold += ((both ? 1 : 0) - hold) * .25;
            sway += (Math.min(1, (walked - before) * 9) - sway) * .12;
            before = walked;
            turn += pace * Math.PI * 2 / 1200;
        }
        double angle(int piece) { return turn + piece * Math.PI * 2 / PIECES; }
        double turn() { return turn; }
    }

    /** Where the middle of the crown is when he stands like this. */
    static V crown(Motion.Pose spine) { return spine.at().add(spine.way().mul(2.95)).add(new V(0, .12, 0)); }

    /** What the figure looks like at one moment, apart from where its limbs are. */
    record Looks(double nod, double sway, double eyes, double warmth) {}
    private static final Puppet.Suit ARMOUR = new Puppet.Suit(CLOTH, PLATE, DARK, GOLD, PLATE, PLATE, PLATE, CLOTH, PLATE);

    /** Slots 0 to 29. */
    static void body(Canvas c, Puppet.Stance stance, Looks looks) {
        var p = new Puppet(c, 1, stance);
        p.body(0, ARMOUR);
        double breath = stance.breath(), beat = stance.stride();
        p.part(15, DARK, p.spine(1.12 + breath).add(p.front.mul(.4)), new V(1.02, .62, .18), p.turn);
        // Here stood his name. Somebody has scraped it off.
        p.part(16, looks.warmth > .5 ? LAMP : SCRAPED, p.spine(1.1).add(p.front.mul(.56)), new V(.5, .34, .1 + .06 * looks.warmth), p.turn);
        p.part(17, CLOTH, p.hips.sub(p.up.mul(.35)).add(p.front.mul(.36)), new V(.56, .95, .07), p.turn.mul(Quat.axis(X, .12 * Math.sin(beat))));
        for (int i = 0; i < 2; i++) {
            double hand = i == 0 ? 1 : -1;
            p.part(18 + i, GOLD, p.shoulder(hand).add(p.up.mul(-.04)).add(p.side.mul(.12 * hand)), new V(.66, .09, .9), p.tilt(hand));
        }
        // The head. Under the hood there is nothing but two lights.
        V at = p.spine(2.08 + breath * 1.4);
        Quat look = p.turn.mul(Quat.axis(X, .12 + looks.nod * .62));
        p.part(20, PLATE, at, new V(.84, .86, .84), look);
        p.part(21, BLACK, at.add(look.rotate(new V(0, -.06, .4))), new V(.62, .6, .06), look);
        p.part(22, GOLD, at.add(look.rotate(new V(0, .31, .03))), new V(.9, .13, .9), look);
        if (looks.eyes > .05) for (int i = 0; i < 2; i++) p.part(23 + i, looks.warmth > .5 ? LAMP : EYE, at.add(look.rotate(new V(i == 0 ? .16 : -.16, .02, .44))), new V(.16, .085 * looks.eyes, .03), look);
        // The mantle hangs from his shoulders, lags behind when he walks and drags when he kneels.
        V from = p.spine(1.42).sub(p.front.mul(.46));
        double hang = .1 + looks.sway * .55;
        for (int i = 0; i < 3; i++) {
            double bend = hang + i * .12 * (1 + looks.sway) + Math.sin(beat * .5 + breath * 40 - i) * .05;
            V down = new V(0, -Math.cos(bend), 0).sub(p.front.mul(Math.sin(bend))), to = from.add(down.mul(1.12));
            if (to.y() < .08) to = new V(to.x() - p.front.x() * .5, .08, to.z() - p.front.z() * .5 - .2);
            V along = to.sub(from);
            Quat lie = Quat.look(along, Math.abs(along.unit().y()) > .3 ? p.front.mul(-1) : V.UP);
            p.part(25 + i, i == 1 ? DARK : CLOTH, from.lerp(to, .5), new V(1.5 + i * .22, .08, along.length() * 1.06), lie);
            from = to;
        }
    }
    /** 6 slots. A line of cold light runs through the blade. */
    static void blade(Canvas c, int slot, Motion.Pose pose, double size) {
        double length = BLADE_LENGTH * size;
        sword(c, slot, SWORD, pose.at(), pose.way(), pose.face(), length);
        c.model(slot + 5, EYE, pose.at().add(pose.way().mul(length * .5)), new V(length * .022, length * .62, length * .036), orient(pose.way(), pose.face()));
    }

    /** One piece of the crown: a bent plate of gold with a point. It shines in the colour of its people when it remembers. */
    static void piece(Canvas c, int slot, int people, V at, Quat turn, double size, boolean broken, boolean lit) {
        if (size < .04) return;
        double tall = people % 3 == 0 ? .98 : people % 3 == 1 ? .5 : .66;
        c.model(slot, lit ? PEOPLE[people] : broken ? DULL : GOLD, at, new V(.33, tall, .12).mul(size * (lit ? 1.35 : 1)), turn);
    }
    /** Slots 36 to 47. */
    static void crown(Canvas c, Kit kit, V middle, int age) {
        for (int i = 0; i < PIECES; i++) {
            if (kit.away[i] || i >= kit.whole) continue;
            double up = smooth(Math.clamp(kit.risen - i * .8, 0, 1)), a = kit.angle(i);
            V resting = VfxMath.polar(1.5 + 1.6 * noise(41, i), i * 2.4, .1), orbit = middle.add(VfxMath.polar(.92 * kit.wide, a, .07 * Math.sin(age * .1 + i * 1.7)));
            Quat lying = Quat.axis(V.UP, i * 1.3).mul(Quat.axis(X, Math.PI / 2)), turning = Quat.axis(V.UP, a).mul(Quat.axis(X, -.16 - .25 * (kit.wide - 1)));
            piece(c, 36 + i, i, resting.lerp(orbit, up).add(new V(0, swell(up) * .5, 0)), lying.slerp(turning, up), 1, kit.broken[i], kit.lit == i);
        }
    }

    /** The king and his crown, as long as he fights. */
    static final class Figure extends TrackedEffect {
        private final Kit kit;
        Figure(Anchor anchor, Kit kit) { super(anchor, VfxRuntime.MAX_DURATION, 2); this.kit = kit; }
        @Override public int modelBudget() { return 56; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            kit.settle();
            var spine = kit.spine.pose();
            if (kit.rushing) spine = spine.blend(LEANING, .9);
            var sword = kit.sword.pose();
            V left = kit.left.pose().at().lerp(sword.at().sub(sword.way().mul(.42)).add(new V(.14, 0, 0)), kit.hold);
            double breath = Math.sin(age * .07) * .02;
            body(c, new Puppet.Stance(spine, sword.at(), left, kit.walked * 1.75, breath, 0), new Looks(kit.hanging, kit.sway, age % 110 < 3 ? .2 : Math.min(1, kit.risen * .5), 0));
            blade(c, 30, sword, 1);
            crown(c, kit, crown(spine), age);
            if (kit.lit >= 0 && age % 2 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.END_ROD, V.UP, .05), crown(spine).add(VfxMath.polar(.92 * kit.wide, kit.angle(kit.lit), .3)));
            if (age % 5 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .03), spine.at().add(VfxMath.polar(.8, age * 1.3, -.8)));
            if (kit.rushing) for (int i = 0; i < 2; i++) {
                double hand = i == 0 ? 1 : -1;
                V root = new V(.55 * hand, 2.6, 1.5), bend = new V(1.15 * hand, 2.9, 2.5), tip = new V(.6 * hand, 3.3, 3.7);
                c.beam(48 + i * 2, PEOPLE[ORC], root, bend, .3);
                c.beam(49 + i * 2, PEOPLE[ORC], bend, tip, .19);
            }
            if (age % 45 == 20) c.sound(Layer.DECORATION, "block.beacon.ambient", .35f, .6f);
        }
    }
}
