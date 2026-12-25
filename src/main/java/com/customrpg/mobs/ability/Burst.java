package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** What is left of it swells up and bursts, or falls apart into smaller ones. The only thing that happens after death. */
final class Burst extends Ability {
    private static final Key.Number RADIUS = new Key.Number("radius", 3, 1.5, 6), COUNT = new Key.Number("count", 2, 1, 4);
    private static final Key.Kind KIND = new Key.Kind("kind", false);
    Burst() { super("burst", new Usual(120, 0, 48, 24, 1.4), RADIUS, KIND, COUNT, TOUCH); }
    @Override double reach(AbilitySpec spec) { return 48; }
    @Override double escape(AbilitySpec spec) { return spec.damage() > 0 ? RADIUS.of(spec) : 0; }
    @Override boolean harmless(AbilitySpec spec) { return !KIND.of(spec).isEmpty(); }
    /** Never chosen while it is alive. */
    @Override public boolean ready(Actor self, Player target, AbilitySpec spec) { return false; }
    @Override public void use(Cast c) { c.fail(); }
    @Override public void gone(Actor self, AbilitySpec spec, boolean beaten) {
        MonsterCombat combat = self.combat;
        Location at = combat.floor(self.body.getLocation());
        if (!beaten || combat.sheltered(at)) return;
        Shape area = new Shape.Circle(VisualStage.v(at), RADIUS.of(spec));
        Touch touch = Touch.of(TOUCH.of(spec));
        double k = spec.damage() * self.strength();
        if (k > 0) combat.warn(UUID.randomUUID(), at.getWorld(), area, spec.windup(), self.palette.theme(), Danger.Tone.HARM);
        show(combat, "burst", at, new Swell(self.palette, self.size(), spec.windup()));
        combat.scene(() -> true).later(spec.windup(), () -> {
            if (k > 0) for (Player victim : combat.standing(at.getWorld(), area)) {
                combat.strikeOnceMore(self.body, victim, k);
                touch.impair(combat, self.body, victim, true);
                combat.shove(victim, at, .5, .3);
            }
            show(combat, "burst", at, new Pop(self.palette, touch, k > 0 ? RADIUS.of(spec) : 1.2 * self.size()));
            // Small ones that were born like this do not split again.
            if (!KIND.of(spec).isEmpty() && !self.summoned()) split(self, spec, at);
        });
    }
    private static void split(Actor self, AbilitySpec spec, Location at) {
        List<Player> near = self.combat.players(at, 24);
        int count = COUNT.whole(spec);
        for (int i = 0; i < count; i++) {
            V way = VfxMath.polar(1, i * Math.PI * 2 / count + .5, 0);
            Mob small = self.summon(KIND.of(spec), self.combat.floor(at.clone().add(way.x() * .8, .5, way.z() * .8)));
            if (small == null) small = self.summon(KIND.of(spec), at);
            if (small == null) continue;
            small.setVelocity(new Vector(way.x() * .3, .35, way.z() * .3));
            if (!near.isEmpty()) small.setTarget(near.getFirst());
        }
    }
    private static void show(MonsterCombat combat, String id, Location at, Effect effect) { combat.stage().show(UUID.randomUUID(), id, at, new Vector(0, 0, 1), effect, 0, VisualStage.SKILL); }

    /** Lumps roll together into a ball that grows and beats faster and faster. 9 models. */
    private static final class Swell implements Effect {
        private final Palette palette;
        private final double size;
        private final int ticks;
        Swell(Palette palette, double size, int ticks) { this.palette = palette; this.size = size; this.ticks = ticks; }
        @Override public int duration() { return ticks; }
        @Override public void frame(int age, Canvas c) {
            double t = age / (double) ticks, beat = Math.pow(Math.max(0, Math.sin(age * (.35 + .75 * t))), 2);
            double big = size * (.3 + .75 * smooth(t)) * (1 + .16 * beat), high = big * .5 + .4 * size * in(t);
            Quat turn = Quat.axis(V.UP, .5 + .12 * t * Math.sin(age * 2.3)).mul(Quat.axis(new V(1, 0, .4), .3 * t));
            c.model(0, beat > .55 ? palette.bright() : palette.stone(), new V(0, high, 0), big, turn);
            c.model(1, palette.glass(), new V(0, high, 0), big * 1.32, turn.mul(Quat.axis(V.UP, .5)));
            c.model(2, palette.stone(), new V(0, high, 0), new V(1.15, .5, .5).mul(big), turn.mul(Quat.axis(V.UP, .8)));
            for (int i = 0; i < 6; i++) {
                double near = smooth(span(age, i, ticks * .55 + i)), a = i * Math.PI / 3 + .8 * near;
                V at = VfxMath.polar((1.7 * (1 - near) + .1) * size + .55 * big * near, a, .1 + (high - .1 + .4 * big * Math.sin(i * 2.2)) * near);
                c.model(3 + i, i % 2 == 0 ? palette.stone() : palette.bright(), at, .3 * size, Quat.axis(scatter(c.seed(), i), age * .25 * (1 - near) + i));
            }
            if (age == 0) c.sound(Layer.WARNING, "entity.creeper.primed", .9f, .6f);
            if (age == ticks / 2) c.sound(Layer.WARNING, "entity.creeper.primed", .9f, .9f);
        }
    }
    /** 25 models. */
    private static final class Pop implements Effect {
        private final Palette palette;
        private final Touch touch;
        private final double radius;
        Pop(Palette palette, Touch touch, double radius) { this.palette = palette; this.touch = touch; this.radius = radius; }
        @Override public int duration() { return 19; }
        @Override public void frame(int age, Canvas c) {
            blast(c, 0, 9, new V(0, .25 * radius, 0), radius * .62, age / 17.0, palette.bright(), palette.glass(), palette.stone(), Palette.DARK);
            debris(c, 9, palette.stone(), 5, new V(0, .4, 0), .1 * Math.sqrt(radius) + .05, .42, age, .34 * (1 - span(age, 12, 19)) + .01);
            for (int i = 0; i < 3; i++) touch.adorn(c, 14 + i, VfxMath.polar(radius * .55, i * 2.1, 0), envelope(age, 3, 18, 8), age * .2 + i);
            ring(c, 17, palette.glass(), new V(0, .12, 0), V.UP, radius * out(span(age, 0, 5)), 8, .42 * (1 - span(age, 2, 12)) + .005, .39);
            if (age > 0) return;
            for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.textured(ParticleKind.BLOCK, palette.dust()), VfxMath.polar(radius * .5, i * .63, .5));
            wave(c, Layer.BODY, ParticleKind.DUST_PLUME, new V(0, .2, 0), 8, .22);
            c.sound(Layer.IMPACT, "entity.generic.explode", .7f, 1.1f);
            touch.sound(c, .5f, .8f);
        }
    }
}
