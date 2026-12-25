package com.customrpg.talents.series.blood;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/** The whip, the thread between two bodies, boiling blood, and the debt behind the scales. Pools and prices are the business of {@link BloodSeries}. */
abstract class BloodArts extends SeriesRuntime {
    /** How many beats a thread has, and how long it may be out of sight before it tears. */
    static final int BEATS = 4, BEAT = 10, UNSEEN = 5;
    /** A pool this near to a friend pays for the caster. */
    static final double TAP = 4;
    /** Boiling takes its price twice a second and scalds at most this often. The power of a whole boil is this many hits. */
    static final int SIMMER = 10, SCALD = 10, SCALDS = 16, EVERY = 3;
    /** The debt behind the scales is taken twice a second. */
    static final int SEEP = 10;

    private record Turning(Cast cast, Anchor anchor) {}
    private static final class Boil {
        final Cast cast; final Anchor anchor; final long born, until; long next; int hits;
        Boil(Cast cast, Anchor anchor, long born, long until) { this.cast = cast; this.anchor = anchor; this.born = born; this.until = until; }
    }
    /** Damage that waits, as a share of maximum health. */
    private static final class Clot {
        final Cast cast; final Anchor anchor; double share; long until, next;
        Clot(Cast cast, Anchor anchor, long next) { this.cast = cast; this.anchor = anchor; this.next = next; }
    }
    /** Anchors on the caster that also turn with them. */
    private final List<Turning> turning = new ArrayList<>();
    private final Map<UUID, Boil> boils = new HashMap<>();
    private final Map<UUID, Clot> clots = new HashMap<>();
    /** Taken off a blow that has not arrived yet. */
    private final Map<EntityDamageEvent, Double> waiting = new WeakHashMap<>();

    BloodArts(TalentRuntimes hub) {
        super(hub, TalentBranch.BLOOD);
        active("blood_whip", this::whip).value("cost", 0, .1).value("near", .2, 1);
        active("blood_feed", this::feed).value("range", 8, 20).value("snap", 10, 24).value("cost", 0, .2).value("heal", 0, .2).value("drink", 0, .1);
        active("blood_boil", this::boil).value("duration", 4, 14).value("drain", 0, .05).value("speed", 0, .3).value("stop", .1, .5);
        passive("blood_scale_clot").value("wait", 0, .6).value("seconds", 2, 10);
    }

    abstract double pay(Player source, double cost);
    /** Health spent that may come back outside the healing allowance. */
    abstract void owe(Player source, double share);
    abstract boolean strike(Cast cast, LivingEntity target, double k);
    abstract void spill(Cast cast, LivingEntity target);
    /** Lets a player drink one of the caster's pools near a place. False when there is none. */
    abstract boolean tap(Player source, Player drinker, double radius);

    final Anchor worn(Cast cast) {
        Anchor anchor = BloodSeries.facing(follow(cast, cast.source, 0), cast.source);
        turning.add(new Turning(cast, anchor));
        return anchor;
    }

    // ---- 血鞭

    private boolean whip(Cast cast) {
        double force = pay(cast.source, cast.value("cost"));
        BloodArtsVfx.Swing swing = new BloodArtsVfx.Swing();
        Anchor body = worn(cast);
        lash(cast, swing, body, cast.power() * force / 3, new LivingEntity[]{targeting.aim(cast.source, BloodArtsVfx.Whip.RANGE)});
        show(cast, new BloodArtsVfx.Whip(body, swing));
        return true;
    }
    /** One stroke. Everybody is struck at the moment the whip is drawn passing them, once a stroke. */
    private void lash(Cast cast, BloodArtsVfx.Swing swing, Anchor body, double k, LivingEntity[] main) {
        Player source = cast.source;
        int lash = ++swing.lash;
        Vector look = source.getEyeLocation().getDirection();
        double tilt = Math.clamp(look.getY(), -.5, .5);
        Vector way = Targeting.flat(source).multiply(Math.sqrt(1 - tilt * tilt)).setY(tilt);
        swing.way = v(way);
        Set<UUID> met = new HashSet<>();
        boolean[] spilled = {false};
        every(cast, 1, 1, BloodArtsVfx.Whip.DONE + 1, t -> {
            Location feet = source.getLocation(), hand = feet.clone().add(0, 1, 0);
            double range = BloodArtsVfx.Whip.RANGE;
            List<LivingEntity> near = lash < 3 ? targeting.around(source, feet, range, 4.5) : targeting.along(source, hand, way, targeting.reach(hand, way, range), .6);
            for (LivingEntity target : near) {
                if (met.contains(target.getUniqueId()) || !BloodArtsVfx.Whip.passes(lash, t, v(way), v(Targeting.chest(target)).sub(v(hand)), target.getWidth(), target.getHeight())) continue;
                met.add(target.getUniqueId());
                boolean far = far(feet, target);
                if (main[0] == null) main[0] = target;
                if (!strike(cast, target, k * (far ? 1 : cast.value("near")) * (target.equals(main[0]) ? 1 : SECONDARY))) continue;
                swing.splashes.add(new BloodArtsVfx.Splash(v(Targeting.chest(target)), far));
                if (far && !spilled[0]) { spilled[0] = true; spill(cast, target); }
            }
        });
        int open = lash < 3 ? BloodArtsVfx.Whip.WINDOW : 0;
        if (open > 0) later(cast, BloodArtsVfx.Whip.READY, () -> again(cast, open, () -> lash(cast, swing, body, k, main)));
        later(cast, open > 0 ? BloodArtsVfx.Whip.READY + open : BloodArtsVfx.Whip.DONE + 6, () -> { if (swing.lash == lash) body.end(); });
    }
    /** Whether the last third of the whip reaches this body. */
    private static boolean far(Location feet, LivingEntity target) {
        Location at = target.getLocation();
        return Math.hypot(at.getX() - feet.getX(), at.getZ() - feet.getZ()) + target.getWidth() / 2 >= BloodArtsVfx.Whip.RANGE * 2 / 3;
    }

