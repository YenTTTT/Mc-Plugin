package com.customrpg.races.people;

import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.util.Vector;

import java.util.*;

/** Luck, food, light fingers. */
final class HalflingSkills extends RaceRuntime {
    /** The coins that have not been spent yet. */
    private final Map<UUID, Anchor> coins = new HashMap<>();
    /** Hits since the last die, and what the next one shows, as soon as it is due. The blow it belongs to is known by whom it met and when. */
    private static final class Luck { int hits, face; UUID target; long at; }
    private final Map<UUID, Luck> lucks = new HashMap<>();
    /** One pot on the fire: what flew into it so far, and when each guest gave something last. */
    private static final class Pot {
        final Boon boon; final Location at; final Anchor anchor; final Map<UUID, Long> gave = new HashMap<>(); int parts; boolean served;
        Pot(Boon boon, Location at) { this.boon = boon; this.at = at; anchor = new Anchor(v(at)); }
    }
    private final Map<UUID, Pot> pots = new LinkedHashMap<>();
    /** Ticks between two things from the same hand, and how often a victim is reminded that his hands are empty. */
    private static final int APART = 10, REMIND = 10;
    private static final double VIEW = 96, FAR = 24, SPEED = 1.7;

    HalflingSkills(TalentRuntimes hub) {
        super(hub, "halfling");
        trait().value("hits", 2, 20).value("step", 0, .3).value("six", 0, 2);
        active("halfling_luck", this::luck).value("seconds", 1, 20).value("speed", 0, .6).value("refund", 0, 1);
        active("halfling_pot", this::cook).value("seconds", 3, 30).value("reach", 3, 16).value("parts", 1, HalflingKitchen.MOST).value("radius", 2, 12).value("heal", 0, .1).value("speed", 0, .4).value("full", 1, 20);
        active("halfling_steal", this::steal).value("range", 2, 16).value("less", 0, .3).value("seconds", 2, 12).value("late", 0, 1);
    }
    @Override protected Timeline scene(String skill) { return HalflingVfx.scene(skill); }

    // ---- the die

