package com.customrpg.races.people;

import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** Nose, bones, four legs. */
final class BeastkinSkills extends RaceRuntime {
    /** The nose works every so many ticks, on so many wounded enemies at once. */
    private static final int SNIFF = 5, PACK = 4;
    /** How far ahead a bone is buried, and how near one has to come to step on it. */
    private static final double AHEAD = 1.5, STEP = .9;
    /** The claws reach this far beside the runner and a little farther in the leap; on the same enemy only every so many ticks. */
    private static final double REACH = 1.6, LEAP_REACH = 1.9;
    private static final int APART = 10, CLAWS = 2, LEAP = 18;
    /** So many furrows are drawn at once in a crowd. */
    private static final int SEEN = 3;

    /** What one nose has in the air right now. */
    private static final class Scent {
        final Cast cast; final Anchor anchor; final Map<LivingEntity, MarkField.Spot> prey = new LinkedHashMap<>(); Vector last; UUID shown;
        Scent(Cast cast, Anchor anchor) { this.cast = cast; this.anchor = anchor; }
    }
    /** A bone does not count as found before its owner has walked away from it once. */
    private static final class Bone { boolean left; }
    /** Who has met the claws of this run how often, the first one first, when he can again, and where he was a tick ago. */
    private static final class Run { final Map<UUID, Integer> clawed = new LinkedHashMap<>(); final Map<UUID, Long> next = new HashMap<>(); final Map<UUID, Vector> beside = new HashMap<>(); }

    private final Map<UUID, Scent> scents = new HashMap<>();
    /** When a bone tastes good again. It outlives everything else, or leaving for a moment would fill the plate. */
    private final Map<UUID, Long> hungry = new HashMap<>();
    private final Placed<Bone> bones = this.<Bone>placed().onTick(this::lie);

    BeastkinSkills(TalentRuntimes hub) {
        super(hub, "beastkin");
        trait().value("below", .1, .6).value("range", 8, 32).value("speed", 0, .3);
        active("beastkin_pounce", this::pounce).value("seconds", 1, 20).value("bonus", 0, 1.5);
        active("beastkin_bone", this::bury).value("bones", 1, 5).value("seconds", 5, 120).value("hold", 0, 2).value("heal", 0, .1).value("rest", 5, 120);
        active("beastkin_run", this::run).value("seconds", 1, 12).value("speed", 0, .8);
    }
    @Override protected Timeline scene(String skill) { return BeastkinVfx.scene(skill); }

    @Override protected void onTick(long now) {
        super.onTick(now);
        for (Scent scent : scents.values()) scent.prey.forEach((prey, spot) -> { spot.at = v(prey.getLocation()); spot.since++; });
        if (now % SNIFF != 0) return;
        List<Player> bearers = bearers(); Set<UUID> noses = new HashSet<>();
        for (Player beast : bearers) { noses.add(beast.getUniqueId()); sniff(beast, trait(beast)); }
        for (UUID id : List.copyOf(scents.keySet())) if (!noses.contains(id)) lose(id);
        hungry.values().removeIf(until -> until <= now);
    }
    @Override protected void onCancel(Player player) { super.onCancel(player); lose(player.getUniqueId()); }
    @Override protected void onForget(LivingEntity target) { for (Scent scent : scents.values()) scent.prey.remove(target); }
    @Override protected void onClear() { super.onClear(); List.copyOf(scents.keySet()).forEach(this::lose); hungry.clear(); }

    // ---- the nose

