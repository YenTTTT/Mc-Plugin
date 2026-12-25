package com.customrpg.talents.series.storm;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Storm is played with two signs. Weapon hits and skills leave the caster's present sign on enemies, and every
 * skill turns that sign over: the same target is first charged and then, by the other sign, discharged. Lightning
 * that leaves a target runs to the nearest enemy of opposite sign and drags the two together.
 */
public final class StormSeries extends SeriesRuntime {
    private static final int FULL = Charges.FULL, MOST = Targeting.MAX_TARGETS;
    /** How far a discharge jumps, what one charge is worth when a weapon hit sets it off, and what a rod adds to a lone one. */
    static final double JUMP = 7, SPARK = .12, EARTHED = 1.5, ROD_REACH = 8;
    /** A player may show 128 models at once; a few are kept for the sign at the hand and the sparks at the heels. */
    private static final int MODELS = 120;
    /** Ticks until a new rod draws its first bolt. */
    private static final int FIRST_BOLT = 22;
    private static final NamespacedKey SWIFT = new NamespacedKey("customrpg", "storm_footwork");

    private static final class Rod { Pole next; long ready; Rod(Pole next, long ready) { this.next = next; this.ready = ready; } }
    private static final class Haste { final Player player; final Anchor heels; final long shown; long until; Haste(Player player, Anchor heels, long shown) { this.player = player; this.heels = heels; this.shown = shown; } }
    final Charges charges = new Charges(new Charges.Link() {
        public LivingEntity partner(Player source, LivingEntity target, Pole wanted) { return nearest(source, target, wanted, JUMP, Set.of()); }
        public boolean show(Player source, VfxRuntime.Effect effect) { return StormSeries.this.show(proc(source, null), source.getLocation(), new Vector(0, 0, 1), effect, VisualStage.ULTIMATE) != null; }
    });
    private final Placed<Rod> rods = placed();
    /** The sign a player's next hit leaves. */
    private final Map<UUID, Pole> hands = new HashMap<>();
    private final Map<UUID, Haste> hastes = new HashMap<>();
    private final Map<UUID, Long> rewarded = new HashMap<>();
    /** Wires tell themselves how many models they use; other effects reserve a number. */
    private record Need(Current wires, int models, long until) {}
    private final Map<UUID, List<Need>> needs = new HashMap<>();

