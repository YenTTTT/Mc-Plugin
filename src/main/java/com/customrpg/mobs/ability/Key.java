package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;

import java.math.BigDecimal;
import java.util.List;

/** Something an ability understands besides the common keys. */
public sealed interface Key {
    String name();
    /** @throws IllegalArgumentException when the data file wrote something impossible */
    void check(AbilitySpec spec);
    /** How the document for the authors of monsters writes it. */
    String text();

    record Number(String name, double fallback, double min, double max) implements Key {
        double of(AbilitySpec spec) { return spec.number(name, fallback, min, max); }
        int whole(AbilitySpec spec) { return (int) Math.round(of(spec)); }
        /** Authors write seconds. */
        int ticks(AbilitySpec spec) { return (int) Math.round(of(spec) * 20); }
        /** Something per second, for one tick. */
        double pace(AbilitySpec spec) { return of(spec) / 20; }
        @Override public void check(AbilitySpec spec) { of(spec); }
        @Override public String text() { return "`" + name + "` " + plain(min) + "–" + plain(max) + "（" + plain(fallback) + "）"; }
    }
    /** One of some words. The first one is used when nothing is written. */
    record Word(String name, List<String> words) implements Key {
        Word(String name, String... words) { this(name, List.of(words)); }
        String of(AbilitySpec spec) { return spec.text(name, words.getFirst()); }
        @Override public void check(AbilitySpec spec) {
            if (!words.contains(of(spec))) throw new IllegalArgumentException(spec.type() + " 的 " + name + " 沒有「" + of(spec) + "」這種，可以寫的是 " + String.join("、", words));
        }
        @Override public String text() { return "`" + name + "` " + String.join("／", words) + "（" + words.getFirst() + "）"; }
    }
    /** The id of another kind of monster. Whether it exists is checked where all kinds are known. */
    record Kind(String name, boolean needed) implements Key {
        String of(AbilitySpec spec) { return spec.text(name, ""); }
        @Override public void check(AbilitySpec spec) {
            String id = of(spec);
            if (id.isEmpty() ? needed : !id.matches("[a-z][a-z0-9_]*")) 
                throw new IllegalArgumentException(id.isEmpty() ? spec.type() + " 少了 " + name + "，要寫怪物的代號" : spec.type() + " 的 " + name + " 要寫怪物的代號，現在是「" + id + "」");
        }
        @Override public String text() { return "`" + name + "` 怪物 id（" + (needed ? "必填" : "不填就沒有") + "）"; }
    }

    static String plain(double value) { return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString(); }
}
