package com.customrpg.races;

import com.customrpg.gui.TalentLore;
import com.customrpg.managers.*;
import com.customrpg.talents.*;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.utils.SkillDamageGuard;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.entity.*;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.io.File;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** The twelve bundled racial skills, really used in the arena. One ordinary hit of the hero is worth 10 here. */
class RaceSeriesTest {
    static final Map<String, Talent> SKILLS = new LinkedHashMap<>();
    static {
        var races = YamlConfiguration.loadConfiguration(new File("src/main/resources/config/races.yml")).getConfigurationSection("races");
        for (String id : races.getKeys(false)) SKILLS.put(id, TalentCatalog.skill(id, races.getConfigurationSection(id + ".skill")));
    }
    static Stream<String> races() { return SKILLS.keySet().stream(); }

    final Arena arena = Arena.of(TalentBranch.FIRE);
    final AtomicLong clock = new AtomicLong(1_000_000);
    final RaceManager races = mock(RaceManager.class);
    final ManaManager mana = mock(ManaManager.class);
    final WorldZoneManager zones = mock(WorldZoneManager.class);
    RacialSkillManager skills;

    @BeforeEach void setup() {
        when(arena.plugin.getRaceManager()).thenReturn(races); when(arena.plugin.getManaManager()).thenReturn(mana); when(arena.plugin.getWorldZoneManager()).thenReturn(zones);
        when(mana.hasMana(any(), anyDouble())).thenReturn(true);
        skills = new RacialSkillManager(arena.plugin, clock::get);
        when(arena.plugin.getRacialSkillManager()).thenReturn(skills);
    }
    void race(String id) { var race = new RaceData.Builder(id).skill(SKILLS.get(id)).build(); when(races.getPlayerRaceData(arena.player)).thenReturn(race); }
    void use(String id) { race(id); clock.addAndGet(600_000); assertTrue(skills.cast(arena.player), () -> id + " " + arena.messages); }
    static double value(String race, String key) { return SKILLS.get(race).value(key, 1); }

    static EntityDamageByEntityEvent attack(Entity from, Fighter to, double damage) {
        var event = mock(EntityDamageByEntityEvent.class); double[] amount = {damage}; boolean[] cancelled = {false};
        when(event.getDamager()).thenReturn(from); when(event.getEntity()).thenReturn(to.body); when(event.getDamage()).thenAnswer(i -> amount[0]); when(event.isCancelled()).thenAnswer(i -> cancelled[0]);
        doAnswer(i -> { amount[0] = i.getArgument(0); return null; }).when(event).setDamage(anyDouble()); doAnswer(i -> { cancelled[0] = i.getArgument(0); return null; }).when(event).setCancelled(anyBoolean());
        return event;
    }
    /** What an ordinary melee hit of 10 becomes; it also lands. */
    double swing(Fighter target) {
        var event = attack(arena.player, target, 10); skills.onDamage(event);
        arena.basic(target); arena.tick(1);
        return event.getDamage();
    }
    double shoot(Fighter target) {
        Arrow arrow = mock(Arrow.class); when(arrow.getShooter()).thenReturn(arena.player);
        var event = attack(arrow, target, 10); skills.onDamage(event);
        return event.getDamage();
    }
    /** What is left of a hit of 10 against the hero. Negative when it missed. */
    double suffer(Fighter from) {
        var event = attack(from.body, arena.hero, 10); skills.onDamage(event);
        if (event.isCancelled()) return -1;
        arena.hub.mitigate(event, arena.player, from.body, 10);
        return event.getDamage();
    }
    double walk() { return arena.player.getAttribute(Attribute.MOVEMENT_SPEED).getValue() / .25; }
    void town() { when(zones.isSafeZone(any(Location.class))).thenReturn(true); arena.tick(1); }

    // ---- all of them

