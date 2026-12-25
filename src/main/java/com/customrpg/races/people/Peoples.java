package com.customrpg.races.people;

import com.customrpg.talents.runtime.TalentRuntimes;

import java.util.List;

/** The twelve peoples of the pedestals in the first village. */
public final class Peoples {
    private Peoples() {}
    public static List<RaceRuntime> all(TalentRuntimes hub) {
        return List.of(new HumanSkills(hub), new ElfSkills(hub), new OrcSkills(hub), new DwarfSkills(hub), new UndeadSkills(hub), new DemonSkills(hub),
                new AngelSkills(hub), new DragonkinSkills(hub), new BeastkinSkills(hub), new DarkElfSkills(hub), new HalflingSkills(hub), new GolemSkills(hub));
    }
}
