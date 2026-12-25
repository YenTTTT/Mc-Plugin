package com.customrpg.talents.series.tech;

import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.series.tech.Rig.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** The machines from the night market: a pinball table, two pads that send people to each other, and a claw machine. */
abstract class Arcade extends SeriesRuntime {
    private final Map<UUID, Ball> balls = new HashMap<>();
    private final Map<UUID, Grab> grabs = new HashMap<>();

    Arcade(TalentRuntimes hub) {
        super(hub, TalentBranch.TECH);
        active("tech_pinball", this::pinball).value("range", 8, 24).value("bounces", 3, 12).value("life", 2, 8).value("bumper", 0, .2).value("boost", 0, 5).value("more", 0, 4);
        active("tech_gate", this::gate).value("range", 8, 24).value("life", 6, 30).value("rest", .5, 6);
        active("tech_claw", this::claw).value("range", 6, 24).value("hold", 1, 3).value("height", 2, 6).value("radius", 1, 4).value("zap", 0, .3);
    }

    // ---- what the grid lends

    /** The machines of a player that count as such. */
    abstract List<Placed.Item<Rig>> built(Player owner);
    /** The finished machine the crosshair rests on, no farther than the enemy behind it. */
    abstract Placed.Item<Rig> pointed(Player source, double range, LivingEntity aimed);
    abstract Placed.Item<Rig> build(Cast cast, Location at, Rig rig);
    /** The finished gates of everybody. */
    abstract List<Placed.Item<Rig>> gates();
    abstract boolean heavy(Player source, LivingEntity target);
    /** The machines of this player shoot at this enemy first. */
    abstract void single(Player source, LivingEntity target);
    abstract void detonate(Placed.Item<Rig> mine);
    static Location place(Location world, V at) { return new Location(world.getWorld(), at.x(), at.y(), at.z()); }

    // ---- the pinball table

