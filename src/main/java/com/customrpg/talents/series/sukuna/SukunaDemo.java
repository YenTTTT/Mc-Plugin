package com.customrpg.talents.series.sukuna;

import com.customrpg.talents.runtime.TalentRuntime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;

import java.util.*;

import static com.customrpg.talents.series.sukuna.SukunaSeries.*;

/** Demonstrations of the skills that are about other people's steps: pulling them, waiting for them, meeting them on the beat. */
final class SukunaDemo {
    private SukunaDemo() {}
    static Preview of(String skill) {
        return switch (skill) {
            case "sukuna_beckon" -> beckon();
            case "sukuna_circle" -> circle();
            case "sukuna_flash" -> flash();
            case "sukuna_dismantle_row" -> row();
            case "sukuna_flame_quick" -> quick();
            case "sukuna_reverse_out" -> out();
            default -> null;
        };
    }
    private static final int[] NOW = {0, 0, 0, 0, 0, 0, 0};
    private static int[] cuts(int old, int... fresh) {
        int[] all = Arrays.copyOf(NOW, old + fresh.length);
        System.arraycopy(fresh, 0, all, old, fresh.length);
        return all;
    }
    /** A wool figure that is moved about by an anchor. */
    private record Walker(Anchor at, SukunaVfx.Dummy dummy) implements VfxRuntime.Effect {
        @Override public int duration() { return dummy.duration(); }
        @Override public V offset() { return at.offset(); }
        @Override public void frame(int age, VfxRuntime.Canvas c) { dummy.frame(age, c); }
    }

    private static Preview beckon() {
        V[] from = {new V(-2.6, 0, 8), new V(1.6, 0, 9.5), new V(4.2, 0, 5.5)};
        int[] carried = {3, 4, 1};
        int yank = BeckonVfx.YANK, open = yank + DORMANT, end = open + 30;
        Anchor self = new Anchor(V.ZERO).turn(V.FORWARD);
        List<Anchor> at = new ArrayList<>(); List<BeckonVfx.Catch> caught = new ArrayList<>(); List<SukunaVfx.Site> sites = new ArrayList<>(); V[] to = new V[3];
        for (int i = 0; i < 3; i++) {
            Anchor one = new Anchor(from[i]);
            at.add(one); caught.add(new BeckonVfx.Catch(one, .6, 1.8, carried[i], SukunaVfx.Dummy.SEED));
            to[i] = from[i].sub(from[i].unit().mul(Math.min(from[i].length() - 2.1, carried[i] * 2)));
            sites.add(site(to[i], carried[i] + 1));
        }
        Timeline line = Timeline.of(end).each(t -> { for (int i = 0; i < 3; i++) at.get(i).move(from[i].lerp(to[i], VfxShapes.span(t, yank, yank + BeckonVfx.PULL))); })
                .add(0, new BeckonVfx(self, caught));
        for (int i = 0; i < 3; i++) line.add(0, new Walker(at.get(i), new SukunaVfx.Dummy(end, open, cuts(carried[i], yank))), from[i]);
        return new Preview(line.add(open, new SukunaVfx.Opening(sites, false, 40)), Stand.FEET);
    }

    private static Preview circle() {
        int cross = 24, blow = 58, open = blow + DORMANT, end = open + 26;
        V outside = new V(1.2, 0, 7.5), edge = new V(.6, 0, 3.9), near = new V(.3, 0, 2);
        Anchor walker = new Anchor(outside);
        CircleVfx.Scene scene = new CircleVfx.Scene();
        return new Preview(Timeline.of(end).each(t -> {
            walker.move(t <= cross ? outside.lerp(edge, t / (double) cross) : edge.lerp(near, Math.min(1, (t - cross) / 12.0)));
            if (t == cross || t == blow) scene.touch(walker.at().add(new V(0, 1, 0)));
        }).add(0, new CircleVfx(new Anchor(V.ZERO), 4, 86, scene)).add(0, new Walker(walker, new SukunaVfx.Dummy(end, open, cross, cross, blow, blow)), outside)
                .add(open, opening(near, 4, false)), Stand.FEET);
    }

