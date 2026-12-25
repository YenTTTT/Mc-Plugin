package com.customrpg.crown.boss;

import com.customrpg.crown.CrownData;
import com.customrpg.crown.CrownFiles;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.BoundingBox;

import java.util.*;
import java.util.function.Function;

/**
 * A boss fight without a server: the numbers of crown/bosses.yml, a flat arena around 0,0 and heroes who can play it.
 * <pre>
 * var stage = BossStage.of("mill", 1).begin();   // one hero, the entrance is over
 * stage.force("sweep").run(60);                  // an attack of your choice
 * stage.health(.45).run(200);                    // the second phase
 * stage.film(60); stage.picture("sweep", "", 0, 10, 20, 30);
 * </pre>
 */
public final class BossStage {
    public enum Play {
        /** Neither moves nor strikes. */
        STAND,
        /** Walks out of everything that was announced, and strikes open spots and the boss from close by. */
        FIGHT
    }
    /** Somebody who walks, never runs, and needs a moment to understand what he sees. */
    private static final double WALK = .216, REACH = 3.2, BODY = .28;
    private static final int REACTION = 6, BLOW = 12;
    /** One hero needs about this long to bring a boss down when nothing disturbs him. */
    private static final double ALONE = 70 * 20;

    public final class Hero {
        public final Arena.Fighter fighter;
        public final Player player;
        public Play play = Play.FIGHT;
        private double goalX, goalZ;
        private int wait, rest, side;
        private Hero(Arena.Fighter fighter, int number) { this.fighter = fighter; player = (Player) fighter.body; side = number; rest = number * 3; }
        public Hero stand() { play = Play.STAND; return this; }
        public Hero at(double x, double z) { fighter.at.setX(x); fighter.at.setZ(z); return this; }
        /** Nothing kills this one; {@code fighter.taken()} says how many ordinary hits it took. */
        public Hero immortal() { fighter.health(1e9); return this; }
    }

    public final Arena arena = Arena.of(TalentBranch.FIRE);
    public final List<Hero> heroes = new ArrayList<>();
    /** Strikes that nobody could have seen coming. */
    public final List<String> faults = new ArrayList<>();
    /** What the boss did, in order. */
    public final List<String> deeds = new ArrayList<>();
    /** Ticks at which players had to look up, and ticks in which the boss could act at all. */
    public final List<Long> calls = new ArrayList<>();
    public int active, openings;
    final Fight fight;
    final BossArena floor;
    private final StageCast cast = new StageCast(arena);
    private final Set<Threat> known = Collections.newSetFromMap(new IdentityHashMap<>());
    private Attack seen;
    private boolean open;
    private Arena.Fighter boss;

    public static BossStage of(String boss, int heroes) {
        List<String> errors = new ArrayList<>();
        var plan = BossPlan.read(CrownFiles.yaml("bosses.yml"), errors).get(boss);
        if (plan == null) throw new AssertionError("No plan for " + boss + ": " + errors);
        return new BossStage(CrownFiles.data().bosses().get(boss), plan, Fights::make, heroes, 7);
    }
    BossStage(CrownData.Boss data, BossPlan plan, Function<Fight.Setting, Fight> maker, int heroes, long seed) {
        double x = plan.center() == null ? data.at().x() : plan.center()[0], z = plan.center() == null ? data.at().z() : plan.center()[1];
        var moved = new CrownData.Boss(data.id(), data.name(), data.difficulty(), point(data.at(), x, z), point(data.entry(), x, z), data.radius(), data.intro(), data.level(), data.area());
        floor = new BossArena(new Location(arena.world, 0, Arena.FLOOR, 0), plan.radius() > 0 ? plan.radius() : data.radius());
        fight = maker.apply(new Fight.Setting(arena.plugin, moved, plan, floor, cast, new Random(seed)));
        fight.referee = faults::add;
        for (int i = 0; i < heroes; i++) {
            // They come in through the door, side by side.
            double step = (i + 1) / 2 * 1.3 * (i % 2 == 0 ? 1 : -1), far = floor.radius() * .62, long_ = Math.max(.1, Math.hypot(moved.entry().x(), moved.entry().z()));
            double dx = moved.entry().x() / long_, dz = moved.entry().z() / long_;
            var fighter = i == 0 ? arena.hero : arena.friend(0, 0);
            heroes().add(new Hero(fighter, i).at(dx * far - dz * step, dz * far + dx * step));
        }
    }
    private List<Hero> heroes() { return heroes; }
    private static CrownData.Point point(CrownData.Point at, double x, double z) { return new CrownData.Point(at.x() - x, Arena.FLOOR, at.z() - z, at.yaw()); }