    private boolean pinball(Cast cast) {
        Player source = cast.source;
        Location eye = source.getEyeLocation();
        Vector aim = eye.getDirection().normalize();
        double range = cast.value("range");
        LivingEntity enemy = targeting.aim(source, range);
        Placed.Item<Rig> machine = pointed(source, range, enemy);
        if (enemy == null && machine == null && targeting.around(source, source.getLocation(), range, 8).isEmpty()) return noTarget(source);
        Ball old = balls.remove(source.getUniqueId());
        if (old != null) drain(old);
        Location from = eye.clone().add(aim.clone().multiply(Math.min(.9, targeting.reach(eye, aim, 1.2) - .3))).subtract(0, .55, 0);
        Ball ball = new Ball(cast, from, new Anchor(v(from)), cast.count("bounces"), now() + cast.ticks("life"));
        ball.head(enemy, machine, ahead(source, 14));
        ball.facing = v(Targeting.flat(source)); ball.home = v(home(source));
        balls.put(source.getUniqueId(), ball);
        show(cast, new PinballVfx(ball, v(source.getLocation()), ball.facing));
        every(cast, 1, 1, cast.ticks("life") + 20 * Ball.BATS + 20, i -> roll(ball));
        return true;
    }
    /** Where the crosshair ends. */
    private Location ahead(Player source, double range) {
        Location eye = source.getEyeLocation();
        return eye.clone().add(eye.getDirection().multiply(Math.max(.5, targeting.reach(eye, eye.getDirection(), range) - .25)));
    }
    /** Before the player's hands, well below the eyes. */
    private Location home(Player source) {
        Location hip = source.getLocation().add(0, .85, 0);
        Vector flat = Targeting.flat(source);
        return hip.add(flat.multiply(Math.max(.2, targeting.reach(hip, flat, 2.1) - .3)));
    }
    private void roll(Ball ball) {
        if (ball.over()) return;
        Player source = ball.cast.source;
        ball.facing = v(Targeting.flat(source));
        Location home = home(source);
        ball.home = v(home);
        if (now() >= ball.until || ball.at.distance(source.getLocation()) > 30) { drain(ball); return; }
        if (ball.homeward && ball.bats < Ball.BATS && now() - ball.swung <= Ball.EARLY && ball.at.distance(source.getLocation().add(0, 1, 0)) <= Ball.BAT) { bat(ball); return; }
        if (ball.wait > 0) {
            ball.wait--;
            if (ball.homeward) move(ball, home, 1);
            if (ball.wait == 0) choose(ball);
            return;
        }
        if (ball.enemy != null && !targeting.enemy(source, ball.enemy) || ball.machine != null && (ball.machine.gone() || ball.machine.data.critical)) { choose(ball); return; }
        Location goal = ball.homeward ? home : ball.enemy != null ? Targeting.chest(ball.enemy) : ball.machine != null ? bumper(ball.machine) : ball.spot;
        Vector way = goal.toVector().subtract(ball.at.toVector());
        double left = way.length(), step = Math.min(ball.speed, left);
        if (left < .05) { arrive(ball, goal); return; }
        double free = targeting.reach(ball.at, way, step);
        // Whoever stands in the way is struck, meant or not.
        for (LivingEntity met : targeting.along(source, ball.at, way, free, .3)) if (met == ball.enemy || !ball.visited.contains(met)) { strike(ball, met, way); return; }
        move(ball, ball.at.clone().add(way.clone().normalize().multiply(free)), 1);
        if (free < step - 1e-3) { ball.strike(v(ball.at), Ball.What.WALL, 50); ball.last = Ball.What.WALL; ball.wait = Ball.STOP; if (ball.homeward) ball.homeward = false; ball.enemy = null; ball.machine = null; }
        else if (left <= step + .05) arrive(ball, goal);
    }
    private static void move(Ball ball, Location to, double share) {
        V before = v(ball.at);
        ball.at = to.clone();
        ball.anchor.move(before.lerp(v(to), share)).turn(v(to).sub(before));
    }
    private static Location bumper(Placed.Item<Rig> machine) { return machine.at.clone().add(0, Math.max(.4, machine.data.kind.plug) + .45, 0); }
    private void strike(Ball ball, LivingEntity target, Vector way) {
        Cast cast = ball.cast;
        // It stops on the skin, where it can be seen.
        Vector back = way.clone().setY(way.getY() * .4).normalize();
        Location skin = Targeting.chest(target).subtract(back.multiply(target.getWidth() / 2 + .25));
        move(ball, skin, 1);
        ball.visited.add(target); ball.last = Ball.What.ENEMY; ball.hits++;
        ball.strike(v(skin), Ball.What.ENEMY, 100 * ball.hits);
        double had = ball.taken.getOrDefault(target.getUniqueId(), 0.0), k = Math.min(cast.power() / Ball.SHARE * ball.strength, cast.power() * Ball.LIMIT - had);
        if (hit(cast, target, k)) ball.taken.put(target.getUniqueId(), had + k);
        ball.wait = Ball.STOP; ball.speed = Ball.SPEED;
        if (ball.hits >= ball.most) drain(ball);
    }
    private void arrive(Ball ball, Location goal) {
        move(ball, goal, 1);
        ball.speed = Ball.SPEED;
        if (ball.homeward) { ball.wait = Ball.DANCE; return; }
        ball.wait = Ball.STOP;
        if (ball.machine == null) { ball.last = Ball.What.WALL; return; }
        ball.visited.add(ball.machine); ball.last = Ball.What.BUMPER;
        ball.strength = Math.min(Ball.STRONGEST, ball.strength + ball.cast.value("bumper"));
        ball.machine.data.hotUntil = Math.max(ball.machine.data.hotUntil, now() + ball.cast.ticks("boost"));
        ball.strike(v(goal), Ball.What.BUMPER, 500);
    }
    /** From an enemy to a machine or the next enemy, from a machine back among the enemies, and home when all have had their turn. */
    private void choose(Ball ball) {
        Player source = ball.cast.source;
        boolean fromHome = ball.homeward;
        if (fromHome) ball.visited.clear();
        List<LivingEntity> enemies = targeting.around(source, ball.at.clone().subtract(0, .6, 0), Ball.SIGHT, 7).stream().filter(foe -> foe.getLocation().distance(source.getLocation()) < 24).toList();
        LivingEntity fresh = enemies.stream().filter(foe -> !ball.visited.contains(foe)).findFirst().orElse(null);
        Placed.Item<Rig> machine = built(source).stream().filter(item -> item.data.kind != Kind.DRONE && item.data.ready() && !item.data.critical && !ball.visited.contains(item))
                .filter(item -> item.at.distance(ball.at) <= Ball.SIGHT && targeting.clear(ball.at, bumper(item))).min(Comparator.comparingDouble(item -> item.at.distanceSquared(ball.at))).orElse(null);
        boolean struck = ball.last == Ball.What.ENEMY && !fromHome;
        if (struck && machine != null) ball.head(null, machine, null);
        else if (fresh != null) ball.head(fresh, null, null);
        else if (!struck && !enemies.isEmpty()) ball.head(enemies.getFirst(), null, null);
        else if (fromHome) { ball.wait = Ball.DANCE; }
        else if (targeting.clear(ball.at, home(source))) { ball.head(null, null, null); ball.homeward = true; }
        else drain(ball);
    }
    private void bat(Ball ball) {
        Player source = ball.cast.source;
        ball.bats++; ball.swung = -99; ball.most += ball.cast.count("more"); ball.until += 20;
        ball.visited.clear(); ball.last = Ball.What.BAT; ball.wait = 0; ball.speed = Ball.DRIVEN;
        ball.strike(v(ball.at), Ball.What.BAT, 0);
        LivingEntity enemy = targeting.aim(source, ball.cast.value("range"));
        ball.head(enemy, pointed(source, ball.cast.value("range"), enemy), ahead(source, 14));
    }
    /** The ball is lost: it falls down and rolls away. */
    private static void drain(Ball ball) { ball.anchor.end(); }

