package com.customrpg.talents.series.necromancer;

import com.customrpg.balance.DamagePool;
import com.customrpg.managers.MobManager;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.runtime.Summons.Summon;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

/** What the necromancer does besides gathering and spending: a rot that wanders, bones worn as armour, the great scythe, and the variants of the old skills. */
abstract class NecromancerRites extends SeriesRuntime {
    private static final int SICK = 5, BEAT = 20, JUMP = 40, LEAST_BONES = 2;
    /** One bone may break in this many ticks, so a swarm of small hits does not strip the armour at once. */
    private static final int BRITTLE = 6;
    /** The power of the bone armour is written for this many splinters. */
    private static final double SPLINTERS = 4;
    /** Archers jump away from enemies nearer than this, and not again for a while. */
    private static final double CLOSE = 6;
    private static final int HOP = 30;

    /** One outbreak: nobody catches it twice, and nobody new once the first patient had his time. */
    private record Outbreak(Cast cast, long until, Set<UUID> had) {}
    private static final class Patient {
        final Outbreak from; final LivingEntity body; final double blow; final long since;
        Patient(Outbreak from, LivingEntity body, double blow, long since) { this.from = from; this.body = body; this.blow = blow; this.since = since; }
    }
    /** The bones around one necromancer. */
    private static final class Armour {
        final Cast cast; final Anchor anchor; final long shown; int left; long next;
        Armour(Cast cast, Anchor anchor, long shown, int left) { this.cast = cast; this.anchor = anchor; this.shown = shown; this.left = left; next = shown + BonesVfx.Girdle.FLY; }
    }
    private final Map<UUID, List<Patient>> wards = new HashMap<>();
    private final Marks boils = marks(PlagueVfx::boils);
    private final Map<UUID, Armour> armours = new HashMap<>();
    /** Every archer and when it may jump again. */
    private final Map<Summon, Long> archers = new HashMap<>();

    NecromancerRites(TalentRuntimes hub, TalentBranch branch) { super(hub, branch); }

    abstract void kindle(Player source, int amount);
    /** The first blow of a cast that lands sets one soul free. */
    abstract void free(Cast cast);
    abstract boolean smite(Cast cast, LivingEntity target, double k);
    abstract void bury(Cast cast, Location at);
    /** A grave for somebody who died, one for each body whoever asks for it. */
    abstract void inter(Player source, LivingEntity body, Location at);
    abstract List<Placed.Item<Integer>> graves(Player source, Location at, double radius);
    abstract List<Summon> servants(Player source);
    abstract void point(Player source, LivingEntity prey);

    // ---- the plague

