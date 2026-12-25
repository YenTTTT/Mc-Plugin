package com.customrpg.mobs;

import com.customrpg.listeners.MobListener;
import com.customrpg.mobs.MobKind.Tier;
import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.worldevent.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** What a kill is worth, and to whom. */
class MobRewardsTest {
    public static final class Witness implements Listener {
        final List<MobSlainEvent> kills = new ArrayList<>();
        @EventHandler public void onSlain(MobSlainEvent event) { kills.add(event); }
    }
    private final Field field = new Field();
    private final Field.Creature hero = field.join(0, 0);
    private final MobRewards rewards = new MobRewards(field.plugin);
    private final Witness witness = new Witness();
    {
        field.kinds = TestKinds.kinds(Map.of("rat", "name: 老鼠", "wolf", "name: 狼", "bird", "name: 鳥", "bug", "name: 蟲", "bone", "name: 骨頭\ndrops: ['vanilla:bone*2']",
                "captain", "name: 隊長\ntier: elite\ndrops: ['weapon:mist_fang', 'unknown:thing']", "king", "name: 王\ntier: boss\ntags: [fight]"));
        field.mobs.reload();
        field.listen(witness);
        field.listen(new MobListener(field.plugin, field.mobs, rewards));
    }
    private Field.Creature wounded(String id, int level, Map<Field.Creature, Double> by) {
        var monster = field.spawn(id, 5, 5, level);
        by.forEach((player, damage) -> field.credit.record((LivingEntity) monster.body, player.player(), damage));
        return monster;
    }
    private long learned(Field.Creature player) { return field.experience.getOrDefault(player.id, 0L); }

    @ParameterizedTest @CsvSource({"10,1,1.5", "6,1,1.5", "5,1,1.2", "5,4,1.05", "5,5,1", "5,10,1", "5,11,.5", "5,15,.5", "5,16,.1", "1,60,.1"})
    void theGapBetweenTheLevelsCounts(int monster, int player, double factor) { assertEquals(factor, MobExperience.gap(monster, player), 1e-9); }
    @Test void elitesAndBossesTeachMore() {
        assertEquals(30.5, MobExperience.worth(5, Tier.NORMAL), 1e-9);
        assertEquals(3 * 30.5, MobExperience.worth(5, Tier.ELITE), 1e-9);
        assertEquals(10 * 30.5, MobExperience.worth(5, Tier.BOSS), 1e-9);
    }
    @Test void fightingTogetherPays() {
        assertEquals(100, MobExperience.pot(100, 1, 1), 1e-9);
        assertEquals(175, MobExperience.pot(100, 1, 4), 1e-9);
        assertEquals(100, MobExperience.pot(100, .5, 1), 1e-9);
        assertEquals(55, MobExperience.pot(100, .2, 1), 1e-9);
        assertEquals(0, MobExperience.pot(100, .049, 6), 1e-9);
    }

    @Test void oneFighterGetsTheWhole() {
        field.levels.put(hero.id, 5);
        field.kill(wounded("rat", 5, Map.of(hero, 20.0)), hero.player());
        assertEquals(0, learned(hero), "Kills of the next second belong to the same line");
        field.tick(20);
        assertEquals(31, learned(hero));
        assertEquals(List.of("+31 經驗　老鼠"), hero.messages);
    }
    @Test void aBusySecondIsOneLine() {
        field.levels.put(hero.id, 5);
        for (String id : List.of("rat", "wolf", "rat", "bird", "rat", "bug")) field.kill(wounded(id, 5, Map.of(hero, 20.0)), hero.player());
        field.tick(20);
        assertEquals(List.of("+183 經驗　老鼠 ×3、狼、鳥…"), hero.messages);
        assertEquals(183, learned(hero));
    }
    @Test void aPartySharesAndStrangersDoNot() {
        var healer = field.join(10, 0);
        var absent = field.join(60, 0);
        var stranger = field.join(0, 10);
        var bystander = field.join(0, 12);
        for (var somebody : List.of(hero, healer, absent, stranger, bystander)) field.levels.put(somebody.id, 20);
        field.levels.put(healer.id, 28);
        field.parties.join(hero.player(), healer.player());
        field.parties.join(hero.player(), absent.player());
        field.kill(wounded("rat", 20, Map.of(hero, 60.0, stranger, 37.0, bystander, 3.0)), hero.player());
        field.tick(20);
        double worth = 8 + 4.5 * 20, pot = worth * 1.25;
        assertEquals(Math.round(pot / 2), learned(hero));
        assertEquals(Math.round(pot / 2 * .5), learned(healer), "Somebody far above the monster learns less, whoever they are with");
        assertEquals(0, learned(absent));
        assertEquals(Math.round(worth * (1.5 * .37 + .25)), learned(stranger));
        assertEquals(0, learned(bystander));
        assertTrue(hero.messages.getLast().endsWith("老鼠　2 人平分"), "" + hero.messages); assertTrue(stranger.messages.getLast().endsWith("老鼠"), "" + stranger.messages);
        assertEquals(Set.of(hero.player(), healer.player(), stranger.player()), Set.copyOf(witness.kills.getFirst().credited()));
    }
    @Test void nothingIsLostWhenSomebodyLeavesOrTheServerStops() {
        field.levels.put(hero.id, 5);
        field.kill(wounded("rat", 5, Map.of(hero, 20.0)), hero.player());
        rewards.pay(hero.id);
        assertEquals(31, learned(hero));
        field.tick(20);
        assertEquals(31, learned(hero));
        field.kill(wounded("rat", 5, Map.of(hero, 20.0)), hero.player());
        rewards.shutdown();
        assertEquals(62, learned(hero));
    }

