package com.customrpg.mobs;

import com.customrpg.rewards.KillCredit;

/** What a kill teaches. */
public final class MobExperience {
    private MobExperience() {}

    /** Of the whole monster, before it is shared. */
    public static double worth(int level, MobKind.Tier tier) { return (8 + 4.5 * level) * tier.worth; }
    /** Those who fight above their level learn more, those who hunt far below it next to nothing. */
    public static double gap(int monster, int player) {
        int gap = monster - player;
        if (gap >= 5) return 1.5;
        if (gap >= 0) return 1 + .05 * gap;
        return gap >= -5 ? 1 : gap >= -10 ? .5 : .1;
    }
    /**
     * What one party, or somebody who fights alone, shares evenly among its members. Fighting side by side pays: several
     * together get more than the whole.
     * @param share of all damage
     */
    public static double pot(double worth, double share, int members) {
        return share < KillCredit.SHARE ? 0 : worth * Math.min(1, 1.5 * share + .25) * (1 + .25 * (members - 1));
    }
}
