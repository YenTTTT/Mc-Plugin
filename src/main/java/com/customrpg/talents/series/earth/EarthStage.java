package com.customrpg.talents.series.earth;

import com.customrpg.talents.runtime.TalentRuntime.Preview;
import com.customrpg.talents.runtime.TalentRuntime.Stand;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.Frame;
import com.customrpg.vfx.VfxMath.V;

import java.util.ArrayList;
import java.util.List;

import static com.customrpg.vfx.VfxShapes.*;

/** Acts out every talent with the effects of the real cast. */
final class EarthStage {
    private EarthStage() {}

    private static Frame at(V place) { return Frame.facing(place, V.FORWARD, 0); }
    private static Anchor anchor(double x, double z) { return new Anchor(new V(x, 0, z)); }
    /** A stone that comes up at one moment and goes, whole or in pieces, at another. */
    private static void stone(Timeline show, EarthVfx.Kind kind, V place, int from, int to, V... hit) {
        Anchor anchor = new Anchor(place);
        EarthVfx.Stone stone = new EarthVfx.Stone(kind, at(place));
        show.each(t -> { if (t != to) return; if (hit.length > 0) stone.burst(List.of(hit)); anchor.end(); });
        show.add(from, new EarthVfx.Standing(anchor, stone, 400), place);
    }

