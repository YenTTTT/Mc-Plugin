package com.customrpg.talents.series.necromancer;

import com.customrpg.talents.*;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.runtime.Summons.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Whoever falls gets up again. Hits and kills set soul flames free, the fallen leave graves, and both are fuel:
 * for servants, for shields, for explosions. A servant that is spent leaves a grave of its own, so the same
 * bones go round and round even against a single enemy.
 */
public final class NecromancerSeries extends SeriesRuntime {
    static final int FLAMES = 6, GRAVES = 6, GRAVE_TICKS = 300, SERVANTS = 3;
    static final String KIND = "bones";
    /** Blows one summoning is worth: two servants land about 23 in their life, the usual three about 35. */
    private static final double BLOWS = 30;
    private static final int INTERVAL = 24, GATE_LIFE = 300;

    /** Everything lying and burning around one necromancer, and the single effect that shows it. */
    private static final class Host {
        final Anchor anchor; final CourtVfx court = new CourtVfx(); final long shown; int empty;
        Host(Anchor anchor, long shown) { this.anchor = anchor; this.shown = shown; }
    }
    private static final class Giant {
        final Cast cast; final Anchor body, goal; final long until; int fed; boolean feeding;
        Giant(Cast cast, Anchor body, Anchor goal, long until) { this.cast = cast; this.body = body; this.goal = goal; this.until = until; }
    }
    /** The road from the gate toward the caster, and those who fell on it. */
    private record March(Cast cast, Location gate, Vector way, double length, double width, List<V> joined) {
        boolean holds(Location at) {
            Vector gap = at.toVector().subtract(gate.toVector());
            double along = gap.dot(way), aside = Math.abs(gap.getX() * way.getZ() - gap.getZ() * way.getX());
            return along >= -1 && along <= length + 1 && aside <= width + .4 && Math.abs(gap.getY()) <= 4;
        }
        double along(LivingEntity target) { return target.getLocation().toVector().subtract(gate.toVector()).dot(way); }
    }
    private final Gauge flames = store(FLAMES, 400, .25);
    private final Placed<Integer> graves = placed();
    private final Map<UUID, Host> hosts = new HashMap<>();
    private final Map<UUID, Giant> giants = new HashMap<>();
    private final Map<UUID, March> marches = new HashMap<>();
    /** Casts that have already set their flame free. */
    private final Set<Cast> lit = Collections.newSetFromMap(new WeakHashMap<>());
    /** When a servant may die for its master again. It outlives death, or dying would reset it. */
    private final Map<UUID, Long> vessels = new HashMap<>();

    public NecromancerSeries(TalentRuntimes hub) {
        super(hub, TalentBranch.NECROMANCER);
        active("necro_lance", this::lance).value("range", 5, 16).value("burst", 1, 4);
        active("necro_summon", this::summon).value("count", 1, 4).value("extra", 0, 3).value("life", 5, 30).value("grave", 0, .5);
        active("necro_sacrifice", this::sacrifice).value("range", 6, 24).value("radius", 1, 4);
        active("necro_command", this::command).value("range", 6, 24).value("radius", 1, 5).value("echo", 0, .15);
        active("necro_prison", this::prison).value("range", 6, 24).value("hold", .5, 2.5);
        active("necro_lantern", this::lantern).value("radius", 2, 8).value("guard", 0, .12).value("flame", 0, .04).value("mend", 0, .04).value("life", 2, 10);
        active("necro_colossus", this::colossus).value("range", 4, 20).value("reach", 3, 8).value("feed", 0, .15);
        ultimate("necro_gate", this::gate).value("range", 8, 24).value("length", 6, 18).value("width", 2, 5).value("join", 0, .2);
        passive("necro_return").value("flames", 1, 3).value("mana", 0, 4);
        passive("necro_legion").value("extra", 0, 2).value("linger", 0, 8).value("tough", 0, 1);
        passive("necro_vessel").value("health", .05, .5).value("cooldown", 30, 300);
    }

    // ---- flames and graves

    private int flames(Player source) { return (int) (flames.get(source) + 1e-6); }
    private void kindle(Player source, int amount) { host(source); flames.add(source, amount); }
    /** Whole flames only; returns how many burned. */
    private int burnFlames(Player source, int most) { int used = Math.min(most, flames(source)); flames.take(source, used); return used; }
    /** A blow of a skill. The first one that lands sets a soul free. */
    private boolean smite(Cast cast, LivingEntity target, double k) {
        if (!hit(cast, target, k)) return false;
        if (lit.add(cast)) kindle(cast.source, 1);
        return true;
    }
    private List<LivingEntity> smiteAll(Cast cast, List<LivingEntity> targets, double k) {
        List<LivingEntity> hurt = new ArrayList<>();
        for (LivingEntity target : targets) if (smite(cast, target, hurt.isEmpty() ? k : k * SECONDARY)) hurt.add(target);
        return hurt;
    }
    private void bury(Cast cast, Location at) {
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
        for (Summon servant : servants(source)) court.servants.add(new CourtVfx.Servant(servant.anchor, raised(servant)));
    }

