package com.customrpg.crown.quest.play;

import com.customrpg.CustomRPG;
import com.customrpg.balance.InitialBalanceModel;
import com.customrpg.crown.*;
import com.customrpg.crown.npc.Person;
import com.customrpg.gui.ActionBar;
import com.customrpg.mobs.combat.*;
import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.vfx.VfxRuntime.Effect;
import com.customrpg.vfx.VisualStage;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

/**
 * One scene of the main quest that is played instead of told. It knows who takes part, which stage has been reached and
 * everything that was put into the world for it. A new scene is a class that extends this one, a line in {@link PlayKinds}
 * and a block in crown/plays.yml.
 *
 * Everybody who is at the place plays together; it counts for those whose main quest is at this step. When all of them are
 * gone it is cleared away, and whoever comes next begins with the stage they had reached. Nothing it does touches a block.
 */
public abstract class Play extends Scope {
    /** What a scene gets when it is born. */
    public record Setting(CustomRPG plugin, CrownModule crown, PlayPlan plan, RandomGenerator dice) {}
    /** Where a skill comes from. */
    public enum Use { TALENT, RACE, ART }
    /** How far something has come, drawn as a row of squares in the panel. */
    public record Tally(int done, int all) {}

    static final String OWNER = "play", GUEST = "play_";
    /** Seconds until a scene without players is cleared away, seconds without progress until the next hint, and ticks the last picture stays. */
    private static final int EMPTY = 10, STUCK = 45, EPILOGUE = 100;
    /** What every further player adds to the number of foes and to the strength of things. */
    private static final double FURTHER = .35;
    private static final double STRAY = 12;
    private static final int CROWD = 8, NOBODY = 40;
    /** What every fall takes from the strength of foes and blows. */
    private static final double EASIER = .12;

    protected final CustomRPG plugin;
    protected final CrownModule crown;
    protected final PlayPlan plan;
    protected final World world;
    protected final RandomGenerator dice;
    private final Plays plays;
    private List<Stage> stages;
    private Stage stage;
    private int number;
    private final Map<LivingEntity, Location> foes = new LinkedHashMap<>();
    /** Foes the scene moves itself. */
    private final Set<LivingEntity> led = new HashSet<>();
    private final Set<String> guests = new HashSet<>();
    private final BossBar meter = BossBar.bossBar(Component.empty(), 0, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
    private final Set<Player> watchers = new HashSet<>();
    private boolean measuring, over;
    private int empty, stuck, hint, epilogue;
    private LivingEntity hand;
    private final Map<Player, Pack> loads = new HashMap<>();

    protected Play(Setting setting) {
        plugin = setting.plugin; crown = setting.crown; plan = setting.plan; dice = setting.dice;
        world = crown.world().world();
        plays = crown.plays();
    }
    @Override final Play play() { return this; }

    // ---- what a kind of scene decides

    /** Its stages in the order in which they are played. Nothing may be put into the world yet. */
    protected abstract List<Stage> stages();
    /** Before the first stage of this run, whichever that is: things that stand there all the time. */
    protected void open() {}

    /** One part of a scene with a goal of its own. What it puts into the world is gone when the next one begins. */
    protected abstract class Stage extends Scope {
        final String id;
        private Tally tally;
        /** @param id its name in crown/plays.yml */
        protected Stage(String id) { this.id = id; }
        @Override final Play play() { return Play.this; }

        protected abstract void begin();
        /** Every other tick. */
        protected void tick() {}
        /** Somebody clicked a box or struck it. */
        protected void touch(Player who, Box box) {}
        /** A foe of this scene has been slain. */
        protected void slain(LivingEntity foe, List<Player> by) {}
        /** No foe is left. */
        protected void cleared() {}
        /** Somebody speaks to a guest of this scene, by its short id, or to a character who always stands there. @return true when that is answered here */
        protected boolean meet(Player who, String npc) { return false; }
        /** Somebody bows down. */
        protected void bow(Player who) {}
        /** Somebody hurt a foe of this scene. @param skill with a talent, a race skill or the art of a weapon, not with a plain blow */
        protected void hurt(Player who, LivingEntity foe, boolean skill) {}
        /** Somebody with a load on the back has left or fallen. The load is gone. */
        protected void lost(Player who) {}
        /** Somebody used a skill, whether it hit anything or not. */
        protected void used(Player who, Use use) {}
        /** Where the compass leads. Null for the nearest foe, or the start of the stage when there is none. */
        protected Location goal(Player who) { return null; }
        /** While the goal runs about, no mark is drawn at it. */
        protected boolean moving() { return false; }

        /** Shown in the panel. Every step forward also keeps the hints away. */
        protected final void tally(int done, int all) {
            Tally before = tally;
            tally = new Tally(done, all);
            if (tally.equals(before)) return;
            progress();
            people().forEach(player -> crown.quests().guide().refresh(player));
        }
        protected final int done() { return tally == null ? 0 : tally.done; }
        protected final int all() { return tally == null ? 0 : tally.all; }
    }

    // ---- who is there

    /** Everybody at the place, whatever they came for. */
    protected final List<Player> people() { return world.getPlayers().stream().filter(this::here).toList(); }
    final boolean here(Player player) {
        Location at = player.getLocation();
        return player.isOnline() && !player.isDead() && player.getGameMode() != GameMode.SPECTATOR && plan.area().contains(at.getX(), at.getY(), at.getZ());
    }
    /** Those for whom it counts. */
    protected final List<Player> heroes() { return people().stream().filter(player -> plays.due(player) == plan).toList(); }
    protected final Player nearest(Location at) { return people().stream().min(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(at))).orElse(null); }
    /** 1 for somebody alone, and more for every other player. */
    protected final double more() { return 1 + FURTHER * (Math.clamp(people().size(), 1, CROWD) - 1); }
    /** A number of something, more of it for more people. */
    protected final int more(int one) { return (int) Math.round(one * more()); }

