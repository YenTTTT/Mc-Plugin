package com.customrpg.mobs.ability;

import com.customrpg.mobs.AbilitySpec;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * One thing monsters can do. It remembers nothing: one use lives in its {@link Cast}, whatever lasts longer in the
 * {@link Actor}.
 */
public abstract class Ability {
    /** What an author writes when nothing speaks against it. */
    public record Usual(double every, double near, double far, int windup, double damage, double below) {
        Usual(double every, double near, double far, int windup, double damage) { this(every, near, far, windup, damage, 1); }
    }
    /** Nobody reads a warning that is shorter than this. */
    private static final int SHORTEST = 10;
    static final Key.Word TOUCH = new Key.Word("touch", Arrays.stream(Touch.values()).map(Touch::word).toList());

    public final String type;
    public final Usual usual;
    public final List<Key> keys;

    Ability(String type, Usual usual, Key... keys) {
        this.type = type;
        this.usual = usual;
        this.keys = List.of(keys);
    }

    /** Acts it out. Everything is scheduled on the cast, which ends it when the monster dies or is stunned. */
    public abstract void use(Cast cast);
    /** How far from the monster it can hurt, hold or help somebody. */
    abstract double reach(AbilitySpec spec);
    /** Blocks somebody in the middle of it has to walk to get out. The wind-up must leave time for that. */
    double escape(AbilitySpec spec) { return 0; }
    /** The monster moves by it, which a root prevents. */
    public boolean moves() { return false; }
    /** It needs to see its target. */
    public boolean sight() { return true; }
    /** Only a few of these may wind up against one player at the same time. */
    public boolean heavy(AbilitySpec spec) { return spec.damage() >= 1; }
    /** Whether it makes sense right now, beyond distance and health. */
    public boolean ready(Actor self, Player target, AbilitySpec spec) { return true; }
    /** It is worth writing down without any damage. */
    boolean harmless(AbilitySpec spec) { return usual.damage == 0; }
    /** The monster leaves the world. What happens from now on cannot rely on it any more. @param beaten somebody killed it */
    public void gone(Actor self, AbilitySpec spec, boolean beaten) {}

    /** The ability as an author would first write it down. */
    public AbilitySpec example() {
        Map<String, Object> needed = new HashMap<>();
        for (Key key : keys) if (key instanceof Key.Kind kind && kind.needed()) needed.put(kind.name(), "faceless_scout");
        return new AbilitySpec(type, usual.every, usual.near, usual.far, usual.windup, usual.damage, usual.below, needed);
    }
    final void validate(AbilitySpec spec) {
        spec.only(keys.stream().map(Key::name).toArray(String[]::new));
        keys.forEach(key -> key.check(spec));
        if (spec.damage() > 0 && usual.damage == 0) throw new IllegalArgumentException(type + " 不會造成傷害，把 damage 拿掉");
        if (spec.damage() == 0 && !harmless(spec)) throw new IllegalArgumentException(type + " 少了 damage，通常是 " + Key.plain(usual.damage));
        if (spec.damage() > 4) throw new IllegalArgumentException(type + " 的 damage 最多 4，現在是 " + Key.plain(spec.damage()));
        int least = spec.damage() > 0 || escape(spec) > 0 ? Math.max(SHORTEST, Cast.notice(escape(spec))) : 0;
        if (spec.windup() < least) throw new IllegalArgumentException(type + " 這麼大的範圍，windup 至少要 " + least + " 才來得及走開，現在是 " + spec.windup());
        if (spec.windup() > 60) throw new IllegalArgumentException(type + " 的 windup 最多 60，現在是 " + spec.windup());
        if (spec.far() > reach(spec) + 1.001) throw new IllegalArgumentException(type + " 的 range 最遠寫到 " + Key.plain(spec.far()) + "，可是這一招只打得到 " + Key.plain(reach(spec)));
        check(spec);
    }
    /** Rules that concern more than one key. */
    void check(AbilitySpec spec) {}
}
