package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;

/** Draws a weapon as long as the blow reaches far back and sweeps it through a wide arc, up to three times. */
final class Cleave extends Ability {
    private static final Key.Number RADIUS = new Key.Number("radius", 4, 2.5, 8), ARC = new Key.Number("arc", 110, 50, 200),
            SHOVE = new Key.Number("shove", .3, 0, 1.2), CUTS = new Key.Number("cuts", 1, 1, 3);
    /** The arc is fixed this long before the blow; later cuts follow each other this quickly. */
    private static final int NOTICE = 8, NEXT = 14;
    Cleave() { super("cleave", new Usual(7, 0, 4, 16, 1.2), RADIUS, ARC, SHOVE, CUTS, Swing.WEAPON, TOUCH); }
    @Override double reach(AbilitySpec spec) { return RADIUS.of(spec); }
    @Override double escape(AbilitySpec spec) { return RADIUS.of(spec) - 1.5; }
    @Override public void use(Cast c) {
        c.hold();
        cut(c, 0, c.windup);
    }
    private void cut(Cast c, int turn, int ticks) {
        int cuts = CUTS.whole(c.spec), side = turn % 2 == 0 ? 1 : -1;
        Swing.cut(c, RADIUS.of(c.spec), ARC.of(c.spec), ticks, NOTICE, side, area -> {
            c.swing();
            c.strike(area, 1.0 / cuts, victim -> c.shove(victim, SHOVE.of(c.spec)));
            if (turn + 1 < cuts) cut(c, turn + 1, NEXT);
            else c.recover(10);
        });
    }
}
