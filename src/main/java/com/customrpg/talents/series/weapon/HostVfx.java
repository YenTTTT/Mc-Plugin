package com.customrpg.talents.series.weapon;

import com.customrpg.talents.series.weapon.Arms.*;
import com.customrpg.talents.series.weapon.Arms.Pose;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.talents.series.weapon.Arms.*;
import static com.customrpg.talents.series.weapon.WeaponVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/**
 * The host: six weapons on a wheel behind their owner. The wheel shows whose turn it is, every weapon has a blow of
 * its own, and the last blow belongs to all of them.
 */
final class HostVfx {
    private HostVfx() {}
    /** The order in which they strike. The blades share one place. */
    static final List<Kind> ORDER = List.of(Kind.SPEAR, Kind.AXE, Kind.SILVER, Kind.CROSSBOW, Kind.HAMMER, Kind.SHIELD);
    static final int SLOTS = ORDER.size();
    /** Everything that has a place on the wheel. */
    static final List<Kind> WHEEL = Arrays.stream(Kind.values()).filter(kind -> ORDER.contains(kind.family())).toList();
    /** Ticks a weapon needs from its last pose back to the wheel. */
    static final int HOME = 8;

    // ---- the wheel

    /** What the wheel shows: how many have struck, which one waits at the shoulder, and whether the shield covers its owner. */
    static final class Dial {
        private static final V HUB = new V(0, 1.5, -.8);
        int struck, next; boolean cover;
        private double turn, lean, covered; private final double[] lift = new double[SLOTS];
        /** Once every tick. */
        void step() {
            turn += (struck - turn) * .34;
            lean += ((struck == SLOTS ? 1 : 0) - lean) * .28;
            covered += ((cover ? 1 : 0) - covered) * .45;
            for (int i = 0; i < SLOTS; i++) lift[i] += ((i == next ? 1 : 0) - lift[i]) * .4;
        }
        /** All have struck together: the wheel runs on to its beginning. */
        void rewind() { struck = 0; turn -= SLOTS; }
        /** The place of a weapon in the wheel. The next one leaves it and waits beside the shoulder, just outside the owner's view. */
        Motion place(Anchor body, Kind kind) {
            int slot = ORDER.indexOf(kind.family());
            double hand = kind == Kind.SILVER ? .2 : kind == Kind.SHADOW ? -.2 : 0;
            return t -> {
                double a = (slot - turn) * Math.PI / 3 + hand, far = .95 + .12 * lean + .03 * Math.sin(t * .2 + slot);
                V out = new V(-Math.sin(a), Math.cos(a), 0);
                Pose here = new Pose(HUB.add(out.mul(far)).add(new V(0, 0, .3 * lean)), orient(out.add(new V(0, 0, .85 * lean - .1)), V.FORWARD), .4);
                here = here.mix(ready(kind), Math.min(1, lift[slot]));
                if (kind == Kind.SHIELD) here = here.mix(new Pose(new V(1.0, .95, .5), orient(V.UP, new V(.45, 0, 1)), .48), covered);
                Frame frame = stance(body);
                return new Pose(frame.point(here.at()), frame.rotation().mul(here.turn()), here.size());
            };
        }
        private static Pose ready(Kind kind) {
            V side = new V(-1.15, 1.75, .1);
            return switch (kind) {
                case AXE, HAMMER -> new Pose(side, swing(V.FORWARD, Math.toRadians(-30)), .5);
                case SHIELD -> new Pose(new V(1.05, 1.1, .3), orient(V.UP, new V(.45, 0, 1)), .48);
                case SHADOW -> new Pose(side.add(new V(-.3, -.1, 0)), along(new V(-.25, .25, 1)), .5);
                default -> new Pose(side, along(new V(0, .12, 1)), .5);
            };
        }
    }
    /** The ring that holds the wheel together: one piece turns to gold for every weapon that has struck. */
    static final class Halo extends Stage {
        private final Anchor body; private final Dial dial;
        Halo(Anchor stage, Anchor body, Dial dial, int ticks) { super(stage, ticks); this.body = body; this.dial = dial; }
        @Override public void frame(int age, Canvas c) {
            double open = pop(span(age, Muster.GATHER, Muster.RISE + 4)), full = dial.lean, r = (.5 + .18 * full) * open;
            if (r < .03) return;
            Frame frame = stance(body);
            for (int i = 0; i < SLOTS; i++) {
                double a = (i - .5 - dial.turn) * Math.PI / 3 + full * age * .1, b = a + Math.PI / 3 * .86;
                V from = Dial.HUB.add(new V(-Math.sin(a) * r, Math.cos(a) * r, .3 * full)), to = Dial.HUB.add(new V(-Math.sin(b) * r, Math.cos(b) * r, .3 * full));
                c.beam(i, i < dial.struck ? GOLD : STEEL, here(c, frame.point(from)), here(c, frame.point(to)), i < dial.struck ? .1 : .05);
            }
        }
    }

