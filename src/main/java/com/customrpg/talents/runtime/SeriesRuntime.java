package com.customrpg.talents.runtime;

import com.customrpg.CustomRPG;
import com.customrpg.balance.DamagePool;
import com.customrpg.managers.MobManager;
import com.customrpg.players.Scaling;
import com.customrpg.talents.*;
import com.customrpg.utils.SkillDamageGuard;
import com.customrpg.vfx.*;
import com.customrpg.utils.Explain;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.lang.ref.WeakReference;
import java.util.*;
import java.util.function.*;
import java.util.logging.Level;

/**
 * The common body of every talent branch. A branch declares its skills in its constructor and writes only what
 * makes it different; time, targets, damage, control, projectiles and clean-up live here.
 *
 * Rules every branch follows: decide the outcome in this clock and show it with an effect, never the other way
 * round; write power as a multiple of what a skill with 100% deals; end a cast by stopping it.
 */
public abstract class SeriesRuntime implements TalentRuntime {
    protected interface Executor { boolean cast(Cast cast); }
    /** The numbers a skill reads from its YAML, with the range it can handle. */
    protected static final class Spec {
        private final TalentType type; private final Executor executor; private final Map<String, double[]> values = new LinkedHashMap<>();
        private Spec(TalentType type, Executor executor) { this.type = type; this.executor = executor; }
        public Spec value(String key, double min, double max) { values.put(key, new double[]{min, max}); return this; }
    }
    private record Job(Cast cast, long at, long order, Runnable action) {}
    /** It lasts as long as an effect or a series holds the anchor, so nobody has to remember to let go of it. */
    private record Follow(Cast cast, Entity entity, double height, WeakReference<Anchor> anchor) {
        void end() { Anchor held = anchor.get(); if (held != null) held.end(); }
    }
    private record Wound(UUID source, UUID target, String skill) {}
    private static final class Dot { Cast cast; LivingEntity target; double power; long next, until; }

    /** Later targets of one area hit take this share. */
    public static final double SECONDARY = .6;
    private static final int MAX_JOBS = 4096, MAX_SHOTS = 256;
    private static final double MAX_POWER = 2.5, MAX_ULTIMATE_POWER = 8;
    protected final TalentRuntimes hub;
    protected final CustomRPG plugin;
    protected final Targeting targeting;
    protected final Controls controls;
    private final TalentBranch branch;
    private final String name;
    private final Map<String, Spec> specs = new LinkedHashMap<>();
    private final PriorityQueue<Job> jobs = new PriorityQueue<>(Comparator.comparingLong(Job::at).thenComparingLong(Job::order));
    private final List<Shot> shots = new ArrayList<>(), newShots = new ArrayList<>();
    private final List<Follow> follows = new ArrayList<>();
    private final Map<Wound, Dot> dots = new LinkedHashMap<>();
    private record Press(UUID source, String skill) {}
    private record Window(Cast cast, long until, Runnable action) {}
    private final List<Marks> marks = new ArrayList<>();
    private final List<Placed<?>> placed = new ArrayList<>();
    private final List<Gauge> gauges = new ArrayList<>();
    private final Map<Press, Window> windows = new HashMap<>();
    private final Map<UUID, Mode> modes = new LinkedHashMap<>();
    /** Raised when a player cancels everything, which outdates the casts begun before. */
    private final Map<UUID, Integer> epochs = new HashMap<>();
    private long now, order;

    protected SeriesRuntime(TalentRuntimes hub, TalentBranch branch) { this(hub, branch, branch.name().toLowerCase(Locale.ROOT)); }
    /** Skills outside the talent trees. Join them to the hub with {@link TalentRuntimes#add}. */
    protected SeriesRuntime(TalentRuntimes hub, String name) { this(hub, null, name); }
    private SeriesRuntime(TalentRuntimes hub, TalentBranch branch, String name) {
        this.hub = hub; this.branch = branch; this.name = name; plugin = hub.plugin(); targeting = hub.targeting(); controls = hub.controls();
    }

    // ---- declaration