    final boolean plague(Cast cast) {
        Player source = cast.source;
        LivingEntity target = targeting.aim(source, cast.value("range"));
        if (target == null) return noTarget(source);
        Outbreak outbreak = new Outbreak(cast, now() + PlagueVfx.FLY + cast.ticks("last"), new HashSet<>());
        List<Patient> ward = wards.computeIfAbsent(source.getUniqueId(), id -> new ArrayList<>());
        // Whoever is meant falls ill afresh, even when five others are sick already.
        ward.stream().filter(patient -> patient.body.equals(target)).findFirst().ifPresent(patient -> recover(ward, patient));
        if (ward.size() >= SICK) recover(ward, ward.getFirst());
        Vector ahead = Targeting.flat(source);
        infect(outbreak, ward, source.getLocation().add(ahead.clone().multiply(1.2)).add(-ahead.getZ() * .5, .9, ahead.getX() * .5), List.of(target), PlagueVfx.Swarm.THROWN);
        point(source, target);
        return true;
    }
    /** Sends the flies out. Who they fly to counts as sick from now on, and feels it when they arrive. */
    private void infect(Outbreak outbreak, List<Patient> ward, Location from, List<LivingEntity> bodies, int how) {
        Cast cast = outbreak.cast;
        List<Anchor> goals = new ArrayList<>();
        for (LivingEntity body : bodies) {
            double k = cast.power() * BEAT / cast.ticks("last") * (outbreak.had.isEmpty() ? 1 : SECONDARY);
            outbreak.had.add(body.getUniqueId());
            ward.add(new Patient(outbreak, body, k, now() + PlagueVfx.FLY));
            goals.add(follow(cast, body, body.getHeight() * .6));
        }
        show(cast, from, new Vector(0, 0, 1), new PlagueVfx.Swarm(new Anchor(v(from)).turn(V.FORWARD), goals, how, cast.value("spread")));
    }
    private void recover(List<Patient> ward, Patient patient) { ward.remove(patient); boils.take(patient.from.cast.source, patient.body); }
    /** The healthy ones around somebody sick, nearest first. */
    private List<LivingEntity> healthy(Outbreak outbreak, List<Patient> ward, Location at, int most) {
        if (now() >= outbreak.until) return List.of();
        return targeting.around(outbreak.cast.source, at, outbreak.cast.value("spread"), 3).stream()
                .filter(body -> !outbreak.had.contains(body.getUniqueId()) && ward.stream().noneMatch(patient -> patient.body.equals(body))).limit(Math.min(most, SICK - ward.size())).toList();
    }
    private void rot(List<Patient> ward, Patient patient) {
        Cast cast = patient.from.cast;
        LivingEntity body = patient.body;
        long age = now() - patient.since;
        // The dead are dealt with when the hub forgets them, after the kill has been counted.
        if (age < 0 || body.isDead()) return;
        int last = cast.ticks("last");
        if (!targeting.enemy(cast.source, body)) { recover(ward, patient); return; }
        if (age == 0) boils.add(cast.source, body, 1, 1, last + 1);
        if (age > 0 && age % BEAT == 0 && hit(cast, body, patient.blow, DamagePool.DOT)) free(cast);
        if (body.isDead()) return;
        if (age >= last) { recover(ward, patient); return; }
        if (age > 0 && age % JUMP == 0) {
            List<LivingEntity> next = healthy(patient.from, ward, body.getLocation(), 1);
            if (!next.isEmpty()) infect(patient.from, ward, body.getLocation().add(0, body.getHeight() * .6, 0), next, PlagueVfx.Swarm.JUMP);
        }
    }
    /** Somebody died sick: one soul more, a grave whoever killed him, and everybody around him has it. */
    private void outburst(List<Patient> ward, Patient patient) {
        Cast cast = patient.from.cast;
        if (now() < patient.since || Summons.is(patient.body) || !alive(cast)) return;
        Location at = patient.body.getLocation();
        kindle(cast.source, 1);
        inter(cast.source, patient.body, at);
        infect(patient.from, ward, at.add(0, patient.body.getHeight() * .4, 0), healthy(patient.from, ward, patient.body.getLocation(), SICK), PlagueVfx.Swarm.BURST);
    }

    // ---- the bone armour

    final boolean bones(Cast cast) {
        Player source = cast.source;
        double range = cast.value("range");
        List<Location> from = new ArrayList<>();
        for (Summon servant : servants(source)) if (servant.body.getLocation().distance(cast.origin) <= range) from.add(servant.body.getLocation().add(0, 1, 0));
        for (var grave : graves(source, cast.origin, range)) from.add(grave.at);
        if (from.size() > cast.count("bones")) from = from.subList(0, cast.count("bones"));
        for (int i = from.size(); i < LEAST_BONES; i++) from.add(cast.origin.clone().add((i % 2 == 0 ? 1 : -1) * 1.6, -.4, .9));
        Armour old = armours.remove(source.getUniqueId());
        if (old != null) old.anchor.end();
        Anchor anchor = follow(cast, source, 0).turn(V.FORWARD);
        anchor.value = from.size();
        Armour armour = new Armour(cast, anchor, now(), from.size());
        armours.put(source.getUniqueId(), armour);
        int last = cast.ticks("last");
        show(cast, source.getLocation(), new Vector(0, 0, 1), new BonesVfx.Girdle(anchor, from.stream().map(at -> v(at)).toList(), last));
        later(cast, last, () -> { if (armours.remove(source.getUniqueId(), armour)) anchor.end(); });
        return true;
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        Armour armour = armours.get(victim.getUniqueId());
        if (armour == null || attacker == null || attacker.equals(victim) || event.isCancelled() || event.getDamage() <= 0 || now() < armour.next || lingering(event, attacker)) return;
        TalentMitigation.reduce(event, armour.cast.value("guard"));
        armour.next = now() + BRITTLE;
        armour.left--;
        armour.anchor.value = armour.left;
        Location from = victim.getLocation().add(vector(BonesVfx.Girdle.place(armour.left, now() - armour.shown)));
        Vector way = Targeting.chest(attacker).toVector().subtract(from.toVector());
        if (way.lengthSquared() < .01) way = Targeting.flat(victim);
        Shot shot = shoot(armour.cast, from, way.normalize().multiply(1.1)).homing(attacker, .5).thickness(.4).life(30)
                .onHit((flying, struck) -> { smite(armour.cast, struck, armour.cast.power() / SPLINTERS); return true; });
        launch(shot, new BonesVfx.Splinter(shot.anchor));
        if (armour.left <= 0) { armours.remove(victim.getUniqueId(), armour); armour.anchor.end(); }
    }
    private static Vector vector(V at) { return new Vector(at.x(), at.y(), at.z()); }

