package com.customrpg.talents.series.weapon;

import com.customrpg.talents.series.weapon.Arms.Pose;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.weapon.Arms.*;
import static com.customrpg.talents.series.weapon.WeaponVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Motions and pictures of the sickle on its chain, the borrowed weapon, the ride on the great sword, and the changed old skills. */
final class ArtsVfx {
    private ArtsVfx() {}
    /** The right hand, low enough that nothing leaving it crosses the eyes. */
    static V hand(Anchor body) { return stance(body).point(new V(-.6, 1.0, .4)); }
    private static double flatAngle(V way) { return Math.atan2(way.x(), way.z()); }

    // ---- the sickle on its chain

    static final class Chained extends Stage {
        static final int WIND = 4, OUT = 1, TAUT = 2, LOOSE = 3, CUT = 4, SWEEP = 8;
        private static final int LINKS = 22, FALL = 9, MOST = 70;
        private final Anchor body, head; private final Strikes strikes; private final int tint;
        private int loose = -1, taut = -1; private V let;
        /** The head is where the sickle is; its phase says what the chain does. */
        Chained(Anchor stage, Anchor body, Anchor head, Strikes strikes, int tint) { super(stage, MOST); this.body = body; this.head = head; this.strikes = strikes; this.tint = tint; }
        /** Whirled once beside the hand, then blade first. */
        static Motion flight(Anchor body, Anchor head) {
            return t -> {
                Frame frame = stance(body);
                if (t < WIND) {
                    double a = -1.2 + t * 1.7;
                    V axis = new V(0, Math.cos(a), Math.sin(a));
                    return new Pose(frame.point(new V(-.95, 1.05, .35).add(axis.mul(.7))), frame.rotation().mul(orient(axis, new V(1, 0, 0))), .4 + .5 * pop(span(t, 0, WIND)));
                }
                V way = head.direction();
                return new Pose(head.at().sub(way.mul(.7)), orient(way, V.UP.cross(way).add(V.UP.mul(.5))).mul(Quat.axis(V.UP, .5 * Math.sin(t * .9))), .95);
            };
        }
        /** Around the enemy, with the point back toward the hand. */
        static Motion hooked(Anchor body, Anchor prey) {
            return t -> {
                V way = prey.at().sub(hand(body)), flat = new V(way.x(), 0, way.z()).unit(), side = V.UP.cross(flat);
                return new Pose(prey.at().sub(flat.mul(.75)).add(side.mul(.5)).add(new V(0, .05 * Math.sin(t * 2.4), 0)), orient(flat, V.UP), 1);
            };
        }
        /** From the left to the right through whoever stands there, with the arm of its owner as the middle. */
        static Motion slash(Pose from, V prey, V way) {
            V flat = new V(way.x(), 0, way.z()).unit(), pivot = prey.sub(flat.mul(1.75)).sub(new V(0, .12, 0));
            double middle = flatAngle(flat);
            return t -> {
                double u = span(t, 1, SWEEP), a = middle + 1.35 - 2.7 * smooth(u);
                V out = VfxMath.polar(1, a, 0), ahead = VfxMath.polar(1, a - Math.PI / 2, 0);
                Pose pose = new Pose(pivot.add(out.mul(1.35)).add(new V(0, .18 * Math.cos(Math.PI * u), 0)), orient(out, ahead.cross(out)), 1.05);
                return t < 2 ? from.mix(pose, out(t / 2)) : pose;
            };
        }
        @Override public boolean done(int age) { return super.done(age) || loose >= 0 && age - loose > FALL; }
        @Override public void frame(int age, Canvas c) {
            strikes.draw(c, LINKS, age);
            V hand = here(c, hand(body));
            if (age == 0) { c.sound(Layer.WARNING, "item.armor.equip_chain", .9f, 1.3f); c.sound(Layer.WARNING, "block.chain.place", .8f, 1.5f); }
            if (age == 2) c.sound(Layer.BODY, "entity.player.attack.sweep", .4f, 1.8f);
            if (head.phase == 0) return;
            if (age <= WIND + 1) { c.sound(Layer.IMPACT, "item.trident.throw", .6f, 1.5f); c.sound(Layer.BODY, "block.chain.fall", .9f, 1.2f); }
            if (head.phase == TAUT && taut < 0) {
                taut = age;
                V at = here(c, head.at());
                burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 12, .3);
                c.soundAt(Layer.IMPACT, at, "item.trident.hit", .9f, 1.3f); c.soundAt(Layer.IMPACT, at, "block.chain.hit", 1, .7f);
            }
            if (head.phase == LOOSE && loose < 0) { loose = age; let = head.at(); c.soundAt(Layer.BODY, hand, "block.chain.break", .7f, 1); }
            int slack = loose < 0 ? 0 : age - loose;
            if (slack > FALL) return;
            if (taut >= 0 && loose < 0 && (age - taut) % 4 == 2) c.sound(Layer.BODY, "block.chain.step", .8f, .8f + .03f * (age - taut));
            V end = here(c, let != null ? let : head.at().sub(head.phase == TAUT ? head.at().sub(hand(body)).unit().mul(1.2) : head.direction().mul(1.8))), line = end.sub(hand);
            double length = line.length();
            if (length < .4) return;
            // Every link keeps its size: a longer chain has more of them.
            int links = Math.clamp((int) Math.round(length / .62), 2, LINKS);
            V side = V.UP.cross(line).unit();
            double wave = head.phase == OUT ? .34 : head.phase == TAUT ? .16 * Math.exp(-(age - taut) * .5) : 0;
            V before = hand;
            for (int i = 1; i <= links; i++) {
                double u = i / (double) links, swing = Math.sin(Math.PI * u) * wave;
                V at = hand.lerp(end, u).add(side.mul(swing * Math.sin(u * 7 - age * 1.7))).add(V.UP.mul(swing * .7 * Math.cos(u * 6 - age * 1.7)));
                // Let go: it drops link by link, the farthest first.
                double drop = slack == 0 ? 0 : in(span(slack + 2 * u, 1, FALL));
                at = new V(at.x(), Math.max(at.y() - 1.6 * drop, Math.min(at.y(), .08)), at.z());
                V run = at.sub(before);
                if (run.length() > .02) c.model(i - 1, LINK, before.lerp(at, .5), new V(1.15, run.length() * 1.05, 1.15).mul(1 - .9 * span(slack, FALL - 4, FALL)), Quat.stand(run).mul(Quat.axis(V.UP, i % 2 * Math.PI / 2)));
                before = at;
            }
            if (head.phase == TAUT && age % 2 == 0) for (int i = 0; i < 3; i++) c.point(Layer.BODY, Paint.spark(line.mul(-1).unit().add(scatter(c.seed() + age, i).mul(.5))), hand.lerp(end, .3 + .3 * i));
        }
    }
    /** The cut of the meeting. */
    static final class Reap extends Stage {
        private final Motion slash; private final int tint;
        Reap(Anchor stage, Motion slash, int tint) { super(stage, Chained.SWEEP + 8); this.slash = slash; this.tint = tint; }
        @Override public void frame(int age, Canvas c) {
            ribbon(c, 0, 11, slash, Math.min(age, Chained.SWEEP), .6, new V(.35, .75, 0), new V(1.35, .55, 0), tint, 1 - span(age, Chained.SWEEP, Chained.SWEEP + 5), at -> here(c, at));
            if (age == 1) { c.sound(Layer.BODY, "entity.player.attack.sweep", .9f, .75f); c.sound(Layer.BODY, "item.trident.throw", .5f, .8f); }
            if (age == Chained.CUT + 1) {
                V at = here(c, slash.at(Chained.CUT).point(new V(.6, .7, 0)));
                burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 14, .35);
                c.soundAt(Layer.IMPACT, at, "item.trident.hit", 1, .8f); c.soundAt(Layer.IMPACT, at, "item.axe.strip", .7f, 1.2f);
            }
        }
    }

    // ---- the borrowed weapon

    /** Small and low beside the right hand, with one golden stud for every hit it still has. It also draws the blows, so that the whole loan is a single picture on the stage. */
    static final class Lease extends Stage {
        private static final int STUDS = 12, FIRST = 44, GONE = 6;
        private final Anchor body; int left; private int swapped = 0, closed = -1, begun; private boolean change; private Trick next, trick;
        Lease(Anchor stage, Anchor body, int ticks, int left) { super(stage, ticks + 30); this.body = body; this.left = left; }
        void blow(Trick trick) { next = trick; }
        /** Another weapon has come to the hand. */
        void changed() { change = true; }
        @Override public int modelBudget() { return 64; }
        @Override public boolean done(int age) { return closed >= 0 && age - closed > GONE; }
        @Override public void frame(int age, Canvas c) {
            if (over && closed < 0) closed = age;
            if (change) {
                change = false; swapped = age;
                c.sound(Layer.IMPACT, "item.armor.equip_iron", .8f, 1.2f); c.sound(Layer.IMPACT, "block.note_block.iron_xylophone", .5f, 1.2f);
            }
            if (next != null) { trick = next; next = null; begun = age; }
            if (trick != null && age - begun < Trick.BACK) trick.frame(age - begun, c);
            Frame frame = stance(body);
            V middle = frame.point(Trick.HOLD);
            double size = closed < 0 ? out(span(age, 0, 6)) : 1 - span(age, closed, closed + GONE);
            for (int i = 0; i < Math.min(STUDS, left); i++) {
                double a = i * Math.PI * 2 / Math.max(1, left) + age * .13, flash = 1 + .8 * swell(span(age, swapped, swapped + 7));
                V at = here(c, frame.point(Trick.HOLD.add(new V(Math.sin(a) * .34, Math.cos(a) * .34, .02))));
                c.model(FIRST + i, GOLD, at, .065 * size * flash, Quat.axis(V.FORWARD, a));
            }
            int t = age - swapped;
            if (t < 8) glint(c, FIRST + STUDS, here(c, middle), .42, t);
        }
    }
    /** One hit of the borrowed weapon. Every kind has a short blow of its own, closer to a swing of the arm than what the skills do. */
    static final class Trick extends Stage {
        static final int HIT = 4, TWICE = 3, BACK = 12;
        static final V HOLD = new V(-.95, .92, .95);
        private static final double HELD = .36;
        private final Kind kind; private final Anchor body, prey; private final Motion blow; private final V way; private final double chest; private final boolean stunning; private final int step; private final Strikes strikes; private final int tint;
        /** @param chest how high the middle of the enemy is above the ground; @param step how many hits have been used */
        Trick(Anchor stage, Anchor body, Kind kind, Motion blow, Anchor prey, V way, double chest, boolean stunning, int step, Strikes strikes, int tint) {
            super(stage, BACK); this.body = body; this.kind = kind; this.blow = blow; this.prey = prey; this.way = way; this.chest = chest; this.stunning = stunning; this.step = step; this.strikes = strikes; this.tint = tint;
        }
        static Motion hold(Anchor body, Kind kind) {
            return t -> {
                Frame frame = stance(body);
                Quat turn = switch (kind) {
                    case AXE, HAMMER, SICKLE -> swing(V.FORWARD, .45);
                    case SHIELD -> orient(V.UP, new V(-.5, 0, 1));
                    default -> along(new V(.05, .45, 1));
                };
                return new Pose(frame.point(HOLD.add(new V(0, .04 * Math.sin(t * .17), 0))), frame.rotation().mul(turn), HELD);
            };
        }
        /** Turns up out of nothing, with a whirl. */
        static Motion offered(Anchor body, Kind kind) {
            Motion hold = hold(body, kind);
            return t -> { double u = pop(span(t, 0, 7)); Pose p = hold.at(t); return new Pose(p.at(), p.turn().mul(Quat.axis(V.UP, 5 * (1 - u))), p.size() * Math.max(.05, u)); };
        }
        static Motion blow(Kind kind, Pose from, Anchor body, Anchor prey, V way, Motion home) {
            V left = V.UP.cross(way).unit(), right = left.mul(-1), low = new V(0, -.1, 0);
            Motion strike = switch (kind) {
                case SPEAR -> t -> {
                    V hand = hand(body), aim = prey.at().sub(hand).unit();
                    V at = t < 2 ? hand.sub(aim.mul(.5)) : t < HIT ? hand.lerp(prey.at(), (t - 2) / 2) : prey.at().add(aim.mul(2.6 * out(span(t, HIT, 8))));
                    return new Pose(at, along(aim).mul(Quat.axis(V.UP, t * .9)), .75);
                };
                // Flat and wide, so it takes the neighbours along.
                case AXE -> t -> {
                    double a = flatAngle(way) - 1.5 + 3 * smooth(span(t, 1, 7));
                    V out = VfxMath.polar(1, a, 0);
                    return new Pose(prey.at().sub(way.mul(1.9)).add(low).add(out.mul(1.1)), orient(out, VfxMath.polar(1, a + Math.PI / 2, 0).cross(out)), .85);
                };
                case HAMMER -> t -> {
                    // From below, like at the fairground.
                    double a = Math.PI * 1.12 - 1.75 * in(span(t, 1, HIT + 1)) - .5 * out(span(t, HIT + 1, 9));
                    Quat turn = swing(way, a).mul(Quat.axis(V.UP, Math.PI));
                    return new Pose(prey.at().sub(way.mul(1.45)).add(right.mul(.35)).sub(new V(0, .1, 0)).add(turn.rotate(new V(0, 1.1, 0)).mul(.8)), turn, .66);
                };
                case SHIELD -> t -> new Pose(prey.at().sub(V.UP.mul(.3)).sub(way.mul(1.1 - .75 * out(span(t, 2, HIT)) + .25 * span(t, HIT + 2, 9))), orient(V.UP.add(way.mul(.25)), way), .5);
                case CROSSBOW -> t -> {
                    V perch = hand(body).add(right.mul(.45)).add(way.mul(.5)), aim = prey.at().sub(perch).unit();
                    return new Pose(perch.sub(aim.mul(.35 * Math.max(0, 1 - Math.abs(t - 3) / 3))), along(aim), .6);
                };
                // Past the enemy on the outside, then home with whoever stands in its way.
                case SICKLE -> t -> {
                    V reach = hand(body).lerp(prey.at(), 1.12), beside = right.mul(.7 * swell(span(t, 0, HIT)));
                    double u = t < HIT ? out(span(t, 0, HIT)) : 1 - .75 * smooth(span(t, HIT, 10));
                    return new Pose(hand(body).lerp(reach, u).add(beside).sub(way.mul(.4)), orient(way, V.UP), .85);
                };
                default -> t -> {
                    // Two strokes that cross on the enemy.
                    double hand = t < HIT + TWICE - 1.5 ? 1 : -1, a = 1.5 - 3 * smooth(hand > 0 ? span(t, HIT - 3, HIT + 1) : span(t, HIT + TWICE - 1.5, HIT + TWICE + 2));
                    V axis = V.UP.mul(Math.cos(a)).add(right.mul(hand * Math.sin(a))).add(way.mul(.5)).unit(), edge = V.UP.mul(-Math.sin(a)).add(right.mul(hand * Math.cos(a)));
                    return new Pose(prey.at().sub(way.mul(1)).sub(V.UP.mul(.2)).add(axis.mul(.25)), orient(axis, edge.cross(axis)), .68);
                };
            };
            return t -> t < 2 ? from.mix(strike.at(t), out(t / 2)) : t < BACK ? strike.at(t).mix(home.at(t), smooth(span(t, 9, BACK))) : home.at(t);
        }
        @Override public void frame(int age, Canvas c) {
            strikes.draw(c, 24, age);
            V at = here(c, prey.at()), low = at.sub(new V(0, chest - .07, 0)), dir = here(c, prey.at().add(way)).sub(at);
            int t = age - HIT - 1;
            if (t == 0) c.soundAt(Layer.IMPACT, at, "block.note_block.iron_xylophone", .55f, .9f * (float) Math.pow(2, Math.min(12, step * 2 - 2) / 12.0));
            switch (kind) {
                case SPEAR -> {
                    if (age == 1) c.sound(Layer.BODY, "item.spear.attack", .7f, 1.2f);
                    // The air behind the enemy is torn as far as the spear reaches.
                    for (int i = 0; i < 7; i++) {
                        double begin = .55 * i, passed = t - i * .5, keep = 1 - in(span(passed, 1, 8));
                        if (passed < 0 || keep < .04) continue;
                        V side = around(V.ZERO, dir, .1 + .26 * noise(c.seed(), i), i * 2.4), from = at.add(dir.mul(begin + .3)).add(side), to = at.add(dir.mul(Math.min(4, begin + 1.5))).add(side.mul(.3));
                        c.beam(i, i % 3 == 1 ? GOLD : WHITE, from.lerp(to, 1 - keep), to, .02 + .035 * keep);
                    }
                    if (t == 0) c.soundAt(Layer.IMPACT, at, "item.trident.hit", .6f, 1.1f);
                }
                case AXE, SILVER, SHADOW, GREAT, HAMMER, SICKLE -> {
                    double until = kind == Kind.AXE ? 7 : kind == Kind.SICKLE ? 9 : 8;
                    V inner = kind == Kind.AXE ? new V(.5, .3, 0) : kind == Kind.HAMMER ? new V(0, .8, 0) : kind == Kind.SICKLE ? new V(.6, 1.15, 0) : new V(.1, .3, 0),
                            outer = kind == Kind.AXE ? new V(1.05, 1.65, 0) : kind == Kind.HAMMER ? new V(0, 1.6, 0) : kind == Kind.SICKLE ? new V(1.3, .3, 0) : new V(.1, 1.9, 0);
                    if (age > 1) ribbon(c, 0, 8, blow, Math.min(age, until), .55, inner, outer, tint, .85 * (1 - span(age, until, until + 4)), p -> here(c, p));
                    if (age == 1 || kind.blade() && age == HIT + 1) c.soundAt(Layer.BODY, at, "entity.player.attack.sweep", .5f, kind == Kind.HAMMER ? .7f : kind == Kind.AXE ? .9f : 1.5f);
                    if (kind == Kind.HAMMER && t >= 0) {
                        if (t == 0) { crash(c, low, stunning ? 14 : 6, .14); c.soundAt(Layer.IMPACT, at, stunning ? "block.bell.use" : "block.anvil.land", stunning ? .8f : .3f, stunning ? .8f : 1.3f); }
                        // The one that rings in the ears: stars around the head.
                        if (stunning && t < 9) for (int i = 0; i < 5; i++) c.model(8 + i, i % 2 == 0 ? GOLD : WHITE, at.add(VfxMath.polar(.55, i * Math.PI * .4 + t * .4, chest * .95)), .13 * swell(span(t, -2, 10)) + .01, Quat.axis(new V(1, 1, 0), t * .5 + i));
                    }
                    if (kind == Kind.SICKLE && age > 0 && age < 11) {
                        V from = here(c, hand(body)), to = here(c, blow.at(age).point(new V(0, -1.2, 0)));
                        int links = Math.clamp((int) (to.sub(from).length() / .5), 1, 8);
                        chain(c, 13, from, to, links, .1, .7);
                        if (age == 5) c.sound(Layer.BODY, "block.chain.hit", .8f, 1.3f);
                    }
                    if (t == 0 && kind != Kind.HAMMER) c.soundAt(Layer.IMPACT, at, "item.trident.hit", .5f, kind == Kind.AXE ? .8f : 1.5f);
                }
                case CROSSBOW -> {
                    if (age == 2) c.sound(Layer.IMPACT, "item.crossbow.shoot", .6f, 1.4f);
                    double fly = span(age, 2, HIT + 1);
                    if (age >= 2 && t < 5) {
                        V muzzle = here(c, blow.at(2).point(new V(0, .9, 0))), line = at.sub(muzzle).unit(), tip = muzzle.lerp(at, fly);
                        c.beam(0, GOLD, tip.sub(line.mul(.9)), tip.add(line.mul(.1)), .09 * (1 - span(t, 1, 5)) + .01);
                        if (fly > 0 && t < 3) c.beam(1, WHITE, muzzle.lerp(tip, .25 + .25 * span(t, 0, 3)), tip.sub(line), .03);
                    }
                    if (t == 0) c.soundAt(Layer.IMPACT, at, "entity.arrow.hit", .6f, 1.3f);
                }
                case SHIELD -> {
                    double gone = 1 - span(t, 1, 7);
                    if (t >= 0 && gone > 0) for (int s = -1; s <= 1; s += 2) {
                        V left = V.UP.cross(dir).unit();
                        c.model((s + 1) / 2, Look.panel((int) (170 * gone) << 24 | tint), at.add(left.mul(s * (.55 + .5 * out(span(t, 0, 5))))).add(dir.mul(.2)), new V(.7, 1, 1), Quat.look(dir.add(left.mul(s * 1.3))));
                    }
                    // What it gives: three plates close around the owner's waist.
                    double up = span(t, 0, 10);
                    if (t >= 0 && up < 1) for (int i = 0; i < 3; i++) {
                        V out = VfxMath.polar(1, i * Math.PI * 2 / 3 + t * .14, 0);
                        c.model(2 + i, STEEL, here(c, body.at().add(out.mul(.8)).add(V.UP.mul(.3 + .5 * out(up)))), new V(.38, .5, .05).mul(swell(up)), Quat.look(out));
                        c.model(5 + i, GOLD, here(c, body.at().add(out.mul(.83)).add(V.UP.mul(.3 + .5 * out(up)))), new V(.09, .36, .05).mul(swell(up)), Quat.look(out));
                    }
                    if (t == 0) { c.soundAt(Layer.IMPACT, at, "item.shield.block", .7f, 1); c.sound(Layer.BODY, "item.armor.equip_iron", .5f, 1.4f); }
                }
            }
        }
    }

    // ---- the ride

    static final class Soar extends Stage {
        static final int MOUNT = 6, LOOSE = 1;
        /** How far below the feet the blade lies. */
        static final double UNDER = -.12;
        private static final int BRIGHT = 0x7CEBE4;
        private static final int BANDS = 8, LINES = 7, MOST = 150, LAST = 10;
        private final Anchor body, board; private final Strikes strikes; private final int tint;
        private final V[][] trail = new V[BANDS][]; private final int[] laid = new int[BANDS]; private V[] wings; private int bands, ended = -1, loose = -1;
        Soar(Anchor stage, Anchor body, Anchor board, Strikes strikes, int tint) { super(stage, MOST); this.body = body; this.board = board; this.strikes = strikes; this.tint = tint; }
        private static Pose flat(Anchor board, double roll) {
            V way = board.direction();
            return new Pose(board.at().sub(way.mul(.25)), orient(way, V.UP).mul(Quat.axis(V.UP, roll)), .86);
        }
        /** It comes from behind, low over the ground, and slides under the feet. */
        static Motion mount(Anchor body, Anchor board) {
            return t -> {
                Pose under = flat(board, board.value);
                if (t >= MOUNT) return under;
                double u = smooth(t / MOUNT);
                V far = stance(body).point(new V(1.6, .9, -3.4)), low = stance(body).point(new V(.5, .1, -2.4));
                return new Pose(VfxMath.bezier(far, low, under.at().sub(board.direction().mul(1.6)), under.at(), u), under.turn().mul(Quat.axis(V.UP, 4.4 * (1 - u))), .3 + .7 * out(u));
            };
        }
        static Motion loose(Anchor board) { return t -> flat(board, t * .85); }
        /** Weapons that come along fly behind it like geese. */
        static Motion follow(Anchor board, int index) {
            double side = index % 2 == 0 ? 1 : -1, row = index / 2 + 1;
            return t -> {
                V way = board.direction(), left = V.UP.cross(way).unit();
                return new Pose(board.at().sub(way.mul(1.3 + 1.1 * row)).add(left.mul(side * (.35 + .75 * row))).add(V.UP.mul(.1 + .12 * Math.sin(t * .3 + index * 2))), orient(way, V.UP.add(left.mul(side * .5))), .6);
            };
        }
        @Override public boolean done(int age) { return super.done(age) || ended >= 0 && age - ended > LAST; }
        @Override public void frame(int age, Canvas c) {
            strikes.draw(c, 0, age);
            V at = here(c, board.at()), dir = here(c, board.at().add(board.direction())).sub(at), left = V.UP.cross(dir).unit();
            V from = here(c, board.start());
            if (age == 0) { c.sound(Layer.WARNING, "item.trident.return", .9f, .8f); c.sound(Layer.WARNING, "item.armor.equip_netherite", .7f, 1.2f); }
            if (age == 2) { wave(c, Layer.IMPACT, ParticleKind.POOF, from.add(new V(0, .15, 0)), 16, .2); c.sound(Layer.IMPACT, "item.trident.riptide_1", .7f, 1.3f); }
            if (age < 9) ring(c, 54, age < 3 ? WHITE : STEEL, from.add(new V(0, .24, 0)), V.UP, .4 + 1.5 * out(span(age, 0, 8)), 10, .09 * (1 - span(age, 2, 9)) + .005, age * .06);
            if (board.phase == LOOSE && loose < 0) {
                loose = age;
                c.soundAt(Layer.IMPACT, at, "item.trident.throw", 1, .7f); c.soundAt(Layer.IMPACT, at, "item.trident.riptide_2", .6f, 1.4f);
                burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 12, .3);
            }
            if (board.ended() && ended < 0) { ended = age; burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 16, .4); c.soundAt(Layer.IMPACT, at, "item.trident.hit_ground", 1, .7f); c.soundAt(Layer.IMPACT, at, "block.anvil.land", .4f, 1.3f); }
            // Two silk bands from the ends of the guard, and a bright one between them, keep the way it came.
            Pose pose = flat(board, board.value);
            if (ended < 0 && age >= MOUNT && age % 2 == 0) {
                V[] now = {pose.point(new V(.62, -.55, 0)), pose.point(new V(-.62, -.55, 0)), pose.point(new V(0, -1.6, 0))};
                if (wings != null) { int i = bands++ % BANDS; trail[i] = new V[]{wings[0], now[0], wings[1], now[1], wings[2], now[2]}; laid[i] = age; }
                wings = now;
            }
            for (int i = 0; i < BANDS; i++) {
                if (trail[i] == null) continue;
                double old = span(age - laid[i], 0, BANDS * 2 - 1);
                if (old >= 1) continue;
                for (int s = 0; s < 3; s++) {
                    V a = here(c, trail[i][s * 2]), b = here(c, trail[i][s * 2 + 1]), run = b.sub(a);
                    if (run.length() < .05) continue;
                    c.model(20 + i * 3 + s, Look.panel((int) (200 * (1 - old)) << 24 | (s == 2 ? BRIGHT : tint)), a.lerp(b, .5), new V((s == 2 ? .16 : .32) * (1 - old) + .04, run.length() * 1.08, 1), Quat.look(V.UP, run));
                }
            }
            if (ended >= 0 || age < 3) return;
            // Lines of wind on all sides, never within an arm's length of the rider.
            for (int i = 0; i < LINES; i++) {
                double cycle = 9, begin = i * cycle / LINES, u = ((age + begin) % cycle) / cycle; int round = (int) ((age + begin) / cycle) * LINES + i;
                V off = left.mul((round % 2 == 0 ? 1 : -1) * (1.3 + .8 * noise(c.seed(), round))).add(V.UP.mul(-.2 + 2 * noise(c.seed(), round + 90)));
                double run = 2.6 - 6 * u, length = 1.7 * swell(u);
                if (length > .1) c.beam(44 + i, i % 3 == 0 ? STEEL : WHITE, at.add(off).add(dir.mul(run)), at.add(off).add(dir.mul(run - length)), .02 + .015 * swell(u));
            }
            // The point parts the air.
            V tip = at.add(dir.mul(2));
            for (int s = -1; s <= 1; s += 2) c.model(51 + (s + 1) / 2, Look.panel(120 << 24 | tint), tip.add(left.mul(s * .28)).sub(dir.mul(.35)), new V(.95, .16, 1), Quat.look(V.UP.add(left.mul(s * .4)), left.mul(s * .45).sub(dir)).mul(Quat.axis(V.FORWARD, Math.PI / 2)));
            for (int i = 0; i < 2; i++) c.point(Layer.BODY, Paint.spark(dir.mul(-1).add(scatter(c.seed() + age, i).mul(.5))), tip);
            if (age % 9 == 4) c.soundAt(Layer.BODY, at, "entity.player.attack.sweep", .3f, .6f + .1f * (age / 9 % 3));
        }
        @Override public int modelBudget() { return 64; }
    }

    /** The weapons that came along go into the ground one after another. */
    static final class Settling implements Effect {
        private final List<V> places;
        Settling(List<V> places) { this.places = places; }
        @Override public int duration() { return places.size() + 1; }
        @Override public void frame(int age, Canvas c) {
            if (age >= places.size()) return;
            V at = c.local(places.get(age));
            crash(c, at, 8, .08); c.soundAt(Layer.IMPACT, at, "item.trident.hit_ground", .6f, .95f + .06f * age);
        }
    }

    // ---- old skills played another way

    /** The leap to the standing spear. */
    static final class Vault implements Effect {
        private final V landing; private final int ticks;
        Vault(V landing, int ticks) { this.landing = landing; this.ticks = ticks; }
        static V arc(V landing, double u) { double w = Math.min(1, u); return landing.mul(w).add(V.UP.mul(Math.min(1.7, .5 + .1 * landing.length()) * 4 * w * (1 - w))); }
        @Override public int duration() { return ticks + 10; }
        @Override public void frame(int age, Canvas c) {
            if (age == 0) { crash(c, new V(0, .1, 0), 10, .14); c.sound(Layer.WARNING, "entity.breeze.jump", .7f, 1.2f); c.sound(Layer.BODY, "item.trident.return", .7f, 1.2f); }
            // The way through the air stays for a moment, one thin line on each side.
            for (int i = 0; i < 8; i++) {
                double from = i / 8.0, to = (i + .75) / 8, born = to * ticks, keep = age < born ? 0 : 1 - span(age - born, 1, 8);
                if (keep <= 0) continue;
                for (int s = -1; s <= 1; s += 2) { V side = new V(s * .45, .7, 0); c.beam(i * 2 + (s + 1) / 2, i % 3 == 1 ? GOLD : WHITE, arc(landing, from).add(side), arc(landing, to).add(side), .05 * keep + .005); }
            }
            if (age == ticks) c.soundAt(Layer.IMPACT, landing, "item.armor.equip_netherite", .8f, 1.2f);
        }
    }
    /** The spear goes round its owner once, held in the middle. */
    static final class Twirl extends Stage {
        static final int TICKS = 10, BACK = 7;
        private static final double SIZE = .85, LONG = 2.23 * SIZE;
        private final Motion whirl; private final Strikes strikes; private final int tint;
        Twirl(Anchor stage, Motion whirl, Strikes strikes, int tint) { super(stage, TICKS + 10); this.whirl = whirl; this.strikes = strikes; this.tint = tint; }
        static double turned(double t) { return Math.PI * 2 * smooth(span(t, 0, TICKS)); }
        static Motion motion(Anchor body, double start, double radius) {
            return t -> {
                V out = VfxMath.polar(1, start + turned(t), 0);
                return new Pose(body.at().add(out.mul(radius - LONG)).add(new V(0, .92, 0)), along(out.add(V.UP.mul(.1 * Math.sin(t)))), SIZE);
            };
        }
        /** The round and the way back into the ground: thrust ahead first, turned upright only then, so that no end comes near the head. */
        static Motion whole(Motion whirl, Pose to) {
            return whirl.then(TICKS, t -> {
                if (t >= BACK) return stand(Kind.SPEAR, to, .2).at(t - BACK);
                Pose from = whirl.at(TICKS); double u = t / BACK;
                return new Pose(VfxMath.bezier(from.at(), from.point(new V(0, 2.4, 0)), to.at().add(V.UP.mul(.5)), to.at(), u), from.turn().slerp(to.turn(), smooth(span(u, .35, 1))), from.size() + (to.size() - from.size()) * u);
            });
        }
        @Override public void frame(int age, Canvas c) {
            strikes.draw(c, 30, age);
            double fade = 1 - span(age, TICKS, TICKS + 6);
            ribbon(c, 0, 12, whirl, Math.min(age, TICKS), .6, new V(0, 1.1, 0), new V(0, 2.2, 0), tint, fade, at -> here(c, at));
            ribbon(c, 12, 6, whirl, Math.min(age, TICKS), .6, new V(0, -1.5, 0), new V(0, -2.1, 0), tint, .5 * fade, at -> here(c, at));
            if (age == 0) { c.sound(Layer.IMPACT, "item.spear.attack", .9f, .7f); c.sound(Layer.IMPACT, "entity.player.attack.sweep", .9f, .8f); }
            if (age == 5) c.sound(Layer.BODY, "entity.player.attack.sweep", .7f, 1.1f);
            if (age < TICKS) for (int i = 0; i < 2; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.POOF, scatter(c.seed(), age + i), .05), here(c, whirl.at(age).point(new V(0, 2.1, 0))).sub(new V(0, .75, 0)));
        }
    }
    /** The shield spins flat through the air to its next enemy. */
    static final class Rebound extends Stage {
        static final int TICKS = 6;
        private final Motion leg; private final Anchor mark; private final int count; private final Strikes strikes; private final int tint;
        Rebound(Anchor stage, Motion leg, Anchor mark, int count, Strikes strikes, int tint) { super(stage, TICKS + 7); this.leg = leg; this.mark = mark; this.count = count; this.strikes = strikes; this.tint = tint; }
        static Motion motion(Pose from, Anchor mark, int count) {
            double hand = count % 2 == 0 ? 1 : -1;
            return t -> {
                double u = Math.min(1, t / TICKS);
                V to = mark.at(), side = V.UP.cross(to.sub(from.at())).unit().mul(hand * .7 * swell(u));
                Quat flat = orient(VfxMath.polar(1, t * .95 * hand, 0), new V(.18, 1, .1));
                return new Pose(from.at().lerp(to, u).add(side).add(V.UP.mul(.55 * swell(u))), t < 2 ? from.turn().slerp(flat, t / 2) : flat, from.size() + (.75 - from.size()) * u);
            };
        }
        @Override public void frame(int age, Canvas c) {
            strikes.draw(c, 24, age);
            if (age == 0) c.sound(Layer.BODY, "entity.player.attack.sweep", .7f, .8f + .15f * count);
            for (int i = 0; i < 9; i++) {
                double from = i * TICKS / 9.0, keep = age < from + .6 ? 0 : 1 - span(age - from, 1, 9);
                if (keep <= 0) continue;
                V a = here(c, leg.at(from).at()), b = here(c, leg.at(from + TICKS / 9.0).at()), run = b.sub(a);
                if (run.length() > .05) c.model(i, Look.panel((int) (190 * keep) << 24 | tint), a.lerp(b, .5), new V(1.3 * keep + .1, run.length() * 1.1, 1), Quat.look(V.UP, run));
            }
            int t = age - TICKS - 1;
            if (t < 0) return;
            V at = here(c, mark.at());
            if (t == 0) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 14, .35);
                float step = (float) Math.pow(2, (count - 1) * 4 / 12.0);
                c.soundAt(Layer.IMPACT, at, "item.shield.block", 1, .8f * step); c.soundAt(Layer.IMPACT, at, "block.bell.use", .6f, 1.1f * step);
            }
            if (t < 6) ring(c, 10, t < 2 ? WHITE : GOLD, at, new V(0, .4, 1), .3 + 1.1 * out(span(t, 0, 5)), 12, .1 * (1 - span(t, 1, 6)) + .005, t * .08);
        }
    }
}