    private void sniff(Player beast, Talent trait) {
        double range = trait.value("range", 1); Location at = beast.getLocation(); List<LivingEntity> prey = new ArrayList<>();
        for (Entity entity : beast.getNearbyEntities(range, range, range))
            if (entity instanceof LivingEntity target && left(target) < trait.value("below", 1) && targeting.enemy(beast, target) && target.getLocation().distance(at) <= range) prey.add(target);
        prey.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(at)));
        if (prey.size() > PACK) prey.subList(PACK, prey.size()).clear();
        Scent scent = scents.get(beast.getUniqueId());
        if (scent != null && scent.anchor.ended()) { lose(beast.getUniqueId()); scent = null; }
        if (prey.isEmpty()) { lose(beast.getUniqueId()); return; }
        if (scent == null) { Cast cast = trigger(beast, trait); scents.put(beast.getUniqueId(), scent = new Scent(cast, follow(cast, beast, 0))); scent.last = at.toVector(); }
        scent.prey.keySet().retainAll(prey);
        for (LivingEntity target : prey) scent.prey.computeIfAbsent(target, one -> { MarkField.Spot spot = new MarkField.Spot(v(one.getLocation()), one.getUniqueId().getLeastSignificantBits()); spot.height = one.getHeight(); return spot; });
        whisper(scent);
        Vector way = at.toVector().subtract(scent.last).setY(0); scent.last = at.toVector();
        if (way.length() < .06 * SNIFF) return;
        way.normalize();
        for (LivingEntity target : prey) {
            Vector there = target.getLocation().toVector().subtract(at.toVector()).setY(0);
            if (there.lengthSquared() < 1 || there.normalize().dot(way) < .8) continue;
            hub.physique().lend(beast, trait.id(), Attribute.MOVEMENT_SPEED, trait.value("speed", 1), AttributeModifier.Operation.MULTIPLY_SCALAR_1, SNIFF * 2 + 1);
            return;
        }
    }
    /** Shows the scent to its owner alone. A stage that cannot whisper shows it to everybody. */
    private void whisper(Scent scent) {
        Player beast = scent.cast.source;
        if (!(hub.stage() instanceof BukkitVfxService eyes)) { if (scent.shown == null) scent.shown = show(scent.cast, beast.getLocation(), Targeting.flat(beast), sign(scent), VisualStage.AMBIENT); return; }
        if (scent.shown == null || !eyes.runtime().active(scent.shown))
            scent.shown = eyes.show(beast, scent.cast.skill, began(scent, beast), Targeting.flat(beast), sign(scent), VfxRuntime.Mode.PREVIEW, null, 0, VisualStage.AMBIENT);
    }
    /** The field counts its way from where its anchor began, so it also begins there. */
    private static Location began(Scent scent, Player beast) { V start = scent.anchor.start(); return new Location(beast.getWorld(), start.x(), start.y(), start.z()); }
    private static MarkField sign(Scent scent) { return new MarkField(scent.anchor, scent.prey.values(), (canvas, spot, age) -> BeastkinVfx.scent(canvas, spot, scent.anchor.at())); }
    private void lose(UUID id) { Scent scent = scents.remove(id); if (scent != null) scent.anchor.end(); }

    // ---- the leap

    private boolean pounce(Cast cast) {
        Player beast = cast.source; Boon boon = lend(cast); Anchor claws = follow(cast, beast, 0);
        boon.ambush = 1 + cast.value("bonus"); boon.end = claws::end;
        boon.landed = target -> { claws.end(); show(cast, target.getLocation(), Targeting.flat(beast), new BeastkinVfx.Rend()); };
        show(cast, new BeastkinVfx.Pounce(boon.anchor));
        show(cast, new BeastkinVfx.Claws(claws, cast.ticks("seconds")));
        beast.setVelocity(Targeting.flat(beast).multiply(1.2).setY(.46));
        return true;
    }

    // ---- the bone

    private boolean bury(Cast cast) {
        Player beast = cast.source; Location feet = beast.getLocation(), wanted = feet.clone().add(Targeting.flat(beast).multiply(AHEAD)), at = targeting.landing(beast, wanted);
        if (at == null || !targeting.clear(feet.clone().add(0, .6, 0), at.clone().add(0, .6, 0))) at = targeting.ground(feet);
        if (at == null) return refuse(beast, "這裡沒有土可以挖。");
        var bone = bones.add(cast, at, new Bone(), cast.count("bones"), cast.ticks("seconds"));
        show(cast, at, Targeting.flat(beast), new BeastkinHunt.Mound(bone.anchor, cast.ticks("seconds")));
        return true;
    }
    private void lie(Placed.Item<Bone> bone) {
        long age = now() - bone.born;
        if (age < BeastkinHunt.Mound.CLOSED || age % 2 != 0) return;
        Player beast = bone.owner(); var bitten = targeting.around(beast, bone.at, STEP, 1.5);
        if (!bitten.isEmpty()) { bite(bone, bitten.getFirst()); return; }
        double away = beast.getLocation().distance(bone.at);
        if (away > STEP * 2) bone.data.left = true;
        if (away > STEP || !bone.data.left || beast.getHealth() >= beast.getMaxHealth() - .5 || hungry.containsKey(beast.getUniqueId())) return;
        hungry.put(beast.getUniqueId(), now() + bone.cast.ticks("rest"));
        bones.remove(bone); heal(bone.cast, beast, bone.cast.value("heal"));
        show(bone.cast, bone.at, Targeting.flat(beast), new BeastkinHunt.Treat());
    }
    private void bite(Placed.Item<Bone> bone, LivingEntity target) {
        Cast cast = bone.cast; bones.remove(bone);
        show(cast, target.getLocation(), Targeting.flat(cast.source), new BeastkinHunt.Jaws(follow(cast, target, 0), cast.ticks("hold"), target.getWidth()));
        later(cast, BeastkinHunt.Jaws.SNAP, () -> { hit(cast, target, cast.power()); controls.root(cast.source, target, cast.ticks("hold")); });
    }

    // ---- four legs

    private boolean run(Cast cast) {
        Player beast = cast.source; int ticks = cast.ticks("seconds"); Boon boon = lend(cast); Run run = new Run();
        speed(cast, beast, cast.value("speed"), ticks);
        hub.physique().lend(beast, cast.skill, Attribute.STEP_HEIGHT, .5, AttributeModifier.Operation.ADD_NUMBER, ticks);
        boon.end = () -> hub.physique().giveBack(beast, cast.skill);
        boon.anchor.turn(v(Targeting.flat(beast)));
        show(cast, new BeastkinHunt.Gallop(boon.anchor, ticks, 6));
        every(cast, 1, 1, ticks - 1, i -> { claw(cast, run, REACH, false); if (i == ticks - 2) halt(boon); });
        again(cast, ticks - 1, () -> leap(cast, run));
        return true;
    }
    /** Out of the run, toward the crosshair. It has a life of its own, because the run is over. */
    private void leap(Cast ran, Run run) {
        Player beast = ran.source; Cast cast = further(ran, ran.talent);
        end(boon(beast, ran.skill));
        Boon boon = lend(cast, LEAP + 1); Vector look = beast.getLocation().getDirection();
        boon.anchor.turn(v(Targeting.flat(beast)));
        beast.setVelocity(look.clone().multiply(1.35).setY(Math.clamp(look.getY() * .9 + .36, .26, .6)));
        show(cast, new BeastkinHunt.Dive(boon.anchor, LEAP + 6));
        every(cast, 1, 1, LEAP, i -> { claw(cast, run, LEAP_REACH, true); if (i == LEAP - 1 || i > 3 && ((Entity) beast).isOnGround()) halt(boon); });
    }
    private void halt(Boon boon) { show(boon.cast, new BeastkinHunt.Skid()); end(boon); }
    /** Whoever moves past the runner gets the claws. Somebody who merely stands beside him does not, except in the leap. */
    private void claw(Cast cast, Run run, double reach, boolean leaping) {
        Player beast = cast.source; Vector own = beast.getLocation().toVector(); Map<UUID, Vector> before = Map.copyOf(run.beside); run.beside.clear();
        for (LivingEntity target : targeting.around(beast, beast.getLocation(), reach, 2)) {
            UUID id = target.getUniqueId(); Vector beside = target.getLocation().toVector().subtract(own); run.beside.put(id, beside);
            int claws = run.clawed.getOrDefault(id, 0);
            if (claws >= CLAWS || run.next.getOrDefault(id, 0L) > now() || !leaping && (!before.containsKey(id) || before.get(id).distance(beside) < .08)) continue;
            run.clawed.put(id, claws + 1); run.next.put(id, now() + APART);
            if (run.next.values().stream().filter(until -> until > now()).count() <= SEEN) show(cast, target.getLocation(), Targeting.flat(beast), new BeastkinHunt.Rake(beside.clone().crossProduct(Targeting.flat(beast)).getY() < 0));
            hit(cast, target, cast.power() / CLAWS * (id.equals(run.clawed.keySet().iterator().next()) ? 1 : SECONDARY));
        }
    }
}