    // ---- the gate

    private boolean gate(Cast cast) {
        Player source = cast.source;
        Location near = targeting.ground(cast.origin);
        if (near == null) return refuse(source, "要站在地面上才能架設。");
        Location wanted = targeting.aimGround(source, cast.value("range"));
        if (wanted == null || !targeting.clear(source.getEyeLocation(), wanted.clone().add(0, 1, 0)) || wanted.distance(near) > cast.value("range") + 1) return noGround(source);
        Location far = targeting.landing(source, wanted);
        if (far != null && !sees(near, far)) return noGround(source);
        if (far == null) return refuse(source, "那裡站不下人。");
        if (far.distance(near) < 4) return refuse(source, "太近了，用走的就好。");
        V way = v(far).sub(v(near)); V flat = new V(way.x(), 0, way.z());
        Rig rig = Rig.gate(v(source.getLocation().add(0, 1, 0)), new Gate(cast.power()), new Anchor(v(far)).turn(flat.mul(-1)));
        Placed.Item<Rig> made = build(cast, near, rig);
        rig.anchor.turn(flat);
        show(cast, far, new Vector(-flat.x(), 0, -flat.z()), TechVfx.machine(rig.far, (int) made.left(now()) + 100));
        return true;
    }
    /** Nothing solid between somebody on the first pad and the second. */
    private boolean sees(Location near, Location far) { return targeting.clear(near.clone().add(0, 1.6, 0), far.clone().add(0, 1, 0)); }
    private static Location pad(Placed.Item<Rig> item, int pad) { return pad == 0 ? item.at : place(item.at, item.data.far.anchor.at()); }
    private static boolean stands(Player who, Location pad) {
        Location feet = who.getLocation();
        return feet.getWorld().equals(pad.getWorld()) && Math.hypot(feet.getX() - pad.getX(), feet.getZ() - pad.getZ()) <= Gate.PAD && Math.abs(feet.getY() - pad.getY()) < 1.2;
    }
    /** Runs every tick for a gate that stands. */
    final void tend(Placed.Item<Rig> item) {
        Gate gate = item.data.gate; long now = now();
        gate.riders.values().removeIf(rider -> !rider.who.isSneaking() || !targeting.ally(item.owner(), rider.who) || !stands(rider.who, pad(item, rider.pad)));
        double[] charge = new double[2];
        for (Gate.Rider rider : List.copyOf(gate.riders.values())) {
            if (gate.rested.getOrDefault(rider.who.getUniqueId(), 0L) > now) continue;
            charge[rider.pad] = Math.max(charge[rider.pad], ++rider.charge / (double) Gate.CHARGE);
            if (rider.charge >= Gate.CHARGE) { gate.riders.remove(rider.who.getUniqueId()); send(item, rider); }
        }
        item.data.charge = charge[0]; item.data.far.charge = charge[1];
        if (item.data.age % 4 == 0) for (int pad = 0; pad < 2; pad++) clear(item, pad);
    }
    private void send(Placed.Item<Rig> item, Gate.Rider rider) {
        Gate gate = item.data.gate;
        Location exit = targeting.loaded(pad(item, 1 - rider.pad)) ? targeting.landing(rider.who, pad(item, 1 - rider.pad)) : null;
        if (exit == null || rider.who.isInsideVehicle()) { refuse(rider.who, exit == null ? "出口被擋住了，傳送臺沒有動。" : "要先下來，才能用傳送臺。"); return; }
        // A door may have been shut since, and nobody goes through doors.
        if (!sees(pad(item, 0), pad(item, 1))) { refuse(rider.who, "中間被擋住了，傳送臺沒有動。"); return; }
        clear(item, 1 - rider.pad);
        if (!hub.move(rider.who, exit)) return;
        gate.rested.put(rider.who.getUniqueId(), now() + item.cast.ticks("rest"));
        gate.left[rider.pad]++; gate.came[1 - rider.pad]++;
    }
    /** Enemies do not stay on a pad. */
    private void clear(Placed.Item<Rig> item, int pad) {
        Gate gate = item.data.gate; Location at = pad(item, pad); Rig end = pad == 0 ? item.data : item.data.far;
        List<V> struck = new ArrayList<>();
        for (LivingEntity target : targeting.around(item.owner(), at, Gate.REACH, 2)) {
            if (gate.shocked.getOrDefault(target.getUniqueId(), 0L) > now()) continue;
            gate.shocked.put(target.getUniqueId(), now() + Gate.PAUSE);
            hit(item.cast, target, gate.spend(target.getUniqueId(), item.cast.power() * .5));
            shove(item.cast, target, at, .55, .3);
            struck.add(v(Targeting.chest(target)));
        }
        if (!struck.isEmpty()) end.fire(struck);
    }
    @Override public void crouched(Player player, boolean down) {
        if (!down) return;
        for (Placed.Item<Rig> item : gates()) if (targeting.ally(item.owner(), player)) for (int pad = 0; pad < 2; pad++)
            if (stands(player, pad(item, pad))) { item.data.gate.riders.put(player.getUniqueId(), new Gate.Rider(player, pad)); return; }
    }

