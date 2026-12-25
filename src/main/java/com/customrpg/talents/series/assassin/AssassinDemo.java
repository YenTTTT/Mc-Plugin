package com.customrpg.talents.series.assassin;

import com.customrpg.talents.runtime.TalentRuntime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;

import java.util.*;

/** The demonstrations in the talent menu: the same effects as in combat, acted out around an enemy nobody sees. */
final class AssassinDemo {
    private AssassinDemo() {}
    private static final V FOE = new V(0, 0, 5);

    /** Doubles and wounds on the small stage of a demonstration. */
    private static final class Set {
        final List<Shade> shades = new ArrayList<>(); final List<Troupe.Cut> cuts = new ArrayList<>();
        final Anchor anchor = new Anchor(V.ZERO);
        final Timeline line;
        Set(int ticks) { line = Timeline.of(ticks).add(0, new Troupe(anchor, shades, cuts)); at(ticks - 10, () -> shades.forEach(s -> s.gone = true)); }
        Set at(int tick, Runnable action) { line.each(t -> { if (t == tick) action.run(); }); return this; }
        Shade stand(double x, double z) { V at = new V(x, 0, z); return new Shade(at, FOE.sub(at).length() < .1 ? V.FORWARD : FOE.sub(at).unit(), (long) (x * 7 + z)); }
        Set add(int tick, Shade... more) { return at(tick, () -> shades.addAll(List.of(more))); }
        Set cut(int tick, V from, int kind) { return at(tick, () -> cuts.add(new Troupe.Cut(FOE.add(new V(0, 1, 0)), FOE.sub(from), kind))); }
        Set show(int tick, VfxRuntime.Effect effect, V at) { line.add(tick, effect, at, V.FORWARD); return this; }
        Preview done() { return new Preview(line, Stand.FEET); }
    }

