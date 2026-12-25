package com.customrpg.hud;

import java.util.ArrayList;
import java.util.List;

/** Breaks Chinese and mixed text into lines of a given width, measured in the pixels of the game's own font. */
public final class TextWrap {
    private static final String NEVER_FIRST = "，。！？、：；」』）》〉…—～・,.!?)", NEVER_LAST = "「『（《〈(";
    private TextWrap() {}

    public static int width(int letter) { return letter < 0x2000 ? letter == ' ' ? 4 : 6 : 9; }
    public static int width(String text) { return text.codePoints().map(TextWrap::width).sum(); }

    /** A mark that may not stand at the beginning of a line hangs over the edge instead, so leave room for one. */
    public static List<String> wrap(String text, int pixels) {
        List<String> lines = new ArrayList<>();
        for (String part : text.split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            int width = 0;
            boolean hanging = false;
            for (int letter : part.codePoints().toArray()) {
                boolean mark = NEVER_FIRST.indexOf(letter) >= 0;
                if (!line.isEmpty() && width + width(letter) > pixels && (hanging || !mark)) {
                    String rest = letter == ' ' ? "" : carried(line);
                    line.setLength(line.length() - rest.length());
                    lines.add(line.toString().stripTrailing());
                    line = new StringBuilder(rest);
                    width = width(rest);
                    hanging = false;
                    if (letter == ' ') continue;
                }
                line.appendCodePoint(letter);
                width += width(letter);
                hanging = width > pixels;
            }
            lines.add(line.toString());
        }
        return lines;
    }
    /** What has to come along to the next line: an opening bracket, or the beginning of a word. */
    private static String carried(StringBuilder line) {
        int from = line.length();
        if (NEVER_LAST.indexOf(line.charAt(from - 1)) >= 0) from--;
        else while (from > 0 && line.charAt(from - 1) < 0x80 && Character.isLetterOrDigit(line.charAt(from - 1))) from--;
        return from == 0 ? "" : line.substring(from);
    }
}
