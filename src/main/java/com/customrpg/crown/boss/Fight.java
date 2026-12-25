package com.customrpg.crown.boss;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownData;
import com.customrpg.managers.MobManager;
import com.customrpg.mobs.combat.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VfxRuntime.Effect;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.*;

/**
 * The base of every boss fight. It keeps the rhythm: choose an attack, warn, strike, breathe. It also keeps the phases,
 * the opening, helpers, hazards, words and the cleaning up. A fight adds what its boss does and how that looks.
 */
public abstract class Fight {
    public enum State { ENTRANCE, FIGHT, FALL, OVER }
    /** Everything a fight is born with. */
    public record Setting(CustomRPG plugin, CrownData.Boss boss, BossPlan plan, BossArena arena, Cast cast, Random random) {}
    /** A part of the floor. Every {@link Shape} is one: {@code shape::covers}. */
    public interface Zone { boolean covers(double x, double z); }

    /** For strikes that only hurt. */
    protected static final Consumer<Player> ONLY = player -> {};
    private static final int MIND = 120, STEP = 8, HUSH = 100, BUBBLE = 60, REPEAT = VfxRuntime.MAX_DURATION - 100;
    /** A throw of strength 1 carries about this many blocks. */
    private static final double REACH = 3, RAGE = 1.5, THROW = 5;

    private static final class Fixture {
        final String id; final Anchor anchor; final Function<Anchor, Effect> make; final boolean carried;
        long shown;
        Fixture(String id, Anchor anchor, Function<Anchor, Effect> make, boolean carried) { this.id = id; this.anchor = anchor; this.make = make; this.carried = carried; }
    }

    protected final CustomRPG plugin;
    protected final MonsterCombat combat;
    protected final BossArena arena;
    protected final Random random;
    protected final Theme theme;
    final CrownData.Boss boss;
    final BossPlan plan;
    private final Cast cast;
    /** Scenery belongs to the place, not to the body, so it survives the body and has a budget of its own. */
    private final UUID place = UUID.randomUUID();
    private final List<Attack> attacks = new ArrayList<>();
    private final List<Act> busy = new ArrayList<>(), scenes = new ArrayList<>();
    private final List<Threat> threats = new ArrayList<>();
    private final List<Spot> spots = new ArrayList<>();
    private final List<LivingEntity> adds = new ArrayList<>();
    private final List<Fixture> fixtures = new ArrayList<>();
    /** Owners of the effects of single attacks. */
    private final List<UUID> shows = new ArrayList<>();
    private final Map<EquipmentSlot, ItemStack> clothes = new EnumMap<>(EquipmentSlot.class);
    private final Map<String, Long> said = new HashMap<>();
    /** Everything the boss has said so far. */
    private final Set<String> heard = new HashSet<>();
    private List<Player> fighters = List.of();
    private LivingEntity body;
    private State state = State.ENTRANCE;
    private V facing = V.FORWARD;
    private int phase = 1;
    private long began, until, rested, openUntil, immune, quiet, stepped;
    private double guard = 1;
    private boolean enraged, wasOpen;
    private Attack current, last, forced;
    private BossVfx.Opening sign;
    private Player prey;
    private long preyUntil;
    /** Told about every strike that nobody could have seen coming. Tests listen, the game does not. */
    Consumer<String> referee = fault -> {};

    protected Fight(Setting setting) {
        plugin = setting.plugin();
        combat = plugin.getMonsterCombat();
        boss = setting.boss();
        plan = setting.plan();
        arena = setting.arena();
        cast = setting.cast();
        random = setting.random();
        theme = plan.theme();
    }

    // ---- what a fight fills in

