package com.customrpg.talents.series;

import com.customrpg.talents.runtime.*;

import java.util.List;

/** Every branch the game has, in the order of TalentBranch. */
public final class AllSeries {
    private AllSeries() {}
    public static List<SeriesRuntime> create(TalentRuntimes hub) {
        return List.of(
                new com.customrpg.talents.series.fire.FireSeries(hub),
                new com.customrpg.talents.series.dark.DarkSeries(hub),
                new com.customrpg.talents.series.weapon.WeaponSeries(hub),
                new com.customrpg.talents.series.tech.TechSeries(hub),
                new com.customrpg.talents.series.nature.NatureSeries(hub),
                new com.customrpg.talents.series.sukuna.SukunaSeries(hub),
                new com.customrpg.talents.series.blood.BloodSeries(hub),
                new com.customrpg.talents.series.assassin.AssassinSeries(hub),
                new com.customrpg.talents.series.beast.BeastSeries(hub),
                new com.customrpg.talents.series.bow.BowSeries(hub),
                new com.customrpg.talents.series.frost.FrostSeries(hub),
                new com.customrpg.talents.series.storm.StormSeries(hub),
                new com.customrpg.talents.series.earth.EarthSeries(hub),
                new com.customrpg.talents.series.light.LightSeries(hub),
                new com.customrpg.talents.series.hunter.HunterSeries(hub),
                new com.customrpg.talents.series.necromancer.NecromancerSeries(hub),
                new com.customrpg.talents.series.chicken.ChickenSeries(hub));
    }
}