    // ---- the scythe

    final boolean reap(Cast cast) {
        Player source = cast.source;
        Anchor body = follow(cast, source, 0).turn(v(Targeting.flat(source)));
        show(cast, new ReapVfx.Sweep(body, cast.value("range")));
        // Until it cuts, it turns with its master.
        every(cast, 1, 1, ReapVfx.DRAW - 1, i -> body.turn(v(Targeting.flat(source))));
        later(cast, ReapVfx.DRAW, () -> sweep(cast, body, 1));
        return true;
    }
    /** @param side 1 from right to left, -1 back again */
    private void sweep(Cast cast, Anchor body, int side) {
        Player source = cast.source;
        Set<LivingEntity> cut = new LinkedHashSet<>();
        int[] deep = {0};
        every(cast, 1, 1, ReapVfx.SWEEP, i -> {
            Frame front = Frame.facing(v(source.getLocation()), body.direction(), 0);
            for (LivingEntity target : targeting.around(source, source.getLocation(), cast.value("range"), 2.5)) {
                V at = front.local(v(target.getLocation()));
                double angle = Math.hypot(at.x(), at.z()) < .6 ? 0 : side * Math.atan2(at.x(), at.z());
                if (Math.abs(angle) > ReapVfx.HALF || angle > ReapVfx.edge(i + 1) || !cut.add(target)) continue;
                boolean low = MobManager.getVirtualCurrentHP(target) < MobManager.getVirtualMaxHP(target) * cast.value("low");
                double k = cast.power() * (low ? 1 : .5) * (side > 0 ? 1 : cast.value("back")) * (cut.size() == 1 ? 1 : SECONDARY);
                Location heart = Targeting.chest(target);
                if (smite(cast, target, k) && low && deep[0]++ < 3) show(cast, heart, Targeting.flat(source), new ReapVfx.Rip());
            }
        });
        later(cast, ReapVfx.SWEEP + 1, () -> {
            if (side < 0 || cut.stream().noneMatch(LivingEntity::isDead)) { body.end(); return; }
            body.phase = ReapVfx.BACK;
            later(cast, ReapVfx.TURN, () -> sweep(cast, body, -1));
        });
    }

    // ---- variants

