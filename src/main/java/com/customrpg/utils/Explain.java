package com.customrpg.utils;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;

import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.CharacterCodingException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/** Reasons for the owner of the server, who reads Traditional Chinese. Names of keys, files and values stay as they are written. */
public final class Explain {
    private static final Pattern MARK = Pattern.compile("line (\\d+), column (\\d+)"), QUOTED = Pattern.compile("\"(.*)\"", Pattern.DOTALL);
    /** More words than this are no help in a line of the console. */
    private static final int MOST = 30;
    private Explain() {}

    /** What to write behind a colon. Our own messages pass unchanged; what Java, the server or the YAML reader says in English is put into words here. */
    public static String why(Throwable error) {
        String text = Objects.requireNonNullElse(error.getMessage(), "");
        if (!quotes(error, text) && text.codePoints().anyMatch(letter -> Character.UnicodeScript.of(letter) == Character.UnicodeScript.HAN)) return text;
        return switch (error) {
            case InvalidConfigurationException broken -> yaml(text);
            case FileNotFoundException none -> "打不開檔案 " + text;
            case NoSuchFileException none -> "找不到檔案 " + text;
            case AccessDeniedException closed -> "沒有權限讀寫 " + text;
            case FileSystemException closed -> "讀寫不了 " + text;
            case CharacterCodingException odd -> "檔案不是用 UTF-8 存的，用 UTF-8 另存一次";
            case NumberFormatException odd -> {
                var word = QUOTED.matcher(text);
                yield word.find() ? "「" + word.group(1) + "」不是能用的數字" : "有一個數字寫得不對";
            }
            case ClassCastException odd -> "有一格的寫法不對，該寫列表或數字的地方寫了別的";
            case IndexOutOfBoundsException few -> "列表裡少寫了幾個數字";
            case NullPointerException none when text.isEmpty() || text.startsWith("Cannot ") -> "有一個必要的欄位沒有寫";
            default -> "讀不懂（" + error.getClass().getSimpleName() + (text.isEmpty() ? "" : "：" + text) + "）";
        };
    }
    /** These repeat what stands in the file or how it is called, so Chinese letters in them prove nothing. */
    private static boolean quotes(Throwable error, String text) {
        return error instanceof NumberFormatException || error instanceof FileSystemException || error instanceof FileNotFoundException
                || error instanceof InvalidConfigurationException && (error.getCause() != null || MARK.matcher(text).find());
    }
    private static String yaml(String text) {
        String where = "";
        // The first mark is where the reader began, the last one where it got lost.
        for (var mark = MARK.matcher(text); mark.find(); ) where = "第 " + mark.group(1) + " 行第 " + mark.group(2) + " 個字附近，";
        return where + (text.contains("duplicate key") ? "同一個欄位寫了兩次"
                : text.contains("(TAB)") ? "縮排用了 Tab，要改成空格"
                : text.contains("Top level") ? "最外層要寫成「欄位: 內容」的樣子"
                : "寫法不對，檢查縮排、引號、括號和冒號後面的空格");
    }

    public static IllegalArgumentException missing(String key) { return new IllegalArgumentException("少了 " + key); }
    public static IllegalArgumentException unknown(String key, Object word, Collection<String> allowed) {
        return new IllegalArgumentException(key + "：沒有「" + word + "」這種" + (allowed.isEmpty() || allowed.size() > MOST ? "" : "，可以寫的是 " + String.join("、", allowed)));
    }
    /** @throws IllegalArgumentException when the value lies outside */
    public static void within(String key, double value, double min, double max) {
        if (!(value >= min && value <= max)) throw new IllegalArgumentException(key + " 要在 " + plain(min) + " 到 " + plain(max) + " 之間，現在是 " + plain(value));
    }
    /** A constant by its name, in any case. */
    public static <E extends Enum<E>> E word(Class<E> type, String key, String text) {
        if (text == null) throw missing(key);
        try { return Enum.valueOf(type, text.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException none) { throw unknown(key, text, Arrays.stream(type.getEnumConstants()).map(word -> word.name().toLowerCase(Locale.ROOT)).toList()); }
    }
    /** Complains about a key nobody reads. @param where path in front of the key, with its dot */
    public static void only(ConfigurationSection section, String where, Collection<String> known) {
        for (String key : section.getKeys(false)) if (!known.contains(key))
            throw new IllegalArgumentException(where + key + "：沒有這個欄位。可以寫的是 " + String.join("、", new TreeSet<>(known)));
    }
    public static String plain(double value) { return Double.isFinite(value) ? BigDecimal.valueOf(value).stripTrailingZeros().toPlainString() : String.valueOf(value); }
}
