package com.customrpg.talents.series.dark;

import com.customrpg.talents.runtime.TalentRuntime.Preview;
import com.customrpg.talents.runtime.TalentRuntime.Stand;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** Acts every skill out for the talent menu. Pale paper dolls stand in for enemies, so that shadows have an owner. */
final class DarkShow {
    private static final Look PALE = Look.block("calcite");

    /** 2 models. The anchor's phase counts the blows it took. */
    private static final class Doll extends TrackedEffect {
        private int seen, struck = -100;
        Doll(Anchor anchor, int ticks) { super(anchor, ticks, 8); }
        @Override public V direction() { return null; }
        @Override protected void draw(int age, double closing, Canvas c) {
            if (anchor.phase != seen) { seen = anchor.phase; struck = age; }
            double hit = Math.max(0, 1 - (age - struck) / 7.0), lean = .22 * hit * Math.sin((age - struck) * 1.5) + .02 * Math.sin(age * .12);
            Puppet p = new Puppet(c, 0, V.ZERO, Puppet.upright(new V(0, 0, -1)).mul(Quat.axis(V.FORWARD, lean)), 1.8, 1.8 * (1 - in(closing)) + .01);
            p.paper = PALE; p.thick = .08;
            p.piece(0, 0, 0, 1, .25, false); p.piece(0, .4, 0, .74, .48, false);
        }
    }

    private final Timeline line; private final Web web = Web.sample(); private final List<Anchor> dolls = new ArrayList<>(); private final Map<Integer, List<Runnable>> cues = new HashMap<>(); private final Web.Knot[] knots;
    private DarkShow(int ticks, V... spots) {
        line = Timeline.of(ticks); knots = new Web.Knot[spots.length];
        for (V spot : spots) { Anchor doll = new Anchor(spot); dolls.add(doll); line.add(0, new Doll(doll, ticks), spot); }
        line.add(0, new Shadows.Threads(web, web.anchor));
        line.each(t -> {
            web.age(t);
            for (Runnable cue : cues.getOrDefault(t, List.of())) cue.run();
            for (int i = 0; i < knots.length; i++) if (knots[i] != null) knots[i].at = knots[i].feet = dolls.get(i).at();
        });
    }
    private DarkShow at(int tick, Runnable cue) { cues.computeIfAbsent(tick, t -> new ArrayList<>()).add(cue); return this; }
    private DarkShow sew(int tick, int doll) { return at(tick, () -> { if (knots[doll] == null) knots[doll] = web.join(dolls.get(doll).at()); else { knots[doll].until = web.now + 160; } }); }
    /** A blow on one doll that the thread passes on to all others. */
    private DarkShow hit(int tick, int doll) {
        return at(tick, () -> {
            dolls.get(doll).phase++;
            Web.Knot from = knots[doll];
            if (from == null) return;
            from.wounded = 0;
            List<Web.Knot> living = web.living();
            for (Web.Knot to : living) if (to != from || living.size() == 1) web.pulse(from, to);
        }).at(tick + Web.PULSE, () -> { for (int i = 0; i < knots.length; i++) if (knots[i] != null && knots[doll] != null && (i != doll || web.living().size() == 1)) { dolls.get(i).phase++; knots[i].wounded = 0; } });
    }
    private DarkShow loosen(int tick) { return at(tick, () -> { for (Web.Knot knot : knots) if (knot != null) web.loosen(knot); }); }
    private Preview from(Stand stand) { return new Preview(line, stand); }

