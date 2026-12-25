package com.customrpg.crown.boss;

import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** What a fight needs from the game itself: bodies and a voice. Tests bring their own. */
public interface Cast {
    /** The boss. It has no will of its own, the fight moves it. Null when there is no room. */
    LivingEntity boss(String kind, Location at, int level);
    /** A helper that fights by the rules of its own kind. Null when there is no room. */
    LivingEntity add(String kind, Location at, int level);
    /** An invisible body that only waits to be struck. */
    LivingEntity spot(Location at, double width, double height);
    /** A short line over somebody's head. */
    void bubble(LivingEntity who, Component line, int ticks);
    /** Turns body and head. */
    void turn(LivingEntity who, float yaw);
    /** Takes the light from somebody for a moment. */
    default void darken(Player who, int ticks) {}
}
