package com.customrpg.crown.quest;

import com.customrpg.hud.TextWrap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.*;

import java.util.ArrayList;
import java.util.List;

/** Lays text out on the pages of a book, so that no page overflows and no heading is left alone at its bottom. */
public final class LogWriter {
    private static final int WIDTH = 99, LINES = 14;
    private static final TextColor HEADING = TextColor.color(0x7A4A12), LINK = TextColor.color(0x2B4C9B);
    private final List<List<Component>> pages = new ArrayList<>();

    public LogWriter heading(String text) {
        if (!pages.isEmpty() && LINES - pages.getLast().size() < 4) page();
        return lines(text, Style.style(HEADING, TextDecoration.BOLD));
    }
    public LogWriter text(String text) { return lines(text, Style.style(NamedTextColor.BLACK)); }
    public LogWriter quiet(String text) { return lines(text, Style.style(NamedTextColor.DARK_GRAY)); }
    /** A line that runs a command when it is clicked. */
    public LogWriter link(String text, String hover, String command) {
        return line(Component.text(text, LINK, TextDecoration.UNDERLINED).hoverEvent(Component.text(hover)).clickEvent(ClickEvent.runCommand(command)));
    }
    /** One line exactly as it is. About eleven Chinese characters fit. */
    public LogWriter line(Component line) {
        if (pages.isEmpty() || pages.getLast().size() >= LINES) page();
        pages.getLast().add(line);
        return this;
    }
    /** An empty line, unless the page has just begun. */
    public LogWriter space() { return pages.isEmpty() || pages.getLast().isEmpty() || pages.getLast().size() >= LINES ? this : line(Component.empty()); }
    /** Goes on at the top of a new page. */
    public LogWriter page() { if (pages.isEmpty() || !pages.getLast().isEmpty()) pages.add(new ArrayList<>()); return this; }
    private LogWriter lines(String text, Style style) {
        for (String line : TextWrap.wrap(text, WIDTH)) line(Component.text(line, style));
        return this;
    }
    List<Component> pages() {
        return pages.stream().filter(page -> !page.isEmpty()).map(page -> (Component) Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), page)).toList();
    }
}
