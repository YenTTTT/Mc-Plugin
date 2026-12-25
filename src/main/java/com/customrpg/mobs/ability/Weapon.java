package com.customrpg.mobs.ability;

import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.Locale;

import static com.customrpg.vfx.VfxShapes.*;

/** What a monster strikes with, as long as the blow reaches and made of its own materials. Each takes 6 slots. */
enum Weapon {
    BLADE {
        @Override void draw(Canvas c, int slot, Palette p, V grip, V along, V face, double length) { sword(c, slot, p.blade(), grip, along, face, length); }
    },
    AXE {
        @Override void draw(Canvas c, int slot, Palette p, V grip, V along, V face, double length) {
            Quat turn = orient(along, face);
            V axis = along.unit(), edge = turn.rotate(new V(1, 0, 0));
            column(c, slot, Palette.WOOD, grip.sub(axis.mul(length * .12)), axis, length * 1.08, length * .055, 0);
            V head = grip.add(axis.mul(length * .8));
            c.model(slot + 1, p.stone(), head.add(edge.mul(length * .12)), new V(length * .26, length * .24, length * .075), turn);
            c.model(slot + 2, p.stone(), head.add(edge.mul(length * .25)), new V(length * .12, length * .38, length * .05), turn);
            c.model(slot + 3, p.bright(), head.add(edge.mul(length * .32)), new V(length * .05, length * .46, length * .03), turn);
            c.model(slot + 4, Palette.DARK, head.sub(edge.mul(length * .09)), new V(length * .14, length * .13, length * .1), turn);
        }
    },
    CLAW {
        @Override void draw(Canvas c, int slot, Palette p, V grip, V along, V face, double length) {
            Quat turn = orient(along, face);
            V axis = along.unit(), edge = turn.rotate(new V(1, 0, 0)), apart = turn.rotate(V.FORWARD);
            for (int i = 0; i < 3; i++) {
                double reach = length * (i == 1 ? 1 : .86);
                V root = grip.add(apart.mul((i - 1) * length * .17)), knuckle = root.add(axis.mul(reach * .6)).sub(edge.mul(length * .08));
                column(c, slot + i * 2, p.stone(), root, knuckle.sub(root), reach * .64, length * .085, .4);
                column(c, slot + i * 2 + 1, p.bright(), knuckle, axis.add(edge.mul(.55)), reach * .46, length * .05, .9);
            }
        }
    };
    static final int SLOTS = 6;

    /** @param face normal of the flat side; seen along the weapon, the edge is to the left of it */
    abstract void draw(Canvas c, int slot, Palette palette, V grip, V along, V face, double length);
    String word() { return name().toLowerCase(Locale.ROOT); }
    static Weapon of(String word) { return valueOf(word.toUpperCase(Locale.ROOT)); }
}
