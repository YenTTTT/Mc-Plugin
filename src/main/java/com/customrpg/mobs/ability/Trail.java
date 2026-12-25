package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.entity.Player;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** For a few seconds everything the monster walks on burns, freezes or rots. It goes on fighting meanwhile. */
final class Trail extends Ability {
    private static final Key.Number TIME = new Key.Number("time", 5, 3, 10), STAY = new Key.Number("stay", 3, 2, 6);
    private static final int EARLY = 10, MOST = 10;
    private static final double RADIUS = 1.15, APART = 1.15, EACH = 1 / 6.0;
    private record Patch(Shape area, Anchor spot, long from, long until) {}
    Trail() { super("trail", new Usual(14, 0, 14, 12, .9), TIME, STAY, TOUCH); }
    @Override double reach(AbilitySpec spec) { return 24; }
    @Override public boolean sight() { return false; }
    @Override public boolean heavy(AbilitySpec spec) { return false; }
    @Override public boolean ready(Actor self, Player target, AbilitySpec spec) { return !self.keeps(type); }
    @Override public void use(Cast c) {
        c.hold(.6);
        c.pose("trail_kindle", new Kindle(c));
        c.act.later(c.windup, () -> walk(c, TIME.ticks(c.spec), STAY.ticks(c.spec)));
    }
    private void walk(Cast c, int time, int stay) {
        Deque<Patch> patches = new ArrayDeque<>();
        Act walk = c.combat.act(c.self.body).steadfast();
        c.self.keep(type, walk::stop);
        walk.every(1, 4, time / 4, i -> {
            V at = c.at();
            if (!patches.isEmpty() && patches.getLast().area.at().sub(at).length() < APART || patches.size() >= MOST) return;
            long now = c.combat.now();
            Patch patch = new Patch(new Shape.Circle(at, RADIUS), new Anchor(at), now + EARLY, now + EARLY + stay);
            patches.add(patch);
            c.last("trail", at, c.facing(), new Puddle(patch.spot, c.palette, c.touch, RADIUS, EARLY + stay, EARLY, true));
        });
        walk.every(EARLY / 2, EARLY / 2, (time + stay) / (EARLY / 2) + 2, i -> patches.removeIf(patch -> c.combat.now() > patch.until));
        walk.every(EARLY, 10, (time + stay) / 10, i -> {
            Set<Player> burnt = new LinkedHashSet<>();
            for (Patch patch : patches) if (c.combat.now() >= patch.from) burnt.addAll(c.combat.standing(c.self.body.getWorld(), patch.area, 1.2));
            burnt.forEach(victim -> c.hit(victim, EACH));
        });
        walk.onEnd(finished -> { patches.forEach(patch -> patch.spot.end()); c.self.drop(type); });
    }

    /** The element creeps up its legs while it stamps. 8 models. */
    private static final class Kindle extends TrackedEffect {
        private final Palette palette;
        private final Touch touch;
        private final double size;
        private final int ticks;
        Kindle(Cast c) { super(c.anchor, c.windup + 8, 8); palette = c.palette; touch = c.touch; size = c.self.size(); ticks = c.windup; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double grow = out(span(age, 0, ticks)) * (1 - closing);
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + age * .12, stamp = Math.abs(Math.sin(age * .5 + i * Math.PI / 2));
                V foot = VfxMath.polar(.42 * size, a, .05 + .4 * grow * stamp);
                c.model(i, touch.matter(palette), foot, new V(.34, .16 + .2 * stamp, .34).mul(size * grow + .01), Quat.axis(V.UP, a));
                touch.rise(c, 4 + i, palette, foot.add(new V(0, .12, 0)), .75 * size * grow, a * 2);
            }
            if (age % 5 == 0 && closing == 0) c.sound(Layer.WARNING, "entity.ravager.step", .5f, .9f + age * .02f);
            if (age == ticks) touch.sound(c, .6f, .7f);
        }
    }
}