    @Test void thereAreTwelveAndTheRuntimeKnowsThemAll() {
        assertEquals(12, SKILLS.size());
        SKILLS.values().forEach(skills::check);
        Talent human = SKILLS.get("human");
        assertThrows(IllegalArgumentException.class, () -> skills.check(new Talent("pirate", "海盜", List.of("海盜"), TalentType.ACTIVE, "", null, 1, 0, "STONE", 0, List.of(), 5, 5, new double[]{0}, Map.of())));
        assertThrows(IllegalArgumentException.class, () -> skills.check(new Talent("human", human.name(), human.text(), TalentType.ACTIVE, "", null, 1, 0, "STONE", 0, List.of(), 5, 5, new double[]{0}, Map.of("seconds", new double[]{900}))));
    }
    @ParameterizedTest @MethodSource("races") void textsAreFilledIn(String id) {
        List<String> lines = TalentLore.describe(SKILLS.get(id), 1, "§8按數字鍵 5 施放");
        assertTrue(lines.stream().noneMatch(line -> line.contains("{") || line.contains("NaN")), lines.toString());
        assertTrue(lines.contains("§8按數字鍵 5 施放")); assertTrue(lines.stream().noneMatch(line -> line.contains("1～4")));
        // A Chinese character is twice as wide as a digit; longer lines make the tooltip leave the screen.
        assertTrue(lines.stream().allMatch(line -> ChatColor.stripColor(line).chars().map(c -> c > 0x2E80 ? 2 : 1).sum() <= 44), lines.toString());
    }
    @ParameterizedTest @MethodSource("races") void everythingEndsByItself(String id) {
        arena.foe(0, 4);
        use(id); arena.tick(3);
        assertTrue(arena.vfx.stats().active() > 0, "nothing to see");
        arena.tick(20 * 13 + 40);
        assertEquals(0, arena.vfx.stats().active(), "an effect stayed"); assertEquals(0, skills.activeSeconds(arena.player));
        assertEquals(1, walk(), 1e-9); assertEquals(0, arena.rejectedModels); assertEquals(0, arena.refused);
        assertTrue(arena.worstModels <= 80, arena.worstModels + " models"); assertTrue(arena.recorder.failures.isEmpty(), arena.recorder.failures.toString());
    }
    @ParameterizedTest @MethodSource("races") void leavingEndsItAtOnce(String id) {
        arena.foe(0, 4);
        use(id); arena.tick(12); arena.hub.cancel(arena.player); arena.tick(2);
        assertEquals(0, skills.activeSeconds(arena.player)); assertEquals(0, arena.vfx.stats().active()); assertEquals(1, walk(), 1e-9); assertFalse(arena.hub.stealth().hidden(arena.player));
    }
    @ParameterizedTest @MethodSource("races") void everyDemonstrationRunsWithinItsLimits(String id) {
        var preview = skills.preview(SKILLS.get(id)); assertNotNull(preview);
        var recorder = new VfxSheet.Recorder(); var runtime = new VfxRuntime(recorder, VfxRuntime.Limits.defaults(), () -> 0); int rejected = 0, worst = 0;
        runtime.play(id, new VfxRuntime.Pose(UUID.randomUUID(), UUID.randomUUID(), V.ZERO, V.FORWARD, 0, null), VfxRuntime.Mode.PREVIEW, preview.effect(), 42, false, 0, 2);
        for (int i = 0; i < preview.effect().duration() + 5; i++) { runtime.tick(); rejected += runtime.stats().rejectedModels(); worst = Math.max(worst, runtime.stats().models()); }
        assertEquals(0, rejected); assertTrue(worst >= 4 && worst <= 90, worst + " models"); assertEquals(0, runtime.stats().active()); assertTrue(recorder.failures.isEmpty(), recorder.failures.toString());
    }
    @ParameterizedTest @ValueSource(strings = {"undead", "demon", "golem"}) void harmfulSkillsStayOutOfTowns(String id) {
        arena.foe(0, 3); race(id); town();
        assertFalse(skills.cast(arena.player)); assertTrue(arena.messages.getLast().contains("城鎮"));
        verify(mana, never()).consumeMana(any(), anyDouble()); assertEquals(0, skills.remainingSeconds(arena.player));
    }
    @ParameterizedTest @ValueSource(strings = {"human", "elf", "orc", "dwarf", "angel", "dragonkin", "beastkin", "dark_elf", "halfling"}) void showingOffInTownsIsFine(String id) {
        race(id); town();
        assertTrue(skills.cast(arena.player)); arena.tick(30); assertTrue(skills.activeSeconds(arena.player) > 0);
    }

    // ---- one by one