    static Preview of(String skill) {
        Anchor a = new Anchor(V.ZERO);
        return switch (skill) {
            case "dark_rend" -> {
                List<V> way = new ArrayList<>();
                for (int i = 1; i <= 9; i++) way.add(new V(0, 0, i));
                DarkShow show = new DarkShow(64, new V(-.7, 0, 4), new V(.8, 0, 7));
                show.line.add(0, new DarkVfx.Rend(way, false));
                yield show.hit(6, 0).sew(7, 0).hit(8, 1).sew(9, 1).hit(40, 0).from(Stand.FEET);
            }
            case "dark_stitch" -> {
                V[] spots = {new V(-1.8, 0, 5), new V(1.4, 0, 6.5), new V(-.6, 0, 9)};
                DarkShow show = new DarkShow(108, spots);
                Anchor needle = new Anchor(new V(0, 1.1, .7));
                List<Anchor> ends = show.dolls;
                show.line.each(t -> thread(needle, spots, t)).add(0, new DarkVfx.Needle(needle, 74), needle.start()).add(62, new DarkVfx.Tear(new V(-.3, 0, 6.8), ends), new V(-.3, 0, 6.8), V.FORWARD);
                for (int i = 0; i < 3; i++) show.hit(8 + i * 10, i).sew(9 + i * 10, i);
                show.line.each(t -> { for (int i = 0; i < 3; i++) if (t >= 65 && t <= 73) ends.get(i).move(spots[i].lerp(new V(-.3, 0, 6.8), smooth(span(t, 65, 73)) * .72)); });
                yield show.loosen(73).hit(73, 0).hit(73, 1).hit(73, 2).from(Stand.FEET);
            }
            case "dark_step" -> {
                DarkShow show = new DarkShow(104, new V(.7, 0, 4));
                show.line.each(t -> {
                    if (t >= 1 && t <= 10) a.move(new V(0, 0, t)).turn(V.FORWARD); else if (t == 11) a.phase = 1; else if (t == 40) { a.move(V.ZERO); a.phase = 3; } else if (t == 88) a.end();
                }).add(0, new Shadows.Shade(a, 100)).add(40, new DarkVfx.Pins(2.6));
                yield show.hit(4, 0).sew(5, 0).from(Stand.FEET);
            }
            case "dark_curtain" -> {
                DarkShow show = new DarkShow(110, new V(-1.7, 0, 1.6), new V(1.6, 0, -.2));
                List<Double> touches = new ArrayList<>();
                show.line.each(t -> { if (t > 38 && t < 56) show.dolls.getFirst().move(new V(-1.7, 0, 1.6 - 3.2 * smooth(span(t, 38, 56)))); }).add(0, new DarkVfx.Veil(a, 4, 92, touches, false));
                yield show.hit(8, 1).sew(9, 1).at(8, () -> touches.add(1.6)).at(46, () -> touches.add(-1.7)).sew(47, 0).hit(50, 0).from(Stand.AHEAD);
            }
            case "dark_servant" -> {
                DarkShow show = new DarkShow(Shadows.Servant.ticks(5) + 24, V.ZERO);
                a.value = 2.9;
                show.line.add(0, new Shadows.Servant(a, 5, false));
                for (int i = 1; i <= 5; i++) show.hit(Shadows.Servant.tick(i, 5), 0);
                yield show.sew(0, 0).at(3, () -> show.knots[0].lent = Shadows.Servant.ticks(5)).from(Stand.AHEAD);
            }
            case "dark_fracture" -> {
                DarkShow show = new DarkShow(104, new V(-2.4, 0, 4.4), new V(1.8, 0, 6));
                int[] arrive = {DarkVfx.Shards.BREAK + 4, DarkVfx.Shards.BREAK + 8};
                List<Anchor> stops = List.of(new Anchor(new V(-2.4, 1, 4.4)), new Anchor(new V(1.8, 1, 6)));
                show.line.each(t -> { if (t == 26 || t == 42) a.phase++; if (t == 60) a.end(); }).add(0, new DarkVfx.Fold(a, 98)).add(60, new DarkVfx.Shards(new V(0, 1, 0), stops, arrive), new V(0, 1, 0), V.FORWARD);
                yield show.sew(27, 0).sew(43, 1).hit(60 + arrive[0], 0).hit(60 + arrive[1], 1).from(Stand.FEET);
            }
            case "dark_echo" -> {
                V spot = new V(1.9, 0, 2);
                DarkShow show = new DarkShow(96, new V(2, 0, 6));
                List<V> way = new ArrayList<>();
                for (int i = 1; i <= 6; i++) way.add(new V(0, 0, i));
                show.line.each(t -> { if (t == 34) a.phase++; if (t == 78) a.end(); }).add(0, new Shadows.Echo(a, 92), spot).add(39, new DarkVfx.Rend(way, true), spot);
                yield show.hit(45, 0).sew(46, 0).from(Stand.FEET);
            }
            case "dark_night" -> {
                V[] spots = {new V(-2.6, 0, 5.2), new V(2.8, 0, 6.4), new V(-.8, 0, 9.4)};
                int dusk = 100;
                DarkShow show = new DarkShow(dusk + Night.LEAD + Night.SWEEP + Night.REST + 4, spots); show.web.night = true;
                Night.Sky sky = new Night.Sky(a, new V(0, 0, 7), V.FORWARD, 13, 10);
                show.line.each(t -> { sky.left = Math.max(1, dusk - t); sky.dawn = t >= dusk; }).add(0, new Night(sky, () -> show.web, dusk));
                for (int i = 0; i < spots.length; i++) {
                    int n = i; double far = spots[i].length();
                    int caught = 0; while (sky.edge(caught) < far && caught < Night.RUN) caught++;
                    show.sew(caught, i).at(dusk + sky.reached(spots[i]), () -> { show.web.loosen(show.knots[n]); show.dolls.get(n).phase++; });
                }
                yield show.hit(34, 0).hit(50, 1).hit(66, 0).hit(82, 2).from(Stand.FEET);
            }
            case "dark_thread" -> {
                V[] spots = {new V(-2.4, 0, -.6), new V(-.9, 0, 1.2), new V(.9, 0, -.9), new V(2.5, 0, .8)};
                DarkShow show = new DarkShow(90, spots); show.web.plain = false;
                for (int i = 0; i < 4; i++) show.sew(4 + i * 7, i);
                yield show.hit(44, 0).hit(64, 3).from(Stand.AHEAD);
            }
            case "dark_remnant" -> {
                DarkShow show = new DarkShow(100, new V(-1.6, 0, 0), new V(1.4, 0, .6));
                show.sew(2, 0).sew(8, 1).hit(24, 0).at(30, () -> { show.dolls.get(0).end(); show.knots[0].alone = true; show.knots[0].since = 0; });
                yield show.hit(56, 1).from(Stand.AHEAD);
            }
            case "dark_pain" -> {
                DarkShow show = new DarkShow(70, new V(-1.3, 0, 4), new V(1.5, 0, 5));
                show.sew(2, 0).sew(6, 1);
                for (int t : new int[]{24, 44}) show.at(t, () -> web(show).pulse(null, show.knots[0])).at(t + Web.PULSE, () -> { show.dolls.getFirst().phase++; show.knots[0].wounded = 0; });
                yield show.from(Stand.FEET);
            }
            default -> null;
        };
    }
    private static Web web(DarkShow show) { return show.web; }
    /** The same flight as the real needle: ten ticks from one doll to the next, then it waits. */
    private static void thread(Anchor needle, V[] spots, int t) {
        int leg = Math.min(2, (t - 1) / 10);
        if (t < 1 || t > 62) { if (t > 62) needle.end(); return; }
        V before = needle.at(), chest = spots[leg].add(new V(0, 1, 0)), from = leg == 0 ? needle.start() : spots[leg - 1].add(new V(0, 1, 0));
        double u = Math.min(1, (t - leg * 10) / 8.0);
        if (leg == 2 && t > 30) needle.move(chest.add(new V(0, 2.1 * out(span(t, 30, 38)), 0))).turn(new V(0, -1, .001));
        else needle.move(VfxMath.bezier(from, from.add(DarkVfx.Needle.swing(chest.sub(from), leg, leg == 0)), chest.sub(new V(0, 3.2, 0)), chest, u)).turn(needle.at().sub(before));
        if (t == 8 || t == 18 || t == 28) needle.phase++;
    }
}
