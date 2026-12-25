package com.customrpg.talents.series.hunter;

import com.customrpg.talents.runtime.TalentRuntime.Preview;
import com.customrpg.talents.runtime.TalentRuntime.Stand;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Demonstrations: the effects of the real skills, acted out on targets that are not there. +z is ahead. */
final class HunterShow {
    private HunterShow() {}

    static Preview of(String skill) {
        Effect shown = switch (skill) {
            case "nen_cards" -> cards();
            case "nen_janken" -> janken();
            case "nen_en" -> en();
            case "nen_bungee" -> bungee();
            case "nen_chain" -> chain();
            case "nen_ko" -> new HandVfx.Ko(new Anchor(V.ZERO), 6, 2.8, 1, 24);
            case "nen_godspeed" -> godspeed();
            case "nen_kannon" -> kannon();
            case "nen_ken" -> ken();
            case "nen_loan" -> loan();
            case "nen_wind" -> wind();
            case "nen_cards_joker" -> jokers();
            case "nen_en_pull" -> enBack();
            case "nen_chain_holy" -> holy();
            case "nen_ten" -> ten();
            case "nen_zetsu" -> zetsu();
            case "nen_vow" -> vow();
            default -> null;
        };
        return shown == null ? null : new Preview(shown, Stand.FEET);
    }
    private static Anchor still() { return new Anchor(V.ZERO); }
    /** Moves an anchor along a path and turns it the way it goes. */
    private static void follow(Anchor anchor, V to) { V way = to.sub(anchor.at()); if (way.length() > .01) anchor.turn(way); anchor.move(to); }

