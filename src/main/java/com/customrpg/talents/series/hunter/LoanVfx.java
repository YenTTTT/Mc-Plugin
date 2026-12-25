package com.customrpg.talents.series.hunter;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import static com.customrpg.talents.series.hunter.HunterVfx.*;
import static com.customrpg.vfx.VfxShapes.*;

/** Aura lent out: a ledger over the head of whoever owes it, and the seal that closes the account. */
final class LoanVfx {
    private LoanVfx() {}
    private static final int COINS = 6;
    private static final Look COVER = Look.block("green_terracotta"), PAPER = Look.block("smooth_quartz"), LINE = Look.block("green_concrete");

    /** 1 slot. */
    private static void coin(Canvas c, int slot, V at, V axis, double size, int i) {
        if (size > .02) c.model(slot, i % 2 == 0 ? GOLD : SUN, at, new V(size, size * .26, size), Quat.stand(axis).mul(Quat.axis(V.UP, i * .6)));
    }
    /** The colour of a debt: green while it is young, gold when it pays, red when it is full. */
    private static int ink(double share) { return share >= 1 ? 0xFFFF6048 : share > .6 ? 0xFFFFC93A : 0xFFB8FF7A; }
    /** 6 slots. An open book, its pages toward local +z of the turn. Open runs from 0, shut, to 1. */
    private static void book(Canvas c, int slot, V at, Quat turn, double size, double open) {
        if (size < .03) return;
        for (int side = -1; side <= 1; side += 2) {
            Quat leaf = turn.mul(Quat.axis(V.UP, side * (Math.PI / 2 - open * 1.22)));
            V half = leaf.rotate(new V(side * .27, 0, 0)).mul(size);
            int first = slot + (side < 0 ? 0 : 2);
            c.model(first, COVER, at.add(half), new V(.56, .72, .05).mul(size), leaf);
            c.model(first + 1, PAPER, at.add(half).add(leaf.rotate(new V(-side * .02, 0, .045)).mul(size)), new V(.48, .62, .06).mul(size), leaf);
        }
        c.model(slot + 4, GOLD, at.add(turn.rotate(new V(0, 0, -.03)).mul(size)), new V(.08, .76, .08).mul(size), turn);
        c.model(slot + 5, LINE, at.add(turn.rotate(new V(-.27, -.08, .16)).mul(size)), new V(.3, .05, .02).mul(size * open), turn.mul(Quat.axis(V.UP, -.35)));
    }

    /**
     * The ledger. The anchor stands on top of the debtor's head; its value is the share he owes and its phase counts
     * the blows that made it more. It arrives as one coin from where the aura was.
     */
    static final class Ledger extends TrackedEffect {
        static final int FLIGHT = 6;
        private final Anchor owner; private final V from; private final boolean staged;
        private int blows, struck = -100, coins, fullAt = -1;
        Ledger(Anchor head, Anchor owner, V from, int ticks, boolean staged) { super(head, ticks, 5); this.owner = owner; this.from = from; this.staged = staged; blows = head.phase; }
        @Override public double extent() { return 32; }
        @Override protected void draw(int age, double closing, Canvas c) {
            // This canvas moves with the head, so places in the demonstration are taken from there.
            V start = staged ? from.sub(anchor.at()) : c.local(from), lender = staged ? owner.at().sub(anchor.at()) : c.local(owner.at());
            double share = Math.clamp(anchor.value, 0, 1), gone = 1 - in(closing), size = Math.clamp(.8 + lender.length() * .035, .85, 1.45);
            V book = new V(0, .62 * size + .05 * Math.sin(age * .13), 0);
            if (age == 0) c.soundAt(Layer.IMPACT, start, "block.vault.insert_item", .8f, 1.3f);
            if (age < FLIGHT) {
                double t = age / (double) FLIGHT;
                V at = VfxMath.bezier(start, start.lerp(book, .3).add(new V(0, 1.4, 0)), start.lerp(book, .7).add(new V(0, 1.5, 0)), book, t);
                coin(c, 0, at, VfxMath.rotate(V.UP, new V(1, 0, 0), age * 1.1), .42, 0);
                c.point(Layer.BODY, Paint.dust(PALE, 1), at);
                return;
            }
            if (anchor.phase != blows) { blows = anchor.phase; if (age - struck > 2) c.sound(Layer.BODY, "block.amethyst_block.hit", .5f, .8f + (float) share); struck = age; }
            if (share >= 1 && fullAt < 0) { fullAt = age; c.sound(Layer.IMPACT, "block.bell.use", .8f, 1.6f); }
            if (age == FLIGHT) { c.sound(Layer.IMPACT, "item.book.page_turn", 1, .8f); c.sound(Layer.IMPACT, "block.note_block.bell", .7f, .9f); }
            double pulse = .22 * Math.max(0, 1 - (age - struck) / 5.0) + (fullAt >= 0 ? .08 * Math.sin((age - fullAt) * .5) + .06 : 0), grown = pop(span(age, FLIGHT, FLIGHT + 5)) * gone;
            Quat turn = Quat.look(new V(lender.x(), 0, lender.z()).unit());
            book(c, 0, book, turn, .82 * size * grown, .25 + .75 * out(span(age, FLIGHT, FLIGHT + 7)));
            if (grown > .1) c.model(6, Look.glyph(String.valueOf(Math.round(share * 100)), ink(share)), book.add(turn.rotate(new V(0, .62 * size, .12))), 1.15 * size * grown * (1 + pulse), turn);
            // Interest piles up beside the book, a coin for every sixth of it.
            int now = 1 + (int) (share * (COINS - 1) + 1e-6);
            if (now != coins) { if (now > coins && coins > 0) c.sound(Layer.BODY, "entity.experience_orb.pickup", .35f, .9f + .12f * now); coins = now; }
            for (int i = 0; i < coins; i++) coin(c, 7 + i, book.add(turn.rotate(new V(-.72 * size, -.3 * size + i * .1 * size, .1 + .03 * jitter(c.seed(), i)))), V.UP, .34 * size * grown * (i == coins - 1 ? 1 + pulse : 1), i);
        }
    }

