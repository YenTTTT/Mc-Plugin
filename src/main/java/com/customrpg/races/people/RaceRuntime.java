package com.customrpg.races.people;

import com.customrpg.managers.MobManager;
import com.customrpg.races.RaceData;
import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;

import java.util.*;
import java.util.function.Consumer;

/**
 * The common body of the peoples: a trait that is always there, and the skills on key 5. Most skills lend their user something
 * for some seconds, a {@link Boon}. Numbers and texts are in config/races.yml. Unlike talents they also work in towns, because
 * wings are for showing off; nobody can be hurt there.
 */
public abstract class RaceRuntime extends SeriesRuntime {
    /** The trait of a people is declared and checked under the name of the people with this behind it. */
    public static final String TRAIT = "_trait";

    /** One use that still lasts. Factors are 1 when the skill does not touch them. */
    protected static final class Boon {
        public final Cast cast; public final long until;
        /** Stays with the player and looks where he looks, unless he may not turn it. */
        public final Anchor anchor; public boolean turns = true;
        /** Multiply ordinary hits in melee, ordinary shots, and the damage taken. */
        public double melee = 1, shots = 1, taken = 1;
        /** The first blow is multiplied with this as well, then it is gone; whoever got it is told to the other. */
        public double ambush = 1; public Consumer<LivingEntity> landed = target -> {};
        /** Gives back what else was lent, however it ends. */
        public Runnable end = () -> {};
        private UUID struck;
        private Boon(Cast cast, long until, Anchor anchor) { this.cast = cast; this.until = until; this.anchor = anchor; }
    }
    private final Map<UUID, Map<String, Boon>> boons = new HashMap<>();
    private final String trait;

    protected RaceRuntime(TalentRuntimes hub, String people) { super(hub, "race_" + people); trait = people + TRAIT; }
    @Override public final boolean inTowns() { return true; }

    /** A demonstration of a skill or of the trait, played by a stone hero. Null when there is nothing to see. */
    protected abstract Timeline scene(String skill);
    @Override public final Preview preview(String skill, long seed) { Timeline scene = scene(skill); return scene == null ? null : new Preview(scene, Stand.AHEAD); }

    // ---- the trait

    /** Declares the trait with the numbers it reads. */
    protected final Spec trait() { return passive(trait); }
    /** The trait as the file of this player's race has it, or null for everybody else. Every hook that belongs to it asks this first. */
    protected final Talent trait(Player player) {
        var races = plugin.getRaceManager(); RaceData race = races == null ? null : races.getPlayerRaceData(player);
        return race == null || race.getTrait() == null || !race.getTrait().id().equals(trait) ? null : race.getTrait();
    }
    /** Everybody who has this trait and is alive, for traits that watch their bearer in {@link #onTick}. */
    protected final List<Player> bearers() {
        List<Player> found = new ArrayList<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) if (trait(player) != null && targeting.fighting(player)) found.add(player);
        return found;
    }

    // ---- what lasts

    /** Lends something for as long as the file says under "seconds". Using the same skill again replaces it. */
    protected final Boon lend(Cast cast) { return lend(cast, cast.ticks("seconds")); }
    protected final Boon lend(Cast cast, int ticks) {
        Boon old = boon(cast.source, cast.skill), made = new Boon(cast, now() + ticks, follow(cast, cast.source, 0));
        if (old != null) end(old);
        boons.computeIfAbsent(cast.source.getUniqueId(), id -> new LinkedHashMap<>()).put(cast.skill, made);
        return made;
    }
    /** What a skill still lends this player, or null. */
    protected final Boon boon(Player player, String skill) { return boons.getOrDefault(player.getUniqueId(), Map.of()).get(skill); }
    private List<Boon> boons(Player player) { return List.copyOf(boons.getOrDefault(player.getUniqueId(), Map.of()).values()); }
    /** Ends it before its time, together with its cast. */
    protected final void end(Boon boon) {
        Map<String, Boon> own = boons.get(boon.cast.source.getUniqueId());
        if (own == null || !own.remove(boon.cast.skill, boon)) return;
        if (own.isEmpty()) boons.remove(boon.cast.source.getUniqueId());
        boon.anchor.end(); boon.cast.stop(); boon.end.run();
    }
    /** Seconds a skill still lasts, for the skill bar. */
    public long lasts(Player player, String skill) { Boon boon = boon(player, skill); return boon == null ? 0 : (Math.max(0, boon.until - now()) + 19) / 20; }
    /** The health a target has left, 0 to 1. */
    protected static double left(LivingEntity target) {
        double most = MobManager.hasVirtualHP(target) ? MobManager.getVirtualMaxHP(target) : target.getMaxHealth();
        return MobManager.getVirtualCurrentHP(target) / Math.max(.01, most);
    }
    /** Brings a racial skill back sooner by a share of its cooldown. */
    protected final void refund(Player player, Talent skill, double share) { if (plugin.getRacialSkillManager() != null) plugin.getRacialSkillManager().hasten(player, skill, share); }
    /** True in a town, and the player is told so: for skills that need somebody to hurt. */
    protected final boolean peaceful(Cast cast) { return !hub.usable(cast.source) && !refuse(cast.source, "城鎮裡不打架。"); }

    /** A class that overrides one of these three also calls the one here. */
    @Override protected void onTick(long now) {
        if (boons.isEmpty()) return;
        for (Map<String, Boon> own : List.copyOf(boons.values())) for (Boon boon : List.copyOf(own.values())) {
            if (boon.until <= now || !alive(boon.cast)) end(boon); else if (boon.turns) boon.anchor.turn(v(Targeting.flat(boon.cast.source)));
        }
    }
    @Override protected void onCancel(Player player) { boons(player).forEach(this::end); }
    @Override protected void onClear() { for (Map<String, Boon> own : List.copyOf(boons.values())) List.copyOf(own.values()).forEach(this::end); }

    // ---- what changes in a fight; a class that overrides one of these also asks the one here

    /**
     * What an ordinary hit of this player on this enemy is multiplied with, before the balance limits it. It may be asked twice for one
     * blow, for example when a shield is in the way: decide it here, use it up in {@link #basicHit}, which comes a tick after the blow has landed.
     */
    public double factor(Player source, LivingEntity target, boolean melee) {
        double factor = 1;
        for (Boon boon : boons(source)) {
            boon.struck = melee && boon.ambush > 1 ? target.getUniqueId() : null;
            factor *= (melee ? boon.melee : boon.shots) * (boon.struck == null ? 1 : boon.ambush);
        }
        return factor;
    }
    /** What the damage of this player's skills on this enemy is multiplied with, whether they come from the tree, a weapon or his people. */
    public double skillFactor(Player source, LivingEntity target) { return 1; }
    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        for (Boon boon : boons(source)) if (target.getUniqueId().equals(boon.struck)) { boon.struck = null; boon.ambush = 1; boon.landed.accept(target); }
    }
    /** A direct attack is about to hit this player. True when it meets nobody. */
    public boolean dodges(Player victim, Entity attacker) { return false; }
    /** Also called for falling, fire and lava: then there is no attacker. */
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        for (Boon boon : boons(victim)) if (boon.taken < 1) TalentMitigation.reduce(event, 1 - boon.taken); else if (boon.taken > 1) event.setDamage(event.getDamage() * boon.taken);
    }
}