    @Test void humanFightsHarderAndIsSavedOnce() {
        Fighter foe = arena.foe(0, 3); use("human"); arena.tick(1);
        verify(mana).restoreMana(arena.player, value("human", "mana"));
        assertEquals(12, swing(foe), 1e-9); assertEquals(12, shoot(foe), 1e-9);
        arena.hurt(foe, 40); arena.tick(1); assertEquals(0, arena.hero.absorption, "not in danger yet");
        arena.hurt(foe, 40); arena.tick(1); assertEquals(15, arena.hero.absorption, 1e-9);
        arena.hero.absorption = 0; arena.hurt(foe, 5); arena.tick(1); assertEquals(0, arena.hero.absorption, "only once");
    }
    @Test void elfRunsAndShootsBetter() {
        Fighter foe = arena.foe(0, 8); use("elf"); arena.tick(1);
        assertEquals(1.3, walk(), 1e-9); assertEquals(12.5, shoot(foe), 1e-9); assertEquals(10, swing(foe), 1e-9);
        Arrow arrow = mock(Arrow.class); Location at = new Location(arena.world, 0, 65.5, 1);
        when(arrow.getLocation()).thenAnswer(i -> at.clone()); when(arrow.getVelocity()).thenReturn(new Vector(0, 0, 2)); when(arrow.isValid()).thenReturn(true);
        when(arrow.getUniqueId()).thenReturn(UUID.randomUUID()); when(arrow.getWorld()).thenReturn(arena.world);
        int before = arena.vfx.stats().active();
        var shot = mock(EntityShootBowEvent.class); when(shot.getEntity()).thenReturn(arena.player); when(shot.getProjectile()).thenReturn(arrow); arena.hub.onBow(shot); arena.tick(2);
        assertEquals(before + 1, arena.vfx.stats().active()); when(arrow.isInBlock()).thenReturn(true); arena.tick(12); assertEquals(before, arena.vfx.stats().active());
    }
    @Test void orcIsFuriousAndEverybodyKnows() {
        Fighter near = arena.foe(3, 3), far = arena.foe(0, 20); use("orc"); arena.tick(RaceVfx.Roar.ROAR + 1);
        assertEquals(13.5, swing(near), 1e-9); assertEquals(10, shoot(near), 1e-9); assertEquals(11.5, suffer(near), 1e-9);
        assertSame(arena.player, near.memory.get("Target")); assertNull(far.memory.get("Target"));
        assertEquals(.85, arena.hub.controls().outgoing(near.body), 1e-9); assertEquals(1, arena.hub.controls().outgoing(far.body), 1e-9);
    }
    /** Guns and staffs strike in the name of the player: that is a shot, not a blow. */
    @Test void boltsAndBulletsAreShots() {
        Fighter foe = arena.foe(0, 8);
        when(arena.balance.directBasic(arena.player)).thenReturn(mock(com.customrpg.balance.CombatBalance.Attack.class));
        use("elf"); arena.tick(1); assertEquals(12.5, swing(foe), 1e-9);
        use("orc"); arena.tick(1); assertEquals(10, swing(foe), 1e-9);
        use("beastkin"); arena.tick(1); assertEquals(10, swing(foe), 1e-9);
        when(arena.balance.directBasic(arena.player)).thenReturn(null); assertTrue(swing(foe) > 10, "the first real blow is still to come");
    }
    @Test void dwarfIsAWall() {
        Fighter foe = arena.foe(2, 0); use("dwarf"); arena.tick(10);
        assertEquals(6.5, suffer(foe), 1e-9); assertEquals(.85, walk(), 1e-9); assertEquals(10, swing(foe), 1e-9);
        arena.hurt(foe, 5); arena.tick(202); assertEquals(10, suffer(foe), 1e-9);
    }
    @Test void undeadDrinksUntilTheVictimIsGone() {
        race("undead"); clock.addAndGet(600_000); assertFalse(skills.cast(arena.player)); verify(mana, never()).consumeMana(any(), anyDouble());
        Fighter foe = arena.foe(0, 6); arena.hero.health = 50; use("undead"); arena.tick(RaceVfx.Hands.GRIP - 1); assertEquals(0, foe.taken());
        arena.tick(60); assertEquals(SKILLS.get("undead").power(1), foe.taken(), 1e-6); assertEquals(62, arena.hero.health, 1e-6);
        Fighter escaping = arena.foe(0, 4); use("undead"); arena.tick(RaceVfx.Hands.GRIP + 2); double once = escaping.taken(); assertTrue(once > 0);
        escaping.at.setZ(60); arena.tick(40); assertEquals(once, escaping.taken(), 1e-9);
    }
    @Test void demonBurnsTheWholeRoomOnce() {
        Fighter first = arena.foe(0, 1.5), last = arena.foe(0, 4.5), outside = arena.foe(0, 8); use("demon"); arena.tick(60);
        assertEquals(1, first.taken(), 1e-6); assertTrue(last.taken() > .4 && last.taken() < 1, "" + last.taken()); assertEquals(0, outside.taken());
        assertEquals(2, arena.ignited.size()); assertEquals(1, first.hits.size()); assertEquals(1, last.hits.size());
        assertTrue(first.hits.getFirst().tick() < last.hits.getFirst().tick(), "from the inside out");
    }
    @Test void angelCoversEverybodyNearby() {
        Fighter friend = arena.friend(3, 0), far = arena.friend(20, 0), foe = arena.foe(0, 3); for (Fighter f : List.of(arena.hero, friend, far)) f.health = 50;
        use("angel"); arena.tick(2); assertEquals(50, friend.health); arena.tick(RaceVfx.Shelter.CLOSE);
        assertEquals(62, friend.health, 1e-6); assertEquals(62, arena.hero.health, 1e-6); assertEquals(50, far.health); assertEquals(8, suffer(foe), 1e-9);
    }
    @Test void dragonkinLiftsOffAndBurnsForReal() {
        Fighter foe = arena.foe(0, 3);
        use("dragonkin"); assertEquals(true, arena.hero.memory.get("AllowFlight")); assertNull(arena.hero.memory.get("Flying"), "the client would stop it on the ground");
        arena.tick(RaceVfx.Wings.BEAT + 1); assertTrue(arena.hero.at.getY() > Arena.FLOOR + .5); arena.tick(7); assertEquals(true, arena.hero.memory.get("Flying"));
        assertEquals(10, swing(foe), 1e-9); arena.tick(2); assertEquals(value("dragonkin", "fire"), foe.taken(), 1e-9);
        arena.tick(250); assertEquals(false, arena.hero.memory.get("AllowFlight")); swing(foe); arena.tick(2); assertEquals(value("dragonkin", "fire"), foe.taken(), 1e-9, "no fire afterwards");
    }
    @Test void beastkinLeapsAndTheFirstBlowIsTheWorst() {
        Fighter foe = arena.foe(0, 5), other = arena.foe(1, 5); use("beastkin"); arena.tick(8); assertTrue(arena.hero.at.getZ() > 1.5, "" + arena.hero.at);
        assertEquals(10, shoot(foe), 1e-9);
        // Asked twice before it lands, for example because a shield blocked the first attempt.
        var blocked = attack(arena.player, foe, 10); skills.onDamage(blocked); assertEquals(16, blocked.getDamage(), 1e-9); arena.tick(1);
        assertEquals(16, swing(other), 1e-9); assertEquals(10, swing(other), 1e-9); assertEquals(10, swing(foe), 1e-9);
    }
    @Test void darkElfVanishesAndStrikesOnce() {
        Fighter foe = arena.foe(0, 3); use("dark_elf"); assertFalse(arena.hub.stealth().hidden(arena.player)); arena.tick(RaceVfx.Curtain.GONE); assertTrue(arena.hub.stealth().hidden(arena.player));
        assertEquals(15, swing(foe), 1e-9); assertFalse(arena.hub.stealth().hidden(arena.player)); assertEquals(10, swing(foe), 1e-9); assertEquals(8, suffer(foe), 1e-9);
        arena.hub.cancel(arena.player); use("dark_elf"); arena.tick(RaceVfx.Curtain.GONE + 81); assertFalse(arena.hub.stealth().hidden(arena.player)); assertEquals(15, swing(foe), 1e-9, "the blow waits for the whole eight seconds");
    }
    @Test void halflingIsNotThereAnyMore() {
        Fighter foe = arena.foe(0, 2); use("halfling"); arena.tick(5); assertEquals(1.25, walk(), 1e-9); assertEquals(35, skills.remainingSeconds(arena.player));
        assertEquals(-1, suffer(foe)); assertEquals(18, skills.remainingSeconds(arena.player)); arena.tick(6); assertTrue(Math.abs(arena.hero.at.getX()) > .4, "a step aside");
        assertEquals(10, suffer(foe), 1e-9); assertEquals(1.25, walk(), 1e-9, "the good mood stays");
    }
    @Test void golemShakesTheGround() {
        Fighter near = arena.foe(2, 0), second = arena.foe(-2, 0), far = arena.foe(0, 9); use("golem"); arena.tick(RaceVfx.Fists.SLAM - 1); assertEquals(0, near.taken()); arena.tick(6);
        assertEquals(.9, Math.max(near.taken(), second.taken()), 1e-6); assertTrue(Math.min(near.taken(), second.taken()) > .4); assertEquals(0, far.taken());
        assertTrue(near.at.getX() > 2.3 && near.at.getY() > Arena.FLOOR); assertEquals(7.5, suffer(near), 1e-9);
    }
    @Test void friendsAreNoTargets() {
        Fighter friend = arena.friend(0, 3); use("beastkin");
        var event = attack(arena.player, friend, 10); skills.onDamage(event); assertEquals(10, event.getDamage());
    }

