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
        stone(show, new EarthVfx.Stone(kind, at(place)), place, from, to, hit);
    }
    private static void stone(Timeline show, EarthVfx.Stone stone, V place, int from, int to, V... hit) {
        Anchor anchor = new Anchor(place);
        show.each(t -> { if (t != to) return; if (hit.length > 0) stone.burst(List.of(hit)); anchor.end(); });
        show.add(from, new EarthVfx.Standing(anchor, stone, 400), place);
    }

    /** An angry monster that is not there: only the sign over its head. */
    private static final class Called implements VfxRuntime.Effect {
        private final MarkField.Spot spot = new MarkField.Spot(V.ZERO, 5);
        @Override public int duration() { return 76; }
        @Override public void frame(int age, VfxRuntime.Canvas c) { spot.since = age; spot.left = 1 - age / 76.0; EarthVfx.called(c, spot, age); }
    }
    /** Somebody made of clay, as large as the anchor says, so that a demonstration can show how a body grows. */
    private static final class Statue extends TrackedEffect {
        private static final VfxRuntime.Look SKIN = VfxRuntime.Look.block("terracotta"), CLOTH = VfxRuntime.Look.block("brown_terracotta");
        private double size = 1;
        Statue(Anchor anchor) { super(anchor, 400, 60); }
        @Override protected void draw(int age, double closing, VfxRuntime.Canvas c) {
            size += ((closing > 0 ? 1 : anchor.value) - size) * .55;
            for (int side = -1; side <= 1; side += 2) {
                c.model(side < 0 ? 0 : 1, CLOTH, new V(side * .12, .36, 0).mul(size), new V(.23, .72, .24).mul(size), VfxMath.Quat.IDENTITY);
                c.model(side < 0 ? 2 : 3, SKIN, new V(side * .36, 1.06, 0).mul(size), new V(.2, .7, .22).mul(size), VfxMath.Quat.IDENTITY);
            }
            c.model(4, CLOTH, new V(0, 1.06, 0).mul(size), new V(.5, .7, .25).mul(size), VfxMath.Quat.IDENTITY);
            c.model(5, SKIN, new V(0, 1.64, 0).mul(size), .46 * size, VfxMath.Quat.IDENTITY);
        }
    }

    /** A piece of somebody's wall, there to be run into. */
    private static final class House implements VfxRuntime.Effect {
        private static final VfxRuntime.Look WALL = VfxRuntime.Look.block("stone_bricks");
        @Override public int duration() { return 66; }
        @Override public void frame(int age, VfxRuntime.Canvas c) {
            double up = out(span(age, -1, 4)) * (1 - in(span(age, 56, 66)));
            if (up > .02) for (int i = 0; i < 6; i++) c.model(i, WALL, new V((i % 3 - 1) * 1.2, (.6 + i / 3 * 1.2) * up, .3), new V(1.2, 1.2 * up, .5), VfxMath.Quat.IDENTITY);
        }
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
            case "earth_taunt": {
                V[] places = {new V(-3, 0, 5), new V(2.4, 0, 6.2), new V(5.2, 0, 2.6)};
                EarthVfx.Body body = new EarthVfx.Body();
                Timeline show = Timeline.of(100).each(t -> {
                    a.value = .4 * span(t, EarthVfx.Stomp.HIT, EarthVfx.Stomp.HIT + 8);
                    if (t == EarthVfx.Stomp.HIT) body.shells.add(new EarthVfx.Shell(anchor(0, 0), true));
                    if (t == 86) { body.shells.forEach(shell -> shell.anchor.end()); a.end(); }
                }).add(0, new EarthVfx.Stomp(8, 1)).add(0, new EarthVfx.Pressure(a, body));
                for (V place : places) show.add(EarthVfx.Stomp.HIT + 2, new Called(), place);
                return new Preview(show, Stand.FEET);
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
            case "earth_guard_march": {
                V place = new V(0, 0, EarthVfx.Rampart.AHEAD);
                Anchor wall = new Anchor(place).turn(V.FORWARD);
                Anchor walker = new Anchor(V.ZERO).turn(V.FORWARD);
                walker.value = 1;
                Timeline show = Timeline.of(130).each(t -> {
                    double go = smooth(span(t, 14, 74)), turn = .9 * smooth(span(t, 40, 78));
                    walker.move(new V(0, 0, 3.6 * go)).turn(VfxMath.polar(1, .9 * smooth(span(t, 34, 60)), 0));
                    if (t == 118) walker.end();
                    wall.move(new V(1.6 * smooth(span(t, 40, 74)), 0, EarthVfx.Rampart.AHEAD + 4.2 * go)).turn(VfxMath.polar(1, turn, 0));
                    if (t == 84) wall.end();
                }).add(0, new EarthVfx.Rampart(wall, 2, 200), place).add(0, new Statue(walker));
                return new Preview(show, Stand.FEET);
            }
            case "earth_grasp_throw": {
                V from = new V(0, 0, 7), to = new V(0, 0, 2.2), over = new V(-3.6, 0, 7.5);
                Anchor hand = new Anchor(from).turn(new V(0, 0, -1)), victim = new Anchor(from);
                victim.value = 1;
                int pull = EarthVfx.Hand.GRAB + EarthVfx.Hand.SQUEEZE, held = pull + EarthVfx.Hand.DRAG + 1, press = held + 14, off = press + EarthVfx.Hand.WHIP + 1, down = off + 12;
                Timeline show = Timeline.of(110).each(t -> {
                    hand.value = .5; hand.move(from.lerp(to, smooth(span(t, pull, held - 1))));
                    double air = span(t, off, down);
                    victim.move(t < off ? hand.at() : to.lerp(over, air).add(new V(0, 1.9 * swell(air), 0)));
                    if (t == press) hand.turn(over.sub(to)).phase++;
                    if (t == press + EarthVfx.Hand.WHIP + 6) hand.end();
                    if (t == 100) victim.end();
                }).add(0, new EarthVfx.Hand(hand, 2.2, 30), from).add(0, new Statue(victim.turn(V.FORWARD.mul(-1))), from).add(down, new CraftVfx.Thud(), over);
                stone(show, EarthVfx.Kind.HAND, to.add(new V(0, 0, EarthVfx.Hand.REST)), press + EarthVfx.Hand.WHIP + 6, 92);
                return new Preview(show, Stand.FEET);
            }
            case "earth_rush_roll": {
                Anchor alone = new Anchor(new V(0, 0, 5.4)).turn(V.FORWARD);
                int from = EarthVfx.Boulder.ROLL, bounce = from + 9, end = from + 17;
                Timeline show = Timeline.of(70).each(t -> {
                    a.value = alone.value = 1; a.move(new V(0, 0, 4 * Math.min(1, t / (double) from)));
                    if (t == from) { a.phase = 1; a.end(); }
                    double z = .62 * Math.min(t - from, bounce - from), back = .62 * Math.clamp(t - bounce, 0, end - bounce);
                    if (t >= from) alone.move(new V(back * .75, 0, 5.4 + z - back * .65));
                    if (t == bounce) alone.phase = 2;
                    if (t == end) alone.end();
                }).add(0, new EarthVfx.Boulder(a)).add(from, new EarthVfx.Boulder(alone, 30), new V(0, 0, 5.4)).add(from, new EarthVfx.Bulwark(), new V(0, 0, 4)).add(0, new House(), new V(0, 0, 5.4 + .62 * (bounce - from) + 1));
                return new Preview(show, Stand.FEET);
            }
            case "earth_throw": {
                V pit = new V(-2.2, 0, 5), goal = new V(1.6, 0, 8), from = new V(.9, 2.3, 0);
                a.value = 1; a.turn(V.FORWARD);
                int press = 34, time = 12, down = press + time;
                Anchor aim = new Anchor(goal), shot = new Anchor(from).turn(goal.sub(from));
                Timeline show = Timeline.of(110).each(t -> {
                    aim.phase = 1; aim.move(goal.add(new V(-2.5 * (1 - smooth(span(t, 8, 28))), 0, 0)));
                    if (t == press) a.end();
                    double air = span(t, press, down);
                    shot.move(from.lerp(goal, air).add(new V(0, 4 * 1.4 * air * (1 - air), 0)));
                    if (t == down) shot.end();
                });
                EarthVfx.Stone torn = new EarthVfx.Stone(EarthVfx.Kind.PILLAR, at(pit));
                stone(show, torn, pit, 0, 9);
                show.each(t -> { if (t == 9) torn.tear(); }).add(9, new CraftVfx.Haul(a, aim, EarthVfx.Kind.PILLAR, pit, 2.5, 80)).add(press, new CraftVfx.Thrown(shot, EarthVfx.Kind.PILLAR, time), from).add(down, new CraftVfx.Crash(2.5, false), goal);
                stone(show, new EarthVfx.Stone(EarthVfx.Kind.PILLAR, at(goal), true), goal, down, 92);
                return new Preview(show, Stand.FEET);
            }
            case "earth_ram": {
                CraftVfx.Beat beat = new CraftVfx.Beat(new double[]{2.5, 3.5, 5});
                int each = CraftVfx.Rammer.RING + CraftVfx.Rammer.DROP;
                Timeline show = Timeline.of(100).each(t -> {
                    if (t % each == 0 && t / each < 3) beat.ring(t / each);
                    if (t % each == CraftVfx.Rammer.RING && t / each < 3) beat.strike(true);
                    if (t == 3 * each) a.end();
                }).add(0, new CraftVfx.Rammer(a, beat));
                return new Preview(show, Stand.FEET);
            }
            case "earth_ox": {
                V place = new V(0, 0, 7); Anchor back = new Anchor(place).turn(new V(-1, 0, 0));
                int press = 60;
                Timeline show = Timeline.of(170).each(t -> { if (t == press) back.end(); }).add(0, new CraftVfx.Ox(back, 4.5, 40, 200), place);
                stone(show, EarthVfx.Kind.HORN, place, press + CraftVfx.Ox.GONE, 148);
                return new Preview(show, Stand.FEET);
            }
            case "earth_avatar": {
                // The one who grows stands ahead: nobody sees himself in the first person.
                V place = new V(0, 0, 6), spot = place.add(new V(0, 0, 2.9));
                Anchor body = new Anchor(place).turn(V.FORWARD);
                int[] blows = {40, 58, 76}; int leap = 92, end = 120;
                Timeline show = Timeline.of(end + 80).each(t -> {
                    body.value = 1 + .25 * Math.min(3, t / 6);
                    for (int blow : blows) if (t == blow) body.phase++;
                    double up = span(t, leap, leap + 14);
                    body.move(place.add(new V(0, up < 1 ? 6 * up * (1 - up) : 0, 0)));
                    if (t == end) body.end();
                }).add(0, new Statue(body), place).add(0, new EarthVfx.Rise(), place).add(0, new EarthVfx.Titan(body, 400), place);
                for (int i = 0; i < blows.length; i++) show.add(blows[i], new EarthVfx.Slam(2.5, i * .5, 1.75, i % 2 == 0 ? -1 : 1), spot);
                show.add(leap + 14, new EarthVfx.Quake(4), place);
                List<V> pieces = new ArrayList<>();
                for (int i = 0; i < 4; i++) {
                    V piece = EarthVfx.Shed.spot(i), at = place.add(piece);
                    pieces.add(piece);
                    Anchor stone = new Anchor(at).turn(piece);
                    show.each(t -> { if (t == end + 56) stone.end(); });
                    show.add(end + EarthVfx.Shed.LAND, new EarthVfx.Standing(stone, new EarthVfx.Stone(EarthVfx.Kind.SHELL, Frame.facing(at, piece, 0)), 400), at);
                }
                show.add(end, new EarthVfx.Shed(pieces, 5, 1.75, 1), place);
                return new Preview(show, Stand.FEET);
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