    protected final Spec active(String id, Executor executor) { return declare(id, new Spec(TalentType.ACTIVE, executor)); }
    protected final Spec ultimate(String id, Executor executor) { return declare(id, new Spec(TalentType.ULTIMATE, executor)); }
    protected final Spec passive(String id) { return declare(id, new Spec(TalentType.PASSIVE, null)); }
    /** A part of another skill with a name and numbers of its own. Nobody casts it by itself, see {@link #further}. */
    protected final Spec part(String id) { return declare(id, new Spec(TalentType.ACTIVE, null)); }
    private Spec declare(String id, Spec spec) { if (specs.put(id, spec) != null) throw new IllegalStateException("Declared twice: " + id); return spec; }
    /** A counter on targets that cleans up after itself. The painter may be null for an invisible one. */
    protected final Marks marks(MarkField.Painter painter) { Marks made = new Marks(hub, name, painter); marks.add(made); return made; }
    /** Things players leave standing in the world. */
    protected final <T> Placed<T> placed() { Placed<T> made = new Placed<>(this); placed.add(made); return made; }
    /** A store each player fills and spends. After so many idle ticks it drains by this much per second. */
    protected final Gauge store(double max, int patience, double drain) { Gauge made = new Gauge(this, max, patience, drain); gauges.add(made); return made; }
    @Override public final TalentBranch branch() { return branch; }
    @Override public final String name() { return name; }
    /** Every skill declared here. */
    public final Set<String> skills() { return Collections.unmodifiableSet(specs.keySet()); }
    /** The numbers a skill reads, each with the least and the most it can be. */
    public final Map<String, double[]> ranges(String id) { return Collections.unmodifiableMap(specs.get(id).values); }
    @Override public final void validate(TalentTree tree) {
        if (!tree.talents().keySet().equals(specs.keySet())) {
            Set<String> missing = new TreeSet<>(specs.keySet()), unknown = new TreeSet<>(tree.talents().keySet());
            missing.removeAll(tree.talents().keySet()); unknown.removeAll(specs.keySet());
            throw new IllegalArgumentException("talents 和插件裡的技能對不起來" + (missing.isEmpty() ? "" : "，少了 " + String.join("、", missing))
                    + (unknown.isEmpty() ? "" : "，插件裡沒有 " + String.join("、", unknown)));
        }
        tree.talents().values().forEach(this::check);
    }
    private static String names(Set<String> keys) { return keys.isEmpty() ? "空的" : String.join("、", new TreeSet<>(keys)); }
    /** Refuses a skill whose kind or numbers do not fit what was declared. */
    public final void check(Talent talent) {
        Spec spec = specs.get(talent.id());
        if (spec == null) throw new IllegalArgumentException("插件裡沒有 " + talent.id() + " 這個技能");
        if (spec.type != talent.type()) throw new IllegalArgumentException(talent.id() + " 的 type 要寫 " + spec.type.name().toLowerCase(Locale.ROOT));
        if (!talent.values().keySet().equals(spec.values.keySet()))
            throw new IllegalArgumentException(talent.id() + " 的 values 要剛好是 " + names(spec.values.keySet()) + "，現在是 " + names(talent.values().keySet()));
        spec.values.forEach((key, range) -> {
            for (double value : talent.values().get(key)) if (value < range[0] || value > range[1])
                throw new IllegalArgumentException(talent.id() + " 的 values." + key + " 要在 " + Explain.plain(range[0]) + " 到 " + Explain.plain(range[1]) + " 之間，現在是 " + Explain.plain(value));
        });
        for (double power : talent.power()) if (power < 0 || power > (talent.ultimate() ? MAX_ULTIMATE_POWER : MAX_POWER))
            throw new IllegalArgumentException(talent.id() + " 的 power 要在 0 到 " + Explain.plain(talent.ultimate() ? MAX_ULTIMATE_POWER : MAX_POWER) + " 之間，現在是 " + Explain.plain(power));
    }

    // ---- casting

