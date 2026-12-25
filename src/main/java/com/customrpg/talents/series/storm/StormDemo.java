package com.customrpg.talents.series.storm;

import com.customrpg.talents.runtime.TalentRuntime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;

import java.util.*;

/** Acts out every talent of this branch with invented enemies, using the effects of the real casts. */
final class StormDemo {
    private StormDemo() {}

    static Preview of(String skill) {
        Anchor a = new Anchor(V.ZERO);
        Current wires = Current.staged(skill.equals("storm_flip") ? 34 : skill.equals("storm_attunement") ? 48 : skill.equals("storm_whirl") ? 22 : skill.equals("storm_gust_pull") ? 28 : 60);
        return switch (skill) {
            case "storm_arc" -> {
                V[] stops = {new V(-.4, 1.05, .9), new V(-1.6, 1, 4.6), new V(2.4, 1, 4), new V(.4, 1, 7.8), new V(4.4, 1, 7)};
                yield new Preview(Timeline.of(40).each(t -> { for (int i = 1; i < stops.length; i++) if (t == (i - 1) * (Current.TRAVEL + 1)) { Anchor from = new Anchor(stops[i - 1]), to = new Anchor(stops[i]); if (i == 1) wires.cast(from, to, Pole.PLUS); else wires.leap(from, to, i % 2 == 1 ? Pole.PLUS : Pole.MINUS); } }).add(0, wires), Stand.FEET);
            }
            case "storm_strike" -> new Preview(Timeline.of(50).each(t -> a.value = 3).add(0, new StormVfx.Thunderbolt(a, Pole.MINUS, 12)), Stand.AHEAD);
            case "storm_gust" -> new Preview(new MagnetVfx.Gust(Pole.PLUS, 7, 100), Stand.FEET);
            case "storm_rod" -> new Preview(Timeline.of(130).each(t -> { a.value = Math.clamp((t < 20 ? t + 40 : (t - 20) % 60) / 60.0, 0, 1); a.phase = t < 20 ? 0 : 1 + (t - 20) / 60; }).add(0, new StormVfx.Stake(a, Pole.PLUS, 3.5, 11, 110, false)), Stand.AHEAD);
            case "storm_dash" -> new Preview(new StormVfx.Dash(8, 4, Pole.PLUS), Stand.FEET);
            case "storm_ball" -> {
                Anchor foe = new Anchor(new V(1.6, 1, 6.2)), other = new Anchor(new V(-2.2, 1, 5)); foe.value = other.value = 1.8;
                a.move(new V(0, 1.1, 1.6));
                yield new Preview(Timeline.of(100).each(t -> {
                    if (t < 70) a.move(new V(0, 1.1 + .1 * Math.sin(t * .1), 1.6 + .05 * t));
                    if (t >= 20 && t < 60 && t % StormSeries.BEAT == 0) { a.phase++; wires.leap(new Anchor(a.at()), t % 20 == 0 ? foe : other, t % 20 == 0 ? Pole.PLUS : Pole.MINUS); }
                    if (t == 70) a.end();
                }).add(0, new BallVfx.Plasma(a, 90)).add(0, wires).add(70, new BallVfx.Burst(5, 2.5), new V(0, 0, 5.1)), Stand.FEET);
            }
            case "storm_flip" -> {
                Anchor[] heads = {new Anchor(new V(3, 1.8, 4)), new Anchor(new V(-2, 1.8, 5)), new Anchor(new V(.5, 1.8, 7)), new Anchor(new V(-3.5, 1.8, 8))};
                yield new Preview(Timeline.of(40).each(t -> { if (t == SignVfx.Flip.TURN) { wires.snap(low(heads[0]), low(heads[2]), Pole.MINUS, 3); wires.snap(low(heads[1]), low(heads[3]), Pole.MINUS, 3); } })
                        .add(0, new SignVfx.Flip(List.of(new SignVfx.Coin(heads[0], Pole.PLUS, 3, 0), new SignVfx.Coin(heads[1], Pole.PLUS, 2, 0), new SignVfx.Coin(heads[2], Pole.PLUS, 3, 4), new SignVfx.Coin(heads[3], Pole.PLUS, 1, 4)), true)).add(0, wires), Stand.FEET);
            }
            case "storm_unity" -> {
                V target = new V(0, 0, 7);
                a.move(target); a.value = 1.8;
                List<UnityVfx.Runner> runners = List.of(new UnityVfx.Runner(new V(6, 0, 5), Pole.MINUS, 2), new UnityVfx.Runner(new V(-7, 0, 9), Pole.PLUS, 2), new UnityVfx.Runner(new V(4, 0, 14), Pole.PLUS, 1), new UnityVfx.Runner(new V(-4, 0, 3), Pole.MINUS, 1));
                yield new Preview(Timeline.of(UnityVfx.GATHER + 48).each(t -> { a.phase = UnityVfx.GATHER - t; if (t == UnityVfx.GATHER) a.end(); })
                        .add(0, new UnityVfx.Gathering(a, Pole.PLUS, 3, runners, UnityVfx.THREAD, true)).add(UnityVfx.GATHER, new UnityVfx.Stroke(18, 1), target).add(UnityVfx.GATHER, new UnityVfx.Scorch(1, false), target), Stand.FEET);
            }
            case "storm_conductor" -> new Preview(Timeline.of(30).each(t -> { V[] s = {new V(-3, 1, 0), new V(-1, 1, 1.5), new V(1, 1, -.5), new V(3, 1, 1)}; if (t % 2 == 0 && t < 6) wires.snap(new Anchor(s[t / 2]), new Anchor(s[t / 2 + 1]), t / 2 % 2 == 0 ? Pole.PLUS : Pole.MINUS, 2); }).add(0, wires), Stand.AHEAD);
            case "storm_attunement" -> {
                // Opposite charges strain toward each other until a spark sets them off.
                SignVfx.Sign left = new SignVfx.Sign(3).at(new V(1.9, 0, 0), Pole.PLUS, 3), right = new SignVfx.Sign(5).at(new V(-1.9, 0, .5), Pole.MINUS, 2);
                left.partner = right; right.partner = left;
                List<SignVfx.Sign> signs = new ArrayList<>(List.of(left, right));
                yield new Preview(Timeline.of(90).each(t -> { left.since = right.since = t; if (t == 60) { signs.clear(); wires.snap(new Anchor(left.at.add(new V(0, 1, 0))), new Anchor(right.at.add(new V(0, 1, 0))), Pole.PLUS, 3); } })
                        .add(0, new SignVfx.Signs(new Anchor(V.ZERO), signs, new V(0, 0, -6))).add(0, wires), Stand.AHEAD);
            }
            case "storm_footwork" -> new Preview(new SignVfx.Spurs(a, 50, Pole.PLUS), Stand.FEET);
            case "storm_whirl" -> new Preview(Timeline.of(80).each(t -> { if (t == 60) a.end(); if (t == 63) { wires.snap(new Anchor(new V(3.6, 1.3, 1)), new Anchor(new V(-1, 1.3, 4)), Pole.PLUS, 3); wires.snap(new Anchor(new V(-3.7, 1.3, -.5)), new Anchor(new V(.6, 1.3, -3.8)), Pole.MINUS, 3); } })
                    .add(0, new WindVfx(a, 60, 1, 6)).add(0, wires), Stand.FEET);
            case "storm_cloud" -> {
                // The invented enemy runs off to the side and the cloud has to hurry.
                V home = new V(1.5, 3, 0); a.move(home);
                Anchor cloud = new Anchor(home), chest = new Anchor(new V(1.5, 1, 0));
                CloudVfx view = new CloudVfx(cloud, new Anchor(new V(0, 1.6, -6)), 130, 5);
                yield new Preview(Timeline.of(144).each(t -> {
                    if (t > 34 && t < 64) chest.move(chest.at().add(new V(-.13, 0, .03)));
                    V way = chest.at().add(new V(0, 2, 0)).sub(cloud.at());
                    cloud.move(cloud.at().add(way.mul(way.length() < .02 ? 0 : Math.min(.42, way.length() * .13) / way.length())));
                    if (t == 14 || t == 54 || t == 94) view.growl(t / 40 % 2 == 0 ? Pole.PLUS : Pole.MINUS);
                    if (t == 14 + CloudVfx.GROWL || t == 54 + CloudVfx.GROWL || t == 94 + CloudVfx.GROWL) view.strike(chest, t / 40 % 2 == 0 ? Pole.PLUS : Pole.MINUS);
                    if (t == 126) cloud.end();
                }).add(0, view, home), Stand.AHEAD);
            }
            case "storm_surge" -> {
                Anchor foe = new Anchor(new V(.8, 1, 3)), other = new Anchor(new V(-2, 1, 4.4));
                yield new Preview(Timeline.of(100).each(t -> {
                    if (t >= 20 && t < 80 && t % 10 == 0) { a.phase++; if (a.phase % 3 == 0) { wires.cast(new Anchor(new V(0, .8, .9)), foe, Pole.PLUS); wires.cast(new Anchor(new V(0, .8, .9)), other, Pole.MINUS); } }
                }).add(0, new SurgeVfx(a, 88, false)).add(0, wires), Stand.FEET);
            }
            case "storm_gust_pull" -> {
                Anchor[] foes = {new Anchor(new V(2.4, 1, 6)), new Anchor(new V(-1.6, 1, 7))};
                yield new Preview(Timeline.of(60).each(t -> {
                    if (t == 30) for (Anchor foe : foes) wires.cast(new Anchor(new V(0, .8, 1.6)), foe, Pole.MINUS);
                    if (t > 30 && t < 44) for (Anchor foe : foes) foe.move(foe.at().lerp(new V(0, 1, 2), .2));
                }).add(0, new MagnetVfx.Gust(Pole.PLUS, 6.5, 100)).add(26, new MagnetVfx.Pull(Pole.MINUS, 6.5, 100)).add(0, wires), Stand.FEET);
            }
            case "storm_rod_ground" -> {
                StormVfx.Stake stake = new StormVfx.Stake(a, Pole.PLUS, 3.5, 11, 110, true);
                yield new Preview(Timeline.of(122).each(t -> {
                    a.value = Math.clamp(t / 80.0, 0, 1); if (t >= 80) { a.value = (t - 80) / 60.0; a.phase = 1; }
                    stake.waits = t >= 14 && t < 40; stake.loaded = t >= 40 && t <= 80;
                    if (t == 40) wires.snap(new Anchor(new V(2.6, 1, -1.5)), new Anchor(new V(0, StormVfx.Stake.TIP, 0)), Pole.MINUS, 2);
                }).add(0, stake).add(0, wires), Stand.AHEAD);
            }
            case "storm_dash_twice" -> new Preview(Timeline.of(50).add(0, new StormVfx.Dash(7, 4, Pole.PLUS)).add(16, new StormVfx.Dash(7, 4, Pole.MINUS), new V(0, 0, 7), new V(-1, 0, .25)), Stand.FEET);
            default -> null;
        };
    }
    private static Anchor low(Anchor head) { return new Anchor(head.at().add(new V(0, -.8, 0))); }
}
