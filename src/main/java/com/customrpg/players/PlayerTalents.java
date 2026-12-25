package com.customrpg.players;

import com.customrpg.talents.TalentTree;

import java.util.*;

/** What one player has learned and carries. The unspent points live in PlayerStats and are only mirrored here. */
public class PlayerTalents {
    public static final int SLOTS = 5;
    private final Map<String, Integer> ranks = new LinkedHashMap<>();
    private final String[] selected = new String[SLOTS];
    private String ultimate;
    private int availablePoints, pointsSpent;

    public int getAvailablePoints() { return availablePoints; }
    public void setAvailablePoints(int points) { availablePoints = Math.max(0, points); }
    public int getTotalPointsSpent() { return pointsSpent; }
    public void setTotalPointsSpent(int points) { pointsSpent = Math.max(0, points); }

    public Map<String, Integer> getTalentLevels() { return Collections.unmodifiableMap(ranks); }
    public int getTalentLevel(String id) { return id == null ? 0 : ranks.getOrDefault(id, 0); }
    public void setTalentLevel(String id, int rank) { if (rank <= 0) ranks.remove(id); else ranks.put(id, rank); }
    public int points(TalentTree tree) { return tree.points(ranks); }

    /** Raises a talent by one rank and pays for it. */
    public int learn(String id) {
        availablePoints = Math.max(0, availablePoints - 1); pointsSpent++;
        return ranks.merge(id, 1, Integer::sum);
    }
    /** Forgets everything and returns the points that went into it. */
    public int reset() {
        int refund = pointsSpent;
        ranks.clear(); Arrays.fill(selected, null); ultimate = null; pointsSpent = 0;
        return refund;
    }

    public String[] getSelectedSkills() { return selected.clone(); }
    /** A skill sits in one slot only; putting it elsewhere moves it. */
    public void setSelectedSkill(int slot, String id) {
        if (slot < 0 || slot >= SLOTS) return;
        if (id != null) for (int i = 0; i < SLOTS; i++) if (id.equals(selected[i])) selected[i] = null;
        selected[slot] = id;
    }
    public String getUltimateSkill() { return ultimate; }
    public void setUltimateSkill(String id) { ultimate = id; }
    public boolean carries(String id) { return id != null && (id.equals(ultimate) || Arrays.asList(selected).contains(id)); }
    public List<String> equippedSkills() {
        List<String> result = new ArrayList<>();
        for (String id : selected) if (id != null) result.add(id);
        if (ultimate != null) result.add(ultimate);
        return result;
    }
}