    private static Effect cards() { return volley(Timeline.of(44), 0, null); }
    /** The four tricks one after the other. */
    private static Effect jokers() {
        Timeline show = Timeline.of(4 * 42 + 6);
        for (var trick : JokerVfx.Trick.values()) {
            int from = trick.ordinal() * 42;
            volley(show, from, trick);
            show.add(from + HunterVfx.Deck.FIRST + 3 * HunterVfx.Deck.GAP + 9, new JokerVfx.Played(trick, new Anchor(new V(0, -.1, -9)), 2, 1.8, .6, true), new V(0, 1, 9));
        }
        return show;
    }
    private static Timeline volley(Timeline show, int begin, JokerVfx.Trick joker) {
        V target = new V(0, 1, 9);
        var deck = new HunterVfx.Deck(still(), 4, true, joker);
        show.add(begin, deck);
        for (int i = 0; i < 4; i++) {
            int card = i, from = begin + HunterVfx.Deck.FIRST + i * HunterVfx.Deck.GAP, flight = 9;
            double side = i % 2 == 0 ? 1 : -1, wide = i < 2 ? 5.5 : 3.2, high = i < 2 ? 1.2 : 3.4;
            Anchor flying = new Anchor(new V(-.4, 1.1, .6));
            show.each(t -> {
                if (t == from) deck.fly(card, flying);
                if (t >= from && t <= from + flight) follow(flying, VfxMath.bezier(new V(-.4, 1.1, .6), new V(side * wide * .7, high, 2.5), new V(side * wide * .6, high, 7), target, (t - from) / (double) flight));
                if (t == from + flight) { flying.end(); deck.cut(target, new V(-side, 0, 1), false); }
            });
        }
        return show;
    }
    private static Effect janken() {
        Anchor palm = still();
        var scissors = new HandVfx.Scissors(8, 70, 1, true);
        return Timeline.of(112).each(t -> {
            if (t == 32 + HandVfx.Scissors.SNIP) scissors.cut.addAll(List.of(new V(1.2, 1, 5.5), new V(-1.6, 1, 6.2)));
            if (t >= 62 && t <= 72) follow(palm, new V(0, 1.4, 1 + (t - 62) * 1.15)); else if (t > 72) palm.end();
        }).add(0, new HandVfx.Rock(new Anchor(new V(0, 1, 3)), true, 1)).add(32, scissors).add(62, new HandVfx.Paper(palm, 1)).add(72, new HandVfx.Slap(1), new V(0, 1.2, 12.6));
    }
    /** Marks on invented bodies. Each opens when the front reaches it. */
    private record Felt(int life, double radius, V... bodies) implements Effect {
        @Override public int duration() { return life; }
        @Override public void frame(int age, Canvas c) {
            for (int i = 0; i < bodies.length; i++) {
                int from = 0;
                while (from < HunterVfx.En.GROW && HunterVfx.En.front(radius, from) < bodies[i].length()) from++;
                if (age < from) continue;
                var spot = new MarkField.Spot(bodies[i], 42 + i);
                spot.since = age - from; spot.left = Math.min(1, (life - age) / 20.0);
                HunterVfx.felt(c.child(i, bodies[i], null), spot, age);
            }
        }
    }
    private static Effect en() { return Timeline.of(94).add(0, new HunterVfx.En(6, 70, false, true)).add(0, new Felt(92, 6, new V(2.5, 0, 3.5), new V(-3.4, 0, 1.5), new V(-1, 0, 5))); }
    private static Effect enBack() {
        var circle = new HunterVfx.En(6, 70, false, true);
        return Timeline.of(64).each(t -> { if (t == 36) circle.home = still(); }).add(0, circle).add(0, new Felt(38, 6, new V(2.5, 0, 3.5), new V(-3.4, 0, 1.5), new V(-1, 0, 5)));
    }
    private static Effect bungee() {
        Anchor body = still(), second = still();
        var alone = new BondVfx.Strand(new Anchor(V.ZERO)); var left = new BondVfx.Strand(new Anchor(V.ZERO)); var right = new BondVfx.Strand(new Anchor(V.ZERO));
        var pull = new BondVfx.Gum(body, List.of(alone), 60, true); var crash = new BondVfx.Gum(second, List.of(left, right), 60, true);
        V hand = new V(-.42, 1.02, .4), far = new V(0, 1, 9), near = new V(0, 1, 2), a = new V(3, 1, 8), b = new V(-3, 1, 7), middle = new V(0, 1, 7.5);
        crash.knot = middle;
        return Timeline.of(128).each(t -> {
            alone.end.move(t < 6 ? hand.lerp(far, t / 6.0) : t < 30 ? far : far.lerp(near, in(span(t, 30, 36))).add(new V(0, .9 * swell(span(t, 30, 36)), 0)));
            alone.stuck = t >= 6; body.phase = t >= 30 ? 1 : 0; if (t >= 36) body.end();
            left.end.move(t < 66 ? hand.lerp(a, span(t, 60, 66)) : a.lerp(middle, in(span(t, 94, 101)))); right.end.move(t < 66 ? hand.lerp(b, span(t, 60, 66)) : b.lerp(middle, in(span(t, 94, 101))));
            left.stuck = right.stuck = t >= 66; second.phase = t >= 94 ? 2 : 0; if (t >= 101) second.end();
        }).add(0, pull).add(36, new BondVfx.Splash(1.15), near).add(60, crash).add(101, new BondVfx.Splash(1.9), middle);
    }
    private static Effect chain() {
        Anchor body = still(), nail = new Anchor(V.ZERO);
        V feet = new V(0, 0, 6), hand = new V(-.42, 1.02, .4);
        var grip = new BondVfx.Grip(new Anchor(hand));
        return Timeline.of(96).each(t -> {
            grip.end.move(t < 4 ? hand.lerp(feet.add(new V(0, 1, 0)), t / 4.0) : feet);
            grip.closed = t >= 4; grip.squeezes = t < 18 ? 0 : t < 32 ? 1 : t < 46 ? 2 : 3;
            if (t >= 50) body.end();
            nail.phase = t < 66 ? 0 : 1; if (t > 88) nail.end();
        }).add(0, new BondVfx.Chain(body, grip, 1, 70, true)).add(52, new BondVfx.Verdict(nail, 1.8, .6, 60), feet);
    }
    private static Effect godspeed() {
        Anchor body = still();
        return Timeline.of(96).each(t -> { body.move(new V(0, 0, 7.6)); body.value = t < 40 ? 3 : t < 62 ? 2 : 1; if (t > 84) body.end(); })
                .add(0, new HunterVfx.Step(7.6)).add(2, new HunterVfx.Jolt(1.4, List.of(new V(2.2, 0, 1), new V(-2, .2, 1.6))), new V(0, 1, 9.2))
                .add(2, new HunterVfx.Quick(body, 3, 90, true)).add(40, new HunterVfx.Reflex(3), new V(0, 0, 7.6), new V(1, 0, .4)).add(62, new HunterVfx.Reflex(4), new V(0, 0, 7.6), new V(-.6, 0, 1));
    }
    /** Three calm clicks on one enemy, both hands each time, then fast ones, two for another enemy, and the last blow for that one. */
    private static Effect kannon() {
        int[] clicks = {21, 32, 43, 49, 54, 59, 66, 71}; int calm = 3, end = 80;
        Anchor body = still();
        V first = new V(.6, 1, 6), second = new V(-2.4, 1, 7);
        Timeline show = Timeline.of(end + KannonVfx.Zero.STROKE + 27).add(0, new KannonVfx.Prayer()).add(0, new KannonVfx.Statue(body, 200));
        for (int i = 0; i < clicks.length; i++) show.add(clicks[i], new KannonVfx.Palm(new Anchor(i < 6 ? first : second), i + Math.min(i, calm), i < calm ? 2 : 1, 1, .6, true));
        return show.add(end, new KannonVfx.Zero(still(), 1, .6, 1.8, 1, true), second.sub(new V(0, 1, 0))).each(t -> {
            long done = Arrays.stream(clicks).filter(click -> click <= t).count();
            body.value = done + Math.min(done, calm);
            body.phase = t < end ? 0 : t < end + KannonVfx.Zero.STROKE ? KannonVfx.Statue.CLOSING : KannonVfx.Statue.STRUCK;
            if (t >= end + KannonVfx.Zero.STROKE) body.end();
        });
    }