    // ---- how it begins and ends

    /** A weapon breaks out of the ground around its owner, then flies round them to its place on the wheel. */
    static Motion rise(Anchor body, int slot, Motion home) {
        double turned = Muster.angle(slot, true), goal = Math.signum(turned) * Math.PI;
        return t -> {
            if (t >= Muster.RISE + 2) return home.at(t);
            Frame frame = stance(body);
            double up = pop(span(t, slot * .5, Muster.GATHER)), u = smooth(span(t, Muster.GATHER, Muster.RISE + 2));
            V at = VfxMath.polar(Muster.WIDE + (1.2 - Muster.WIDE) * u, turned + (goal - turned) * u, -1.6 + 2.7 * up + .5 * swell(u));
            return new Pose(frame.point(at), Quat.axis(V.UP, t * .55 + slot), .3 + .5 * up).mix(home.at(t), smooth(span(u, .45, 1)));
        };
    }
    /** One that stood in the ground already is torn out and flies over its owner's head. */
    static Motion join(Kind kind, Pose from, Motion home) {
        Pose torn = rattle(kind, from, Muster.GATHER).at(Muster.GATHER);
        return rattle(kind, from, Muster.GATHER).then(Muster.GATHER, t -> {
            double u = span(t, 0, 10);
            if (u >= 1) return home.at(t);
            Pose goal = home.at(t); double w = smooth(u);
            V at = VfxMath.bezier(torn.at(), torn.at().add(V.UP.mul(2.4)), goal.at().add(V.UP.mul(2.2)), goal.at(), w);
            return new Pose(at, torn.turn().slerp(goal.turn(), w).mul(Quat.axis(V.UP, Math.PI * 2 * w)), torn.size() + (goal.size() - torn.size()) * w);
        });
    }
    /** Six places around the owner break open, or six take a weapon each. */
    static final class Muster extends Stage {
        static final int GATHER = 7, RISE = 14, FALL = 10;
        static final double WIDE = 2.4, PLANT = 2.8;
        /** Around the owner on all sides; around an enemy only behind it, so that all of them pass it on their way home. */
        static double angle(int slot, boolean round) { return Math.toRadians((slot - (SLOTS - 1) / 2.0) * (round ? 60 : 38)); }
        private final V middle; private final List<V> places; private final boolean down;
        Muster(Anchor stage, V middle, List<V> places, boolean down) { super(stage, 30); this.middle = middle; this.places = List.copyOf(places); this.down = down; }
        @Override public void frame(int age, Canvas c) {
            V low = here(c, middle).add(new V(0, .06, 0));
            int first = down ? FALL + 1 : 0;
            for (int i = 0; i < places.size(); i++) {
                V at = here(c, places.get(i));
                int t = age - first - (down ? i : i / 2);
                if (t < 0) continue;
                if (t == 0) {
                    crash(c, at, down ? 12 : 10, .12);
                    float step = (float) Math.pow(2, (down ? 12 - i * 2 : i * 2) / 12.0);
                    c.soundAt(Layer.BODY, at, down ? "item.trident.hit_ground" : "item.trident.return", .7f, .7f * step); c.soundAt(Layer.BODY, at, "block.note_block.iron_xylophone", .5f, .8f * step);
                }
                if (t < 13) debris(c, i * 2, i % 2 == 0 ? RUBBLE : PLATE, down ? 1 : 2, at, .08, .34, t, .24 * (1 - span(t, 6, 13)) + .01);
                // The ground answers toward the middle.
                double run = out(span(t, 0, 5)), gone = 1 - span(t, 7, 15);
                if (gone > 0) c.beam(18 + i, down ? GOLD : STEEL, at.lerp(low, run * .7).add(new V(0, .04, 0)), at.lerp(low, Math.max(0, run * .7 - .4)).add(new V(0, .04, 0)), .09 * gone + .005);
            }
            if (age == 0 && !down) { c.sound(Layer.WARNING, "block.anvil.land", .5f, .6f); c.sound(Layer.WARNING, "item.armor.equip_netherite", .9f, .6f); }
            if (age == GATHER && !down) { wave(c, Layer.IMPACT, ParticleKind.CRIT, low.add(new V(0, .6, 0)), 20, .4); c.sound(Layer.IMPACT, "item.trident.riptide_1", .5f, 1.2f); }
            int t = age - first - places.size();
            if (!down || t < 0) return;
            if (t == 0) { wave(c, Layer.IMPACT, ParticleKind.POOF, low, 22, .26); c.sound(Layer.IMPACT, "block.bell.use", .8f, .8f); c.sound(Layer.IMPACT, "block.anvil.land", .6f, .7f); }
            if (t < 9) ring(c, 24, t < 2 ? WHITE : GOLD, low.add(new V(0, .25, 0)), V.UP, .6 + (PLANT + .5) * out(span(t, 0, 8)), 10, .13 * (1 - span(t, 2, 9)) + .005, t * .05);
        }
    }

