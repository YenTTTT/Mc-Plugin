package com.customrpg.races.people;

import com.customrpg.managers.WeaponManager.WeaponCategory;
import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Function;

/** A bit of everything, and arguing about it. */
final class HumanSkills extends RaceRuntime {
    /** Whose shield is still to come. */
    private final Set<UUID> watched = new HashSet<>();

    HumanSkills(TalentRuntimes hub) {
        super(hub, "human");
        trait().value("bonus", 0, .6).value("pause", 1, 30);
        active("human_resolve", this::resolve).value("seconds", 1, 30).value("bonus", 0, .6).value("mana", 0, 100).value("below", .05, .9).value("shield", 0, .3);
        active("human_quarrel", this::quarrel).value("range", 4, 20).value("weaken", 0, .3).value("speechless", .2, 1.5);
        active("human_ranks", this::ranks).value("seconds", 4, 20).value("guard", 0, .25).value("bonus", 0, .4).value("pause", 1, 8);
    }
    @Override protected Timeline scene(String skill) { return HumanVfx.scene(skill); }
    @Override protected void onCancel(Player player) { super.onCancel(player); UUID id = player.getUniqueId(); last.remove(id); swings.remove(id); rested.remove(id); }
    @Override protected void onClear() { super.onClear(); last.clear(); swings.clear(); rested.clear(); }

    // ---- the trait

    /** An ordinary hit that is under way, and the weapon it is made with. */
    private record Swing(UUID target, WeaponCategory weapon, boolean fresh) {}
    private final Map<UUID, Swing> swings = new HashMap<>();
    /** The kind of weapon that struck last, and when the next change counts. */
    private final Map<UUID, WeaponCategory> last = new HashMap<>();
    private final Map<UUID, Long> rested = new HashMap<>();
    /** What kind of weapon a player holds. A test puts one into the hand here. */
    Function<Player, WeaponCategory> hand = this::held;

