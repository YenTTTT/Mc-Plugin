package com.customrpg.crown.boss;

import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Which class fights for which boss. One line each. */
final class Fights {
    private static final Map<String, Function<Fight.Setting, Fight>> ALL = Map.ofEntries(
            Map.entry("mill", com.customrpg.crown.boss.mill.MillFight::new),
            Map.entry("arena", com.customrpg.crown.boss.arena.ArenaFight::new),
            Map.entry("forge", com.customrpg.crown.boss.forge.ForgeFight::new),
            Map.entry("crypt", com.customrpg.crown.boss.crypt.CryptFight::new),
            Map.entry("marshal", com.customrpg.crown.boss.marshal.MarshalFight::new),
            Map.entry("mine", com.customrpg.crown.boss.mine.MineFight::new),
            Map.entry("nameless", com.customrpg.crown.boss.nameless.NamelessFight::new),
            Map.entry("tree", com.customrpg.crown.boss.tree.TreeFight::new)
    );
    private Fights() {}

    static Set<String> ids() { return ALL.keySet(); }
    static boolean known(String boss) { return ALL.containsKey(boss); }
    static Fight make(Fight.Setting setting) { return ALL.get(setting.boss().id()).apply(setting); }
}