    /** The account is closed: a seal comes down on the debtor, and coins fly home. The anchor is the top of his head, +z points at the lender. */
    static final class Collect implements Effect {
        static final int STAMP = 6;
        private final Anchor head, owner; private final double share, height; private final boolean staged;
        Collect(Anchor head, Anchor owner, double share, double height, boolean staged) { this.head = head; this.owner = owner; this.share = share; this.height = height; this.staged = staged; }
        @Override public int duration() { return 32; }
        @Override public double extent() { return 32; }
        @Override public void frame(int age, Canvas c) {
            V top = seen(c, staged, head.at()), belt = seen(c, staged, owner.at()), home = belt.add(top.sub(belt).scale(new V(1, 0, 1)).unit().mul(.7)).sub(new V(0, .15, 0));
            double size = .75 + .75 * share, fall = age < 3 ? 0 : in(span(age, 3, STAMP)), gone = 1 - in(span(age, 13, 20));
            // The seal: a broad face, a neck and a knob, hanging for three ticks before it falls.
            V face = top.add(new V(0, .06 + (1.7 + .25 * out(span(age, 0, 3))) * (1 - fall) - .12 * size * swell(span(age, STAMP, STAMP + 4)), 0));
            double grown = size * pop(span(age, 0, 3)) * gone, flat = age < STAMP ? 1 : 1 - .35 * swell(span(age, STAMP, STAMP + 5));
            if (grown > .03) {
                Quat turn = Quat.axis(V.UP, .35);
                c.model(0, EMERALD, face.add(new V(0, .05 * grown, 0)), new V(1.0, .1, 1.0).mul(grown), turn);
                c.model(1, GOLD, face.add(new V(0, .22 * grown * flat, 0)), new V(1.16, .26 * flat, 1.16).mul(grown), turn);
                c.model(2, ORE, face.add(new V(0, .6 * grown * flat, 0)), new V(.38, .56 * flat, .38).mul(grown), turn);
                c.model(3, GOLD, face.add(new V(0, .98 * grown * flat, 0)), new V(.6, .34, .6).mul(grown), turn.mul(Quat.axis(V.UP, Math.PI / 4)));
                c.model(4, SUN, face.add(new V(0, .37 * grown * flat, 0)), new V(.95, .06, .95).mul(grown), turn);
            }
            if (age < 5) book(c, 5, top.add(new V(0, .5, 0)), Quat.IDENTITY, .8 * (1 - span(age, 3, 6)), 1 - in(span(age, 0, 3)));
            if (age == 2) c.soundAt(Layer.WARNING, top, "item.book.put", 1, .7f);
            int t = age - STAMP;
            if (t >= 0) {
                double fade = 1 - in(span(t, 2, 11));
                ring(c, 12, share > .6 ? SUN : AMBER, top.sub(new V(0, height * .5, 0)), V.UP, .4 + (1.1 + .9 * share) * out(span(t, 0, 7)), 12, .13 * fade + .004, 0);
                ring(c, 24, GLOW, top.sub(new V(0, height - .05, 0)), V.UP, .3 + (.9 + .6 * share) * out(span(t, 1, 8)), 10, .09 * fade + .004, .3);
                int many = 3 + (int) Math.round(5 * share);
                for (int i = 0; i < many; i++) {
                    double go = smooth(span(t, 2 + i * .8, 14 + i * 1.3));
                    if (go >= 1) continue;
                    V burst = top.add(VfxMath.polar(.9 + .5 * noise(c.seed(), i), i * 2.4, .5 + .6 * noise(c.seed(), i + 9)));
                    V at = VfxMath.bezier(top, burst, home.lerp(burst, .45).add(new V(0, .8, 0)), home, go);
                    coin(c, 34 + i, at, VfxMath.rotate(V.UP, scatter(c.seed(), i), age * .7), .34 * out(span(t, 0, 2)) * (1 - .85 * go * go), i);
                }
                if (t > 12 && t % 3 == 0 && t < 24) c.soundAt(Layer.BODY, home, "entity.experience_orb.pickup", .4f, 1 + .06f * t);
            }
            if (t == 0) {
                burst(c, Layer.IMPACT, ParticleKind.CRIT, top, (int) (8 + 10 * share), .4);
                c.soundAt(Layer.IMPACT, top, "block.anvil.land", .4f + .3f * (float) share, 1.5f); c.soundAt(Layer.IMPACT, top, "block.vault.eject_item", .9f, .8f);
                if (share > .6) c.soundAt(Layer.IMPACT, top, "item.mace.smash_ground", .8f, 1.1f);
            }
        }
    }
}