    // ---- the claw machine

    private boolean claw(Cast cast) {
        Player source = cast.source;
        LivingEntity enemy = targeting.aim(source, cast.value("range"));
        if (enemy == null) return noTarget(source);
        Grab old = grabs.remove(source.getUniqueId());
        if (old != null) old.turn(Grab.Phase.OVER);
        Grab grab = new Grab(cast, enemy, new Anchor(crown(enemy)));
        grab.width = enemy.getWidth(); grab.radius = cast.value("radius"); grab.goal = enemy.getLocation();
        grab.roof = enemy.getLocation().getY() + Math.max(enemy.getHeight() + 1.2, targeting.reach(Targeting.chest(enemy), new Vector(0, 1, 0), 6.6) + enemy.getHeight() * .55 - .3);
        grabs.put(source.getUniqueId(), grab);
        show(cast, enemy.getLocation(), Targeting.flat(source), new ClawVfx(grab, v(enemy.getLocation()), v(Targeting.flat(source))));
        every(cast, 1, 1, Grab.DROP + cast.ticks("hold") + 80, i -> work(grab));
        return true;
    }
    private static V crown(LivingEntity body) { return v(body.getLocation()).add(new V(0, body.getHeight(), 0)); }
    private void work(Grab grab) {
        if (grab.phase == Grab.Phase.OVER) return;
        Cast cast = grab.cast; Player source = cast.source; LivingEntity body = grab.body;
        if (!targeting.enemy(source, body)) { leave(grab); return; }
        grab.age++; grab.since++;
        switch (grab.phase) {
            case DROP -> { if (grab.age >= Grab.DROP) grip(grab); }
            case HOLD -> carry(grab);
            case FALL -> fall(grab);
            case SLIP -> { if (grab.since == Grab.SECOND) crash(grab); if (grab.since > Grab.SECOND + 8) leave(grab); }
            case OVER -> {}
        }
        if (grab.phase != Grab.Phase.OVER) grab.head.move(crown(body));
    }
    private void grip(Grab grab) {
        Cast cast = grab.cast; Player source = cast.source; int hold = cast.ticks("hold");
        single(source, grab.body);
        // Whoever cannot be held at all is too much for the claw as well.
        if (heavy(source, grab.body) || !controls.stun(source, grab.body, hold + 12)) {
            grab.turn(Grab.Phase.SLIP);
            controls.slow(source, grab.body, .3, 60);
            crash(grab);
            return;
        }
        grab.turn(Grab.Phase.HOLD);
        hit(cast, grab.body, cast.power() * Grab.GRIP);
        if (grab.phase == Grab.Phase.HOLD) again(cast, hold, () -> release(grab));
    }
    private void crash(Grab grab) { grab.crashes++; hit(grab.cast, grab.body, grab.cast.power() * Grab.CRASH); }
    private void carry(Grab grab) {
        Cast cast = grab.cast; Player source = cast.source; LivingEntity body = grab.body; int hold = cast.ticks("hold");
        grab.left = 1 - grab.since / (double) hold;
        Location at = body.getLocation();
        // Used to being held, it wriggles free sooner.
        if (grab.since >= hold || !controls.stunned(body) || at.distance(source.getLocation()) > cast.value("range") + 10) { release(grab); return; }
        body.setFallDistance(0);
        if (grab.since <= Grab.SQUEEZE) { controls.push(body, new Vector(0, 0, 0)); return; }
        Location wanted = targeting.aimGround(source, cast.value("range"));
        if (wanted != null) grab.goal = wanted;
        Vector way = grab.goal.toVector().subtract(at.toVector()).setY(0);
        double far = way.length();
        Vector drift = far < .05 ? new Vector() : way.normalize().multiply(Math.min(.46, far * .28));
        // It swings into its way instead of jerking.
        grab.drift = grab.drift.clone().multiply(.55).add(drift.multiply(.45));
        double pace = grab.drift.length();
        if (pace > .01 && targeting.reach(Targeting.chest(body), grab.drift, pace + body.getWidth() / 2 + .3) < pace + body.getWidth() / 2 + .28) grab.drift = new Vector();
        Location floor = targeting.ground(at, 1, 12);
        grab.below = floor == null ? null : v(floor);
        grab.prize = floor != null && !under(source, grab.below).isEmpty();
        double top = targeting.reach(at.clone().add(0, body.getHeight() * .9, 0), new Vector(0, 1, 0), 3) - body.getHeight() * .1;
        double rise = Math.clamp(((floor == null ? at.getY() : floor.getY() + cast.value("height")) - at.getY()) * .3, -.3, .42);
        controls.push(body, grab.drift.clone().setY(Math.min(rise, top - .35)));
    }
    private void release(Grab grab) {
        if (grab.phase != Grab.Phase.HOLD) return;
        close(grab.cast);
        grab.released = grab.body.getLocation().getY();
        grab.turn(Grab.Phase.FALL);
    }
    private void fall(Grab grab) {
        Cast cast = grab.cast; Player source = cast.source; LivingEntity body = grab.body;
        Location at = body.getLocation(), floor = targeting.ground(at, 1, 2);
        body.setFallDistance(0);
        if (!(grab.since > 1 && body.isOnGround()) && (floor == null || at.getY() - floor.getY() > .12) && grab.since < 40) {
            double speed = Math.min(1.5, .25 + grab.since * .16);
            if (floor != null) speed = Math.min(speed, at.getY() - floor.getY());
            controls.push(body, grab.drift.multiply(.8).clone().setY(-speed));
            return;
        }
        double height = Math.max(0, grab.released - at.getY()), k = cast.power() * Math.min(Grab.LIMIT - Grab.GRIP - cast.value("zap"), Grab.FALL * Math.max(.2, height / cast.value("height")));
        grab.landed = v(at);
        controls.push(body, new Vector(0, 0, 0));
        controls.thaw(source, body);
        List<Placed.Item<Rig>> below = under(source, grab.landed);
        for (LivingEntity other : targeting.around(source, at, cast.value("radius"), 2.5)) if (other != body && hit(cast, other, k * SECONDARY)) shove(cast, other, at, .4, .25);
        hit(cast, body, k);
        for (Placed.Item<Rig> item : below) if (item.data.kind == Kind.MINE && !item.data.armed) detonate(item);
        below.stream().filter(item -> item.data.kind != Kind.MINE).findFirst().ifPresent(item -> {
            grab.spark = item.data.plug();
            if (hit(cast, body, cast.power() * cast.value("zap"))) controls.slow(source, body, .4, 40);
        });
        leave(grab);
    }
    /** The finished machines somebody who comes down here would strike. */
    private List<Placed.Item<Rig>> under(Player source, V place) {
        return built(source).stream().filter(item -> item.data.kind != Kind.DRONE && item.data.ready() && !item.data.critical)
                .filter(item -> item.data.ends().stream().anyMatch(end -> end.anchor.at().sub(place).length() < 2)).toList();
    }
    /** The claw opens and goes home, whatever it was doing. */
    private void leave(Grab grab) {
        if (grab.phase == Grab.Phase.HOLD || grab.phase == Grab.Phase.FALL) controls.thaw(grab.cast.source, grab.body);
        close(grab.cast);
        grab.turn(Grab.Phase.OVER);
        grabs.remove(grab.cast.source.getUniqueId(), grab);
    }