    /** The boss appears. Draw it and say how long it takes, 40 to 80 ticks. Nobody is hurt during that time. */
    protected abstract int entrance();
    /** The boss falls in its own way. Its body is hidden by now; draw what is left of it for 60 to 100 ticks. */
    protected abstract int fall();
    /** When it says its last words, in ticks after the last blow. */
    protected int lastWords() { return 0; }
    /** A phase begins, counted from 2. Return how long the change takes; until then it neither attacks nor bleeds. */
    protected int phase(int number) { return 0; }
    /** Every tick of the fight itself, also while an attack runs. */
    protected void tick() {}
    /** Somebody struck the boss for a share of its health. */
    protected void hurt(Player by, double share) {}
    /** The opening begins. Let the boss sag. */
    protected void opened() {}
    /** The opening is over. */
    protected void closed() {}
    /** A helper died. */
    protected void lost(LivingEntity add) {}
    /** Where it stands when the fight begins. */
    protected Location home() { return boss.at().in(arena.world()); }
    /** Whether an attack makes sense right now. Numbers like distance and phase have been looked at already. */
    protected boolean wants(Attack attack) { return true; }
    /** Between two attacks. The ordinary boss walks up to its target. */
    protected void stalk(Player target) { walk(target.getLocation(), REACH, 1); }
    /** Whom the boss is after. It changes its mind every few seconds and prefers whoever is near. */
    protected Player aim() {
        if (plugin.getTalentRuntimes().taunts().bait(body) instanceof Player caller && fighters.contains(caller)) return prey = caller;
        if (prey != null && now() < preyUntil && fighters.contains(prey)) return prey;
        preyUntil = now() + MIND;
        return fighters.isEmpty() ? null : random.nextInt(3) > 0 ? nearest(at()) : fighters.get(random.nextInt(fighters.size()));
    }

    // ---- attacks

    /** Teaches the boss an attack. Its numbers come from crown/bosses.yml under the same name. */
    protected final Attack attack(String id, Attack.Move move) {
        var made = new Attack(id, plan.attack(id), move);
        attacks.add(made);
        return made;
    }
    /** An act of the boss. It ends with its death, and a change of phase or an opening breaks it off. */
    protected final Act act() {
        Act act = combat.act(body).steadfast();
        busy.removeIf(old -> !old.running());
        busy.add(act);
        return act;
    }
    /** Something the arena does, whatever happens to the boss: a stone that rolls on, a puddle. It ends with the fight. */
    protected final Act scene() {
        State now = state;
        Act act = combat.scene(() -> state == now || now == State.ENTRANCE && state == State.FIGHT);
        scenes.removeIf(old -> !old.running());
        scenes.add(act);
        return act;
    }
    /** The ordinary attack: shows where it lands and lands there. Schedule what follows on the same act. */
    protected final Act strike(Attack attack, Shape shape, Consumer<Player> also) {
        Act act = act();
        warn(act, shape, attack.windup);
        return act.later(attack.windup, () -> hit(shape, attack.k, also));
    }
    /** Jumps to a place without hurting anybody. It is broken off together with the act. */
    protected final void jump(Act act, Location to, int flight) {
        Act leap = combat.leap(body, to, flight, () -> {}).steadfast();
        act.onEnd(done -> { if (!done) leap.stop(); });
    }
    /** Runs the length of a lane and hits whoever stands in it. It stops at walls and at the rim. */
    protected final Act charge(Attack attack, Vector direction, double distance, int ticks, double width, Consumer<Player> also, Runnable arrived) {
        Location from = at();
        double way = Math.max(1, Math.min(distance, arena.toRim(from, direction) - 1));
        int run = Math.max(2, (int) Math.round(ticks * way / distance));
        var lane = lane(from, direction, way + 1.5, width * 2);
        long start = now() + attack.windup;
        Act act = act();
        warn(act, lane, attack.windup);
        var swath = new Shape.Lane(lane.at(), lane.direction(), lane.length() + 1, lane.width() + 1.4);
        expect(act, new Threat(now(), start, start + run + 2, tick -> swath::covers));
        boolean[] there = {false};
        return act.later(attack.windup, () -> {
            busy.add(combat.charge(body, direction, way, run, width, met -> {
                // Whoever stands behind it when it starts was not warned and is not run over.
                if (swath.covers(met.getLocation().getX(), met.getLocation().getZ())) touch(met, attack.k, also);
            }, () -> there[0] = true).steadfast());
            act.every(1, 1, run + 4, i -> { if (there[0]) { act.stop(); arrived.run(); } });
        });
    }
    /** Jumps and comes down on whoever did not leave the circle. */
    protected final Act leap(Attack attack, Location to, int flight, double radius, Consumer<Player> also) {
        Location goal = combat.floor(arena.inside(to, 1.5));
        Shape landing = circle(goal, radius);
        Act act = act();
        warn(act, landing, attack.windup + flight);
        face(goal);
        return act.later(attack.windup, () -> busy.add(combat.leap(body, goal, flight, () -> {}).steadfast()))
                .later(attack.windup + flight, () -> hit(landing, attack.k, also));
    }

