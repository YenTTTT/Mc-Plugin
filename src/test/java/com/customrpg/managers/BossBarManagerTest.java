package com.customrpg.managers;

import com.customrpg.crown.CrownTags;
import com.customrpg.mobs.Field;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.entity.*;
import org.junit.jupiter.api.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BossBarManagerTest {
    private final Field field = new Field();
    private final BossBarManager bars = new BossBarManager(field.plugin, field.mobs);
    private final Field.Creature hero = field.join(100, 100);

    @BeforeEach void start() {
        field.listen(bars);
        bars.start();
    }
    private BossBar bar() { return hero.bars.iterator().next(); }
    private String title() { return Field.plain(bar().name()); }

    @Test void showsWhatIsBeingFoughtForAMoment() {
        var rat = field.spawn("mill_rat", 0, 0, 3);
        double full = rat.mob().getMaxHealth();
        field.hit(hero.body, rat, full / 4);
        field.tick(5);
        assertEquals("[Lv.3] 磨坊鼠　" + Math.round(full * .75) + " / " + Math.round(full), title());
        assertEquals(.75f, bar().progress(), 1e-6);
        field.tick(60);
        field.hit(hero.body, rat, 1);
        field.tick(70);
        assertEquals(1, hero.bars.size(), "Every hit starts the time again");
        field.tick(15);
        assertTrue(hero.bars.isEmpty());
    }
    @Test void arrowsCountAndOnlyTheArcherSeesIt() {
        var friend = field.join(90, 90);
        var arrow = mock(Arrow.class);
        when(arrow.getShooter()).thenReturn(hero.player());
        field.hit(arrow, field.spawn("mill_rat", 0, 0, 3), 1);
        assertEquals(1, hero.bars.size());
        assertTrue(friend.bars.isEmpty());
    }
    @Test void aRatDoesNotPushTheEliteAway() {
        var rat = field.spawn("mill_rat", 0, 0, 3);
        var elite = field.spawn("faceless_lookout", 5, 0, 6);
        field.hit(hero.body, rat, 1);
        field.hit(hero.body, elite, 1);
        assertEquals(1, hero.bars.size());
        field.hit(hero.body, rat, 1);
        assertTrue(title().startsWith("◆ [Lv.6] 無面瞭望手"), title());
        field.tick(200);
        assertEquals(1, hero.bars.size(), "Elites stay for twelve seconds");
        field.tick(50);
        assertTrue(hero.bars.isEmpty());
        field.hit(hero.body, rat, 1);
        assertTrue(title().startsWith("[Lv.3]"));
    }
    @Test void aDeadMonsterIsSeenAtZeroForABlink() {
        var rat = field.spawn("mill_rat", 0, 0, 3);
        field.hit(hero.body, rat, 1);
        field.kill(rat, hero.player());
        field.tick(5);
        assertEquals(0, bar().progress());
        field.tick(10);
        assertTrue(hero.bars.isEmpty());
    }
    @Test void animalsPropsAndBossesOfTheStoryHaveNone() {
        field.hit(hero.body, field.wild(Cow.class, 0, 0), 1);
        var prop = field.wild(Husk.class, 2, 0);
        CrownTags.own(prop.body, "boss");
        field.hit(hero.body, prop, 1);
        field.hit(hero.body, field.spawn("boss_mill", 5, 0, 7), 1);
        assertTrue(hero.bars.isEmpty());
        field.hit(hero.body, field.wild(Husk.class, 8, 0), 1);
        assertEquals(1, hero.bars.size());
    }
    @Test void aPinnedBossIsSeenByEverybodyInTheArenaUntilItFalls() {
        var boss = field.spawn("boss_mill", 0, 0, 7);
        var friend = field.join(0, 10);
        BossBar bar = bars.pin(boss.mob(), player -> player.getLocation().distance(field.at(0, 0)) < 50);
        bar.name(net.kyori.adventure.text.Component.text("第二階段"));
        field.hit(hero.body, boss, 1);
        MobManager.setVirtualCurrentHP(boss.mob(), MobManager.getVirtualMaxHP(boss.mob()) / 2);
        field.tick(5);
        assertTrue(friend.bars.contains(bar));
        assertTrue(hero.bars.isEmpty(), "Neither the pinned one from outside nor a second one of their own");
        assertEquals(.5f, bar.progress(), 1e-6);
        assertEquals("第二階段", Field.plain(bar.name()), "What the fight writes on it stays");
        friend.at = field.at(80, 80);
        hero.at = field.at(5, 5);
        field.tick(5);
        assertTrue(friend.bars.isEmpty() && hero.bars.contains(bar));
        field.kill(boss, hero.player());
        field.tick(5);
        assertTrue(hero.bars.isEmpty());
    }
    @Test void everyBarGoesWithTheServer() {
        field.hit(hero.body, field.spawn("mill_rat", 0, 0, 3), 1);
        bars.pin(field.spawn("boss_mill", 5, 5, 7).mob(), player -> true);
        field.tick(5);
        assertEquals(2, hero.bars.size());
        bars.shutdown();
        assertTrue(hero.bars.isEmpty());
    }
}
