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

    /** A friend with a sword. The menu shows no second player, so this is a wooden one. */
    private record Friend(int duration) implements Effect {
        private static final Look WOOL = Look.block("light_blue_wool");
        @Override public void frame(int age, Canvas c) {
            int t = (age - 22 + 160) % 16; double swing = age < 18 || age > 80 ? 0 : swell(span(t >= 12 ? t - 16 : t, -4, 5));
            c.model(0, WOOL, new V(0, 1.6, 0), .44, Quat.IDENTITY); c.model(1, PALE, new V(0, 1.03, 0), new V(.48, .66, .24), Quat.IDENTITY);
            for (int s = -1; s <= 1; s += 2) c.model(s < 0 ? 2 : 3, WOOL, new V(s * .13, .35, 0), new V(.2, .7, .22), Quat.IDENTITY);
            V shoulder = new V(-.34, 1.28, 0), way = VfxMath.rotate(new V(0, -1, .1), new V(1, 0, 0), -.5 - 1.5 * swing).unit(), hand = shoulder.add(way.mul(.6));
            c.beam(4, PALE, shoulder, hand, .2); c.beam(5, PALE, new V(.34, 1.3, 0), new V(.38, .72, .05), .2);
            tool(c, 6, "iron_sword", hand.add(way.lerp(V.FORWARD, .6).unit().mul(.45)), way.lerp(V.FORWARD, .6).unit(), new V(1, 0, 0), .9);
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
    /** The shadow of a doll stays behind, as after the real cut. */
    private void cutOff(int doll) {
        Web.Knot own = knots[doll], shadow = web.add(null, own.seed, own.at.add(own.side.mul(Shadows.Threads.tear(own))));
        shadow.side = own.side; shadow.front = own.front; shadow.alone = shadow.cut = true; shadow.ticks = 80; shadow.until = web.now + 80; own.lent = shadow.until;
    }
    /** The shadow of a doll stays on the ground, and out of sight while another picture has it. */
    private DarkShow low(int until, boolean taken) { line.each(t -> { if (knots[0] != null && t < until) { knots[0].low = t + 2; if (taken) knots[0].lent = t + 2; } }); return this; }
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
            case "dark_pin" -> {
                V start = new V(.4, 0, 6), side = VfxMath.rotate(new V(0, 0, -1), V.UP, 1.1); V hole = start.add(side.mul(1.1));
                DarkShow show = new DarkShow(126, start);
                Anchor doll = show.dolls.getFirst(); a.move(hole); Anchor nail = new Anchor(hole);
                int fly = Needlework.Nail.flight(6);
                // It walks off twice and is thrown once; every time the needle brings it back.
                show.line.each(t -> {
                    V away = new V(-side.x(), 0, -side.z() * .3).unit(), edge = hole.add(away.mul(2.7)), in = hole.add(away.mul(1.2));
                    if (t == fly) nail.phase = 1;
                    if (t > 16 && t <= 34) doll.move(start.lerp(edge, span(t, 16, 34))); else if (t > 34 && t <= 40) doll.move(edge.lerp(in, out(span(t, 34, 40))));
                    else if (t > 44 && t <= 58) doll.move(in.lerp(edge, span(t, 44, 58))); else if (t > 58 && t <= 64) doll.move(edge.lerp(in, out(span(t, 58, 64))));
                    else if (t > 74 && t <= 80) doll.move(in.lerp(hole.add(away.mul(3.6)), span(t, 74, 80))); else if (t > 80 && t <= 87) doll.move(hole.add(away.mul(3.6)).lerp(in, out(span(t, 80, 87))));
                    if (t == 34) nail.phase = 2; if (t == 58) nail.phase = 3; if (t == 80) { nail.phase = 5; nail.end(); }
                }).add(0, new Needlework.Nail(nail, doll, new V(-.55, 1.3, .9), fly, 110, 2.5, 4), hole);
                yield show.low(80, true).hit(fly, 0).sew(fly + 1, 0).hit(34, 0).hit(58, 0).hit(80, 0).from(Stand.FEET);
            }
            case "dark_mend" -> {
                V[] spots = {new V(-3, 0, 4.6), new V(.4, 0, 6.4), new V(3, 0, 5)};
                DarkShow show = new DarkShow(118, spots);
                a.turn(V.FORWARD);
                List<V> shadows = new ArrayList<>(List.of(spots));
                show.line.each(t -> { if (t == 88) { a.phase = 1; a.end(); } }).add(16, new Needlework.Mend(a, shadows, 90));
                for (int i = 0; i < 3; i++) show.sew(1 + i * 3, i);
                yield show.from(Stand.FEET);
            }
            case "dark_puppet" -> {
                V start = new V(-2.2, 0, 5), victim = new V(2, 0, 5.6), stop = new V(.3, 0, 5.4), mark = new V(-3.4, 0, 9.4);
                int ticks = 70, jerk = Strings.BIND + 62, off = jerk + Strings.PULL, down = off + Strings.FLY;
                DarkShow show = new DarkShow(down + 28, start, victim);
                Anchor doll = show.dolls.getFirst(), cross = new Anchor(start).turn(new V(0, 0, -1)), aim = new Anchor(start), goal = new Anchor(start);
                cross.value = 1.8;
                show.line.each(t -> {
                    if (t >= Strings.BIND && t < jerk) { doll.move(start.lerp(stop, smooth(span(t, Strings.BIND, Strings.BIND + 22)))); goal.move(stop); goal.phase = t < Strings.BIND + 22 ? 1 : 0; }
                    if (t > off && t <= down) doll.move(stop.lerp(mark, span(t, off, down)).add(new V(0, 1.1 * swell(span(t, off, down)), 0)));
                    for (int b = 1; b <= 4; b++) if (t == Strings.tick(b, false) - Strings.SWING) cross.phase = b;
                    aim.phase = t < Strings.tick(1, false) + 6 ? 0 : 1; aim.move((aim.phase == 0 ? doll.at() : victim).add(new V(0, 1, 0)));
                    V face = t < jerk ? (aim.phase == 0 ? stop.sub(start) : victim.sub(stop)) : mark.sub(stop);
                    if (t >= Strings.BIND) cross.turn(cross.direction().lerp(new V(face.x(), 0, face.z()).unit(), .3));
                    if (t == jerk) cross.phase = Strings.THROW;
                    cross.move(doll.at());
                    if (t == down) { cross.phase = Strings.LAND; cross.end(); }
                }).add(0, new Strings(cross, aim, goal, ticks, .6, false), start);
                show.low(down, false).sew(1, 0).hit(Strings.tick(1, false), 0);
                for (int b = 2; b <= 4; b++) show.hit(Strings.tick(b, false), 1);
                yield show.sew(Strings.tick(2, false) + 1, 1).hit(down, 0).from(Stand.FEET);
            }
            case "dark_rend_cut" -> {
                List<V> way = new ArrayList<>();
                for (int i = 1; i <= 9; i++) way.add(new V(0, 0, i));
                V last = new V(.6, 0, 7.6); int end = DarkVfx.Rend.WIND + DarkVfx.Rend.ticks(9);
                DarkShow show = new DarkShow(104, new V(-.7, 0, 4), last);
                show.line.add(0, new DarkVfx.Rend(way, false)).add(end, new Needlework.Snip(VfxMath.rotate(new V(0, 0, -1), V.UP, -1.1), 1.8), last)
                        // Without its shadow it walks on.
                        .each(t -> { if (t > end + 14 && t <= end + 40) show.dolls.get(1).move(last.lerp(new V(3.2, 0, 5.4), smooth(span(t, end + 14, end + 40)))); });
                yield show.hit(6, 0).sew(7, 0).hit(9, 1).sew(9, 1).at(end, () -> show.cutOff(1)).hit(72, 0).from(Stand.FEET);
            }
            case "dark_curtain_wrap" -> {
                V[] spots = {new V(-2.6, 0, .6), new V(2.4, 0, -.7), new V(.3, 0, 1.2)};
                int press = 40, tied = press + Wrap.ROLL + 1;
                DarkShow show = new DarkShow(press + 50, spots);
                show.line.each(t -> {
                    if (t == press) { a.phase = 1; a.end(); }
                    if (t > press && t <= press + Wrap.ROLL) for (int i = 0; i < 3; i++) show.dolls.get(i).move(spots[i].lerp(VfxMath.polar(.55, i * 2.1 + 4.2, 0), smooth(span(t, press, press + Wrap.ROLL))));
                }).add(0, new DarkVfx.Veil(a, 4, 92, List.of(), false)).add(press, new Wrap(4, 0, 16));
                for (int i = 0; i < 3; i++) show.hit(8, i).sew(9, i);
                yield show.hit(tied, 0).from(Stand.AHEAD);
            }
            case "dark_servant_friend" -> {
                V friend = new V(-1.3, 0, 4.6), foe = new V(1, 0, 5);
                DarkShow show = new DarkShow(104, foe);
                Anchor pal = new Anchor(friend).turn(foe.sub(friend)), aim = new Anchor(foe.add(new V(0, 1, 0))); pal.value = 1;
                show.line.add(0, new Friend(104), friend, foe.sub(friend)).add(4, new Shadows.Lent(pal, aim, 88, false), friend);
                for (int i = 0; i < 4; i++) { int left = 3 - i; show.at(22 + i * 16, () -> { pal.phase++; pal.value = left / 4.0; }).hit(22 + i * 16 + Shadows.Lent.REACH, 0); }
                yield show.low(104, false).at(90, pal::end).sew(27, 0).from(Stand.FEET);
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
