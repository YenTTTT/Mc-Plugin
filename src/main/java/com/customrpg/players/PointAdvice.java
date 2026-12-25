package com.customrpg.players;

import com.customrpg.balance.InitialBalanceModel;
import com.customrpg.balance.InitialBalanceModel.*;

/** Where the next point belongs when somebody would rather not think about it: the balanced build all monsters are measured by. */
public final class PointAdvice {
    private PointAdvice() {}

    public static Stat of(Primary primary) {
        return switch (primary) { case STRENGTH -> Stat.STRENGTH; case MAGIC -> Stat.MAGIC; case AGILITY -> Stat.AGILITY; };
    }
    /** The attribute that lacks most compared with the balanced build once all free points are spent. */
    public static Stat next(PlayerStats stats, Stat main) {
        var goal = InitialBalanceModel.allocation(Math.clamp(stats.getLevel(), 1, InitialBalanceModel.MAX_LEVEL), Build.BALANCED);
        int damage = goal.primary() - main.own(stats), health = goal.vitality() - Stat.VITALITY.own(stats), armor = goal.defense() - Stat.DEFENSE.own(stats);
        return damage >= health && damage >= armor ? main : health >= armor ? Stat.VITALITY : Stat.DEFENSE;
    }
    /** What the player's people are best at, null without a race. */
    public static Stat gift(PlayerStats stats) {
        Stat best = null;
        for (Stat stat : new Stat[]{Stat.STRENGTH, Stat.MAGIC, Stat.AGILITY}) if (stat.race(stats) > (best == null ? 0 : best.race(stats))) best = stat;
        return best;
    }
}
