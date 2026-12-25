package com.customrpg.worldevent.kinds;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Things events put up, built from scaled blocks. Nothing here is a real block. */
final class Props {
    static final V X = new V(1, 0, 0);
    private Props() {}

    /** The three alliances, and what their things are made of. */
    enum Colours {
        DAWN("曙光", 0xE8B84B, "blue_wool", "yellow_wool", "gold_block"), DEEP("深岩", 0x8F6BD0, "purple_wool", "gray_wool", "copper_block"),
        EMBER("赤焰", 0xE8742C, "red_wool", "orange_wool", "bone_block");
        final String people;
        final int rgb;
        final Look cloth, trim, metal;
        Colours(String people, int rgb, String cloth, String trim, String metal) {
            this.people = people; this.rgb = rgb; this.cloth = Look.block(cloth).shaded(); this.trim = Look.block(trim).shaded(); this.metal = Look.block(metal).shaded();
        }
        static Colours of(String alliance) { for (Colours colours : values()) if (colours.people.equals(alliance)) return colours; return DAWN; }
    }
    static Look wood(String id) { return Look.block(id).shaded(); }
    static Quat turn(double y) { return Quat.axis(V.UP, y); }
    /** A box that stands on a point and is turned around the upright axis. */
    static void box(Canvas c, int slot, Look look, V foot, double w, double h, double d, double turn) {
        if (w < .02 || h < .02 || d < .02) return;
        c.model(slot, look, foot.add(new V(0, h / 2, 0)), new V(w, h, d), turn(turn));
    }

    /** 16 slots. A flag on a pole. Where the cloth hangs tells how the fight stands: 1 is at the top, 0 in the mud. */
    static void flag(Canvas c, int slot, V foot, Colours colours, double height, double health, double age, double grown) {
        double tall = height * grown, w = .36;
        box(c, slot, wood("stripped_dark_oak_log"), foot, .17, tall, .17, 0);
        box(c, slot + 1, wood("cobblestone"), foot.add(new V(0, -.05, 0)), .8, .34, .7, .5);
        c.model(slot + 2, colours.metal, foot.add(new V(0, tall + .12, 0)), .3 * grown, Quat.axis(new V(1, 0, 1).unit(), .78).mul(turn(age * .02)));
        double top = foot.y() + .9 + (tall - 1) * Math.clamp(health, 0, 1), limp = 1 - Math.clamp(health * 3, 0, 1);
        for (int i = 0; i < 6; i++) {
            double out = .2 + i * w * (1 - .55 * limp), wave = Math.sin(age * .16 - i * .85), sway = wave * (.05 + .045 * i) * (1 - .6 * limp), drop = i * (.03 + .16 * limp);
            double lean = Math.cos(age * .16 - i * .85) * .34 * (1 - .6 * limp);
            V at = new V(foot.x() + out, top - .62 - drop, foot.z() + sway);
            c.model(slot + 3 + i * 2, colours.cloth, at.add(new V(0, .2, 0)), new V(w + .05, .94 * grown, .06), turn(lean));
            c.model(slot + 4 + i * 2, colours.trim, at.add(new V(0, -.46 + (i == 5 ? .12 : 0), 0)), new V(w + .05, .4 * grown, .065), turn(lean));
        }
        c.model(slot + 15, colours.metal, new V(foot.x() + .2 + 2.4 * w * (1 - .55 * limp), top - .42 - .08 * limp, foot.z() + Math.sin(age * .16 - 2) * .13), new V(.4, .4, .1).mul(grown), Quat.axis(V.FORWARD, .785));
    }
    /** 7 slots. A small tent whose door looks along the turn. */
    static void tent(Canvas c, int slot, V foot, double turn, Look cloth, Look trim, double grown) {
        Quat facing = turn(turn);
        for (int side = -1; side <= 1; side += 2) {
            V at = foot.add(facing.rotate(new V(side * .66, .98, 0)).mul(grown));
            c.model(slot + (side + 1) / 2, cloth, at, new V(.08, 2.35, 2.9).mul(grown), facing.mul(Quat.axis(V.FORWARD, side * .6)));
            c.model(slot + 2 + (side + 1) / 2, trim, foot.add(facing.rotate(new V(side * 1.24, .14, 0)).mul(grown)), new V(.16, .12, 3).mul(grown), facing);
        }
        c.model(slot + 4, wood("stripped_spruce_log"), foot.add(facing.rotate(new V(0, 1.94, 0)).mul(grown)), new V(.12, .12, 3.2).mul(grown), facing);
        c.model(slot + 5, wood("stripped_spruce_log"), foot.add(facing.rotate(new V(0, .97, 1.35)).mul(grown)), new V(.1, 1.95, .1).mul(grown), facing);
        c.model(slot + 6, wood("hay_block"), foot.add(facing.rotate(new V(0, .12, -.5)).mul(grown)), new V(.9, .18, 1.6).mul(grown), facing);
    }
    /** 4 slots. A wheel standing upright, its axle along the side of the cart. */
    static void wheel(Canvas c, int slot, V hub, Quat cart, double size, double roll) {
        for (int i = 0; i < 3; i++)
            c.model(slot + i, wood("dark_oak_planks"), hub, new V(.14, size, size * .5), cart.mul(Quat.axis(X, roll + i * Math.PI / 3)));
        c.model(slot + 3, wood("iron_block"), hub, new V(.22, size * .24, size * .24), cart.mul(Quat.axis(X, roll)));
    }
    /** 2 slots. */
    static void lantern(Canvas c, int slot, V at, double size, double swing) {
        c.model(slot, Look.block("lantern[hanging=true]"), at, size, Quat.axis(V.FORWARD, swing));
        c.model(slot + 1, Look.block("shroomlight"), at.add(new V(0, -.18 * size, 0)), size * .24, Quat.axis(V.FORWARD, swing));
    }
}