    /** Graves around whoever the lance struck first stab at him too. */
    final void spines(Cast cast, LivingEntity target) {
        Player source = cast.source;
        if (!knows(source, "necro_lance_graves")) return;
        Location heart = Targeting.chest(target);
        List<V> from = graves(source, target.getLocation(), passive(source, "necro_lance_graves", "range", 0)).stream()
                .filter(grave -> targeting.clear(grave.at.clone().add(0, .6, 0), heart)).limit((int) passive(source, "necro_lance_graves", "graves", 0)).map(grave -> v(grave.at)).toList();
        if (from.isEmpty()) {
            Vector ahead = Targeting.flat(source);
            Location beside = targeting.ground(target.getLocation().add(new Vector(ahead.getZ(), 0, -ahead.getX()).multiply(target.getWidth() / 2 + 1.6)));
            if (beside != null && targeting.clear(beside.clone().add(0, .6, 0), heart)) from = List.of(v(beside));
        }
        if (from.isEmpty() || target.isDead()) return;
        show(cast, heart, new Vector(0, 0, 1), new BonesVfx.Spines(follow(cast, target, target.getHeight() * .55).turn(V.FORWARD), from));
        for (int i = 0; i < from.size(); i++) later(cast, BonesVfx.Spines.GROW + i * BonesVfx.Spines.STEP, () -> smite(cast, target, cast.power() * passive(source, "necro_lance_graves", "share", 0)));
    }
    /** Ticks an archer holds the bow drawn before he lets go. */
    static final int DRAW = 10;
    final void train(Summon servant) { archers.put(servant, 0L); servant.draws(DRAW).onAttack(this::loose); }
    private void loose(Summon archer, LivingEntity prey) {
        Location from = archer.body.getEyeLocation();
        Vector way = Targeting.chest(prey).toVector().subtract(from.toVector());
        if (way.lengthSquared() < .01) return;
        Shot shot = shoot(archer.cast, from, way.normalize().multiply(1.5)).homing(prey, .3).thickness(.3).life(14)
                .onHit((flying, struck) -> { hub.summons().strike(archer, struck, archer.nature.power()); return true; });
        launch(shot, new BonesVfx.Arrow(shot.anchor));
    }
    /** Called to somebody by its master, it forgets for a while that it likes its distance. */
    final void charge(Summon servant) { archers.computeIfPresent(servant, (archer, next) -> now() + HOP); }
    private void keepAway(Summon archer) {
        LivingEntity prey = archer.target;
        Location at = archer.body.getLocation();
        if (!archer.free() || prey == null || prey.isDead() || !archer.body.isOnGround() || controls.stunned(archer.body) || prey.getLocation().distance(at) >= CLOSE) return;
        Vector away = at.toVector().subtract(prey.getLocation().toVector()).setY(0);
        away = away.lengthSquared() < .01 ? Targeting.flat(archer.owner()).multiply(-1) : away.normalize();
        for (double turn : new double[]{0, .8, -.8, 1.5, -1.5}) {
            Vector out = away.clone().rotateAroundY(turn);
            Location to = floor(at, out, 3.8);
            // It comes down somewhere before that, and there must be ground as well.
            if (to == null || floor(at, out, 2.4) == null || floor(at, out, 3.1) == null
                    || targeting.protectedAt(to) || to.distance(archer.owner().getLocation()) > 15 || !targeting.clear(at.clone().add(0, 1, 0), to.clone().add(0, 1, 0))) continue;
            archer.body.setVelocity(out.multiply(.62).setY(.36));
            archers.put(archer, now() + HOP);
            return;
        }
        archers.put(archer, now() + BEAT);
    }
    private Location floor(Location from, Vector way, double distance) { return targeting.ground(from.clone().add(way.clone().multiply(distance)), 1, 2); }
    /** With nothing around to blow up, whoever gathers bones finds old ones under the enemy he looks at. */
    final Location unearth(Player source, double range) {
        LivingEntity target = knows(source, "necro_sacrifice_bones") ? targeting.aim(source, range) : null;
        return target == null ? null : targeting.ground(target.getLocation(), 1, 4);
    }
    /** A bone from every body that bursts. Tell it where one did. */
    final Consumer<Location> harvest(Cast cast) {
        Player source = cast.source;
        if (!knows(source, "necro_sacrifice_bones")) return at -> {};
        double each = passive(source, "necro_sacrifice_bones", "each", 0), most = passive(source, "necro_sacrifice_bones", "most", 0);
        int ticks = (int) (20 * passive(source, "necro_sacrifice_bones", "last", 0));
        BonesVfx.Harvest harvest = new BonesVfx.Harvest(follow(cast, source, 0).turn(V.FORWARD));
        show(cast, source.getLocation(), new Vector(0, 0, 1), harvest);
        return at -> { if (harvest.send(v(at))) later(cast, BonesVfx.Harvest.FLY, () -> refill(cast, source, each, most, ticks)); };
    }

