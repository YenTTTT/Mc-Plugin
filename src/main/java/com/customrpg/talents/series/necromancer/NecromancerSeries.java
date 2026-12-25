package com.customrpg.talents.series.necromancer;

import com.customrpg.crown.CrownTags;
import com.customrpg.talents.*;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.runtime.Summons.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;

/**
 * Whoever falls gets up again. Hits and kills set soul flames free, the fallen leave graves, and both are fuel:
 * for servants, for explosions, for the gate of the underworld. A servant that is spent leaves a grave of its own, so the same
 * bones go round and round even against a single enemy.
 */
public final class NecromancerSeries extends NecromancerRites {
    static final int FLAMES = 6, GRAVES = 6, GRAVE_TICKS = 300, SERVANTS = 3;
    static final String KIND = "bones";
    /** Blows one summoning is worth: two servants land about 23 in their life, the usual three about 35. */
    private static final double BLOWS = 30;
    private static final int INTERVAL = 24;

    /** Everything lying and burning around one necromancer, and the single effect that shows it. */
    private static final class Host {
        final Anchor anchor; final CourtVfx court = new CourtVfx(); final long shown; int empty;
        Host(Anchor anchor, long shown) { this.anchor = anchor; this.shown = shown; }
    }
    private static final class Giant {
        final Cast cast; final Location foot; final Anchor body, goal; final Titan titan; final long born, until; final List<Summon> food = new ArrayList<>();
        Summon skeleton; LivingEntity prey; String worn; int fed;
        Giant(Cast cast, Location foot, Anchor goal, Titan titan, long born, int life) { this.cast = cast; this.foot = foot; body = new Anchor(v(foot)).turn(titan.way); this.goal = goal; this.titan = titan; this.born = born; until = born + life; }
    }
    /** Who walks out of the gate: the share of the power it carries, how often and from how far it strikes, how much it takes. */
    enum Sort {
        SWORD(1, 20, 2.5, .3, Costume.ZOMBIE_SOLDIER), THROWER(1, 26, 6, .22, Costume.SKELETON_ARCHER), CAPTAIN(2, 32, 3.2, .7, Costume.ZOMBIE_CAPTAIN), RISEN(.5, 22, 2.5, .3, Costume.ZOMBIE);
        final double share, reach, health, size; final int interval; final Costume costume;
        Sort(double share, int interval, double reach, double health, Costume costume) { this.share = share; this.interval = interval; this.reach = reach; this.health = health; this.costume = costume; size = costume == Costume.ZOMBIE_CAPTAIN ? 1.4 : 1; }
    }
    /** One of the gate's soldiers. The purse is the damage it still has in it: blows spend it, the burst at the end pays out the rest. */
    private static final class Soldier {
        final Sort sort; final double blow; final Vector push; double purse; Summon summon; long struck; boolean done, out;
        Soldier(Sort sort, double purse, Vector push, long now) { this.push = push; this.sort = sort; this.purse = purse; blow = purse * sort.interval / SPEND; struck = now; }
    }
    private static final class Legion {
        final Cast cast; final Door door; final int[] times; final Anchor gate; final GateVfx.Army army; final List<Soldier> men = new ArrayList<>();
        int out, risen; boolean shut;
        Legion(Cast cast, Door door, int[] times, Anchor gate, GateVfx.Army army) { this.cast = cast; this.door = door; this.times = times; this.gate = gate; this.army = army; }
    }
    /** Where the gate stands, which way it opens, and how large it may be there. */
    private record Door(Location at, Vector way, double size) {}
    /** A soul on its way out of somebody. */
    private static final class Leech {
        final Cast cast; final LivingEntity prey; final Anchor body, hand, heart; final int ticks;
        Location last, stood; int age, blind;
        Leech(Cast cast, LivingEntity prey, Anchor body, Anchor hand, Anchor heart, int ticks) {
            this.cast = cast; this.prey = prey; this.body = body; this.hand = hand; this.heart = heart; this.ticks = ticks; last = prey.getLocation(); stood = cast.source.getLocation();
        }
    }
    /** The order they come in. */
    static final Sort[] RANKS = {Sort.SWORD, Sort.THROWER, Sort.SWORD, Sort.CAPTAIN, Sort.THROWER, Sort.SWORD, Sort.SWORD, Sort.THROWER};
    private static final double SHARES = Arrays.stream(RANKS).mapToDouble(sort -> sort.share).sum();
    /** Ticks of fighting after which a soldier has nothing left, and ticks without a blow after which it finds another way. */
    private static final int SPEND = 230, STUCK = 36;
    private static final String LEGION = "legion", GIANT = "giant", DRAIN = "necro_drain";
    private final Gauge flames = store(FLAMES, 400, .25);
    private final Placed<Integer> graves = placed();
    private final Map<UUID, Host> hosts = new HashMap<>();
    private final Map<UUID, Giant> giants = new HashMap<>();
    private final Map<UUID, Legion> legions = new HashMap<>();
    private final Map<UUID, Leech> leeches = new HashMap<>();
    /** The dead somebody has just dug a grave for, and when. */
    private record Burial(UUID source, UUID body) {}
    private final Map<Burial, Long> burials = new HashMap<>();
    /** Casts that have already set their flame free. */
    private final Set<Cast> lit = Collections.newSetFromMap(new WeakHashMap<>());
    /** When a servant may die for its master again. It outlives death, or dying would reset it. */
    private final Map<UUID, Long> vessels = new HashMap<>();
    /** Servants that came out of a grave. */
    private final Set<Summon> buried = Collections.newSetFromMap(new WeakHashMap<>());
    /** The giant is being served: whoever ends now leaves no grave. */
    private boolean eating;

