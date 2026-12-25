package com.customrpg.talents.series.bow;

import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.entity.LivingEntity;

/** Two bows of wind that go with their owner: where they hang, and at whom they aim. */
final class Spirits {
    /** Ticks between two rounds, and without a shot of the owner. */
    static final int GAP = 14, IDLE = 40;
    /** A round is worth this share of the power, and nearly as many rounds fit into the time. */
    static final double ROUND = 1.0 / 13;
    /** When each of the two lets go after it began to draw. */
    static final int[] LOOSE = {5, 7};
    static final double SPEED = 1.5;

    final Cast cast; final Anchor body; final Anchor[] bows = new Anchor[2];
    final long until;
    long next, idle;
    LivingEntity target;
    /** The gate they stand beside, or null at the shoulders. Side tells on which face of it. */
    BowVfx.Ring gate; int side;
    private int drawing;

    Spirits(Cast cast, Anchor body, V look, long now, int ticks) {
        this.cast = cast; this.body = body; until = now + ticks; next = now + 8; idle = now + 16;
        for (int i = 0; i < 2; i++) bows[i] = new Anchor(shoulder(body.at(), look, i, false)).turn(look);
    }
    /** Behind the shoulders, above and outside. To draw they glide forward to the edge of the owner's sight. */
    static V shoulder(V feet, V look, int bow, boolean drawing) {
        V left = new V(look.z(), 0, -look.x()).mul((bow == 0 ? 1 : -1) * (drawing ? 1.5 : 1.15));
        return feet.add(left).add(look.mul(drawing ? 1.75 : -.55)).add(new V(0, drawing ? 1.95 : 2, 0));
    }
    /** Beside a gate and a step in front of its opening. */
    static V beside(BowVfx.Ring gate, int side, int bow) {
        V n = gate.normal(), left = new V(n.z(), 0, -n.x()).unit();
        return gate.center().add(left.mul((bow == 0 ? 1 : -1) * (gate.radius() + .55))).sub(n.mul(side * 1.3)).add(new V(0, .35, 0));
    }
    void draw(LivingEntity at) { target = at; drawing = LOOSE[1] + 1; for (Anchor bow : bows) bow.phase++; }
    void move(V feet, V look) {
        for (int i = 0; i < 2; i++) {
            V goal = gate == null ? shoulder(feet, look, i, drawing > 0) : beside(gate, side, i), at = bows[i].at();
            // Nobody outruns them.
            V next = goal.sub(at).length() > 8 ? goal : at.lerp(goal, .5);
            bows[i].move(next).turn(drawing > 0 ? way(i, next) : look);
        }
        if (drawing > 0) drawing--;
    }
    /** Through the opening when they stand at a gate, straight at the enemy otherwise. */
    V way(int bow, V from) {
        if (gate != null) return gate.center().add(gate.normal().mul(side * .4)).sub(from).unit();
        return target == null || !target.isValid() ? bows[bow].direction() : VisualStage.v(Targeting.chest(target)).sub(from).unit();
    }
    void end() { body.end(); for (Anchor bow : bows) bow.end(); }
}