    // ---- telling it what to do

    /** The boss appears and the entrance runs to its end. */
    public BossStage begin() { enter(); while (fight.state() == Fight.State.ENTRANCE) run(1); return this; }
    /** Only the first moment of the entrance. */
    public BossStage enter() {
        if (!fight.begin()) throw new AssertionError("No body");
        boss = cast.boss;
        arena.combat.scene(() -> fight.state() != Fight.State.OVER).every(1, 1, Integer.MAX_VALUE, i -> fight.advance());
        return this;
    }
    public BossStage run(int ticks) { for (int i = 0; i < ticks; i++) tick(); return this; }
    /** Its next attack, as soon as it has finished the present one. */
    public BossStage force(String attack) { fight.force(attack); return this; }
    /** Forces an attack and waits until it has begun. */
    public BossStage start(String attack) {
        double health = boss.health;
        // Again every tick: a fight may have plans of its own for the next attack. The waiting costs it nothing, or the heroes would kill it meanwhile.
        for (int i = 0; i < 600; i++) { fight.force(attack); tick(); boss.health = Math.max(boss.health, health); if (fight.current() != null && fight.current().id.equals(attack)) return this; }
        throw new AssertionError(attack + " never began");
    }
    /** Waits until the boss has nothing more to do. */
    public BossStage finish() { for (int i = 0; i < 600 && fight.current() != null; i++) tick(); return this; }
    /** Sets the health of the boss, 0 to 1. */
    public BossStage health(double share) { boss.health = boss.maxHealth * share; return this; }
    public double health() { return boss.health / boss.maxHealth; }
    public BossStage open(int ticks) { fight.open(ticks); return this; }
    /** Somebody strikes the boss for a share of its health. */
    public void strike(Hero by, double share) { blow(by, null, share); }
    public void strike(Hero by, Spot spot, double share) { blow(by, spot, share); }
    /** The last blow. The scene of the fall begins. */
    public BossStage kill() { boss.health = 0; fight.fallen(); return this; }
    public BossStage end() { fight.end(); return this; }
    public Hero hero() { return heroes.getFirst(); }
    public BossStage immortal() { heroes.forEach(Hero::immortal); return this; }
    /** Walls of the real room, as x1, z1, x2, z2 around the middle of the arena. */
    public BossStage wall(double x1, double z1, double x2, double z2) { arena.wall(x1, z1, x2, z2, 8); return this; }

    // ---- asking it

    public boolean isOpen() { return fight.isOpen(); }
    public boolean over() { return fight.state() == Fight.State.OVER; }
    public boolean fighting() { return fight.state() == Fight.State.FIGHT; }
    public int phase() { return fight.phase(); }
    public double taken() { return fight.taken(); }
    public List<Spot> spots() { return List.copyOf(fight.spots()); }
    public List<LivingEntity> adds() { return fight.adds(); }
    public Location at() { return fight.at(); }
    public double facing() { return Math.atan2(fight.facing().x(), fight.facing().z()); }
    public String attack() { return fight.current() == null ? "" : fight.current().id; }
    public String said() { return String.join("\n", arena.messages); }
    /** Everything that was said over a head. */
    public List<String> bubbles() { return cast.bubbles; }
    /** Creatures and effects that are still there apart from the heroes. */
    public List<String> leftovers() {
        List<String> left = new ArrayList<>();
        for (var fighter : arena.fighters) if (!(fighter.body instanceof Player) && !fighter.dead()) left.add(fighter.body.getType().name());
        if (arena.vfx.stats().active() > 0) left.add(arena.vfx.stats().active() + " effects");
        return left;
    }

    // ---- one tick

