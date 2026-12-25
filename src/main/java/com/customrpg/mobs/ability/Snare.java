package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import com.customrpg.mobs.combat.Shape;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Throws a net, or lets roots or chains come out of the ground. Whoever is still in the circle cannot walk for a while. */
final class Snare extends Ability {
    private static final Key.Number RADIUS = new Key.Number("radius", 1.8, 1.2, 3.5), HOLD = new Key.Number("hold", 1.5, .5, 2);
    private static final Key.Word FORM = new Key.Word("form", "web", "roots", "chains");
    Snare() { super("snare", new Usual(12, 2, 14, 18, .4), RADIUS, HOLD, FORM, TOUCH); }
    @Override double reach(AbilitySpec spec) { return 24; }
    @Override double escape(AbilitySpec spec) { return RADIUS.of(spec); }
    @Override boolean harmless(AbilitySpec spec) { return true; }
    @Override public void use(Cast c) {
        double radius = RADIUS.of(c.spec);
        int notice = Cast.notice(radius), hold = HOLD.ticks(c.spec);
        Anchor[] spot = new Anchor[1];
        c.hold();
        c.pose("snare_call", new Pose.Beckon(c));
        c.aim(c.windup, notice, () -> new Shape.Circle(c.prey(24), radius), area -> {
            spot[0] = new Anchor(area.at());
            V hand = VisualStage.v(c.self.body.getLocation()).add(new V(0, 2 * c.self.size(), 0)).sub(area.at());
            c.show("snare", area.at(), V.FORWARD, switch (FORM.of(c.spec)) {
                case "roots" -> new Roots(spot[0], c, radius, notice, hold);
                case "chains" -> new Chains(spot[0], c, radius, notice, hold);
                default -> new Web(spot[0], c, radius, notice, hold, hand);
            });
        }, area -> {
            boolean[] caught = {false};
            c.strike(area, 1, victim -> caught[0] |= c.combat.root(victim, hold));
            if (caught[0]) spot[0].phase = 1; else spot[0].end();
            c.recover(8);
        });
    }

