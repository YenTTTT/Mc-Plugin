package com.customrpg.crown.quest;

import org.bukkit.entity.Player;

import java.util.List;

/**
 * A part of the quest book that another feature writes, such as side quests or collected pages. Hand it to
 * {@link Journal#add}; it is then listed in the book and opens with {@code /quest <id>}.
 */
public interface LogPage {
    /** The line in the table of contents, such as 支線　2／30. Null while there is nothing to show. */
    String title(Player player);
    void write(Player player, LogWriter out);
    /** What a link on this page does: the words after {@code /quest <id>}. @return false when they mean nothing here */
    default boolean act(Player player, List<String> words) { return false; }
}