    static Preview preview(String skill) {
        Anchor a = new Anchor(V.ZERO);
        switch (skill) {
            case "earth_shockwave": {
                List<V> steps = new ArrayList<>();
                for (int i = 0; i < 6; i++) steps.add(new V(0, 0, EarthVfx.Hammer.FIRST + i * EarthVfx.Hammer.GAP));
                int end = EarthVfx.Hammer.HIT + 5 * EarthVfx.Hammer.EVERY;
                Timeline show = Timeline.of(84).add(0, new EarthVfx.Hammer(steps, 1.8, 1));
                stone(show, EarthVfx.Kind.PILLAR, steps.getLast(), end, 64);
                return new Preview(show, Stand.FEET);
            }
            case "earth_guard": {
                V place = new V(0, 0, EarthVfx.Rampart.AHEAD);
                Anchor wall = new Anchor(place);
                Timeline show = Timeline.of(112).each(t -> { wall.value = 1; wall.phase = t < 26 ? 0 : t < 40 ? 1 : 2; if (t == 60) wall.end(); }).add(0, new EarthVfx.Rampart(wall, 3, 200), place);
                stone(show, EarthVfx.Kind.STUMP, place, 60 + EarthVfx.Rampart.FALL, 92);
                return new Preview(show, Stand.FEET);
            }
            case "earth_grasp": {
                V from = new V(0, 0, 7), to = new V(0, 0, 2.2);
                Anchor hand = new Anchor(from).turn(new V(0, 0, -1));
                int pull = EarthVfx.Hand.GRAB + EarthVfx.Hand.SQUEEZE, end = pull + EarthVfx.Hand.DRAG + 1;
                Timeline show = Timeline.of(80).each(t -> { hand.value = .5; hand.move(from.lerp(to, smooth(span(t, pull, end - 1)))); if (t == end) hand.end(); }).add(0, new EarthVfx.Hand(hand, 2.2), from);
                V behind = to.add(new V(0, 0, EarthVfx.Hand.REST));
                Anchor rest = new Anchor(behind).turn(new V(0, 0, -1));
                show.each(t -> { if (t == 62) rest.end(); });
                show.add(end, new EarthVfx.Standing(rest, new EarthVfx.Stone(EarthVfx.Kind.HAND, at(behind)), 400), behind);
                return new Preview(show, Stand.FEET);
            }
            case "earth_bastion": {
                int bite = EarthVfx.Jaw.OPEN + 60;
                Timeline show = Timeline.of(bite + 36).add(0, new EarthVfx.Jaw(3, bite));
                stone(show, EarthVfx.Kind.PILLAR, new V(2.6, 0, 1.2), 0, bite, new V(-2.6, .9, -1.1));
                return new Preview(show, Stand.AHEAD);
            }
            case "earth_oath": {
                Anchor friend = new Anchor(new V(3.2, 0, 4));
                return new Preview(Timeline.of(110).each(t -> { a.phase = t < 30 ? 0 : t < 64 ? 1 : 2; if (t == 98) a.end(); }).add(0, new EarthVfx.Bond(a, friend, 200)), Stand.FEET);
            }
            case "earth_rush": {
                EarthVfx.Body body = new EarthVfx.Body();
                Timeline show = Timeline.of(90).each(t -> {
                    a.value = t < 5 ? 1 : 1.15; a.move(new V(0, 0, 8 * Math.min(1, t / (double) EarthVfx.Boulder.ROLL)));
                    if (t == EarthVfx.Boulder.ROLL) { a.end(); body.shells.add(new EarthVfx.Shell(anchor(0, 8), true)); body.shells.add(new EarthVfx.Shell(anchor(2.4, 7), false)); }
                    if (t == 78) body.shells.forEach(shell -> shell.anchor.end());
                }).add(0, new EarthVfx.Boulder(a)).add(EarthVfx.Boulder.ROLL, new EarthVfx.Bulwark(), new V(0, 0, 8)).add(EarthVfx.Boulder.ROLL, new EarthVfx.Pressure(anchor(0, 8), body), new V(0, 0, 8));
                stone(show, EarthVfx.Kind.PILLAR, new V(0, 0, 5.6), 0, 5, new V(2, .9, 2.6));
                return new Preview(show, Stand.FEET);
            }
            case "earth_reprisal": {
                Anchor load = new Anchor(V.ZERO);
                Timeline show = Timeline.of(86).each(t -> { load.value = Math.min(1, t / 16.0); if (t == 24) load.end(); }).add(0, new EarthVfx.Pressure(load, new EarthVfx.Body())).add(22, new EarthVfx.Reprisal(a, 5.5, 1));
                stone(show, EarthVfx.Kind.PILLAR, new V(3.6, 0, 3), 0, 22 + EarthVfx.Reprisal.BURST + 2, new V(-3.4, 1, 1));
                stone(show, EarthVfx.Kind.STUMP, new V(-3.8, 0, 2.2), 0, 22 + EarthVfx.Reprisal.BURST + 4, new V(3.6, 1, 1.8));
                return new Preview(show, Stand.FEET);
            }
            case "earth_titan": {
                // The four stones that stay are left out: a demonstration has only one budget of models.
                return new Preview(Timeline.of(184).add(0, new EarthVfx.Titan(5, 7, EarthVfx.Titan.AHEAD), new V(0, 0, EarthVfx.Titan.AHEAD)), Stand.FEET);
            }
            case "earth_vein":
                return new Preview(Timeline.of(120).each(t -> { a.value = Math.min(1, t / 70.0); a.move(new V(0, 0, t > 74 ? (t - 74) * .12 : 0)); if (t == 110) a.end(); }).add(0, new EarthVfx.Pressure(a, new EarthVfx.Body())), Stand.FEET);
            case "earth_monolith": {
                Timeline show = Timeline.of(96);
                EarthVfx.Kind[] kinds = {EarthVfx.Kind.PILLAR, EarthVfx.Kind.STUMP, EarthVfx.Kind.HAND, EarthVfx.Kind.OATH, EarthVfx.Kind.PILLAR};
                for (int i = 0; i < 5; i++) stone(show, kinds[i], VfxMath.polar(2.6, -1.3 + i * .65, 0), i * 7, 74);
                return new Preview(show, Stand.FEET);
            }
            case "earth_root": {
                EarthVfx.Body body = new EarthVfx.Body();
                return new Preview(Timeline.of(80).each(t -> { body.firm = t > 8; a.value = Math.min(.5, t / 80.0); if (t == 70) a.end(); }).add(0, new EarthVfx.Pressure(a, body)), Stand.FEET);
            }
            default: return null;
        }
    }
}