    /** What all three share: they close on the tick of the strike and hold on for as long as somebody is caught. */
    private abstract static class Trap extends TrackedEffect {
        final Palette palette;
        final Touch touch;
        final double radius;
        final int notice;
        private final String sound;
        Trap(Anchor spot, Cast c, double radius, int notice, int hold, String sound) {
            super(spot, notice + hold + 8, 8);
            palette = c.palette; touch = c.touch; this.radius = radius; this.notice = notice; this.sound = sound;
        }
        @Override protected final void draw(int age, double closing, Canvas c) {
            double near = span(age, 0, notice), shut = out(span(age, notice - 1, notice + 2)), struggle = anchor.phase == 1 ? .06 * Math.sin(age * 1.6) : 0;
            weave(c, age, near, shut, struggle, 1 - in(closing));
            if (age == 0) c.sound(Layer.WARNING, sound, .7f, .7f);
            if (age != notice) return;
            c.sound(Layer.IMPACT, sound, 1, .5f);
            touch.sound(c, .4f, 1);
            for (int i = 0; i < 6; i++) touch.mote(c, VfxMath.polar(radius * .6, i * Math.PI / 3, .3), V.UP, .06);
        }
        /** @param near 0 to 1 until the strike; @param shut 0 to 1 at the strike; @param left 1, then 0 while it vanishes */
        abstract void weave(Canvas c, int age, double near, double shut, double struggle, double left);
    }
    /** A net tumbles through the air, opens, and hangs over whoever it catches like a tent. 21 models. */
    private static final class Web extends Trap {
        private final V hand;
        Web(Anchor spot, Cast c, double radius, int notice, int hold, V hand) { super(spot, c, radius, notice, hold, "entity.spider.step"); this.hand = hand; }
        @Override void weave(Canvas c, int age, double near, double shut, double struggle, double left) {
            double open = .12 + .88 * smooth(near), spin = age < notice ? near * 2.4 : 2.4, caught = anchor.phase * shut;
            V middle = hand.mul(1 - near).add(new V(0, Math.sin(Math.PI * near) * 2.2 + (1 - caught) * .12 + caught * 1.95, 0));
            double rim = radius * open * (1 - .42 * caught) * left, rimHigh = middle.y() * (1 - shut) + .06;
            V last = null;
            for (int i = 0; i <= 6; i++) {
                double a = spin + i * Math.PI / 3;
                V edge = new V(middle.x(), rimHigh + .2 * Math.sin(near * Math.PI) * Math.sin(a * 2 + age * .4), middle.z()).add(VfxMath.polar(rim, a, 0));
                if (i < 6) {
                    V half = middle.lerp(edge, .5).add(VfxMath.polar((.28 * caught + struggle) * left, a, .28 * caught));
                    c.beam(i, palette.bright(), middle, half, .065 * left);
                    c.beam(6 + i, palette.bright(), half, edge, .055 * left);
                    if (i % 2 == 0) c.model(18 + i / 2, palette.stone(), edge, .2 * left, Quat.axis(V.UP, a));
                }
                if (last != null) c.beam(11 + i, palette.bright(), last, edge, .05 * left);
                last = edge;
            }
        }
    }
    /** Six roots feel their way out of the ground and close above the head. 18 models. */
    private static final class Roots extends Trap {
        Roots(Anchor spot, Cast c, double radius, int notice, int hold) { super(spot, c, radius, notice, hold, "entity.creaking.twitch"); }
        @Override void weave(Canvas c, int age, double near, double shut, double struggle, double left) {
            double tight = anchor.phase == 1 ? .42 : .8;
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + .25 * jitter(c.seed(), i), tall = (.25 + .55 * near + (1.5 + .4 * noise(c.seed(), i)) * shut) * left, sway = .07 * Math.sin(age * .6 + i * 2) + struggle;
                V foot = VfxMath.polar(radius * (.95 - (.95 - tight) * shut * .5), a, -.1), knee = VfxMath.polar(radius * (1 - (1 - tight) * shut) + sway, a + sway, tall * .55),
                        tip = VfxMath.polar(radius * (.85 - .72 * shut) + sway, a + .35 * shut, tall);
                c.beam(i * 3, palette.stone(), foot, knee, .24 * left);
                c.beam(i * 3 + 1, palette.stone(), knee, knee.lerp(tip, .6), .17 * left);
                c.beam(i * 3 + 2, palette.bright(), knee.lerp(tip, .55), tip, .09 * left);
            }
        }
    }
    /** Four stakes rise around the circle, and their chains snap shut around the waist. 20 models. */
    private static final class Chains extends Trap {
        Chains(Anchor spot, Cast c, double radius, int notice, int hold) { super(spot, c, radius, notice, hold, "block.chain.place"); }
        @Override void weave(Canvas c, int age, double near, double shut, double struggle, double left) {
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + .4, tall = (.25 + .65 * out(near)) * left;
                V foot = VfxMath.polar(radius, a, -.1), top = foot.add(VfxMath.polar(.18, a, tall)), waist = VfxMath.polar(.32 + struggle, a, anchor.phase == 1 ? 1.05 : .12);
                column(c, i, i % 2 == 0 ? palette.stone() : Palette.DARK, foot, top.sub(foot), tall + .15, .2, a);
                V end = top.lerp(waist, shut);
                if (end.sub(top).length() > .08 && left > .1) chain(c, 4 + i * 4, top, end, 4, .22 * (1 - shut) + Math.abs(struggle), .5 * left);
                else c.model(4 + i * 4, palette.bright(), top.add(new V(0, .1, 0)), .16 * left + .01, Quat.axis(V.UP, age * .2));
            }
        }
    }
}
