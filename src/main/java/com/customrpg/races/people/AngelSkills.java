package com.customrpg.races.people;

import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.*;
import org.bukkit.util.Vector;

import java.util.*;

/** Falls slowly, judges quickly. */
final class AngelSkills extends RaceRuntime {
    /** The slow fall is lent for a moment at a time, so nobody keeps it. */
    private static final int LOOK = 2, LENT = 12;
    private static final double BRAKED = -.24;
    /** The hand goes for everybody this near to the one in the crosshair. */
    private static final double NEAR = 4;
    /** How much of the way that is left a falling body goes in each tick: slowly at first, and it lands with the last one. */
    private static final double[] FALL = {.06, .16, .34, .62, 1};
    /** Somebody has to be off the ground before he can be slammed down. */
    private static final int RISE = 7;
    /** Around the place of a slam. */
    static final double SPLASH = 2.5;

    private record Glide(Player player, Cast cast, Anchor wings) {}
    private final Map<UUID, Glide> glides = new HashMap<>();
    private final Map<UUID, Location> seen = new HashMap<>();
    /** Who crouched on the way down; they open again after the next landing. */
    private final Set<UUID> folded = new HashSet<>();

    private static final class Lift {
        final LivingEntity body; final Location stood; final Anchor hand; final double share, top; final boolean held;
        Location goal; int fallen = -1; boolean landed, leads;
        Lift(LivingEntity body, Location stood, Anchor hand, double share, double top, boolean held) { this.body = body; this.stood = goal = stood; this.hand = hand; this.share = share; this.top = top; this.held = held; }
    }

    AngelSkills(TalentRuntimes hub) {
        super(hub, "angel");
        trait().value("fall", 3, 10);
        active("angel_shelter", this::shelter).value("radius", 2, 12).value("heal", 0, .25).value("seconds", 1, 20).value("less", 0, .6);
        active("angel_scales", this::scales).value("range", 4, 24).value("least", 0, 1).value("gap", .1, 1).value("heal", 0, .12).value("thumb", 0, .5);
        active("angel_lift", this::lift).value("range", 4, 24).value("most", 1, 5).value("hold", 1, 1.5).value("height", 1, 6).value("carry", 0, 8).value("splash", 0, .5).value("expose", 0, .2).value("seconds", 1, 8);
    }
    @Override protected Timeline scene(String skill) { return AngelVfx.scene(skill); }

    // ---- falling slowly

