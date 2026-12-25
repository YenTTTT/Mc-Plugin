package com.customrpg.crown.boss;

import com.customrpg.mobs.combat.Act;
import com.customrpg.utils.Explain;
import org.bukkit.entity.Player;

/**
 * One thing a boss can do. The choreography belongs to the fight, the numbers to crown/bosses.yml.
 * Times are in ticks here and in seconds in the file.
 */
public final class Attack {
    /** Starts the attack. The boss is busy until the act it returns has ended. */
    public interface Move { Act run(Attack attack, Player target); }
    /**
     * @param k        strength in ordinary hits of the boss
     * @param windup   from the warning to the strike
     * @param cooldown from one start to the next possible one
     * @param rest     breathing pause after it, the time in which players hit back
     * @param weight   how often it is chosen compared with the others
     * @param near     the target must be at least this far away
     * @param far      and at most this far
     * @param from     first phase
     * @param until    last phase
     */
    public record Numbers(double k, int windup, int cooldown, int rest, int weight, double near, double far, int from, int until) {
        public Numbers {
            between("k", k, 0, 5); between("windup", windup / 20.0, .5, 6); between("cooldown", cooldown / 20.0, 0, 120); between("rest", rest / 20.0, .2, 6);
            between("weight", weight, 0, 100); between("near", near, 0, 60); between("far", far, near, 60); between("from", from, 1, 9); between("until", until, from, 9);
        }
        static void between(String name, double value, double least, double most) {
            Explain.within(name, value, least, most);
        }
    }
    public final String id;
    public final double k;
    public final int windup;
    final Numbers numbers;
    final Move move;
    long ready;

    Attack(String id, Numbers numbers, Move move) {
        this.id = id;
        this.numbers = numbers;
        this.move = move;
        k = numbers.k();
        windup = numbers.windup();
    }
    boolean fits(int phase, double distance, long now) {
        return numbers.weight() > 0 && now >= ready && phase >= numbers.from() && phase <= numbers.until() && distance >= numbers.near() && distance <= numbers.far();
    }
    @Override public String toString() { return id; }
}