    public StormSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.STORM);
        rods.onTick(this::load);
        active("storm_arc", turning(this::arc)).value("range", 8, 28).value("links", 1, 8).value("leap", 3, 10);
        active("storm_strike", turning(this::strike)).value("range", 8, 28).value("stun", 0, 1.5);
        active("storm_gust", turning(this::gust)).value("range", 3, 10).value("angle", 30, 180).value("slow", 0, .5);
        active("storm_rod", turning(this::rod)).value("range", 6, 24).value("radius", 2, 6).value("interval", 1, 6).value("life", 4, 24).value("rods", 1, 3);
        active("storm_dash", turning(this::dash)).value("distance", 3, 12).value("wire", 6, 24).value("charge", 1, 3);
        active("storm_field", turning(this::field)).value("range", 6, 24).value("radius", 2, 6).value("duration", 2, 8);
        active("storm_flip", turning(this::flip)).value("range", 6, 28);
        ultimate("storm_tempest", turning(this::tempest)).value("radius", 4, 14).value("duration", 4, 12);
        passive("storm_conductor").value("links", 1, 4);
        passive("storm_footwork").value("speed", 0, .3).value("time", 1, 6).value("mana", 0, 6);
        passive("storm_attunement").value("seconds", .2, 2);
    }

    // ---- the two signs

    Pole sign(Player source) { return hands.getOrDefault(source.getUniqueId(), Pole.PLUS); }
    /** Every skill turns the sign of its caster over, once it has really been used. */
    private Executor turning(Executor skill) {
        return cast -> {
            if (!skill.cast(cast)) return false;
            Pole next = sign(cast.source).other();
            hands.put(cast.source.getUniqueId(), next);
            Anchor body = follow(cast, cast.source, 0);
            later(cast, 24, body::end);
            show(cast, cast.source.getLocation(), Targeting.flat(cast.source), new SignVfx.Turn(body, next), VisualStage.STATUS);
            return true;
        };
    }
    /** Leaves charge on a target. Meeting the other sign it sets the target off; a skill that meets its own sign scatters equals. */
    private void charge(Cast cast, Current current, LivingEntity target, Pole pole, int amount, double spark) {
        Pole carried = charges.sign(cast.source, target);
        if (carried == pole.other()) { discharge(cast, current, target, spark); return; }
        charges.add(cast.source, target, pole, amount);
        if (carried == pole && cast.talent != null) repel(cast, current, target, pole);
    }
    private void repel(Cast cast, Current current, LivingEntity target, Pole pole) {
        LivingEntity near = nearest(cast.source, target, pole, 2.6, Set.of());
        if (near == null) return;
        shove(cast, near, target.getLocation(), .42, .16);
        shove(cast, target, near.getLocation(), .42, .16);
        current.apart(body(cast, target), body(cast, near), pole);
    }
    /** The closest other enemy that carries a sign, in sight of this one. */
    private LivingEntity nearest(Player source, LivingEntity from, Pole pole, double reach, Set<UUID> without) {
        return charges.targets(source, pole).stream()
                .filter(t -> !t.equals(from) && !without.contains(t.getUniqueId()) && targeting.enemy(source, t) && t.getLocation().distance(from.getLocation()) <= reach && targeting.clear(Targeting.chest(from), Targeting.chest(t)))
                .min(Comparator.comparingDouble(t -> t.getLocation().distanceSquared(from.getLocation()))).orElse(null);
    }
    /** The charge leaves a target: to enemies of alternating sign as long as it finds one, or into the ground. */
    private void discharge(Cast cast, Current current, LivingEntity target, double spark) {
        Pole pole = charges.sign(cast.source, target);
        if (pole == null) return;
        reward(cast.source);
        run(cast, current, target, pole, charges.take(cast.source, target), spark, 1 + (int) passive(cast.source, "storm_conductor", "links", 0), new HashSet<>(Set.of(target.getUniqueId())));
    }
    private void run(Cast cast, Current current, LivingEntity from, Pole pole, int count, double spark, int jumps, Set<UUID> met) {
        LivingEntity to = jumps <= 0 ? null : nearest(cast.source, from, pole.other(), JUMP, met);
        if (to == null) { if (met.size() == 1) ground(cast, current, from, pole, count, spark); return; }
        boolean first = met.size() == 1;
        met.add(to.getUniqueId());
        int other = charges.take(cast.source, to);
        current.snap(body(cast, from), body(cast, to), pole, Math.max(count, other));
        if (first) hit(cast, from, spark * count);
        hit(cast, to, spark * other);
        attract(from, to);
        if (jumps > 1) later(cast, 2, () -> run(cast, current, to, pole.other(), other, spark, jumps - 1, met));
    }
    /** Nobody to jump to. A rod nearby catches the bolt and throws it back harder than the ground does. */
    private void ground(Cast cast, Current current, LivingEntity target, Pole pole, int count, double spark) {
        Placed.Item<Rod> rod = rods.near(cast.source, target.getLocation(), ROD_REACH).stream().filter(r -> targeting.clear(tip(r), Targeting.chest(target))).findFirst().orElse(null);
        if (rod != null) current.snap(body(cast, target), new Anchor(v(tip(rod))), pole, count);
        else {
            V side = VfxMath.polar(1.1, cast.seed % 360, 0);
            Location floor = targeting.ground(target.getLocation().add(side.x(), .2, side.z()));
            current.earth(body(cast, target), new Anchor(v(floor == null ? target.getLocation() : floor)), pole, count);
        }
        hit(cast, target, spark * count * (rod == null ? 1 : EARTHED));
    }
    private void attract(LivingEntity a, LivingEntity b) {
        Vector way = b.getLocation().toVector().subtract(a.getLocation().toVector()).setY(0);
        double far = way.length();
        if (far < 1.2) return;
        // Each comes a little less than half the way, so they meet and do not fly past each other.
        way.normalize().multiply(Math.min(.8, .03 + far * .078));
        controls.push(a, way.clone().setY(.2));
        controls.push(b, way.clone().multiply(-1).setY(.2));
    }
    /** What a discharge gives back, at most once a second, so a crowd cannot pay for everything at once. */
    private void reward(Player source) {
        if (rewarded.getOrDefault(source.getUniqueId(), 0L) > now()) return;
        rewarded.put(source.getUniqueId(), now() + 20);
        if (knows(source, "storm_attunement")) hasten(source, "storm_strike", passive(source, "storm_attunement", "seconds", 0));
        if (!knows(source, "storm_footwork")) return;
        mana(source, passive(source, "storm_footwork", "mana", 0));
        AttributeInstance speed = source.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed == null) return;
        speed.removeModifier(SWIFT);
        speed.addTransientModifier(new AttributeModifier(SWIFT, passive(source, "storm_footwork", "speed", 0), AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        Haste haste = hastes.get(source.getUniqueId());
        if (haste == null || now() - haste.shown > SignVfx.Spurs.LONGEST / 2) {
            if (haste != null) haste.heels.end();
            hastes.put(source.getUniqueId(), haste = new Haste(source, new Anchor(v(source.getLocation())), now()));
            show(proc(source, "storm_footwork"), source.getLocation(), Targeting.flat(source), new SignVfx.Spurs(haste.heels, SignVfx.Spurs.LONGEST, sign(source)), VisualStage.AMBIENT);
        }
        haste.until = now() + (int) (passive(source, "storm_footwork", "time", 0) * 20);
    }
    private static void slowDown(Haste haste) {
        haste.heels.end();
        AttributeInstance speed = haste.player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(SWIFT);
    }

    // ---- wires and rods

    /** Wires that start near the caster; patience is how long they wait for the next bolt. */
    private Current current(Cast cast, int patience) { return current(cast, cast.source.getLocation(), patience); }
    private Current current(Cast cast, Location at, int patience) {
        Current[] made = new Current[1];
        made[0] = new Current(patience, () -> left(cast.source, made[0]));
        needs.computeIfAbsent(cast.source.getUniqueId(), id -> new ArrayList<>()).add(new Need(made[0], 0, now() + made[0].duration()));
        show(cast, at, Targeting.flat(cast.source), made[0]);
        return made[0];
    }
    /** Keeps models free for what a skill shows besides its lightning. */
    private void reserve(Cast cast, int models, int ticks) { needs.computeIfAbsent(cast.source.getUniqueId(), id -> new ArrayList<>()).add(new Need(null, models, now() + ticks)); }
    /** What the other effects of a player leave for one set of wires. */
    private int left(Player source, Current own) {
        int left = MODELS - charges.models(source) - rods.of(source).size() * StormVfx.Stake.MODELS;
        for (Need need : needs.getOrDefault(source.getUniqueId(), List.of())) if (need.wires != own) left -= need.wires == null ? need.models : need.wires.used();
        return left;
    }
    /** Stays on a body as long as lightning can still touch it. */
    private Anchor body(Cast cast, LivingEntity target) {
        Anchor anchor = follow(cast, target, target.getHeight() * .55).move(v(Targeting.chest(target)));
        anchor.value = target.getHeight();
        later(cast, 30, anchor::end);
        return anchor;
    }
    private static Location tip(Placed.Item<Rod> rod) { return rod.at.clone().add(0, StormVfx.Stake.TIP, 0); }
    /** Room above a place, so lightning starts below a ceiling and not inside it. */
    private double sky(Location at, double wanted) { return Math.max(2.6, targeting.reach(at.clone().add(0, .5, 0), new Vector(0, 1, 0), wanted)); }

    // ---- skills

    private boolean arc(Cast cast) {
        LivingEntity first = targeting.aim(cast.source, cast.value("range"));
        if (first == null) return noTarget(cast.source);
        Vector look = Targeting.flat(cast.source);
        Location hand = cast.source.getLocation().add(look.clone().multiply(.9)).add(-look.getZ() * .4, 1.05, look.getX() * .4);
        leap(cast, current(cast, 10), new Anchor(v(hand)), first, sign(cast.source), cast.count("links") + (int) passive(cast.source, "storm_conductor", "links", 0), new HashSet<>(), false);
        return true;
    }
    /** One jump of the arc. The sign changes from body to body, so a second arc finds opposite charges everywhere. */
    private void leap(Cast cast, Current current, Anchor from, LivingEntity to, Pole pole, int left, Set<UUID> met, boolean returned) {
        Anchor end = body(cast, to);
        boolean first = met.isEmpty();
        if (first) current.cast(from, end, pole); else current.leap(from, end, pole);
        later(cast, Current.TRAVEL + 1, () -> {
            met.add(to.getUniqueId());
            if (hit(cast, to, cast.power() * (first ? 1 : SECONDARY))) charge(cast, current, to, pole, 1, cast.power() * .15);
            if (left <= 1) return;
            LivingEntity next = onward(cast, Targeting.chest(to), cast.value("leap"), pole.other(), met);
            if (next != null) { leap(cast, current, end, next, pole.other(), left - 1, met, returned); return; }
            // Nobody in reach: a rod carries the arc on, or throws it back once at the one it came from.
            Placed.Item<Rod> rod = returned ? null : rods.near(cast.source, to.getLocation(), ROD_REACH).stream().filter(r -> targeting.clear(tip(r), Targeting.chest(to))).findFirst().orElse(null);
            if (rod == null) return;
            LivingEntity beyond = onward(cast, tip(rod), ROD_REACH, pole.other(), met);
            Anchor top = new Anchor(v(tip(rod)));
            current.leap(end, top, pole);
            LivingEntity goal = beyond == null ? to : beyond;
            later(cast, Current.TRAVEL, () -> { if (!goal.isDead()) leap(cast, current, top, goal, pole.other(), beyond == null ? 1 : left - 1, met, true); });
        });
    }
    /** The next body for an arc: opposite charges first, then whoever is closest. */
    private LivingEntity onward(Cast cast, Location from, double reach, Pole arriving, Set<UUID> met) {
        return targeting.around(cast.source, from.clone().subtract(0, .6, 0), reach, 5).stream().filter(t -> !met.contains(t.getUniqueId()))
                .min(Comparator.<LivingEntity>comparingInt(t -> charges.sign(cast.source, t) == arriving.other() ? 0 : 1).thenComparingDouble(t -> t.getLocation().distanceSquared(from))).orElse(null);
    }

    private boolean strike(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, cast.value("range"));
        if (target == null) return noTarget(cast.source);
        Pole carried = charges.sign(cast.source, target), ground = carried == null ? sign(cast.source) : carried;
        Anchor mark = follow(cast, target, 0);
        mark.value = charges.count(cast.source, target);
        reserve(cast, 36, StormVfx.Thunderbolt.FALL + 12);
        show(cast, target.getLocation(), Targeting.flat(cast.source), new StormVfx.Thunderbolt(mark, ground.other(), sky(target.getLocation(), 12)));
        later(cast, StormVfx.Thunderbolt.FALL + 1, () -> {
            int count = charges.take(cast.source, target);
            mark.value = count;
            later(cast, 24, mark::end);
            if (!hit(cast, target, cast.power() * (.4 + .2 * count))) return;
            if (count > 0) reward(cast.source);
            if (count >= FULL) controls.stun(cast.source, target, cast.ticks("stun"));
        });
        return true;
    }

    private boolean gust(Cast cast) {
        double range = cast.value("range"), angle = cast.value("angle");
        Pole pole = sign(cast.source);
        Vector facing = Targeting.flat(cast.source);
        Location eye = cast.source.getEyeLocation();
        show(cast, new MagnetVfx.Gust(pole, range, angle));
        Current current = current(cast, 24);
        reserve(cast, 40, MagnetVfx.Gust.KICK + 14);
        Set<LivingEntity> seen = new HashSet<>();
        every(cast, MagnetVfx.Gust.KICK + 1, 2, 5, i -> {
            for (LivingEntity target : targeting.cone(cast.source, eye, facing, range * MagnetVfx.Gust.front(i * 2), angle)) {
                if (!seen.add(target) || !hit(cast, target, cast.power() * (seen.size() == 1 ? 1 : SECONDARY))) continue;
                if (charges.sign(cast.source, target) == pole.other()) {
                    // Opposites come: the bolt hooks them and lays them at the caster's feet.
                    Location feet = cast.source.getLocation().add(Targeting.flat(cast.source).multiply(1.8));
                    Vector way = feet.toVector().subtract(target.getLocation().toVector()).setY(0);
                    current.snap(body(cast, target), new Anchor(v(cast.source.getLocation().add(facing.clone().multiply(1.9)).add(0, .85, 0))), pole.other(), 2);
                    if (way.length() > .6) controls.push(target, way.multiply(Math.min(1.15, way.length() * .19) / way.length()).setY(.24));
                    controls.slow(cast.source, target, cast.value("slow"), 40);
                } else {
                    charges.add(cast.source, target, pole, 1);
                    shove(cast, target, cast.source.getLocation(), .55 + .2 * charges.count(cast.source, target), .3);
                }
            }
        });
        return true;
    }

    private boolean rod(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        Pole first = sign(cast.source);
        Placed.Item<Rod> rod = rods.add(cast, at, new Rod(first, now() + FIRST_BOLT), cast.count("rods"), cast.ticks("life"));
        show(cast, at, Targeting.flat(cast.source), new StormVfx.Stake(rod.anchor, first, cast.value("radius"), sky(at, 11), cast.ticks("life")));
        return true;
    }
    /** A rod loads by itself and keeps its bolt until somebody comes near. */
    private void load(Placed.Item<Rod> rod) {
        rod.anchor.value = Math.clamp(1 - (rod.data.ready - now()) / (double) rod.cast.ticks("interval"), 0, 1);
        if (rod.data.ready > now()) return;
        List<LivingEntity> near = targeting.around(rod.cast.source, rod.at, rod.cast.value("radius"), 4);
        if (!near.isEmpty()) draw(rod, near);
    }
    private void draw(Placed.Item<Rod> rod, List<LivingEntity> near) {
        Cast cast = rod.cast;
        Pole pole = rod.data.next;
        rod.data.next = pole.other(); rod.data.ready = now() + cast.ticks("interval");
        rod.anchor.value = 0; rod.anchor.phase++;
        Current current = current(cast, rod.at, 12);
        reserve(cast, 20, 10);
        double share = cast.power() / (1 + Math.max(0, cast.ticks("life") - FIRST_BOLT) / cast.ticks("interval"));
        Anchor top = new Anchor(v(tip(rod)));
        for (int i = 0; i < near.size(); i++) {
            LivingEntity target = near.get(i);
            if (i < 5) current.leap(top, body(cast, target), pole);
            if (hit(cast, target, share * .8 * (i == 0 ? 1 : SECONDARY))) charge(cast, current, target, pole, 1, cast.power() * .05);
        }
    }

    private boolean dash(Cast cast) {
        Pole pole = sign(cast.source);
        Vector way = Targeting.flat(cast.source);
        double distance = cast.value("distance");
        Placed.Item<Rod> rod = aimed(cast.source, cast.value("wire"));
        if (rod != null) {
            way = rod.at.toVector().subtract(cast.source.getLocation().toVector()).setY(0);
            distance = Math.max(1, way.length() - 1.3);
        }
        Location goal = targeting.slide(cast.source, way, distance);
        if (goal == null) return refuse(cast.source, "前面被擋住了。");
        double length = goal.distance(cast.origin);
        int ticks = Math.max(4, (int) Math.ceil(length / 2.1));
        show(cast, cast.source.getLocation(), way, new StormVfx.Dash(length, ticks, pole));
        Current current = current(cast, 30);
        reserve(cast, 45, ticks + 8);
        Set<LivingEntity> seen = new HashSet<>();
        return rush(cast, way, distance, ticks, at -> {
            for (LivingEntity target : targeting.around(cast.source, at, StormVfx.Dash.SWING + .75, 2)) {
                if (!seen.add(target) || !hit(cast, target, cast.power() * (seen.size() == 1 ? 1 : SECONDARY))) continue;
                charge(cast, current, target, pole, cast.count("charge"), cast.power() * .15);
            }
        }, () -> {
            if (rod == null || rod.gone() || rod.at.distance(cast.source.getLocation()) > 4) return;
            List<LivingEntity> near = targeting.around(cast.source, rod.at, rod.cast.value("radius"), 4);
            if (!near.isEmpty()) draw(rod, near);
        });
    }
    /** The own rod a player looks at, with a little help. */
    private Placed.Item<Rod> aimed(Player source, double range) {
        Vector look = Targeting.flat(source);
        Location eye = source.getEyeLocation();
        Placed.Item<Rod> best = null; double closest = Math.cos(Math.toRadians(14));
        for (Placed.Item<Rod> rod : rods.near(source, source.getLocation(), range)) {
            Vector way = rod.at.toVector().subtract(source.getLocation().toVector()).setY(0);
            if (way.length() < 2.5 || !targeting.clear(eye, tip(rod))) continue;
            double along = way.normalize().dot(look);
            if (along > closest) { closest = along; best = rod; }
        }
        return best;
    }

    private boolean field(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius");
        int life = cast.ticks("duration"), beats = Math.max(1, life / 20), meet = MagnetVfx.Field.RISE + life;
        show(cast, at, Targeting.flat(cast.source), new MagnetVfx.Field(radius, life));
        Current current = current(cast, at, 50);
        reserve(cast, 42, meet + 10);
        every(cast, MagnetVfx.Field.RISE + 1, 2, life / 2, i -> {
            List<LivingEntity> inside = targeting.around(cast.source, at, radius, 3);
            if (i % 10 == 0) beat(cast, current, inside, cast.power() * .5 / beats);
            gather(cast, current, inside);
        });
        later(cast, meet - MagnetVfx.Field.SLAM + 2, () -> { for (LivingEntity target : targeting.around(cast.source, at, radius, 3)) toward(target, at, .2, .12); });
        later(cast, meet + 1, () -> { for (LivingEntity target : hitAll(cast, targeting.around(cast.source, at, radius, 3), cast.power() * .3)) toward(target, at, .16, .3); });
        return true;
    }
    /** Once a second the field touches everyone: who carries nothing gets the rarer sign, who finds no partner goes off alone. */
    private void beat(Cast cast, Current current, List<LivingEntity> inside, double k) {
        int balance = 0;
        for (LivingEntity target : inside) { Pole pole = charges.sign(cast.source, target); balance += pole == Pole.PLUS ? 1 : pole == Pole.MINUS ? -1 : 0; }
        for (int i = 0; i < inside.size(); i++) {
            LivingEntity target = inside.get(i);
            if (!hit(cast, target, i == 0 ? k : k * SECONDARY)) continue;
            Pole carried = charges.sign(cast.source, target);
            if (carried == null) {
                Pole given = balance > 0 ? Pole.MINUS : Pole.PLUS;
                balance += given == Pole.PLUS ? 1 : -1;
                charges.add(cast.source, target, given, 1);
            } else if (nearest(cast.source, target, carried.other(), JUMP, Set.of()) == null) discharge(cast, current, target, cast.power() * .08);
        }
    }
    /** Opposites slide together and spark when they touch. */
    private void gather(Cast cast, Current current, List<LivingEntity> inside) {
        for (LivingEntity target : inside) {
            Pole pole = charges.sign(cast.source, target);
            if (pole == null) continue;
            LivingEntity other = inside.stream().filter(t -> charges.sign(cast.source, t) == pole.other()).min(Comparator.comparingDouble(t -> t.getLocation().distanceSquared(target.getLocation()))).orElse(null);
            if (other == null) continue;
            if (target.getLocation().distance(other.getLocation()) <= 1.7) discharge(cast, current, target, cast.power() * .08);
            else toward(target, other.getLocation(), .19, Math.min(0, target.getVelocity().getY()));
        }
    }
    private void toward(LivingEntity target, Location goal, double strength, double lift) {
        Vector way = goal.toVector().subtract(target.getLocation().toVector()).setY(0);
        double far = way.length();
        if (far > .4) controls.push(target, way.multiply(Math.min(strength, far * .3) / far).setY(lift));
    }

    private boolean flip(Cast cast) {
        record Held(LivingEntity target, Pole pole, int count) {}
        List<Held> held = charges.targets(cast.source, null).stream()
                .filter(t -> targeting.enemy(cast.source, t) && t.getLocation().distance(cast.origin) <= cast.value("range"))
                .map(t -> new Held(t, charges.sign(cast.source, t), charges.count(cast.source, t)))
                .sorted(Comparator.<Held>comparingInt(h -> -h.count).thenComparingDouble(h -> h.target.getLocation().distanceSquared(cast.origin))).limit(MOST).toList();
        if (held.isEmpty()) return refuse(cast.source, "附近沒有帶電的敵人。");
        held.forEach(h -> charges.take(cast.source, h.target));
        // Neighbours form pairs. Of two equal signs one turns a little later than the other, and for that moment they are opposites.
        List<Held> open = new ArrayList<>(held), order = new ArrayList<>();
        List<SignVfx.Coin> coins = new ArrayList<>();
        List<Runnable> bolts = new ArrayList<>();
        Current current = current(cast, 40);
        reserve(cast, 26, SignVfx.Flip.TURN + 12);
        while (!open.isEmpty()) {
            Held a = open.removeFirst();
            Held b = open.stream().filter(h -> h.target.getLocation().distance(a.target.getLocation()) <= JUMP + 3 && targeting.clear(Targeting.chest(a.target), Targeting.chest(h.target)))
                    .min(Comparator.comparingDouble(h -> h.target.getLocation().distanceSquared(a.target.getLocation()))).orElse(null);
            coins.add(coin(cast, a.target, a.pole, a.count, 0)); order.add(a);
            if (b != null) { open.remove(b); order.add(b); coins.add(coin(cast, b.target, b.pole, b.count, a.pole == b.pole ? 4 : 0)); }
            bolts.add(() -> {
                if (b == null) { ground(cast, current, a.target, a.pole.other(), a.count, 0); return; }
                current.snap(body(cast, a.target), body(cast, b.target), a.pole.other(), Math.max(a.count, b.count));
                attract(a.target, b.target);
            });
        }
        show(cast, new SignVfx.Flip(coins, false));
        later(cast, SignVfx.Flip.TURN + 1, () -> {
            reward(cast.source);
            bolts.forEach(Runnable::run);
            double each = cast.power() / FULL;
            for (int i = 0; i < order.size(); i++) hit(cast, order.get(i).target, each * order.get(i).count * (i == 0 ? 1 : SECONDARY));
            // What is left over carries the other sign now.
            later(cast, 8, () -> { for (Held h : order) if (charges.sign(cast.source, h.target) == null && targeting.enemy(cast.source, h.target)) charges.add(cast.source, h.target, h.pole.other(), 1); });
        });
        return true;
    }
    private SignVfx.Coin coin(Cast cast, LivingEntity target, Pole before, int count, int late) {
        Anchor head = follow(cast, target, target.getHeight()).move(v(target.getLocation().add(0, target.getHeight(), 0)));
        later(cast, 40, head::end);
        return new SignVfx.Coin(head, before, count, late);
    }

    private boolean tempest(Cast cast) {
        int life = cast.ticks("duration"), volleys = life / Cloud.GAP, release = Cloud.GATHER + life;
        double radius = cast.value("radius");
        Player source = cast.source;
        Pole[] sign = {sign(source)};
        Anchor cloud = new Anchor(v(source.getLocation()));
        cloud.value = height(source);
        // It hangs on the caster like a kite: it follows, but a little late. What it burns at the end stays where it is.
        every(cast, 1, 1, release, i -> { cloud.move(cloud.at().lerp(v(source.getLocation()), .16)); cloud.value += (height(source) - cloud.value) * .1; });
        show(cast, source.getLocation(), Targeting.flat(source), new Cloud(cloud, sign[0], radius, release));
        Current current = current(cast, 60);
        reserve(cast, 56, release + 14);
        Map<UUID, Long> struck = new HashMap<>();
        every(cast, Cloud.GATHER + 1, Cloud.GAP, volleys, i -> {
            List<LivingEntity> near = new ArrayList<>(below(source, cloud, radius));
            if (near.isEmpty()) return;
            near.sort(Comparator.<LivingEntity>comparingLong(t -> struck.getOrDefault(t.getUniqueId(), -1L)).thenComparingInt(t -> charges.sign(source, t) == null ? 1 : 0));
            cloud.turn(v(near.getFirst().getLocation()).sub(cloud.at()).scale(new V(1, 0, 1)));
            cloud.phase++;
            for (int j = 0; j < Math.min(2, near.size()); j++) {
                LivingEntity target = near.get(j);
                struck.put(target.getUniqueId(), now());
                current.fall(base(cloud, target), body(cast, target), sign[0], 2);
                if (hit(cast, target, cast.power() * .6 / volleys * (j == 0 ? 1 : SECONDARY))) charge(cast, current, target, sign[0], 1, cast.power() * .015);
            }
            sign[0] = sign[0].other();
        });
        later(cast, release + 1, () -> {
            List<LivingEntity> all = hitAll(cast, below(source, cloud, radius), cast.power() * .35);
            for (int i = 0; i < all.size(); i++) {
                LivingEntity target = all.get(i);
                controls.stun(source, target, 20);
                charges.take(source, target);
                if (i < 10) current.fall(base(cloud, target), body(cast, target), i % 2 == 0 ? Pole.PLUS : Pole.MINUS, 3);
            }
        });
        return true;
    }
    private double height(Player source) { return Math.clamp(targeting.reach(source.getEyeLocation(), new Vector(0, 1, 0), 6) + .4, 2.8, 5.2); }
    private List<LivingEntity> below(Player source, Anchor cloud, double radius) { return targeting.around(source, new Location(source.getWorld(), cloud.at().x(), source.getLocation().getY(), cloud.at().z()), radius, 7); }
    /** A bolt leaves the cloud at the edge next to its target, so it does not cross the view of the caster below. */
    private static Anchor base(Anchor cloud, LivingEntity target) {
        V way = v(target.getLocation()).sub(cloud.at()).scale(new V(1, 0, 1));
        return new Anchor(cloud.at().add(way.length() < Cloud.RIM ? way : way.unit().mul(Cloud.RIM)).add(new V(0, cloud.value + .3, 0)));
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (!invested(source)) return;
        Cast cast = proc(source, null);
        Pole pole = sign(source);
        // Only a discharge needs lightning; a hit that merely charges shows the sign and nothing else.
        boolean meets = charges.sign(source, target) == pole.other();
        charge(cast, meets ? current(cast, 6) : null, target, pole, 1, SPARK);
    }
    @Override public String gauge(Player player) { return invested(player) ? "§7下一擊 " + sign(player).text : null; }
    @Override protected void onTick(long now) {
        charges.tick(now);
        hastes.values().removeIf(haste -> {
            if (haste.until <= now) { slowDown(haste); return true; }
            haste.heels.move(v(haste.player.getLocation())).turn(v(Targeting.flat(haste.player)));
            return false;
        });
        for (List<Need> list : needs.values()) list.removeIf(need -> need.until <= now);
        if (now % 200 == 0) { rewarded.values().removeIf(at -> at <= now); needs.values().removeIf(List::isEmpty); }
    }
    @Override protected void onCancel(Player player) {
        charges.cancel(player); hands.remove(player.getUniqueId()); needs.remove(player.getUniqueId());
        Haste haste = hastes.remove(player.getUniqueId());
        if (haste != null) slowDown(haste);
    }
    @Override protected void onForget(LivingEntity target) { charges.forget(target); }
    @Override protected void onClear() { charges.clear(); hastes.values().forEach(StormSeries::slowDown); hastes.clear(); hands.clear(); rewarded.clear(); needs.clear(); }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) {
        Anchor a = new Anchor(V.ZERO);
        Current wires = Current.staged(skill.equals("storm_tempest") ? 28 : skill.equals("storm_flip") ? 34 : skill.equals("storm_attunement") ? 48 : 60);
        return switch (skill) {
            case "storm_arc" -> {
                V[] stops = {new V(-.4, 1.05, .9), new V(-1.6, 1, 4.6), new V(2.4, 1, 4), new V(.4, 1, 7.8), new V(4.4, 1, 7)};
                yield new Preview(Timeline.of(40).each(t -> { for (int i = 1; i < stops.length; i++) if (t == (i - 1) * (Current.TRAVEL + 1)) { Anchor from = new Anchor(stops[i - 1]), to = new Anchor(stops[i]); if (i == 1) wires.cast(from, to, Pole.PLUS); else wires.leap(from, to, i % 2 == 1 ? Pole.PLUS : Pole.MINUS); } }).add(0, wires), Stand.FEET);
            }
            case "storm_strike" -> new Preview(Timeline.of(50).each(t -> a.value = 3).add(0, new StormVfx.Thunderbolt(a, Pole.MINUS, 12)), Stand.AHEAD);
            case "storm_gust" -> new Preview(new MagnetVfx.Gust(Pole.PLUS, 7, 100), Stand.FEET);
            case "storm_rod" -> new Preview(Timeline.of(130).each(t -> { a.value = Math.clamp((t < 20 ? t + 40 : (t - 20) % 60) / 60.0, 0, 1); a.phase = t < 20 ? 0 : 1 + (t - 20) / 60; }).add(0, new StormVfx.Stake(a, Pole.PLUS, 3.5, 11, 110)), Stand.AHEAD);
            case "storm_dash" -> new Preview(new StormVfx.Dash(8, 4, Pole.PLUS), Stand.FEET);
            case "storm_field" -> new Preview(new MagnetVfx.Field(4, 80), Stand.AHEAD);
            case "storm_flip" -> {
                Anchor[] heads = {new Anchor(new V(3, 1.8, 4)), new Anchor(new V(-2, 1.8, 5)), new Anchor(new V(.5, 1.8, 7)), new Anchor(new V(-3.5, 1.8, 8))};
                yield new Preview(Timeline.of(40).each(t -> { if (t == SignVfx.Flip.TURN) { wires.snap(low(heads[0]), low(heads[2]), Pole.MINUS, 3); wires.snap(low(heads[1]), low(heads[3]), Pole.MINUS, 3); } })
                        .add(0, new SignVfx.Flip(List.of(new SignVfx.Coin(heads[0], Pole.PLUS, 3, 0), new SignVfx.Coin(heads[1], Pole.PLUS, 2, 0), new SignVfx.Coin(heads[2], Pole.PLUS, 3, 4), new SignVfx.Coin(heads[3], Pole.PLUS, 1, 4)), true)).add(0, wires), Stand.FEET);
            }
            case "storm_tempest" -> {
                V[] targets = {new V(4, 1, 5), new V(-3.5, 1, 6), new V(0, 1, 8)};
                yield new Preview(Timeline.of(156).each(t -> {
                    a.value = 5.2;
                    if (t >= Cloud.GATHER && t < 120 && (t - Cloud.GATHER) % Cloud.GAP == 0) {
                        Pole pole = a.phase++ % 2 == 0 ? Pole.PLUS : Pole.MINUS;
                        a.turn(targets[a.phase % 3].scale(new V(1, 0, 1)));
                        for (int i = 0; i < 2; i++) wires.fall(edge(targets[(a.phase + i) % 3]), new Anchor(targets[(a.phase + i) % 3]), pole, 2);
                    }
                    if (t == 120) for (int i = 0; i < 3; i++) wires.fall(edge(targets[i]), new Anchor(targets[i]), i % 2 == 0 ? Pole.PLUS : Pole.MINUS, 3);
                }).add(0, Cloud.small(a, Pole.PLUS, 10, 120)).add(0, wires), Stand.FEET);
            }
            case "storm_conductor" -> new Preview(Timeline.of(30).each(t -> { V[] s = {new V(-3, 1, 0), new V(-1, 1, 1.5), new V(1, 1, -.5), new V(3, 1, 1)}; if (t % 2 == 0 && t < 6) wires.snap(new Anchor(s[t / 2]), new Anchor(s[t / 2 + 1]), t / 2 % 2 == 0 ? Pole.PLUS : Pole.MINUS, 2); }).add(0, wires), Stand.AHEAD);
            case "storm_attunement" -> {
                // Opposite charges strain toward each other until a spark sets them off.
                SignVfx.Sign left = new SignVfx.Sign(3).at(new V(1.9, 0, 0), Pole.PLUS, 3), right = new SignVfx.Sign(5).at(new V(-1.9, 0, .5), Pole.MINUS, 2);
                left.partner = right; right.partner = left;
                List<SignVfx.Sign> signs = new ArrayList<>(List.of(left, right));
                yield new Preview(Timeline.of(90).each(t -> { left.since = right.since = t; if (t == 60) { signs.clear(); wires.snap(new Anchor(left.at.add(new V(0, 1, 0))), new Anchor(right.at.add(new V(0, 1, 0))), Pole.PLUS, 3); } })
                        .add(0, new SignVfx.Signs(new Anchor(V.ZERO), signs, new V(0, 0, -6))).add(0, wires), Stand.AHEAD);
            }
            case "storm_footwork" -> new Preview(new SignVfx.Spurs(a, 50, Pole.PLUS), Stand.FEET);
            default -> null;
        };
    }
    private static Anchor edge(V target) { return new Anchor(target.scale(new V(1, 0, 1)).unit().mul(Cloud.RIM).add(new V(0, 5.5, 0))); }
    private static Anchor low(Anchor head) { return new Anchor(head.at().add(new V(0, -.8, 0))); }
}