    // ---- the gate in front of them

    @Test void cooldownSurvivesARestartAndAChangeOfRace() {
        use("human"); assertEquals(45, skills.remainingSeconds(arena.player)); assertEquals(10, skills.activeSeconds(arena.player));
        race("orc"); assertFalse(skills.cast(arena.player)); verify(mana, times(1)).consumeMana(any(), anyDouble());
        var restarted = new RacialSkillManager(arena.plugin, clock::get); assertEquals(45, restarted.remainingSeconds(arena.player));
        clock.addAndGet(45_000); assertTrue(restarted.cast(arena.player));
    }
    @Test void nothingIsChargedForASkillThatDidNotHappen() {
        when(mana.hasMana(any(), anyDouble())).thenReturn(false); race("elf"); assertFalse(skills.cast(arena.player)); assertEquals(0, skills.remainingSeconds(arena.player)); assertEquals(0, skills.activeSeconds(arena.player));
        when(mana.hasMana(any(), anyDouble())).thenReturn(true); arena.hub.controls().stun(arena.player, arena.player, 20); assertFalse(skills.cast(arena.player));
        when(races.getPlayerRaceData(arena.player)).thenReturn(null); assertFalse(skills.cast(arena.player)); assertTrue(String.join("", arena.messages).contains("暈"));
        verify(mana, never()).consumeMana(any(), anyDouble());
    }
    @Test void usingItAgainReplacesTheOldOne() {
        use("elf"); arena.tick(30); use("elf"); arena.tick(1); assertEquals(1.3, walk(), 1e-9); arena.tick(180); assertEquals(1.3, walk(), 1e-9); arena.tick(30); assertEquals(1, walk(), 1e-9);
    }
    @Test void otherSkillsAreNotMultiplied() {
        Fighter foe = arena.foe(0, 3); use("human");
        var event = attack(arena.player, foe, 10);
        Zombie target = mock(Zombie.class); doAnswer(i -> { skills.onDamage(event); return null; }).when(target).damage(anyDouble(), eq(arena.player));
        SkillDamageGuard.damage(target, 10, arena.player); verify(target).damage(anyDouble(), eq(arena.player)); assertEquals(10, event.getDamage());
    }

