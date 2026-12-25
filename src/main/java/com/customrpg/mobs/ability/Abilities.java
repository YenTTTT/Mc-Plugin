package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;

import java.util.*;

/** Every ability a monster's data file may name. */
public final class Abilities {
    private static final Map<String, Ability> ALL = new LinkedHashMap<>();
    static {
        for (Ability ability : List.of(new Slam(), new Cleave(), new Lunge(), new Leap(), new Volley(), new Bolt(), new Mark(), new Ring(), new Quake(),
                new Trail(), new Pool(), new Breath(), new Beam(), new Snare(), new Pull(), new Guard(), new Banner(), new Mend(), new Call(), new Blink(),
                new Burst(), new Rage(), new Steal(), new Fade()))
            if (ALL.put(ability.type, ability) != null) throw new IllegalStateException("Two abilities are called " + ability.type);
    }
    private Abilities() {}

    public static Collection<Ability> all() { return Collections.unmodifiableCollection(ALL.values()); }
    /** @throws IllegalArgumentException when there is no such ability */
    public static Ability of(String type) {
        Ability ability = ALL.get(type);
        if (ability == null) throw new IllegalArgumentException("abilities：沒有「" + type + "」這種技能，可以寫的是 " + String.join("、", ALL.keySet()));
        return ability;
    }
    /** @throws IllegalArgumentException when the type is unknown or one of its values is not allowed */
    public static void validate(AbilitySpec spec) { of(spec.type()).validate(spec); }
    /** Other kinds of monsters this one brings into the world. Tests of the data resolve them. */
    public static Set<String> kinds(AbilitySpec spec) {
        Set<String> found = new LinkedHashSet<>();
        for (Key key : of(spec.type()).keys) if (key instanceof Key.Kind kind && !kind.of(spec).isEmpty()) found.add(kind.of(spec));
        return found;
    }
}
