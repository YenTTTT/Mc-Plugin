package com.customrpg.crown.boss.crypt;

import com.customrpg.crown.boss.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.entity.LivingEntity;

import java.util.*;

import static com.customrpg.crown.boss.crypt.CryptParts.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Everything one sees and hears of the king of the tomb. */
final class CryptVfx {
    private CryptVfx() {}
    private static final V X = new V(1, 0, 0);
    private static final int TEAL = 0x3E8FA8, SAFE = 0x58D68D, INK = 0x8A1A1A;

    /** It runs from his left hand to a ring on a sarcophagus. */
    static final class Chain {
        final int coffin;
        final long since;
        long shaken = -1000;
        LivingEntity guard;
        Spot ring;
        Chain(int coffin, long since) { this.coffin = coffin; this.since = since; }
    }
    /** What he has with him and around him at the moment. The fight changes it, the picture follows. */
    static final class Kit {
        final List<Chain> chains = new ArrayList<>();
        /** Sarcophagi that wait for a verdict. */
        final Set<Integer> graves = new HashSet<>();
        final Figure figure = new Figure(ARMOUR);
        final Motion arm;
        /** He stands this far behind his body: only while he walks in. */
        double back;
        /** Radius of the small chamber, 0 before there is one, and when its doors began to come and will slam. */
        double room;
        long closing, slam = Long.MIN_VALUE / 2;
        V grip = V.ZERO;
        Kit(Motion arm) { this.arm = arm; }
        double radius(long now) {
            double come = room + (Walls.FROM - room) * (1 - smooth(span(now - closing, 0, Walls.COME))), shut = now < slam ? in(span(now, slam - 7, slam)) : 1 - smooth(span(now, slam + 3, slam + 14));
            return come + (Walls.SHUT - come) * shut;
        }
    }
    /** Armour, skull, cloak and sword. */
    static final class Gear extends TrackedEffect {
        private final Kit kit;
        private final double floor;
        private V before, left = new V(.9, 1.5, .3);
        Gear(Anchor anchor, Kit kit, double floor) { super(anchor, VfxRuntime.MAX_DURATION, 2); this.kit = kit; this.floor = floor; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            V way = anchor.direction() == null ? V.FORWARD : anchor.direction(), at = anchor.at().sub(way.mul(kit.back));
            double moved = before == null ? 0 : Math.min(.5, Math.hypot(at.x() - before.x(), at.z() - before.z()));
            before = at;
            Canvas body = c.child(0, new V(0, 0, -kit.back), V.FORWARD);
            var pose = kit.arm.pose();
            var figure = kit.figure;
            // The left hand holds the chains as long as there are any; a planted sword takes both hands.
            boolean both = pose.way().y() < -.8;
            V wish = both ? pose.at().add(new V(.3, .12, .02)) : !kit.chains.isEmpty() ? new V(.95, 1.75 + Math.sin(age * .2) * .05, .75) : figure.chest(new V(.98, -.12, .2));
            left = left.lerp(wish, .25);
            figure.draw(body, 0, age, moved, at.y() - floor, pose.at(), left);
            sword(body, 20, SWORD, pose.at(), pose.way(), pose.face(), LENGTH);
            Quat turn = figure.torso().slerp(Quat.IDENTITY, .55).mul(Quat.axis(X, .06 + figure.kneel * .25 + Math.sin(age * .07) * .03));
            skull(body, 30, figure.neck().add(turn.rotate(new V(0, .37, .04))), turn, 1, age % 80 < 3 ? .2 : 1, true);
            cloak(body, 45, figure, Math.min(1, moved * 7), age * .09);
            V side = new V(way.z(), 0, -way.x());
            kit.grip = at.add(side.mul(left.x())).add(new V(0, left.y(), 0)).add(way.mul(left.z()));
            if (moved > .03 && age % 10 == 0) c.sound(Layer.BODY, "entity.iron_golem.step", .6f, .5f);
            if (age % 9 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .03), figure.neck().add(VfxMath.polar(.3, age, .8)));
        }
    }
    /** The chains, and the golden rings at their ends that want to be struck. */
    static final class Chains extends TrackedEffect {
        static final double RING = CryptFight.COFFIN - 1.1;
        private static final int LINKS = 6;
        private final Kit kit;
        Chains(Anchor anchor, Kit kit) { super(anchor, VfxRuntime.MAX_DURATION, 2); this.kit = kit; }
        @Override public double extent() { return 24; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            long now = kit.arm.clock();
            V hand = c.local(kit.grip);
            for (Chain chain : kit.chains) {
                int slot = chain.coffin * 20;
                V ring = VfxMath.polar(RING, chain.coffin * Math.PI * 2 / CryptFight.COFFINS, 1.1);
                double come = out(span(now - chain.since, 0, 9)), shake = Math.exp(-(now - chain.shaken) / 5.0) * .2;
                V end = hand.lerp(ring, come).add(new V(jitter(age, 1) * shake, jitter(age, 2) * shake, 0));
                chain(c, slot, hand, end, LINKS, .9 * (1 - .7 * come) + .1 * Math.sin(age * .13 + chain.coffin), .75);
                if (come < 1) continue;
                c.model(slot + 8, GOLD, ring, new V(.42, .42, .42).mul(1 + shake * 2), Quat.axis(V.UP, age * .06));
                BossVfx.beckon(c, slot + 10, ring.sub(new V(0, .15, 0)), .8, 1, age);
            }
            if (!kit.chains.isEmpty() && age % 26 == 0) c.sound(Layer.BODY, "block.chain.step", .6f, .5f);
        }
    }

    // ---- entrance

    /** A gate stands up behind him and opens. He comes through, and it locks itself behind his back. */
    record Arrival() implements Effect {
        static final int OPEN = 20, WALK = 28, STEPS = 26, TICKS = 72;
        static final double WAY = 3.4;
        @Override public int duration() { return TICKS; }
        @Override public void frame(int age, Canvas c) {
            double rise = out(span(age, 0, 14)) * (1 - in(span(age, 62, TICKS))), open = smooth(span(age, 14, 26)) * (1 - in(span(age, 52, 58)));
            gate(c, 0, new V(0, 0, -WAY - .9), rise, open);
            if (age < 14 || age > 60) for (int i = 0; i < 4; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .05), new V(jitter(age, i) * 2.4, .1, -WAY - .9));
            if (open > .3 && age % 2 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.FORWARD, .12), new V(jitter(age, 8) * 1.4, 1 + noise(age, 9) * 3, -WAY - .6));
            if (age == 1) { c.sound(Layer.IMPACT, "block.deepslate.break", 1, .5f); c.sound(Layer.BODY, "entity.warden.dig", .7f, .6f); }
            if (age == 15) c.sound(Layer.IMPACT, "block.iron_door.open", 1, .5f);
            if (age == 22) c.sound(Layer.BODY, "block.beacon.activate", .6f, .5f);
            if (age == 57) { c.sound(Layer.IMPACT, "block.iron_door.close", 1, .5f); c.sound(Layer.IMPACT, "block.anvil.land", .5f, .5f); }
            if (age == 64) c.sound(Layer.IMPACT, "item.armor.equip_netherite", 1, .5f);
        }
    }

    // ---- sword

    /** @param side 1 from his right to his left, -1 back again */
    record Cleave(int windup, double range, double degrees, int side) implements Effect {
        @Override public int duration() { return windup + 11; }
        @Override public void frame(int age, Canvas c) {
            if (age == 2) c.sound(Layer.BODY, "block.grindstone.use", .5f, .5f);
            if (age == windup - 3) c.sound(Layer.IMPACT, "entity.player.attack.sweep", 1, .5f);
            if (age == windup) c.sound(Layer.IMPACT, "item.trident.riptide_1", .7f, .5f);
            double cut = out(span(age, windup - 3, windup + 2)), fade = 1 - span(age, windup + 3, windup + 11);
            if (cut <= 0 || fade <= 0) return;
            double wide = degrees * cut, middle = side * Math.toRadians(-degrees / 2 + wide / 2);
            for (int i = 0; i < 2; i++)
                crescent(c, i * 8, i == 0 ? PALE : GOLD, new V(0, 1.65 - i * .14, 0), new V(0, 1, .05 * side), VfxMath.polar(1, middle - side * i * .1, 0), range * (.94 - i * .1), wide * (1 - i * .2), 8, (1 - i * .72) * fade);
            if (age < windup + 3) for (int i = 0; i < 7; i++) c.point(Layer.IMPACT, Paint.of(ParticleKind.CRIT), VfxMath.polar(range * .92, side * (Math.toRadians(-degrees / 2) + Math.toRadians(wide) * i / 6), 1.5));
        }
    }
    record Lunge(int windup) implements Effect {
        @Override public int duration() { return windup + 16; }
        @Override public void frame(int age, Canvas c) {
            if (age == 2) c.sound(Layer.BODY, "item.armor.equip_chain", 1, .5f);
            if (age < windup) { if (age % 3 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SOUL_FLAME), new V(-.7, 1.75, 1.4 * span(age, 0, windup))); return; }
            double q = span(age, windup, windup + 8), gone = 1 - span(age, windup + 6, windup + 16);
            for (int i = 0; i < 3; i++) c.beam(i, PALE, new V((i - 1) * .7, 1 + (i % 2) * .8, Math.max(0, q * 8 - 4)), new V((i - 1) * .7, 1 + (i % 2) * .8, .2 + q * 9), .16 * gone + .01);
            if (age == windup) { c.sound(Layer.IMPACT, "entity.ravager.attack", .9f, .5f); c.sound(Layer.IMPACT, "item.trident.throw", 1, .5f); }
        }
    }

    // ---- doors

    /**
     * Doors side by side that cross the room. The picture and the blow use the same numbers; places are local to the
     * middle of the arena.
     * @param angle where they go
     * @param room  they start this far behind the middle and end this far beyond it
     * @param open  number of the door one can walk through
     */
    record Row(double angle, double room, double speed, int open) {
        static final double WIDTH = 4;
        private static final double GAP = 1.75, THICK = .7;
        V along() { return VfxMath.polar(1, angle, 0); }
        V side() { return new V(Math.cos(angle), 0, -Math.sin(angle)); }
        int ticks() { return (int) Math.ceil(room * 2 / speed); }
        int count() { return (int) Math.ceil(room * 2 / WIDTH) | 1; }
        double place(double t) { return speed * t - room; }
        /** The middle of a door, measured across the way. */
        double middle(int door) { return (door - (count() - 1) / 2.0) * WIDTH; }
        int door(double x, double z) { return (int) Math.round((x * Math.cos(angle) - z * Math.sin(angle)) / WIDTH + (count() - 1) / 2.0); }
        boolean covers(double x, double z, double t) {
            return Math.abs(x * Math.sin(angle) + z * Math.cos(angle) - place(t)) <= THICK && Math.abs(x * Math.cos(angle) - z * Math.sin(angle) - middle(open)) > GAP;
        }
    }
    record Doors(Row row, int windup) implements Effect {
        private static final double HIGH = 4.2;
        @Override public int duration() { return windup + row.ticks() + 10; }
        @Override public double extent() { return 28; }
        @Override public void frame(int age, Canvas c) {
            int t = age - windup;
            double place = row.place(Math.clamp(t, 0, row.ticks())), up = out(span(age, 0, windup * .6)) * (1 - in(span(t, row.ticks(), row.ticks() + 10))), shake = t < 0 && age > windup * .6 ? .04 : 0;
            Quat turn = Quat.axis(V.UP, row.angle);
            for (int i = 0; i < row.count(); i++) {
                double across = row.middle(i);
                // Doors leave the wall only where there is a room in front of it.
                double rise = up * Math.clamp((row.room + 2.6 - Math.hypot(place, across)) / 2, 0, 1), high = HIGH * rise;
                if (rise < .04) continue;
                V at = row.along().mul(place).add(row.side().mul(across + jitter(age, i) * shake));
                int slot = i * 8;
                if (i != row.open) {
                    c.model(slot, i % 2 == 0 ? SLAB : FRAME, at.add(new V(0, high / 2, 0)), new V(3.9, high, .55), turn);
                    c.model(slot + 1, SEAL, at.add(new V(0, high * .55, 0)), new V(1.5, 1.5 * rise, .72), turn);
                    c.model(slot + 2, Look.sheet((int) (150 * rise) << 24 | TEAL), at.add(row.along().mul(.95)).add(new V(0, .06, 0)), new V(3.9, 1.2, 1), Quat.look(V.UP, row.along()));
                    continue;
                }
                c.model(slot, SEAL, at.add(new V(0, high + .05, 0)), new V(4, .55 * rise, .75), turn);
                for (int j = -1; j < 2; j += 2) {
                    c.model(slot + 2 + j, SLAB, at.add(row.side().mul(j * 1.9)).sub(row.along().mul(.75)).add(new V(0, high * .46, 0)), new V(.22, high * .92, 1.6), turn);
                    c.model(slot + 5 + j, GREEN, at.add(row.side().mul(j * 1.72)).add(new V(0, high * .46, .0)), new V(.12, high * .92, .16), turn);
                }
                c.model(slot + 7, Look.sheet((int) (120 * rise) << 24 | SAFE), at.add(row.along().mul(2.6)).add(new V(0, .06, 0)), new V(3.4, 5.2, 1), Quat.look(V.UP, row.along()));
            }
            V from = row.along().mul(place);
            if (age == 1) c.soundAt(Layer.IMPACT, from, "block.deepslate.break", 1, .5f);
            if (age == (int) (windup * .6)) c.sound(Layer.IMPACT, "block.iron_door.close", 1, .5f);
            if (t == 0) { c.soundAt(Layer.IMPACT, from, "block.piston.extend", 1, .5f); c.soundAt(Layer.IMPACT, from, "entity.ravager.step", 1, .5f); }
            if (t > 0 && t < row.ticks() && t % 7 == 0) c.soundAt(Layer.BODY, from, "block.grindstone.use", .8f, .5f);
            if (t >= 0 && t < row.ticks()) for (int i = 0; i < 3; i++) {
                double across = jitter(age, i) * Math.sqrt(Math.max(0, row.room * row.room - place * place));
                c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .05), from.add(row.side().mul(across)).add(new V(0, .1, 0)));
            }
        }
    }
    /** In the last phase the room is as small as these doors leave it. */
    static final class Walls extends TrackedEffect {
        static final int COME = 44;
        static final double FROM = 15, SHUT = 4.4;
        private static final int DOORS = 16;
        private final Kit kit;
        Walls(Anchor anchor, Kit kit) { super(anchor, VfxRuntime.MAX_DURATION, 2); this.kit = kit; }
        @Override public double extent() { return 24; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            long now = kit.arm.clock();
            double r = kit.radius(now), rise = out(span(age, 0, 14));
            for (int i = 0; i < DOORS; i++) {
                double a = i * Math.PI * 2 / DOORS, high = 4 * rise;
                // A door in front of a sarcophagus that waits for a verdict sinks away.
                if (i % 2 == 0 && kit.graves.contains(i / 2)) high = .25;
                c.model(i, i % 2 == 0 ? SLAB : FRAME, VfxMath.polar(r, a, high / 2), new V(r * 2 * Math.tan(Math.PI / DOORS) + .1, high, .5), Quat.axis(V.UP, a));
            }
            if (age == 1) c.sound(Layer.IMPACT, "block.deepslate.break", 1, .5f);
            if (age < COME && age % 6 == 2) c.sound(Layer.BODY, "block.grindstone.use", 1, .5f);
            if (age < COME) for (int i = 0; i < 6; i++) c.point(Layer.BODY, Paint.moving(ParticleKind.DUST_PLUME, V.UP, .06), VfxMath.polar(r, noise(age, i) * Math.PI * 2, .1));
            if (age == COME) { c.sound(Layer.IMPACT, "block.iron_door.close", 1, .5f); c.shake(12); }
        }
    }
    /** All doors are going to shut. The only room left is around him. */
    record Locking(int strike, double near, double far) implements Effect {
        @Override public int duration() { return strike + 14; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            double gone = 1 - span(age, strike + 2, strike + 14), q = span(age, 0, strike);
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6;
                c.beam(i, GREEN, VfxMath.polar(near, a, .08), VfxMath.polar(near, a + Math.PI / 6, .08), .13 * gone + .01);
            }
            for (int i = 0; i < 2; i++) mark(c, 12 + i, (int) (70 * gone) << 24 | SAFE, new V(0, .05 + i * .01, 0), near * 1.5, i * Math.PI / 4);
            // Arrows of light show where everything goes.
            double run = q * 4 % 1, r = far - (far - near - .8) * run;
            if (age < strike) for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6 + Math.PI / 12;
                c.model(16 + i, Look.sheet((int) (60 + 150 * q) << 24 | TEAL), VfxMath.polar(r, a, .08), new V(r * .42, .5, 1), Quat.axis(V.UP, a).mul(Quat.axis(X, -Math.PI / 2)));
            }
            if (age % 8 == 2 && age < strike) c.sound(Layer.BODY, "block.iron_trapdoor.close", .8f, .5f + (float) q * .5f);
            if (age == strike) { c.sound(Layer.IMPACT, "block.iron_door.close", 1, .5f); c.sound(Layer.IMPACT, "block.anvil.land", 1, .5f); c.shake(12); }
            if (age == strike) for (int i = 0; i < 24; i++) c.point(Layer.IMPACT, Paint.moving(ParticleKind.DUST_PLUME, VfxMath.polar(-1, i * Math.PI / 12, .4), .2), VfxMath.polar(near + .6, i * Math.PI / 12, .3));
        }
    }

    // ---- guards and chains

    /** A lid slides off, a hand comes out. Local +z looks at the middle. */
    record Rising(int strike) implements Effect {
        @Override public int duration() { return strike + 24; }
        @Override public void frame(int age, Canvas c) {
            double slide = smooth(span(age, 4, strike * .7)) * (1 - smooth(span(age, strike + 8, strike + 20))), end = 1 - span(age, strike + 20, strike + 24);
            lid(c, 0, slide, end);
            double up = out(span(age, strike * .5, strike)), away = 1 - in(span(age, strike, strike + 6));
            if (up > 0 && away > .05) for (int i = 0; i < 2; i++) {
                V elbow = new V((i == 0 ? -.35 : .35), 1 + up * .5, .1), hand = elbow.add(new V(0, .35 * up, .55 * up));
                c.beam(4 + i * 2, BONE, new V(i == 0 ? -.35 : .35, .9, -.1), elbow, .16 * away);
                c.beam(5 + i * 2, BONE, elbow, hand, .14 * away);
            }
            if (age % 3 == 0 && slide > .2) c.point(Layer.BODY, Paint.moving(ParticleKind.SOUL, V.UP, .06), new V(jitter(age, 1) * 1.1, 1.5, 0));
            if (age == 4) c.sound(Layer.BODY, "block.grindstone.use", 1, .5f);
            if (age == strike) { c.sound(Layer.IMPACT, "entity.skeleton.ambient", 1, .5f); c.sound(Layer.IMPACT, "block.chain.place", 1, .5f); }
        }
    }
    /** 2 slots. The lid of a sarcophagus, pushed back, and the light under it. The stone below belongs to the map. */
    private static void lid(Canvas c, int slot, double slide, double size) {
        // The long side of every sarcophagus lies from west to east, whichever way it is seen.
        Quat turn = level(c);
        c.model(slot, LID, new V(0, 1.68 + swell(slide) * .12, -slide * .8), new V(3.1, .24, 1.15).mul(Math.max(.02, size)), Quat.axis(X, -slide * .3).mul(turn));
        if (slide > .05) c.model(slot + 1, EYE, new V(0, 1.5, 0), new V(2.6 * slide, .06, .75), turn);
    }
    private static Quat level(Canvas c) {
        V east = c.local(c.origin().add(X)).sub(c.local(c.origin()));
        return Quat.axis(V.UP, Math.atan2(-east.z(), east.x()));
    }
    /** The chain flies back to him. */
    record Snap(V to) implements Effect {
        @Override public int duration() { return 16; }
        @Override public double extent() { return 26; }
        @Override public void frame(int age, Canvas c) {
            double q = in(span(age, 0, 9)), size = 1 - span(age, 8, 16);
            V tail = V.ZERO.lerp(to, q).add(new V(0, swell(q) * 1.6, 0));
            if (size > .1) chain(c, 0, tail, to.add(new V(0, -.4, 0)), 6, -.6 * (1 - q), .75 * size);
            debris(c, 8, GOLD, 7, V.ZERO, .16, .3, age, .2 * size + .01);
            if (age == 0) { c.sound(Layer.IMPACT, "block.chain.break", 1, .5f); c.sound(Layer.IMPACT, "item.shield.break", .9f, .6f); burst(c, Layer.IMPACT, ParticleKind.CRIT, V.ZERO, 16, .4); }
            if (age == 9) c.soundAt(Layer.IMPACT, to, "block.chain.fall", 1, .5f);
        }
    }

    // ---- the verdict

    /** Eight lids rattle, and names fall from the ceiling. */
    record Sentence(double far) implements Effect {
        static final int TICKS = 46;
        @Override public int duration() { return TICKS; }
        @Override public double extent() { return 24; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < 8; i++) {
                double knock = swell(span((age + i * 3) % 12, 0, 5)) * span(age, 10, 16) * (1 - span(age, 36, TICKS));
                c.model(i, LID, VfxMath.polar(far, i * Math.PI / 4, 1.66 + knock * .3), new V(3.1, .22, 1.15).mul(1 - .98 * in(span(age, 40, TICKS))), Quat.axis(X, knock * .14));
            }
            for (int i = 0; i < 10; i++) {
                double q = span(age, 8 + i * 2, 30 + i * 2);
                if (q <= 0 || q >= 1) continue;
                c.model(10 + i, PAPER, VfxMath.polar(2 + 7 * noise(3, i), i * 2.4 + q, 8 * (1 - q)), new V(.5, .03, .7), Quat.axis(new V(1, .4, jitter(2, i)), Math.sin(age * .22 + i) * .7));
            }
            if (age == 14) { c.sound(Layer.IMPACT, "block.anvil.land", .7f, .5f); c.sound(Layer.IMPACT, "block.bell.resonate", .7f, .5f); }
            if (age > 12 && age < 38 && age % 4 == 0) c.soundAt(Layer.BODY, VfxMath.polar(far, age * 2.1, 1), "block.deepslate.hit", 1, .5f);
            if (age == 24) c.sound(Layer.BODY, "item.book.page_turn", 1, .6f);
        }
    }
    /** A sentence hangs over somebody's head and comes closer. */
    static final class Accused extends TrackedEffect {
        private final int strike;
        Accused(Anchor anchor, int strike) { super(anchor, strike + 2, 2); this.strike = strike; }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (closing > 0) return;
            double q = span(age, 0, strike), open = out(span(age, 6, 16));
            Quat turn = Quat.axis(V.UP, age * .06);
            scroll(c, 0, new V(0, 3.3 - .4 * q + Math.sin(age * .14) * .06, 0), turn, 1, open, "罪");
            if (open > .6) c.model(4, Look.glyph("罪", 0xFF000000 | INK), new V(0, 3.3 - .4 * q + Math.sin(age * .14) * .06, 0).add(turn.rotate(new V(0, 0, -.05))), .8, turn.mul(Quat.axis(V.UP, Math.PI)));
            for (int i = 0; i < 8; i++) {
                // Eight strokes around the feet go out one after the other: that is the time left.
                double left = Math.clamp((1 - q) * 8 - i, 0, 1), a = i * Math.PI / 4;
                if (left > .05) c.model(6 + i, Look.sheet(0xD0000000 | INK), VfxMath.polar(1.15, a, .09), new V(.75 * left, .2, 1), Quat.axis(V.UP, a).mul(Quat.axis(X, -Math.PI / 2)));
            }
            if (age == 6) c.sound(Layer.IMPACT, "item.book.page_turn", 1, .6f);
            if (age % Math.max(4, 16 - (int) (12 * q)) == 0) c.sound(Layer.BODY, "block.note_block.basedrum", .8f, .6f + (float) q * .5f);
        }
    }
    /** This one is empty. Its light reaches as far as one has to come. */
    record Grave(int strike, double beside, double room) implements Effect {
        @Override public int duration() { return strike + 12; }
        @Override public void frame(int age, Canvas c) {
            double open = smooth(span(age, 2, 16)) * (1 - in(span(age, strike + 4, strike + 10))), end = 1 - span(age, strike + 8, strike + 12);
            lid(c, 0, open, end);
            V middle = new V(0, .07, beside);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                c.beam(3 + i, GREEN, middle.add(VfxMath.polar(room, a, 0)), middle.add(VfxMath.polar(room, a + Math.PI / 4, 0)), .12 * end + .01);
            }
            mark(c, 12, (int) (90 * end) << 24 | SAFE, middle, room * 1.6, 0);
            if (age % 2 == 0) c.point(Layer.BODY, Paint.moving(ParticleKind.GROWTH, V.UP, .08), new V(jitter(age, 1) * 1.2, 1.7, 0));
            if (age == 3) c.sound(Layer.BODY, "block.grindstone.use", 1, .6f);
        }
    }
    /** The paper goes where it belongs, and the lid falls. From is local, +z looks at the middle. */
    record Delivered(V from) implements Effect {
        @Override public int duration() { return 22; }
        @Override public void frame(int age, Canvas c) {
            double q = smooth(span(age, 0, 10));
            if (q < 1) scroll(c, 0, from.lerp(new V(0, 1.5, 0), q).add(new V(0, swell(q) * .9, 0)), Quat.axis(X, q * 6), 1 - .4 * q, 1 - q, "");
            if (age >= 10) debris(c, 6, DUST, 8, new V(0, 1.6, 0), .12, .22, age - 10, .2 * (1 - span(age, 16, 22)) + .01);
            if (age == 1) c.sound(Layer.BODY, "item.book.page_turn", 1, 1);
            if (age == 11) { c.sound(Layer.IMPACT, "block.anvil.land", .7f, .7f); c.sound(Layer.IMPACT, "block.deepslate.place", 1, .5f); burst(c, Layer.IMPACT, ParticleKind.WAX_ON, new V(0, 1.7, 0), 16, .3); }
        }
    }
    /** Nobody took it away from him. */
    record Judged() implements Effect {
        @Override public int duration() { return 20; }
        @Override public void frame(int age, Canvas c) {
            double down = in(span(age, 0, 3)), gone = 1 - in(span(age, 9, 20));
            sword(c, 0, SWORD, new V(0, 8 - 4.4 * down, 0), new V(0, -1, 0), V.FORWARD, 4.4 * gone + .06);
            for (int i = 0; i < 8; i++) if (age >= 3) c.model(6 + i, DUST, VfxMath.polar(1.3 * out(span(age, 3, 8)), i * Math.PI / 4, .1), new V(.8, .3, .6).mul(gone + .02), Quat.axis(V.UP, i * Math.PI / 4).mul(Quat.axis(X, -.6)));
            if (age == 3) { c.sound(Layer.IMPACT, "block.anvil.land", 1, .5f); c.sound(Layer.IMPACT, "entity.wither.break_block", .6f, .6f); burst(c, Layer.IMPACT, ParticleKind.CRIT, new V(0, .5, 0), 20, .5); }
        }
    }

    // ---- the end

    /** He kneels, lays down sword and crown, and holds out what he has written. Behind him the gate opens, from outside. */
    static final class Confession implements Effect {
        static final int TICKS = 100;
        private static final Motion.Pose LYING = Motion.pose(new V(-1.35, .1, .3), new V(-.15, 0, 1), V.UP);
        private final Figure figure = new Figure(ARMOUR);
        private V head = new V(0, 3, 0);
        Confession() { figure.kneel = 2; }
        @Override public int duration() { return TICKS; }
        @Override public int modelBudget() { return 64; }
        @Override public void frame(int age, Canvas c) {
            double end = 1 - in(span(age, TICKS - 12, TICKS)), lay = smooth(span(age, 14, 28)), give = smooth(span(age, 30, 46));
            if (age == 46) figure.bow = .1;
            var pose = LEANING.blend(LYING, lay);
            // He turns to dust from the feet up. The paper stays until the very last.
            double dust = span(age, 80, 92);
            V right = pose.at().lerp(new V(-.46, 1.5, 1.35), give), left = new V(.7, 1.1, .6).lerp(new V(.46, 1.5, 1.35), give);
            if (dust < .97) {
                figure.draw(c, 0, age, 0, 0, right, left);
                Quat turn = figure.torso().slerp(Quat.IDENTITY, .5).mul(Quat.axis(X, .1 + .4 * smooth(span(age, 48, 60))));
                head = figure.neck().add(turn.rotate(new V(0, .37, .04)));
                skull(c, 25, head, turn, 1, 1 - span(age, 66, 76), age < 52);
                cloak(c, 38, figure, 0, age * .05);
            }
            sword(c, 20, SWORD, pose.at(), pose.way(), pose.face(), LENGTH * Math.max(.02, end));
            if (age >= 52) {
                double fall = span(age, 52, 61), roll = smooth(span(age, 61, 76));
                V at = head.add(new V(0, .55, .2)).lerp(new V(.5, .5, 1.6), in(fall)).lerp(new V(1.7, .5, 2.5), roll);
                crown(c, 32, at, Quat.axis(X, fall * 1.5).mul(Quat.axis(V.UP, roll * 6)), end);
            }
            if (give > 0) scroll(c, 42, new V(0, 1.62 + .15 * Math.sin(age * .1) * dust, 1.62).lerp(new V(0, 2.2, 1.6), dust), Quat.axis(X, -.75), .9 * Math.max(.05, end), out(span(age, 46, 58)), "");
            gate(c, 48, new V(0, 0, -3.6), out(span(age, 18, 36)) * end, smooth(span(age, 58, 84)));
            if (dust > 0 && dust < 1) for (int i = 0; i < 8; i++) c.point(Layer.IMPACT, Paint.moving(i % 2 == 0 ? ParticleKind.WAX_ON : ParticleKind.WHITE_ASH, V.UP, .1), new V(jitter(age, i) * .8, .2 + dust * 2.8, jitter(age, i + 20) * .6));
            if (age == 2) c.sound(Layer.IMPACT, "item.armor.equip_gold", 1, .5f);
            if (age == 12) c.sound(Layer.IMPACT, "entity.iron_golem.step", 1, .5f);
            if (age == 27) c.sound(Layer.IMPACT, "block.anvil.place", .5f, .6f);
            if (age == 20) c.sound(Layer.BODY, "entity.warden.dig", .4f, .6f);
            if (age == 46) c.sound(Layer.BODY, "item.book.page_turn", 1, .6f);
            if (age == 61 || age == 67 || age == 73) c.sound(Layer.BODY, "block.chain.hit", .5f, 1.4f + (age - 61) * .03f);
            if (age == 58) c.sound(Layer.IMPACT, "block.iron_door.open", .8f, .5f);
            if (age == 82) c.sound(Layer.BODY, "block.beacon.deactivate", .7f, .7f);
        }
    }
}