    @Override public final boolean cast(Player player, Talent talent, int rank) {
        Spec spec = specs.get(talent.id());
        if (spec == null || spec.executor == null || jobs.size() >= MAX_JOBS) return false;
        return spec.executor.cast(begin(player, talent.id(), talent, rank, talent.ultimate() ? DamagePool.ULTIMATE : DamagePool.TALENT));
    }
    /** Offers a second press: the same key within this time runs the action instead of a new cast, once and for free. */
    protected final void again(Cast cast, int ticks, Runnable action) { windows.put(new Press(cast.source.getUniqueId(), cast.key), new Window(cast, now + ticks, action)); }
    /** Takes back what {@link #again} of this cast offered. */
    protected final void close(Cast cast) { windows.computeIfPresent(new Press(cast.source.getUniqueId(), cast.key), (press, window) -> window.cast == cast ? null : window); }
    /** Goes on from here with the name and the numbers of a {@link #part}. It lives on when the first cast is stopped, and presses of the same key still belong to it. */
    protected final Cast further(Cast cast, Talent part) { return begin(cast.source, part.id(), part, 1, cast.pool, cast.key); }
    @Override public final boolean open(Player player, Talent talent) {
        Window window = windows.get(new Press(player.getUniqueId(), talent.id()));
        return window != null && window.until > now && alive(window.cast);
    }
    /** Whether any skill of this player could be pressed again now. */
    public final boolean offering(Player player) {
        for (var window : windows.entrySet()) if (window.getKey().source.equals(player.getUniqueId()) && window.getValue().until > now && alive(window.getValue().cast)) return true;
        return false;
    }
    @Override public final boolean again(Player player, Talent talent) {
        if (!open(player, talent)) return false;
        Window window = windows.remove(new Press(player.getUniqueId(), talent.id()));
        guarded(window.cast, window.action);
        return true;
    }
    /** Begins a state of the caster that lasts for some time. One that still runs is broken off first. */
    protected final Mode enter(Cast cast, int ticks) {
        Mode old = mode(cast.source);
        if (old != null) old.finish(Mode.End.BROKEN);
        Mode made = new Mode(this, cast, ticks);
        modes.put(cast.source.getUniqueId(), made);
        return made;
    }
    /** The state a player of this branch is in, or null. */
    protected final Mode mode(Player player) { return modes.get(player.getUniqueId()); }
    final void left(Mode mode) { modes.remove(mode.cast.source.getUniqueId(), mode); }
    private Cast begin(Player player, String skill, Talent talent, int rank, DamagePool pool) { return begin(player, skill, talent, rank, pool, skill); }
    private Cast begin(Player player, String skill, Talent talent, int rank, DamagePool pool, String key) {
        long seed = ++order * 0x9E3779B97F4A7C15L ^ player.getUniqueId().getLeastSignificantBits();
        return new Cast(player, skill, talent, rank, pool, unit(player, talent), rides(), seed, epoch(player), key);
    }
    private int epoch(Player player) { return epochs.getOrDefault(player.getUniqueId(), 0); }
    /** A cast for something that happens by itself: a passive, or the signature mechanic when the id is null. */
    protected final Cast proc(Player player, String talentId) {
        Talent talent = talentId == null ? null : plugin.getTalentManager().findTalent(talentId);
        return begin(player, talent == null ? name : talentId, talent, talent == null ? 0 : Math.max(1, rank(player, talentId)), DamagePool.PROC);
    }
    /** The same for a passive that belongs to no tree. */
    protected final Cast trigger(Player player, Talent talent) { return begin(player, talent.id(), talent, 1, DamagePool.PROC); }
    /** The same for skills that belong to no tree. Burns and shields of different names do not replace each other. */
    protected final Cast named(Player player, String name) { return begin(player, name, null, 0, DamagePool.PROC); }
    protected final int rank(Player player, String talentId) { return plugin.getTalentManager().getPlayerTalents(player).getTalentLevel(talentId); }
    protected final boolean knows(Player player, String talentId) { return rank(player, talentId) > 0; }
    /** Any point in this branch: the signature mechanic is available. */
    protected final boolean invested(Player player) {
        var ranks = plugin.getTalentManager().getPlayerTalents(player).getTalentLevels();
        for (String id : specs.keySet()) if (ranks.getOrDefault(id, 0) > 0) return true;
        return false;
    }
    /** The value a learned passive gives, or the fallback when it is not learned. */
    protected final double passive(Player player, String talentId, String key, double fallback) {
        int rank = rank(player, talentId);
        Talent talent = rank == 0 ? null : plugin.getTalentManager().findTalent(talentId);
        return talent == null ? fallback : talent.value(key, rank);
    }
    /** Tells the player why nothing happened. Always false, so a cast can end with it and cost nothing. */
    protected static boolean refuse(Player player, String reason) { player.sendMessage("§c" + reason); return false; }
    protected static boolean noTarget(Player player) { return refuse(player, "射程內沒有看得見的敵人。"); }
    protected static boolean noGround(Player player) { return refuse(player, "請瞄準射程內可以站立的地面。"); }

