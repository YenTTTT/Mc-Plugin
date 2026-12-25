package com.customrpg.talents.series.dark;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.List;

import static com.customrpg.talents.series.dark.DarkVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Everything in this branch that was somebody's shadow: sewn to the ground, torn off, or standing up by itself. */
final class Shadows {
    private Shadows() {}

    /** The web of one player: a pinned shadow under every sewn enemy, and one seam through all of them. */
    static final class Threads implements Effect {
        private final Web web; private final Anchor anchor;
        Threads(Web web, Anchor anchor) { this.web = web; this.anchor = anchor; }
        @Override public int duration() { return VfxRuntime.MAX_DURATION; }
        @Override public double extent() { return 32; }
        @Override public int modelBudget() { return 64; }
        @Override public V offset() { return anchor.offset(); }
        @Override public V direction() { return V.FORWARD; }
        @Override public boolean done(int age) { return anchor.ended(); }

        /** How far beside its owner the shadow of a single enemy stands. */
        static double tear(Web.Knot knot) { return knot.width / 2 + 1.15; }
        /** How far a shadow has left the ground, 0 to 1. */
        private double up(Web.Knot knot) { return knot.alone ? smooth(span(knot.since, 0, Web.RISE)) : knot == web.single() ? smooth(web.torn) : 0; }
        /** The heart of a shadow that lies on the ground. */
        private static V chest(Web.Knot knot) { return knot.side.mul(.12 + knot.height * .56); }
        /** Where the seam ends: at the pin in its heart, or at its feet once it stands. */
        private V knot(Web.Knot knot) {
            return knot.at.sub(anchor.at()).add(chest(knot).lerp(knot.side.mul(knot.alone ? 0 : tear(knot)), up(knot))).add(new V(0, .06, 0));
        }

        @Override public void frame(int age, Canvas c) {
            if (web.night) return;
            // Between 18 models for one enemy, 34 for six and 59 for twelve: this picture is always there, and the skills need room too.
            int count = web.knots.size();
            int detail = web.plain ? count > 1 ? 0 : 2 : count > 3 ? 1 : count > 2 ? 2 : 3;
            for (Web.Knot knot : web.knots) shadow(c.child(knot.place, knot.at.sub(anchor.at()), V.FORWARD), knot, detail, age);
            List<Web.Knot> held = web.held(); Web.Knot single = web.single();
            for (int i = 1; i < held.size(); i++) seam(c, held.get(i).place * 8, knot(held.get(i - 1)), knot(held.get(i)), detail, held, i, Math.min(held.get(i - 1).since, held.get(i).since));
            if (single != null && web.torn > .05 && single.away < .5) seam(c, single.place * 8, single.at.sub(anchor.at()).add(new V(0, .06, 0)), knot(single), 2, List.of(single), 1, single.since);
            // Pain of the caster leaves along a thread of its own.
            for (int i = 0; i < web.pulses.size(); i++) if (web.pulses.get(i).from() == null) {
                Web.Pulse pulse = web.pulses.get(i); double t = web.now - pulse.born(), thin = .09 * (1 - span(t, Web.PULSE - 1, Web.PULSE + 3));
                V from = new V(0, .12, 0), to = knot(pulse.to());
                if (thin > .01) thread(c, 600 + i, HOT, from.lerp(to, span(t, 2, Web.PULSE + 2)), from.lerp(to, out(span(t, -1, Web.PULSE))), thin);
            }
        }