    private static boolean falling(Player angel) {
        return !((Entity) angel).isOnGround() && !angel.isInWater() && !angel.isInLava() && !angel.isFlying() && !angel.isGliding() && !angel.isSwimming() && !angel.isClimbing() && !angel.isInsideVehicle();
    }
    @Override protected void onTick(long now) {
        super.onTick(now);
        for (Glide glide : glides.values()) glide.wings.turn(v(Targeting.flat(glide.player)));
        if (now % LOOK != 0) return;
        List<Player> angels = bearers();
        for (Glide glide : List.copyOf(glides.values())) if (!angels.contains(glide.player) || !alive(glide.cast)) fold(glide.player);
        for (Player angel : angels) {
            UUID id = angel.getUniqueId(); Location at = angel.getLocation(), before = seen.put(id, at); Talent trait = trait(angel);
            if (!falling(angel)) { folded.remove(id); fold(angel); }
            else if (glides.containsKey(id)) sink(angel);
            // Whatever else carries a player sets the fall distance back, and so do water, ladders and slow falling itself.
            else if (before != null && at.getY() < before.getY() && angel.getFallDistance() >= trait.value("fall", 1) && !folded.contains(id) && !angel.isSneaking()) {
                Cast cast = trigger(angel, trait); Glide glide = new Glide(angel, cast, follow(cast, angel, 0)); glides.put(id, glide);
                angel.setVelocity(at.toVector().subtract(before.toVector()).multiply(1.0 / LOOK).setY(BRAKED)); sink(angel);
                show(cast, at, Targeting.flat(angel), new AngelVfx.Glide(glide.wings), VisualStage.STATUS);
            }
        }
    }
    private static void sink(Player angel) { angel.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, LENT, 0, true, false, false)); }
    private void fold(Player angel) {
        Glide glide = glides.remove(angel.getUniqueId());
        if (glide == null) return;
        glide.wings.end(); glide.cast.stop(); angel.removePotionEffect(PotionEffectType.SLOW_FALLING);
    }
    @Override public void crouched(Player source, boolean down) {
        if (down && glides.containsKey(source.getUniqueId())) { folded.add(source.getUniqueId()); fold(source); }
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        super.mitigate(event, victim, attacker, baseline);
        if (attacker != null || event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        Talent trait = trait(victim); UUID id = victim.getUniqueId();
        // The ground can come between two looks.
        if (trait != null && (glides.containsKey(id) || victim.getFallDistance() >= trait.value("fall", 1) && !folded.contains(id) && !victim.isSneaking())) avert(event);
    }
    @Override protected void onCancel(Player player) { super.onCancel(player); fold(player); folded.remove(player.getUniqueId()); seen.remove(player.getUniqueId()); }
    @Override protected void onClear() { super.onClear(); for (Glide glide : List.copyOf(glides.values())) fold(glide.player); folded.clear(); seen.clear(); }

    // ---- skills

    private boolean shelter(Cast cast) {
        Player angel = cast.source; double radius = cast.value("radius"); Boon boon = lend(cast);
        boon.taken = 1 - cast.value("less");
        show(cast, new AngelVfx.Shelter(boon.anchor, radius));
        show(cast, new AngelVfx.Halo(boon.anchor, cast.ticks("seconds")));
        later(cast, AngelVfx.Shelter.CLOSE, () -> {
            heal(cast, angel, cast.value("heal"));
            for (Player friend : targeting.allies(angel, angel.getLocation(), radius)) {
                if (friend.equals(angel)) continue;
                heal(cast, friend, cast.value("heal"));
                bless(cast, friend);
            }
        });
        return true;
    }
    private void bless(Cast cast, Player friend) {
        Anchor at = follow(cast, friend, 0);
        show(cast, friend.getLocation(), Targeting.flat(friend), new AngelVfx.Blessing(at));
        later(cast, 24, at::end);
    }

    /** What both have left is weighed when the key is pressed; whatever happens until the hammer falls comes too late. */
    private boolean scales(Cast cast) {
        if (peaceful(cast)) return false;
        Player angel = cast.source; LivingEntity foe = targeting.aim(angel, cast.value("range"));
        if (foe == null) return noTarget(angel);
        double his = Math.clamp(left(foe), 0, 1), mine = Math.clamp(angel.getHealth() / angel.getMaxHealth(), 0, 1), weight = Math.clamp((his - mine) / cast.value("gap"), 0, 1), least = cast.value("least");
        Vector way = foe.getLocation().toVector().subtract(angel.getLocation().toVector()).setY(0); Anchor beam = follow(cast, foe, 0); boolean[] cheats = {false};
        show(cast, foe.getLocation(), way.lengthSquared() < .01 ? Targeting.flat(angel) : way, new AngelVfx.Balance(beam, his, mine, weight, foe.getHeight()));
        again(cast, AngelVfx.Balance.JUDGED, () -> { cheats[0] = true; beam.phase = 1; });
        later(cast, AngelVfx.Balance.STRIKE, () -> {
            hit(cast, foe, cast.power() * Math.min(1, least + (1 - least) * weight + (cheats[0] ? cast.value("thumb") : 0)));
            if (weight > 0 && !cheats[0]) { heal(cast, angel, cast.value("heal") * weight); bless(cast, angel); }
        });
        return true;
    }

    private boolean lift(Cast cast) {
        if (peaceful(cast)) return false;
        Player angel = cast.source; double range = cast.value("range"); LivingEntity aimed = targeting.aim(angel, range);
        Location middle = aimed == null ? targeting.aimGround(angel, range) : aimed.getLocation();
        List<LivingEntity> found = middle == null ? List.of() : targeting.around(angel, middle, NEAR, NEAR).stream().limit(cast.count("most")).toList();
        if (found.isEmpty()) return noTarget(angel);
        int hold = cast.ticks("hold"); List<Lift> lifts = new ArrayList<>();
        for (LivingEntity body : found) {
            boolean held = !controls.boss(body) && controls.stun(angel, body, hold);
            if (!held) controls.expose(angel, body, cast.value("expose"), cast.ticks("seconds"));
            Location stood = body.getLocation(); double tall = body.getHeight();
            double up = held ? Math.max(0, Math.min(cast.value("height"), targeting.reach(stood.clone().add(0, tall * .95, 0), new Vector(0, 1, 0), cast.value("height") + .3) - .3)) : 0;
            Lift lift = new Lift(body, stood, follow(cast, body, 0), lifts.isEmpty() ? 1 : SECONDARY, stood.getY() + up, held); lifts.add(lift);
            show(cast, stood, Targeting.flat(angel), new AngelVfx.Hand(lift.hand, held, tall, body.getWidth(), hold + 12));
        }
        boolean[] called = {false};
        every(cast, 1, 1, hold, i -> { for (Lift lift : lifts) if (!lift.landed) carry(cast, lift, lifts, i >= hold - FALL.length || called[0] && i >= RISE); });
        if (lifts.stream().anyMatch(lift -> lift.held)) again(cast, hold - FALL.length, () -> { called[0] = true; aim(cast, lifts); });
        return true;
    }
    /** All that hang there are to come down together, a few blocks from where they stood towards the crosshair. Where nobody could stand they fall straight. */
    private void aim(Cast cast, List<Lift> lifts) {
        Player angel = cast.source; List<Lift> up = lifts.stream().filter(lift -> lift.held && !lift.landed).toList(); Location look = targeting.aimGround(angel, cast.value("range") + 4);
        if (up.isEmpty()) return;
        up.getFirst().leads = true;
        if (look == null) return;
        for (int i = 0; i < up.size(); i++) {
            Lift lift = up.get(i); Vector way = look.toVector().subtract(lift.stood.toVector()).setY(0), beside = new Vector(Math.sin(i * 2.1), 0, Math.cos(i * 2.1)).multiply(i == 0 ? 0 : .8);
            if (way.length() > cast.value("carry")) way.normalize().multiply(cast.value("carry"));
            Location goal = targeting.landing(angel, lift.stood.clone().add(way).add(beside));
            if (goal != null && Math.abs(goal.getY() - lift.stood.getY()) <= 2 && targeting.clear(Targeting.chest(lift.body), goal.clone().add(0, 1, 0))) lift.goal = goal;
        }
    }
    private void carry(Cast cast, Lift lift, List<Lift> lifts, boolean over) {
        LivingEntity body = lift.body;
        if (body.isDead() || !body.isValid()) { lift.landed = true; lift.hand.end(); return; }
        if (lift.fallen < 0 && (over || lift.held && !controls.stunned(body))) { lift.fallen = 0; lift.hand.phase = 1; }
        Location at = body.getLocation();
        if (lift.held) { body.setFallDistance(0); lift.hand.value = Math.max(0, at.getY() - lift.stood.getY()); }
        if (lift.fallen < 0) {
            if (lift.held) controls.push(body, lift.stood.toVector().subtract(at.toVector()).multiply(.3).setY(Math.clamp((lift.top - at.getY()) * .34, -.3, .6)));
            return;
        }
        if (lift.held) controls.push(body, lift.goal.toVector().subtract(at.toVector()).multiply(FALL[lift.fallen]));
        if (++lift.fallen < FALL.length) return;
        lift.landed = true; lift.hand.phase = lift.leads ? 3 : 2; later(cast, 6, lift.hand::end);
        if (lift.held) later(cast, 1, () -> { body.setFallDistance(0); controls.push(body, new Vector()); });
        hit(cast, body, cast.power() * lift.share);
        if (lift.leads) for (LivingEntity near : targeting.around(cast.source, lift.goal, SPLASH, 2)) if (lifts.stream().noneMatch(other -> other.body.equals(near))) hit(cast, near, cast.power() * cast.value("splash"));
    }
}