    /** False once the caster died, left, entered a town or cancelled; nothing of the cast may act any more. */
    protected final boolean alive(Cast cast) {
        return !cast.stopped() && cast.epoch == epoch(cast.source) && hub.usable(this, cast.source) && cast.source.getWorld().equals(cast.origin.getWorld());
    }

    // ---- time

    public final long now() { return now; }
    /** Runs once after a delay of at least one tick, if the cast is still alive. */
    protected final void later(Cast cast, int delay, Runnable action) {
        if (jobs.size() < MAX_JOBS) jobs.add(new Job(cast, now + Math.max(1, delay), ++order, action));
    }
    /** Runs several times; the action gets 0, 1, 2 ... */
    protected final void every(Cast cast, int delay, int interval, int times, IntConsumer action) { every(cast, delay, interval, times, 0, action); }
    private void every(Cast cast, int delay, int interval, int times, int done, IntConsumer action) {
        if (done < times) later(cast, delay, () -> { action.accept(done); every(cast, interval, interval, times, done + 1, action); });
    }

    // ---- damage

    /** One second of basic attacks, to measure what was seen. The unit of a skill is {@link Cast#unit}. */
    protected final double dps(Player player) { return plugin.getCombatBalance().swingSecond(player); }
    /** Whether everything here only adds to basic attacks, such as the effects of weapons and gear. Then 100% is one second of those and not that of a skill. */
    protected boolean rides() { return false; }
    /** What k = 1 of a new cast is worth. A talent of null means the signature mechanic. */
    private double unit(Player player, Talent talent) { return rides() ? dps(player) : plugin.getCombatBalance().skillSecond(player, talent == null ? Scaling.BEST : talent.scaling()); }
    /** One hit worth k. True when it removed health. */
    protected final boolean hit(Cast cast, LivingEntity target, double k) { return hit(cast, target, k, cast.pool); }
    protected final boolean hit(Cast cast, LivingEntity target, double k, DamagePool pool) {
        if (k <= 0 || !alive(cast) || !targeting.enemy(cast.source, target)) return false;
        double before = life(target);
        SkillDamageGuard.strike(target, k * cast.unit, cast.source, pool, cast.counted());
        return life(target) < before;
    }
    private static double life(LivingEntity target) { return MobManager.getVirtualCurrentHP(target) + target.getAbsorptionAmount(); }
    /** Watches what a target loses, whoever takes it. */
    protected static final class Tally {
        private final LivingEntity target; private double last;
        public Tally(LivingEntity target) { this.target = target; last = life(target); }
        /** Health lost since the last question. */
        public double take() { double left = target.isDead() ? 0 : life(target), lost = Math.max(0, last - left); last = left; return lost; }
    }
    /** The first target takes k, every other one 60% of it. Returns those that were hurt. */
    protected final List<LivingEntity> hitAll(Cast cast, List<LivingEntity> targets, double k) {
        List<LivingEntity> hurt = new ArrayList<>();
        for (int i = 0; i < targets.size(); i++) if (hit(cast, targets.get(i), i == 0 ? k : k * SECONDARY)) hurt.add(targets.get(i));
        return hurt;
    }
    /** Damage once a second, k in total over the whole time. The same skill on the same target is renewed, never stacked. */
    protected final void dot(Cast cast, LivingEntity target, double k, int ticks) {
        int times = Math.max(1, ticks / 20);
        Dot dot = dots.computeIfAbsent(new Wound(cast.source.getUniqueId(), target.getUniqueId(), cast.skill), key -> { Dot made = new Dot(); made.next = now + 20; return made; });
        dot.cast = cast; dot.target = target; dot.power = k / times; dot.until = dot.next + (times - 1) * 20L;
    }
    protected final boolean suffers(Player source, LivingEntity target, String skill) { return dots.containsKey(new Wound(source.getUniqueId(), target.getUniqueId(), skill)); }
    /** Real fire that also shows on the target. It ticks from the DOT allowance. */
    protected final void burn(Cast cast, LivingEntity target, int ticks) { if (targeting.enemy(cast.source, target)) plugin.getCombatBalance().ignite(cast.source, target, ticks, cast.counted()); }

    // ---- help