    /** mvn -o -q test -Dtest=RaceSeriesTest#pictures -Dvfx.sheets=race -Dvfx.textures=... [-Dvfx.skill=orc,elf] [-Dvfx.live=true] [-Dvfx.frames=..] [-Dvfx.view=..] */
    @Test @EnabledIfSystemProperty(named = "vfx.sheets", matches = "race") void pictures() throws Exception {
        String only = System.getProperty("vfx.skill", ""), view = System.getProperty("vfx.view", "");
        int[] frames = System.getProperty("vfx.frames", "").isBlank() ? null : Arrays.stream(System.getProperty("vfx.frames").split(",")).mapToInt(s -> Integer.parseInt(s.trim())).toArray();
        for (String id : SKILLS.keySet()) {
            if (!only.isBlank() && !List.of(only.split(",")).contains(id)) continue;
            if (Boolean.getBoolean("vfx.live")) {
                RaceSeriesTest scene = new RaceSeriesTest(); scene.setup(); scene.arena.foe(0, 4); scene.arena.foe(1.5, 5);
                scene.arena.keepFrames = true; scene.use(id); scene.arena.tick(120);
                VfxSheet.write(Path.of("target/vfx-sheets/race", id + "_live" + (view.isBlank() ? "" : "_" + view) + ".png"), id, scene.arena.frames, frames, view, Arena.FLOOR);
                continue;
            }
            var preview = skills.preview(SKILLS.get(id));
            var recorder = new VfxSheet.Recorder(); var runtime = new VfxRuntime(recorder, VfxRuntime.Limits.defaults(), () -> 0);
            runtime.play(id, new VfxRuntime.Pose(UUID.randomUUID(), UUID.randomUUID(), V.ZERO, V.FORWARD, 0, null), VfxRuntime.Mode.PREVIEW, preview.effect(), 42, false, 0, 2);
            List<VfxSheet.Frame> drawn = new ArrayList<>();
            for (int i = 0; i < preview.effect().duration(); i++) { runtime.tick(); drawn.add(recorder.capture(List.of())); }
            VfxSheet.write(Path.of("target/vfx-sheets/race", id + (view.isBlank() ? "" : "_" + view) + ".png"), id + " " + SKILLS.get(id).name(), drawn, frames, view, 0);
        }
        if (!VfxSheet.unknownShapes().isEmpty()) System.out.println("no model for " + VfxSheet.unknownShapes());
    }
}
