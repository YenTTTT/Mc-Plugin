package com.customrpg.crown.quest.play;

import com.customrpg.crown.CrownTags;
import com.customrpg.crown.StoryStage;
import com.customrpg.managers.MobLeashManager;
import com.customrpg.mobs.combat.MonsterCombat;
import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import com.customrpg.vfx.VfxRuntime.Limits;
import com.customrpg.vfx.VfxRuntime.Mode;
import com.customrpg.vfx.VfxRuntime.Pose;
import com.destroystokyo.paper.entity.ai.MobGoals;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * A story stage with foes, blows and real pictures, so the scenes of the main quest can be played without a server. Foes
 * stand where they appear and hurt nobody by themselves; everything a scene does happens.
 */
public final class PlayStage {
    /** Somebody who knows how to play one kind of scene. Its class is called like the kind with Walk behind it. */
    public interface Walk {
        /** Does what this stage asks for, until the next one begins. */
        void play(PlayStage on, String stage);
    }
    public static Walk walk(String kind) {
        String name = "com.customrpg.crown.quest.play.kinds." + Character.toUpperCase(kind.charAt(0)) + kind.substring(1) + "Walk";
        try { var made = Class.forName(name).getDeclaredConstructor(); made.setAccessible(true); return (Walk) made.newInstance(); }
        catch (ReflectiveOperationException missing) { throw new AssertionError("Nobody knows how to play " + kind + ": " + name, missing); }
    }

    public final StoryStage stage;
    public final VfxSheet.Recorder recorder = new VfxSheet.Recorder();
    private final VfxRuntime pictures = new VfxRuntime(recorder, Limits.defaults(), () -> 0);
    static {
        // Faces are made by the server. Here nobody looks at them.
        try (var made = mockStatic(io.papermc.paper.datacomponent.item.ResolvableProfile.class, RETURNS_DEEP_STUBS)) { Faces.of(0); }
    }
    private final Map<LivingEntity, String> kinds = new HashMap<>();
    /** The levels at which the foes were called. */
    public final Map<LivingEntity, Integer> levels = new HashMap<>();
    /** Foes that were set on somebody. */
    public final Set<LivingEntity> hunting = new HashSet<>();
    private final Map<UUID, String> drawn = new LinkedHashMap<>();
    /** The one who plays. Set it before anything else. */
    public StoryStage.Hero hero;
    public VfxSheet.Frame frame;
    /** How many models the engine refused because a scene wanted too many. */
    public int refused;
    /** No room for monsters anywhere. */
    public boolean crowded;

    /** A new world with somebody in it. */
    public static PlayStage open(Path home) {
        var made = new PlayStage(new StoryStage(home));
        made.stage.start();
        made.hero = made.stage.join("阿拾");
        made.hero.race = "human";
        made.tick(100);
        return made;
    }
    /** Call it before the stage starts. */
    public PlayStage(StoryStage stage) {
        this.stage = stage;
        var plugin = stage.plugin;
        var mobs = plugin.getMobManager();
        when(mobs.kinds()).thenReturn(mock(com.customrpg.mobs.MobKinds.class, withSettings().stubOnly()));
        when(mobs.isPatient(any())).thenAnswer(call -> "straw_dummy".equals(kinds.get(call.<Entity>getArgument(0))));
        when(mobs.findSafeSpawnLocationExact(any(Location.class))).thenAnswer(call -> crowded ? null : call.getArgument(0));
        when(mobs.spawnReservedMob(anyString(), any(), anyInt(), any())).thenAnswer(call -> {
            // Bosses stay away: their fights have a stage of their own.
            if (call.<String>getArgument(0).startsWith("boss_")) return null;
            Zombie made = stage.world.spawn(call.<Location>getArgument(1), Zombie.class, call.<Consumer<Zombie>>getArgument(3)::accept);
            kinds.put(made, call.getArgument(0));
            levels.put(made, call.getArgument(2));
            doAnswer(set -> hunting.add(made)).when(made).setTarget(any(Player.class));
            return made;
        });
        when(plugin.getMobLeashManager()).thenReturn(mock(MobLeashManager.class, withSettings().stubOnly()));
        when(stage.server.getMobGoals()).thenReturn(mock(MobGoals.class, withSettings().stubOnly()));
        var hub = plugin.getTalentRuntimes();
        var ground = hub.targeting();
        when(ground.ground(any())).thenAnswer(call -> call.<Location>getArgument(0).clone());
        when(ground.reach(any(), any(), anyDouble())).thenAnswer(call -> call.getArgument(2));
        when(hub.controls()).thenReturn(mock(Controls.class, withSettings().stubOnly()));
        when(hub.stealth()).thenReturn(mock(Stealth.class, withSettings().stubOnly()));
        var effects = effects();
        when(plugin.getVfxService()).thenReturn(effects);
        var combat = new MonsterCombat(plugin, () -> effects, mob -> 10);
        when(plugin.getMonsterCombat()).thenReturn(combat);
        combat.start();
        stage.server.getPluginManager().registerEvents(combat, plugin);
        stage.server.getScheduler().runTaskTimer(plugin, this::draw, 1, 1);
    }
    private BukkitVfxService effects() {
        var made = mock(BukkitVfxService.class, withSettings().stubOnly());
        when(made.show(any(UUID.class), anyString(), any(), any(), any(), anyInt(), anyInt())).thenAnswer(call -> {
            Location at = call.getArgument(2);
            Vector direction = call.getArgument(3);
            V facing = VisualStage.v(direction);
            stage.shown.add(call.getArgument(1));
            UUID shown = pictures.play(call.getArgument(1), new Pose(call.getArgument(0), at.getWorld().getUID(), VisualStage.v(at), facing, Math.atan2(-facing.x(), facing.z()), null, true),
                    Mode.COMBAT, call.getArgument(4), stage.shown.size(), false, call.<Integer>getArgument(5), call.<Integer>getArgument(6));
            assertNotNull(shown, "The engine refuses " + call.getArgument(1));
            drawn.put(shown, call.getArgument(1));
            return shown;
        });
        when(made.showing(any())).thenAnswer(call -> pictures.active(call.getArgument(0)));
        doAnswer(call -> { pictures.cancelInstance(call.getArgument(0)); return null; }).when(made).cancelInstance(any());
        doAnswer(call -> { pictures.cancel(call.<UUID>getArgument(0), Mode.COMBAT); return null; }).when(made).cancel(any(UUID.class));
        return made;
    }