    // ---- 輸血

    private boolean feed(Cast cast) {
        Player source = cast.source, friend = targeting.aimAlly(source, cast.value("range"));
        boolean give = friend != source && BloodSeries.missing(friend) > .01;
        LivingEntity target = give ? friend : targeting.aim(source, cast.value("range"));
        if (target == null) return friend == source ? noTarget(source) : refuse(source, "他一滴血都不缺。");
        BloodArtsVfx.Vein vein = new BloodArtsVfx.Vein(give, target.getWidth(), target.getHeight());
        Anchor body = worn(cast), other = follow(cast, target, 0);
        show(cast, new BloodArtsVfx.Thread(body, other, vein));
        int[] unseen = {0};
        every(cast, 1, 1, BEATS * BEAT, i -> {
            boolean gone = target.isDead() || !target.isValid() || !target.getWorld().equals(source.getWorld());
            if (!gone) unseen[0] = targeting.clear(source.getEyeLocation(), Targeting.chest(target)) ? 0 : unseen[0] + 1;
            if (gone || unseen[0] > UNSEEN || target.getLocation().distance(source.getLocation()) > cast.value("snap")) {
                vein.torn = true; body.end(); cast.stop();
                return;
            }
            if (i % BEAT != BEAT - 1) return;
            vein.beats++;
            if (give && BloodSeries.missing(friend) < .001) {
                // Whole again: nobody bleeds for that.
                body.end(); cast.stop();
                return;
            }
            if (give) {
                // A pool beside the friend is drunk instead of the caster's own blood.
                double force = tap(source, friend, TAP) ? 1 : pay(source, cast.value("cost") / BEATS);
                heal(cast, friend, cast.value("heal") * force / BEATS);
            } else if (strike(cast, target, cast.power() / BEATS)) {
                heal(cast, source, cast.value("drink") / BEATS);
                if (vein.beats == BEATS) spill(cast, target);
            }
            if (vein.beats == BEATS) body.end();
        });
        return true;
    }

    // ---- 沸血

