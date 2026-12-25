package com.customrpg.talents.series.fire;

import com.customrpg.talents.runtime.TalentRuntime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;

import java.util.*;

/** What the menu plays for the skills of {@link FireCraft} and for the variants. */
final class FireDemo {
    private FireDemo() {}
    static Preview of(String skill) {
        return switch (skill) {
            case "fire_breath" -> breath();
            case "fire_fuse" -> fuse();
            case "fire_hearth" -> hearth();
            case "fire_spark_skip" -> skip();
            case "fire_wave_back" -> new Preview(new FireVfx.Wave(7, 100, new Anchor(V.ZERO)), Stand.FEET);
            case "fire_rush_trail" -> trail();
            default -> null;
        };
    }
    private static Preview breath() {
        int full = 40;
        Anchor body = new Anchor(V.ZERO).turn(V.FORWARD), mouth = new Anchor(new V(0, 1.22, .5)).turn(V.FORWARD);
        mouth.value = 10;
        return new Preview(Timeline.of(full + BreathVfx.POUR + 14).each(t -> {
            body.value = Math.min(1, (t + 1) / (double) full);
            if (t == full) body.end();
            if (t >= full) mouth.turn(VfxMath.polar(1, .34 * Math.sin((t - full) * .3), .04));
            if (t == full + BreathVfx.POUR) mouth.end();
        }).add(0, new BreathVfx.Drawing(body, full)).add(full, new BreathVfx.Stream(mouth), mouth.start()), Stand.FEET);
    }
    /** Three embers land on the keg, it goes off early, and two neighbours get a cord of their own. */
    private static Preview fuse() {
        int bang = 78;
        Anchor field = new Anchor(V.ZERO).turn(V.FORWARD);
        List<FuseVfx.Keg> kegs = new ArrayList<>();
        V back = new V(0, 0, -1);
        FuseVfx.Keg large = new FuseVfx.Keg(false, new V(-.45, .75, -5.3), V.ZERO, back, .6, 1.8);
        kegs.add(large);
        return new Preview(Timeline.of(bang + 74).each(t -> {
            large.cord = Math.max(0, 1 - (t + 14 * large.fed) / 120.0);
            if (t == 30 || t == 44 || t == 58) large.fed++;
            if (t == bang) {
                large.burst = true;
                kegs.add(new FuseVfx.Keg(true, V.ZERO, new V(2.2, 0, .6), new V(-1, 0, 0), .6, 1.8)); kegs.add(new FuseVfx.Keg(true, V.ZERO, new V(-1.9, 0, 1.2), new V(1, 0, 0), .6, 1.8));
            }
            for (int i = 1; i < kegs.size(); i++) { FuseVfx.Keg small = kegs.get(i); small.cord = Math.max(0, 1 - (t - bang) / (50.0 + i * 3)); if (small.cord == 0) small.burst = true; }
        }).add(0, new FuseVfx.Kegs(field, kegs, bang + 60)).add(bang, new FuseVfx.Bang(3.5, 1.18)), Stand.AHEAD);
    }
    private static Preview hearth() {
        int kick = 84;
        Anchor stove = new Anchor(new V(0, 0, 2)).turn(V.FORWARD);
        var company = new HearthVfx.Company();
        company.guests.add(new V(0, 1, 0));
        return new Preview(Timeline.of(kick + HearthVfx.SWEEP + 16).each(t -> {
            if (t % 20 == 19) company.served++;
            if (t == kick) { stove.phase = 1; stove.end(); }
        }).add(0, new HearthVfx.Hearth(stove, 4.5, company, 200), stove.start()).add(kick, new HearthVfx.Spill(7), stove.start()), Stand.FEET);
    }
    private static Preview skip() {
        V[] foes = {new V(0, 0, 8), new V(3, 0, 10), new V(-1.2, 0, 12.5)};
        Anchor first = new Anchor(V.ZERO), second = new Anchor(foes[0]), third = new Anchor(foes[1]);
        return new Preview(Timeline.of(44).each(t -> {
            if (t <= 8) first.move(new V(0, 0, t)); else first.end();
            hop(second, foes[0], foes[1], t - 8); hop(third, foes[1], foes[2], t - 16);
        }).add(0, new FireVfx.Spark(first)).add(8, new FireVfx.Burst(1), foes[0]).add(8, new FireVfx.Spark(second, .9), foes[0]).add(16, new FireVfx.Burst(.65), foes[1])
                .add(16, new FireVfx.Spark(third, .9), foes[1]).add(24, new FireVfx.Burst(.65), foes[2]), Stand.EYES);
    }
    private static void hop(Anchor spark, V from, V to, int t) {
        if (t < 0) return;
        if (t > 8) { spark.end(); return; }
        spark.move(from.lerp(to, t / 8.0).add(new V(0, 1.2 * Math.sin(Math.PI * t / 8), 0))).turn(to.sub(from).add(new V(0, 3.4 * Math.cos(Math.PI * t / 8), 0)));
    }
    private static Preview trail() {
        List<V> steps = new ArrayList<>();
        for (int i = 0; i < 8; i++) steps.add(new V(0, 0, .6 + i * .95));
        Anchor body = new Anchor(V.ZERO), prints = new Anchor(V.ZERO);
        return new Preview(Timeline.of(64).each(t -> { if (t <= 5) body.move(new V(0, 0, t * 1.5)); else body.end(); if (t == 28) prints.phase = 1; })
                .add(0, new FireVfx.Trail(steps, 60, prints)).add(0, new FireVfx.Rush(body)), Stand.FEET);
    }
}
