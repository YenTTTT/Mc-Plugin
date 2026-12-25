package com.customrpg.items.weapon;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.*;

import java.math.*;
import java.util.*;
import java.util.function.Function;

/**
 * Sentences with numbers in them. {key} shows a value, {key%} shows it as a percentage. A part in square brackets is
 * left out when one of its values is zero; {!key} and {-key} show nothing and only ask for a value, or for none.
 */
public final class Pieces {
    /** Tooltips do not wrap by themselves. A Chinese character counts as two. */
    private static final int WIDTH = 44;
    private record Word(String text, boolean number) {}
    private Pieces() {}

    public static String number(double value) { return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }
    static String percent(double value) { return number(value * 100) + "%"; }

    /** Every key a template speaks of. */
    public static Set<String> keys(String template) {
        Set<String> keys = new LinkedHashSet<>();
        for (int at = template.indexOf('{'); at >= 0; at = template.indexOf('{', at + 1))
            keys.add(key(template.substring(at + 1, template.indexOf('}', at))));
        return keys;
    }
    private static String key(String slot) { return slot.replaceAll("^[!-]|%$", ""); }
    /** The sentence as plain text. */
    public static String plain(String template, Function<String, Double> values) {
        StringBuilder text = new StringBuilder();
        for (Word word : words(template, values)) text.append(word.text);
        return text.toString();
    }
    /** The sentence in lines that fit a tooltip, its numbers standing out. */
    public static List<Component> lines(String template, Function<String, Double> values, TextColor body, TextColor number) {
        return wrap(words(template, values), body, number);
    }

    private static List<Word> words(String template, Function<String, Double> values) {
        List<Word> words = new ArrayList<>();
        int at = 0;
        while (at < template.length()) {
            int open = template.indexOf('[', at);
            if (open < 0) { sentence(words, template.substring(at), values); break; }
            int close = template.indexOf(']', open);
            sentence(words, template.substring(at, open), values);
            String part = template.substring(open + 1, close);
            if (shown(part, values)) sentence(words, part, values);
            at = close + 1;
        }
        return words;
    }
    private static boolean shown(String part, Function<String, Double> values) {
        for (int at = part.indexOf('{'); at >= 0; at = part.indexOf('{', at + 1)) {
            String slot = part.substring(at + 1, part.indexOf('}', at));
            if (values.apply(key(slot)) > 0 == slot.startsWith("-")) return false;
        }
        return true;
    }
    private static void sentence(List<Word> words, String text, Function<String, Double> values) {
        int at = 0;
        while (at < text.length()) {
            int open = text.indexOf('{', at);
            if (open < 0) { words.add(new Word(text.substring(at), false)); return; }
            if (open > at) words.add(new Word(text.substring(at, open), false));
            int close = text.indexOf('}', open);
            String slot = text.substring(open + 1, close);
            if (!slot.startsWith("!") && !slot.startsWith("-")) {
                double value = values.apply(key(slot));
                words.add(new Word(slot.endsWith("%") ? percent(value) : number(value), true));
            }
            at = close + 1;
        }
    }

    private static List<Component> wrap(List<Word> words, TextColor body, TextColor number) {
        List<Component> lines = new ArrayList<>();
        TextComponent.Builder line = Component.text();
        int width = 0;
        for (Word word : words) for (String bit : word.number ? List.of(word.text) : bits(word.text)) {
            int size = width(bit);
            if (width > 0 && width + size > WIDTH && !hanging(bit)) { lines.add(line.build().decoration(TextDecoration.ITALIC, false)); line = Component.text(); width = 0; bit = bit.stripLeading(); size = width(bit); }
            line.append(Component.text(bit, word.number ? number : body));
            width += size;
        }
        if (width > 0) lines.add(line.build().decoration(TextDecoration.ITALIC, false));
        return lines;
    }
    /** Chinese may break anywhere except before punctuation; latin letters and digits stay together. */
    private static List<String> bits(String text) {
        List<String> bits = new ArrayList<>();
        StringBuilder bit = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean glue = bit.length() > 0 && (hanging(String.valueOf(c)) || c < 128 && bit.charAt(bit.length() - 1) < 128 || "「（『".indexOf(bit.charAt(bit.length() - 1)) >= 0);
            if (!glue && bit.length() > 0) { bits.add(bit.toString()); bit.setLength(0); }
            bit.append(c);
        }
        if (bit.length() > 0) bits.add(bit.toString());
        return bits;
    }
    private static boolean hanging(String bit) { return "，。、：；！？）」』…%".indexOf(bit.charAt(0)) >= 0; }
    static int width(String text) { return text.chars().map(c -> c < 0x2E80 ? 1 : 2).sum(); }
}