    // ---- going on

    /** The stage is done. */
    protected final void next() { if (!over) enter(number + 1); }
    private void enter(int next) {
        if (stage != null) stage.close();
        unmeter();
        if (next >= stages.size()) { finish(); return; }
        number = next;
        stage = stages.get(number);
        progress();
        hint = 0;
        plays.reached(this, number);
        var told = plan.stages().get(number);
        for (Player player : people()) {
            int read = crown.quests().narrator().tell(player, told.tell(), 0);
            crown.quests().narrator().later(player, read, () -> { if (!over && stage.id.equals(told.id())) player.sendMessage(Component.text("　" + told.goal(), NamedTextColor.WHITE)); });
            crown.quests().guide().refresh(player);
        }
        stage.begin();
    }
    /** Only this player is through. Everybody else goes on. */
    protected final void pass(Player player) { if (!over) plays.passed(player, plan); }
    /** Everybody has done it. The last picture stays for a moment. */
    private void finish() {
        over = true;
        scatter();
        for (Player player : heroes()) plays.passed(player, plan);
    }
    /** Something happened that brings people closer to the goal. */
    protected final void progress() { stuck = 0; }

    // ---- the life of it, driven by the service

    final void start(int from) {
        stages = stages();
        if (plays.falls(heroes()) > 0) heroes().forEach(player -> say(player, "裡面的也打累了。這次會好打一點。"));
        open();
        enter(Math.clamp(from, 0, stages.size() - 1));
    }
    /** For admins: the present stage counts as done. */
    final void skip() { scatter(); next(); }
    final Stage stage() { return stage; }
    final PlayPlan plan() { return plan; }
    final int number() { return number; }
    final boolean over() { return over; }
    final Tally tally() { return over ? null : stage.tally; }
    final Location goal(Player player) {
        if (over) return null;
        Location goal = stage.goal(player);
        if (goal != null) return goal;
        Location here = player.getLocation();
        return foes.keySet().stream().filter(LivingEntity::isValid).map(Entity::getLocation).min(Comparator.comparingDouble(here::distanceSquared))
                .orElseGet(() -> plan.stages().get(number).start().in(world));
    }
    /** False while the compass follows somebody who runs about. */
    final boolean marked(Player player) { return !over && !stage.moving() && (stage.goal(player) != null || foes.isEmpty()); }
    final void tick() {
        pass();
        loads.values().forEach(Pack::follow);
        if (over) return;
        Stage now = stage;
        now.pass();
        if (!over && stage == now) now.tick();
    }
    /** @return false when it is time to clear everything away */
    final boolean second() {
        watch();
        if (over) return ++epilogue * 20 < EPILOGUE;
        refresh();
        stage.refresh();
        empty = heroes().isEmpty() ? empty + 1 : 0;
        if (empty >= EMPTY) return false;
        for (Player player : List.copyOf(loads.keySet())) if (!here(player)) { unload(player); stage.lost(player); }
        herd();
        var hints = plan.stages().get(number).hints();
        if (!hints.isEmpty() && empty == 0 && ++stuck >= STUCK) {
            stuck = 0;
            String line = hints.get(hint++ % hints.size());
            for (Player player : heroes()) crown.quests().narrator().tell(player, List.of(line), 0);
        }
        return true;
    }
    @Override final void close() {
        if (closed()) return;
        over = true;
        if (stage != null) stage.close();
        foes.keySet().stream().filter(foe -> foe.isValid() && !foe.isDead()).forEach(Entity::remove);
        foes.clear();
        guests.forEach(crown.npcs()::dismiss);
        unmeter();
        if (hand != null) hand.remove();
        List.copyOf(loads.keySet()).forEach(this::unload);
        super.close();
    }