    // ---- one weapon at a time

    /** The tick at which a weapon meets its enemy, and the tick at which it turns back. */
    static int hits(Kind kind) { return switch (kind) { case AXE, HAMMER, SHADOW -> 6; default -> 4; }; }
    static int turns(Kind kind) { return switch (kind) { case CROSSBOW, AXE, HAMMER -> 10; case SPEAR, SHADOW -> 9; default -> 7; }; }
    /** Shots of the crossbow follow each other by this much. */
    static final int REPEAT = 2;
    /** Where a weapon passes its owner's shoulder on the way out. */
    static V shoulder(Anchor body) { return stance(body).point(new V(-.9, 1.55, .2)); }

    /** Between the wheel and the enemy a weapon flies in a bow around its owner, on the left or the right hand. The straight way leads through their eyes. */
    private static Pose detour(Anchor body, double hand, Pose from, Pose to, double u) {
        V side = stance(body).point(new V(2.7 * hand, 2.2, .9));
        return new Pose(VfxMath.bezier(from.at(), side, side, to.at(), u), from.turn().slerp(to.turn(), u), from.size() + (to.size() - from.size()) * u);
    }
    /** Out of the wheel, one blow, and back. Every kind has its own way of striking. They leave on the right and come home on the left. */
    static Motion sortie(Kind kind, Pose from, V shoulder, Anchor prey, V way, Anchor body, Motion home) {
        int back = turns(kind);
        Motion blow = blow(kind, from, shoulder, prey, way);
        return t -> t < back ? blow.at(t) : t < back + HOME ? detour(body, 1, blow.at(back), home.at(t), smooth((t - back) / HOME)) : home.at(t);
    }
    private static Motion blow(Kind kind, Pose from, V shoulder, Anchor prey, V way) {
        V left = V.UP.cross(way).unit();
        return switch (kind) {
            case SPEAR -> {
                V aim = prey.at().sub(shoulder).unit();
                Pose drawn = new Pose(shoulder.sub(aim.mul(.6)), along(aim), .8);
                yield t -> {
                    if (t < 2) return from.mix(drawn, out(t / 2));
                    V at = t < 4 ? drawn.at().lerp(prey.at().sub(aim.mul(.4)), (t - 2) / 2) : prey.at().add(aim.mul(-.4 + 3.4 * out(span(t, 4, 9))));
                    return new Pose(at, drawn.turn().mul(Quat.axis(V.UP, t * .8)), .8 + .2 * span(t, 2, 4));
                };
            }
            // Over the owner's right shoulder and aslant, or the owner would only see its narrow side.
            case AXE -> t -> {
                double size = 1, u = Math.pow(span(t, 2, 6), 1.6);
                V slant = way.add(left.mul(1.1)).unit();
                Quat last = swing(slant, 1.75), turn = swing(slant, -.3 + 2.05 * u);
                V pivot = prey.at().sub(last.rotate(new V(.86, 2.3, 0)).mul(size)).add(V.UP.mul(.45 * (1 - u) - .35 * u));
                Pose pose = new Pose(pivot.add(turn.rotate(new V(0, 1.2, 0)).mul(size)), turn, size);
                return t < 2 ? from.mix(pose, out(t / 2)) : pose;
            };
            // Lies flat in the air, falls like a stamp, and bounces off so the enemy is seen again. Its shaft is longer than a sword
            // reaches, so it points to the owner's left: straight back it would go through their eyes.
            case HAMMER -> {
                V lie = way.mul(.5).sub(left.mul(.87)).unit();
                yield t -> {
                    double u = in(span(t, 2, 6));
                    Quat turn = Quat.axis(V.UP.cross(lie).unit(), -.75 * (1 - u)).mul(orient(lie, V.UP.mul(-1).cross(lie)));
                    Pose pose = new Pose(prey.at().add(V.UP.mul(3 * (1 - u) + .05 + 1.5 * out(span(t, 7, 11)))).sub(turn.rotate(new V(0, 1.15, 0)).mul(1.25)), turn, 1.25);
                    return t < 2 ? from.mix(pose, out(t / 2)) : pose;
                };
            }
            case SILVER, SHADOW -> {
                double hand = kind == Kind.SILVER ? 1 : -1; int hit = hits(kind);
                yield t -> {
                    double a = 1.45 - 3.3 * smooth(span(t, hit - 2, hit + 2));
                    V axis = V.UP.mul(Math.cos(a)).add(left.mul(hand * Math.sin(a))).add(way.mul(.45)).unit(), edge = V.UP.mul(-Math.sin(a)).add(left.mul(hand * Math.cos(a)));
                    Pose pose = new Pose(prey.at().sub(way.mul(1)).add(axis.mul(.3)), orient(axis, edge.cross(axis)), 1);
                    return t < hit - 2 ? from.mix(pose, out(t / (hit - 2))) : pose;
                };
            }
            case CROSSBOW -> {
                V perch = shoulder.add(V.UP.mul(.7)).sub(left.mul(.35)).add(way.mul(.8));
                yield t -> {
                    V aim = prey.at().sub(perch).unit();
                    double since = t < 2 ? 9 : (t - 2) % REPEAT + (t < 2 + REPEAT * 3 ? 0 : 9);
                    Pose pose = new Pose(perch.sub(aim.mul(.3 * Math.max(0, 1 - since / 2))), along(aim), .85);
                    return t < 2 ? from.mix(pose, out(t / 2)) : pose;
                };
            }
            case SHIELD -> t -> {
                Quat turn = orient(V.UP.add(way.mul(.3 * swell(span(t, 0, 7)))), way);
                Pose pose = new Pose(prey.at().sub(way.mul(.8)).add(way.mul(.9 * out(span(t, 4, 7)))), turn, .95);
                return t < 4 ? from.mix(pose, in(t / 4)) : pose;
            };
            default -> throw new IllegalArgumentException(kind + " has no place on the wheel");
        };
    }
    /** Held in front of the owner's chest for a moment, then back to the wheel. */
    static Motion parry(Pose from, V meet, V foe, Motion home) {
        V way = foe.sub(meet);
        Pose held = new Pose(meet, orient(V.UP, new V(way.x(), 0, way.z())), .6);
        return t -> t < 2 ? from.mix(held, out(t / 2)) : t < 7 ? new Pose(held.at().sub(way.unit().mul(.14 * Math.exp(-t * .4) * Math.cos(t * 2))), held.turn(), held.size()) : t < 7 + HOME ? held.mix(home.at(t), smooth((t - 7) / HOME)) : home.at(t);
    }