    static Preview of(String skill) {
        return switch (skill) {
            case "assassin_step" -> step();
            case "assassin_cross" -> cross(false);
            case "assassin_flurry" -> {
                Anchor body = new Anchor(V.ZERO).turn(V.FORWARD);
                Set s = new Set(48);
                Shade left = s.stand(3.4, 5.5);
                s.add(0, left).at(AssassinVfx.Flurry.FINISH + 2, () -> left.lunge(new V(0, 0, 2.6)));
                yield s.show(6, new AssassinVfx.Flurry(body, 4), V.ZERO).done();
            }
            case "assassin_stealth" -> {
                Set s = new Set(64);
                s.line.each(t -> s.anchor.move(new V(0, 0, 6.2 * VfxShapes.smooth(VfxShapes.span(t, 10, 42)))));
                s.add(0, s.stand(0, 0)).show(0, new AssassinVfx.Fold(), V.ZERO);
                yield s.at(44, () -> s.cuts.add(new Troupe.Cut(FOE.add(new V(0, 1, 0)), new V(0, 0, -1), Troupe.AMBUSH))).done();
            }
            case "assassin_smoke" -> {
                AssassinVfx.Smoke smoke = new AssassinVfx.Smoke(new V(0, 1.3, -5), 3.4, 90);
                yield new Set(112).at(26, () -> smoke.stab(new V(.4, 0, .3), new V(1.3, 0, 1.2))).at(48, () -> smoke.stab(new V(-.5, 0, -.4), new V(-1.4, 0, 1)))
                        .at(70, () -> smoke.stab(new V(.2, 0, 0), new V(.6, 0, -1.6))).show(0, smoke, FOE).done();
            }
            case "assassin_mark" -> mark();
            case "assassin_rush" -> rush();
            case "assassin_tensteps" -> tenSteps();
            case "assassin_vigil" -> {
                Set s = new Set(80);
                yield s.add(0, s.stand(2.6, 2.2)).add(6, s.stand(-2.6, 2.6)).add(12, s.stand(2.4, 7.4)).add(18, s.stand(-2.2, 7.8)).done();
            }
            case "assassin_edge" -> new Set(40).cut(4, new V(0, 0, 8), Troupe.BACK).cut(16, new V(2, 0, 8), Troupe.BACK).done();
            case "assassin_feint" -> new Preview(new AssassinVfx.Blur(), Stand.FEET);
            case "assassin_venom" -> venom();
            case "assassin_decoy" -> decoy();
            case "assassin_pack" -> pack();
            case "assassin_cross_caltrops" -> cross(true);
            case "assassin_smoke_blast" -> {
                AssassinVfx.Smoke smoke = new AssassinVfx.Smoke(new V(0, 1.3, -5), 3.4, 90);
                Set s = new Set(76).at(26, () -> smoke.stab(new V(.4, 0, .3), new V(1.3, 0, 1.2))).at(42, () -> smoke.lit = true).show(0, smoke, FOE);
                for (int i = 0; i < 4; i++) s.cut(42 + AssassinVfx.Smoke.FUSE, FOE.add(VfxMath.polar(2, i * 1.6 + .4, 0)), Troupe.BACK);
                yield s.done();
            }
            case "assassin_flurry_more" -> {
                Anchor body = new Anchor(V.ZERO).turn(V.FORWARD);
                AssassinVfx.Flurry flurry = new AssassinVfx.Flurry(body, 4, true);
                Set s = new Set(58).show(6, flurry, V.ZERO).at(6 + AssassinVfx.Flurry.FINISH, () -> flurry.extra = AssassinVfx.Flurry.EXTRA);
                for (int i = 1; i <= AssassinVfx.Flurry.EXTRA; i++) { int tick = 6 + AssassinVfx.Flurry.FINISH + i * AssassinVfx.Flurry.MORE; s.at(tick, () -> s.cuts.add(new Troupe.Cut(new V(0, 1, 2.6), V.FORWARD, Troupe.BACK))); }
                yield s.done();
            }
            default -> null;
        };
    }
    /** Two doubles with wet blades cut until all veins are there; the stab in the back opens them, and two neighbours get a share. */
    private static Preview venom() {
        Set s = new Set(116);
        Shade left = s.stand(-2.4, 5.6), right = s.stand(2.4, 5.6);
        Anchor blades = new Anchor(V.ZERO).turn(V.FORWARD);
        s.anchor.phase = Troupe.COATED;
        V[] others = {new V(2.9, 0, 7.4), new V(-2.7, 0, 7.8)};
        List<MarkField.Spot> spots = new ArrayList<>();
        s.add(0, left, right).show(0, new VenomVfx.Coat(blades, 100), V.ZERO);
        for (int i = 0; i < Venom.MOST; i++) {
            Shade one = i % 2 == 0 ? left : right;
            int count = i + 1, tick = 26 + i * 9;
            s.at(tick - Shade.LUNGE, () -> one.lunge(FOE)).cut(tick, one.at, Troupe.PLAIN).at(tick, () -> infect(spots, FOE, count));
        }
        int open = 78;
        s.at(open - 6, () -> { blades.move(new V(0, 0, 6.5)).turn(new V(0, 0, -1)); s.anchor.move(new V(0, 0, 6.5)); }).show(open - 6, new AssassinVfx.Slip(V.ZERO, new V(0, 0, 6.5), false), V.ZERO)
                .cut(open, new V(0, 0, 8), Troupe.BACK).at(open, spots::clear).show(open, new VenomVfx.Burst(1.8, .6, List.of(others[0].sub(FOE).add(new V(0, 1, 0)), others[1].sub(FOE).add(new V(0, 1, 0)))), FOE)
                .at(open + VenomVfx.Burst.FLIGHT, () -> { for (V other : others) infect(spots, other, 2); }).at(104, () -> { spots.clear(); blades.end(); });
        s.line.each(t -> spots.forEach(spot -> spot.since++));
        s.line.add(0, new VfxRuntime.Effect() {
            @Override public int duration() { return 116; }
            @Override public int modelBudget() { return 64; }
            @Override public void frame(int age, VfxRuntime.Canvas c) { for (int i = 0; i < spots.size(); i++) VenomVfx.veins(c.child(i, spots.get(i).at, null), spots.get(i), age); }
        });
        return s.done();
    }
    private static void infect(List<MarkField.Spot> spots, V at, int count) {
        MarkField.Spot spot = spots.stream().filter(one -> one.at.equals(at)).findFirst().orElse(null);
        if (spot == null) { spot = new MarkField.Spot(at, (long) (at.x() * 31 + at.z())); spots.add(spot); }
        spot.count = count; spot.since = -1;
    }
    /** The blow falls on straw; then the same once more without anybody striking. */
    private static Preview decoy() {
        Set s = new Set(118);
        V behind = new V(0, 0, 6.5), back = new V(0, 0, -Straw.BEHIND);
        Anchor first = new Anchor(back).turn(V.FORWARD), second = new Anchor(new V(0, 0, 6.5 + Straw.BEHIND)).turn(new V(0, 0, -1));
        s.show(0, new StrawVfx(first, 60), back)
                .at(24, () -> { first.move(V.ZERO); first.phase = StrawVfx.CLEFT; s.anchor.move(behind); }).show(24, new AssassinVfx.Slip(V.ZERO, behind, false).filled(), V.ZERO)
                .add(24 + StrawVfx.FALLEN / 2, s.stand(0, 0)).cut(34, new V(0, 0, 8), Troupe.AMBUSH).at(24 + StrawVfx.FALLEN, first::end);
        s.line.each(t -> second.value *= .86);
        return s.show(54, new StrawVfx(second, 56), second.at()).at(72, () -> second.phase = StrawVfx.PLANTED).at(82, () -> second.value = 1).at(94, () -> second.value = 1).at(106, second::end).done();
    }
    /** Three doubles run to three enemies, and when one falls its hunter joins the next. */
    private static Preview pack() {
        Set s = new Set(104);
        V[] foes = {FOE, new V(3.6, 0, 7.5), new V(-3.4, 0, 8)};
        List<Shade> all = List.of(s.stand(-1.6, 0), s.stand(2.8, 1), s.stand(-3.6, 2));
        s.at(0, () -> s.shades.addAll(all)).show(10, new Pack.Loose(java.util.stream.IntStream.range(0, 3).mapToObj(i -> new V[]{all.get(i).at, foes[i]}).toList()), V.ZERO);
        for (int i = 0; i < 3; i++) {
            Shade one = all.get(i);
            int n = i; int[] next = {0};
            s.line.each(t -> {
                if (t < 10 + Shade.STAB || t > 88) { one.hunting = false; return; }
                one.hunting = true;
                V foe = n == 2 && t > 56 ? FOE : foes[n], goal = foe.add(new V(n == 2 && t > 56 ? .9 : 0, 0, 1.25)), way = goal.sub(one.at);
                V off = one.at.sub(foe);
                if (way.length() > .3 && off.length() < 2.4 && off.unit().dot(V.FORWARD) < .7) { V round = V.UP.cross(off.unit()); way = round.mul(round.z() < 0 ? -1 : 1).add(off.unit().mul(1.4 - off.length())); }
                double left = goal.sub(one.at).length();
                if (left > .05) { one.at = one.at.add(way.unit().mul(Math.min(Pack.SPEED * .8, left))); one.facing = way.unit(); }
                if (left < .3) { one.facing = foe.sub(one.at).unit(); if (t >= next[0]) { next[0] = t + AssassinSeries.PACE; one.stab(foe); } }
                if (t == next[0] - AssassinSeries.PACE + Shade.STAB && left < .3) s.cuts.add(new Troupe.Cut(foe.add(new V(0, 1, 0)), foe.sub(one.at), Troupe.BACK));
            });
        }
        return s.done();
    }
    private static Preview step() {
        Set s = new Set(76);
        V behind = new V(0, 0, 6.6);
        Shade left = s.stand(0, 0);
        return s.add(1, left).show(0, new AssassinVfx.Slip(V.ZERO, behind, false), V.ZERO).at(1, () -> s.anchor.move(behind)).at(34, () -> s.anchor.move(V.ZERO)).cut(AssassinVfx.Slip.STAB, behind, Troupe.BACK)
                .at(34, () -> left.move(behind, new V(0, 0, -1))).show(34, new AssassinVfx.Slip(V.ZERO, behind.mul(-1), true), behind)
                .at(42, () -> left.lunge(FOE)).cut(42 + Shade.LUNGE, behind, Troupe.BACK).done();
    }
    private static Preview cross(boolean strewn) {
        Set s = new Set(strewn ? 104 : 52);
        V goal = new V(0, 1, 7);
        List<Shade> all = strewn ? List.of(s.stand(4.4, 4.5)) : List.of(s.stand(4.4, 4.5), s.stand(-3.4, 10.5));
        s.at(0, () -> s.shades.addAll(all)).at(14, () -> all.forEach(d -> d.toss(goal)));
        List<V> from = new ArrayList<>(List.of(new V(0, 1.2, 0)));
        all.forEach(d -> from.add(d.at.add(new V(0, 1.2, 0))));
        List<AssassinVfx.Blade> blades = from.stream().map(f -> new AssassinVfx.Blade(f, goal)).toList();
        int begin = 14, wind = AssassinVfx.Cross.WIND, flight = AssassinVfx.Cross.FLIGHT;
        s.line.each(t -> {
            int i = t - begin - wind;
            if (i >= 0 && i < flight + AssassinVfx.Cross.BEYOND) for (int b = 0; b < blades.size(); b++) {
                V way = goal.sub(from.get(b));
                blades.get(b).at = i < flight ? from.get(b).lerp(goal, (i + 1.0) / flight) : goal.add(way.unit().mul((i - flight + 1) * 1.1));
            }
        });
        if (strewn) {
            Anchor floor = new Anchor(new V(0, 0, 7));
            Caltrops caltrops = new Caltrops(floor, new V(0, 1, 0), 2.2, 80);
            s.show(begin + AssassinVfx.Cross.HIT, caltrops, floor.at()).at(94, floor::end);
            for (int i = 0; i < 3; i++) { V step = new V(1.7 - i * 1.3, 0, .4 * i - .4); s.at(46 + i * 14, () -> caltrops.pricks.add(step)); }
        }
        return s.show(begin, new AssassinVfx.Cross(blades), V.ZERO).done();
    }
    private static Preview mark() {
        Set s = new Set(96);
        Shade back = s.stand(0, 7.6);
        var daggers = new AssassinVfx.Daggers(new V(0, 0, -1));
        Anchor on = new Anchor(FOE);
        s.add(2, back).at(10, () -> back.lunge(FOE)).show(0, new AssassinVfx.Seal(on, daggers, 1.8, .6, 120), FOE);
        V[] sides = {new V(0, 0, 1), new V(1, 0, 0), new V(0, 0, -1), new V(-1, 0, 0)};
        for (int i = 0; i < 4; i++) { int n = i; s.at(14 + i * 12, () -> daggers.drive(sides[n])).cut(14 + i * 12, FOE.add(sides[i]), i == 0 ? Troupe.BACK : Troupe.PLAIN); }
        return s.at(50, () -> daggers.burst = true).at(50 + AssassinVfx.Seal.CLOSE + 14, on::end).done();
    }
    private static Preview rush() {
        Set s = new Set(64);
        List<Shade> all = List.of(s.stand(-2, 10), s.stand(4, 6.5), s.stand(-4, 3.5));
        s.at(0, () -> s.shades.addAll(all));
        int begin = 14, lead = AssassinVfx.Hanging.LEAD, gap = AssassinVfx.Hanging.GAP, last = lead + all.size() * gap + Shade.THROUGH;
        List<V> lines = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            Shade one = all.get(i);
            s.at(begin + lead + i * gap, () -> one.through(FOE)).at(begin + lead + i * gap + Shade.THROUGH, () -> lines.add(FOE.sub(one.at))).cut(begin + lead + i * gap + Shade.THROUGH, one.at, Troupe.BACK);
        }
        s.at(begin + last, () -> lines.add(V.FORWARD)).show(begin, new AssassinVfx.Hanging(new Anchor(FOE), lines, all.stream().map(one -> one.at).toList(), last, 1.8), FOE);
        return s.show(begin + last, new AssassinVfx.Slip(V.ZERO, new V(0, 0, 6.6), false), V.ZERO).done();
    }
    /** Three enemies: one healthy, two that are nearly done. The two fall, and what they give back finishes the first. */
    private static Preview tenSteps() {
        Set s = new Set(84);
        V[] foes = {FOE, new V(4, 0, 8.5), new V(-3.4, 0, 9.5), FOE}, looks = {V.FORWARD, new V(.6, 0, 1).unit(), new V(-1, 0, .3).unit(), new V(.5, 0, -1).unit()};
        double[] low = {.1, .9, .85, .8};
        Anchor blades = new Anchor(V.ZERO).turn(V.FORWARD), omen = new Anchor(foes[1].add(new V(0, 1.8, 0)));
        s.show(6, new AssassinVfx.InHand(blades), V.ZERO).show(8, new AssassinVfx.Omen(omen), omen.at());
        blades.phase = 3;
        V from = V.ZERO;
        for (int i = 0; i < foes.length; i++) {
            V start = from, to = foes[i].add(looks[i].mul(1.4)), look = looks[i].mul(-1);
            int tick = 6 + i * 15, left = i == 0 ? 2 : 3 - i / 3;
            var stroke = new AssassinVfx.Stroke(start.sub(foes[i]), to.sub(foes[i]), 1.8, .6, low[i], i == 0);
            stroke.fatal = i > 0;
            s.add(tick, s.stand(start.x(), start.z())).show(tick, stroke, foes[i])
                    .at(tick, () -> { s.anchor.move(to); blades.move(to).turn(look); blades.phase = left; blades.value = 1; }).at(tick + 4, () -> blades.value = 0);
            from = to;
        }
        // Three doubles are all there is room for.
        s.at(44, () -> s.shades.getFirst().gone = true);
        s.at(21 + AssassinVfx.Stroke.HIT, omen::end).at(68, blades::end);
        return s.show(68, new AssassinVfx.Sheathe(), from).done();
    }
}
