package com.customrpg.crown.npc;

import com.customrpg.crown.StoryStage;
import com.customrpg.crown.StoryStage.*;
import org.bukkit.Location;
import org.bukkit.entity.Mob;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** While somebody talks, no monster disturbs them. */
class ParleyTest {
    @TempDir Path folder;
    private StoryStage stage;
    private Hero hero;

    @BeforeEach void wakeUp() {
        stage = new StoryStage(folder).start();
        hero = stage.join("阿拾");
        stage.tick(40);
    }
    private boolean safe() { return stage.crown.npcs().leftAlone(hero.player); }
    private void stand(String npc) {
        hero.walk(stage.crown.data().npcs().get(npc).at().in(stage.world).add(1.5, 0, 1.5));
        stage.tick(40);
    }
    private InventoryView view(Location of) {
        Inventory top = mock(Inventory.class);
        when(top.getLocation()).thenReturn(of);
        InventoryView view = mock(InventoryView.class);
        when(view.getTopInventory()).thenReturn(top); when(view.getPlayer()).thenReturn(hero.player);
        return view;
    }

    /** The trainer stands in the middle of the field where the straw dummies are. */
    @Test void theTrainerIsHeardToTheEnd() {
        hero.log().step(4);
        stand("trainer");
        assertFalse(safe(), "Standing next to somebody is not yet a talk");
        hero.click("trainer");
        for (int i = 0; i < 100 && stage.crown.npcs().talking(hero.player); i++) { assertTrue(safe()); stage.tick(2); }
        assertFalse(stage.crown.npcs().talking(hero.player));
        assertEquals(5, hero.log().step());
        assertTrue(safe(), "A moment to look around");
        stage.tick(Parley.GRACE + 4);
        assertFalse(safe());
    }
    @Test void anOpenQuestionAndAnOpenWindowBelongToTheTalk() {
        when(stage.plugin.getShops().of("trainer")).thenReturn("blades");
        when(stage.plugin.getShops().open(any(), eq("blades"))).thenAnswer(call -> { stage.call(new InventoryOpenEvent(view(null))); return true; });
        hero.log().step(5);
        hero.log().mark("main.choose.4");
        stand("trainer");
        hero.click("trainer");
        assertEquals(2, hero.choices.size());
        stage.tick(600);
        assertTrue(safe(), "Somebody who thinks about an answer is not in a hurry");
        hero.answer("我想看看");
        stage.tick(2000);
        assertTrue(safe(), "Nor is somebody who counts emeralds");
        stage.call(new InventoryCloseEvent(view(null)));
        stage.tick(Parley.GRACE - 4);
        assertTrue(safe());
        stage.tick(10);
        assertFalse(safe());
    }
    @Test void aChestAtTheRoadsideIsNoTalk() {
        stand("guard");
        hero.click("guard");
        stage.call(new InventoryOpenEvent(view(hero.at)));
        stage.tick(700);
        assertFalse(safe());
        stage.call(new InventoryOpenEvent(view(null)));
        stage.tick(20);
        assertFalse(safe(), "A menu opened without a talk protects nobody");
    }
    @Test void whoWalksAwayWalksIntoTheFight() {
        hero.log().step(4);
        stand("trainer");
        hero.click("trainer");
        hero.walk(hero.at.clone().add(12, 0, 0));
        stage.tick(Parley.GRACE + 10);
        assertFalse(safe());
    }
    @Test void whoStrikesHasEndedIt() {
        var parley = new Parley(stage.plugin, stage.crown);
        parley.open(hero.player);
        parley.tick(2, id -> true);
        parley.acted(hero.player);
        assertTrue(parley.holds(hero.player), "An arrow that was on its way lands");
        parley.tick(Parley.SPENT, id -> true);
        parley.acted(hero.player);
        assertFalse(parley.holds(hero.player));
        parley.tick(200, id -> true);
        assertFalse(parley.holds(hero.player), "Words alone do not bring it back");
        parley.open(hero.player);
        assertTrue(parley.holds(hero.player), "The next click does");
        parley.forget(hero.player);
        assertFalse(parley.holds(hero.player));
    }
    @Test void thoseWhoHuntedThemLetGoAndItIsSaidOnce() {
        var hunter = mock(Mob.class); var other = mock(Mob.class);
        when(hunter.getTarget()).thenReturn(hero.player);
        when(stage.world.getNearbyEntitiesByType(eq(Mob.class), any(Location.class), anyDouble())).thenReturn(List.of(hunter, other));
        var parley = new Parley(stage.plugin, stage.crown);
        parley.open(hero.player);
        verify(hunter).setTarget(null);
        verify(other, never()).setTarget(any());
        parley.open(hero.player);
        assertEquals(1, hero.chat.stream().filter(line -> line.startsWith("牠們停下來")).count());
    }
}