    @Test void lootOnTheGroundBelongsToTheKillerForAMoment() {
        field.kill(wounded("bone", 5, Map.of(hero, 20.0)), hero.player());
        var bones = field.lying.getFirst();
        assertEquals(hero.id, bones.memory.get("Owner"));
        field.tick(199);
        assertEquals(hero.id, bones.memory.get("Owner"));
        field.tick(1);
        assertNull(bones.memory.get("Owner"));
        assertTrue(field.given.isEmpty());
    }
    @Test void elitesGiveEverybodyTheirOwn() {
        var friend = field.join(10, 0);
        field.parties.join(hero.player(), friend.player());
        field.kill(wounded("captain", 12, Map.of(hero, 20.0)), hero.player());
        assertTrue(field.lying.isEmpty());
        assertEquals(2, field.given.stream().filter(gift -> gift.startsWith("weapon:mist_fang")).count());
        for (var player : List.of(hero, friend)) {
            assertTrue(player.messages.getFirst().startsWith("◆ 隊長留下了 material:binding_t2"), player.messages.toString());
            assertTrue(player.messages.getFirst().contains("vanilla:emerald ×"));
            assertEquals("★ weapon:mist_fang", player.messages.get(1));
        }
        assertEquals(1, field.log.size(), "An item nobody has made yet is a note in the log, once");
        assertTrue(field.log.getFirst().contains("captain 的掉落物不存在：unknown:thing"));
    }
    @Test void aBossOfTheStoryTeachesButItsLootIsUpToTheFight() {
        field.levels.put(hero.id, 10);
        field.kill(wounded("king", 10, Map.of(hero, 20.0)), hero.player());
        field.tick(20);
        assertEquals(530, learned(hero));
        assertTrue(field.given.isEmpty() && field.lying.isEmpty());
        assertEquals("BOSS", witness.kills.getFirst().tier());
    }
    /** Otherwise a monster that calls for help would be a mine of experience. */
    @Test void whatWasCalledIsWorthNothingButItsDeathIsNoticed() {
        var called = wounded("bone", 10, Map.of(hero, 20.0));
        field.mobs.setSummoned((LivingEntity) called.body);
        field.kill(called, hero.player());
        field.tick(20);
        assertEquals(0, learned(hero));
        assertTrue(field.lying.isEmpty());
        assertEquals(1, witness.kills.size());
    }
    @Test void creaturesOfVanillaAreWorthLittleAndNobodyTalksAboutIt() {
        field.kill(field.wild(Zombie.class, 3, 3), hero.player());
        field.kill(field.wild(Cow.class, 4, 3), hero.player());
        field.tick(20);
        assertEquals(5, learned(hero));
        field.kill(field.wild(Warden.class, 3, 3), hero.player());
        field.tick(20);
        assertEquals(105, learned(hero));
        assertTrue(hero.messages.isEmpty() && witness.kills.isEmpty());
        var friend = field.join(10, 0);
        field.parties.join(hero.player(), friend.player());
        field.kill(field.wild(Warden.class, 3, 3), hero.player());
        field.tick(20);
        assertEquals(105 + 63, learned(hero)); assertEquals(63, learned(friend));
    }
    @Test void aWishMakesOnesOwnPartBigger() {
        var friend = field.join(10, 0);
        for (var somebody : List.of(hero, friend)) field.levels.put(somebody.id, 20);
        field.parties.join(hero.player(), friend.player());
        var blessings = mock(Blessings.class); when(blessings.lesson(any())).thenReturn(1.0); when(blessings.lesson(hero.player())).thenReturn(1.3);
        var events = mock(WorldEventManager.class); when(events.blessings()).thenReturn(blessings); when(field.plugin.getWorldEventManager()).thenReturn(events);
        field.kill(wounded("rat", 20, Map.of(hero, 60.0)), hero.player());
        field.tick(20);
        double half = (8 + 4.5 * 20) * 1.25 / 2;
        assertEquals(Math.round(half * 1.3), learned(hero)); assertEquals(Math.round(half), learned(friend));
    }
}