        /** How brightly a place on the seam glows: pain runs past it from one shadow to the other. */
        private double glow(List<Web.Knot> held, double place) {
            double light = 0;
            for (Web.Pulse pulse : web.pulses) {
                // Pain of the caster has a thread of its own.
                if (pulse.from() == null) continue;
                // Out of its own torn shadow it runs back to the owner.
                double from = pulse.from() == pulse.to() ? 1 : held.indexOf(pulse.from()), to = pulse.from() == pulse.to() ? 0 : held.indexOf(pulse.to());
                if (from < 0 || to < 0 || from == to) continue;
                double way = (place - from) / (to - from), t = web.now - pulse.born() - way * (Web.PULSE - 1);
                if (way >= 0 && way <= 1 && t >= 0) light = Math.max(light, 1 - t / 4);
            }
            return light;
        }
        /** Up to 6 slots, fewer when there are many. The fold between two shadows and the stitches that hold it. Pain lights them one after the other. */
        private void seam(Canvas c, int slot, V from, V to, int detail, List<Web.Knot> held, int place, int since) {
            V along = to.sub(from); double length = along.length();
            if (length < .5) return;
            int crowd = web.knots.size();
            if (detail > 0 && crowd < 8) strip(c, slot, INK, from.sub(new V(0, .03, 0)), from.lerp(to, out(span(since, 0, 6))).sub(new V(0, .03, 0)), .2, .02);
            int stitches = Math.clamp((int) Math.round(length / .8), 1, detail == 3 ? 5 : detail == 2 ? 4 : detail == 1 && crowd < 6 ? 2 : 1);
            V side = V.UP.cross(along).unit();
            for (int i = 0; i < stitches; i++) {
                double t = (i + .5) / stitches, sewn = pop(span(since, 2 + i * 1.3, 6 + i * 1.3)), light = glow(held, place - 1 + t), wide = .12 + .07 * light;
                if (sewn < .05) continue;
                V at = from.lerp(to, t).add(side.mul(i % 2 == 0 ? .04 : -.04)).add(new V(0, .03 + .26 * light, 0)), way = along.unit().add(side.mul(i % 2 == 0 ? .28 : -.28));
                c.model(slot + 1 + i, light > .2 ? HOT : THREAD, at, new V(wide, wide * .7, Math.min(stitches == 1 ? 1.7 : 1.05, length / stitches * .58) * sewn), Quat.look(way));
            }
        }