    private boolean boil(Cast cast) {
        Player source = cast.source;
        if (BloodSeries.left(source) < cast.value("stop") + .02) return refuse(source, "血太少了，煮不開。");
        Boil old = boils.get(source.getUniqueId());
        if (old != null) cool(old);
        int ticks = cast.ticks("duration");
        Boil boil = new Boil(cast, worn(cast), now(), now() + ticks);
        boils.put(source.getUniqueId(), boil);
        show(cast, new BloodArtsVfx.Steam(boil.anchor, ticks));
        quicken(boil);
        // Not at once, so that a nervous second press does not put it out again.
        later(cast, 6, () -> again(cast, ticks - 6, () -> cool(boil)));
        every(cast, SIMMER, SIMMER, ticks / SIMMER, i -> {
            // The cooldown only begins when it goes off: until then it is pushed ahead.
            hasten(source, cast.skill, -SIMMER / 20.0);
            double price = cast.value("drain") * SIMMER / 20;
            if (now() >= boil.until || BloodSeries.left(source) - price < cast.value("stop") || !bleed(source, price)) { cool(boil); return; }
            owe(source, price);
            quicken(boil);
        });
        return true;
    }
    private void quicken(Boil boil) { speed(boil.cast, boil.cast.source, boil.cast.value("speed"), SIMMER + 2); }
    private void cool(Boil boil) {
        if (!boils.remove(boil.cast.source.getUniqueId(), boil)) return;
        close(boil.cast); boil.anchor.end();
        hub.physique().giveBack(boil.cast.source, boil.cast.skill);
        boil.cast.stop();
    }
    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        Boil boil = boils.get(source.getUniqueId());
        if (boil == null || boil.next > now()) return;
        boil.next = now() + SCALD;
        if (!strike(boil.cast, target, boil.cast.power() / SCALDS)) return;
        boolean third = ++boil.hits % EVERY == 0;
        boil.anchor.phase++;
        show(boil.cast, Targeting.chest(target), Targeting.flat(source), new BloodArtsVfx.Scald(third));
        if (third) spill(boil.cast, target);
    }

    // ---- 凝血

    /** Part of a blow that would cost health is held back. It only becomes a debt once the blow has really arrived. */
    final void withhold(EntityDamageEvent event, Player victim) {
        double before = event.getFinalDamage();
        if (before <= 0) return;
        TalentMitigation.reduce(event, passive(victim, "blood_scale_clot", "wait", 0));
        waiting.put(event, before - event.getFinalDamage());
    }
    @Override public void share(EntityDamageEvent event, Player victim, LivingEntity attacker) {
        Double held = waiting.remove(event);
        if (held == null || held <= 0 || event.isCancelled() || event.getFinalDamage() >= victim.getHealth()) return;
        Clot clot = clots.get(victim.getUniqueId());
        if (clot == null) {
            Cast cast = proc(victim, "blood_scale_clot");
            clot = new Clot(cast, worn(cast), now() + SEEP);
            clots.put(victim.getUniqueId(), clot);
            show(cast, victim.getLocation(), Targeting.flat(victim), new BloodArtsVfx.Scab(clot.anchor), VisualStage.SKILL);
        }
        clot.share += held / victim.getMaxHealth(); clot.anchor.value = clot.share; clot.anchor.phase++;
        clot.until = now() + clot.cast.ticks("seconds");
    }
    /** The debt drips away evenly until its time is over. What would kill is let off. */
    private void seep(Clot clot) {
        if (clot.next > now()) return;
        clot.next = now() + SEEP;
        double part = clot.share / Math.max(1, (clot.until - now()) / (double) SEEP + 1);
        bleed(clot.cast.source, part);
        clot.share -= part; clot.anchor.value = clot.share;
        if (clot.share < 1e-6 || clot.until <= now()) settled(clot);
    }
    private void settled(Clot clot) { clots.remove(clot.cast.source.getUniqueId(), clot); clot.anchor.end(); }
    final boolean clotted(Player player) { return clots.containsKey(player.getUniqueId()); }
    /** What was still waiting is gone. Returns how much that was, as a share of maximum health. */
    final double wash(Player player) {
        Clot clot = clots.get(player.getUniqueId());
        if (clot == null) return 0;
        clot.anchor.value = -1;
        settled(clot);
        return clot.share;
    }

    // ---- the state of all this

    final void tell(Player player, StringJoiner line) {
        Boil boil = boils.get(player.getUniqueId()); Clot clot = clots.get(player.getUniqueId());
        if (boil != null) line.add("§c沸騰 " + (Math.max(0, boil.until - now()) + 19) / 20);
        if (clot != null) line.add("§4凝血 " + Math.max(1, Math.round(clot.share * 100)) + "%");
    }
    @Override protected void onTick(long now) {
        turning.removeIf(one -> one.anchor.ended() || !alive(one.cast));
        for (Turning one : turning) BloodSeries.facing(one.anchor, one.cast.source);
        // Whoever walks into a town and out again does not go on burning.
        boils.values().removeIf(boil -> { if (alive(boil.cast)) return false; boil.cast.stop(); boil.anchor.end(); hub.physique().giveBack(boil.cast.source, boil.cast.skill); return true; });
        clots.values().removeIf(clot -> !alive(clot.cast));
        for (Clot clot : List.copyOf(clots.values())) seep(clot);
    }
    @Override protected void onCancel(Player player) {
        UUID id = player.getUniqueId();
        turning.removeIf(one -> one.cast.source.getUniqueId().equals(id));
        boils.remove(id); clots.remove(id);
    }
    @Override protected void onClear() { turning.clear(); boils.clear(); clots.clear(); waiting.clear(); }
}
