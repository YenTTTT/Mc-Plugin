package com.customrpg.crown.npc;

import org.bukkit.entity.Player;

/**
 * Something a character may talk about: the main quest, a side quest, a shop, a rumour. When a player clicks a character,
 * the conversations are asked in their order until one takes over. When several show a sign, the player chooses first,
 * unless one of them cannot wait.
 */
public interface Conversation {
    /** What floats over a character's head for one player. */
    enum Sign { NONE, SHOP, TALK, NEW, READY }
    /** @return true when this one answers the click */
    boolean talk(Player player, String npc);
    /** The strongest sign of all conversations is shown. NEW is an offered quest, READY one that can be handed in. */
    default Sign sign(Player player, String npc) { return Sign.NONE; }
    /** Whether this begins at once, without asking what the player came for. */
    default boolean pressing(Player player, String npc) { return false; }
    /** What the player would say to begin with this, for the choice between several. */
    default String topic(Player player, String npc) {
        return switch (sign(player, npc)) {
            case READY -> "我回來了。";
            case NEW -> "有什麼要幫忙的嗎？";
            case SHOP -> "我想看看你賣什麼。";
            case TALK, NONE -> "聊聊。";
        };
    }
}