    // ---- servants

    private List<Summon> servants(Player source) { return hub.summons().of(source, KIND); }
    private int most(Player source) { return SERVANTS + (int) passive(source, "necro_legion", "extra", 0); }
    private static boolean raised(Summon servant) { return servant.body instanceof WitherSkeleton; }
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
        Frame frame = Frame.facing(v(center), v(ahead), 0);
        show(cast, center, ahead, new NecromancerVfx.Rise(spots.stream().map(s -> new NecromancerVfx.Spot(frame.local(v(s.at)), s.grave)).toList(), 0));
        // A gate calls servants too, also for somebody who never learned the summoning.
        Talent summoning = plugin.getTalentManager().findTalent("necro_summon");
        int rank = Math.max(1, rank(source, "necro_summon"));
        double blow = summoning.power(rank) / BLOWS, better = 1 + summoning.value("grave", rank);
        double tough = 1 + passive(source, "necro_legion", "tough", 0);
        int lifetime = life + (int) (passive(source, "necro_legion", "linger", 0) * 20);
        for (int i = 0; i < spots.size(); i++) {
            Spot spot = spots.get(i);
            later(cast, NecromancerVfx.Rise.OUT + i * NecromancerVfx.Rise.STEP, () -> {
                if (servants(source).size() >= most(source)) return;
                Nature nature = new Nature(KIND, (spot.grave ? .33 : .22) * tough, blow * (spot.grave ? better : 1), INTERVAL, 2.6, 1.3, lifetime);
                Location at = spot.at.clone(); at.setYaw(source.getLocation().getYaw()); at.setPitch(0);
                host(source);
                Summon servant = spot.grave ? hub.summons().call(cast, WitherSkeleton.class, at, nature, body -> {})
                        : hub.summons().call(cast, Skeleton.class, at, nature, body -> { if (body.getEquipment() != null) body.getEquipment().clear(); });
                if (servant != null) servant.brave().onEnd(this::fallen);
            });
        }
        return spots.size();
    }
    /** A servant that ends leaves a grave, whatever ended it. Only the giant keeps the bones. */
    private void fallen(Summon servant) {
        Cast cast = servant.cast;
        Giant giant = giants.get(cast.source.getUniqueId());
        if (!alive(cast) || giant != null && giant.feeding) return;
        bury(cast, servant.body.getLocation());
        if (!knows(cast.source, "necro_return")) return;
        kindle(cast.source, (int) passive(cast.source, "necro_return", "flames", 0));
        mana(cast.source, passive(cast.source, "necro_return", "mana", 0));
    }
    /** Servants are fast when somebody needs them to be. */
    private void leap(Summon servant, LivingEntity prey) {
        Location to = prey.getLocation();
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
            for (LivingEntity target : targeting.along(cast.source, eye, aim, length * (i + 1) / grow, .45)) if (seen.add(target)) smite(cast, target, cast.power() * (seen.size() == 1 ? 1 : SECONDARY));
        });
        later(cast, grow + 1, () -> {
            Location tip = eye.clone().add(aim.clone().multiply(length - .3)).subtract(0, .9, 0);
            for (LivingEntity target : targeting.around(cast.source, tip, burst, 2.2)) if (seen.add(target)) smite(cast, target, cast.power() * (seen.size() == 1 ? 1 : SECONDARY));
        });
        return true;
    }
    private boolean summon(Cast cast) {
        Player source = cast.source;
        int room = most(source) - servants(source).size();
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
        if (bodies.isEmpty() && holes.isEmpty()) return refuse(source, "附近沒有僕從，也沒有墳。");
        List<NecromancerVfx.Charge> charges = new ArrayList<>();
        Map<UUID, Integer> taken = new HashMap<>();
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
                });
            });
        }
        for (var grave : holes) {
            charges.add(new NecromancerVfx.Charge(new Anchor(v(grave.at)), turn * step, false));
            later(cast, turn++ * step + fuse, () -> { if (!grave.gone()) { graves.remove(grave); shatter(cast, grave.at, radius, taken); } });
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
    private boolean lantern(Cast cast) {
        Player source = cast.source;
        Location at = targeting.ground(cast.origin);
        if (at == null) return refuse(source, "腳下要有地面才掛得住燈。");
        double radius = cast.value("radius");
        int eaten = burnFlames(source, 3), life = cast.ticks("life"), light = NecromancerVfx.Lantern.LIGHT;
        List<Player> friends = targeting.allies(source, at, radius);
        Frame frame = Frame.facing(v(at), v(Targeting.flat(source)), 0);
        show(cast, at, Targeting.flat(source), new NecromancerVfx.Lantern(radius, light + life, eaten, friends.stream().map(p -> frame.local(v(p.getLocation()))).toList()));
        later(cast, light, () -> { for (Player friend : friends) if (friend.isOnline()) shield(cast, friend, cast.value("guard") + eaten * cast.value("flame"), life); });
        every(cast, light + 38, 40, life / 40, i -> { for (Player friend : targeting.allies(source, at, radius)) heal(cast, friend, cast.value("mend")); });
        return true;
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
        Location foot = stand;
        int rise = NecromancerVfx.Colossus.RISE, gap = NecromancerVfx.Colossus.GAP, blow = NecromancerVfx.Colossus.BLOW, blows = NecromancerVfx.Colossus.BLOWS, fall = NecromancerVfx.Colossus.FALL;
        int life = rise + gap * blows;
        Giant old = giants.remove(source.getUniqueId());
        if (old != null) { old.cast.stop(); old.body.end(); }
        Anchor body = new Anchor(v(foot)).turn(v(facing)), goal = new Anchor(v(at));
        Giant giant = new Giant(cast, body, goal, now() + life);
        giants.put(source.getUniqueId(), giant);
        show(cast, foot, facing, new NecromancerVfx.Colossus(body, goal, life + fall));
        LivingEntity[] prey = {null};
        every(cast, 2, 2, life / 2 - 2, i -> {
            if (prey[0] == null || prey[0].isDead()) return;
            V to = v(prey[0].getLocation()).sub(body.at());
            to = new V(to.x(), 0, to.z());
            if (to.length() > .4) body.turn(body.direction().lerp(to.unit(), .22));
        });
        every(cast, rise, gap, blows, i -> {
            double reach = cast.value("reach");
            LivingEntity target = prey[0] = targeting.around(source, foot, reach, 5).stream().findFirst().orElse(null);
            if (target == null) return;
            goal.move(v(target.getLocation()));
            body.phase = i + 1;
            later(cast, blow, () -> {
                Location down = target.getLocation();
                if (target.isDead() || !down.getWorld().equals(foot.getWorld()) || down.distance(foot) > reach + 2) down = new Location(foot.getWorld(), goal.at().x(), goal.at().y(), goal.at().z());
                else goal.move(v(down));
                double k = cast.power() / blows * (1 + giant.fed * cast.value("feed"));
                for (LivingEntity struck : smiteAll(cast, targeting.around(source, down, 2.2 + giant.fed * .15, 3), k)) controls.slow(source, struck, .3, 30);
            });
        });
        later(cast, life, () -> { body.end(); giants.remove(source.getUniqueId(), giant); });
        offerFeeding(giant);
        return true;
    }
    private void offerFeeding(Giant giant) {
        int left = (int) (giant.until - now()) - NecromancerVfx.Colossus.GAP;
        if (left > 0) again(giant.cast, left, () -> feed(giant));
    }
    private void feed(Giant giant) {
        Player source = giant.cast.source;
        Location at = new Location(source.getWorld(), giant.body.at().x(), giant.body.at().y(), giant.body.at().z());
        List<Summon> food = servants(source).stream().filter(s -> s.body.getLocation().distance(at) <= 18).toList();
        if (food.isEmpty()) { refuse(source, "沒有僕從可以餵給巨骨。"); offerFeeding(giant); return; }
        show(giant.cast, at, new Vector(0, 0, 1), new NecromancerVfx.Feed(food.stream().map(s -> v(s.body.getLocation()).sub(giant.body.at())).toList()));
        giant.feeding = true;
        try { food.forEach(hub.summons()::dismiss); } finally { giant.feeding = false; }
        later(giant.cast, NecromancerVfx.Feed.CLIMB, () -> { giant.fed += food.size(); giant.body.value = giant.fed; });
    }
    private boolean gate(Cast cast) {
        Player source = cast.source;
        Location aimed = targeting.aimGround(source, cast.value("range"));
        if (aimed == null) return noGround(source);
        Vector away = aimed.toVector().subtract(cast.origin.toVector()).setY(0);
        away = away.lengthSquared() < 1 ? Targeting.flat(source) : away.normalize();
        Location behind = targeting.ground(aimed.clone().add(away.clone().multiply(Math.max(0, targeting.reach(aimed.clone().add(0, 1, 0), away, 5.5) - .8))), 2, 4);
        Location gate = behind == null ? aimed : behind;
        Vector way = away.clone().multiply(-1);
        // The dead stop in front of their master instead of walking through his eyes.
        double length = Math.min(cast.value("length"), Math.max(5.5, gate.distance(cast.origin) - 1.8)), width = cast.value("width");
        March march = new March(cast, gate, way, length, width, new ArrayList<>());
        marches.put(source.getUniqueId(), march);
        show(cast, gate, way, new GateVfx.Gate());
        show(cast, gate, way, new GateVfx.Procession(length, width, march.joined));
        Location middle = gate.clone().add(way.clone().multiply(length / 2));
        List<Set<UUID>> met = new ArrayList<>();
        for (int i = 0; i < GateVfx.ROWS; i++) met.add(new HashSet<>());
        every(cast, GateVfx.OPEN, 2, (GateVfx.SHUT - GateVfx.OPEN) / 2, i -> {
            List<LivingEntity> inside = null;
            for (int row = 0; row < GateVfx.ROWS; row++) {
                double front = GateVfx.front(row, GateVfx.OPEN + i * 2);
                if (front < 0 || front > length + 1.5) continue;
                if (inside == null) inside = inside(march, middle);
                Set<UUID> trampled = met.get(row);
                for (LivingEntity target : inside) if (march.along(target) <= front + .3 && trampled.add(target.getUniqueId())
                        && smite(cast, target, cast.power() * .65 / GateVfx.ROWS * (trampled.size() == 1 ? 1 : SECONDARY))) controls.slow(source, target, .4, 30);
            }
        });
        later(cast, GateVfx.SHUT, () -> {
            marches.remove(source.getUniqueId(), march);
            for (LivingEntity target : smiteAll(cast, inside(march, middle), cast.power() * .35 * (1 + march.joined.size() * cast.value("join")))) {
                controls.stun(source, target, 20);
                shove(cast, target, gate, -.3, .4);
            }
            kindle(source, FLAMES);
            int room = most(source) - servants(source).size();
            if (room > 0) raise(cast, middle, room, GATE_LIFE);
        });
        return true;
    }
    private List<LivingEntity> inside(March march, Location middle) {
        return targeting.around(march.cast.source, middle, march.length / 2 + march.width, 4).stream().filter(t -> march.holds(t.getLocation())).sorted(Comparator.comparingDouble(march::along)).toList();
    }

    // ---- what happens by itself

    @Override public void killed(Player source, LivingEntity victim) {
        if (Summons.is(victim) || !invested(source)) return;
        kindle(source, 2);
        bury(proc(source, null), victim.getLocation());
        March march = marches.get(source.getUniqueId());
        if (march != null && march.joined.size() < GateVfx.JOIN && march.gate.getWorld().equals(victim.getWorld()) && march.holds(victim.getLocation()))
            march.joined.add(Frame.facing(v(march.gate), v(march.way), 0).local(v(victim.getLocation())));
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
        victim.sendMessage("§b有副骨頭替你死了一次。");
        return true;
    }
    @Override public String gauge(Player player) {
        int burning = flames(player), dug = graves.of(player).size(), up = servants(player).size();
        if (burning + dug + up == 0) return null;
        return "§b魂火 " + burning + (dug > 0 ? " §7墳 " + dug : "") + (up > 0 ? " §f僕從 " + up : "");
    }
    @Override protected void onTick(long now) {
        for (var entry : List.copyOf(hosts.entrySet())) {
            Host host = entry.getValue();
            Player source = plugin.getServer().getPlayer(entry.getKey());
            if (source == null || host.anchor.ended()) { host.anchor.end(); hosts.remove(entry.getKey()); continue; }
            host = host(source);
            sync(source, host);
            host.empty = host.court.empty() ? host.empty + 1 : 0;
            if (host.empty > CourtVfx.SINK) { host.anchor.end(); hosts.remove(entry.getKey()); }
        }
        if (now % 200 == 0) vessels.values().removeIf(at -> at <= now);
    }
    @Override protected void onCancel(Player player) {
        UUID id = player.getUniqueId();
        Host host = hosts.remove(id); if (host != null) host.anchor.end();
        Giant giant = giants.remove(id); if (giant != null) giant.body.end();
        marches.remove(id);
    }
    @Override protected void onClear() {
        hosts.values().forEach(host -> host.anchor.end()); giants.values().forEach(giant -> giant.body.end());
        hosts.clear(); giants.clear(); marches.clear(); lit.clear();
    }

    // ---- demonstrations

    private static NecromancerVfx.Charge charge(double x, double z, int at, boolean body) { return new NecromancerVfx.Charge(new Anchor(new V(x, 0, z)), at, body); }
    private static NecromancerVfx.Spot spot(double x, double z, boolean grave) { return new NecromancerVfx.Spot(new V(x, 0, z), grave); }
    @Override public Preview preview(String skill, long seed) {
        Anchor a = new Anchor(V.ZERO).turn(V.FORWARD);
        CourtVfx court = new CourtVfx();
        return switch (skill) {
            case "necro_lance" -> new Preview(new NecromancerVfx.Lance(10, 2.3), Stand.EYES);
            case "necro_summon" -> {
                court.dig("a", new V(1.9, 0, 2.2), -40); court.dig("b", new V(0, 0, 3.6), -40);
                yield new Preview(Timeline.of(64).each(t -> {
                    court.now = t; court.burn(t < 1 ? 5 : t < 54 ? 4 : 0);
                    if (t == 1) for (CourtVfx.Grave grave : court.graves) grave.gone = 1;
                }).add(0, court.effect(a)).add(0, new NecromancerVfx.Rise(List.of(spot(1.9, 2.2, true), spot(0, 3.6, true), spot(-1.9, 2.2, false)), 26)), Stand.FEET);
            }
            case "necro_sacrifice" -> new Preview(new NecromancerVfx.Blasts(a, List.of(charge(-1.7, 3, 0, true), charge(1.8, 3.6, 5, true), charge(0, 5, 10, false)), 2.8), Stand.FEET);
            case "necro_command" -> new Preview(new NecromancerVfx.Bell(a, 1.8, 2.8), Stand.AHEAD);
            case "necro_prison" -> new Preview(new NecromancerVfx.Coffin(a, .6, 1.8, 36), Stand.AHEAD);
            case "necro_lantern" -> new Preview(new NecromancerVfx.Lantern(4, 120, 3, List.of(V.ZERO, new V(2.2, 0, 1.6), new V(-2, 0, 2))), Stand.FEET);
            case "necro_colossus" -> {
                Anchor goal = new Anchor(new V(0, 0, 3));
                int rise = NecromancerVfx.Colossus.RISE, gap = NecromancerVfx.Colossus.GAP, life = rise + gap * 4 + NecromancerVfx.Colossus.FALL;
                yield new Preview(Timeline.of(life + 2).each(t -> {
                    int i = (t - rise) / gap;
                    if (t >= rise && i < 4) { a.phase = i + 1; goal.move(new V(i % 2 == 0 ? 1.2 : -1.3, 0, 3.4)); }
                    if (t == 70 + NecromancerVfx.Feed.CLIMB) a.value = 3;
                }).add(0, new NecromancerVfx.Colossus(a, goal, life)).add(70, new NecromancerVfx.Feed(List.of(new V(3, 0, 1), new V(-3, 0, 1.4), new V(-1.5, 0, 3.6)))), Stand.AHEAD);
            }
            case "necro_gate" -> new Preview(Timeline.of(GateVfx.SHUT + GateVfx.AFTER).add(0, new GateVfx.Gate(), new V(0, 0, 7), new V(0, 0, -1))
                    .add(0, new GateVfx.Procession(11, 3, List.of()), new V(0, 0, 7), new V(0, 0, -1)), Stand.AHEAD);
            case "necro_return" -> {
                court.dig("a", new V(1.6, 0, 2.6), 0); court.dig("b", new V(-1.5, 0, 3.2), 12);
                yield new Preview(Timeline.of(100).each(t -> { court.now = t; court.burn(t < 92 ? Math.min(6, t / 10) : 0); if (t == 88) court.graves.forEach(g -> g.gone = 88); }).add(0, court.effect(a)), Stand.FEET);
            }
            case "necro_legion" -> new Preview(new NecromancerVfx.Rise(List.of(spot(1.6, 0, false), spot(0, .7, true), spot(-1.6, 0, false)), 30), Stand.AHEAD);
            case "necro_vessel" -> new Preview(new NecromancerVfx.Vessel(new V(2.4, 0, 2.2)), Stand.FEET);
            default -> null;
        };
    }
}
