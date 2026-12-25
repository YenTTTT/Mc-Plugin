package com.customrpg.crafting;

import java.util.*;

/**
 * One thing the workshop makes, at the bench or with a click in the book. A recipe without a shape does not care
 * where its ingredients lie.
 */
public record Formula(String id, String result, int amount, List<String> shape, Map<Character, Need> letters, List<Need> needs) {
    public static Formula shaped(String id, String result, List<String> shape, Map<Character, Need> letters) {
        Map<Character, Need> used = new TreeMap<>();
        List<Need> needs = new ArrayList<>();
        for (String row : shape) for (char letter : row.toCharArray()) if (letter != ' ') {
            used.put(letter, letters.get(letter));
            needs.add(letters.get(letter));
        }
        return new Formula(id, result, 1, List.copyOf(shape), used, Need.sum(needs));
    }
    public static Formula loose(String id, String result, int amount, List<Need> needs) {
        if (needs.stream().mapToInt(Need::amount).sum() > 9) throw new IllegalArgumentException("工作台只有九格");
        return new Formula(id, result, amount, List.of(), Map.of(), Need.sum(needs));
    }
    /** The nine places of the bench, null where nothing lies. */
    public List<Need> grid() {
        List<Need> grid = new ArrayList<>();
        if (shape.isEmpty()) for (Need need : needs) for (int i = 0; i < need.amount(); i++) grid.add(new Need(need.refs(), 1));
        else for (String row : shape) for (int x = 0; x < 3; x++) grid.add(x < row.length() ? letters.get(row.charAt(x)) : null);
        while (grid.size() < 9) grid.add(null);
        return grid;
    }
    public List<String> materials() { return needs.stream().flatMap(need -> need.refs().stream()).filter(ref -> ref.startsWith("material:")).map(ref -> ref.substring(9)).toList(); }
}