        private void shadow(Canvas c, Web.Knot k, int detail, int age) {
            // Moving models are sent every second tick. Sharp movements step with that, so that all parts of a figure stay together.
            int odd = (int) (web.now & 1), wounded = k.wounded - odd, since = k.since - odd;
            boolean single = k == web.single(), hurt = wounded < 4;
            double up = up(k), grown = k.alone || !k.holds() ? 1 : pop(span(since, 0, 6)), gone = k.holds() ? 0 : in(span(k.loose - odd, 0, Web.FADE));
            double jerk = wounded >= 0 && wounded < 9 ? Math.sin(wounded * 1.9) * (1 - wounded / 9.0) : 0, lash = 0;
            // The torn shadow strikes its owner when it hands the pain back.
            for (Web.Pulse pulse : web.pulses) if (pulse.from() == k && pulse.to() == k) lash = Math.max(lash, swell(span(web.now - odd - pulse.born(), 0, Web.PULSE + 4)));
            double tall = k.height * (.95 + .05 * up) * Math.max(0, grown) * (1 - gone) * (1 - smooth(k.away)), wide = k.height * Math.clamp(k.width / k.height * 3, .9, 2) * (1 - .6 * gone);
            V feet = k.side.mul(k.alone ? 0 : .12 + (tear(k) - .12) * up).add(new V(0, .035 + .008 * (k.place % 4), 0));
            // It hangs from its thread like a puppet, sways, and leans over to its owner.
            double toOwner = Math.signum(V.UP.cross(k.front).dot(k.side)), sway = Math.sin(age * .11 + k.seed) * .06 * up + jerk * (up > 0 ? .14 : .07) + toOwner * lash * .42;
            Quat plane = Puppet.lying(k.side).slerp(Puppet.upright(k.front), up).mul(Quat.axis(V.FORWARD, sway));
            Puppet p = new Puppet(c, 0, feet, plane, wide, Math.max(.02, tall));
            p.thick = .03; p.edge = hurt ? .07 : .04; p.rim = hurt ? HOT : SEAM;
            if (tall > .05) {
                double limp = .22 + .05 * Math.sin(age * .13 + k.seed * .3), bow = ((k.alone ? .34 : .18) + .1 * jerk) * up + sway * .5;
                if (single && up > 0) p.body(bow, limp + (toOwner < 0 ? 1.5 * lash : 0), limp + (toOwner > 0 ? 1.5 * lash : 0), .1 + .04 * jerk, detail == 3);
                else if (detail > 1) p.shade(bow); else p.blot(detail > 0 || k.cut);
            }
            pin(c, p, k, since, detail, up, jerk, hurt);
            if (k.since == 3 && !k.alone && k.holds()) { c.sound(Layer.IMPACT, "block.tripwire.attach", .5f, 1.3f); c.sound(Layer.BODY, "item.trident.hit_ground", .2f, 1.9f); }
            if (k.wounded == 1) for (int i = 0; i < 3; i++) c.point(Layer.OUTLINE, Paint.dust(0xB07CFF, .9f), new V(.35 * jitter(k.seed + age, i), k.height * (.35 + .25 * i), .35 * jitter(k.seed + age, i + 5)));
        }
        /** 2 slots, without the head when there are many. The pin that holds it: driven in from above, shaken by every blow, and working loose as time runs out. */
        private void pin(Canvas c, Puppet p, Web.Knot k, int since, int detail, double up, double jerk, boolean hurt) {
            double size = Math.clamp(k.height / 1.8, .8, 2), late = k.alone ? 0 : in(1 - k.left(web.now));
            double lifted = k.holds() ? k.alone ? 0 : 1.4 * (1 - in(span(since, 0, 3))) + .14 * late : 1.3 * out(span(k.loose, 0, 7)), shown = (k.holds() ? 1 : 1 - in(span(k.loose, 3, 8))) * (1 - k.away * (k.low > web.now ? 1 : up));
            if (shown < .05) return;
            V lying = k.side.mul(.3 + .55 * late + .25 * jerk).add(V.UP).unit(), stuck = k.front.add(new V(0, .45, 0)).add(k.side.mul(.2 * jerk)).unit();
            V way = lying.lerp(stuck, up).unit(), hole = chest(k).add(new V(0, .03, 0)).lerp(p.at(0, .56), up).add(way.mul(lifted * size));
            Look head = hurt || k.since < 5 ? HOT : WEEP; Quat turn = Quat.stand(way).mul(Quat.axis(new V(1, 1, .4), .8));
            double length = .74 * size * shown;
            c.beam(31, HOT, hole, hole.add(way.mul(length)), (detail > 1 ? .05 : .065) * size);
            if (detail > 1) c.model(30, head, hole.add(way.mul(length)), .16 * size * shown, turn);
        }
    }

