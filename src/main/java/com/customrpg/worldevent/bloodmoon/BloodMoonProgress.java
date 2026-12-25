package com.customrpg.worldevent.bloodmoon;

import com.customrpg.worldevent.core.WorldEventInstance;
import java.util.*;

/** Per-night survival streaks: death, logout, safe zones and world changes reset eligibility. */
public final class BloodMoonProgress {
    private final Map<UUID,Integer> streaks=new HashMap<>();
    public void tick(Set<UUID> eligible) {
        streaks.keySet().retainAll(eligible);
        eligible.forEach(id->streaks.merge(id,1,Integer::sum));
    }
    public void reset(UUID player) { streaks.remove(player); }
    public int seconds(UUID player) { return streaks.getOrDefault(player,0); }
    public void finish(WorldEventInstance event,Set<UUID> present,BloodMoonSettings settings) {
        present.stream().filter(id->seconds(id)>=settings.survivalSeconds()).forEach(id->
                event.entitlements.computeIfAbsent(id,k->new LinkedHashMap<>()).merge("blood_moon_essence",(long)settings.survivalReward(),Math::addExact));
        for(var mob:event.mobs.values()) if(mob.rank.equals("ELITE")&&mob.state==WorldEventInstance.MobState.DEAD) {
            mob.damage.forEach((player,damage)->{
                if(damage<settings.minimumDamage()) return;
                var rewards=event.entitlements.computeIfAbsent(player,k->new LinkedHashMap<>());
                rewards.merge("blood_moon_essence",(long)settings.eliteReward(),Math::addExact);
                if(settings.eliteCrystals()>0) rewards.merge("blood_moon_crystal",(long)settings.eliteCrystals(),Math::addExact);
            });
        }
    }
}