    public NecromancerSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.NECROMANCER);
        active("necro_lance", this::lance).value("range", 5, 16).value("burst", 1, 4);
        active("necro_summon", this::summon).value("count", 1, 4).value("extra", 0, 3).value("life", 5, 30).value("grave", 0, .5);
        active("necro_sacrifice", this::sacrifice).value("range", 6, 24).value("radius", 1, 4);
        active("necro_command", this::command).value("range", 6, 24).value("radius", 1, 5).value("echo", 0, .15);
        active("necro_prison", this::prison).value("range", 6, 24).value("hold", .5, 2.5);
        active(DRAIN, this::drain).value("range", 6, 20).value("hold", 1, 4).value("mend", 0, .02);
        active("necro_colossus", this::colossus).value("range", 4, 20).value("reach", 3, 8).value("feed", 0, .15);
        ultimate("necro_gate", this::gate).value("open", 6, 15).value("rise", 0, 3).value("radius", 1.5, 4);
        passive("necro_return").value("flames", 1, 3).value("mana", 0, 4);
        passive("necro_legion").value("extra", 0, 2).value("linger", 0, 8).value("tough", 0, 1);
        passive("necro_vessel").value("health", .05, .5).value("cooldown", 30, 300);
        active("necro_plague", this::plague).value("range", 6, 24).value("last", 4, 12).value("spread", 2, 6);
        active("necro_bones", this::bones).value("range", 4, 20).value("bones", 2, BonesVfx.MOST).value("last", 4, 20).value("guard", .1, .5);
        active("necro_reap", this::reap).value("range", 3, 7).value("low", .1, .5).value("back", 0, .6);
        passive("necro_lance_graves").value("range", 4, 20).value("graves", 1, BonesVfx.Spines.MOST).value("share", .02, .15);
        passive("necro_summon_archers").value("reach", 6, 12);
        passive("necro_sacrifice_bones").value("each", .01, .04).value("most", .02, .1).value("last", 2, 12);
    }

    // ---- flames and graves

    private int flames(Player source) { return (int) (flames.get(source) + 1e-6); }
    @Override void kindle(Player source, int amount) { host(source); flames.add(source, amount); }
    /** Whole flames only; returns how many burned. */
    private int burnFlames(Player source, int most) { int used = Math.min(most, flames(source)); flames.take(source, used); return used; }
    /** A blow of a skill. The first one that lands sets a soul free. */
    @Override boolean smite(Cast cast, LivingEntity target, double k) {
        if (!hit(cast, target, k)) return false;
        free(cast);
        struck(cast.source, target);
        return true;
    }
    @Override void free(Cast cast) { if (lit.add(cast)) kindle(cast.source, 1); }
    private List<LivingEntity> smiteAll(Cast cast, List<LivingEntity> targets, double k) {
        List<LivingEntity> hurt = new ArrayList<>();
        for (LivingEntity target : targets) if (smite(cast, target, hurt.isEmpty() ? k : k * SECONDARY)) hurt.add(target);
        return hurt;
    }
    @Override void bury(Cast cast, Location at) {
        Location floor = targeting.ground(at, 1, 6);
        if (floor == null || targeting.protectedAt(floor)) return;
        host(cast.source);
        // Two on the same spot would look like one: the new one lies a step aside.
        for (int i = 0; i < 6 && !graves.near(cast.source, floor, .9).isEmpty(); i++) {
            double a = i * Math.PI / 3 + 1;
            Location aside = targeting.ground(at.clone().add(Math.sin(a) * 1.2, 0, Math.cos(a) * 1.2), 1, 6);
            if (aside != null && graves.near(cast.source, aside, .9).isEmpty() && targeting.clear(floor.clone().add(0, .6, 0), aside.clone().add(0, .6, 0))) floor = aside;
        }
        graves.add(cast, floor, 0, GRAVES, GRAVE_TICKS);
    }
    @Override void inter(Player source, LivingEntity body, Location at) {
        if (burials.putIfAbsent(new Burial(source.getUniqueId(), body.getUniqueId()), now()) == null) bury(proc(source, null), at);
    }
    @Override List<Placed.Item<Integer>> graves(Player source, Location at, double radius) { return graves.near(source, at, radius); }
    private Host host(Player source) {
        Host host = hosts.get(source.getUniqueId());
        if (host != null && !host.anchor.ended() && now() - host.shown < CourtVfx.LIFE - 40) return host;
        if (host != null) host.anchor.end();
        Cast cast = proc(source, null);
        host = new Host(follow(cast, source, 0).turn(V.FORWARD), now());
        hosts.put(source.getUniqueId(), host);
        sync(source, host);
        show(cast, source.getLocation(), new Vector(0, 0, 1), host.court.effect(host.anchor), VisualStage.STATUS);
        return host;
    }
    /** Tells the picture what is there. */
    private void sync(Player source, Host host) {
        CourtVfx court = host.court;
        court.now = now();
        court.burn(flames(source));
        List<Placed.Item<Integer>> standing = graves.of(source);
        for (CourtVfx.Grave grave : court.graves) if (grave.gone < 0 && standing.stream().noneMatch(item -> item == grave.key)) grave.gone = now();
        for (var item : standing) {
            CourtVfx.Grave known = court.graves.stream().filter(g -> g.key == item).findFirst().orElse(null);
            if (known == null) court.dig(item, v(item.at), item.born);
            else known.left = item.left(now()) / (double) GRAVE_TICKS;
        }
        court.servants.clear();
        for (Summon servant : servants(source)) court.servants.add(new CourtVfx.Servant(servant.anchor, buried.contains(servant)));
    }

    // ---- servants

    /** All that can fight. */
    @Override List<Summon> servants(Player source) { return hub.summons().of(source, KIND).stream().filter(Summon::free).toList(); }
    /** These, and those still on their way out of the ground. */
    private List<Summon> called(Player source) { return hub.summons().of(source, KIND).stream().filter(servant -> servant.free() || servant.rising()).toList(); }
    private int most(Player source) { return SERVANTS + (int) passive(source, "necro_legion", "extra", 0); }
    /** Digs up to this many servants out of the ground, graves near the place first. Returns how many will come. */
    private int raise(Cast cast, Location center, int count, int life) {
        Player source = cast.source;
        record Spot(Location at, boolean grave) {}
        List<Spot> spots = new ArrayList<>();
        for (var grave : graves.near(source, center, 14)) if (spots.size() < count) { graves.remove(grave); spots.add(new Spot(grave.at, true)); }
        Vector ahead = Targeting.flat(source), side = new Vector(ahead.getZ(), 0, -ahead.getX());
        for (double[] place : new double[][]{{1.7, 1.8}, {-1.7, 1.8}, {3, .2}, {-3, .2}, {0, 3.4}, {1.7, -1.6}, {-1.7, -1.6}}) {
            if (spots.size() >= count) break;
            Location ground = targeting.landing(source, center.clone().add(side.clone().multiply(place[0])).add(ahead.clone().multiply(place[1])));
            if (ground != null && targeting.clear(center.clone().add(0, 1, 0), ground.clone().add(0, 1, 0))) spots.add(new Spot(ground, false));
        }
        if (spots.isEmpty()) return 0;
        // Zombies and skeletons take turns, counted over all that stand. With the bow variant the skeletons are the archers.
        List<Summon> standing = called(source);
        int all = standing.size(), bones = (int) standing.stream().filter(servant -> servant.body instanceof Skeleton).count();
        boolean[] skeleton = new boolean[spots.size()];
        for (int i = 0; i < skeleton.length; i++, all++) if (skeleton[i] = bones * 2 < all) bones++;
        Frame frame = Frame.facing(v(center), v(ahead), 0);
        List<NecromancerVfx.Spot> holes = new ArrayList<>();
        for (Spot spot : spots) holes.add(new NecromancerVfx.Spot(frame.local(v(spot.at)), spot.grave, !skeleton[holes.size()]));
        show(cast, center, ahead, new NecromancerVfx.Rise(holes));
        double blow = cast.power() / BLOWS, better = 1 + cast.value("grave");
        double tough = 1 + passive(source, "necro_legion", "tough", 0);
        int lifetime = life + (int) (passive(source, "necro_legion", "linger", 0) * 20);
        for (int i = 0; i < spots.size(); i++) {
            Spot spot = spots.get(i);
            boolean archer = skeleton[i] && knows(source, "necro_summon_archers");
            Costume costume = !skeleton[i] ? spot.grave ? Costume.ZOMBIE_IRON : Costume.ZOMBIE : archer ? spot.grave ? Costume.SKELETON_IRON_BOW : Costume.SKELETON_BOW : spot.grave ? Costume.SKELETON_IRON : Costume.SKELETON;
            Runnable digs = () -> {
                if (called(source).size() >= most(source)) return;
                Nature nature = new Nature(KIND, (spot.grave ? .33 : .22) * tough, blow * (spot.grave ? better : 1), INTERVAL, archer ? passive(source, "necro_summon_archers", "reach", 0) : 2.6, 1.3, lifetime);
                Location at = spot.at.clone(); at.setYaw(source.getLocation().getYaw()); at.setPitch(0);
                host(source);
                Summon servant = hub.summons().call(cast, costume.body(), at, nature, Entrance.climb(NecromancerVfx.Rise.OUT, NecromancerVfx.Rise.DEPTH), body -> {
                    costume.dress(body);
                    body.setSilent(false);
                    // What it was buried in is for show: how much a servant takes is its health alone.
                    AttributeInstance armour = body.getAttribute(Attribute.ARMOR);
                    if (armour != null) armour.setBaseValue(-30);
                });
                if (servant == null) return;
                servant.brave().onEnd(this::fallen);
                if (spot.grave) buried.add(servant);
                if (archer) train(servant);
            };
            if (i == 0) digs.run(); else later(cast, i * NecromancerVfx.Rise.STEP, digs);
        }
        return spots.size();
    }
    /** A servant that ends leaves a grave, whatever ended it. Only the giant keeps the bodies. */
    private void fallen(Summon servant) {
        Cast cast = servant.cast;
        if (!alive(cast) || eating) return;
        bury(cast, servant.body.getLocation());
        if (!knows(cast.source, "necro_return")) return;
        kindle(cast.source, (int) passive(cast.source, "necro_return", "flames", 0));
        mana(cast.source, passive(cast.source, "necro_return", "mana", 0));
    }
    /** Servants are fast when somebody needs them to be. */
    private void leap(Summon servant, LivingEntity prey) {
        Location to = prey.getLocation();
        charge(servant);
        servant.body.getPathfinder().moveTo(prey, 1.6);
        Vector way = to.toVector().subtract(servant.body.getLocation().toVector()).setY(0);
        double far = way.length();
        if (far > 1.4) servant.body.setVelocity(way.normalize().multiply(Math.min(1.5, (far - .5) * .18)).setY(.3));
    }

    /** Follows a target like follow(), but stays where the target fell: the bell still tolls and the coffin still closes. */
    private Anchor shadow(Cast cast, LivingEntity target, int ticks) {
        Anchor anchor = new Anchor(v(target.getLocation())).turn(v(Targeting.flat(cast.source)));
        every(cast, 1, 1, ticks, i -> { if (!target.isDead() && target.isValid() && target.getWorld().equals(cast.origin.getWorld())) anchor.move(v(target.getLocation())); });
        return anchor;
    }

    // ---- skills

    private boolean lance(Cast cast) {
        Location eye = cast.source.getEyeLocation();
        Vector aim = eye.getDirection();
        double length = targeting.reach(eye, aim, cast.value("range")), burst = cast.value("burst");
        if (length < 1) return refuse(cast.source, "前面被擋住了。");
        show(cast, eye, aim, new NecromancerVfx.Lance(length, burst));
        Set<LivingEntity> seen = new LinkedHashSet<>();
        int grow = NecromancerVfx.Lance.GROW;
        every(cast, 1, 1, grow, i -> {
            for (LivingEntity target : targeting.along(cast.source, eye, aim, length * (i + 1) / grow, .45)) if (seen.add(target)) pierce(cast, target, seen.size() == 1);
        });
        later(cast, grow + 1, () -> {
            Location tip = eye.clone().add(aim.clone().multiply(length - .3)).subtract(0, .9, 0);
            for (LivingEntity target : targeting.around(cast.source, tip, burst, 2.2)) if (seen.add(target)) pierce(cast, target, seen.size() == 1);
        });
        return true;
    }
    private void pierce(Cast cast, LivingEntity target, boolean first) {
        smite(cast, target, cast.power() * (first ? 1 : SECONDARY));
        if (first) spines(cast, target);
    }
    private boolean summon(Cast cast) {
        Player source = cast.source;
        int room = most(source) - called(source).size();
        if (room <= 0) return refuse(source, "僕從已經滿了，先炸掉幾具。");
        int free = Math.min(room, cast.count("count")), extra = Math.min(room - free, Math.min(flames(source), cast.count("extra")));
        int coming = raise(cast, cast.origin, free + extra, cast.ticks("life"));
        if (coming == 0) return refuse(source, "這裡沒有能挖的地。");
        burnFlames(source, Math.max(0, coming - free));
        return true;
    }
    private boolean sacrifice(Cast cast) {
        Player source = cast.source;
        double range = cast.value("range"), radius = cast.value("radius");
        List<Summon> bodies = servants(source).stream().filter(s -> s.body.getLocation().distance(cast.origin) <= range).toList();
        List<Placed.Item<Integer>> holes = graves.near(source, cast.origin, range);
        Location dug = bodies.isEmpty() && holes.isEmpty() ? unearth(source, range) : null;
        if (bodies.isEmpty() && holes.isEmpty() && dug == null) return refuse(source, "附近沒有僕從，也沒有墳。");
        List<NecromancerVfx.Charge> charges = new ArrayList<>();
        Map<UUID, Integer> taken = new HashMap<>();
        Consumer<Location> gather = harvest(cast);
        int step = NecromancerVfx.Blasts.STEP, fuse = NecromancerVfx.Blasts.FUSE, turn = 0;
        for (Summon servant : bodies) {
            charges.add(new NecromancerVfx.Charge(servant.anchor, turn * step, true));
            later(cast, turn++ * step + 1, () -> {
                LivingEntity prey = servant.gone() ? null : targeting.around(source, servant.body.getLocation(), 9, 5).stream().findFirst().orElse(null);
                if (prey != null) leap(servant, prey);
                later(cast, fuse - 1, () -> {
                    if (servant.gone()) return;
                    Location at = servant.body.getLocation();
                    hub.summons().dismiss(servant);
                    shatter(cast, at, radius, taken);
                    gather.accept(at);
                });
            });
        }
        for (var grave : holes) {
            charges.add(new NecromancerVfx.Charge(new Anchor(v(grave.at)), turn * step, false));
            later(cast, turn++ * step + fuse, () -> { if (!grave.gone()) { graves.remove(grave); shatter(cast, grave.at, radius, taken); gather.accept(grave.at); } });
        }
        if (dug != null) {
            charges.add(new NecromancerVfx.Charge(new Anchor(v(dug)), 0, false));
            later(cast, fuse, () -> { shatter(cast, dug, radius, taken); gather.accept(dug); });
        }
        show(cast, cast.origin, new Vector(0, 0, 1), new NecromancerVfx.Blasts(new Anchor(v(cast.origin)).turn(V.FORWARD), charges, radius));
        return true;
    }
    /** One body bursting. Power is written for three of them; later ones still hurt, but a quarter as much. */
    private void shatter(Cast cast, Location at, double radius, Map<UUID, Integer> taken) {
        boolean first = true;
        for (LivingEntity target : targeting.around(cast.source, at, radius, 3)) {
            int before = taken.getOrDefault(target.getUniqueId(), 0);
            if (!smite(cast, target, cast.power() / 3 * (before < 3 ? 1 : .25) * (first ? 1 : SECONDARY))) continue;
            first = false;
            taken.put(target.getUniqueId(), before + 1);
        }
    }
    private boolean command(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, cast.value("range"));
        if (target == null) return noTarget(cast.source);
        Player source = cast.source;
        double radius = cast.value("radius");
        int[] tolls = NecromancerVfx.Bell.TOLLS;
        show(cast, target.getLocation(), Targeting.flat(source), new NecromancerVfx.Bell(shadow(cast, target, 60), target.getHeight(), radius));
        hub.summons().order(source, target, 140);
        Location[] last = {target.getLocation()};
        for (int toll : tolls) {
            later(cast, toll - 6, () -> { if (!target.isDead()) for (Summon servant : servants(source)) leap(servant, target); });
            later(cast, toll, () -> {
                if (!target.isDead() && target.isValid() && target.getWorld().equals(last[0].getWorld())) last[0] = target.getLocation();
                long there = servants(source).stream().filter(s -> s.body.getLocation().distance(last[0]) <= 4).count();
                double k = cast.power() / tolls.length * (1 + there * cast.value("echo"));
                smite(cast, target, k);
                for (LivingEntity near : targeting.around(source, last[0], radius, 3)) if (!near.equals(target)) smite(cast, near, k * SECONDARY);
            });
        }
        return true;
    }
    private boolean prison(Cast cast) {
        LivingEntity target = targeting.aim(cast.source, cast.value("range"));
        if (target == null) return noTarget(cast.source);
        int hold = cast.ticks("hold"), close = NecromancerVfx.Coffin.CLOSE;
        show(cast, target.getLocation(), Targeting.flat(cast.source), new NecromancerVfx.Coffin(shadow(cast, target, close + hold), target.getWidth(), target.getHeight(), hold));
        Location[] last = {target.getLocation()};
        later(cast, close, () -> {
            if (target.isDead()) return;
            last[0] = target.getLocation();
            smite(cast, target, cast.power() * .4);
            controls.root(cast.source, target, hold);
        });
        later(cast, close + hold, () -> {
            if (!target.isDead() && target.isValid() && target.getWorld().equals(last[0].getWorld())) last[0] = target.getLocation();
            smite(cast, target, cast.power() * .6);
            for (LivingEntity near : targeting.around(cast.source, last[0], 1.6, 2.5)) if (!near.equals(target)) smite(cast, near, cast.power() * .6 * SECONDARY);
            bury(cast, last[0]);
        });
        return true;
    }
    private boolean drain(Cast cast) {
        Player source = cast.source;
        LivingEntity prey = targeting.aim(source, cast.value("range"));
        if (prey == null) return noTarget(source);
        Leech old = leeches.get(source.getUniqueId());
        if (old != null) release(old);
        int ticks = cast.ticks("hold");
        Leech leech = new Leech(cast, prey, follow(cast, source, 0).turn(V.FORWARD), new Anchor(V.ZERO), new Anchor(V.ZERO), ticks);
        leeches.put(source.getUniqueId(), leech);
        hold(leech);
        hub.physique().lend(source, DRAIN, Attribute.MOVEMENT_SPEED, -.5, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        show(cast, source.getLocation(), new Vector(0, 0, 1), new NecromancerVfx.Drain(leech.body, leech.hand, leech.heart, ticks));
        point(source, prey);
        every(cast, 1, 1, ticks + 1, i -> draw(leech));
        later(cast, 8, () -> again(cast, ticks - 8, () -> release(leech)));
        return true;
    }
    /** Both ends of the thread: the caster's hand and the enemy's heart. */
    private static void hold(Leech leech) {
        Player source = leech.cast.source;
        Vector ahead = Targeting.flat(source);
        leech.hand.move(v(source.getLocation().add(ahead.clone().multiply(.75)).add(-ahead.getZ() * .42, 1.02, ahead.getX() * .42)));
        if (!leech.prey.isDead()) leech.heart.move(v(Targeting.chest(leech.prey)));
    }
    private void draw(Leech leech) {
        Cast cast = leech.cast;
        Player source = cast.source;
        LivingEntity prey = leech.prey;
        leech.age++;
        if (prey.isDead()) {
            kindle(source, 2);
            inter(source, prey, leech.last);
            leech.body.phase = NecromancerVfx.Drain.REAPED;
            release(leech);
            return;
        }
        Location here = source.getLocation(), stood = leech.stood;
        leech.stood = here;
        leech.last = prey.getLocation();
        boolean thrown = Math.hypot(here.getX() - stood.getX(), here.getZ() - stood.getZ()) > .55;
        leech.blind = targeting.clear(source.getEyeLocation(), Targeting.chest(prey)) ? 0 : leech.blind + 1;
        if (thrown || leech.blind > 5 || controls.stunned(source) || !targeting.enemy(source, prey) || leech.last.distance(here) > cast.value("range") + 3) {
            leech.body.phase = NecromancerVfx.Drain.TORN;
            release(leech);
            return;
        }
        hold(leech);
        if (leech.age % 10 == 0) {
            if (hit(cast, prey, cast.power() * 10 / leech.ticks)) {
                heal(cast, source, cast.value("mend"));
                if (leech.age % 20 == 0) kindle(source, 1);
                if (leech.last.distance(here) > 3.5) shove(cast, prey, here, -.22, .04);
            }
            point(source, prey);
            leech.body.value++;
        }
        if (leech.age >= leech.ticks && !prey.isDead()) { leech.body.phase = NecromancerVfx.Drain.REAPED; release(leech); }
    }
    /** The thread ends, whatever ended it. */
    private void release(Leech leech) {
        if (!leeches.remove(leech.cast.source.getUniqueId(), leech)) return;
        hub.physique().giveBack(leech.cast.source, DRAIN);
        close(leech.cast);
        leech.cast.stop();
        leech.body.end();
    }
    private boolean colossus(Cast cast) {
        Player source = cast.source;
        Location at = targeting.aimGround(source, cast.value("range"));
        if (at == null) return noGround(source);
        // It climbs out beside the enemy, so the caster still sees whom it strikes.
        Vector ahead = Targeting.flat(source), facing = ahead;
        Location stand = at;
        if (!targeting.around(source, at, 1, 3).isEmpty()) for (int side = 1; side >= -1; side -= 2) {
            Vector aside = new Vector(ahead.getZ(), 0, -ahead.getX()).multiply(side);
            Location next = targeting.ground(at.clone().add(aside.clone().multiply(2.7)));
            if (next == null || targeting.protectedAt(next) || !targeting.clear(at.clone().add(0, 1, 0), next.clone().add(0, 1, 0))) continue;
            stand = next; facing = aside.multiply(-1);
            break;
        }
        Location foot = stand.clone();
        int rise = Titan.RISE, gap = Titan.GAP, blow = Titan.BLOW, blows = Titan.BLOWS, fall = Titan.FALL, life = rise + gap * blows;
        Giant old = giants.remove(source.getUniqueId());
        if (old != null) { old.cast.stop(); bury(old); }
        Giant giant = new Giant(cast, foot, new Anchor(v(at)), new Titan(v(facing).unit(), targeting.reach(foot.clone().add(0, .1, 0), new Vector(0, 1, 0), 9)), now(), life);
        if (!wake(giant)) return refuse(source, "這裡挖不出巨衛。");
        giants.put(source.getUniqueId(), giant);
        show(cast, foot, facing, new NecromancerVfx.Colossus(giant.body, giant.goal, life + fall));
        every(cast, 1, 1, life + fall - 1, i -> stir(giant));
        every(cast, rise, gap, blows, i -> {
            double reach = cast.value("reach");
            LivingEntity target = giant.prey = targeting.around(source, foot, reach, 5).stream().findFirst().orElse(null);
            if (target == null) return;
            giant.goal.move(v(target.getLocation()));
            giant.body.phase = i + 1;
            giant.titan.strike((int) (now() - giant.born));
            later(cast, blow, () -> {
                Location down = target.getLocation();
                if (target.isDead() || !down.getWorld().equals(foot.getWorld()) || down.distance(foot) > reach + 2) down = new Location(foot.getWorld(), giant.goal.at().x(), giant.goal.at().y(), giant.goal.at().z());
                else giant.goal.move(v(down));
                double k = cast.power() / blows * (1 + giant.fed * cast.value("feed"));
                for (LivingEntity struck : smiteAll(cast, targeting.around(source, down, 2.2 + giant.fed * .15, 3), k)) controls.slow(source, struck, .3, 30);
            });
        });
        later(cast, life, () -> { giant.body.end(); giant.titan.sink(life); });
        later(cast, life + fall, () -> { if (giants.remove(source.getUniqueId(), giant)) bury(giant); });
        offerFeeding(giant);
        return true;
    }
    /** The skeleton itself: scenery with a mace, neither a servant nor anybody's target. */
    private boolean wake(Giant giant) {
        Location hole = giant.foot.clone().subtract(0, giant.titan.sunk, 0);
        hole.setDirection(new Vector(giant.titan.way.x(), 0, giant.titan.way.z()));
        Costume costume = Costume.of(giant.worn = giant.titan.costume());
        giant.skeleton = hub.summons().call(giant.cast, Skeleton.class, hole, new Nature(GIANT, 1, 0, 20, 0, 0, (int) (giant.until - giant.born) + Titan.FALL + 20), body -> { costume.dress(body); grow(body, giant.titan.size); });
        if (giant.skeleton == null) return false;
        giant.skeleton.puppet();
        return true;
    }
    private static void grow(Mob body, double size) {
        AttributeInstance scale = body.getAttribute(Attribute.SCALE);
        if (scale != null && Math.abs(scale.getBaseValue() - size) > .004) scale.setBaseValue(size);
    }
    /** One tick of the giant: it turns, looks, lifts the mace and grows. */
    private void stir(Giant giant) {
        if (giant.skeleton.gone()) return;
        Titan titan = giant.titan; Mob body = giant.skeleton.body;
        boolean aimed = titan.aims;
        titan.tick((int) (now() - giant.born), giant.prey == null || giant.prey.isDead() ? null : v(giant.prey.getLocation()).sub(v(giant.foot)));
        grow(body, titan.size);
        if (!titan.costume().equals(giant.worn)) Costume.of(giant.worn = titan.costume()).wear(body);
        if (titan.aims != aimed) body.setAggressive(titan.aims);
        if (titan.swings) body.swingMainHand();
        Location to = giant.foot.clone().subtract(0, titan.sunk, 0);
        to.setDirection(new Vector(titan.way.x(), 0, titan.way.z())); to.setPitch((float) titan.pitch);
        body.teleport(to);
    }
    /** Nothing is left of it, nor of those it was about to eat. */
    private void bury(Giant giant) {
        giant.body.end();
        eating = true;
        try { giant.food.forEach(hub.summons()::dismiss); hub.summons().dismiss(giant.skeleton); } finally { eating = false; }
    }
    private void offerFeeding(Giant giant) {
        int left = (int) (giant.until - now()) - Titan.GAP;
        if (left > 0) again(giant.cast, left, () -> feed(giant));
    }
    private void feed(Giant giant) {
        Player source = giant.cast.source;
        List<Summon> food = servants(source).stream().filter(s -> s.body.getLocation().distance(giant.foot) <= 18).toList();
        if (food.isEmpty()) { refuse(source, "沒有僕從可以餵給它。"); offerFeeding(giant); return; }
        List<V> from = food.stream().map(s -> v(s.body.getLocation()).sub(v(giant.foot))).toList();
        show(giant.cast, giant.foot, new Vector(0, 0, 1), new NecromancerVfx.Feed(from));
        giant.food.addAll(food);
        for (int i = 0; i < food.size(); i++) {
            Summon servant = food.get(i).puppet();
            V start = from.get(i);
            int end = NecromancerVfx.Feed.gone(i, food.size());
            every(giant.cast, 1, 1, end, age -> {
                V at = NecromancerVfx.Feed.pulled(start, (age + 1) / (double) end);
                Location to = giant.foot.clone().add(at.x(), at.y(), at.z());
                to.setDirection(new Vector(-start.x(), 0, -start.z() + 1e-4));
                servant.body.teleport(to);
                if (age + 1 < end) return;
                eating = true;
                try { hub.summons().dismiss(servant); } finally { eating = false; }
                giant.titan.eat(); giant.body.value++;
            });
        }
        later(giant.cast, NecromancerVfx.Feed.CLIMB, () -> giant.fed += food.size());
    }

    // ---- the gate and its soldiers

    private boolean gate(Cast cast) {
        Player source = cast.source;
        Door door = door(source);
        if (door == null) return refuse(source, "這裡擠不下一道門。");
        int early = burnFlames(source, FLAMES) / 2, open = cast.ticks("open");
        int[] times = new int[RANKS.length];
        for (int i = 0; i < times.length; i++) times[i] = GateVfx.OPEN + GateVfx.HURRY * Math.min(i, early) + GateVfx.STEP * Math.max(0, i - early);
        Anchor stands = new Anchor(v(door.at));
        Anchor master = follow(cast, source, 0).turn(V.FORWARD);
        Legion legion = new Legion(cast, door, times, stands, new GateVfx.Army(master, open + 100));
        legions.put(source.getUniqueId(), legion);
        show(cast, door.at, door.way, new GateVfx.Gate(stands, master, door.size, times, open));
        show(cast, source.getLocation(), new Vector(0, 0, 1), legion.army);
        point(source, targeting.aim(source, 24));
        Mode mode = enter(cast, open).each(age -> lead(legion, age)).onEnd(how -> shut(legion, how));
        later(cast, GateVfx.OPEN + 14, () -> again(cast, open, mode::stop));
        return true;
    }
    /** Behind the caster if there is room, else beside; in narrow places a smaller one. */
    private Door door(Player source) {
        Vector back = Targeting.flat(source).multiply(-1);
        Location chest = source.getLocation().add(0, 1, 0);
        Door best = null;
        for (double turn : new double[]{0, .5, -.5, 1, -1, 1.6, -1.6}) {
            Vector out = back.clone().rotateAroundY(turn), side = new Vector(out.getZ(), 0, -out.getX());
            double far = Math.min(5, targeting.reach(chest, out, 5.9) - .9);
            if (far < 1.6) continue;
            Location at = targeting.ground(source.getLocation().add(out.clone().multiply(far)), 2, 4);
            if (at == null || targeting.protectedAt(at)) continue;
            Location middle = at.clone().add(0, 1, 0);
            if (!targeting.clear(chest, middle)) continue;
            double wide = Math.min(targeting.reach(middle, side, 3.8), targeting.reach(middle, side.clone().multiply(-1), 3.8)), tall = 1 + targeting.reach(middle, new Vector(0, 1, 0), 7);
            double size = Math.clamp(Math.min(wide / 3.8, Math.min(tall / 7.8, far / 4)), .4, 1);
            if (best == null || size > best.size + .1) best = new Door(at, out.multiply(-1), size);
        }
        return best;
    }
    /** Whom the caster strikes, the dead strike too. */
    @Override void point(Player source, LivingEntity prey) {
        Legion legion = legions.get(source.getUniqueId());
        if (legion != null && prey != null && !legion.shut) hub.summons().order(source, prey, 120);
    }
    /** A blow can hit many at once: the one in the crosshair is meant. */
    private void struck(Player source, LivingEntity target) {
        if (!legions.containsKey(source.getUniqueId())) return;
        LivingEntity meant = targeting.aim(source, 24);
        point(source, meant == null ? target : meant);
    }
    private void lead(Legion legion, int age) {
        for (; legion.out < RANKS.length && age >= legion.times[legion.out] - GateVfx.COME; legion.out++) {
            Vector way = legion.door.way, side = new Vector(way.getZ(), 0, -way.getX());
            double aside = legion.out % 2 == 0 ? GateVfx.ASIDE : -GateVfx.ASIDE;
            Location at = legion.door.at.clone().add(way.clone().multiply(GateVfx.SILL * legion.door.size)).add(side.clone().multiply(aside * legion.door.size));
            at.setDirection(way);
            Sort sort = RANKS[legion.out];
            enlist(legion, sort, sort.costume, at, Entrance.walk(GateVfx.COME, way.clone().multiply(-GateVfx.BEHIND * legion.door.size)), way.clone().add(side.multiply(aside)).multiply(.35));
        }
        for (Soldier man : legion.men) if (!man.out && !man.done && man.summon.free()) {
            man.out = true;
            man.summon.body.setVelocity(man.push.setY(.1));
            legion.army.enlist(man.summon.anchor, man.sort == Sort.CAPTAIN);
        }
        for (Soldier man : List.copyOf(legion.men)) if (!man.done && now() - man.struck > STUCK) detour(legion, man);
    }
    private void enlist(Legion legion, Sort sort, Costume costume, Location at, Entrance entrance, Vector push) {
        Soldier man = new Soldier(sort, legion.cast.power() * sort.share / SHARES, push, now() + entrance.ticks());
        Nature nature = new Nature(LEGION, sort.health, man.blow, sort.interval, sort.reach, 1.4, legion.cast.ticks("open") + 100);
        man.summon = hub.summons().call(legion.cast, costume.body(), at, nature, entrance, body -> {
            costume.dress(body);
            grow(body, sort.size);
            // Twelve voices at once are noise: archers are heard by their bows, those who changed sides groan once, the rest is loud enough.
            body.setSilent(sort == Sort.THROWER || sort == Sort.RISEN);
        });
        if (man.summon == null) return;
        man.summon.brave().onAttack((summon, prey) -> strike(legion, man, prey)).onEnd(summon -> slain(legion, man));
        if (sort == Sort.THROWER) man.summon.draws(DRAW);
        legion.men.add(man);
    }
    private void strike(Legion legion, Soldier man, LivingEntity prey) {
        if (man.done || legion.shut) return;
        man.struck = now();
        double k = Math.min(man.blow, man.purse);
        if (man.sort == Sort.THROWER) { shoot(legion, man, prey, k); return; }
        if (hub.summons().strike(man.summon, prey, k)) man.purse -= k;
        if (man.sort == Sort.CAPTAIN) for (LivingEntity near : targeting.around(legion.cast.source, prey.getLocation(), 2.4, 3)) if (!near.equals(prey)) hub.summons().strike(man.summon, near, k * SECONDARY);
    }
    /** An arrow that finds its way. */
    private void shoot(Legion legion, Soldier man, LivingEntity prey, double k) {
        legion.army.shoot(v(man.summon.body.getEyeLocation()), heart(legion.cast, prey));
        later(legion.cast, GateVfx.FLY, () -> { if (hit(legion.cast, prey, Math.min(k, man.purse))) man.purse -= Math.min(k, man.purse); });
    }
    private Anchor heart(Cast cast, LivingEntity prey) {
        Anchor anchor = new Anchor(v(Targeting.chest(prey)));
        every(cast, 1, 1, GateVfx.FLY, i -> { if (!prey.isDead()) anchor.move(v(Targeting.chest(prey))); });
        return anchor;
    }
    private boolean sees(Player source, LivingEntity prey) { return targeting.clear(source.getEyeLocation(), Targeting.chest(prey)); }
    /** It has had nobody within reach for a while: it digs its way to an enemy its master sees, or sends an arrow when there is no ground beside that one. */
    private void detour(Legion legion, Soldier man) {
        Player source = legion.cast.source;
        Mob body = man.summon.body;
        LivingEntity prey = man.summon.target;
        if (prey == null) { man.struck = now(); return; }
        if (body.isDead() || !targeting.enemy(source, prey) || !sees(source, prey)) return;
        Location feet = prey.getLocation();
        Vector toward = body.getLocation().toVector().subtract(feet.toVector()).setY(0);
        toward = toward.lengthSquared() < .01 ? Targeting.flat(source).multiply(-1) : toward.normalize();
        for (int i = 0; i < 6; i++) {
            Vector out = toward.clone().rotateAroundY((i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * .9);
            Location spot = targeting.landing(source, feet.clone().add(out.multiply(prey.getWidth() / 2 + 1.3)));
            if (spot == null || Math.abs(spot.getY() - feet.getY()) > 1.3 || !targeting.clear(spot.clone().add(0, 1, 0), Targeting.chest(prey))) continue;
            legion.army.dig(v(body.getLocation())); legion.army.dig(v(spot));
            body.teleport(spot);
            man.struck = now();
            return;
        }
        if (!targeting.clear(body.getEyeLocation(), Targeting.chest(prey))) return;
        man.struck = now() - STUCK + man.sort.interval;
        shoot(legion, man, prey, Math.min(man.blow, man.purse));
    }
    /** An enemy that fell gets up on the other side. */
    private void rise(Legion legion, LivingEntity victim) {
        if (legion.shut || legion.risen >= legion.cast.count("rise") || !(victim instanceof Mob) || controls.boss(victim) || !Set.of("", "area", "road").contains(CrownTags.owner(victim))) return;
        Location at = targeting.ground(victim.getLocation(), 1, 6);
        if (at == null || targeting.protectedAt(at)) return;
        legion.risen++;
        // Who was a skeleton or had a bow comes back as a skeleton, everybody else as a zombie.
        var armed = victim.getEquipment() == null ? null : victim.getEquipment().getItemInMainHand();
        boolean bones = victim instanceof AbstractSkeleton || armed != null && (armed.getType() == Material.BOW || armed.getType() == Material.CROSSBOW);
        show(legion.cast, at, Targeting.flat(legion.cast.source), new NecromancerVfx.Rise(List.of(new NecromancerVfx.Spot(V.ZERO, false, !bones))));
        enlist(legion, Sort.RISEN, bones ? Costume.SKELETON : Costume.ZOMBIE, at, Entrance.climb(NecromancerVfx.Rise.OUT, NecromancerVfx.Rise.DEPTH), new Vector(0, 0, 0));
    }
    /** Cut down by an enemy: half of what it had left goes off where it fell. */
    private void slain(Legion legion, Soldier man) {
        if (man.done || !alive(legion.cast)) return;
        man.done = true;
        man.purse *= .5;
        Location at = man.summon.body.getLocation();
        later(legion.cast, 1, () -> burst(legion, man, at, null));
    }
    /** The gate falls shut. Everybody still standing runs at the enemy and goes off, the captain last. */
    private void shut(Legion legion, Mode.End how) {
        Player source = legion.cast.source;
        legion.shut = true;
        legion.gate.end();
        if (how == Mode.End.BROKEN) { disband(legion); return; }
        close(legion.cast);
        // Who is not through yet stays inside.
        for (Soldier man : legion.men) if (!man.done && !man.summon.free()) { man.done = true; hub.summons().dismiss(man.summon); }
        List<Soldier> standing = legion.men.stream().filter(man -> !man.done && !man.summon.gone()).sorted(Comparator.comparing(man -> man.sort == Sort.CAPTAIN)).toList();
        legion.army.heat();
        for (int i = 0; i < standing.size(); i++) {
            Soldier man = standing.get(i);
            later(legion.cast, 3 + i, () -> { LivingEntity prey = prey(legion, man); if (!man.done && prey != null) leap(man.summon, prey); });
            later(legion.cast, GateVfx.FUSE + i * GateVfx.BEAT, () -> spend(legion, man));
        }
        int last = GateVfx.FUSE + Math.max(0, standing.size() - 1) * GateVfx.BEAT + GateVfx.FLY + 2;
        later(legion.cast, last, () -> legion.army.home());
        later(legion.cast, last + GateVfx.HOME, () -> kindle(source, FLAMES));
        later(legion.cast, last + GateVfx.HOME + 12, () -> disband(legion));
    }
    private void disband(Legion legion) {
        legions.remove(legion.cast.source.getUniqueId(), legion);
        legion.gate.end(); legion.army.end();
        for (Soldier man : legion.men) { man.done = true; hub.summons().dismiss(man.summon); }
    }
    private LivingEntity prey(Legion legion, Soldier man) {
        Player source = legion.cast.source;
        LivingEntity own = man.summon.target;
        if (own != null && targeting.enemy(source, own) && own.getLocation().distance(source.getLocation()) < 24) return own;
        return targeting.around(source, man.summon.body.getLocation(), 12, 5).stream().findFirst().orElseGet(() -> targeting.around(source, source.getLocation(), 16, 8).stream().findFirst().orElse(null));
    }
    /** Its last act. Whoever is too far away for the body gets the skull. */
    private void spend(Legion legion, Soldier man) {
        if (man.done || man.summon.gone()) return;
        LivingEntity prey = prey(legion, man);
        Location at = man.summon.body.getLocation(), eye = man.summon.body.getEyeLocation();
        man.done = true;
        hub.summons().dismiss(man.summon);
        if (prey == null || targeting.around(legion.cast.source, at, legion.cast.value("radius"), 3).contains(prey)) { burst(legion, man, at, prey); return; }
        if (!targeting.clear(eye, Targeting.chest(prey)) && !sees(legion.cast.source, prey)) { burst(legion, man, at, null); return; }
        legion.army.hurl(v(eye), heart(legion.cast, prey), man.summon.body instanceof Zombie);
        later(legion.cast, GateVfx.FLY, () -> burst(legion, man, prey.getLocation(), prey));
    }
    private void burst(Legion legion, Soldier man, Location at, LivingEntity prey) {
        boolean captain = man.sort == Sort.CAPTAIN;
        double radius = legion.cast.value("radius") + (captain ? 1 : 0), k = man.purse;
        man.purse = 0;
        legion.army.burst(v(at), radius, captain);
        List<LivingEntity> struck = new ArrayList<>(targeting.around(legion.cast.source, at, radius, 3));
        if (prey != null) { struck.remove(prey); struck.addFirst(prey); }
        hitAll(legion.cast, struck, k);
    }

    // ---- what happens by itself

    @Override public void killed(Player source, LivingEntity victim) {
        if (Summons.is(victim) || !invested(source)) return;
        kindle(source, 2);
        inter(source, victim, victim.getLocation());
        Legion legion = legions.get(source.getUniqueId());
        if (legion != null) rise(legion, victim);
    }
    @Override public void basicHit(Player source, LivingEntity target, double damage) { struck(source, target); }
    @Override public void swung(Player source) { if (legions.containsKey(source.getUniqueId())) point(source, targeting.aim(source, 24)); }
    /** Nobody drinks and does something else at the same time. */
    @Override public void casted(Player source, Talent talent) {
        Leech leech = leeches.get(source.getUniqueId());
        if (leech == null || talent.id().equals(DRAIN)) return;
        leech.body.phase = NecromancerVfx.Drain.TORN;
        release(leech);
    }
    @Override public boolean lastStand(EntityDamageEvent event, Player victim) {
        if (!knows(victim, "necro_vessel") || vessels.getOrDefault(victim.getUniqueId(), 0L) > now()) return false;
        Location here = victim.getLocation();
        Summon servant = servants(victim).stream().min(Comparator.comparingDouble(s -> s.body.getLocation().distanceSquared(here))).orElse(null);
        if (servant == null) return false;
        Cast cast = proc(victim, "necro_vessel");
        vessels.put(victim.getUniqueId(), now() + cast.ticks("cooldown"));
        V from = Frame.facing(v(here), v(Targeting.flat(victim)), 0).local(v(servant.body.getLocation()));
        hub.summons().dismiss(servant);
        victim.setHealth(Math.max(1, victim.getMaxHealth() * cast.value("health")));
        show(cast, new NecromancerVfx.Vessel(from));
        victim.sendMessage("§b有具僕從替你死了一次。");
        return true;
    }
    @Override public String gauge(Player player) {
        int burning = flames(player), dug = graves.of(player).size(), up = servants(player).size();
        Mode mode = mode(player);
        Legion legion = legions.get(player.getUniqueId());
        String gate = mode == null || legion == null ? "" : mode.bar("§3冥府開門") + " §f士兵 " + legion.men.stream().filter(man -> !man.done && man.out).count() + " ";
        String more = super.gauge(player);
        if (more != null) gate += more + " ";
        if (burning + dug + up == 0) return gate.isEmpty() ? null : gate.trim();
        return gate + "§b魂火 " + burning + (dug > 0 ? " §7墳 " + dug : "") + (up > 0 ? " §f僕從 " + up : "");
    }
    @Override protected void onTick(long now) {
        super.onTick(now);
        for (var entry : List.copyOf(hosts.entrySet())) {
            Host host = entry.getValue();
            Player source = plugin.getServer().getPlayer(entry.getKey());
            if (source == null || host.anchor.ended()) { host.anchor.end(); hosts.remove(entry.getKey()); continue; }
            host = host(source);
            sync(source, host);
            host.empty = host.court.empty() ? host.empty + 1 : 0;
            if (host.empty > CourtVfx.SINK) { host.anchor.end(); hosts.remove(entry.getKey()); }
        }
        if (now % 200 == 0) { vessels.values().removeIf(at -> at <= now); burials.values().removeIf(at -> at + 100 <= now); }
    }
    @Override protected void onCancel(Player player) {
        super.onCancel(player);
        UUID id = player.getUniqueId();
        Host host = hosts.remove(id); if (host != null) host.anchor.end();
        Giant giant = giants.remove(id); if (giant != null) bury(giant);
        Leech leech = leeches.get(id); if (leech != null) release(leech);
        Legion legion = legions.get(id); if (legion != null) disband(legion);
    }
    @Override protected void onClear() {
        super.onClear();
        hosts.values().forEach(host -> host.anchor.end()); List.copyOf(giants.values()).forEach(this::bury);
        List.copyOf(leeches.values()).forEach(this::release); List.copyOf(legions.values()).forEach(this::disband);
        hosts.clear(); giants.clear(); lit.clear(); burials.clear(); buried.clear();
    }

    // ---- demonstrations

    private static NecromancerVfx.Charge charge(double x, double z, int at, boolean body) { return new NecromancerVfx.Charge(new Anchor(new V(x, 0, z)), at, body); }
    /** They climb out one after the other and stay for a while. */
    private static Timeline rising(int length, int stay, Troupe.Dead... dead) {
        Timeline scene = Timeline.of(length).each(t -> { for (int i = 0; i < dead.length; i++) dead[i].climb(t - i * NecromancerVfx.Rise.STEP, stay); });
        return scene.add(0, new NecromancerVfx.Rise(Arrays.stream(dead).map(one -> new NecromancerVfx.Spot(one.home, one.flame > Bones.SMALL, one.costume.startsWith("zombie"))).toList()));
    }
    @Override public Preview preview(String skill, long seed) {
        Anchor a = new Anchor(V.ZERO).turn(V.FORWARD);
        CourtVfx court = new CourtVfx();
        return switch (skill) {
            case "necro_lance" -> new Preview(new NecromancerVfx.Lance(10, 2.3), Stand.EYES);
            case "necro_summon" -> {
                court.dig("a", new V(1.9, 0, 2.2), -40); court.dig("b", new V(0, 0, 3.6), -40);
                Troupe troupe = new Troupe(64);
                yield new Preview(rising(64, 54, troupe.add("zombie:iron", new V(1.9, 0, 2.2), Bones.LARGE), troupe.add("skeleton:iron", new V(0, 0, 3.6), Bones.LARGE), troupe.add("zombie", new V(-1.9, 0, 2.2), Bones.SMALL)).each(t -> {
                    court.now = t; court.burn(t < 1 ? 5 : t < 54 ? 4 : 0);
                    if (t == 1) for (CourtVfx.Grave grave : court.graves) grave.gone = 1;
                }).add(0, court.effect(a)).add(0, troupe), Stand.FEET);
            }
            case "necro_sacrifice" -> {
                Troupe troupe = new Troupe(20);
                Troupe.Dead first = troupe.add("zombie", new V(-1.7, 0, 3), Bones.SMALL), second = troupe.add("skeleton", new V(1.8, 0, 3.6), Bones.SMALL);
                yield new Preview(Timeline.of(38).each(t -> { first.there = t < NecromancerVfx.Blasts.FUSE; second.there = t < NecromancerVfx.Blasts.FUSE + 5; })
                        .add(0, new NecromancerVfx.Blasts(a, List.of(charge(-1.7, 3, 0, true), charge(1.8, 3.6, 5, true), charge(0, 5, 10, false)), 2.8)).add(0, troupe), Stand.FEET);
            }
            case "necro_command" -> new Preview(new NecromancerVfx.Bell(a, 1.8, 2.8), Stand.AHEAD);
            case "necro_prison" -> new Preview(new NecromancerVfx.Coffin(a, .6, 1.8, 36), Stand.AHEAD);
            case DRAIN -> {
                Anchor hand = new Anchor(new V(-.42, 1.02, .75)), heart = new Anchor(new V(0, 1.1, 7));
                yield new Preview(Timeline.of(60 + NecromancerVfx.Drain.TAIL).each(t -> {
                    if (t % 10 == 0 && t > 0 && t <= 60) a.value++;
                    heart.move(new V(.25 * Math.sin(t * .1), 1.1, 7 - t * .02));
                    if (t == 60) { a.phase = NecromancerVfx.Drain.REAPED; a.end(); }
                }).add(0, new NecromancerVfx.Drain(a, hand, heart, 60)), Stand.FEET);
            }
            case "necro_colossus" -> {
                Anchor goal = new Anchor(new V(0, 0, 3));
                int rise = Titan.RISE, gap = Titan.GAP, end = rise + gap * 4, fed = 70;
                Titan titan = new Titan(V.FORWARD, 9);
                Troupe troupe = new Troupe(end + Titan.FALL);
                Troupe.Dead giant = troupe.add(titan.costume(), V.ZERO, 0);
                List<V> from = List.of(new V(3.2, 0, 1), new V(-3.2, 0, 1.4), new V(-2, 0, 3.8));
                List<Troupe.Dead> food = List.of(troupe.add("zombie", from.get(0), Bones.SMALL), troupe.add("skeleton", from.get(1), Bones.SMALL), troupe.add("zombie:iron", from.get(2), Bones.LARGE));
                yield new Preview(Timeline.of(end + Titan.FALL + 2).each(t -> {
                    int i = (t - rise) / gap;
                    if (t >= rise && t < end && (t - rise) % gap == 0) { a.phase = i + 1; goal.move(new V(i % 2 == 0 ? 1.2 : -1.3, 0, 3.4)); titan.strike(t); }
                    if (t == end) { titan.sink(t); a.end(); }
                    titan.tick(t, t < rise ? null : goal.at());
                    giant.there = t < end + Titan.FALL - 1; giant.costume = titan.costume(); giant.size = titan.size; giant.at = new V(0, -titan.sunk, 0); giant.way = titan.way; giant.pitch = titan.pitch; giant.aims = titan.aims;
                    if (titan.swings) giant.swings++;
                    for (int n = 0; n < 3; n++) {
                        Troupe.Dead servant = food.get(n); int age = t - fed, gone = NecromancerVfx.Feed.gone(n, 3);
                        servant.there = age < gone;
                        servant.facing(from.get(n).mul(-1));
                        if (age >= 0 && age < gone) servant.at = NecromancerVfx.Feed.pulled(from.get(n), age / (double) gone);
                        if (age == gone) { titan.eat(); a.value++; }
                    }
                }).add(0, new NecromancerVfx.Colossus(a, goal, end + Titan.FALL)).add(fed, new NecromancerVfx.Feed(from)).add(0, troupe), Stand.AHEAD);
            }
            case "necro_gate" -> new Preview(GateVfx.demonstration(), Stand.AHEAD);
            case "necro_return" -> {
                court.dig("a", new V(1.6, 0, 2.6), 0); court.dig("b", new V(-1.5, 0, 3.2), 12);
                yield new Preview(Timeline.of(100).each(t -> { court.now = t; court.burn(t < 92 ? Math.min(6, t / 10) : 0); if (t == 88) court.graves.forEach(g -> g.gone = 88); }).add(0, court.effect(a)), Stand.FEET);
            }
            case "necro_legion" -> {
                Troupe troupe = new Troupe(66);
                yield new Preview(rising(66, 54, troupe.add("zombie", new V(1.7, 0, 0), Bones.SMALL), troupe.add("skeleton:iron", new V(.5, 0, .9), Bones.LARGE), troupe.add("zombie:iron", new V(-.8, 0, .9), Bones.LARGE), troupe.add("skeleton", new V(-2, 0, 0), Bones.SMALL)).add(0, troupe), Stand.AHEAD);
            }
            case "necro_vessel" -> {
                Troupe troupe = new Troupe(14);
                Troupe.Dead servant = troupe.add("skeleton", new V(2.4, 0, 2.2), Bones.SMALL);
                yield new Preview(Timeline.of(46).each(t -> servant.there = t < 12).add(0, troupe).add(12, new NecromancerVfx.Vessel(servant.home)), Stand.FEET);
            }
            default -> super.preview(skill, seed);
        };
    }
}