    // ---- what people do, handed on by the service

    final boolean owns(Entity entity) { return boxed(entity) != null; }
    private Box boxed(Entity entity) { Box own = box(entity); return own != null || stage == null ? own : stage.box(entity); }
    final void touched(Player player, Entity entity) { Box box = boxed(entity); if (box != null && !over && here(player)) stage.touch(player, box); }
    final boolean spoken(Player player, String npc) { return !over && here(player) && stage.meet(player, guests.contains(npc) ? npc.substring(GUEST.length()) : npc); }
    final boolean hosts(String npc) { return !over && guests.contains(npc); }
    final void used(Player player, Use use) { if (!over && here(player)) stage.used(player, use); }
    final void bowed(Player player) { if (!over && here(player)) stage.bow(player); }
    final void struck(Player player, LivingEntity body, double damage, boolean skill) {
        if (over) return;
        if (foes.containsKey(body)) { stage.hurt(player, body, skill); return; }
        Scope home = target(body) != null ? this : stage;
        Target target = home.target(body);
        if (target == null) return;
        progress();
        home.struck(target, player, damage);
    }
    final void slain(MobSlainEvent event) {
        if (foes.remove(event.mob()) == null || over) return;
        progress();
        stage.slain(event.mob(), event.credited());
        if (foes.isEmpty() && !over) stage.cleared();
    }

    // ---- foes

    /** 1, or less for those who have fallen here before. The main quest is a way everybody has to go. */
    private double ease() { return 1 - EASIER * plays.falls(heroes()); }
    private int eased(double level) { return Math.max(1, (int) Math.round(level * ease())); }
    protected final int level() { return eased(dice.nextInt(plan.levels().min(), plan.levels().max() + 1)); }
    double monsterHealth() { return InitialBalanceModel.mobHealth(eased((plan.levels().min() + plan.levels().max()) / 2.0), InitialBalanceModel.Role.NORMAL, 1); }
    /** One foe at this place or right beside it. Null when there is no room for it anywhere near. */
    protected final Mob foe(String kind, Location at) {
        Location spot = room(at);
        var made = spot == null ? null : plugin.getMobManager().spawnReservedMob(kind, spot, level(), body -> {
            own(body);
            var step = crown.data().step(plan.step());
            if (!step.area().isEmpty()) CrownTags.area(body, step.area());
            plugin.getMobLeashManager().recordHome(body, spot, plan.area().radius() * 2);
        });
        if (!(made instanceof Mob mob)) return null;
        foes.put(mob, spot);
        mob.setRemoveWhenFarAway(false);
        rouse(mob, spot);
        return mob;
    }
    /** Goes for whoever is nearest, unless it is one that waits to be struck. */
    private void rouse(Mob foe, Location at) { if (!plugin.getMobManager().isPatient(foe)) foe.setTarget(nearest(at)); }
    /** A group from the file, spread over some places. More people meet more of them. One that finds no room at all counts as beaten a moment later. */
    protected final List<Mob> wave(String name, Location... from) {
        var kinds = plan.foes().getOrDefault(name, List.of());
        if (kinds.isEmpty()) missing("foes." + name);
        List<Mob> made = new ArrayList<>();
        for (int i = 0; i < more(kinds.size()); i++) {
            Mob foe = foe(kinds.get(i % kinds.size()), from[i % from.length]);
            if (foe != null) made.add(foe);
        }
        if (made.isEmpty()) stage.after(NOBODY, () -> { if (foes.isEmpty() && !over) stage.cleared(); });
        return made;
    }
    /** Takes the will of a foe away. From now on the scene says where it goes, and it attacks nobody. */
    protected final void lead(Mob foe) {
        led.add(foe);
        foe.setTarget(null);
        plugin.getServer().getMobGoals().removeAllGoals(foe);
        // Piglins think with a brain instead of goals; only an unaware one obeys.
        if (foe instanceof PiglinAbstract) foe.setAware(false);
    }
    /** Leaves only a part of its health. */
    protected static void weaken(LivingEntity body, double part) {
        var whole = body.getAttribute(Attribute.MAX_HEALTH);
        if (whole != null) body.setHealth(Math.max(1, whole.getValue() * part));
    }
    protected final Collection<LivingEntity> foes() { return Collections.unmodifiableCollection(foes.keySet()); }
    /** Whoever is left runs away in a puff of smoke. */
    protected final void scatter() { for (LivingEntity foe : List.copyOf(foes.keySet())) vanish(foe); }
    protected final void vanish(LivingEntity foe) {
        if (foes.remove(foe) == null || !foe.isValid()) return;
        world.spawnParticle(Particle.POOF, foe.getLocation().add(0, 1, 0), 10, .3, .6, .3, .02);
        foe.remove();
    }
    /** Foes that disappeared some other way count as beaten, and whoever ran off comes back. */
    private void herd() {
        boolean lost = foes.keySet().removeIf(foe -> !foe.isValid());
        var ground = plan.area();
        foes.forEach((foe, home) -> {
            Location at = foe.getLocation();
            if (ground.distance(at.getX(), at.getZ()) > ground.radius() + STRAY || at.getY() < ground.minY() - STRAY) foe.teleport(home);
            else if (foe instanceof Mob mob && !led.contains(foe) && mob.getTarget() == null) rouse(mob, at);
        });
        if (lost && foes.isEmpty() && !over) stage.cleared();
    }
    /** A place to stand here or right beside it, or null. */
    protected final Location room(Location at) {
        for (int ring = 0; ring <= 3; ring++) for (int i = 0; i < Math.max(1, ring * 8); i++) {
            double turn = Math.PI * 2 * i / Math.max(1, ring * 8);
            for (int up : new int[]{0, 1, -1, 2, -2}) {
                Location spot = plugin.getMobManager().findSafeSpawnLocationExact(at.clone().add(Math.round(Math.sin(turn) * ring), up, Math.round(Math.cos(turn) * ring)));
                if (spot != null) return spot;
            }
        }
        return null;
    }

