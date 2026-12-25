package com.customrpg.worldevent.kinds;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Pictures of the caravan. Local +z is where the cart goes. */
final class CaravanVfx {
    static final int AMBUSH = 22;
    private static final double WHEEL = 1.15;
    private CaravanVfx() {}

    /**
     * A covered cart. The anchor carries its place; its value is how whole it is, its phase 0 on the road, 1 with the
     * stall open, 2 broken.
     */
    static final class Cart extends TrackedEffect {
        private final boolean fresh;
        private V last;
        private double roll, moving;
        private int since = -1;
        Cart(Anchor anchor, boolean fresh) { super(anchor, VfxRuntime.MAX_DURATION, 14); this.fresh = fresh; last = anchor.at(); }
        @Override public int modelBudget() { return 64; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double step = anchor.at().sub(last).length();
            last = anchor.at();
            roll += step / (WHEEL / 2);
            moving += (Math.min(1, step * 14) - moving) * .2;
            if (anchor.phase > 0 && since < 0) since = age;
            boolean broken = anchor.phase == 2;
            double late = since < 0 ? 0 : age - since, here = (fresh ? out(span(age, 0, 12)) : 1) * (1 - in(closing));
            if (here < .03) return;
            double jolt = moving * (.035 * Math.sin(age * .9) + .03 * Math.sin(age * .37)), sway = moving * .03 * Math.sin(age * .41), hurt = 1 - anchor.value;
            double fall = broken ? pop(span(late, 2, 14)) : 0;
            Quat body = Quat.axis(V.FORWARD, sway + .42 * fall).mul(Quat.axis(Props.X, -.02 * moving + .1 * fall));
            V mid = new V(0, 1.02 + jolt - .42 * fall, 0);
            part(c, 0, "spruce_planks", mid, body, new V(0, 0, 0), new V(1.9, .14, 3.2), here);
            for (int side = -1; side <= 1; side += 2) {
                int s = side < 0 ? 1 : 4;
                part(c, s, "stripped_spruce_wood", mid, body, new V(side * .96, .3, 0), new V(.1, .5, 3.2), here);
                part(c, s + 1, "dark_oak_planks", mid, body, new V(side * .99, .58, 0), new V(.16, .1, 3.3), here);
                part(c, s + 2, "stripped_dark_oak_log", mid, body.mul(Quat.axis(Props.X, 1.5)), new V(side * .42, .1, .12).add(new V(0, 2.2, 0)), new V(.1, 2.2, .1), broken ? .01 : here);
            }
            // The cover: five ribs of cloth, in the colours of the dawn. Each bandit's cut opens it a little more.
            for (int i = 0; i < 5; i++) {
                double z = -1.36 + i * .56, breath = 1 + .025 * Math.sin(age * .13 + i);
                String cloth = i % 2 == 0 ? "white_wool" : "yellow_wool";
                boolean torn = hurt > .25 + i * .15;
                for (int side = -1; side <= 1; side += 2)
                    part(c, 7 + i * 3 + (side + 1) / 2, cloth, mid, body.mul(Quat.axis(V.FORWARD, side * .28)), new V(side * .86 * breath, torn && side > 0 ? .95 : 1.16, z), new V(.07, torn && side > 0 ? .65 : 1.2, .57), here);
                part(c, 9 + i * 3, cloth, mid, body, new V(0, 1.78 * breath, z), new V(torn ? .7 : 1.36, .08, .57), here);
            }
            for (int i = 0; i < 4; i++) {
                int side = i % 2 == 0 ? -1 : 1;
                V hub = new V(side * 1.12, WHEEL / 2, i < 2 ? -1.05 : 1.05);
                double lost = broken && i == 3 ? span(late, 0, 40) : 0;
                Quat stand = Quat.IDENTITY;
                if (lost > 0) { hub = hub.add(new V(3.2 * out(lost), -.45 * in(span(lost, .6, 1)), 1.6 * out(lost))); stand = Props.turn(1.1 * lost).mul(Quat.axis(V.FORWARD, 1.35 * in(span(lost, .55, 1)))); }
                Props.wheel(c, 22 + i * 4, hub.mul(here), stand, WHEEL * here, roll + lost * 9);
            }
            part(c, 38, "barrel[facing=up]", mid, body, new V(-.45, .45, -.9), new V(.72, .78, .72), here);
            part(c, 39, "hay_block", mid, body, new V(.42, .38, -.5), new V(.8, .6, .9), here);
            part(c, 40, "melon", mid, body, new V(-.4, .34, .1), new V(.55, .5, .55), here);
            part(c, 41, "spruce_planks", mid, body, new V(0, .42, 1.2), new V(1.7, .1, .5), here);
            Props.lantern(c, 42, mid.add(body.rotate(new V(1.02, 1.25, 1.5))).mul(here), .6 * here, .25 * moving * Math.sin(age * .5) + sway);
            if (anchor.phase == 1) stall(c, age, late, here);
            if (moving > .4 && age % 11 == 0) c.sound(Layer.DECORATION, "block.wooden_button.click_off", .35f, .6f);
            if (moving > .5 && age % 4 == 0) c.point(Layer.DECORATION, Paint.textured(ParticleKind.BLOCK, "dirt_path"), new V(jitter(3, age), .1, -1.6));
            if (broken && late == 2) { c.sound(Layer.IMPACT, "entity.zombie.break_wooden_door", .7f, .7f); for (int i = 0; i < 12; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, "spruce_planks"), new V(jitter(1, i), .6, jitter(2, i) * 1.5)); }
        }
        private static void part(Canvas c, int slot, String block, V mid, Quat body, V at, V size, double here) {
            c.model(slot, Props.wood(block), mid.add(body.rotate(at)).mul(here), size.mul(here).add(new V(.01, .01, .01)), body);
        }
        /** The side opens into a counter with a striped awning, goods jump onto it one by one. */
        private static void stall(Canvas c, int age, double late, double here) {
            double open = pop(span(late, 4, 18)) * here;
            if (open < .03) return;
            for (int i = 0; i < 5; i++)
                c.model(44 + i, Props.wood(i % 2 == 0 ? "red_wool" : "white_wool"), new V(1.75, 2.45 - .05 * Math.sin(age * .1 + i), -1.2 + i * .6), new V(1.7 * open, .07, .6), Quat.axis(V.FORWARD, -.3 - .9 * (1 - Math.min(1, open))));
            c.model(49, Props.wood("spruce_planks"), new V(2, 1, 0), new V(.75 * open, .12, 3).mul(Math.min(1, open)), Quat.IDENTITY);
            for (int i = 0; i < 2; i++) c.model(50 + i, Props.wood("stripped_spruce_log"), new V(2.45, 1.1, i == 0 ? -1.4 : 1.4), new V(.1, 2.2 * open, .1), Quat.IDENTITY);
            String[] goods = {"potion", "bread", "golden_carrot", "iron_sword", "apple"};
            for (int i = 0; i < goods.length; i++) {
                double up = span(late, 16 + i * 4, 26 + i * 4);
                if (up > 0) c.model(52 + i, Look.item(goods[i]), new V(2, 1.32 + .7 * swell(up), -1.15 + i * .57), .5 * out(up) * here, Props.turn(Math.PI / 2 + .12 * Math.sin(age * .05 + i)));
            }
        }
    }
    /** A bush that was no bush. */
    static final class Bush implements Effect {
        @Override public int duration() { return AMBUSH + 20; }
        @Override public void frame(int age, Canvas c) {
            double up = pop(span(age, 0, 7)), shake = age < AMBUSH ? .06 * Math.sin(age * 2.4) * span(age, 4, AMBUSH) : 0;
            if (age < AMBUSH) for (int i = 0; i < 7; i++) {
                V at = i == 0 ? new V(shake, .62, 0) : VfxMath.polar(.52, i * 1.05, .4 + .35 * noise(c.seed(), i)).add(new V(shake * (i % 2 == 0 ? 1 : -1), 0, 0));
                c.model(i, Props.wood(i % 3 == 0 ? "dark_oak_leaves" : "oak_leaves"), at, Math.max(.02, (i == 0 ? 1.05 : .75) * up), Quat.axis(scatter(4, i), i + shake));
            }
            // Two eyes, for those who look.
            if (age > 6 && age < AMBUSH) for (int side = -1; side <= 1; side += 2) c.model(8 + (side + 1) / 2, Look.block("white_concrete"), new V(side * .14 + shake, .85, .62), new V(.1, age % 14 < 2 ? .02 : .1, .05), Quat.IDENTITY);
            if (age >= AMBUSH) {
                debris(c, 10, Look.block("oak_leaves").shaded(), 10, new V(0, .7, 0), .26, .42, age - AMBUSH, .42);
                debris(c, 21, Look.block("dark_oak_leaves").shaded(), 6, new V(0, .7, 0), .2, .5, age - AMBUSH, .5);
            }
            if (age == 4 || age == 13) c.sound(Layer.WARNING, "block.azalea_leaves.hit", .9f, .7f);
            if (age == AMBUSH) { c.sound(Layer.IMPACT, "block.azalea_leaves.break", 1, .7f); c.sound(Layer.IMPACT, "entity.pillager.celebrate", .7f, 1); }
        }
    }
}