    /** What the blow of one weapon does to the air, the ground and the enemy. */
    static final class Sortie extends Stage {
        private static final int LIFE = 18;
        private final Kind kind; private final List<Motion> motions; private final V shoulder, way; private final List<Anchor> prey; private final double chest, length; private final Strikes strikes; private final int tint, step;
        /** @param chest how high the enemy's chest is above the ground; @param length how far the spear flies; @param step 0 to 5, one note higher for every weapon */
        Sortie(Anchor stage, Kind kind, List<Motion> motions, V shoulder, List<Anchor> prey, V way, double chest, double length, Strikes strikes, int tint, int step) {
            super(stage, LIFE); this.kind = kind; this.motions = motions; this.shoulder = shoulder; this.prey = List.copyOf(prey); this.way = way; this.chest = chest; this.length = length; this.strikes = strikes; this.tint = tint; this.step = step;
        }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            strikes.draw(c, 24, age);
            int hit = hits(kind), t = age - hit - 1;
            V at = here(c, prey.getFirst().at()), low = at.sub(new V(0, chest - .06, 0));
            if (t == 0) c.soundAt(Layer.IMPACT, at, "block.note_block.iron_xylophone", .6f, .8f * (float) Math.pow(2, step * 2 / 12.0));
            switch (kind) {
                case SPEAR -> {
                    if (age == 2) { c.sound(Layer.IMPACT, "item.trident.throw", .8f, 1.2f); c.sound(Layer.BODY, "item.spear.attack", .6f, .8f); }
                    V aim = prey.getFirst().at().sub(shoulder).unit(), from = here(c, shoulder), to = here(c, shoulder.add(aim.mul(length)));
                    for (int i = 0; i < 8; i++) {
                        double begin = .02 + .1 * i, passed = age - 2 - i * .7, keep = 1 - in(span(passed, 1, 8));
                        if (passed < 0 || keep < .04) continue;
                        V side = around(V.ZERO, aim, .14 + .22 * noise(c.seed(), i), i * 2.4), start = from.lerp(to, begin).add(side), end = from.lerp(to, Math.min(1, begin + .3)).add(side.mul(.4));
                        c.beam(i, i % 4 == 1 ? GOLD : WHITE, start.lerp(end, 1 - keep), end, .02 + .035 * keep);
                    }
                    if (t == 0) c.soundAt(Layer.IMPACT, at, "item.trident.hit", .8f, .9f);
                }
                case AXE -> {
                    if (age > 2) ribbon(c, 0, 7, motions.getFirst(), Math.min(age, hit), .6, new V(.5, .3, 0), new V(1.05, 1.65, 0), tint, 1 - span(age, hit + 1, hit + 5), p -> here(c, p));
                    if (age == 2) c.soundAt(Layer.BODY, at, "entity.player.attack.sweep", .8f, .5f);
                    if (t == 0) { crash(c, low, 12, .14); c.soundAt(Layer.IMPACT, at, "item.trident.hit_ground", .8f, .6f); c.soundAt(Layer.IMPACT, at, "item.axe.strip", .7f, .6f); }
                    // Split in two: the halves lean away from the edge.
                    V left = V.UP.cross(here(c, prey.getFirst().at().add(way)).sub(at)).unit();
                    for (int i = 0; i < 6 && t >= 0; i++) {
                        double s = i % 2 == 0 ? 1 : -1, up = pop(span(t, i / 2 * .7, 5)) * (1 - in(span(t, 7, 11)));
                        if (up > .04) column(c, 8 + i, RUBBLE, low.add(left.cross(V.UP).mul((i / 2 - 1) * .55)).add(left.mul(s * .22)).add(new V(0, -.12, 0)), left.mul(s * .9).add(V.UP), .65 * up, .32, i);
                    }
                }
                case SILVER, SHADOW -> {
                    for (int i = 0; i < 2; i++) {
                        int cut = 4 + i * 2;
                        if (age >= cut - 1) ribbon(c, i * 7, 5, motions.get(i), Math.min(age, cut + 2), .65, new V(.1, .4, 0), new V(.1, 1.9, 0), i == 0 ? tint : 0x4A5262, 1 - span(age, cut + 2, cut + 7), p -> here(c, p));
                        if (age == cut - 2) c.soundAt(Layer.BODY, at, "entity.player.attack.sweep", .7f, 1.4f + .3f * i);
                        if (age == cut + 1) c.soundAt(Layer.IMPACT, at, "item.trident.hit", .5f, 1.5f);
                    }
                }
                case CROSSBOW -> {
                    for (int i = 0; i < 3; i++) {
                        double fly = (age - 2 - i * REPEAT) / 2.0;
                        if (fly == 0) c.sound(Layer.IMPACT, "item.crossbow.shoot", .7f, 1.1f + .15f * i);
                        if (fly < 0 || fly > 4) continue;
                        V muzzle = here(c, motions.getFirst().at(2).point(new V(0, .9, 0))), goal = here(c, prey.get(i % prey.size()).at()), line = goal.sub(muzzle).unit();
                        V tip = muzzle.lerp(goal, Math.min(1, fly)).add(line.mul(.35));
                        c.beam(i, i == 2 ? GOLD : STEEL, tip.sub(line.mul(1.1)), tip, .1 * (1 - span(fly, 2, 4)) + .01);
                        double tail = 1 - span(fly, 1, 3);
                        if (fly > 0 && tail > 0) c.beam(3 + i, WHITE, muzzle.lerp(tip, 1 - tail * .7), tip.sub(line.mul(1)), .03);
                        if (fly == 1) c.soundAt(Layer.BODY, goal, "entity.arrow.hit", .7f, 1.2f);
                    }
                }
                case HAMMER -> {
                    if (age == 2) c.soundAt(Layer.BODY, at, "item.mace.smash_air", .7f, .7f);
                    if (t < 0) { double s = span(age, 0, hit); c.model(0, Look.sheet((int) (130 * s) << 24), low, new V(2.2 - .9 * s, 1.6 - .6 * s, 1), flat(Math.atan2(way.x(), way.z()))); return; }
                    if (t < 8) ring(c, 1, t < 2 ? WHITE : STEEL, low.add(new V(0, .1, 0)), V.UP, .5 + 2 * out(span(t, 0, 7)), 10, .2 * (1 - span(t, 1, 8)) + .01, t * .06);
                    for (int i = 0; i < 5; i++) {
                        double a = i * Math.PI * .4 + .3, up = pop(span(t, 0, 4)) * (1 - in(span(t, 6, 11)));
                        if (up > .04) column(c, 11 + i, i % 3 == 0 ? PLATE : RUBBLE, low.add(VfxMath.polar(1, a, -.2)), VfxMath.polar(.9, a, 1), .85 * up, .5, i);
                    }
                    if (t == 0) { crash(c, low, 20, .24); c.soundAt(Layer.IMPACT, low, "item.mace.smash_ground", .9f, .7f); c.soundAt(Layer.IMPACT, low, "block.anvil.land", .4f, .6f); }
                }
                case SHIELD -> {
                    if (age == 1) c.sound(Layer.BODY, "item.armor.equip_netherite", .8f, .8f);
                    V dir = here(c, prey.getFirst().at().add(way)).sub(at);
                    double wide = out(span(t, 0, 5)), gone = 1 - span(t, 2, 8);
                    // The air folds away on both sides of the plate.
                    if (t >= 0 && gone > 0) for (int s = -1; s <= 1; s += 2) for (int k = 0; k < 2; k++) {
                        V left = V.UP.cross(dir).unit();
                        c.model((s + 1) + k, Look.panel((int) (190 * gone * (1 - .4 * k)) << 24 | tint), at.add(left.mul(s * (.7 + (.5 + .4 * k) * wide))).add(dir.mul(.5 * wide - .35 * k)), new V(.9 + .3 * wide, 1.3 - .4 * k, 1), Quat.look(dir.add(left.mul(s * 1.3))));
                    }
                    if (t == 0) { c.point(Layer.IMPACT, Paint.of(ParticleKind.GUST), at); burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 14, .35); c.soundAt(Layer.IMPACT, at, "item.shield.block", 1, .7f); c.soundAt(Layer.IMPACT, at, "entity.zombie.attack_iron_door", .6f, .9f); }
                }
            }
        }
    }
    /** The shield has caught a blow. */
    static final class Caught extends Stage {
        private final V meet;
        Caught(Anchor stage, V meet) { super(stage, 9); this.meet = meet; }
        @Override public void frame(int age, Canvas c) {
            V at = here(c, meet);
            if (age >= 1) glint(c, 0, at, 1.1, age - 1);
            if (age != 1) return;
            burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 14, .35);
            for (int i = 0; i < 10; i++) c.point(Layer.IMPACT, Paint.spark(scatter(c.seed(), i)), at);
            c.sound(Layer.IMPACT, "item.shield.block", 1, .9f); c.sound(Layer.IMPACT, "block.bell.use", .4f, 1.6f);
        }
    }

    // ---- all at once

    static final int UNION = 10, BREAK = 14;
    /** They close in from all sides, draw back, and strike in the same moment: the shield behind the enemy, the hammer above it. */
    static Motion union(Kind kind, Pose from, Anchor prey, V way, Anchor body, Motion home) {
        V left = V.UP.cross(way).unit();
        double hand = kind.ordinal() % 2 == 0 ? 1 : -1;
        Motion strike = switch (kind) {
            case AXE, HAMMER -> { Motion blow = blow(kind, from, V.ZERO, prey, way); yield t -> blow.at(Math.max(2, t - UNION + hits(kind))); }
            // From the right hand: straight from the front it would run through the owner's eyes.
            case SPEAR -> thrust(prey, left.mul(-1).add(way.mul(-.35)).add(V.UP.mul(.7)), 1.55, null);
            case SILVER -> thrust(prey, left.add(way.mul(.25)).add(V.UP.mul(.25)), 1.3, null);
            case SHADOW -> thrust(prey, left.mul(-.85).add(way.mul(.7)).add(V.UP.mul(.35)), 1.3, null);
            case CROSSBOW -> thrust(prey, left.mul(.8).add(way.mul(-.7)).add(V.UP.mul(.75)), 2.6, null);
            case SHIELD -> thrust(prey, way, .7, way.mul(-1));
            default -> throw new IllegalArgumentException(kind + " has no place on the wheel");
        };
        return t -> t < 6 ? detour(body, hand, from, strike.at(6), smooth(t / 6)) : t < BREAK ? strike.at(t) : t < BREAK + HOME ? detour(body, hand, strike.at(BREAK), home.at(t), smooth((t - BREAK) / HOME)) : home.at(t);
    }
    private static Motion thrust(Anchor prey, V side, double near, V face) {
        V out = side.unit();
        return t -> new Pose(prey.at().add(out.mul(near + 1.5 + .5 * out(span(t, 6, 8)) - 2 * in(span(t, 8, UNION)))), face == null ? along(out.mul(-1)) : orient(V.UP, face), .95);
    }
    /** The blow they all share: a mark that closes under the enemy, then splinters driven out on the far side of every weapon. */
    static final class Union extends Stage {
        private final Anchor prey; private final V way; private final double chest; private final boolean full;
        Union(Anchor stage, Anchor prey, V way, double chest, boolean full) { super(stage, UNION + 18); this.prey = prey; this.way = way; this.chest = chest; this.full = full; }
        @Override public void frame(int age, Canvas c) {
            V at = here(c, prey.at()), low = at.sub(new V(0, chest - .06, 0)), dir = here(c, prey.at().add(way)).sub(at), left = V.UP.cross(dir).unit();
            if (age == 0) { c.sound(Layer.WARNING, "item.trident.return", .9f, .6f); c.sound(Layer.WARNING, "item.armor.equip_chain", .8f, .7f); }
            if (age == 6) c.soundAt(Layer.BODY, at, "item.trident.throw", .9f, .6f);
            if (age <= UNION) for (int i = 0; i < SLOTS; i++) {
                double a = i * Math.PI / 3 + .3, far = 2.6 - 1.7 * in(span(age, 0, UNION));
                c.beam(i, full ? GOLD : STEEL, low.add(VfxMath.polar(far, a, 0)), low.add(VfxMath.polar(far + .8, a, 0)), .09 * span(age, 0, 4) + .005);
            }
            int t = age - UNION - 1;
            if (t < 0) return;
            V[] through = {dir.mul(.8).sub(V.UP.mul(.6)), left.mul(-1), left.sub(dir.mul(.5)), left.mul(-.8).add(dir.mul(.6)).sub(V.UP.mul(.5)), dir.mul(-.3).add(V.UP), left.add(V.UP.mul(.9)), left.mul(-1).add(V.UP.mul(.9)), V.UP};
            for (int i = 0; i < through.length; i++) {
                double run = out(span(t, 0, 9)), keep = 1 - in(span(t, 2, 11));
                if (keep > .03) c.beam(i, i % 2 == 0 ? GOLD : WHITE, at.add(through[i].unit().mul(.4 + 2.2 * run)), at.add(through[i].unit().mul(.4 + 2.2 * run + 1.5 * keep)), (full ? .15 : .1) * keep + .01);
            }
            if (t < 8) glint(c, 8, at.sub(dir.mul(.6)), full ? 2 : 1.3, t);
            if (t < 9) ring(c, 10, t < 2 ? WHITE : GOLD, at, dir, .4 + (full ? 2.2 : 1.4) * out(span(t, 0, 8)), 12, .15 * (1 - span(t, 1, 9)) + .005, .2 + t * .07);
            if (t < 16) debris(c, 26, RUBBLE, 6, low, .14, .4, t, .26 * (1 - span(t, 9, 16)) + .01);
            if (t != 0) return;
            if (full) c.shake(12);
            crash(c, low, full ? 30 : 16, .3); burst(c, Layer.IMPACT, ParticleKind.CRIT, at, 24, .5);
            c.soundAt(Layer.IMPACT, at, "item.mace.smash_ground_heavy", 1, full ? .7f : 1); c.soundAt(Layer.IMPACT, at, "block.anvil.land", .7f, .7f);
            if (full) { c.soundAt(Layer.IMPACT, at, "block.bell.use", 1, .7f); c.soundAt(Layer.BODY, at, "block.note_block.iron_xylophone", .8f, 1.6f); }
        }
    }
}
