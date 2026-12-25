package com.customrpg.mobs.ability;

import com.customrpg.mobs.combat.Shape;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.Arrays;
import java.util.function.Consumer;

import static com.customrpg.vfx.VfxShapes.*;

/** The weapon grows out of the hand, is pulled back until it trembles, and cuts through in four ticks. */
final class Swing extends TrackedEffect {
    static final Key.Word WEAPON = new Key.Word("weapon", Arrays.stream(Weapon.values()).map(Weapon::word).toList());

    /** Swings at everybody in front, after a warning. @param side 1 cuts from the left to the right, -1 the other way */
    static void cut(Cast c, double reach, double arc, int ticks, int notice, int side, Consumer<Shape> blow) {
        c.pose("swing", new Swing(c, Weapon.of(WEAPON.of(c.spec)), reach, Math.toRadians(arc / 2), ticks, side));
        c.aim(ticks, notice, () -> new Shape.Cone(c.at(), c.facing(), reach, arc), blow);
    }

    private final Palette palette;
    private final Touch touch;
    private final Weapon weapon;
    private final double reach, half, size;
    private final int ticks, side;
    private Swing(Cast c, Weapon weapon, double reach, double half, int ticks, int side) {
        super(c.anchor, ticks + 12, 6);
        palette = c.palette; touch = c.touch; size = c.self.size();
        this.weapon = weapon; this.reach = reach; this.half = Math.min(half, 1.6); this.ticks = ticks; this.side = side;
    }
    @Override protected void draw(int age, double closing, Canvas c) {
        double pull = smooth(span(age, 0, ticks - 4)), swing = out(span(age, ticks - 2, ticks + 3)), back = half + .55, whole = back + half + .15;
        double angle = side * (half * .35 + (back - half * .35) * pull - whole * swing) + .03 * pull * (1 - swing) * Math.sin(age * 2.4);
        double lift = (.25 + .55 * pull) * (1 - out(span(age, ticks - 2, ticks)));
        double length = (reach - .45 * size) * pop(span(age, 0, 7)) * (1 - in(closing));
        V along = new V(Math.sin(angle) * Math.cos(lift), Math.sin(lift), Math.cos(angle) * Math.cos(lift));
        V grip = VfxMath.polar(.5 * size, angle, (1.15 - .25 * swing) * size);
        if (length > .1) weapon.draw(c, 0, palette, grip, along, new V(0, -side, 0), length);
        if (swing > 0) trail(c, side * (back - whole * swing / 2), Math.toDegrees(whole * swing), length, 1 - in(span(age, ticks + 2, ticks + 11)));
        if (swing > .3) touch.adorn(c, 8, grip.add(along.mul(length * .8)), .8 * size * (1 - closing), age * .6);
        if (swing > 0 && age <= ticks + 3) for (int i = 0; i < 3; i++) touch.mote(c, VfxMath.polar(reach * (.5 + .2 * i), angle, .9 * size), new V(0, 1, 0), .05);
        if (age == 0) c.sound(Layer.WARNING, "item.trident.return", .5f, .6f);
        if (age == ticks - 2) { c.sound(Layer.IMPACT, "entity.player.attack.sweep", .9f, .6f); c.sound(Layer.IMPACT, "item.trident.riptide_1", .3f, .8f); }
        if (age == ticks) touch.sound(c, .4f, 1);
    }
    /** One broad sweep for a blade, three thin ones for claws. */
    private void trail(Canvas c, double middle, double degrees, double length, double left) {
        if (left < .02) return;
        boolean claws = weapon == Weapon.CLAW;
        int lines = claws ? 3 : 1, parts = claws ? 4 : 7;
        for (int i = 0; i < lines; i++)
            crescent(c, 10 + i * parts, i % 2 == 0 ? palette.glass() : palette.bright(), new V(0, (.9 + (lines - 1) * .16 - i * .32) * size, 0), V.UP, VfxMath.polar(1, middle, 0),
                    .5 * size + length * (claws ? .88 : .8), degrees, parts, (claws ? .2 : .17 * reach) * left);
    }
}