    // ---- where

    protected final long now() { return combat.now(); }
    /** Ticks since the fight itself began. */
    protected final int age() { return (int) (now() - began); }
    protected final int phase() { return phase; }
    protected final LivingEntity body() { return body; }
    protected final Location at() { return body.getLocation(); }
    protected final Location center() { return arena.center(); }
    protected final V facing() { return facing; }
    protected final Vector forward() { return new Vector(facing.x(), 0, facing.z()); }
    protected final Location ahead(double distance) { return at().add(facing.x() * distance, 0, facing.z() * distance); }
    protected final double number(String name) { return plan.number(name); }
    /** Everybody who is fighting right now, alive and inside the arena. */
    protected final List<Player> fighters() { return fighters; }
    protected final Player nearest(Location to) {
        return fighters.stream().min(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(to))).orElse(null);
    }
    /** Some fighters, each once, the present target first. */
    protected final List<Player> some(int most) {
        List<Player> all = new ArrayList<>(fighters);
        Collections.shuffle(all, random);
        if (prey != null && all.remove(prey)) all.addFirst(prey);
        return all.subList(0, Math.min(most, all.size()));
    }
    /** A number that grows with the group: the first for one fighter, the second for eight. */
    protected final int many(int alone, int eight) { return (int) Math.round(alone + (eight - alone) * Math.clamp((fighters.size() - 1) / 7.0, 0, 1)); }

    protected final Shape.Circle circle(Location at, double radius) { return new Shape.Circle(VisualStage.v(at), radius); }
    protected final Shape.Ring ring(Location at, double inner, double outer) { return new Shape.Ring(VisualStage.v(at), inner, outer); }
    /** In front of the boss. */
    protected final Shape.Cone cone(double range, double degrees) { return new Shape.Cone(VisualStage.v(at()), facing, range, degrees); }
    protected final Shape.Lane lane(Location from, Vector direction, double length, double width) {
        return new Shape.Lane(VisualStage.v(from), VisualStage.v(direction), length, width);
    }

    // ---- harm

    /** Draws where something will strike. Strike there with the same act after the same number of ticks; both are broken off together. */
    protected final void warn(Act act, Shape shape, int ticks) {
        sign(act, shape, ticks, Danger.Tone.HARM);
        long strike = now() + ticks;
        expect(act, new Threat(now(), strike, strike, tick -> shape::covers));
    }
    private void sign(Act act, Shape shape, int ticks, Danger.Tone tone) {
        UUID owner = UUID.randomUUID();
        combat.warn(owner, arena.world(), shape, ticks, theme, tone);
        act.onEnd(done -> { if (!done) combat.stage().cancel(owner); });
    }
    private void expect(Act act, Threat threat) {
        threats.add(threat);
        act.onEnd(done -> { if (!done) threat.cancel(); });
    }
    /** Strikes everybody on a shape that was announced, and does something more to each of them. */
    protected final int hit(Shape shape, double k, Consumer<Player> also) {
        List<Player> victims = fighters.stream().filter(player -> Math.abs(player.getLocation().getY() - shape.at().y()) <= 3).toList();
        return hit(victims, shape::covers, k, also);
    }
    private int hit(List<Player> people, Zone zone, double k, Consumer<Player> also) {
        int struck = 0;
        for (Player player : people) {
            Location feet = player.getLocation();
            if (!zone.covers(feet.getX(), feet.getZ())) continue;
            touch(player, k, also);
            struck++;
        }
        return struck;
    }
    private void touch(Player victim, double k, Consumer<Player> also) {
        if (state != State.FIGHT || !combat.fair(victim)) return;
        Location feet = victim.getLocation();
        if (k > 0 && threats.stream().noneMatch(threat -> threat.covers(feet.getX(), feet.getZ(), now()) && now() - threat.shown >= Threat.FAIR))
            referee.accept((current == null ? "something" : current.id) + " struck without a warning at tick " + age());
        combat.strike(body, victim, k * strength());
        also.accept(victim);
    }
    private double strength() { return plan.damage() * (enraged ? RAGE : 1); }
    /**
     * The whole floor is struck except these places, which are marked as safe.
     * Show players why: draw what happens to the floor yourself.
     */
    protected final Act flood(Act act, List<? extends Shape> safe, int windup, double k, Consumer<Player> also) { return flood(act, safe, windup, k, also, true); }
    /** @param marked false when the fight draws the safe places itself; make them green then */
    protected final Act flood(Act act, List<? extends Shape> safe, int windup, double k, Consumer<Player> also, boolean marked) {
        if (marked) for (Shape shape : safe) sign(act, shape, windup, Danger.Tone.SAFE);
        Zone rest = (x, z) -> safe.stream().noneMatch(shape -> shape.covers(x, z));
        long strike = now() + windup;
        expect(act, new Threat(now(), strike, strike, tick -> rest));
        return act.later(windup, () -> hit(fighters, rest, k, also));
    }
    /**
     * Follows some players wherever they go and strikes them, unless they have reached one of these places.
     * Draw who is meant and where to go. @param also told about those who were struck
     */
    protected final Act doom(Act act, List<Player> who, List<? extends Shape> safe, int windup, double k, Consumer<Player> also) {
        Zone rest = (x, z) -> safe.stream().noneMatch(shape -> shape.covers(x, z));
        long strike = now() + windup;
        expect(act, new Threat(now(), strike, strike, tick -> rest));
        return act.later(windup, () -> hit(fighters.stream().filter(who::contains).toList(), rest, k, also));
    }
    /**
     * Something that travels over the floor and hits everybody in its way once: a stone, a wave, a wall. Say so when the
     * warning begins, not when it starts to roll: the delay is the time players have. Draw it with the same numbers.
     */
    protected final Act moving(Act act, int delay, int ticks, IntFunction<Zone> where, double k, Consumer<Player> also) {
        long start = now() + delay;
        expect(act, new Threat(now(), start, start + ticks - 1, tick -> where.apply((int) (tick - start))));
        Set<UUID> met = new HashSet<>();
        return act.every(delay, 1, ticks, i -> {
            Zone zone = where.apply(i);
            for (Player player : fighters) {
                Location feet = player.getLocation();
                if (zone.covers(feet.getX(), feet.getZ()) && feet.getY() - arena.floor() < 4 && met.add(player.getUniqueId())) touch(player, k, also);
            }
        });
    }
    /** Throws something. Give it an effect that follows {@code missile.anchor}. */
    protected final Missile shoot(Location from, Vector velocity, double k, Consumer<Player> also) {
        Missile missile = combat.launch(from, velocity);
        long born = now();
        var threat = new Threat(born - Threat.FAIR + 4, born, born + 400, tick -> {
            Location there = missile.at().add(missile.velocity().multiply(Math.max(0, tick - now())));
            return (x, z) -> !missile.finished() && Math.hypot(x - there.getX(), z - there.getZ()) < 1.3;
        });
        threats.add(threat);
        return missile.onHit((thrown, player) -> { touch(player, k, also); threat.cancel(); return true; });
    }
    /** Fire that does its own damage, in place of the fire of the game. */
    protected final void burn(Player victim, double k, int ticks) { if (state == State.FIGHT) combat.burn(body, victim, k * strength(), ticks); }
    /** Takes everything off somebody that slows or holds him. */
    protected final void free(Player victim) { plugin.getTalentRuntimes().controls().cleanse(victim); }
    /** Throws somebody away from a place, or toward it when negative, but never out of the arena. */
    protected final void shove(Player victim, Location from, double strength) {
        Vector way = victim.getLocation().subtract(from).toVector().setY(0).multiply(Math.signum(strength));
        double room = arena.toRim(victim.getLocation(), way);
        combat.shove(victim, from, strength * Math.clamp(room / (Math.abs(strength) * THROW), .05, 1), .32);
    }

    // ---- body

    protected final void face(Location to) {
        V way = new V(to.getX() - at().getX(), 0, to.getZ() - at().getZ());
        if (way.length() > .05) face(way);
    }
    protected final void face(V direction) {
        facing = new V(direction.x(), 0, direction.z()).unit();
        cast.turn(body, (float) Math.toDegrees(Math.atan2(-facing.x(), facing.z())));
    }
    /** Turns toward a place, but not faster than this many degrees in one tick. */
    protected final void turn(Location to, double degrees) {
        V wish = new V(to.getX() - at().getX(), 0, to.getZ() - at().getZ());
        if (wish.length() < .05) return;
        double off = Math.atan2(facing.z() * wish.x() - facing.x() * wish.z(), facing.dot(wish)), most = Math.toRadians(degrees);
        face(VfxMath.rotate(facing, V.UP, Math.clamp(off, -most, most)));
    }
    /** Walks to a place and stops at a distance from it. Call it as often as you like. */
    protected final void walk(Location to, double stop, double speed) {
        if (now() < stepped) return;
        stepped = now() + STEP;
        if (at().distance(to) <= stop) { halt(); face(to); return; }
        face(to);
        if (!(body instanceof Mob mob)) return;
        Location goal = arena.inside(to, 1);
        if (mob.isAware()) mob.getPathfinder().moveTo(goal, speed);
        else body.setVelocity(forward().multiply(.22 * speed));
    }
    protected final void halt() { if (body instanceof Mob mob) mob.getPathfinder().stopPathfinding(); }
    /** Takes off what it wears and makes the body invisible, when a fight draws the boss itself. */
    protected final void hide() {
        body.setInvisible(true);
        for (EquipmentSlot slot : clothes.keySet()) wear(slot, false);
    }
    /** Puts one piece of its clothes on or takes it off. */
    protected final void wear(EquipmentSlot slot, boolean on) {
        var worn = body.getEquipment();
        if (worn != null && clothes.containsKey(slot)) worn.setItem(slot, on ? clothes.get(slot) : null, true);
    }

    // ---- what makes a fight more than its attacks

    /** The weakness players have earned: for some time the boss stands still and takes more damage. Shown the same way for every boss. */
    protected final void open(int ticks) {
        if (state != State.FIGHT || isOpen() || now() < immune) return;
        stopAttack();
        openUntil = now() + ticks;
        wasOpen = true;
        sign = new BossVfx.Opening(signHeight(), signRadius(), ticks);
        show("opening", sign);
        speak(weakness());
        opened();
    }
    /** Something makes the present opening last longer. Pieces of the ring on the floor light up again. */
    protected final void longer(int ticks) {
        if (!isOpen()) return;
        openUntil += ticks;
        sign.longer(ticks);
    }
    /** Under which name the words of this opening stand, for a boss with more than one kind. */
    protected String weakness() { return "opening"; }
    /** Where the golden arrow of the opening hangs and how wide its ring is, for bosses that are bigger than their body. */
    protected double signHeight() { return body.getHeight(); }
    protected double signRadius() { return Math.max(1.5, body.getWidth() + .9); }
    protected final boolean isOpen() { return now() < openUntil; }
    /** Factor on the damage it takes while it is not open: .3 behind a shield, 1 without. */
    protected final void guard(double factor) { guard = factor; }
    /** A part of it or of the arena that players can strike. */
    protected final Spot spot(Location at, double width, double height) {
        var made = new Spot(cast.spot(at, width, height));
        spots.add(made);
        return made;
    }
    /** Calls a helper, unless there are enough of them. Null then, or when there is no room. */
    protected final LivingEntity add(String kind, Location at) {
        if (adds().size() >= plan.adds() || state != State.FIGHT) return null;
        LivingEntity made = cast.add(kind, combat.floor(arena.inside(at, 1)), boss.level());
        if (made == null) return null;
        adds.add(made);
        if (made instanceof Mob mob) mob.setTarget(nearest(at));
        return made;
    }
    protected final List<LivingEntity> adds() {
        adds.removeIf(add -> add.isDead() || !add.isValid());
        return List.copyOf(adds);
    }
    /** Something lies there for whoever steps on it first. */
    protected final Act pickup(Location at, double radius, int ticks, Consumer<Player> taken) {
        Act act = scene();
        return act.every(1, 2, Math.max(1, ticks / 2), i -> {
            for (Player player : fighters) if (player.getLocation().distance(at) <= radius) { act.stop(); taken.accept(player); return; }
        });
    }

    // ---- words

    /** Says one of the lines under this name. Seldom: what comes too soon after another line is swallowed. */
    protected final void say(String name) {
        if (now() >= quiet && now() - said.getOrDefault(name, -100_000L) > HUSH * 3) speak(name);
    }
    /** Says it the first time and never again in this fight: what players have to understand once. */
    protected final void tell(String name) { if (!said.containsKey(name)) say(name); }
    /** One or two words over its head, without a line in the chat: counting, for example. */
    protected final void call(String word, int ticks) { if (body.isValid()) cast.bubble(body, Component.text(word, TextColor.color(theme.accent())), ticks); }
    /** The same for moments that must not be missed. */
    final void speak(String name) {
        String line = plan.line(name, heard, random);
        if (line == null) return;
        heard.add(line);
        said.put(name, now());
        quiet = now() + HUSH;
        // What stands in quotation marks is spoken, everything else is told.
        boolean spoken = line.startsWith("「");
        Component words = Component.text(line, spoken ? NamedTextColor.WHITE : NamedTextColor.GRAY);
        Component chat = spoken ? Component.text(boss.name() + "：", TextColor.color(theme.color())).append(words) : words.decorate(TextDecoration.ITALIC);
        audience().forEach(player -> player.sendMessage(chat));
        if (spoken && body.isValid()) cast.bubble(body, words, BUBBLE);
    }
    /** All lines under this name in their order, for things that are read out one after the other. */
    protected final List<String> words(String name) { return plan.lines().getOrDefault(name, List.of()); }
    /** The light goes out for everybody who is here. Leave it at moments, nobody can dodge what he does not see. */
    protected final void darken(int ticks) { fighters.forEach(player -> cast.darken(player, ticks)); }
    /** Fighters and everybody close enough to watch. */
    final Collection<Player> audience() { return arena.world().getNearbyPlayers(center(), arena.radius() + 12); }

    // ---- showing it

    /** An effect at the feet of the boss, with local +z where it looks. */
    protected final void show(String id, Effect effect) {
        // What is shown under the name of a body vanishes together with it.
        combat.stage().show(state == State.FALL ? place : body.getUniqueId(), id, at(), forward(), effect, 0, VisualStage.SKILL);
    }
    /** An effect of the arena. It stays when the boss is gone. */
    protected final void show(String id, Location at, Vector direction, Effect effect) {
        combat.stage().show(place, id, at, direction, effect, 0, VisualStage.SKILL);
    }
    /** An effect of one attack. When the attack is broken off it is gone at once, like the warnings, so nothing threatens that will not come. */
    protected final void show(Act act, String id, Location at, Vector direction, Effect effect) {
        UUID owner = UUID.randomUUID();
        shows.add(owner);
        combat.stage().show(owner, id, at, direction, effect, 0, VisualStage.SKILL);
        act.onEnd(done -> { if (!done) combat.stage().cancel(owner); });
    }
    /** Scenery for the whole fight. End its anchor to take it away; move and turn it as you like. */
    protected final Anchor fixture(String id, Location at, Vector direction, Function<Anchor, Effect> make) { return fixture(id, at, direction, make, false); }
    /** Something the boss carries: it follows its feet and looks where the boss looks. */
    protected final Anchor carried(String id, Function<Anchor, Effect> make) { return fixture(id, at(), forward(), make, true); }
    private Anchor fixture(String id, Location at, Vector direction, Function<Anchor, Effect> make, boolean carried) {
        var fixture = new Fixture(id, new Anchor(VisualStage.v(at)).turn(VisualStage.v(direction)), make, carried);
        fixtures.add(fixture);
        put(fixture);
        return fixture.anchor;
    }
    private void put(Fixture fixture) {
        V at = fixture.anchor.start(), way = fixture.anchor.direction() == null ? V.FORWARD : fixture.anchor.direction();
        fixture.shown = now();
        combat.stage().show(place, fixture.id, new Location(arena.world(), at.x(), at.y(), at.z()), new Vector(way.x(), way.y(), way.z()),
                fixture.make.apply(fixture.anchor), 0, VisualStage.ULTIMATE);
    }
    protected final void sound(Location at, String sound, double volume, double pitch) {
        show("sound", at, new Vector(0, 0, 1), new BossVfx.Cue(sound, (float) volume, (float) pitch));
    }

    // ---- the service drives it

    final State state() { return state; }
    final int phases() { return plan.phases().size() + 1; }
    final boolean enraged() { return enraged; }
    final List<Threat> threats() { return threats; }
    final List<Spot> spots() { spots.removeIf(Spot::gone); return spots; }
    final List<Attack> attacks() { return attacks; }
    final Attack current() { return current; }
    /** Decides what the next attack will be, whatever its distance, cooldown and weight. */
    protected final void force(String id) { forced = attacks.stream().filter(attack -> attack.id.equals(id)).findFirst().orElseThrow(); }
    final boolean owns(Entity entity) { return entity.equals(body) || spots.stream().anyMatch(spot -> spot.body.equals(entity)) || adds.contains(entity); }

    /** Full health, for as many fighters as there were at the start. */
    final double most() { return MobManager.hasVirtualHP(body) ? MobManager.getVirtualMaxHP(body) : body.getMaxHealth(); }
    protected final double health() {
        return Math.clamp(MobManager.hasVirtualHP(body) ? MobManager.getVirtualCurrentHP(body) / most() : body.getHealth() / Math.max(.01, most()), 0, 1);
    }
    /** For trying a later part of the fight. */
    final void health(double share) {
        if (MobManager.hasVirtualHP(body)) MobManager.setVirtualCurrentHP(body, most() * share); else body.setHealth(Math.max(.01, most() * share));
    }
    /** Factor on every hit it takes. Zero while it appears, changes or falls. */
    final double taken() { return state != State.FIGHT || now() < immune ? 0 : isOpen() ? 1 + plan.bonus() : guard; }

    /** @return false when there is no room for the body */
    final boolean begin() {
        body = cast.boss("boss_" + boss.id(), home(), boss.level());
        if (body == null) return false;
        var worn = body.getEquipment();
        if (worn != null) for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HAND))
            clothes.put(slot, worn.getItem(slot) == null ? null : worn.getItem(slot).clone());
        see();
        face(boss.entry().in(arena.world()));
        until = now() + entrance();
        return true;
    }
    final void advance() {
        see();
        for (Fixture fixture : List.copyOf(fixtures)) keep(fixture);
        switch (state) {
            case ENTRANCE -> { if (now() >= until) { state = State.FIGHT; began = now(); rested = now() + 20; } }
            case FIGHT -> run();
            case FALL -> { if (now() >= until) end(); }
            case OVER -> {}
        }
    }
    private void see() { fighters = combat.players(center(), arena.radius() + 12).stream().filter(player -> arena.contains(player.getLocation())).toList(); }
    private void keep(Fixture fixture) {
        if (fixture.anchor.ended()) { fixtures.remove(fixture); return; }
        if (fixture.carried && body.isValid()) fixture.anchor.move(VisualStage.v(at())).turn(facing);
        if (now() - fixture.shown >= REPEAT) put(fixture);
    }
    private void run() {
        threats.removeIf(threat -> threat.past(now()));
        leash();
        while (phase <= plan.phases().size() && health() <= plan.phases().get(phase - 1)) {
            stopAttack();
            openUntil = 0;
            if (wasOpen) { wasOpen = false; closed(); }
            speak("phase" + ++phase);
            immune = now() + phase(phase);
            rested = immune + 10;
        }
        if (!enraged && age() >= plan.enrage()) {
            enraged = true;
            speak("enrage");
            carried("rage", BossVfx.Rage::new);
        }
        if (wasOpen && !isOpen()) { wasOpen = false; rested = now() + 16; closed(); }
        tick();
        if (state == State.FIGHT && now() >= immune && !isOpen()) direct();
    }
    private void direct() {
        if (current != null) {
            if (busy.stream().anyMatch(Act::running)) return;
            rested = now() + Math.max(4, Math.round(current.numbers.rest() * plan.pace() * (enraged ? .5 : 1)));
            current = null;
        }
        prey = aim();
        if (prey == null) { halt(); return; }
        if (body instanceof Mob mob) mob.setTarget(prey);
        Attack next = now() < rested ? null : forced != null ? forced : choose(at().distance(prey.getLocation()));
        if (next == null) { stalk(prey); return; }
        forced = null;
        halt();
        face(prey.getLocation());
        next.ready = now() + next.numbers.cooldown();
        last = current = next;
        next.move.run(next, prey);
    }
    /** Never the same twice in a row. */
    private Attack choose(double distance) {
        List<Attack> possible = attacks.stream().filter(attack -> attack != last && attack.fits(phase, distance, now()) && wants(attack)).toList();
        int all = possible.stream().mapToInt(attack -> attack.numbers.weight()).sum();
        if (all == 0) return null;
        int pick = random.nextInt(all);
        for (Attack attack : possible) if ((pick -= attack.numbers.weight()) < 0) return attack;
        return null;
    }
    private void stopAttack() {
        List.copyOf(busy).forEach(Act::stop);
        busy.clear();
        current = null;
        body.setVelocity(new Vector());
        halt();
    }
    private void leash() {
        Location at = at();
        if (arena.distance(at) <= arena.radius() && Math.abs(at.getY() - arena.floor()) < 8) return;
        Location back = combat.floor(arena.inside(at, .5));
        back.setYaw(at.getYaw());
        body.teleport(back);
    }

    /** Somebody struck a body of this fight. */
    final void struck(LivingEntity target, Player by, double amount) {
        if (state != State.FIGHT) return;
        double share = amount / Math.max(1, most());
        if (target.equals(body)) { hurt(by, share); return; }
        for (Spot spot : List.copyOf(spots)) if (spot.body.equals(target)) spot.struck(by, share);
        spots.removeIf(Spot::gone);
    }
    final void died(LivingEntity who) { if (adds.remove(who) && state == State.FIGHT) lost(who); }
    /** The last blow has landed. What follows is only a picture. */
    final void fallen() {
        Location at = at();
        clear();
        openUntil = 0;
        state = State.FALL;
        hide();
        int wait = lastWords();
        if (wait <= 0) speak("end"); else scene().later(wait, () -> speak("end"));
        until = now() + fall();
    }
    /** Everything this fight put into the world is taken out again. */
    final void end() {
        if (state == State.OVER) return;
        state = State.OVER;
        clear();
        if (body != null) { combat.stage().cancel(body.getUniqueId()); if (!body.isDead()) body.remove(); }
    }
    private void clear() {
        List.copyOf(busy).forEach(Act::stop);
        List.copyOf(scenes).forEach(Act::stop);
        busy.clear();
        scenes.clear();
        threats.clear();
        current = null;
        spots.forEach(Spot::remove);
        spots.clear();
        adds().forEach(Entity::remove);
        adds.clear();
        fixtures.forEach(fixture -> fixture.anchor.end());
        fixtures.clear();
        shows.forEach(combat.stage()::cancel);
        shows.clear();
        combat.stage().cancel(place);
        if (body != null) combat.stage().cancel(body.getUniqueId());
    }
}