    /** Spirit makes healing and shields up to 40% stronger. */
    protected final double support(Player source) {
        var stats = plugin.getPlayerStatsManager().getStats(source);
        return 1 + .4 * Math.min(1, stats.getTotalSpirit() / (3.0 * Math.max(1, stats.getLevel())));
    }
    /** Heals a share of the target's maximum health; the shared healing allowance still applies in combat. */
    protected final double heal(Cast cast, Player target, double fraction) {
        double help = target == cast.source ? 1 : hub.helping(cast.source);
        return !alive(cast) || target.isDead() ? 0 : plugin.getCombatBalance().heal(target, target.getMaxHealth() * fraction * support(cast.source) * help);
    }
    protected final double shield(Cast cast, Player target, double fraction, int ticks) {
        return !alive(cast) || target.isDead() ? 0 : hub.shield(cast.source, target, cast.skill, fraction * support(cast.source), ticks);
    }
    /** Mends a shield of this skill by a fraction, never beyond the full one. */
    protected final double refill(Cast cast, Player target, double fraction, double full, int ticks) {
        double support = support(cast.source);
        return !alive(cast) || target.isDead() ? 0 : hub.refill(cast.source, target, cast.skill, fraction * support, full * support, ticks);
    }

    /** Pays with health. False, and nothing happens, when the player could not survive it. */
    protected final boolean bleed(Player source, double fraction) {
        double cost = source.getMaxHealth() * fraction;
        if (source.getHealth() <= cost + 1) return false;
        source.setHealth(source.getHealth() - cost);
        return true;
    }
    protected final void mana(Player target, double amount) { if (plugin.getManaManager() != null) plugin.getManaManager().restoreMana(target, amount); }
    /** Brings a skill back sooner, or later when the seconds are negative: while a skill still lasts, its cooldown can be held that way. */
    protected final void hasten(Player player, String talentId, double seconds) {
        if (plugin.getTalentSkillManager() != null) plugin.getTalentSkillManager().reduceCooldown(player, talentId, seconds);
    }