    /** The caster's own shadow runs ahead over the ground, stands up where the way ends, and waits to change places. */
    static final class Shade extends TrackedEffect {
        private int stood = -1, swapped = -100, seen;
        Shade(Anchor anchor, int ticks) { super(anchor, ticks, 10); }
        @Override public int modelBudget() { return 40; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase >= 1 && stood < 0) stood = age;
            if (anchor.phase >= 2 && anchor.phase != seen) { seen = anchor.phase; swapped = age; }
            double up = stood < 0 ? 0 : pop(span(age - stood, 0, 8)), fall = in(closing), twist = span(age - swapped, 0, 6);
            double tall = 1.85 * (.15 + .85 * out(span(age, 0, 4))) * (1 - .97 * fall), wide = 1.85 * (1 + .5 * fall) * (swapped > 0 ? .25 + .75 * pop(twist) : 1);
            Puppet.Pose pose = Puppet.Pose.run(age * .95).toward(Puppet.Pose.stand(age), smooth(span(up, 0, 1)));
            Quat plane = Puppet.lying(V.FORWARD).slerp(Puppet.upright(new V(0, 0, -1)), up);
            Puppet p = new Puppet(c, 0, new V(0, .05, -.75 * (1 - up)), plane, wide, tall);
            p.thick = .045;
            p.tailor(pose);
            // While it runs it stretches away from the feet of whoever sent it; then it snaps loose.
            double loose = stood < 0 ? 0 : in(span(age - stood, 0, 4));
            if (swapped < 0 && loose < 1 && anchor.offset().length() > 1) {
                V back = new V(0, .04, -anchor.offset().length() * (1 - loose)), feet = new V(0, .04, -.5 * (1 - loose));
                strip(c, 34, INK, back, back.lerp(feet, .55), .3, .02); strip(c, 35, INK, back.lerp(feet, .45), feet, .42, .02);
                if (stood < 0 && age % 2 == 0) c.point(Layer.BODY, Paint.dust(0x7A3FD0, .9f), new V(.3 * Math.sin(age), .1, -.4));
            }
            if (age == 0) { c.sound(Layer.IMPACT, "entity.phantom.flap", .7f, 1.5f); c.sound(Layer.BODY, "block.wool.break", .6f, .7f); }
            if (age == stood) { c.sound(Layer.IMPACT, "item.armor.equip_leather", .8f, .6f); for (int i = 0; i < 8; i++) c.point(Layer.BODY, Paint.dust(0x7A3FD0, 1.1f), VfxMath.polar(.5, i * .8, .1)); }
        }
    }

    /** An echo of the caster. It bows to whoever it copies, then does the same thing; copies of its outline ripple away. */
    static final class Echo extends TrackedEffect {
        /** Ticks between a skill and its repetition, how long the gesture leads, and how long it stays after its last one. */
        static final int DELAY = 10, GESTURE = 5, BOW = 8;
        private int acted = -100, seen;
        Echo(Anchor anchor, int ticks) { super(anchor, ticks, 12); }
        @Override public int modelBudget() { return 44; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; acted = age; }
            int t = age - acted;
            double rise = pop(span(age, 0, 12)), fall = in(closing), strike = t < 14 ? smooth(span(t, 0, 3)) * (1 - smooth(span(t, 7, 14))) : 0;
            Puppet.Pose calm = Puppet.Pose.stand(age), thrown = new Puppet.Pose(.28, .1, 1.75, -.1, -1.2, -.5, .5, -.3, -.35, -.15, .3, -1.3);
            Puppet p = new Puppet(c, 0, new V(0, .03, 0), Puppet.upright(new V(0, 0, -1)), 1.85 * (1 + .35 * fall), Math.max(.02, 1.85 * rise * (1 - fall)));
            p.thick = .05;
            p.tailor(calm.toward(thrown, strike));
            // Echoes: its outline leaves it twice, larger and thinner each time.
            if (t >= GESTURE - 2 && t < GESTURE + 9) for (int i = 0; i < 2; i++) {
                double out = out(span(t, GESTURE - 2 + i * 2, GESTURE + 7 + i * 2)), thin = .06 * (1 - out);
                if (out <= 0 || thin < .006) continue;
                double s = 1 + out * (.7 + .25 * i);
                for (int j = 0; j < 4; j++) {
                    double a = j * Math.PI / 2 + Math.PI / 4;
                    V mid = new V(0, .95, -.05 - .25 * out);
                    c.beam(32 + i * 4 + j, THREAD, mid.add(new V(Math.sin(a) * .75 * s, Math.cos(a) * 1.1 * s, 0)), mid.add(new V(Math.sin(a + Math.PI / 2) * .75 * s, Math.cos(a + Math.PI / 2) * 1.1 * s, 0)), thin);
                }
            }
            if (age == 0) { c.sound(Layer.IMPACT, "block.sculk_shrieker.shriek", .35f, 1.5f); c.sound(Layer.BODY, "entity.illusioner.mirror_move", .6f, .7f); }
            if (t == 0) c.sound(Layer.IMPACT, "entity.illusioner.prepare_mirror", .6f, 1.4f);
        }
    }

    /** The shadow of an enemy is pulled up behind it by strings, and strikes its own master with needles for fingers. */
    static final class Servant extends TrackedEffect {
        static final int RISE = 12, GAP = 9, LAST = 4;
        static int tick(int blow, int strikes) { return RISE + (blow - 1) * GAP + (blow == strikes ? LAST : 0); }
        static int ticks(int strikes) { return tick(strikes, strikes) + 1; }
        /** The number of the blow that lands on this tick, or 0. */
        static int blow(int tick, int strikes) { for (int i = 1; i <= strikes; i++) if (tick(i, strikes) == tick) return i; return 0; }
        private final int strikes; private final boolean faint;
        /** A faint one, sent by an echo, has no strings and no bright edges. */
        Servant(Anchor anchor, int strikes, boolean faint) { super(anchor, ticks(strikes) + 14, 13); this.strikes = strikes; this.faint = faint; }
        @Override public V direction() { return null; }
        @Override public int modelBudget() { return 56; }
        @Override protected void draw(int age, double closing, Canvas c) {
            double h = anchor.value, rise = out(span(age, 3, RISE - 2)), limp = 1 - smooth(span(age, RISE - 5, RISE)), drop = in(closing);
            double stand = 1.05 + h * .12;
            V feet = new V(0, .03, stand), hips = feet.add(new V(Math.sin(age * .12) * .05, h * .34 * rise * (1 - drop), .12));
            V chest = hips.add(new V(0, h * .3 * rise * (1 - drop), -.18 - .25 * limp)), neck = chest.add(new V(0, h * .1 * rise * (1 - drop), -.16));
            Puppet p = new Puppet(c, 0, V.ZERO, Puppet.upright(new V(0, 0, -1)), 1, 1);
            p.thick = .07; p.edge = .045; p.bare = faint;
            // The body: a long narrow trunk that comes out of the ground in strips.
            p.slab(hips, chest.add(new V(0, h * .08 * rise, 0)), h * .19, true);
            for (int i = -2; i <= 2; i += i == -1 ? 2 : 1) {
                double s = i * .13 * h, ragged = .12 * Math.sin(age * .25 + i * 1.7) * (1 - drop);
                p.slab(chest.add(new V(s * .5, h * .06 * rise, .02 * Math.abs(i))), feet.add(new V(s * (.9 + .5 * drop) + ragged, 0, .05 * i)), h * (Math.abs(i) == 1 ? .13 : .1), Math.abs(i) == 2);
            }
            // A drooping head with two thin eyes.
            double nod = .9 * limp + .08 * Math.sin(age * .3);
            V top = neck.add(new V(0, h * .2 * Math.cos(nod), -h * .2 * Math.sin(nod)));
            if (rise > .2 && drop < .8) {
                p.slab(neck, top, h * .15, true);
                p.slab(neck.lerp(top, .55), top.add(new V(0, h * .09, .02)), h * .085, true);
                if (age > RISE - 5) for (int s = -1; s <= 1; s += 2) c.model(s < 0 ? 40 : 41, HOT, neck.lerp(top, .5).add(new V(s * h * .035, 0, -.06)), new V(h * .035, h * .014, .04), Quat.axis(V.FORWARD, s * -.35));
            } else p.skip(4);
            arms(c, p, chest, h, age, rise, drop);
            if (!faint) strings(c, chest, top, h, age, drop);
            if (age == 0) { c.sound(Layer.WARNING, "block.sculk.spread", .8f, .6f); c.sound(Layer.BODY, "item.crossbow.loading_middle", .6f, .6f); }
            if (age == RISE - 5) c.sound(Layer.IMPACT, "item.crossbow.loading_end", .7f, .6f);
            int blow = blow(age, strikes);
            if (blow > 0) {
                c.sound(Layer.IMPACT, blow == strikes ? "item.trident.hit" : "entity.player.attack.sweep", .7f, blow == strikes ? .6f : 1.2f + blow * .06f);
                for (int i = 0; i < 6; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed() + age, i)), new V(0, h * .35, -.1));
            }
        }
        private V handA = V.ZERO, handB = V.ZERO;
        /** Both arms: shoulder, elbow, hand and three needles each. They take turns; the last blow uses both. */
        private void arms(Canvas c, Puppet p, V chest, double h, int age, double rise, double drop) {
            for (int s = -1; s <= 1; s += 2) {
                double raised = 0, down = 0;
                for (int b = 1; b <= strikes; b++) {
                    int at = tick(b, strikes);
                    if (b < strikes && (b % 2 == 0) != (s > 0)) continue;
                    // Up for five ticks, down in two, and it rests there for a moment.
                    raised = Math.max(raised, smooth(span(age, at - 8, at - 3)) * (age <= at + 5 ? 1 : 0));
                    down = Math.max(down, in(span(age, at - 3, at)) * (1 - smooth(span(age, at + 2, at + 6))));
                }
                V shoulder = chest.add(new V(s * h * .13, h * .06 * rise, 0));
                V hang = shoulder.add(new V(s * h * .07, -h * .42 * rise, -.1)), high = shoulder.add(new V(s * h * .28, h * .3, -.15)), low = new V(-s * h * .16, h * .16, -.75);
                V hand = hang.lerp(high, raised).lerp(low, down).add(new V(0, -h * .3 * drop, 0));
                V elbow = shoulder.lerp(hand, .5).add(new V(s * h * (.1 + .09 * raised), h * (-.02 + .1 * raised), .12));
                if (s < 0) handA = hand; else handB = hand;
                if (rise < .3 || drop > .85) { p.skip(10); continue; }
                p.slab(shoulder, elbow, h * .065, false); p.slab(elbow, hand, h * .055, true);
                V point = hand.sub(elbow).unit().lerp(new V(0, -1, -.4), .35 + .3 * down).unit();
                for (int f = -1; f <= 1; f++) {
                    V way = VfxMath.rotate(point, V.FORWARD, f * .28 * (1 - .4 * down));
                    p.slab(hand, hand.add(way.mul(h * .2)), h * .03, false);
                }
                // The path of the claws hangs in the air for a moment.
                if (down > .05) {
                    for (int f = 0; f < 3; f++) c.beam((s < 0 ? 44 : 48) + f, HOT, high.lerp(low, Math.max(0, down - .55)).add(new V(s * .1 * f, -.12 * f, -.1)), high.lerp(low, down).add(new V(s * .1 * f, -h * .18 - .12 * f, -.1)), .05 * down);
                }
            }
        }
        /** Threads from above hold it, and cut when it is done. */
        private void strings(Canvas c, V chest, V top, double h, int age, double drop) {
            double down = out(span(age, 0, 4));
            V bar = new V(0, h * 1.62 + 5 * (1 - down), 1.05 + h * .12);
            if (drop > .4) return;
            V[] ends = {top, handA, handB, chest};
            for (int i = 0; i < ends.length; i++) {
                V from = bar.add(new V(i == 1 ? -h * .22 : i == 2 ? h * .22 : 0, 0, i == 3 ? .25 : 0));
                c.beam(52 + i, THREAD, from, from.lerp(ends[i], down), .022);
            }
            double tilt = .16 * Math.sin(age * .35);
            c.model(56, STONE, bar, new V(h * .55, .07, .12), Quat.axis(V.FORWARD, tilt)); c.model(57, STONE, bar, new V(.12, .07, h * .3), Quat.axis(V.FORWARD, tilt));
        }
    }

    /** The shadow of a friend stands behind them, and whatever they strike it strikes as well. */
    static final class Lent extends TrackedEffect {
        /** Ticks until it stands, and from a blow of the friend to its own. */
        static final int RISE = 8, REACH = 4;
        private final Anchor aim; private final int place; private int seen, struck = -100;
        /** The anchor stays on the friend; its phase counts the blows and its value is the share of blows that are left. An echo's one stands on the other side. */
        Lent(Anchor anchor, Anchor aim, int ticks, boolean echo) { super(anchor, ticks + 10, 10); this.aim = aim; place = echo ? 1 : -1; }
        @Override public int modelBudget() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; struck = age; }
            int t = age - struck;
            double up = pop(span(age, 1, RISE)) * (1 - in(closing)), reach = out(span(t, 0, REACH)) * (1 - smooth(span(t, REACH + 2, REACH + 8))), lunge = struck < 0 ? 0 : reach;
            V goal = Frame.facing(anchor.at(), anchor.direction() == null ? V.FORWARD : anchor.direction(), 0).local(aim.at());
            V home = new V(place * 1.1, .03, -.8), way = new V(goal.x(), 0, goal.z()).sub(new V(home.x(), 0, home.z())), 
                    // Never past the eyes of the friend.
                    feet = home.add(way.unit().mul(Math.min(.7, way.length() * .3) * lunge));
            // It is thinner after every blow.
            double tall = 2.05, wide = tall * (.62 + .38 * anchor.value), lean = .3 * lunge;
            V face = V.FORWARD.lerp(way.unit(), lunge * .6).unit();
            Quat plane = Puppet.lying(new V(0, 0, -1)).slerp(Puppet.upright(face), Math.clamp(up, 0, 1)).mul(Quat.axis(new V(1, 0, 0), lean));
            Puppet p = new Puppet(c, 0, feet, plane, wide, Math.max(.02, tall * Math.min(1, .25 + up)) * (1 - in(closing)));
            p.thick = .045; p.edge = t < REACH + 3 ? .07 : .045; p.rim = t < REACH + 3 ? HOT : SEAM;
            double breath = .04 * Math.sin(age * .13);
            if (closing < .9) p.body(.06 + breath, place > 0 ? 0 : .25 + breath, place > 0 ? .25 + breath : 0, .1 + .35 * lunge, false);
            // It is still joined to the feet it belongs to.
            strip(c, 27, INK, new V(0, .04, -.1), feet.add(new V(0, .01, 0)), .3 * (1 - in(closing)), .025);
            for (int s = -1; s <= 1; s += 2) if (up > .8) c.model(s < 0 ? 28 : 29, HOT, p.at(s * .05, .9, .05), new V(.07, .03, .04), plane.mul(Quat.axis(V.FORWARD, s * -.35)));
            // Whatever its friend holds, the shadow of it is a blade: lifted, brought down, and as long as the way is far.
            double cut = in(span(t, 1, REACH)) * (1 - smooth(span(t, REACH + 3, REACH + 9))), heave = swell(span(t, -1, REACH));
            V shoulder = p.at(-.15 * place, .72, .05), rest = p.at(-.3 * place, .42, .22), hand = rest.lerp(shoulder.add(goal.sub(shoulder).unit().mul(.75)), Math.max(cut, heave * .6)).add(new V(0, .5 * heave * (1 - cut), 0));
            V point = new V(0, 1, .25).lerp(new V(0, .8, -.9), heave * (1 - cut)).lerp(goal.sub(hand).unit(), cut).unit(); double length = 1.25 + (Math.max(1.25, goal.sub(hand).length() + .35) - 1.25) * cut;
            if (up > .5 && closing < .6) {
                p.slab(shoulder, hand, .13, false);
                p.slab(hand, hand.add(point.mul(length)), .17, true); p.slab(hand.add(point.mul(length * .97)), hand.add(point.mul(length + .16)), .09, true);
                V bar = face.cross(point).length() < .1 ? V.UP : point.cross(face).unit();
                p.slab(hand.sub(bar.mul(.22)).add(point.mul(.08)), hand.add(bar.mul(.22)).add(point.mul(.08)), .1, false);
            }
            // Three tears where it went through.
            V across = V.UP.cross(goal.sub(shoulder)).unit();
            if (t >= REACH && t < REACH + 7) for (int f = 0; f < 3; f++) dash(c, 24 + f, HOT, goal.add(new V(0, .28 * (f - 1), 0)).sub(goal.sub(shoulder).unit().mul(.35)), across.add(new V(0, .5, 0)), 1.1 * swell(span(t, REACH - 1, REACH + 7)), .06);
            if (age == 0) { c.sound(Layer.WARNING, "block.sculk.spread", .7f, .8f); c.sound(Layer.BODY, "item.armor.equip_leather", .7f, .6f); }
            if (t == 0) c.sound(Layer.BODY, "entity.phantom.flap", .5f, 1.4f);
            if (t == REACH) { c.soundAt(Layer.IMPACT, goal, "item.trident.hit", .55f, 1.4f); c.soundAt(Layer.BODY, goal, "block.wool.break", .6f, 1.2f); for (int i = 0; i < 6; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed() + age, i)), goal); }
        }
    }
}
