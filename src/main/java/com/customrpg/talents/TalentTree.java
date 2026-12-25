package com.customrpg.talents;

import java.util.*;

/** Everything one branch offers: its signature mechanic, the item that can cast it, and its talents in file order. */
public record TalentTree(TalentBranch branch, int version, String focus, Signature signature, Map<String, Talent> talents) {
    /** The rule that makes a branch fight unlike any other. Shown at the top of its tree. */
    public record Signature(String name, String icon, List<String> lines) {}

    public TalentTree { talents = Collections.unmodifiableMap(new LinkedHashMap<>(talents)); }

    public static TalentTree empty(TalentBranch branch) {
        return new TalentTree(branch, 0, "BOOK", new Signature("尚未覺醒", "BARRIER", List.of("§7這一系的天賦設定沒有載入，請通知管理員。")), Map.of());
    }
    public Talent talent(String id) { return id == null ? null : talents.get(id); }
    public int points(Map<String, Integer> ranks) {
        int total = 0;
        for (String id : talents.keySet()) total += ranks.getOrDefault(id, 0);
        return total;
    }
}