    // ---- what happens by itself

    @Override public void swung(Player source) {
        Ball ball = balls.get(source.getUniqueId());
        if (ball != null) ball.swung = now();
    }
    /** For the skill bar: what is being played. */
    final List<String> playing(Player player) {
        List<String> parts = new ArrayList<>();
        Ball ball = balls.get(player.getUniqueId()); Grab grab = grabs.get(player.getUniqueId());
        if (ball != null && !ball.over()) parts.add("§f彈珠 §e" + ball.score + " 分§7 剩 " + (ball.most - ball.hits) + " 下");
        if (grab != null && grab.phase == Grab.Phase.HOLD) parts.add("§d夾住了 " + String.format(Locale.ROOT, "%.1f", grab.left * grab.cast.value("hold")) + " 秒");
        return parts;
    }
    @Override protected void onTick(long now) { balls.values().removeIf(Ball::over); }
    @Override protected void onCancel(Player player) {
        Ball ball = balls.remove(player.getUniqueId()); Grab grab = grabs.remove(player.getUniqueId());
        if (ball != null) drain(ball);
        if (grab != null) { controls.thaw(player, grab.body); grab.turn(Grab.Phase.OVER); }
    }
    @Override protected void onForget(LivingEntity target) {
        for (Ball ball : balls.values()) { ball.visited.remove(target); ball.taken.remove(target.getUniqueId()); }
        for (Grab grab : List.copyOf(grabs.values())) if (grab.body.equals(target)) leave(grab);
        for (Placed.Item<Rig> item : gates()) { item.data.gate.shocked.remove(target.getUniqueId()); item.data.gate.taken.remove(target.getUniqueId()); }
    }
    @Override protected void onClear() {
        balls.values().forEach(Arcade::drain); balls.clear();
        grabs.values().forEach(grab -> { controls.thaw(grab.cast.source, grab.body); grab.turn(Grab.Phase.OVER); }); grabs.clear();
    }

    /** For tests. */
    final Ball ball(Player player) { return balls.get(player.getUniqueId()); }
}
