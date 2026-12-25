package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.Act;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.Supplier;

import static com.customrpg.vfx.VfxShapes.*;

/** Plants a banner. Monsters around it hit harder and walk faster until somebody breaks it, its time is up, or its bearer falls. */
final class Banner extends Ability {
    private static final Key.Number RADIUS = new Key.Number("radius", 7, 4, 12), TIME = new Key.Number("time", 12, 6, 20), POWER = new Key.Number("power", .2, .1, .4), HITS = new Key.Number("hits", 3, 1, 6);
    private static final double TALL = 3;
    Banner() { super("banner", new Usual(30, 0, 16, 20, 0), RADIUS, TIME, POWER, HITS); }
    @Override double reach(AbilitySpec spec) { return 24; }
    @Override public boolean sight() { return false; }
    @Override public boolean ready(Actor self, Player target, AbilitySpec spec) { return !self.keeps(type); }
    @Override public void use(Cast c) {
        c.hold();
        c.pose("banner_raise", new Pose.Stake(c, 6));
        c.act.later(c.windup, () -> plant(c));
        c.recover(c.windup + 8);
    }
    private void plant(Cast c) {
        Actor self = c.self;
        Location at = c.combat.floor(c.place(c.open(c.at().add(c.facing().mul(.75 * self.size())).add(new V(0, .5, 0)))));
        V foot = VisualStage.v(at);
        double radius = RADIUS.of(c.spec), power = POWER.of(c.spec);
        Anchor spot = new Anchor(foot);
        Flag flag = new Flag(spot, c.palette, radius, TIME.ticks(c.spec),
                () -> self.pack.near(at, radius).stream().limit(Flag.HEADS).map(friend -> VisualStage.v(friend.body.getLocation()).add(new V(0, friend.body.getHeight() + .75, 0))).toList());
        Act stand = c.combat.act(self.body).steadfast();
        Pack.Prop prop = new Pack.Prop(at.getWorld(), foot, TALL, () -> { if (flag.strike() >= HITS.whole(c.spec)) stand.stop(); });
        self.pack.put(prop);
        self.keep(type, stand::stop);
        // Said again before it runs out, so that whoever leaves the circle loses it.
        stand.every(1, 10, TIME.ticks(c.spec) / 10, i -> self.pack.near(at, radius).forEach(friend -> friend.spur(power, 15)));
        stand.onEnd(finished -> { self.pack.take(prop); spot.end(); self.drop(type); });
        c.last("banner", foot, c.facing(), flag);
    }

    /** A waving cloth on a pole, a ring that runs out to the border again and again, and a mark above everybody it helps. 26 models. */
    private static final class Flag extends TrackedEffect {
        static final int HEADS = 5;
        private static final int PULSE = 32, SIDES = 8;
        private final Palette palette;
        private final double radius;
        private final Supplier<List<V>> helped;
        private int seen, hits, struck = -20;
        Flag(Anchor spot, Palette palette, double radius, int time, Supplier<List<V>> helped) { super(spot, time + 14, 14); this.palette = palette; this.radius = radius; this.helped = helped; }
        @Override public double extent() { return 32; }
        /** Somebody hits the pole. Returns how often that has happened; a flurry of swings counts once. */
        int strike() {
            if (seen - struck >= 5) { struck = seen; hits++; }
            return hits;
        }
        @Override protected void draw(int age, double closing, Canvas c) {
            seen = age;
            double up = pop(span(age, 0, 6)), gone = in(span(closing, .6, 1)), shake = .16 * Math.sin((age - struck) * 1.9) * (1 - span(age, struck, struck + 12));
            // Broken or spent, it falls over backwards.
            V pole = VfxMath.rotate(new V(shake, 1, 0), new V(1, 0, 0), -1.45 * in(Math.min(1, closing * 1.5)));
            Quat turn = orient(pole, V.FORWARD);
            double tall = TALL * (.75 + .25 * up), left = 1 - gone;
            column(c, 0, Palette.DARK, pole.unit().mul(-.25), pole, tall + .25, .12 * left, 0);
            V top = pole.unit().mul(tall);
            c.model(1, Palette.WOOD, top.sub(pole.unit().mul(.28)), new V(1.15 * up, .09, .09).mul(left), turn);
            crystal(c, 2, palette.bright(), top.sub(pole.unit().mul(.02)), pole, .46 * left, .2 * left, age * .05);
            cloth(c, age, turn, top, up, left);
            for (int i = 0; i < 3; i++) c.model(10 + i, palette.stone(), VfxMath.polar(.26, i * 2.1, .06), .3 * up * left, Quat.axis(scatter(c.seed(), i), i + 1));
            pulse(c, age, closing);
            List<V> heads = helped.get();
            for (int i = 0; i < heads.size(); i++) column(c, 13 + SIDES + i, palette.bright(), c.local(heads.get(i)).add(new V(0, .07 * Math.sin(age * .25 + i), 0)), V.UP, .3 * left * up, .16 * left, age * .12);
            if (age == 0) c.sound(Layer.IMPACT, "item.goat_horn.sound.1", .5f, .9f);
            if (age == struck + 1) { burst(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, 1.4, 0), 6, .2); c.sound(Layer.IMPACT, "block.wood.hit", 1, .7f); }
            if (closing > 0 && closing < .1) c.sound(Layer.IMPACT, "block.wood.break", 1, .6f);
        }
        private void cloth(Canvas c, int age, Quat turn, V top, double up, double left) {
            V at = top.add(turn.rotate(new V(0, -.3, .07)));
            for (int row = 0; row < 3; row++) {
                double lean = (.12 + .16 * Math.sin(age * .16 - row * 1.1)) * (row + 1) * .55;
                Quat bend = turn.mul(Quat.axis(new V(1, 0, 0), -lean));
                V middle = at.add(bend.rotate(new V(0, -.24 * up, 0)));
                c.model(4 + row, palette.cloth(), middle, new V(.92, .5 * up, .05).mul(left), bend);
                if (row == 1) c.model(9, palette.bright(), middle.add(bend.rotate(new V(0, 0, .03))), new V(.3, .3, .04).mul(left), bend.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
                at = at.add(bend.rotate(new V(0, -.47 * up, 0)));
                if (row == 2) for (int side = 0; side < 2; side++)
                    c.model(7 + side, palette.cloth(), at.add(bend.rotate(new V(side == 0 ? -.24 : .24, -.08 * up, 0))), new V(.31, .31 * up, .045).mul(left), bend.mul(Quat.axis(V.FORWARD, Math.PI / 4)));
            }
        }
        private void pulse(Canvas c, int age, double closing) {
            double t = out(span(age % PULSE, 0, 20)), thick = .16 * (1 - span(age % PULSE, 12, 22)) * (1 - closing);
            if (thick > .01) ring(c, 13, palette.glass(), new V(0, .08, 0), V.UP, .4 + (radius - .4) * t, SIDES, thick, .39);
        }
    }
}
