package com.customrpg.worldevent.scheduler;

import com.customrpg.worldevent.core.EventRarity;
import org.bukkit.configuration.ConfigurationSection;
import java.util.*;
import java.util.random.RandomGenerator;

/** Roll the full rarity table, then choose within that tier. Empty tiers are a quiet interval. */
public final class EventRaritySelector {
    private final Map<EventRarity,Integer> weights=new EnumMap<>(EventRarity.class);
    public EventRaritySelector(ConfigurationSection root) {
        for(var rarity:EventRarity.values()) {
            int weight=root.getInt("rarities."+rarity.name()+".weight",rarity.defaultWeight);
            if(weight<0||weight>10000) throw new IllegalArgumentException("Invalid rarity weight: "+rarity);
            weights.put(rarity,weight);
        }
        if(weights.values().stream().mapToInt(Integer::intValue).sum()==0) throw new IllegalArgumentException("All event rarity weights are zero");
    }
    public Optional<String> choose(Map<String,EventRarity> available,RandomGenerator random) {
        int roll=random.nextInt(weights.values().stream().mapToInt(Integer::intValue).sum());
        for(var rarity:EventRarity.values()) {
            roll-=weights.get(rarity);
            if(roll<0) {
                var types=available.entrySet().stream().filter(e->e.getValue()==rarity).map(Map.Entry::getKey).toList();
                return types.isEmpty()?Optional.empty():Optional.of(types.get(random.nextInt(types.size())));
            }
        }
        return Optional.empty();
    }
}