    private void tick() {
        for (Hero hero : heroes) play(hero);
        arena.tick(1);
        if (fight.state() != Fight.State.FIGHT) return;
        if (fight.taken() > 0 && !fight.isOpen()) active++;
        if (fight.isOpen() && !open) openings++;
        open = fight.isOpen();
        if (fight.current() != seen) { seen = fight.current(); if (seen != null) deeds.add(seen.id); }
        boolean fresh = false;
        for (Threat threat : fight.threats()) fresh |= known.add(threat);
        if (fresh && (calls.isEmpty() || arena.now() - calls.getLast() > 10)) calls.add(arena.now());
    }
    private void play(Hero hero) {
        var self = hero.fighter;
        if (self.dead() || hero.play == Play.STAND || fight.state() == Fight.State.OVER) { self.walk = new org.bukkit.util.Vector(); return; }
        boolean held = arena.hub.controls().held(self.body);
        if (fight.state() == Fight.State.FIGHT && --hero.rest <= 0 && !held) swing(hero);
        if (arena.now() % 2 == 0 || hero.wait > 0) think(hero);
        if (hero.wait > 0) hero.wait--;
        double dx = hero.goalX - self.at.getX(), dz = hero.goalZ - self.at.getZ(), far = Math.hypot(dx, dz);
        double step = held || hero.wait > 0 ? 0 : Math.min(WALK, far);
        self.walk = far < .02 ? new org.bukkit.util.Vector() : new org.bukkit.util.Vector(dx / far * step, 0, dz / far * step);
        Location to = boss.at;
        self.at.setYaw((float) Math.toDegrees(Math.atan2(-(to.getX() - self.at.getX()), to.getZ() - self.at.getZ())));
    }

    // ---- striking

    private Spot target() { return fight.spots().stream().filter(Spot::open).filter(spot -> spot.at().getY() < Arena.FLOOR + 3.2).findFirst().orElse(null); }
    private void swing(Hero hero) {
        Spot spot = target();
        Location to = spot != null ? spot.at() : boss.at;
        double wide = (spot != null ? spot.body : boss.body).getWidth() / 2;
        if (Math.hypot(to.getX() - hero.fighter.at.getX(), to.getZ() - hero.fighter.at.getZ()) - wide > REACH) return;
        hero.rest = BLOW;
        blow(hero, spot, BLOW / (ALONE * heroes.size()));
    }
    private void blow(Hero hero, Spot spot, double share) {
        double amount = boss.maxHealth * share * (spot == null ? fight.taken() : 1);
        if (amount <= 0 || fight.state() != Fight.State.FIGHT) return;
        if (spot == null) boss.health = Math.max(0, boss.health - amount);
        fight.struck(spot == null ? boss.body : spot.body, hero.player, amount);
        if (boss.health <= 0) fight.fallen();
    }

    // ---- walking out of everything