    // ---- blows that come from the place itself

    /**
     * Announces a blow on the ground and lets it land after so many ticks.
     * @param k    how many ordinary hits of a monster of this place it is worth
     * @param also what else happens to everybody it strikes
     */
    protected final void blow(Shape shape, int ticks, double k, Theme theme, Consumer<Player> also) {
        plugin.getMonsterCombat().warn(owner, world, shape, ticks, theme, Danger.Tone.HARM);
        after(ticks, () -> { for (Player player : plugin.getMonsterCombat().standing(world, shape)) { strike(player, shape.at().x(), shape.at().z(), k); also.accept(player); } });
    }
    /** Shows where one is safe from a blow that is announced at the same time. */
    protected final void shelter(Shape shape, int ticks, Theme theme) { plugin.getMonsterCombat().warn(owner, world, shape, ticks, theme, Danger.Tone.SAFE); }
    /**
     * Announces a lane and then sends something along it. It strikes everybody it runs over once.
     * @param ticks until it starts
     * @param speed blocks per tick; the picture that belongs to it is up to the scene
     */
    protected final void roll(Shape.Lane lane, int ticks, double speed, double k, Theme theme, Consumer<Player> also) {
        plugin.getMonsterCombat().warn(owner, world, lane, ticks, theme, Danger.Tone.HARM);
        Set<Player> struck = new HashSet<>();
        for (int t = 0; t * speed < lane.length(); t += 2) {
            var piece = new Shape.Lane(lane.at().add(lane.direction().mul(t * speed)), lane.direction(), Math.max(1, speed * 2), lane.width());
            after(ticks + t, () -> { for (Player player : plugin.getMonsterCombat().standing(world, piece)) if (struck.add(player)) { strike(player, piece.at().x(), piece.at().z(), k); also.accept(player); } });
        }
    }
    /** One blow against somebody, as if it came from a point. */
    protected final void strike(Player player, double x, double z, double k) {
        Location below = new Location(world, x, world.getMinHeight() + 2, z);
        if (hand == null || !hand.isValid()) hand = Bodies.hand(below, OWNER); else hand.teleport(below);
        plugin.getMonsterCombat().strike(hand, player, k * ease());
    }

    // ---- loads

