package com.customrpg.crown.npc;

import java.util.ArrayList;
import java.util.List;

/** Steps of the main quest, written as {@code 1-38} or {@code 1-34, 40-}. One more than the last step means the story is over. */
public record StepRange(List<Span> spans) {
    public record Span(int from, int to) {}
    public static final StepRange ALWAYS = new StepRange(List.of(new Span(1, Integer.MAX_VALUE)));

    public static StepRange parse(String text) {
        List<Span> spans = new ArrayList<>();
        for (String part : text.split(",")) {
            var match = java.util.regex.Pattern.compile("(\\d{1,4})(-(\\d{1,4})?)?").matcher(part.strip());
            if (!match.matches()) throw new IllegalArgumentException("步數要寫成 1-38 或 40- 的樣子，現在是「" + text + "」");
            int from = Integer.parseInt(match.group(1));
            int to = match.group(2) == null ? from : match.group(3) == null ? Integer.MAX_VALUE : Integer.parseInt(match.group(3));
            if (to < from) throw new IllegalArgumentException("步數寫反了，小的要在前面，現在是「" + text + "」");
            spans.add(new Span(from, to));
        }
        return new StepRange(List.copyOf(spans));
    }
    public boolean contains(int step) { return spans.stream().anyMatch(span -> step >= span.from && step <= span.to); }
}
