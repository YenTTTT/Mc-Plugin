package com.customrpg.talents.runtime;

import com.customrpg.talents.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;

import java.util.List;

/**
 * Executes one talent branch. Everything runs on the main thread. Mana, cooldown and "is it carried" are settled
 * before cast() is called; returning false means nothing happened and nothing is charged.
 */
public interface TalentRuntime {
    /** Null for skills that belong to no tree, such as those of races and weapons. */
    TalentBranch branch();
    /** Stands for this runtime in effects, marks and the log. */
    default String name() { return branch().name().toLowerCase(java.util.Locale.ROOT); }
    /** Refuses a tree this runtime cannot execute completely. */
    void validate(TalentTree tree);
    boolean cast(Player player, Talent talent, int rank);
    /** Whether its skills also work in towns. Nobody can be hurt there in any case. */
    default boolean inTowns() { return false; }
    /** The same skill was pressed again while its first use still offers something. Costs nothing. */
    default boolean again(Player player, Talent talent) { return false; }
    /** Whether pressing it again would do something now. Shown on the skill bar. */
    default boolean open(Player player, Talent talent) { return false; }
    /** Once per server tick, after the hub has dispatched the hits and kills of the previous tick. */
    void tick(long now);
    /** Stops everything this player has running: quit, death, teleport, rebinding, reset. */
    void cancel(Player player);
    void clear();

    /** A short status for the skill bar, such as stored charges. Null when there is nothing to show. */
    default String gauge(Player player) { return null; }
    /** The same choreography the skill uses, with invented targets, for /rpgvfx and the image sheets. */
    default Preview preview(String skill, long seed) { return null; }

    /** An ordinary weapon hit that really removed health. Extra hits made here cannot recurse. */
    default void basicHit(Player source, LivingEntity target, double damage) {}
    default void killed(Player source, LivingEntity victim) {}
    /** The player lost health to an enemy. */
    default void hurt(Player victim, LivingEntity attacker, double damage) {}
    /** The player swung an arm, hit or miss. */
    default void swung(Player source) {}
    default void crouched(Player source, boolean down) {}
    /** An arrow or trident left this player's weapon. */
    default void shot(Player source, Projectile projectile) {}
    /** Reduce damage with TalentMitigation.reduce; baseline is the hit before any talent reduced it. */
    default void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {}
    /** A lethal hit. Return true to cancel it; the runtime owns the cooldown of such a rescue. */
    default boolean lastStand(EntityDamageEvent event, Player victim) { return false; }
    /** The final amount is known; move part of it elsewhere if the branch does that. */
    default void share(EntityDamageEvent event, Player victim, LivingEntity attacker) {}
    /** A skill of any kind was used and took effect. */
    default void casted(Player source, Talent talent) {}
    /** Factors a player carries with them: healing given to others, size and length of shields received, pace of swings. */
    default double helping(Player source) { return 1; }
    default double shielding(Player target) { return 1; }
    default double lasting(Player target) { return 1; }
    default double haste(Player player) { return 1; }
    /** How long a skill just used cools down and what it costs, as a share of what its file says. Asked for skills of every branch. */
    default double cooling(Player player, Talent talent) { return 1; }
    default double price(Player player, Talent talent) { return 1; }
    /** What the keys 1 to 4 do while this branch has taken them over. Null leaves them to the player's own skills. */
    default List<Key> keys(Player player) { return null; }
    /** One of these keys was pressed, 0 to 3. */
    default boolean press(Player player, int key) { return false; }
    /** @param left ticks until it can be pressed again */
    record Key(String name, long left) {}
    /** Whether a monster that looks for prey misses this player. */
    default boolean overlooked(LivingEntity monster, Player prey) { return false; }
    /** This entity died, left or was unloaded. */
    default void forget(LivingEntity target) {}

    /** Where a demonstration plays relative to the viewer. */
    enum Stand { FEET, EYES, AHEAD }
    record Preview(com.customrpg.vfx.VfxRuntime.Effect effect, Stand stand) {}
}
