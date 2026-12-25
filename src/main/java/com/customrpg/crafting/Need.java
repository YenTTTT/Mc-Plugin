package com.customrpg.crafting;

import java.util.*;
import java.util.stream.Collectors;

/** An amount of one thing, written {@code kind:id*n}. With several names any of them will do. */
public record Need(List<String> refs, int amount) {
    public Need {
        refs = List.copyOf(refs);
        if (refs.isEmpty() || amount < 1 || amount > 2304) throw new IllegalArgumentException("數量或名字不對：" + refs + " × " + amount);
    }
    public static Need of(String ref, int amount) { return new Need(List.of(ref), amount); }
    public static Need parse(String text) {
        var match = java.util.regex.Pattern.compile("([a-z]+:[a-z0-9_]+)(?:\\*(\\d{1,4}))?").matcher(text.trim());
        if (!match.matches()) throw new IllegalArgumentException("看不懂「" + text + "」，要寫成 種類:代號*數量");
        return of(match.group(1), match.group(2) == null ? 1 : Integer.parseInt(match.group(2)));
    }
    /** The same things added up, in the order they first appear. */
    public static List<Need> sum(Collection<Need> needs) {
        return needs.stream().collect(Collectors.groupingBy(Need::refs, LinkedHashMap::new, Collectors.summingInt(Need::amount)))
                .entrySet().stream().map(sum -> new Need(sum.getKey(), sum.getValue())).toList();
    }
}