    private static Effect ken() {
        Anchor body = still();
        body.value = 1;
        return Timeline.of(110).each(t -> { body.value = Math.max(.12, 1 - t / 95.0); body.phase = t < 30 ? 0 : t < 50 ? 1 : t < 66 ? 2 : 3; if (t >= 82) body.end(); })
                .add(0, new KenVfx.Shell(body, 200)).add(86, new KenVfx.Burst(3, .9));
    }
    private static Effect loan() {
        V top = new V(0, 1.8, 6);
        Anchor head = new Anchor(top), lender = new Anchor(new V(0, 1, 0));
        head.value = .24;
        return Timeline.of(128).each(t -> { if (t % 12 == 0 && t > 10 && t < 84) head.phase++; head.value = Math.min(1, .24 + t * .0045 + head.phase * .07); if (t == 92) head.end(); })
                .add(0, new LoanVfx.Ledger(head, lender, new V(-.4, 1.1, .5), 200, true), top, new V(0, 0, -1))
                .add(92, new LoanVfx.Collect(new Anchor(new V(0, 1.8, 0)), new Anchor(new V(0, 1, 6)), 1, 1.8, true), new V(0, 0, 6), new V(0, 0, -1));
    }
    private static Effect wind() {
        Anchor arm = still(), full = still();
        return Timeline.of(108).each(t -> { arm.value = 1 + Math.min(3, t / 6); if (t == 28) arm.end(); full.value = Math.clamp(1 + (t - 50) / 3, 1, 10); if (t == 84) full.end(); })
                .add(0, new WindVfx.Arm(arm, 10, 60)).add(28, new WindVfx.Blow(4, .55, false)).add(50, new WindVfx.Arm(full, 10, 60)).add(84, new WindVfx.Blow(4, 1, true));
    }
    private static Effect holy() {
        return Timeline.of(74).add(0, new BondVfx.Holy(still(), new Anchor(new V(0, 0, 5)), false, 1, true)).add(38, new BondVfx.Holy(still(), still(), true, 2, true));
    }

    private static Effect ten() {
        var breath = new HunterVfx.Breath(); breath.step = 1;
        return Timeline.of(90).add(0, new HunterVfx.Aura(still(), breath)).add(30, new HunterVfx.Ward(1), V.ZERO, new V(.4, 0, 1)).add(56, new HunterVfx.Ward(2), V.ZERO, new V(-.7, 0, 1));
    }
    private static Effect zetsu() {
        var breath = new HunterVfx.Breath();
        return Timeline.of(90).each(t -> { breath.step = 2; breath.hushed = t >= 36; }).add(0, new HunterVfx.Aura(still(), breath)).add(34, new HunterVfx.Hush());
    }
    private static Effect vow() {
        var breath = new HunterVfx.Breath(); breath.vowed = breath.gathering = true;
        return Timeline.of(112).each(t -> { if (t == 94) { breath.spends++; breath.gathering = false; } int step = t < 8 || t >= 94 ? 0 : t < 28 ? 1 : t < 58 ? 2 : 3; if (step > breath.step) breath.surges++; breath.step = step; }).add(0, new HunterVfx.Aura(still(), breath));
    }
}
