package com.customrpg.utils;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ExplainTest {
    private static String yaml(String text) {
        return Explain.why(assertThrows(Exception.class, () -> new YamlConfiguration().loadFromString(text)));
    }
    @Test void aFileThatIsNoYamlNamesTheLine() {
        assertEquals("第 2 行第 1 個字附近，縮排用了 Tab，要改成空格", yaml("a:\n\tb: 1\n"));
        assertTrue(yaml("名字: \"怪物\n").startsWith("第 2 行"), yaml("名字: \"怪物\n"));
        assertEquals("最外層要寫成「欄位: 內容」的樣子", yaml("只有一句話"));
    }
    @Test void whatJavaSaysIsTranslatedAndOurOwnWordsStay() {
        assertEquals("「三」不是能用的數字", Explain.why(assertThrows(NumberFormatException.class, () -> Integer.parseInt("三"))));
        assertEquals("有一格的寫法不對，該寫列表或數字的地方寫了別的", Explain.why(assertThrows(ClassCastException.class, () -> { Object text = "x"; ((List<?>) text).size(); })));
        assertEquals("列表裡少寫了幾個數字", Explain.why(assertThrows(IndexOutOfBoundsException.class, () -> List.of(1).get(1))));
        assertEquals("找不到檔案 a.yml", Explain.why(new NoSuchFileException("a.yml")));
        assertEquals("少了 health", Explain.why(Explain.missing("health")));
        assertEquals("有一個必要的欄位沒有寫", Explain.why(new NullPointerException()));
    }
    @Test void limitsAndWordsSayWhatIsAllowed() {
        assertEquals("level 要在 1 到 60 之間，現在是 90", assertThrows(IllegalArgumentException.class, () -> Explain.within("level", 90, 1, 60)).getMessage());
        assertDoesNotThrow(() -> Explain.within("level", 60, 1, 60));
        assertThrows(IllegalArgumentException.class, () -> Explain.within("level", Double.NaN, 1, 60));
        assertEquals("side：沒有「x」這種，可以寫的是 a、b", Explain.unknown("side", "x", List.of("a", "b")).getMessage());
    }
}