    // ---- hooks


    @Override public String gauge(Player player) {
        Armour armour = armours.get(player.getUniqueId());
        int sick = wards.getOrDefault(player.getUniqueId(), List.of()).size();
        String text = (armour == null ? "" : "§f骨甲 " + armour.left) + (armour != null && sick > 0 ? " " : "") + (sick == 0 ? "" : "§2屍毒 " + sick);
        return text.isEmpty() ? null : text;
    }
    @Override protected void onTick(long now) {
        for (List<Patient> ward : List.copyOf(wards.values())) for (Patient patient : List.copyOf(ward)) if (ward.contains(patient)) rot(ward, patient);
        wards.values().removeIf(List::isEmpty);
        archers.keySet().removeIf(Summon::gone);
        for (var archer : List.copyOf(archers.entrySet())) if (archer.getValue() <= now) keepAway(archer.getKey());
    }
    @Override protected void onCancel(Player player) {
        wards.remove(player.getUniqueId());
        Armour armour = armours.remove(player.getUniqueId());
        if (armour != null) armour.anchor.end();
        archers.keySet().removeIf(archer -> archer.owner().equals(player));
    }
    @Override protected void onForget(LivingEntity target) {
        for (List<Patient> ward : List.copyOf(wards.values())) for (Patient patient : List.copyOf(ward)) if (patient.body.equals(target)) {
            ward.remove(patient);
            if (target.getHealth() <= 0) outburst(ward, patient);
        }
    }
    @Override protected void onClear() { wards.clear(); armours.values().forEach(armour -> armour.anchor.end()); armours.clear(); archers.clear(); }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) {
        Anchor a = new Anchor(V.ZERO).turn(V.FORWARD);
        CourtVfx court = new CourtVfx();
        return switch (skill) {
            case "necro_plague" -> new Preview(PlagueVfx.demonstration(), Stand.FEET);
            case "necro_bones" -> {
                court.dig("a", new V(3, 0, 3), -40); court.dig("b", new V(-2.6, 0, 3.8), -40); court.dig("c", new V(.6, 0, 5), -40);
                a.value = 3;
                Anchor first = new Anchor(new V(1.2, .9, 1)), second = new Anchor(new V(-1.2, .9, 1));
                yield new Preview(Timeline.of(110).each(t -> {
                    court.now = t; court.burn(t < 100 ? 2 : 0);
                    if (t == 40 || t == 62) { a.value--; (t == 40 ? first : second).turn(new V(t == 40 ? -.2 : .2, 0, 1)); }
                    if (t > 40) first.move(new V(1.2 - .22 * (t - 40), .9, 1 + 1.1 * (t - 40)));
                    if (t > 62) second.move(new V(-1.2 + .22 * (t - 62), .9, 1 + 1.1 * (t - 62)));
                    if (t == 46) first.end();
                    if (t == 68) second.end();
                    if (t == 92) a.end();
                    if (t == 100) court.graves.forEach(grave -> grave.gone = 100);
                }).add(0, court.effect(new Anchor(V.ZERO).turn(V.FORWARD))).add(0, new BonesVfx.Girdle(a, List.of(new V(3, 0, 3), new V(-2.6, 0, 3.8), new V(.6, 0, 5)), 200))
                        .add(40, new BonesVfx.Splinter(first)).add(62, new BonesVfx.Splinter(second)), Stand.FEET);
            }
            case "necro_reap" -> new Preview(Timeline.of(ReapVfx.DRAW + 2 * ReapVfx.SWEEP + ReapVfx.TURN + ReapVfx.TAIL + 4).each(t -> {
                if (t == ReapVfx.DRAW + ReapVfx.SWEEP + 1) a.phase = ReapVfx.BACK;
                if (t == ReapVfx.DRAW + 2 * ReapVfx.SWEEP + ReapVfx.TURN + 2) a.end();
            }).add(0, new ReapVfx.Sweep(a, 5)).add(ReapVfx.DRAW + 5, new ReapVfx.Rip(), new V(0, 1, 4)), Stand.FEET);
            case "necro_lance_graves" -> {
                court.dig("a", new V(4, 0, 6), -40); court.dig("b", new V(-3.6, 0, 7), -40); court.dig("c", new V(2.6, 0, 11.4), -40);
                yield new Preview(Timeline.of(58).each(t -> { court.now = t; if (t == 44) court.graves.forEach(grave -> grave.gone = 44); })
                        .add(0, court.effect(a)).add(0, new NecromancerVfx.Lance(8.5, 2.6), new V(0, 1.4, 0))
                        .add(22, new BonesVfx.Spines(new Anchor(new V(0, 1.1, 8.5)).turn(V.FORWARD), List.of(new V(4, 0, 6), new V(-3.6, 0, 7), new V(2.6, 0, 11.4))), new V(0, 1.1, 8.5)), Stand.FEET);
            }
            case "necro_summon_archers" -> {
                int out = NecromancerVfx.Rise.OUT, end = out + 86; V bow = new V(-1.6, 0, 2.2), from = new V(-1.7, 1.55, 2.8);
                Troupe troupe = new Troupe(end);
                Troupe.Dead zombie = troupe.add("zombie", new V(1.6, 0, 2.2), Bones.SMALL), archer = troupe.add("skeleton:bow", bow, Bones.SMALL).facing(new V(.12, 0, 1));
                Anchor[] arrows = {new Anchor(from), new Anchor(from), new Anchor(from)};
                for (Anchor arrow : arrows) arrow.turn(new V(.12, 0, 1));
                Timeline scene = Timeline.of(end).each(t -> {
                    zombie.climb(t, end); archer.climb(t - NecromancerVfx.Rise.STEP, end - NecromancerVfx.Rise.STEP);
                    archer.aims = false;
                    for (int i = 0; i < 3; i++) { int age = t - 32 - i * 20; if (age >= -DRAW && age < 0) archer.aims = true; if (age >= 0) arrows[i].move(from.add(new V(.18 * age, 0, 1.5 * age))); if (age == 6) arrows[i].end(); }
                }).add(0, new NecromancerVfx.Rise(List.of(new NecromancerVfx.Spot(zombie.home, false, true), new NecromancerVfx.Spot(bow, false, false)))).add(0, troupe);
                for (int i = 0; i < 3; i++) scene.add(32 + i * 20, new BonesVfx.Arrow(arrows[i]), from);
                yield new Preview(scene, Stand.FEET);
            }
            case "necro_sacrifice_bones" -> {
                V[] bodies = {new V(-1.9, 0, 3.4), new V(2, 0, 4), new V(0, 0, 5.6)};
                BonesVfx.Harvest harvest = new BonesVfx.Harvest(a);
                List<NecromancerVfx.Charge> charges = new ArrayList<>();
                int step = NecromancerVfx.Blasts.STEP;
                for (int i = 0; i < 3; i++) charges.add(new NecromancerVfx.Charge(new Anchor(bodies[i]), i * step, i < 2));
                Troupe troupe = new Troupe(40);
                List<Troupe.Dead> dead = List.of(troupe.add("zombie", bodies[0], Bones.SMALL), troupe.add("skeleton", bodies[1], Bones.SMALL));
                yield new Preview(Timeline.of(70).each(t -> {
                    for (int i = 0; i < 2; i++) dead.get(i).there = t < NecromancerVfx.Blasts.FUSE + i * step;
                    for (int i = 0; i < 3; i++) if (t == NecromancerVfx.Blasts.FUSE + i * step) harvest.send(bodies[i]);
                }).add(0, troupe)
                        .add(0, new NecromancerVfx.Blasts(new Anchor(V.ZERO).turn(V.FORWARD), charges, 2.8)).add(0, harvest), Stand.FEET);
            }
            default -> null;
        };
    }
}