    // ---- time and people

    public void tick(int times) { stage.tick(times); }
    private void draw() {
        pictures.tick();
        refused += pictures.stats().rejectedModels();
        List<VfxSheet.Figure> figures = new ArrayList<>();
        for (var body : stage.heroes) if (body.online && !body.removed) figures.add(figure(body, 0x4F7FB8));
        for (var body : stage.things) if (!body.removed && LivingEntity.class.isAssignableFrom(body.type) && !Boolean.TRUE.equals(body.memory.get("Invisible"))) figures.add(figure(body, CrownTags.owner(body.entity).equals(Play.OWNER) ? 0xA8505A : 0xB8A878));
        frame = recorder.capture(figures);
    }
    private static VfxSheet.Figure figure(StoryStage.Body body, int rgb) { return new VfxSheet.Figure(VisualStage.v(body.at), .6, 1.9, Math.toRadians(-body.at.getYaw()), Math.toRadians(body.at.getPitch()), rgb); }
    public void seconds(int times) { tick(times * 20); }
    public Location at(double x, double y, double z) { return new Location(stage.world, x, y, z); }
    public void go(double x, double y, double z) { hero.walk(at(x, y, z)); }
    /** Puts somebody before a scene: the step has begun, and whoever has to be talked to first has been. */
    public PlayPlan before(StoryStage.Hero who, int step) {
        stage.crown.quests().set(who.player, step);
        var plan = stage.crown.plays().book().of(step);
        assertNotNull(plan, "Step " + step + " has no scene: " + stage.warnings);
        if (stage.crown.quests().step(who.player).goal() == com.customrpg.crown.CrownData.Goal.TALK) who.talkTo(stage.crown.quests().step(who.player).npc());
        assertSame(plan, stage.crown.plays().due(who.player), "Nothing to play for " + who.name);
        who.walk(plan.stages().get(stage(who, plan)).start());
        return plan;
    }
    private int stage(StoryStage.Hero who, PlayPlan plan) { return (int) who.log().number("play." + plan.step()); }

    // ---- the scene

