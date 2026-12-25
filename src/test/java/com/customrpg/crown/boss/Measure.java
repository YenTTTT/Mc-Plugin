package com.customrpg.crown.boss;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/** Plays a fight with careful heroes and with one who never moves, and writes down how long it took and what it cost. */
final class Measure {
    private Measure() {}
    static void print(String boss) {
        List<String> lines = new ArrayList<>();
        for (int heroes : new int[]{1, 4, 8}) {
            var stage = BossStage.of(boss, heroes).begin();
            int ticks = 0;
            while (stage.fighting() && ticks++ < 300 * 20) stage.run(1);
            double worst = stage.heroes.stream().mapToDouble(hero -> hero.fighter.health / hero.fighter.maxHealth).min().orElse(0);
            lines.add(String.format(Locale.ROOT, "%s %d heroes: %d s, worst health %.0f%%, %d openings, %d models, pace %.1f, %s", boss, heroes, ticks / 20, worst * 100, stage.openings, stage.arena.worstModels,
                    stage.active / 20.0 / stage.calls.size(), count(stage.deeds)) + " hits on the first " + stage.hero().fighter.hits.stream().map(hit -> hit.k()).toList());
        }
        for (int phase = 1; phase <= BossStage.of(boss, 1).fight.phases(); phase++) {
            var stage = BossStage.of(boss, 1).begin().immortal();
            var marks = stage.fight.plan.phases();
            double share = phase == 1 ? .95 : marks.get(phase - 2) - .03;
            stage.hero().stand().at(stage.at().getX() * .6, stage.at().getZ() * .6 + 3);
            for (int i = 0; i < 60; i++) stage.health(share).run(20);
            lines.add(String.format(Locale.ROOT, "%s phase %d: who stands still takes %.1f ordinary hits a minute, %s", boss, phase, stage.hero().fighter.taken(), count(stage.deeds)));
        }
        System.err.println("MEASURE " + String.join("\nMEASURE ", lines));
    }
    private static String count(List<String> deeds) {
        var counted = new TreeMap<String, Integer>();
        deeds.forEach(deed -> counted.merge(deed, 1, Integer::sum));
        return counted.toString();
    }
}