    private static double gain(Talent trait, int face) { return face == 6 ? trait.value("six", 1) : trait.value("step", 1) * (face - 1); }
    @Override public double factor(Player source, LivingEntity target, boolean melee) {
        double factor = super.factor(source, target, melee); Talent trait = trait(source); Luck luck = trait == null ? null : lucks.get(source.getUniqueId());
        // One die for one enemy, however many the same swing meets.
        if (luck == null || luck.face == 0 || luck.at == now() && luck.target != null && !luck.target.equals(target.getUniqueId())) return factor;
        luck.at = now(); luck.target = target.getUniqueId();
        return factor * (1 + gain(trait, luck.face));
    }
    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        super.basicHit(source, target, damage);
        for (Pot pot : List.copyOf(pots.values())) add(pot, source, target);
        Talent trait = trait(source);
        if (trait == null) return;
        Luck luck = lucks.computeIfAbsent(source.getUniqueId(), id -> new Luck()); Cast cast = trigger(source, trait);
        if (luck.face == 0) { if (++luck.hits >= Math.round(trait.value("hits", 1)) - 1) luck.face = 1 + (int) (6 * VfxShapes.noise(cast.seed, 0)); return; }
        if (!target.getUniqueId().equals(luck.target)) return;
        lucks.remove(source.getUniqueId());
        show(cast, target.getLocation(), Targeting.flat(source), new HalflingVfx.Die(luck.face, target.getWidth() / 2 + .5));
    }

    // ---- the coin

    private boolean luck(Cast cast) {
        Player halfling = cast.source; Boon boon = lend(cast); Anchor coin = follow(cast, halfling, 0); coins.put(halfling.getUniqueId(), coin);
        speed(cast, halfling, cast.value("speed"), cast.ticks("seconds"));
        boon.end = () -> { coins.remove(halfling.getUniqueId()); coin.end(); hub.physique().giveBack(halfling, cast.skill); };
        show(cast, new HalflingVfx.Coin(coin, cast.ticks("seconds")));
        return true;
    }
    @Override public boolean dodges(Player victim, Entity attacker) {
        Boon boon = boon(victim, "halfling_luck"); Anchor coin = boon == null || attacker.equals(victim) ? null : coins.remove(victim.getUniqueId());
        if (coin == null) return false;
        coin.end();
        show(boon.cast, new HalflingVfx.Lucky());
        Vector aside = Targeting.flat(victim).rotateAroundY(Math.PI / 2 * (now() % 2 == 0 ? 1 : -1));
        later(boon.cast, 1, () -> victim.setVelocity(aside.multiply(.55).setY(.28)));
        refund(victim, boon.cast.talent, boon.cast.value("refund"));
        return true;
    }

    // ---- dinner

    private boolean cook(Cast cast) {
        Player cook = cast.source;
        if (!hub.usable(cook)) return refuse(cook, "城鎮裡已經有人煮飯了。");
        // To his left and a little ahead: in sight, and out of the way of the fight.
        Location beside = cook.getLocation().add(Targeting.flat(cook).rotateAroundY(1).multiply(1.5)), at = targeting.clear(cook.getEyeLocation(), beside.clone().add(0, 1, 0)) ? targeting.ground(beside) : null;
        if (at == null) at = targeting.ground(cook.getLocation());
        if (at == null) return refuse(cook, "這裡放不穩鍋子。");
        Boon boon = lend(cast); Pot pot = new Pot(boon, at); pots.put(cook.getUniqueId(), pot);
        boon.end = () -> { pots.remove(cook.getUniqueId(), pot); pot.anchor.end(); };
        show(cast, at, Targeting.flat(cook), new HalflingKitchen.Kitchen(pot.anchor, cast.ticks("seconds") + 10));
        int over = cast.ticks("seconds") - HalflingKitchen.Dinner.EAT;
        ask(pot, over); later(cast, over, () -> serve(pot));
        return true;
    }
    private void ask(Pot pot, int ticks) {
        long until = now() + ticks;
        again(pot.boon.cast, ticks, () -> {
            if (pot.parts > 0) { serve(pot); return; }
            refuse(pot.boon.cast.source, "鍋子裡只有水。先打點東西回來。");
            ask(pot, (int) (until - now()));
        });
    }
    /** Whoever fights near the pot knocks something loose that belongs into a soup. */
    private void add(Pot pot, Player guest, LivingEntity target) {
        Cast cast = pot.boon.cast; Location from = guest.getLocation(); int most = cast.count("parts");
        if (pot.served || pot.parts >= most || !targeting.ally(cast.source, guest) || from.distance(pot.at) > cast.value("reach") || now() - pot.gave.getOrDefault(guest.getUniqueId(), -100L) < APART) return;
        pot.gave.put(guest.getUniqueId(), now()); int part = pot.parts++;
        show(cast, Targeting.chest(target), pot.at.toVector().subtract(target.getLocation().toVector()), new HalflingKitchen.Toss(part, v(Targeting.chest(target)), pot.anchor.at()));
        later(cast, HalflingKitchen.Toss.FLY, () -> { pot.anchor.phase = part + 1; if (part + 1 >= most) serve(pot); });
    }
    private void serve(Pot pot) {
        Cast cast = pot.boon.cast; Player cook = cast.source;
        if (pot.served) return;
        if (pot.parts == 0) { refuse(cook, "鍋子裡還是只有水。今天喝水。"); end(pot.boon); return; }
        pot.served = true; close(cast);
        List<Player> guests = targeting.allies(cook, pot.at, cast.value("radius"));
        show(cast, pot.at, Targeting.flat(cook), new HalflingKitchen.Dinner(pot.anchor.at(), v(Targeting.flat(cook)), guests.stream().map(guest -> follow(cast, guest, 0)).toList(), pot.parts >= cast.count("parts"), cast.value("radius")));
        later(cast, HalflingKitchen.Dinner.EAT, () -> {
            for (Player guest : guests) {
                if (!targeting.ally(cook, guest)) continue;
                heal(cast, guest, cast.value("heal") * pot.parts);
                if (pot.parts >= cast.count("parts")) speed(cast, guest, cast.value("speed"), cast.ticks("full"));
            }
            end(pot.boon);
        });
    }

    // ---- light fingers

    private boolean steal(Cast cast) {
        if (peaceful(cast)) return false;
        Player thief = cast.source; LivingEntity owner = targeting.aim(thief, cast.value("range"));
        if (owner == null) return noTarget(thief);
        int hold = cast.ticks("seconds"), grab = HalflingVfx.Theft.GRAB, back = HalflingVfx.Theft.BACK; String loot = loot(owner);
        Boon boon = lend(cast, grab + hold); boon.anchor.turn(v(Targeting.flat(thief)));
        boon.end = () -> hand(owner, false);
        show(cast, new HalflingVfx.Theft(boon.anchor, follow(cast, owner, owner.getHeight() * .6), loot, grab + hold));
        every(cast, grab, REMIND, hold / REMIND, i -> { hand(owner, true); if (targeting.enemy(thief, owner)) controls.weaken(thief, owner, cast.value("less"), Math.min(REMIND + 1, hold - i * REMIND)); });
        long taken = now() + back;
        later(cast, back, () -> again(cast, grab + hold - back, () -> {
            double kept = Math.clamp((now() - taken) / (double) (grab + hold - back), 0, 1);
            Cast flight = further(cast, cast.talent); end(boon); fling(flight, loot, cast.power() * (1 - kept * (1 - cast.value("late"))));
        }));
        return true;
    }
    private void fling(Cast cast, String loot, double k) {
        Player thief = cast.source; Location eye = thief.getEyeLocation(); Vector look = eye.getDirection();
        LivingEntity target = targeting.aim(thief, FAR);
        Location goal = target == null ? eye.clone().add(look.clone().multiply(targeting.reach(eye, look, FAR))) : Targeting.chest(target), hand = eye.clone().add(look.clone().crossProduct(new Vector(0, 1, 0)).multiply(.35)).subtract(0, .3, 0);
        Vector way = goal.toVector().subtract(hand.toVector());
        if (way.lengthSquared() < .04 || way.dot(look) < 0 || !targeting.clear(eye, hand)) { hand = eye; way = look; }
        Shot shot = shoot(cast, hand, way.normalize().multiply(SPEED)).thickness(.35).life((int) Math.ceil(FAR / SPEED))
                .onHit((flying, hurt) -> { if (hit(cast, hurt, k)) show(cast, flying.at(), flying.velocity(), new HalflingVfx.Returned(loot, true)); return true; })
                .onWall(at -> show(cast, at, look, new HalflingVfx.Returned(loot, false)));
        launch(shot, new HalflingVfx.Flung(shot.anchor, loot));
    }
    /** What it looks like that he loses: what he holds, or whatever somebody like him carries about. */
    private static String loot(LivingEntity owner) {
        EntityEquipment worn = owner.getEquipment(); ItemStack held = worn == null ? null : worn.getItemInMainHand();
        if (held != null && !held.isEmpty()) return held.getType().getKey().getKey();
        return switch (owner.getType()) {
            case SPIDER, CAVE_SPIDER -> "string"; case CREEPER -> "gunpowder"; case SLIME -> "slime_ball"; case MAGMA_CUBE -> "magma_cream"; case BLAZE -> "blaze_rod"; case BREEZE -> "breeze_rod"; case ENDERMAN -> "ender_pearl";
            case GHAST -> "ghast_tear"; case PHANTOM -> "phantom_membrane"; case GUARDIAN, ELDER_GUARDIAN -> "prismarine_shard"; case SHULKER -> "shulker_shell"; case PILLAGER, VINDICATOR, EVOKER, ILLUSIONER, WITCH, PIGLIN_BRUTE -> "stick"; default -> "bone";
        };
    }
    /** Only the players around are told that his hand is empty. He keeps what he has. */
    private static void hand(LivingEntity owner, boolean empty) {
        EntityEquipment worn = owner.getEquipment(); ItemStack held = worn == null ? null : worn.getItemInMainHand();
        if (held == null || held.isEmpty()) return;
        for (Player viewer : owner.getWorld().getNearbyPlayers(owner.getLocation(), VIEW)) if (!viewer.equals(owner)) viewer.sendEquipmentChange(owner, EquipmentSlot.HAND, empty ? ItemStack.empty() : held);
    }

    @Override protected void onCancel(Player player) { super.onCancel(player); lucks.remove(player.getUniqueId()); }
    @Override protected void onClear() { super.onClear(); lucks.clear(); }
}