    private static Preview flash() {
        int struck = FlashVfx.BEAT, open = struck + DORMANT, end = open + 26;
        V feet = new V(0, 0, 3), away = new V(0, 0, 6), chest = new V(0, 1, 0);
        Anchor goal = new Anchor(feet.add(chest)).turn(V.FORWARD.mul(-1)), body = new Anchor(feet);
        goal.value = 3;
        return new Preview(Timeline.of(end).each(t -> { if (t >= struck) { goal.end(); body.move(feet.lerp(away, VfxShapes.out(VfxShapes.span(t, struck + FlashVfx.Struck.LINGER, struck + 14)))); } })
                .add(0, new FlashVfx.Sign(goal, .6, struck + 3), feet.add(chest)).add(struck, new FlashVfx.Struck(.6, 1.8), feet.add(chest))
                .add(0, new Walker(body, new SukunaVfx.Dummy(end, open, struck, struck, struck)), feet).add(open, opening(away, 3, false)), Stand.FEET);
    }

    private static Preview row() {
        // Two ordinary ones first, so that one sees the third is different.
        int third = 26, open = third + 3 + DORMANT, end = open + 26;
        V goal = new V(0, -.6, 9);
        Timeline line = Timeline.of(end).add(0, new SukunaVfx.Dismantle(goal.length(), 2), V.ZERO, goal).add(13, new SukunaVfx.Dismantle(goal.length(), 2), V.ZERO, goal)
                .add(third, new SukunaVfx.Row(18, 4), V.ZERO, goal.sub(new V(0, .3, 0)));
        List<SukunaVfx.Site> sites = new ArrayList<>();
        for (V feet : List.of(new V(0, -1.62, 9), new V(-3.2, -1.62, 10), new V(3.4, -1.62, 8))) {
            line.add(0, new SukunaVfx.Dummy(end, open, feet.x() == 0 ? new int[]{2, 5, 15, 18, third + 2, third + 2} : new int[]{third + 2, third + 2}), feet);
            sites.add(site(feet, feet.x() == 0 ? 6 : 2));
        }
        return new Preview(line.add(open, new SukunaVfx.Opening(sites, false, 45)), Stand.EYES);
    }

    private static Preview quick() {
        int loose = 7, landed = loose + 5, end = landed + 40;
        V hand = new V(0, 1.4, 0), goal = new V(0, 0, 11);
        Anchor bow = new Anchor(new V(0, 1.62, 0)), arrow = new Anchor(hand);
        return new Preview(Timeline.of(end).each(t -> {
            if (t >= loose) bow.end();
            arrow.move(hand.lerp(goal.add(new V(0, 1, 0)), Math.clamp((t - loose) / 5.0, 0, 1)));
            if (t >= landed) arrow.end();
        }).add(0, new SukunaVfx.Nock(bow), new V(0, 1.62, 0)).add(loose, new SukunaVfx.Arrow(arrow), hand).add(landed, new SukunaVfx.Blaze(4, 7), goal)
                .add(0, new SukunaVfx.Dummy(end, landed, cuts(4)), goal).add(landed, new SukunaVfx.Opening(List.of(site(goal, 4)), true, 28), V.ZERO), Stand.FEET);
    }

    private static Preview out() {
        V friend = new V(-1.6, 0, 5), foe = new V(3, 0, 6);
        int open = 24;
        return new Preview(Timeline.of(64).add(0, new SukunaVfx.Reverse(new Anchor(friend)), friend).add(0, new SukunaVfx.Stitch(friend))
                .add(0, new SukunaVfx.Dummy(64, 999), friend).add(0, new SukunaVfx.Dummy(64, open, cuts(5)), foe).add(open, opening(foe, 5, false))
                .add(open, new SukunaVfx.Threads(List.of(site(foe, 5)), 5, friend)), Stand.FEET);
    }
}
