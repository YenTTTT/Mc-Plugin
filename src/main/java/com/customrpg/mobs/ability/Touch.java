package com.customrpg.mobs.ability;

import com.customrpg.mobs.combat.MonsterCombat;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.entity.*;

import java.util.Locale;

import static com.customrpg.vfx.VfxShapes.*;

/**
 * What a blow leaves on somebody. Fire and poison take a part of the ability's own damage and deal it afterwards, so
 * the number in the data file stays the whole truth.
 */
public enum Touch {
    NONE(0, 0, "iron_block", "", ParticleKind.CRIT, 0xFFFFFF, ""),
    FIRE(.35, 60, "fire", "magma_block", ParticleKind.FLAME, 0xFF9A2E, "item.firecharge.use"),
    FROST(0, 0, "packed_ice", "ice", ParticleKind.SNOWFLAKE, 0xBFE4FF, "block.glass.break"),
    POISON(.45, 80, "slime_block", "slime_block", ParticleKind.SPELL, 0x7BC043, "block.slime_block.break"),
    SHADOW(0, 0, "black_stained_glass", "sculk", ParticleKind.SMOKE, 0x2A1E3C, "entity.wither.shoot"),
    SHOCK(0, 0, "yellow_stained_glass", "yellow_stained_glass", ParticleKind.ELECTRIC, 0xFFF27A, "entity.lightning_bolt.impact");

    /** The share of the damage that comes later, and over how many ticks. */
    final double later;
    final int ticks;
    private final Look look;
    private final String ground;
    private final ParticleKind mote;
    private final int color;
    private final String sound;
    Touch(double later, int ticks, String block, String ground, ParticleKind mote, int color, String sound) {
        this.later = later; this.ticks = ticks; look = Look.block(block); this.ground = ground; this.mote = mote; this.color = color; this.sound = sound;
    }
    String word() { return name().toLowerCase(Locale.ROOT); }
    static Touch of(String word) { return valueOf(word.toUpperCase(Locale.ROOT)); }
    /** What covers the ground where it lies, or pours out of a mouth. */
    Look matter(Palette palette) { return ground.isEmpty() ? palette.glass() : Look.block(ground); }

    /** Damage over time that replaces what is left of the last one. */
    void linger(MonsterCombat combat, LivingEntity source, Player victim, double k) {
        if (this == FIRE) combat.burn(source, victim, k, ticks);
        else combat.wound(source, victim, word(), k, ticks);
    }
    /** @param first the first time this use of the ability strikes this player */
    void impair(MonsterCombat combat, LivingEntity source, Player victim, boolean first) {
        switch (this) {
            case FROST -> combat.slow(victim, .35, 50);
            case SHADOW -> combat.weaken(victim, .2, 60);
            case SHOCK -> { if (first) combat.shove(victim, source.getLocation(), .55, .32); }
            default -> {}
        }
    }
    /** 1 slot. A piece of the element that grows out of something: a flame, an ice shard, a bubble, a wisp. */
    void adorn(Canvas canvas, int slot, V at, double size, double turn) {
        if (this == NONE || size < .04) return;
        switch (this) {
            case FIRE -> canvas.model(slot, look, at.add(new V(0, size / 2, 0)), size, Quat.axis(V.UP, turn));
            case FROST -> column(canvas, slot, look, at, new V(Math.sin(turn) * .35, 1, Math.cos(turn) * .35), size * 1.3, size * .32, turn);
            case SHOCK -> canvas.model(slot, look, at.add(new V(0, size * .6, 0)), new V(size * .1, size * 1.3, size * .1), Quat.axis(new V(Math.cos(turn * 7), 0, Math.sin(turn * 5)), .7));
            default -> canvas.model(slot, look, at.add(new V(0, size * .4, 0)), size * .7, Quat.axis(new V(1, 1, 0), turn));
        }
    }
    /** The same, but without an element a splinter in the colour of the monster. */
    void rise(Canvas canvas, int slot, Palette palette, V at, double size, double turn) {
        if (this != NONE) adorn(canvas, slot, at, size, turn);
        else if (size > .04) canvas.model(slot, palette.bright(), at, size * .4, Quat.axis(new V(1, 1, 0), turn));
    }
    void mote(Canvas canvas, V at, V direction, double speed) {
        if (this != NONE) canvas.point(Layer.BODY, new Paint(mote, color, color, 1, direction, speed), at);
    }
    void sound(Canvas canvas, float volume, float pitch) {
        if (!sound.isEmpty()) canvas.sound(Layer.BODY, sound, volume, pitch);
    }
}
