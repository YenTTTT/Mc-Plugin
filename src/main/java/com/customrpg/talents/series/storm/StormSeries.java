package com.customrpg.talents.series.storm;

import com.customrpg.talents.*;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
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
    /** From how far a thrown enemy can still be pulled back. */
    private static final double PULL_REACH = 16;
    /** Shares of the power of the whirlwind: every rubbing, and what all three charges are worth when it lets go. */
    private static final double RUB = .22, RELEASE = .34;
    /** Share of the power in one bolt of the cloud, and in each charge that it sets off. */
    private static final double BOLT = .17, STATIC = .04;
    /** Ticks after which the cloud answers a second blow, and how far below itself it can strike. */
    private static final int ANSWER = 20;
    private static final double DROP = 7;
    /** What a caster keeps who gives the surge away, and how far its second spark leaps. */
    private static final double KEPT = .5, LEAP = 8;
    /** Ticks until a new rod draws its first bolt. */
    private static final int FIRST_BOLT = 22;
    /** Ticks between two strokes of the ball, and the share of its power that is kept for the end. */
    static final int BEAT = 10;
    static final double BURST = .4;
    private static final NamespacedKey SWIFT = new NamespacedKey("customrpg", "storm_footwork");

    private static final class Rod {
        Pole next; long ready; StormVfx.Stake stake;
        /** When it can take the next blow, and whether the last one still sits in it. */
        long earthed; boolean loaded;
        Rod(Pole next, long ready) { this.next = next; this.ready = ready; }
    }
    private static final class Haste { final Player player; final Anchor heels; final long shown; long until; Haste(Player player, Anchor heels, long shown) { this.player = player; this.heels = heels; this.shown = shown; } }
    final Charges charges = new Charges(new Charges.Link() {
        public LivingEntity partner(Player source, LivingEntity target, Pole wanted) { return nearest(source, target, wanted, JUMP, Set.of()); }
        public boolean show(Player source, VfxRuntime.Effect effect) { return StormSeries.this.show(proc(source, null), source.getLocation(), new Vector(0, 0, 1), effect, VisualStage.ULTIMATE) != null; }
    });
    private final Placed<Rod> rods = placed();
    /** Rods that also take blows for friends, whoever they belong to. */
    private final List<Placed.Item<Rod>> grounded = new ArrayList<>();
    /** The sign a player's next hit leaves. */
    private final Map<UUID, Pole> hands = new HashMap<>();
    private final Map<UUID, Haste> hastes = new HashMap<>();
    private final Map<UUID, Long> rewarded = new HashMap<>();
    private final Map<UUID, Ball> balls = new HashMap<>();
    private final Map<UUID, Cloud> clouds = new HashMap<>();
    /** By the player who strikes faster, who is not always the one who cast it. */
    private final Map<UUID, Surge> surges = new HashMap<>();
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
        active("storm_ball", turning(this::ball)).value("life", 2, 8).value("speed", 1, 6).value("reach", 2, 6).value("split", 1, 5).value("burst", 1.5, 4);
        active("storm_flip", turning(this::flip)).value("range", 6, 28);
        active("storm_whirl", turning(this::whirl)).value("radius", 4, 8).value("life", 1, 5);
        active("storm_cloud", turning(this::cloud)).value("range", 8, 28).value("life", 4, 12).value("interval", 1, 4).value("bolts", 3, 8).value("drift", 4, 16);
        active("storm_surge", turning(this::surge)).value("range", 6, 24).value("life", 4, 12).value("haste", 0, .4).value("speed", 0, .3);
        ultimate("storm_unity", turning(this::unity)).value("range", 12, 28).value("empty", .2, 1).value("each", 0, .1).value("most", 0, .5);
        passive("storm_conductor").value("links", 1, 4);
        passive("storm_footwork").value("speed", 0, .3).value("time", 1, 6).value("mana", 0, 6);
        passive("storm_attunement").value("seconds", .2, 2);
        passive("storm_gust_pull").value("window", 1, 4).value("power", 0, .3);
        passive("storm_rod_ground").value("interval", 2, 8).value("reach", 3, 10).value("share", 0, .6).value("more", 0, .6);
        passive("storm_dash_twice").value("window", 1, 5).value("power", 0, .3);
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
        // Noted at once: after a split two arcs are on their way and must not choose the same body.
        met.add(to.getUniqueId());
        if (first) current.cast(from, end, pole); else current.leap(from, end, pole);
        split(cast, current, from.at(), end.at(), pole, left, met);
        later(cast, Current.TRAVEL + 1, () -> {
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
    /** An arc that passes the caster's own ball divides there. The new one has as many jumps left as the old one. */
    private void split(Cast cast, Current current, V from, V to, Pole pole, int left, Set<UUID> met) {
        Ball ball = balls.get(cast.source.getUniqueId());
        if (ball == null || met.contains(ball.id) || left <= 1) return;
        V way = to.sub(from), at = v(ball.at);
        double along = way.length() < 1e-6 ? 0 : Math.clamp(at.sub(from).dot(way) / way.dot(way), 0, 1);
        if (at.sub(from.add(way.mul(along))).length() > ball.cast.value("split")) return;
        LivingEntity next = onward(cast, ball.at, cast.value("leap"), pole, met);
        if (next == null) return;
        met.add(ball.id);
        ball.anchor.phase++;
        leap(cast, current, new Anchor(at), next, pole, left - 1, met, true);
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
        List<LivingEntity> thrown = new ArrayList<>();
        boolean[] back = {false}, offered = {false};
        every(cast, MagnetVfx.Gust.KICK + 1, 2, 5, i -> {
            if (back[0]) return;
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
                    thrown.add(target);
                }
            }
            if (i < 2 || offered[0] || thrown.isEmpty() || !knows(cast.source, "storm_gust_pull")) return;
            offered[0] = true;
            again(cast, (int) (passive(cast.source, "storm_gust_pull", "window", 0) * 20), () -> { back[0] = true; pull(cast, thrown, pole); });
        });
        return true;
    }
    /** The hand holds the other sign now, and whoever was thrown comes back to it. */
    private void pull(Cast cast, List<LivingEntity> thrown, Pole pole) {
        Player source = cast.source;
        hands.put(source.getUniqueId(), pole.other());
        List<LivingEntity> coming = thrown.stream().filter(t -> targeting.enemy(source, t) && t.getLocation().distance(source.getLocation()) <= PULL_REACH && targeting.clear(source.getEyeLocation(), Targeting.chest(t)))
                .sorted(Comparator.comparingDouble(t -> t.getLocation().distanceSquared(source.getLocation()))).toList();
        reserve(cast, MagnetVfx.Pull.MODELS, MagnetVfx.Pull.LIFE);
        show(cast, new MagnetVfx.Pull(pole.other(), coming.stream().mapToDouble(t -> t.getLocation().distance(source.getLocation())).max().orElse(5), cast.value("angle")));
        Current current = current(cast, 14);
        later(cast, MagnetVfx.Pull.GRIP, () -> {
            double k = cast.power() * passive(source, "storm_gust_pull", "power", 0);
            Anchor magnet = new Anchor(v(source.getLocation().add(Targeting.flat(source).multiply(1.6)).add(0, .8, 0)));
            for (int i = 0; i < coming.size(); i++) {
                LivingEntity target = coming.get(i);
                if (i < 5) current.cast(magnet, body(cast, target), pole.other());
                if (!hit(cast, target, i == 0 ? k : k * SECONDARY)) continue;
                if (charges.sign(source, target) != pole.other()) charges.add(source, target, pole, 1);
            }
            Set<LivingEntity> there = new HashSet<>();
            every(cast, 1, 1, 14, i -> {
                Location feet = source.getLocation().add(Targeting.flat(source).multiply(1.8));
                for (LivingEntity target : coming) {
                    if (there.contains(target) || !targeting.enemy(source, target)) continue;
                    Vector way = feet.toVector().subtract(target.getLocation().toVector()).setY(0);
                    double far = way.length();
                    if (far < .9) { there.add(target); controls.push(target, new Vector(0, 0, 0)); continue; }
                    controls.push(target, way.multiply(Math.min(1, .12 + far * .3) / far).setY(i < 3 ? .12 : -.05));
                }
            });
        });
    }

    private boolean rod(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range"));
        if (at == null) return noGround(cast.source);
        Pole first = sign(cast.source);
        Placed.Item<Rod> rod = rods.add(cast, at, new Rod(first, now() + FIRST_BOLT), cast.count("rods"), cast.ticks("life"));
        boolean grounds = knows(cast.source, "storm_rod_ground");
        rod.data.stake = new StormVfx.Stake(rod.anchor, first, cast.value("radius"), sky(at, 11), cast.ticks("life"), grounds);
        if (grounds) { rod.data.earthed = now() + 10; grounded.add(rod); }
        show(cast, at, Targeting.flat(cast.source), rod.data.stake);
        return true;
    }
    /** A rod loads by itself and keeps its bolt until somebody comes near. */
    private void load(Placed.Item<Rod> rod) {
        rod.anchor.value = Math.clamp(1 - (rod.data.ready - now()) / (double) rod.cast.ticks("interval"), 0, 1);
        rod.data.stake.waits = rod.data.earthed <= now(); rod.data.stake.loaded = rod.data.loaded;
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
        double share = .8 * cast.power() / (1 + Math.max(0, cast.ticks("life") - FIRST_BOLT) / cast.ticks("interval"));
        if (rod.data.loaded) { share *= 1 + passive(cast.source, "storm_rod_ground", "more", 0); rod.data.loaded = false; }
        Anchor top = new Anchor(v(tip(rod)));
        for (int i = 0; i < near.size(); i++) {
            LivingEntity target = near.get(i);
            if (i < 5) current.leap(top, body(cast, target), pole);
            if (hit(cast, target, share * (i == 0 ? 1 : SECONDARY))) charge(cast, current, target, pole, 1, cast.power() * .05);
        }
    }

    /** A blow against somebody near a rod goes into the ground through it, and the rod keeps some of it for its next bolt. */
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        if (attacker == null || attacker.equals(victim) || event.isCancelled() || lingering(event, attacker)) return;
        for (Placed.Item<Rod> rod : grounded) {
            Cast cast = rod.cast;
            if (rod.gone() || rod.data.earthed > now() || !alive(cast) || !targeting.ally(cast.source, victim) || rod.at.distance(victim.getLocation()) > passive(cast.source, "storm_rod_ground", "reach", 0)) continue;
            rod.data.earthed = now() + (int) (passive(cast.source, "storm_rod_ground", "interval", 0) * 20);
            rod.data.loaded = true;
            TalentMitigation.reduce(event, passive(cast.source, "storm_rod_ground", "share", 0));
            current(cast, rod.at, 4).snap(body(cast, victim), new Anchor(v(tip(rod))), rod.data.next.other(), 2);
            return;
        }
    }

    private boolean dash(Cast cast) { return dash(cast, new HashSet<>(), false); }
    /** The second one carries the other sign. Whoever the first has met takes only a part of it. */
    private boolean dash(Cast cast, Set<LivingEntity> met, boolean second) {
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
        double length = goal.distance(cast.source.getLocation());
        int ticks = Math.max(4, (int) Math.ceil(length / 2.1));
        show(cast, cast.source.getLocation(), way, new StormVfx.Dash(length, ticks, pole));
        Current current = current(cast, 30);
        reserve(cast, 45, ticks + 8);
        Set<LivingEntity> seen = new HashSet<>();
        double again = passive(cast.source, "storm_dash_twice", "power", 0);
        return rush(cast, way, distance, ticks, at -> {
            for (LivingEntity target : targeting.around(cast.source, at, StormVfx.Dash.SWING + .75, 2)) {
                if (!seen.add(target) || !hit(cast, target, cast.power() * (met.contains(target) ? again : seen.size() == 1 ? 1 : SECONDARY))) continue;
                charge(cast, current, target, pole, cast.count("charge"), cast.power() * (second ? .05 : .15));
            }
        }, () -> {
            if (!second && knows(cast.source, "storm_dash_twice")) offer(cast, seen, (int) (passive(cast.source, "storm_dash_twice", "window", 0) * 20));
            if (rod == null || rod.gone() || rod.at.distance(cast.source.getLocation()) > 4) return;
            List<LivingEntity> near = targeting.around(cast.source, rod.at, rod.cast.value("radius"), 4);
            if (!near.isEmpty()) draw(rod, near);
        });
    }
    private void offer(Cast cast, Set<LivingEntity> met, int ticks) {
        long until = now() + ticks;
        // Facing a wall costs nothing: the key stays open.
        again(cast, ticks, () -> { if (!dash(cast, met, true)) offer(cast, met, (int) (until - now())); });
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

    // ---- ball lightning

    /** It goes where its owner looks, so it can be led round a fight or parked on one enemy. */
    private static final class Ball {
        /** Stands among the enemies an arc has met, so each arc splits here only once. */
        final UUID id = UUID.randomUUID();
        final Cast cast; final Anchor anchor; final long until;
        Location at, goal;
        Ball(Cast cast, Location at, long until) { this.cast = cast; this.at = at; goal = at; this.until = until; anchor = new Anchor(v(at)); }
    }
    private boolean ball(Cast cast) {
        Player source = cast.source;
        Location eye = source.getEyeLocation().subtract(0, .5, 0);
        Vector look = eye.getDirection();
        Location at = eye.clone().add(look.clone().multiply(Math.max(0, Math.min(1.6, targeting.reach(eye, look, 2.2) - .6))));
        int life = cast.ticks("life");
        end(balls.get(source.getUniqueId()));
        Ball ball = new Ball(cast, at, now() + life);
        balls.put(source.getUniqueId(), ball);
        show(cast, at, Targeting.flat(source), new BallVfx.Plasma(ball.anchor, life + 20));
        reserve(cast, BallVfx.Plasma.MODELS, life);
        Current current = current(cast, at, BEAT + 4);
        every(cast, 1, 1, life, i -> {
            if (balls.get(source.getUniqueId()) != ball) return;
            if (i % 4 == 0) ball.goal = wanted(source);
            drift(ball, cast.value("speed") / 20);
            if (i % BEAT == BEAT - 1) spark(ball, current, cast.power() * (1 - BURST) * BEAT / life);
        });
        later(cast, life + 1, () -> end(ball));
        again(cast, life, () -> jump(ball));
        return true;
    }
    /** Next to the enemy the owner looks at, on their right, so it hides neither the body nor its sign; else the place where the view ends. */
    private Location wanted(Player source) {
        LivingEntity enemy = targeting.aim(source, 18);
        if (enemy != null) {
            Vector look = Targeting.flat(source);
            return Targeting.chest(enemy).add(new Vector(-look.getZ(), 0, look.getX()).multiply(enemy.getWidth() / 2 + 1.2));
        }
        Location eye = source.getEyeLocation();
        return eye.clone().add(eye.getDirection().multiply(targeting.reach(eye, eye.getDirection(), 18)));
    }
    /** One tick of its way. It keeps a little above the ground and out of the sky, and a wall stops it. */
    private void drift(Ball ball, double speed) {
        Vector way = ball.goal.toVector().subtract(ball.at.toVector());
        if (way.length() > speed) way.normalize().multiply(speed);
        Location next = ball.at.clone().add(way);
        Location floor = targeting.ground(next, 1, 6);
        if (floor != null) {
            double y = Math.clamp(next.getY(), floor.getY() + .9, floor.getY() + 2.6);
            next.setY(ball.at.getY() + Math.clamp(y - ball.at.getY(), -speed * 1.5, speed * 1.5));
        }
        Vector step = next.toVector().subtract(ball.at.toVector());
        if (step.length() < 1e-4 || targeting.reach(ball.at, step, step.length() + .4) < step.length() + .39 || targeting.protectedAt(next)) return;
        ball.at = next; ball.anchor.move(v(next));
    }
    /** Strikes the closest enemy and turns its sign over. One without a sign takes the caster's. */
    private void spark(Ball ball, Current current, double k) {
        Cast cast = ball.cast;
        List<LivingEntity> near = targeting.around(cast.source, ball.at.clone().subtract(0, .6, 0), cast.value("reach"), 4);
        if (near.isEmpty()) return;
        LivingEntity target = near.getFirst();
        ball.anchor.phase++;
        current.leap(new Anchor(v(ball.at)), body(cast, target), turned(cast.source, target));
        later(cast, Current.TRAVEL, () -> { if (hit(cast, target, k)) turn(cast.source, target); });
    }
    private Pole turned(Player source, LivingEntity target) { Pole pole = charges.sign(source, target); return pole == null ? sign(source) : pole.other(); }
    private void turn(Player source, LivingEntity target) {
        Pole pole = turned(source, target);
        charges.add(source, target, pole, Math.max(1, charges.take(source, target)));
    }
    /** The owner takes the place of the ball, and it goes off around them. While they cannot get there it floats on and the key stays open. */
    private void jump(Ball ball) {
        Cast cast = ball.cast;
        Player source = cast.source;
        if (balls.get(source.getUniqueId()) != ball) return;
        Location from = source.getLocation(), to = targeting.clear(source.getEyeLocation(), ball.at) ? targeting.landing(source, ball.at) : null;
        if (to == null || !targeting.clear(ball.at, to.clone().add(0, 1, 0)) || !blink(cast, to)) {
            refuse(source, "跳不到球那裡。");
            again(cast, (int) (ball.until - now()), () -> jump(ball));
            return;
        }
        end(ball);
        Vector way = to.toVector().subtract(from.toVector());
        double far = way.length(), radius = cast.value("burst");
        reserve(cast, 45, 15);
        show(cast, to, far < .1 ? Targeting.flat(source) : way, new BallVfx.Burst(far, radius));
        for (LivingEntity target : hitAll(cast, targeting.around(source, to, radius, 3), cast.power() * BURST)) turn(source, target);
    }
    private void end(Ball ball) {
        if (ball == null) return;
        balls.remove(ball.cast.source.getUniqueId(), ball);
        ball.anchor.end();
    }

    // ---- weather

    private boolean whirl(Cast cast) {
        Player source = cast.source;
        Pole hand = sign(source);
        int life = cast.ticks("life"), spin = hand == Pole.PLUS ? 1 : -1;
        double radius = cast.value("radius");
        Anchor middle = follow(cast, source, 0);
        reserve(cast, WindVfx.MODELS, life);
        show(cast, new WindVfx(middle, life, spin, radius));
        Set<LivingEntity> rubbed = new HashSet<>();
        every(cast, 1, 1, life, i -> {
            List<LivingEntity> caught = targeting.around(source, source.getLocation(), radius, 3);
            for (LivingEntity target : caught) carry(source, target, spin);
            if ((i + 1) % WindVfx.HALF != 0) return;
            rubbed.addAll(hitAll(cast, caught, cast.power() * RUB * WindVfx.HALF * 3 / life));
            // Round the circle everybody gets the other sign than the one before, except who has one already.
            List<LivingEntity> round = new ArrayList<>(caught.stream().filter(t -> !t.isDead()).sorted(Comparator.comparingDouble(t -> bearing(source, t))).toList());
            for (int k = 0; k < round.size(); k++) if (charges.sign(source, round.get(k)) != null) { Collections.rotate(round, -k); break; }
            Pole before = hand.other();
            for (LivingEntity target : round) {
                Pole carried = charges.sign(source, target), pole = carried == null ? before.other() : carried;
                charges.add(source, target, pole, 1);
                before = pole;
            }
        });
        later(cast, life + 1, middle::end);
        // One moment to see the last charge, then all of them go off while they are still flying.
        later(cast, life + 4, () -> {
            Current current = current(cast, 20);
            for (LivingEntity target : rubbed) if (targeting.enemy(source, target) && target.getLocation().distance(source.getLocation()) <= radius + JUMP) discharge(cast, current, target, cast.power() * RELEASE / FULL);
        });
        return true;
    }
    private static double bearing(Player source, LivingEntity target) {
        Location at = target.getLocation(), middle = source.getLocation();
        return Math.atan2(at.getX() - middle.getX(), at.getZ() - middle.getZ());
    }
    /** One tick on the merry-go-round, a little above the ground and outside the eye. Bosses are too heavy. */
    private void carry(Player source, LivingEntity target, int spin) {
        if (controls.boss(target)) return;
        Vector out = target.getLocation().toVector().subtract(source.getLocation().toVector());
        double above = out.getY(), far = out.setY(0).length();
        if (far < .1) { out = Targeting.flat(source); far = 1; }
        out.multiply(1 / far);
        double lane = Math.clamp(far, WindVfx.EYE + .9, WindVfx.EYE + 2.4);
        Vector way = new Vector(out.getZ() * spin, 0, -out.getX() * spin).multiply(Math.min(.8, WindVfx.SPEED * far)).add(out.multiply(Math.clamp((lane - far) * .25, -.35, .35) - .03));
        controls.push(target, way.setY(Math.clamp((.45 - above) * .3, -.25, .3)));
    }

    /** A cloud over one enemy. It has its own pace, so whoever runs gets out from under it for a moment. */
    private static final class Cloud {
        final Cast cast; final Anchor anchor; final CloudVfx view;
        Location at; LivingEntity target; Pole next; int left; long bolt, answer; boolean growling;
        Cloud(Cast cast, Location at, LivingEntity target, Pole next, int left, Anchor anchor, CloudVfx view) { this.cast = cast; this.at = at; this.target = target; this.next = next; this.left = left; this.anchor = anchor; this.view = view; }
    }
    private boolean cloud(Cast cast) {
        Player source = cast.source;
        LivingEntity target = targeting.aim(source, cast.value("range"));
        if (target == null) return noTarget(source);
        end(clouds.get(source.getUniqueId()));
        int life = cast.ticks("life");
        Location at = over(target);
        Anchor anchor = new Anchor(v(at));
        CloudVfx view = new CloudVfx(anchor, follow(cast, source, 1.6).move(v(source.getEyeLocation())), life + 20, cast.count("bolts"));
        Cloud cloud = new Cloud(cast, at, target, sign(source), cast.count("bolts"), anchor, view);
        clouds.put(source.getUniqueId(), cloud);
        cloud.bolt = now() + 14;
        reserve(cast, CloudVfx.MODELS, life);
        show(cast, at, new Vector(0, 0, 1), view);
        every(cast, 1, 1, life, i -> { if (clouds.get(source.getUniqueId()) == cloud) hang(cloud); });
        later(cast, life + CloudVfx.GROWL + 1, () -> end(cloud));
        return true;
    }
    /** Where a cloud belongs: above the head and the sign on it, but under the ceiling. */
    private Location over(LivingEntity target) {
        Location head = target.getLocation().add(0, target.getHeight(), 0);
        double wanted = .65 + 1.2 * SignVfx.size(target.getWidth()), room = targeting.reach(head, new Vector(0, 1, 0), wanted + 1.2);
        // In a passage just high enough for him it sinks to his head: inside the ceiling it could not strike.
        return head.add(0, Math.clamp(room - 1.2, Math.clamp(room - .1, 0, .3), wanted), 0);
    }
    private void hang(Cloud cloud) {
        Cast cast = cloud.cast;
        if (!targeting.enemy(cast.source, cloud.target)) {
            LivingEntity next = targeting.around(cast.source, cloud.at.clone().subtract(0, 2.4, 0), cast.value("drift"), 5).stream().filter(t -> !t.equals(cloud.target)).findFirst().orElse(null);
            if (next == null) return;
            cloud.target = next;
        }
        Vector way = over(cloud.target).toVector().subtract(cloud.at.toVector());
        double far = way.length(), step = Math.min(.42, far * .13);
        if (far > .02) { cloud.at.add(way.multiply(step / far)); cloud.anchor.move(v(cloud.at)); }
        if (cloud.bolt <= now() && growl(cloud)) cloud.bolt = now() + cast.ticks("interval");
    }
    private boolean growl(Cloud cloud) {
        if (cloud.growling || cloud.left <= 0) return false;
        cloud.growling = true; cloud.view.growl(cloud.next);
        later(cloud.cast, CloudVfx.GROWL, () -> { cloud.growling = false; if (clouds.get(cloud.cast.source.getUniqueId()) == cloud) bolt(cloud); });
        return true;
    }
    private void bolt(Cloud cloud) {
        Cast cast = cloud.cast; LivingEntity target = cloud.target;
        // Out of reach, or while its caster is stunned and hurts nobody, the bolt stays in the cloud and comes as soon as it can.
        if (controls.stunned(cast.source) || !targeting.enemy(cast.source, target) || Targeting.chest(target).distance(cloud.at) > DROP || !targeting.clear(cloud.at, Targeting.chest(target))) { cloud.bolt = Math.min(cloud.bolt, now() + 6); return; }
        Pole pole = cloud.next;
        cloud.next = pole.other(); cloud.left--;
        cloud.view.strike(body(cast, target), pole);
        if (hit(cast, target, cast.power() * BOLT)) charge(cast, current(cast, cloud.at, 8), target, pole, 1, cast.power() * STATIC);
        if (cloud.left == 0) later(cast, 16, () -> end(cloud));
    }
    private void end(Cloud cloud) {
        if (cloud == null) return;
        clouds.remove(cloud.cast.source.getUniqueId(), cloud);
        cloud.anchor.end();
    }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) {
        for (Cloud cloud : List.copyOf(clouds.values()))
            if (cloud.target.equals(attacker) && cloud.answer <= now() && targeting.ally(cloud.cast.source, victim) && growl(cloud)) cloud.answer = now() + ANSWER;
    }

    /** Current in the body of one player. The sparks and the charges belong to whoever cast it. */
    private static final class Surge {
        final Cast cast; final Player wielder; final double share; final Anchor body; final long until; long sparked;
        Surge(Cast cast, Player wielder, double share, Anchor body, long now, long until) { this.cast = cast; this.wielder = wielder; this.share = share; this.body = body; sparked = now; this.until = until; }
    }
    private boolean surge(Cast cast) {
        Player source = cast.source, friend = targeting.aimAlly(source, cast.value("range"));
        if (!friend.equals(source)) {
            current(cast, 6).cast(new Anchor(v(source.getLocation().add(Targeting.flat(source).multiply(.9)).add(0, 1, 0))), new Anchor(v(Targeting.chest(friend))), sign(source));
            surge(cast, friend, 1);
            surge(cast, source, KEPT);
        } else surge(cast, source, 1);
        return true;
    }
    private void surge(Cast cast, Player wielder, double share) {
        Surge old = surges.get(wielder.getUniqueId());
        // Half of one's own never takes the place of a whole one from a friend.
        if (old != null && old.share > share) return;
        if (old != null) end(old);
        int life = cast.ticks("life");
        Surge made = new Surge(cast, wielder, share, new Anchor(v(wielder.getLocation())).turn(v(Targeting.flat(wielder))), now(), now() + life);
        surges.put(wielder.getUniqueId(), made);
        speed(cast, wielder, cast.value("speed") * share, life);
        reserve(cast, SurgeVfx.MODELS, life);
        show(cast, wielder.getLocation(), Targeting.flat(wielder), new SurgeVfx(made.body, life, share < 1));
        pace(wielder);
    }
    /** Swings of the present weapon take their new pace at once. */
    private void pace(Player player) { if (plugin.getBalanceItemRefresh() != null && player.isOnline()) plugin.getBalanceItemRefresh().updateSpeed(player); }
    private void end(Surge surge) {
        if (!surges.remove(surge.wielder.getUniqueId(), surge)) return;
        surge.body.end();
        hub.physique().giveBack(surge.wielder, surge.cast.skill);
        pace(surge.wielder);
    }
    private void counted(Surge surge, LivingEntity target) {
        if (++surge.body.phase % SurgeVfx.LAMPS != 0) return;
        Cast cast = surge.cast;
        // Slow weapons strike rarely, so a spark is worth the time it was saved up in.
        double k = cast.power() * surge.share * (now() - surge.sparked) / cast.ticks("life");
        surge.sparked = now();
        Pole pole = sign(cast.source);
        Current current = current(cast, surge.wielder.getLocation(), 12);
        Anchor hip = new Anchor(v(surge.wielder.getLocation().add(Targeting.flat(surge.wielder).multiply(.9)).add(0, .8, 0)));
        LivingEntity other = targeting.around(cast.source, target.getLocation(), LEAP, 4).stream().filter(t -> !t.equals(target)).findFirst().orElse(null);
        spark(cast, current, hip, target, pole, k);
        if (other != null) spark(cast, current, hip, other, pole.other(), k * SECONDARY);
    }
    private void spark(Cast cast, Current current, Anchor from, LivingEntity to, Pole pole, double k) {
        current.cast(from, body(cast, to), pole);
        later(cast, Current.TRAVEL, () -> {
            if (!hit(cast, to, k)) return;
            if (charges.sign(cast.source, to) == pole.other()) discharge(cast, current, to, cast.power() * STATIC); else charges.add(cast.source, to, pole, 1);
        });
    }
    @Override public double haste(Player player) {
        Surge surge = surges.get(player.getUniqueId());
        return surge == null ? 1 : 1 + surge.cast.value("haste") * surge.share;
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

    // ---- everything into one

    /** What the skill is worth against a target, as a share of its power. */
    private double worth(Talent talent, int own, int others) {
        double empty = talent.value("empty", 1);
        return empty + (1 - empty) * own / FULL + Math.min(talent.value("most", 1), talent.value("each", 1) * others);
    }
    /** Everybody else whose charge would come, the strongest first. */
    private List<LivingEntity> givers(Player source, LivingEntity target, double range) {
        return charges.targets(source, null).stream().filter(t -> !t.equals(target) && targeting.enemy(source, t) && t.getLocation().distance(source.getLocation()) <= range)
                .sorted(Comparator.<LivingEntity>comparingInt(t -> -charges.count(source, t))).toList();
    }
    /** The enemy that is meant. It changes when the first one dies or gets away. */
    private static final class Focus { LivingEntity target; Focus(LivingEntity target) { this.target = target; } }
    private boolean unity(Cast cast) {
        Player source = cast.source;
        double range = cast.value("range");
        LivingEntity first = targeting.aim(source, range);
        if (first == null) return noTarget(source);
        Focus focus = new Focus(first);
        Pole own = charges.sign(source, first);
        int count = charges.take(source, first), others = 0;
        List<UnityVfx.Runner> runners = new ArrayList<>();
        for (LivingEntity giver : givers(source, first, range)) {
            Pole pole = charges.sign(source, giver);
            int given = charges.take(source, giver);
            others += given;
            runners.add(new UnityVfx.Runner(v(giver.getLocation()), pole, given));
        }
        double worth = worth(cast.talent, count, others);
        boolean charged = count + others > 0;
        // An own anchor and no follower: it has to survive its target.
        Anchor feet = new Anchor(v(first.getLocation()));
        feet.value = first.getHeight(); feet.phase = UnityVfx.GATHER;
        reserve(cast, 40, UnityVfx.GATHER);
        show(cast, new UnityVfx.Gathering(feet, own, count, runners, sky(first.getLocation(), UnityVfx.THREAD), false));
        Mode mode = enter(cast, UnityVfx.GATHER);
        mode.each(age -> {
            if (focus.target != null && !held(source, focus.target, range)) {
                LivingEntity next = heir(source, feet, focus.target);
                if (next != null) {
                    current(cast, 4).leap(new Anchor(feet.at().add(new V(0, feet.value + .9, 0))), body(cast, next), own == null ? sign(source) : own);
                    // The stroke waits until the eye has followed the jump.
                    if (mode.left() < UnityVfx.QUIET) mode.extend(UnityVfx.QUIET - mode.left());
                }
                focus.target = next;
            }
            if (focus.target != null) { feet.move(v(focus.target.getLocation())); feet.value = focus.target.getHeight(); }
            feet.phase = mode.left();
        });
        mode.onEnd(how -> {
            feet.end();
            if (how == Mode.End.BROKEN) return;
            LivingEntity target = focus.target != null && held(source, focus.target, range) ? focus.target : null;
            if (target != null) feet.move(v(target.getLocation()));
            Location at = new Location(source.getWorld(), feet.at().x(), feet.at().y(), feet.at().z());
            double force = target == null ? .6 : .45 + .55 * worth;
            reserve(cast, 75, 16);
            show(cast, at, Targeting.flat(source), new UnityVfx.Stroke(sky(at, UnityVfx.SKY), force));
            show(cast, at, Targeting.flat(source), new UnityVfx.Scorch(force, target != null));
            if (target != null && hit(cast, target, cast.power() * worth) && charged) reward(source);
        });
        return true;
    }
    /** Walls do not matter any more once it is chosen, only distance. */
    private boolean held(Player source, LivingEntity target, double range) { return targeting.enemy(source, target) && target.getLocation().distance(source.getLocation()) <= range + 6; }
    /** Who takes over the charge of a target that is gone. */
    private LivingEntity heir(Player source, Anchor feet, LivingEntity gone) {
        Location at = new Location(source.getWorld(), feet.at().x(), feet.at().y(), feet.at().z());
        return targeting.around(source, at, JUMP, 4).stream().filter(t -> !t.equals(gone)).findFirst().orElse(null);
    }

    // ---- what happens by itself

    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        if (invested(source)) strikes(source, target);
        Surge surge = surges.get(source.getUniqueId());
        if (surge != null && !target.isDead()) counted(surge, target);
    }
    private void strikes(Player source, LivingEntity target) {
        Cast cast = proc(source, null);
        Pole pole = sign(source);
        // Only a discharge needs lightning; a hit that merely charges shows the sign and nothing else.
        boolean meets = charges.sign(source, target) == pole.other();
        charge(cast, meets ? current(cast, 6) : null, target, pole, 1, SPARK);
    }
    @Override public String gauge(Player player) {
        Surge surge = surges.get(player.getUniqueId());
        String swift = surge == null ? "" : " §7加速 §f" + (surge.until - now() + 19) / 20;
        if (!invested(player)) return surge == null ? null : swift.strip();
        String text = "§7下一擊 " + sign(player).text + swift;
        Ball ball = balls.get(player.getUniqueId());
        if (ball != null) text += " §7球 §f" + (ball.until - now() + 19) / 20;
        Mode mode = mode(player);
        if (mode != null) return text + " " + mode.bar("§f歸一");
        // How much the ultimate would be worth against the enemy in the crosshair.
        Talent unity = knows(player, "storm_unity") ? plugin.getTalentManager().findTalent("storm_unity") : null;
        LivingEntity target = unity == null ? null : targeting.aim(player, unity.value("range", 1));
        if (target == null) return text;
        int others = givers(player, target, unity.value("range", 1)).stream().mapToInt(t -> charges.count(player, t)).sum();
        return text + " §7歸一 §f" + Math.round(100 * worth(unity, charges.count(player, target), others)) + "%";
    }
    @Override protected void onTick(long now) {
        charges.tick(now);
        grounded.removeIf(Placed.Item::gone);
        for (Surge surge : List.copyOf(surges.values())) {
            if (surge.until <= now || !alive(surge.cast) || !targeting.fighting(surge.wielder) || !surge.wielder.getWorld().equals(surge.cast.origin.getWorld())) { end(surge); continue; }
            surge.body.move(v(surge.wielder.getLocation())).turn(v(Targeting.flat(surge.wielder)));
        }
        hastes.values().removeIf(haste -> {
            if (haste.until <= now) { slowDown(haste); return true; }
            haste.heels.move(v(haste.player.getLocation())).turn(v(Targeting.flat(haste.player)));
            return false;
        });
        for (List<Need> list : needs.values()) list.removeIf(need -> need.until <= now);
        if (now % 200 == 0) { rewarded.values().removeIf(at -> at <= now); needs.values().removeIf(List::isEmpty); }
    }
    @Override protected void onCancel(Player player) {
        charges.cancel(player); hands.remove(player.getUniqueId()); end(balls.get(player.getUniqueId())); end(clouds.get(player.getUniqueId())); needs.remove(player.getUniqueId());
        Haste haste = hastes.remove(player.getUniqueId());
        if (haste != null) slowDown(haste);
        for (Surge surge : List.copyOf(surges.values())) if (surge.wielder.equals(player) || surge.cast.source.equals(player)) end(surge);
    }
    @Override protected void onForget(LivingEntity target) { charges.forget(target); }
    @Override protected void onClear() {
        List.copyOf(clouds.values()).forEach(this::end); List.copyOf(surges.values()).forEach(this::end); grounded.clear();
        charges.clear(); balls.values().forEach(ball -> ball.anchor.end()); balls.clear(); hastes.values().forEach(StormSeries::slowDown); hastes.clear(); hands.clear(); rewarded.clear(); needs.clear();
    }

    @Override public Preview preview(String skill, long seed) { return StormDemo.of(skill); }
}
