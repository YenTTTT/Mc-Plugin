package com.customrpg.hud;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextWrapTest {
    @Test void chineseBreaksAnywhereButNoMarkBeginsALine() {
        assertEquals(List.of("一二三四五", "六七八九十"), TextWrap.wrap("一二三四五六七八九十", 45));
        assertEquals(List.of("一二三四五，", "六七。"), TextWrap.wrap("一二三四五，六七。", 45));
        assertEquals(List.of("一二三四", "「五六七」"), TextWrap.wrap("一二三四「五六七」", 45), "An opening bracket goes along with what it opens");
    }
    @Test void wordsAndNumbersStayWhole() {
        assertEquals(List.of("打倒怪物", "1234 隻"), TextWrap.wrap("打倒怪物1234 隻", 50));
        assertEquals(List.of("one two", "three"), TextWrap.wrap("one two three", 48));
    }
    @Test void aLongWordStillBreaksSomewhereAndNothingIsLost() {
        String word = "a".repeat(30);
        assertEquals(word, String.join("", TextWrap.wrap(word, 60)));
        assertTrue(TextWrap.wrap(word, 60).stream().allMatch(line -> TextWrap.width(line) <= 60));
        assertEquals(List.of("", "一"), TextWrap.wrap("\n一", 45));
    }
}