    /** The scene in which the hero is, or null. */
    public Play play() {
        var plan = stage.crown.plays().due(hero.player);
        return plan == null ? null : stage.crown.plays().running(plan.step());
    }
    public String now() { return play() == null || play().over() ? "" : play().stage().id; }
    /** Foes that are still there. */
    public List<LivingEntity> foes() { return play() == null ? List.of() : play().foes().stream().filter(foe -> !stage.of(foe).removed).toList(); }
    public List<LivingEntity> foes(String kind) { return foes().stream().filter(foe -> kind.equals(kinds.get(foe))).toList(); }
    public String kind(LivingEntity foe) { return kinds.get(foe); }
    /** Somebody has to be there now, unless there is no room for anybody. */
    public void meets(String whom) { if (!crowded) assertFalse(foes().isEmpty(), "Nobody there: " + whom); }
    /** One foe falls to the hero. */
    public void slay(LivingEntity foe) {
        assertTrue(play().foes().contains(foe), "Not a foe of this scene");
        stage.of(foe).memory.put("dead", true);
        stage.call(new MobSlainEvent(foe, kinds.get(foe), "NORMAL", 1, hero.player, List.of(hero.player), List.of(hero.player)));
        stage.of(foe).removed = true;
    }
    public void slayAll() { foes().forEach(this::slay); }
    /** Slays whatever comes until this stage is over, for at most so many seconds. */
    public void fight(String here, int seconds) {
        for (int i = 0; i < seconds && now().equals(here); i++) { slayAll(); if (now().equals(here)) seconds(1); }
        assertNotEquals(here, now(), "Still at " + here + " after " + seconds + " seconds, foes " + foes().size());
    }
    /** One blow with a weapon or a skill against a foe, without killing it. */
    public void hurt(LivingEntity foe, boolean skill) { play().struck(hero.player, foe, 1, skill); }
    private List<Scope.Box> boxes(String name) {
        List<Scope.Box> found = new ArrayList<>();
        if (play() != null) for (Scope home : List.of(play(), play().stage())) for (var box : home.boxes()) if (box.name().equals(name) && box.body().isValid()) found.add(box);
        found.sort(Comparator.comparingInt(Scope.Box::number));
        return found;
    }
    /** Numbers of the things of this name that can be touched. */
    public List<Integer> things(String name) { return boxes(name).stream().map(Scope.Box::number).toList(); }
    /** Goes there and touches it. */
    public void touch(String name, int number) {
        var box = boxes(name).stream().filter(b -> b.number() == number).findFirst().orElseThrow(() -> new AssertionError("Nothing called " + name + " " + number + " in " + now()));
        Location at = box.at();
        hero.walk(at.clone().add(.8, 0, .8));
        tick(2);
        hero.touch(stage.of(box.body()));
        tick(2);
    }
    /** Breaks everything that can be broken right now. @return how many */
    public int smash() {
        int count = 0;
        if (play() != null) for (Scope home : List.of(play(), play().stage())) for (Target target : home.targets()) if (!target.body.isInvulnerable()) { play().struck(hero.player, target.body, 1e9, true); count++; }
        return count;
    }
    /** The hero uses a skill. */
    public void use(Play.Use use) { play().used(hero.player, use); }
    public void sneak() { stage.call(new org.bukkit.event.player.PlayerToggleSneakEvent(hero.player, true)); }

    /** Plays this scene from where the hero is to its end. */
    public void through(PlayPlan plan) {
        Walk walk = walk(plan.kind());
        tick(24);
        // Others may have come further before the hero arrived.
        for (int i = play() == null ? stage(hero, plan) : play().number(); i < plan.stages().size(); i++) {
            String id = plan.stages().get(i).id();
            assertEquals(id, now(), "step " + plan.step());
            walk.play(this, id);
            assertNotEquals(id, now(), "step " + plan.step() + ": " + id + " does not end");
        }
    }
    /** Everything a scene has put into the world and not taken away again. */
    public List<String> left() {
        List<String> left = new ArrayList<>();
        for (var body : stage.things) if (!body.removed && CrownTags.owner(body.entity).equals(Play.OWNER)) left.add(body.type.getSimpleName() + " " + body.text());
        drawn.forEach((id, name) -> { if (name.startsWith("play_") && pictures.active(id)) left.add("picture " + name); });
        return left;
    }
    /** Nothing broke, nothing was spelled wrong, and nothing asked for more than the engine gives. */
    public void clean() {
        // The next step is often a boss, who does not come to this stage and is reported.
        assertEquals(List.of(), stage.warnings.stream().filter(line -> !line.contains("首領") && !line.contains("叫不醒")).toList());
        assertEquals(List.of(), recorder.failures);
        assertEquals(Set.of(), recorder.unknown);
        assertEquals(0, refused, "models refused");
    }

    // ---- photos

    /** A picture of what somebody would see from there, if photos of this scene are wanted: -Dplays.photos=knocking or all. */
    public void photo(String name, double x, double y, double z, double toX, double toY, double toZ) {
        var plan = play() == null ? stage.crown.plays().book().of(hero.log().step() - 1) : play().plan();
        String wanted = System.getProperty("plays.photos", "");
        if (plan == null || !wanted.equals("all") && !List.of(wanted.split(",")).contains(plan.kind())) return;
        Backdrop.photo(plan, name, frame, stage, new V(x, y, z), new V(toX, toY, toZ));
    }
}