    private WeaponCategory held(Player player) {
        ItemStack item = player.getInventory() == null ? null : player.getInventory().getItemInMainHand();
        if (item == null || item.getType().isAir()) return WeaponCategory.UNKNOWN;
        var weapons = plugin.getWeaponManager(); var known = weapons == null ? null : weapons.weapon(item);
        return known == null ? WeaponCategory.detectFromMaterial(item.getType(), false) : known.getCategory();
    }
    @Override public double factor(Player source, LivingEntity target, boolean melee) {
        double factor = super.factor(source, target, melee); Talent trait = trait(source); UUID id = source.getUniqueId();
        WeaponCategory weapon = trait == null ? WeaponCategory.UNKNOWN : hand.apply(source), before = last.get(id);
        if (weapon == WeaponCategory.UNKNOWN) { swings.remove(id); return factor; }
        boolean fresh = before != null && before != weapon && now() >= rested.getOrDefault(id, 0L);
        swings.put(id, new Swing(target.getUniqueId(), weapon, fresh));
        return fresh ? factor * (1 + trait.value("bonus", 1)) : factor;
    }
    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        super.basicHit(source, target, damage);
        UUID id = source.getUniqueId(); Swing swing = swings.get(id); Talent trait = trait(source);
        if (swing == null || trait == null || !swing.target.equals(target.getUniqueId())) return;
        swings.remove(id); WeaponCategory before = last.put(id, swing.weapon);
        if (!swing.fresh || before == null) return;
        rested.put(id, now() + (long) (trait.value("pause", 1) * 20));
        Cast cast = trigger(source, trait); Anchor anchor = follow(cast, source, 0); anchor.turn(v(Targeting.flat(source)));
        show(cast, new HumanVfx.Changed(anchor, before, swing.weapon));
    }

    // ---- the banner

    private boolean resolve(Cast cast) {
        Player human = cast.source; Boon boon = lend(cast);
        boon.melee = boon.shots = 1 + cast.value("bonus"); watched.add(human.getUniqueId()); boon.end = () -> watched.remove(human.getUniqueId());
        mana(human, cast.value("mana"));
        show(cast, new HumanVfx.Planted());
        show(cast, new HumanVfx.Banner(boon.anchor, cast.ticks("seconds")));
        return true;
    }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) {
        Boon boon = boon(victim, "human_resolve");
        if (boon == null || victim.getHealth() >= victim.getMaxHealth() * boon.cast.value("below") || !watched.remove(victim.getUniqueId())) return;
        shield(boon.cast, victim, boon.cast.value("shield"), (int) Math.max(60, boon.until - now()));
        show(boon.cast, new HumanVfx.Crest(boon.anchor));
    }

    // ---- the quarrel

    static final int ROUNDS = 3;
    /** He talks for this long, a little shorter or longer each time so that nobody can answer without listening; then he waits for an answer. */
    private static final int TALK = 14, HUMOUR = 5, GAP = 13;
    /** A press this soon after he began to talk was meant for the gap before. It counts for nothing. */
    private static final int GRACE = 5;
    private static final int LONGEST = ROUNDS * (TALK + HUMOUR + GAP + HumanVfx.Retort.FLY + 2) + 20;

    private static final class Quarrel {
        final Cast cast; final LivingEntity foe; final Boon boon; final boolean stubborn;
        Anchor his, mine; boolean gap; int round, won, turn; long since;
        Quarrel(Cast cast, LivingEntity foe, Boon boon, boolean stubborn) { this.cast = cast; this.foe = foe; this.boon = boon; this.stubborn = stubborn; }
        void hush() { if (his != null) his.end(); if (mine != null) mine.end(); }
    }
    private final Map<UUID, Quarrel> quarrels = new HashMap<>();

    private boolean quarrel(Cast cast) {
        if (peaceful(cast)) return false;
        Player human = cast.source; LivingEntity foe = targeting.aim(human, cast.value("range"));
        if (foe == null) return noTarget(human);
        Quarrel quarrel = new Quarrel(cast, foe, lend(cast, LONGEST), controls.boss(foe) || foe instanceof Player);
        quarrels.put(human.getUniqueId(), quarrel); quarrel.boon.end = () -> { quarrels.remove(human.getUniqueId(), quarrel); quarrel.hush(); };
        if (foe instanceof Mob mob) mob.setTarget(human);
        every(cast, 1, 1, LONGEST, i -> listen(quarrel));
        again(cast, LONGEST, () -> answer(quarrel));
        talk(quarrel);
        return true;
    }
    /** Both keep facing each other for as long as they talk. */
    private void listen(Quarrel quarrel) {
        Player human = quarrel.cast.source;
        if (quarrel.foe.isDead() || !quarrel.foe.isValid() || !quarrel.foe.getWorld().equals(human.getWorld()) || quarrel.foe.getLocation().distance(human.getLocation()) > quarrel.cast.value("range") + 6) { end(quarrel.boon); return; }
        quarrel.his.turn(v(facing(quarrel))); if (quarrel.mine != null) quarrel.mine.turn(v(Targeting.flat(human)));
    }
    private static Vector facing(Quarrel quarrel) {
        Vector way = quarrel.cast.source.getLocation().toVector().subtract(quarrel.foe.getLocation().toVector()).setY(0);
        return way.lengthSquared() < 1e-4 ? Targeting.flat(quarrel.cast.source).multiply(-1) : way;
    }
    private static double size(Quarrel quarrel) { return HumanVfx.size(quarrel.cast.source.getLocation().distance(quarrel.foe.getLocation())); }
    /** Something above his head, turned to the one he talks to. */
    private Anchor above(Quarrel quarrel, Function<Anchor, VfxRuntime.Effect> effect) {
        Anchor anchor = follow(quarrel.cast, quarrel.foe, 0).turn(v(facing(quarrel)));
        show(quarrel.cast, quarrel.foe.getLocation(), facing(quarrel), effect.apply(anchor));
        return anchor;
    }
    private void occupy(Quarrel quarrel, int ticks) {
        controls.slow(quarrel.cast.source, quarrel.foe, .5, ticks);
        if (quarrel.stubborn) controls.weaken(quarrel.cast.source, quarrel.foe, quarrel.cast.value("weaken"), ticks);
    }
    private void talk(Quarrel quarrel) {
        if (quarrel.round++ == ROUNDS) { end(quarrel.boon); return; }
        int turn = ++quarrel.turn, ticks = TALK + (int) (VfxShapes.noise(quarrel.cast.seed, quarrel.round) * HUMOUR);
        quarrel.gap = false; quarrel.since = now(); quarrel.hush(); occupy(quarrel, ticks + GAP + 8);
        quarrel.his = above(quarrel, anchor -> new HumanVfx.Rant(anchor, ticks, quarrel.foe.getHeight(), size(quarrel)));
        later(quarrel.cast, ticks, () -> { if (quarrel.turn == turn) pause(quarrel); });
    }
    private void pause(Quarrel quarrel) {
        int turn = ++quarrel.turn; quarrel.gap = true; quarrel.hush();
        quarrel.his = above(quarrel, anchor -> new HumanVfx.Asks(anchor, GAP, quarrel.foe.getHeight(), size(quarrel)));
        quarrel.mine = follow(quarrel.cast, quarrel.cast.source, 0).turn(v(Targeting.flat(quarrel.cast.source)));
        show(quarrel.cast, new HumanVfx.Turn(quarrel.mine, GAP));
        later(quarrel.cast, GAP, () -> { if (quarrel.turn == turn) talk(quarrel); });
    }
    private void answer(Quarrel quarrel) {
        Cast cast = quarrel.cast;
        if (!quarrel.gap) {
            if (now() - quarrel.since < GRACE) { again(cast, LONGEST, () -> answer(quarrel)); return; }
            quarrel.hush(); LivingEntity foe = quarrel.foe;
            show(cast, foe.getLocation(), facing(quarrel), new HumanVfx.LastWord(foe.getHeight(), size(quarrel)));
            end(quarrel.boon); return;
        }
        quarrel.gap = false; quarrel.since = now(); quarrel.turn++; quarrel.won++; boolean last = quarrel.won == ROUNDS;
        Anchor his = follow(cast, quarrel.foe, 0); quarrel.mine.end(); Location here = cast.source.getLocation();
        show(cast, here, Targeting.flat(cast.source), new HumanVfx.Retort(his, v(here), v(Targeting.flat(cast.source)), quarrel.won, quarrel.foe.getHeight()));
        later(cast, HumanVfx.Retort.FLY, () -> {
            quarrel.his.end(); hit(cast, quarrel.foe, cast.power() / ROUNDS);
            if (!last || quarrel.foe.isDead()) return;
            int ticks = cast.ticks("speechless"); controls.stun(cast.source, quarrel.foe, ticks);
            show(cast, quarrel.foe.getLocation(), facing(quarrel), new HumanVfx.Speechless(ticks, quarrel.foe.getHeight(), size(quarrel)));
            end(quarrel.boon);
        });
        if (last) return;
        later(cast, HumanVfx.Retort.FLY + 2, () -> talk(quarrel));
        again(cast, LONGEST, () -> answer(quarrel));
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        super.mitigate(event, victim, attacker, baseline);
        if (attacker != null && !quarrels.isEmpty() && !lingering(event, attacker) && quarrels.values().stream().anyMatch(quarrel -> !quarrel.stubborn && quarrel.foe.getUniqueId().equals(attacker.getUniqueId()))) avert(event);
    }

    // ---- the ranks

    /** What one order is worth, as a share of the whole: spears, shields and spears again make it full. */
    private static final double THRUST = .35, BASH = .3;
    static final double SPEARS = 5, SHIELDS = 3.2;
    private static final int READY = 10;

    private boolean ranks(Cast cast) {
        Player human = cast.source; Boon boon = lend(cast); boon.turns = false; boon.anchor.turn(v(Targeting.flat(human)));
        boon.taken = 1 - cast.value("guard");
        show(cast, new HumanVfx.Ranks(boon.anchor, cast.ticks("seconds")));
        every(cast, 1, 1, cast.ticks("seconds"), i -> wheel(boon));
        later(cast, READY, () -> again(cast, (int) (boon.until - now()), () -> order(boon)));
        return true;
    }
    /** They keep their places when he only glances about, and come round when he turns. */
    private void wheel(Boon boon) {
        VfxMath.V look = v(Targeting.flat(boon.cast.source)), front = boon.anchor.direction();
        double angle = Math.atan2(front.z() * look.x() - front.x() * look.z(), front.dot(look));
        boon.anchor.turn(VfxMath.rotate(front, VfxMath.V.UP, angle * .25));
    }
    private void order(Boon boon) {
        Cast cast = boon.cast; Player human = cast.source; boolean spears = ++boon.anchor.phase % 2 == 1;
        boon.taken = spears ? 1 : 1 - cast.value("guard"); boon.melee = boon.shots = spears ? 1 + cast.value("bonus") : 1;
        later(cast, HumanVfx.Ranks.STRIKE, () -> {
            Location at = human.getLocation();
            if (spears) { hitAll(cast, targeting.cone(human, human.getEyeLocation(), Targeting.flat(human), SPEARS, 70), cast.power() * THRUST); return; }
            for (LivingEntity target : hitAll(cast, targeting.around(human, at, SHIELDS, 2.5), cast.power() * BASH)) shove(cast, target, at, .75, .25);
        });
        later(cast, cast.ticks("pause"), () -> { int left = (int) (boon.until - now()); if (left >= 20) again(cast, left, () -> order(boon)); });
    }
}
