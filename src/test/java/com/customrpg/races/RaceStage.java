package com.customrpg.races;

import com.customrpg.managers.*;
import com.customrpg.talents.*;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.utils.SkillDamageGuard;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.entity.*;

import java.io.File;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** An arena whose hero belongs to a bundled people, has learned no talent and has the level for every racial skill. An ordinary hit is worth 10 here. */
public final class RaceStage {
    public static final Map<String, RaceData> RACES = new RaceCatalog(id -> null, gift -> {}, problem -> fail(problem))
            .read(YamlConfiguration.loadConfiguration(new File("src/main/resources/config/races.yml")).getConfigurationSection("races"));
    /** The races the tests look at; -Drace=human,elf keeps only those. */
    public static List<String> races() { String only = System.getProperty("race", ""); return RACES.keySet().stream().filter(id -> only.isBlank() || List.of(only.split(",")).contains(id)).toList(); }
    /** The skills of those races. */
    public static List<String> skills() { return races().stream().flatMap(id -> RACES.get(id).getSkills().stream()).map(skill -> skill.talent().id()).toList(); }
    public static Talent skill(String id) {
        return RACES.values().stream().flatMap(race -> race.getSkills().stream()).map(RaceData.Skill::talent).filter(skill -> skill.id().equals(id)).findFirst().orElseThrow(() -> new NoSuchElementException(id));
    }
    public static String raceOf(String skill) { return RACES.values().stream().filter(race -> race.getSkills().stream().anyMatch(one -> one.talent().id().equals(skill))).findFirst().orElseThrow().getId(); }
    public static double value(String skill, String key) { return skill(skill).value(key, 1); }

    public final Arena arena = Arena.of(TalentBranch.FIRE);
    public final AtomicLong clock = new AtomicLong(1_000_000);
    public final RaceManager races = mock(RaceManager.class, withSettings().stubOnly());
    public final ManaManager mana = mock(ManaManager.class);
    public final WorldZoneManager zones = mock(WorldZoneManager.class, withSettings().stubOnly());
    public final RacialSkillManager skills;

    public RaceStage(String race) {
        arena.without(arena.tree.talents().keySet().toArray(String[]::new));
        when(arena.plugin.getRaceManager()).thenReturn(races); when(arena.plugin.getManaManager()).thenReturn(mana); when(arena.plugin.getWorldZoneManager()).thenReturn(zones);
        when(mana.hasMana(any(), anyDouble())).thenReturn(true);
        skills = new RacialSkillManager(arena.plugin, clock::get);
        when(arena.plugin.getRacialSkillManager()).thenReturn(skills);
        become(race);
    }
    /** The hero is one of these from now on; null for nobody. */
    public void become(String race) { when(races.getPlayerRaceData(arena.player)).thenReturn(race == null ? null : RACES.get(race)); }
    public void level(int level) { when(arena.plugin.getPlayerStatsManager().getStats(arena.player).getLevel()).thenReturn(level); }
    public Talent trait() { return races.getPlayerRaceData(arena.player).getTrait(); }

    // ---- using skills

    /** Puts the skill on key 5, waits until it is ready and presses the key. */
    public boolean cast(String id) { assertTrue(skills.carry(arena.player, id, 0), id); clock.addAndGet(600_000); return skills.cast(arena.player, 0); }
    /** The same, and it has to happen. */
    public void use(String id) { assertTrue(cast(id), () -> id + " " + arena.messages); }
    /** The second press, and whether it would do something now. */
    public boolean again(String id) { return open(id) && skills.cast(arena.player, 0); }
    public boolean open(String id) { return skills.open(arena.player, skill(id)); }
    public long lasts(String id) { return skills.activeSeconds(arena.player, skill(id)); }
    public long waits(String id) { return skills.remainingSeconds(arena.player, skill(id)); }

    // ---- ordinary hits

    public static EntityDamageByEntityEvent attack(Entity from, Fighter to, double damage) {
        var event = mock(EntityDamageByEntityEvent.class); double[] amount = {damage}; boolean[] cancelled = {false};
        when(event.getDamager()).thenReturn(from); when(event.getEntity()).thenReturn(to.body); when(event.getDamage()).thenAnswer(i -> amount[0]); when(event.getFinalDamage()).thenAnswer(i -> amount[0]); when(event.isCancelled()).thenAnswer(i -> cancelled[0]);
        when(event.getCause()).thenReturn(from instanceof Projectile ? EntityDamageEvent.DamageCause.PROJECTILE : EntityDamageEvent.DamageCause.ENTITY_ATTACK);
        doAnswer(i -> { amount[0] = i.getArgument(0); return null; }).when(event).setDamage(anyDouble()); doAnswer(i -> { cancelled[0] = i.getArgument(0); return null; }).when(event).setCancelled(anyBoolean());
        return event;
    }
    /** What an ordinary melee hit of 10 becomes. It also lands. */
    public double swing(Fighter target) {
        var event = attack(arena.player, target, 10); skills.onDamage(event);
        arena.basic(target); arena.tick(1);
        return event.getDamage();
    }
    /** The same for an arrow. */
    public double shoot(Fighter target) {
        Arrow arrow = mock(Arrow.class); when(arrow.getShooter()).thenReturn(arena.player);
        var event = attack(arrow, target, 10); skills.onDamage(event);
        arena.basic(target); arena.tick(1);
        return event.getDamage();
    }
    /** What 10 points of damage of any skill become. */
    public double skill(Fighter target) {
        var event = attack(arena.player, target, 10);
        doAnswer(i -> { skills.onDamage(event); return null; }).when(target.body).damage(10, arena.player);
        SkillDamageGuard.damage(target.body, 10, arena.player);
        return event.getDamage();
    }
    /** What is left of a melee hit of 10 against the hero. Negative when it missed. It costs no health; for that there is {@link Arena#blow}. */
    public double suffer(Fighter from) {
        var event = attack(from.body, arena.hero, 10); skills.onDamage(event);
        if (event.isCancelled()) return -1;
        arena.hub.mitigate(event, arena.player, from.body, 10);
        return event.isCancelled() ? 0 : event.getDamage();
    }
    /** What is left of 10 points of fall damage, fire, lava ... */
    public double suffer(EntityDamageEvent.DamageCause cause) {
        var event = mock(EntityDamageEvent.class); double[] amount = {10}; boolean[] cancelled = {false};
        when(event.getEntity()).thenReturn(arena.player); when(event.getCause()).thenReturn(cause); when(event.getDamage()).thenAnswer(i -> amount[0]); when(event.getFinalDamage()).thenAnswer(i -> amount[0]); when(event.isCancelled()).thenAnswer(i -> cancelled[0]);
        doAnswer(i -> { amount[0] = i.getArgument(0); return null; }).when(event).setDamage(anyDouble()); doAnswer(i -> { cancelled[0] = i.getArgument(0); return null; }).when(event).setCancelled(anyBoolean());
        arena.hub.mitigate(event, arena.player, null, 10);
        return cancelled[0] ? 0 : amount[0];
    }

    /** How fast the hero walks, as a share of what is usual. */
    public double walk() { return arena.player.getAttribute(Attribute.MOVEMENT_SPEED).getValue() / .25; }
    public void town() { when(zones.isSafeZone(any(Location.class))).thenReturn(true); arena.tick(1); }
}