    /** Nothing of this hit arrives. For the hook mitigate. Only the command of an admin gets through. */
    protected static void avert(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.KILL) return;
        event.setDamage(0); event.setCancelled(true);
    }

    /** Fire, poison, thorns and wounds that go on hurting strike nobody. For the hook mitigate: what catches, parries or answers one blow waits for a real one. */
    protected final boolean lingering(EntityDamageEvent event, LivingEntity attacker) {
        var monsters = plugin.getMonsterCombat();
        if (monsters != null && monsters.wounding() != null || SkillDamageGuard.isPeriodic(attacker) || SkillDamageGuard.isFireTick(attacker)) return true;
        var cause = event.getCause();
        return cause != null && switch (cause) { case FIRE, FIRE_TICK, LAVA, HOT_FLOOR, POISON, WITHER, THORNS, FALL -> true; default -> false; };
    }

    /** The caster or a friend walks faster for a while. Giving it again renews it. */
    protected final void speed(Cast cast, Player player, double share, int ticks) {
        hub.physique().lend(player, cast.skill, org.bukkit.attribute.Attribute.MOVEMENT_SPEED, share, org.bukkit.attribute.AttributeModifier.Operation.MULTIPLY_SCALAR_1, ticks);
    }

    // ---- movement

    /** Appears at a place at once. Choose it with Targeting.landing or slide. */
    protected final boolean blink(Cast cast, Location to) { return hub.move(cast.source, to); }
    /**
     * Carries the caster along the ground in a few ticks. The step action gets every position passed; the end
     * action runs once on arrival. False when something blocks the way at once.
     * A client may be late and then send several steps at once, so the whole way since the last look counts:
     * nobody who stood in it is jumped over.
     */
    protected final boolean rush(Cast cast, Vector direction, double distance, int ticks, Consumer<Location> step, Runnable end) {
        Location goal = targeting.slide(cast.source, direction, distance);
        if (goal == null) return false;
        int steps = Math.max(1, ticks); Location[] was = {cast.source.getLocation()};
        every(cast, 1, 1, steps + 1, i -> {
            Player source = cast.source;
            if (step != null) { Location at = source.getLocation(); between(was[0], at).forEach(step); was[0] = at; }
            if (i == steps) { source.setVelocity(new Vector(0, 0, 0)); source.setFallDistance(0); if (end != null) end.run(); return; }
            Vector velocity = goal.toVector().subtract(source.getLocation().toVector()).multiply(1.0 / (steps - i));
            if (velocity.length() > 2.4) velocity.normalize().multiply(2.4);
            source.setVelocity(velocity);
        });
        return true;
    }
    /** Points on the way from one place to the next, no more than a block apart; the last one is where the way ends. Whoever was moved far away by something else passed nobody. */
    static List<Location> between(Location from, Location to) {
        double far = from.getWorld() == to.getWorld() ? from.distance(to) : Double.MAX_VALUE; if (far > 12) return List.of(to);
        int parts = Math.max(1, (int) Math.ceil(far - 1e-6)); List<Location> way = new ArrayList<>(parts); Vector whole = to.toVector().subtract(from.toVector());
        for (int i = 1; i < parts; i++) way.add(from.clone().add(whole.clone().multiply((double) i / parts)));
        way.add(to); return way;
    }
    /** Throws a target away from a point, or toward it when the strength is negative. */
    protected final void shove(Cast cast, LivingEntity target, Location from, double strength, double lift) {
        Vector away = target.getLocation().toVector().subtract(from.toVector()).setY(0);
        if (away.lengthSquared() < 1e-4) away = Targeting.flat(cast.source);
        controls.push(target, away.normalize().multiply(strength).setY(lift));
    }

    // ---- projectiles and visuals

    /** Something an enemy shot or threw, seen in flight. The shooter is null for what monsters conjure; it flew in from against its velocity. */
    public record Incoming(Location at, Vector velocity, LivingEntity shooter, Runnable stop) {}
    /** A player's trident and ender pearl are items: to remove them in flight would be to destroy them. */
    public static boolean catchable(Projectile shot) { return !((shot instanceof Trident || shot instanceof EnderPearl) && shot.getShooter() instanceof Player); }
    /** What enemies of this player have in the air around a place right now. Stop what your skill catches. */
    protected final List<Incoming> incoming(Player source, Location at, double radius) {
        List<Incoming> found = new ArrayList<>();
        for (Entity entity : at.getWorld().getNearbyEntities(at, radius, radius, radius))
            if (entity instanceof Projectile shot && catchable(shot) && !(shot instanceof AbstractArrow arrow && arrow.isInBlock()) && shot.getShooter() instanceof LivingEntity shooter && targeting.enemy(source, shooter)
                    && shot.getLocation().distanceSquared(at) <= radius * radius) found.add(new Incoming(shot.getLocation(), shot.getVelocity(), shooter, shot::remove));
        if (plugin.getMonsterCombat() != null) for (var missile : plugin.getMonsterCombat().missiles())
            if (missile.at().getWorld().equals(at.getWorld()) && missile.at().distanceSquared(at) <= radius * radius) found.add(new Incoming(missile.at(), missile.velocity(), null, missile::finish));
        return found;
    }

    protected final Shot shoot(Cast cast, Location from, Vector velocity) { return new Shot(hub, cast, from, velocity); }
    /** Sends a configured shot on its way; the first step happens next tick. */
    protected final boolean launch(Shot shot) { return shots.size() + newShots.size() < MAX_SHOTS && newShots.add(shot); }
    protected final boolean launch(Shot shot, VfxRuntime.Effect effect) {
        if (!launch(shot)) return false;
        show(shot.cast, shot.at(), shot.velocity(), effect);
        return true;
    }
    /** Starts an effect at a world position with local +z along the direction. */
    protected final UUID show(Cast cast, Location at, Vector direction, VfxRuntime.Effect effect) {
        return show(cast, at, direction, effect, cast.ultimate() ? VisualStage.ULTIMATE : cast.talent == null ? VisualStage.STATUS : VisualStage.SKILL);
    }
    protected final UUID show(Cast cast, Location at, Vector direction, VfxRuntime.Effect effect, int priority) {
        VisualStage stage = hub.stage();
        return stage == null ? null : stage.show(cast.source, cast.skill, at, direction, effect, 0, priority);
    }
    /** At the caster's feet, facing where they look along the ground. */
    protected final UUID show(Cast cast, VfxRuntime.Effect effect) { return show(cast, cast.source.getLocation(), Targeting.flat(cast.source), effect); }
    /** An anchor that stays on an entity until the cast or the entity ends, or until nobody uses it any more. Show the effect at the entity's location. */
    protected final Anchor follow(Cast cast, Entity entity, double height) {
        Anchor anchor = new Anchor(v(entity.getLocation()).add(new VfxMath.V(0, height, 0)));
        follows.add(new Follow(cast, entity, height, new WeakReference<>(anchor)));
        return anchor;
    }
    protected static VfxMath.V v(Location at) { return VisualStage.v(at); }
    protected static VfxMath.V v(Vector vector) { return VisualStage.v(vector); }

    // ---- clock

    @Override public final void tick(long tick) {
        now = tick;
        while (!jobs.isEmpty() && jobs.peek().at <= now) {
            Job job = jobs.poll();
            if (alive(job.cast)) guarded(job.cast, job.action);
        }
        shots.addAll(newShots); newShots.clear();
        for (Shot shot : shots) {
            if (shot.finished()) continue;
            if (alive(shot.cast)) guarded(shot.cast, shot::tick);
            if (!shot.finished() && !alive(shot.cast)) shot.finish();
        }
        shots.removeIf(Shot::finished);
        for (var iterator = follows.iterator(); iterator.hasNext(); ) {
            Follow follow = iterator.next();
            Anchor anchor = follow.anchor.get();
            if (anchor != null && !anchor.ended() && alive(follow.cast) && !follow.entity.isDead() && follow.entity.isValid() && follow.entity.getWorld().equals(follow.cast.origin.getWorld())) {
                anchor.move(v(follow.entity.getLocation()).add(new VfxMath.V(0, follow.height, 0)));
                continue;
            }
            follow.end(); iterator.remove();
        }
        for (var entry : List.copyOf(dots.entrySet())) {
            Dot dot = entry.getValue();
            if (!alive(dot.cast) || dot.target.isDead() || !dot.target.isValid()) { dots.remove(entry.getKey()); continue; }
            if (dot.next > now) continue;
            hit(dot.cast, dot.target, dot.power, DamagePool.DOT);
            dot.next += 20;
            if (dot.next > dot.until) dots.remove(entry.getKey());
        }
        for (Marks group : marks) group.tick(now);
        for (Placed<?> group : placed) group.tick(now);
        for (Gauge gauge : gauges) gauge.tick(now);
        windows.values().removeIf(window -> window.until <= now || !alive(window.cast));
        for (Mode mode : List.copyOf(modes.values())) mode.tick();
        onTick(now);
    }
    final void guarded(Cast cast, Runnable action) {
        try { action.run(); }
        catch (RuntimeException error) { cast.stop(); plugin.getLogger().log(Level.SEVERE, "技能 " + cast.skill + " 出錯，先停下來", error); }
    }
    @Override public final void cancel(Player player) {
        UUID id = player.getUniqueId();
        epochs.merge(id, 1, Integer::sum);
        jobs.removeIf(job -> job.cast.source.getUniqueId().equals(id));
        for (List<Shot> list : List.of(shots, newShots)) for (Shot shot : list) if (shot.cast.source.getUniqueId().equals(id)) shot.finish();
        for (Follow follow : follows) if (follow.cast.source.getUniqueId().equals(id)) follow.end();
        dots.keySet().removeIf(wound -> wound.source.equals(id));
        for (Marks group : marks) group.cancel(player);
        for (Placed<?> group : placed) group.cancel(player);
        for (Gauge gauge : gauges) gauge.cancel(player);
        windows.keySet().removeIf(press -> press.source.equals(id));
        Mode mode = mode(player);
        if (mode != null) mode.finish(Mode.End.BROKEN);
        onCancel(player);
    }
    @Override public final void forget(LivingEntity target) {
        UUID id = target.getUniqueId();
        dots.keySet().removeIf(wound -> wound.target.equals(id));
        for (Marks group : marks) group.forget(target);
        onForget(target);
    }
    @Override public final void clear() {
        jobs.clear(); shots.forEach(Shot::finish); newShots.forEach(Shot::finish); shots.clear(); newShots.clear();
        follows.forEach(Follow::end); follows.clear(); dots.clear();
        for (Marks group : marks) group.clear();
        for (Placed<?> group : placed) group.clear();
        for (Gauge gauge : gauges) gauge.clear();
        windows.clear();
        for (Mode mode : List.copyOf(modes.values())) mode.finish(Mode.End.BROKEN);
        onClear();
    }
    /** For state a branch keeps per player, per target or in the world. */
    protected void onTick(long now) {}
    protected void onCancel(Player player) {}
    protected void onForget(LivingEntity target) {}
    protected void onClear() {}
}