    private record Way(double x, double z, int pause, double cost) {}
    private void think(Hero hero) {
        long now = arena.now();
        var self = hero.fighter;
        double x = self.at.getX(), z = self.at.getZ(), speed = WALK * (1 - arena.hub.controls().slowed(self.body));
        List<Threat> seen = fight.threats().stream().filter(threat -> now - threat.shown >= REACTION && !threat.past(now)).toList();
        Spot spot = target();
        Location to = spot != null ? spot.at() : boss.at;
        double wide = (spot != null ? spot.body : boss.body).getWidth() / 2, dx = x - to.getX(), dz = z - to.getZ(), far = Math.max(.2, Math.hypot(dx, dz)), near = wide + 2;
        double turn = hero.side * .5, wx = to.getX() + (dx * Math.cos(turn * .02) - dz * Math.sin(turn * .02)) / far * near, wz = to.getZ() + (dz * Math.cos(turn * .02) + dx * Math.sin(turn * .02)) / far * near;
        Way best = way(seen, x, z, wx, wz, 0, speed, wx, wz, now);
        if (!seen.isEmpty()) {
            best = better(best, way(seen, x, z, x, z, 0, speed, wx, wz, now));
            best = better(best, way(seen, x, z, hero.goalX, hero.goalZ, hero.wait, speed, wx, wz, now));
            if (best.cost >= 50) for (int wait = 0; wait <= 30; wait += 10) for (int i = 0; i < 20; i++) for (double reach : new double[]{.7, 1.4, 2.2, 3.2, 4.6, 6.5, 9}) {
                double a = Math.PI * 2 * i / 20;
                best = better(best, way(seen, x, z, x + Math.sin(a) * reach, z + Math.cos(a) * reach, wait, speed, wx, wz, now));
            }
        }
        hero.goalX = best.x; hero.goalZ = best.z; hero.wait = best.pause;
    }
    private static Way better(Way a, Way b) { return b.cost < a.cost - 1e-6 ? b : a; }
    /** Being hit counts up to a hundred, less when it is far off and can still be avoided. Every block away from where one would like to be counts one. */
    private Way way(List<Threat> threats, double x, double z, double gx, double gz, int wait, double speed, double wx, double wz, long now) {
        double cost = Math.hypot(gx - wx, gz - wz) + wait * .03, far = Math.hypot(gx - x, gz - z);
        if (!free(x, z, gx, gz, far)) return new Way(gx, gz, wait, 1e6);
        for (Threat threat : threats) for (long tick = Math.max(now + 1, threat.from); tick <= Math.min(threat.to, now + 90); tick++) {
            double gone = Math.min(far, Math.max(0, tick - now - 1 - wait) * speed), share = far < 1e-6 ? 0 : gone / far, px = x + (gx - x) * share, pz = z + (gz - z) * share;
            if (threat.covers(px, pz, tick) || threat.covers(px + BODY, pz, tick) || threat.covers(px - BODY, pz, tick) || threat.covers(px, pz + BODY, tick) || threat.covers(px, pz - BODY, tick)) { cost += 100 - .4 * (tick - now); break; }
        }
        return new Way(gx, gz, wait, cost);
    }
    private boolean free(double x, double z, double gx, double gz, double far) {
        if (Math.hypot(gx, gz) > floor.radius() + .4) return false;
        if (arena.walls.isEmpty()) return true;
        for (double gone = 0; gone <= far + .01; gone += .4) {
            double share = far < 1e-6 ? 0 : Math.min(1, gone / far), px = x + (gx - x) * share, pz = z + (gz - z) * share;
            for (BoundingBox wall : arena.walls) if (px > wall.getMinX() - .34 && px < wall.getMaxX() + .34 && pz > wall.getMinZ() - .34 && pz < wall.getMaxZ() + .34) return false;
        }
        return true;
    }

    // ---- pictures

    /** Plays on and remembers every tick for {@link #picture}. */
    public BossStage film(int ticks) { arena.frames.clear(); arena.keepFrames = true; run(ticks); arena.keepFrames = false; return this; }
    /** Keeps only what was drawn around the boss, so that scenery far away does not make the pictures small. */
    public BossStage near(double radius, double height) {
        Location middle = boss.at;
        arena.frames.replaceAll(frame -> new VfxSheet.Frame(frame.age(), frame.bodies().stream().filter(part ->
                Math.hypot(part.at().x() - middle.getX(), part.at().z() - middle.getZ()) < radius && part.at().y() < Arena.FLOOR + height).toList(), frame.motes(),
                frame.figures().stream().filter(figure -> far(figure, middle) < radius).toList()));
        return this;
    }
    private static double far(VfxSheet.Figure figure, Location from) { return Math.hypot(figure.feet().x() - from.getX(), figure.feet().z() - from.getZ()); }
    /** Writes target/vfx-sheets/boss-&lt;id&gt;/&lt;name&gt;.png. Views: "", top, side, front, back; "eye" is what the first hero sees. Ticks count from the last {@link #film}. */
    public void picture(String name, String view, int... ticks) {
        if (view.equals("eye")) EyeSheet.write("boss-" + fight.boss.id(), name, arena.frames, hero().fighter.id, hero().fighter.at, boss == null ? new Location(null, 0, Arena.FLOOR, 0) : boss.at, arena.walls, ticks);
        else arena.picture("boss-" + fight.boss.id(), name, view, ticks);
    }
}
