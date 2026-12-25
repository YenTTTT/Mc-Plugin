package com.customrpg.talents.series.chicken;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.potion.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.IntFunction;

/** The skills that are played: the feather duster, the curse and the line of chicks, and what lies around in the yard for others to step into. */
abstract class Games extends SeriesRuntime {
    /** What each smack takes of the whole power. */
    private static final double[] SMACKS = {.28, .28, .44};
    /** One peck of the line and how often it hurts the same enemy; what the first and the second ring around him are worth. Shares of the whole power. */
    private static final double NIP = .1, BEAK = .75;
    private static final double[] RINGS = {.5, .25};
    private static final int NIPS = 5, NIP_EVERY = 12;
    /** Golden eggs cannot be picked up before they have come to rest, and the shield from one lasts so long. */
    private static final int TREAT = 160;
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};

    private static final class Dusting {
        final Cast cast; final Anchor anchor; int asked = 1, done; boolean idle, shaken;
        Dusting(Cast cast, Anchor anchor) { this.cast = cast; this.anchor = anchor; }
    }
    /** Somebody who is a chicken at the moment. The body stays where it is and is only hidden. */
    private static final class Hex {
        final Cast cast; final LivingEntity target; final Anchor anchor; final Tally health; final long until; final boolean veiled;
        Hex(Cast cast, LivingEntity target, Anchor anchor, long until, boolean veiled) { this.cast = cast; this.target = target; this.anchor = anchor; this.until = until; this.veiled = veiled; health = new Tally(target); }
    }
    private record Blinded(LivingEntity target, Anchor anchor) {}
    private static final class Line {
        final Cast cast; final Conga conga; final Anchor anchor; final List<Flock.Bird> lent; final long until;
        List<LivingEntity> caught = List.of(); UUID first;
        final Map<UUID, Integer> nips = new HashMap<>(); final Map<UUID, Integer> rings = new HashMap<>(); final Map<UUID, Long> ready = new HashMap<>();
        Line(Cast cast, Conga conga, Anchor anchor, List<Flock.Bird> lent, long until) { this.cast = cast; this.conga = conga; this.anchor = anchor; this.lent = lent; this.until = until; }
    }
    private record Clutch(List<Location> eggs, Set<UUID> fed) {}

    protected final Marks yolks = marks(ChickenVfx::hat), ruffled = marks(ChickenVfx::ruffle);
    private final Map<UUID, Hex> hexes = new LinkedHashMap<>();
    private final Map<UUID, Blinded> blinded = new HashMap<>();
    private final Map<UUID, Line> lines = new HashMap<>();
    private final Placed<Double> stenches = this.<Double>placed().onTick(this::reek);
    private final Placed<Clutch> clutches = this.<Clutch>placed().onTick(this::offer);
    /** Until when a monster is used to the smell. */
    private final Map<UUID, Long> hardened = new HashMap<>();

    Games(TalentRuntimes hub) {
        super(hub, TalentBranch.CHICKEN);
        active("chicken_duster", this::duster).value("window", .5, 3).value("range", 2, 5);
        active("chicken_hex", this::hex).value("range", 6, 24).value("duration", 1, 6).value("weak", 0, .3);
        active("chicken_line", this::line).value("duration", 3, 10).value("slow", 0, .5).value("pace", 0, .3);
        passive("chicken_egg_rotten").value("radius", 1, 4).value("duration", 1, 6).value("weak", 0, .3).value("flee", 0, 3).value("immune", 1, 30);
        passive("chicken_nest_gold").value("most", 1, 6).value("heal", 0, .1).value("shell", 0, .1).value("last", 3, 20);
    }

    abstract Flock flock(Player owner);
    abstract Collection<Flock> everybody();
    /** One more chick, or a bigger one when there is no room. */
    abstract void hatch(Player owner, Location at, boolean shown);

    // ---- the duster

    private boolean duster(Cast cast) {
        Dusting dusting = new Dusting(cast, follow(cast, cast.source, 0));
        dusting.anchor.turn(v(Targeting.flat(cast.source)));
        show(cast, new GamesVfx.Duster(dusting.anchor));
        every(cast, 1, 1, 130, i -> dusting.anchor.turn(v(Targeting.flat(cast.source))));
        smack(dusting);
        return true;
    }
    /** A press during a swing is remembered, so that nobody has to keep the beat. */
    private void invite(Dusting dusting) {
        if (dusting.asked >= SMACKS.length) return;
        again(dusting.cast, dusting.cast.ticks("window"), () -> {
            dusting.asked++;
            if (dusting.idle) smack(dusting); else invite(dusting);
        });
    }
    private void smack(Dusting dusting) {
        Cast cast = dusting.cast;
        int smack = dusting.done++;
        dusting.idle = false; dusting.anchor.phase = smack + 1;
        invite(dusting);
        later(cast, GamesVfx.Duster.HIT, () -> land(dusting, smack));
        later(cast, GamesVfx.Duster.GAP, () -> { if (dusting.asked > dusting.done) smack(dusting); else dusting.idle = true; });
        later(cast, smack == SMACKS.length - 1 ? GamesVfx.Duster.GAP + 5 : cast.ticks("window"), () -> { if (dusting.done == smack + 1 && dusting.asked == dusting.done) dusting.anchor.end(); });
    }
    private void land(Dusting dusting, int smack) {
        Cast cast = dusting.cast; Player source = cast.source;
        Vector ahead = Targeting.flat(source), left = new Vector(ahead.getZ(), 0, -ahead.getX());
        List<LivingEntity> met = hitAll(cast, targeting.cone(source, source.getEyeLocation(), ahead, cast.value("range"), 110), cast.power() * SMACKS[smack]);
        if (met.isEmpty()) return;
        flock(source).struck = met.getFirst();
        for (int i = 0; i < met.size(); i++) {
            LivingEntity target = met.get(i);
            if (i < 3) show(cast, target.getLocation(), ahead, new GamesVfx.Slap(follow(cast, target, 0), smack, target.getWidth(), target.getHeight()));
            if (smack == 2) shove(cast, target, source.getLocation(), .8, .72); else controls.push(target, left.clone().multiply(smack == 0 ? .16 : -.16).setY(.1));
            if (dusting.shaken || yolks.count(source, target) == 0) continue;
            dusting.shaken = true;
            Location floor = targeting.ground(target.getLocation().subtract(ahead));
            hatch(source, floor == null ? source.getLocation() : floor, true);
        }
    }

    // ---- the curse

    /** One of the family now: no bird of anybody pecks him. */
    final boolean family(LivingEntity one) { return hexes.containsKey(one.getUniqueId()); }

    private boolean hex(Cast cast) {
        Player source = cast.source;
        LivingEntity target = targeting.aim(source, cast.value("range"));
        if (target == null) return noTarget(source);
        if (family(target)) return refuse(source, "牠已經是雞了。");
        int ticks = cast.ticks("duration");
        if (target instanceof Player || controls.boss(target) || !controls.stun(source, target, ticks)) { blind(cast, target, ticks); return true; }
        // The potion ends by itself, whatever happens to the server. Whoever is invisible anyway keeps his own.
        boolean veiled = !target.hasPotionEffect(PotionEffectType.INVISIBILITY);
        if (veiled) target.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, ticks + 4, 0, false, false, false));
        Hex hex = new Hex(cast, target, follow(cast, target, 0), now() + ticks, veiled);
        hexes.put(target.getUniqueId(), hex);
        belongings(target, false);
        for (Flock flock : everybody()) flock.forget(target);
        flock(source).visit(target);
        double height = target.getHeight();
        show(cast, target.getLocation(), Targeting.flat(source), new GamesVfx.Fowl(hex.anchor, height, ticks));
        show(cast, target.getLocation(), Targeting.flat(source), new GamesVfx.Puff(Math.clamp(height * .6, .8, 1.8), false));
        return true;
    }
    /** What an invisible body wears and holds would still float in the air. Only the players around are told that it is gone. */
    private static void belongings(LivingEntity target, boolean shown) {
        EntityEquipment worn = target.getEquipment();
        if (worn == null) return;
        Map<EquipmentSlot, ItemStack> view = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : WORN) {
            ItemStack item = worn.getItem(slot);
            if (item != null && !item.isEmpty()) view.put(slot, shown ? item : ItemStack.empty());
        }
        if (!view.isEmpty()) for (Player viewer : target.getWorld().getNearbyPlayers(target.getLocation(), 96)) viewer.sendEquipmentChange(target, view);
    }
    private void tend(Hex hex, long now) {
        if (!alive(hex.cast) || hex.target.isDead() || !hex.target.isValid()) { restore(hex); return; }
        boolean touched = hex.health.take() > 0;
        if (!touched && now < hex.until && controls.stunned(hex.target)) {
            // Players who came nearer in the meantime saw everything he wears.
            if (now % 10 == 0) belongings(hex.target, false);
            return;
        }
        Cast cast = hex.cast; Location at = hex.target.getLocation();
        restore(hex);
        show(cast, at, Targeting.flat(cast.source), new GamesVfx.Puff(Math.clamp(hex.target.getHeight() * .6, .8, 1.8), touched));
        if (touched) hit(cast, hex.target, cast.power());
        else { Location floor = targeting.ground(at); hatch(cast.source, floor == null ? at : floor, true); }
    }
    /** Gives him back everything he had, in whatever way it ends. */
    private void restore(Hex hex) {
        if (!hexes.remove(hex.target.getUniqueId(), hex)) return;
        hex.anchor.end();
        if (hex.veiled) hex.target.removePotionEffect(PotionEffectType.INVISIBILITY);
        belongings(hex.target, true);
        controls.thaw(hex.cast.source, hex.target);
        for (Flock flock : everybody()) flock.leave(hex.target);
    }
    private void blind(Cast cast, LivingEntity target, int ticks) {
        Player source = cast.source;
        Anchor anchor = follow(cast, target, 0);
        anchor.turn(v(gaze(target)));
        controls.weaken(source, target, cast.value("weak"), ticks);
        if (target instanceof Player) controls.slow(source, target, .3, ticks);
        Blinded old = blinded.put(source.getUniqueId(), new Blinded(target, anchor));
        if (old != null) old.anchor.end();
        show(cast, target.getLocation(), gaze(target), new GamesVfx.Blind(anchor, target.getWidth(), target.getHeight(), ticks));
        later(cast, ticks, () -> hit(cast, target, cast.power()));
    }
    /** Where somebody looks, along the ground. */
    private static Vector gaze(LivingEntity one) { Location at = one.getLocation(); at.setPitch(0); return at.getDirection(); }

    // ---- the line

    private boolean line(Cast cast) {
        Player source = cast.source;
        finish(lines.remove(source.getUniqueId()));
        Flock flock = flock(source);
        int ticks = cast.ticks("duration"), chicks = Math.min(8, 5 + flock.weight() / 4);
        Vector ahead = Targeting.flat(source);
        Conga conga = new Conga(chicks, v(source.getLocation()), v(ahead), point -> {
            Location floor = targeting.ground(new Location(source.getWorld(), point.x(), point.y(), point.z()), 1, 3);
            return floor == null ? point : new V(point.x(), floor.getY(), point.z());
        });
        Anchor anchor = follow(cast, source, 0).turn(v(ahead));
        Line line = new Line(cast, conga, anchor, flock.lend(chicks, index -> conga.chick(index)), now() + ticks);
        lines.put(source.getUniqueId(), line);
        show(cast, source.getLocation(), ahead, new GamesVfx.Queue(anchor, conga, ticks));
        speed(cast, source, cast.value("pace"), ticks);
        return true;
    }
    private void finish(Line line) {
        if (line == null) return;
        line.anchor.end();
        line.lent.forEach(Flock.Bird::release);
    }
    private void lead(Line line, long now) {
        Cast cast = line.cast; Player source = cast.source; Conga conga = line.conga;
        if (now >= line.until || !alive(cast)) { lines.remove(source.getUniqueId(), line); finish(line); return; }
        conga.run(v(source.getLocation()));
        if (conga.busy()) { conga.prey = line.caught.stream().map(target -> v(target.getLocation())).toList(); return; }
        for (int i = (int) (now % 3); i < conga.chicks; i += 3) for (LivingEntity target : targeting.around(source, at(source, conga.chick(i)), BEAK, 2)) nip(line, target, now);
        List<V> ring = conga.ring();
        if (!ring.isEmpty()) close(line, ring);
    }
    private static Location at(Player source, V place) { return new Location(source.getWorld(), place.x(), place.y() + .05, place.z()); }
    private void nip(Line line, LivingEntity target, long now) {
        if (family(target) || line.ready.getOrDefault(target.getUniqueId(), 0L) > now) return;
        line.ready.put(target.getUniqueId(), now + NIP_EVERY);
        Cast cast = line.cast;
        controls.slow(cast.source, target, cast.value("slow"), 24);
        ruffled.add(cast.source, target, 1, 1, 14);
        if (line.first == null) line.first = target.getUniqueId();
        if (line.nips.merge(target.getUniqueId(), 1, Integer::sum) > NIPS) return;
        if (hit(cast, target, cast.power() * NIP * (line.first.equals(target.getUniqueId()) ? 1 : SECONDARY))) show(cast, Targeting.chest(target), Targeting.flat(cast.source), new ChickenVfx.Bump(.55));
    }
    /** Nothing happens around empty ground, so nobody spoils his ring by turning too early. */
    private void close(Line line, List<V> ring) {
        Cast cast = line.cast; Player source = cast.source;
        V middle = Conga.middle(ring);
        double reach = 0;
        for (V point : ring) reach = Math.max(reach, Math.hypot(point.x() - middle.x(), point.z() - middle.z()));
        List<LivingEntity> caught = targeting.around(source, at(source, middle), reach + 1, 3).stream()
                .filter(target -> !family(target) && line.rings.getOrDefault(target.getUniqueId(), 0) < RINGS.length && Conga.holds(ring, v(target.getLocation()), target.getWidth())).toList();
        if (caught.isEmpty()) return;
        line.caught = caught.stream().limit(3).toList();
        line.conga.pounce(line.caught.stream().map(target -> v(target.getLocation())).toList());
        Vector ahead = Targeting.flat(source);
        Frame frame = Frame.facing(middle, v(ahead), 0);
        show(cast, at(source, middle), ahead, new GamesVfx.Round(ring.stream().map(frame::local).toList()));
        for (int i = 0; i < caught.size(); i++) {
            LivingEntity target = caught.get(i);
            double k = cast.power() * RINGS[line.rings.merge(target.getUniqueId(), 1, Integer::sum) - 1] * (i == 0 ? 1 : SECONDARY);
            controls.slow(source, target, .5, Conga.STAY);
            later(cast, Conga.LAND, () -> { if (hit(cast, target, k)) ruffled.add(source, target, 1, 1, 20); });
        }
    }

    // ---- what lies around

    /** Leaves the smell of an egg that went off. */
    final void rot(Cast cast, Location at) {
        Player source = cast.source;
        int ticks = (int) Math.round(passive(source, "chicken_egg_rotten", "duration", 3) * 20);
        double radius = passive(source, "chicken_egg_rotten", "radius", 2);
        var stench = stenches.add(cast, at, radius, 2, ticks);
        show(cast, at, Targeting.flat(source), new GamesVfx.Stench(stench.anchor, radius, ticks + 10));
    }
    private void reek(Placed.Item<Double> stench) {
        if ((now() - stench.born) % 5 != 0) return;
        Player source = stench.owner();
        for (LivingEntity target : targeting.around(source, stench.at, stench.data, 2.5)) {
            controls.weaken(source, target, passive(source, "chicken_egg_rotten", "weak", 0), 10);
            if (family(target) || hardened.getOrDefault(target.getUniqueId(), 0L) > now()) continue;
            if (hub.taunts().scare(target, stench.at, (int) Math.round(passive(source, "chicken_egg_rotten", "flee", 0) * 20)))
                hardened.put(target.getUniqueId(), now() + Math.round(passive(source, "chicken_egg_rotten", "immune", 8) * 20));
        }
    }
    /** Leaves a golden egg for everybody who sat in the nest. */
    final void reward(Cast cast, Location nest, int guests) {
        Player source = cast.source;
        int count = Math.clamp(guests, 1, (int) passive(source, "chicken_nest_gold", "most", 4)), ticks = (int) (passive(source, "chicken_nest_gold", "last", 10) * 20);
        Vector ahead = Targeting.flat(source);
        List<Location> eggs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Location floor = targeting.ground(nest.clone().add(ahead.clone().multiply(1.5).rotateAroundY((i - (count - 1) / 2.0) * .95)));
            eggs.add(floor == null ? nest : floor);
        }
        Frame frame = Frame.facing(v(nest), v(ahead), 0);
        var clutch = clutches.add(cast, nest, new Clutch(eggs, new HashSet<>()), 1, ticks);
        show(cast, nest, ahead, new GamesVfx.Clutch(clutch.anchor, eggs.stream().map(egg -> frame.local(v(egg))).toList(), 1.6, ticks + 10));
    }
    private void offer(Placed.Item<Clutch> clutch) {
        if (now() - clutch.born < GamesVfx.Clutch.FALL + 4) return;
        List<Location> eggs = clutch.data.eggs;
        for (Player friend : targeting.allies(clutch.owner(), clutch.at, 4)) for (int i = 0; i < eggs.size(); i++) {
            Location egg = eggs.get(i), at = friend.getLocation();
            if ((clutch.anchor.phase >> i & 1) != 0 || Math.hypot(egg.getX() - at.getX(), egg.getZ() - at.getZ()) > .9 || Math.abs(egg.getY() - at.getY()) > 1.5 || !clutch.data.fed.add(friend.getUniqueId())) continue;
            clutch.anchor.phase |= 1 << i;
            heal(clutch.cast, friend, passive(clutch.owner(), "chicken_nest_gold", "heal", 0));
            shield(clutch.cast, friend, passive(clutch.owner(), "chicken_nest_gold", "shell", 0), TREAT);
            if (clutch.anchor.phase == (1 << eggs.size()) - 1) later(clutch.cast, 12, () -> clutches.remove(clutch));
        }
    }

    // ---- clock and clean-up

    @Override protected void onTick(long now) {
        for (Hex hex : List.copyOf(hexes.values())) guard(hex.cast, () -> tend(hex, now));
        for (Line line : List.copyOf(lines.values())) guard(line.cast, () -> lead(line, now));
        blinded.values().removeIf(one -> one.anchor.ended());
        for (Blinded one : blinded.values()) one.anchor.turn(v(gaze(one.target)));
        if (now % 200 == 0) hardened.values().removeIf(until -> until <= now);
    }
    /** An error ends the cast; the next tick then gives back whatever it had borrowed. */
    private void guard(Cast cast, Runnable action) {
        try { action.run(); }
        catch (RuntimeException error) { cast.stop(); plugin.getLogger().log(java.util.logging.Level.SEVERE, "技能 " + cast.skill + " 出錯，先停下來", error); }
    }
    @Override protected void onCancel(Player player) {
        for (Hex hex : List.copyOf(hexes.values())) if (hex.cast.source.getUniqueId().equals(player.getUniqueId())) restore(hex);
        finish(lines.remove(player.getUniqueId()));
        Blinded one = blinded.remove(player.getUniqueId());
        if (one != null) one.anchor.end();
    }
    @Override protected void onForget(LivingEntity target) {
        Hex hex = hexes.get(target.getUniqueId());
        if (hex != null) restore(hex);
        hardened.remove(target.getUniqueId());
    }
    @Override protected void onClear() {
        for (Hex hex : List.copyOf(hexes.values())) restore(hex);
        for (Line line : lines.values()) finish(line);
        lines.clear(); blinded.values().forEach(one -> one.anchor.end()); blinded.clear(); hardened.clear();
    }
    /** What the skill bar says about them. */
    final String state(Player player) {
        Line line = lines.get(player.getUniqueId());
        if (line != null) return "§e排隊 " + (line.until - now() + 19) / 20;
        for (Hex hex : hexes.values()) if (hex.cast.source.equals(player)) return "§d變雞 " + (hex.until - now() + 19) / 20;
        return null;
    }

    // ---- demonstrations

    @Override public Preview preview(String skill, long seed) {
        Anchor a = new Anchor(V.ZERO), b = new Anchor(V.ZERO);
        return switch (skill) {
            case "chicken_duster" -> {
                int[] at = {4, 16, 30}; int hit = GamesVfx.Duster.HIT;
                V foe = new V(0, 0, 2.5);
                Timeline scene = Timeline.of(74).each(t -> {
                    a.turn(V.FORWARD); for (int i = 0; i < 3; i++) if (t == at[i]) a.phase = i + 1;
                    if (t == at[2] + 16) a.end();
                    double fly = Math.max(0, t - at[2] - hit) / 24.0;
                    b.move(new V(t < at[2] ? .12 * Math.sin(Math.max(0, t - at[0] - hit) * .8) * Math.exp(-((t - at[0]) % 12) * .2) : 0, fly < 1 ? 7 * fly * (1 - fly) * 1.6 : 0, Math.min(1, fly) * 5.5));
                }).add(0, new ChickenVfx.Scarecrow(74, b), foe).add(at[0], new GamesVfx.Duster(a));
                for (int i = 0; i < 3; i++) scene.add(at[i] + hit, new GamesVfx.Slap(b, i, .6, 1.8), foe);
                yield new Preview(scene, Stand.FEET);
            }
            case "chicken_hex" -> {
                int from = 14, ticks = 80, end = from + ticks;
                V at = new V(0, 0, 4);
                yield new Preview(Timeline.of(end + 40).each(t -> { if (t == end) a.end(); }).add(0, new ChickenVfx.Scarecrow(from + 1), at).add(from, new GamesVfx.Puff(1.1, false), at).add(from, new GamesVfx.Fowl(a, 1.8, ticks + 6), at)
                        .add(end, new GamesVfx.Puff(1.1, false), at).add(end + 1, new ChickenVfx.Scarecrow(39), at).add(end + 2, new ChickenVfx.Hatch(), at.add(new V(-1, 0, -.6))), Stand.FEET);
            }
            case "chicken_line" -> {
                // Up to him from the side, once around him, and shut. The same walk is taken once in advance to know when and where.
                V foe = new V(0, 0, 4);
                IntFunction<V> walk = t -> { double far = Math.min(t, 96) * .3, radius = 1.8; return far < 5 ? new V(5 - far, 0, foe.z() + radius) : foe.add(VfxMath.polar(radius, (5 - far) / radius, 0)); };
                Conga trial = new Conga(8, walk.apply(0), new V(-1, 0, 0), point -> point), conga = new Conga(8, walk.apply(0), new V(-1, 0, 0), point -> point);
                int shut = 0; List<V> ring = List.of();
                while (ring.isEmpty() && shut < 90) { trial.run(walk.apply(++shut)); ring = trial.ring(); }
                int when = shut;
                Frame middle = new Frame(Conga.middle(ring), new V(1, 0, 0), V.UP, V.FORWARD);
                yield new Preview(Timeline.of(112).each(t -> {
                    a.turn(V.FORWARD).move(walk.apply(t)); b.move(a.at()).turn(walk.apply(Math.min(t, 95) + 1).sub(walk.apply(Math.min(t, 95))));
                    if (t > 0) conga.run(a.at());
                    if (t == when) conga.pounce(List.of(foe));
                    if (t == 96) { a.end(); b.end(); }
                }).add(0, new ChickenVfx.Scarecrow(112), foe).add(0, new GamesVfx.Mother(b, 104)).add(0, new GamesVfx.Queue(a, conga, 96)).add(when, new GamesVfx.Round(ring.stream().map(middle::local).toList()), middle.origin()), Stand.FEET);
            }
            case "chicken_egg_rotten" -> {
                V hand = new V(-.3, 1.2, .4), floor = new V(0, .02, 6);
                yield new Preview(Timeline.of(84).each(t -> {
                    double far = Math.clamp((t - 4) / 8.0, 0, 1);
                    a.move(hand.lerp(floor, far).add(new V(0, Math.sin(Math.PI * far) * 1.1, 0))); if (t >= 12) a.end();
                    // He puts up with it for a moment.
                    double run = VfxShapes.in(VfxShapes.span(t, 22, 46));
                    b.move(new V(run * 5, Math.abs(Math.sin(t * .8)) * .25 * VfxShapes.swell(run), run * 2));
                }).add(0, new ChickenVfx.Scarecrow(84, b), new V(.7, 0, 6.6)).add(4, new ChickenVfx.Toss(a, false, true)).add(12, new GamesVfx.Stench(new Anchor(V.ZERO), 2, 70), floor), Stand.FEET);
            }
            case "chicken_rooster_streak" -> {
                int fall = ChickenVfx.Duel.DIVE + 3, next = fall + 6;
                V second = new V(3.4, 0, 1.2);
                yield new Preview(Timeline.of(next + ChickenVfx.Duel.ENCORE).each(t -> { if (t >= fall) { a.end(); b.move(new V(0, -2.4 * VfxShapes.in(VfxShapes.span(t, fall, fall + 10)), 0)); } })
                        .add(0, new ChickenVfx.Scarecrow(fall + 10, b)).add(0, new ChickenVfx.Scarecrow(next + ChickenVfx.Duel.ENCORE), second)
                        .add(0, new ChickenVfx.Duel(a, .6, 1.8, 5, true)).add(next, new ChickenVfx.Duel(new Anchor(V.ZERO), .6, 1.8, 3.6, true), second, second), Stand.AHEAD);
            }
            case "chicken_nest_gold" -> {
                int up = 46;
                List<V> eggs = List.of(new V(1.35, 0, .7), new V(.45, 0, 1.45), new V(-.45, 0, 1.45), new V(-1.35, 0, .7));
                yield new Preview(Timeline.of(130).each(t -> { if (t == up) a.end(); if (t == 84) b.phase = 4; if (t == 98) b.phase = 5; if (t == 118) b.end(); })
                        .add(0, new ChickenVfx.Brood(a, 3, 100)).add(up, new GamesVfx.Clutch(b, eggs, 1.6, 90)), Stand.FEET);
            }
            default -> null;
        };
    }
}