    /** Puts something on the back of somebody. It is lost with whoever leaves the scene. @return false when they carry something already */
    protected final boolean load(Player player, String item, double size) {
        if (loads.containsKey(player)) return false;
        loads.put(player, new Pack(player, plugin.getItemRefs().create("vanilla:" + item, 1), size, OWNER));
        sound(player.getLocation(), "item.armor.equip_leather", 1, .8);
        return true;
    }
    protected final boolean carries(Player player) { return loads.containsKey(player); }
    protected final boolean unload(Player player) { Pack pack = loads.remove(player); if (pack != null) pack.remove(); return pack != null; }

    // ---- words

    /** All lines of this name, one after the other. */
    protected final List<String> lines(String key) {
        var lines = plan.texts().getOrDefault(key, List.of());
        if (lines.isEmpty()) { missing("texts." + key); return List.of("……"); }
        return lines;
    }
    /** One of the lines of this name, with {0}, {1}… filled in. */
    protected final String text(String key, Object... values) {
        var lines = lines(key);
        String line = lines.get(dice.nextInt(lines.size()));
        for (int i = 0; i < values.length; i++) line = line.replace("{" + i + "}", String.valueOf(values[i]));
        return line;
    }
    private void missing(String key) { plays.complain("plays.yml 的 steps." + plan.step() + " 少了 " + key); }
    /** Tells everybody what happens. */
    protected final void say(String key, Object... values) { String line = text(key, values); people().forEach(player -> say(player, line)); }
    protected final void say(Player player, String line) { player.sendMessage(Component.text("　" + line, NamedTextColor.GRAY, TextDecoration.ITALIC)); }
    /** Somebody in the scene speaks. */
    protected final void voice(String name, String key, Object... values) {
        Component line = Component.text(name + "　", TextColor.color(0xE8B84B)).append(Component.text(text(key, values), NamedTextColor.WHITE));
        people().forEach(player -> player.sendMessage(line));
    }
    /** A short word above the hotbar. */
    protected final void hint(Player player, String key, Object... values) { ActionBar.say(player, Component.text(text(key, values), NamedTextColor.WHITE)); }
    protected final void hint(String key, Object... values) { Component line = Component.text(text(key, values), NamedTextColor.WHITE); people().forEach(player -> ActionBar.say(player, line)); }
    /** Big letters in the middle of the screen. */
    protected final void title(String key, int color, Object... values) {
        String line = text(key, values);
        people().forEach(player -> com.customrpg.crown.quest.Narrator.title(player, Component.empty(), Component.text(line, TextColor.color(color)), 30));
    }
    /** A bar on top of the screen, for whatever fills or runs out. */
    protected final void meter(String key, double value, BossBar.Color color, Object... values) {
        meter.name(Component.text(text(key, values), NamedTextColor.WHITE));
        meter.progress((float) Math.clamp(value, 0, 1));
        meter.color(color);
        measuring = true;
        watch();
    }
    protected final void unmeter() { measuring = false; watch(); }
    private void watch() {
        var now = measuring && !over ? people() : List.<Player>of();
        watchers.removeIf(player -> { if (now.contains(player)) return false; player.hideBossBar(meter); return true; });
        for (Player player : now) if (watchers.add(player)) player.showBossBar(meter);
    }
    /** Who leaves the game takes nothing along that would hold on to them. */
    final void forget(Player player) { watchers.remove(player); if (unload(player) && !over) stage.lost(player); }

    /**
     * Brings somebody along whose looks stand under people in the file; they leave with the scene. Whoever clicks them ends up
     * in {@link Stage#meet}. @return the id for say and ask of crown.npcs()
     */
    protected final String guest(String id, String name, Location at) {
        String key = GUEST + id;
        var looks = plan.people() == null ? null : plan.people().getConfigurationSection(id);
        if (looks == null) missing("people." + id);
        crown.npcs().add(key, name, at, looks == null ? Person.STRANGER : crown.npcs().people().read(looks));
        guests.add(key);
        return key;
    }
    protected final void dismiss(String guest) { guests.remove(guest); crown.npcs().dismiss(guest); }

    // ---- sounds and pictures

    protected final Location at(double x, double y, double z) { return new Location(world, x, y, z); }
    protected final void sound(Location at, String sound, double volume, double pitch) { for (Player player : people()) player.playSound(at, sound, (float) volume, (float) Math.clamp(pitch, .5, 2)); }
    /** A picture that runs once. The next stage does not cut it off, only the end of the scene does. */
    protected final void flash(String id, Location at, Vector direction, Effect effect) { plugin.getVfxService().show(owner, "play_" + id, at, direction, effect, 0, VisualStage.SKILL); }
    protected final void flash(String id, Location at, Effect effect) { flash(id, at, new Vector(0, 0, 1), effect); }
}
