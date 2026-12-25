package com.customrpg.crown.boss;

import com.customrpg.crown.*;
import com.customrpg.items.ItemRefs;
import com.customrpg.rewards.*;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Who wakes a boss, who takes part, when it is over and what it leaves behind. */
class LairTest {
    private static final int STEP = 8;
    private final Arena arena = Arena.of(TalentBranch.FIRE);
    private final StageCast cast = new StageCast(arena);
    @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder;
    private Progress progress;
    private final KillCredit credit = new KillCredit(arena.plugin);
    /** What was handed over, as "player item amount". */
    private final List<String> given = new ArrayList<>();
    private final Map<Player, Inventory> menus = new HashMap<>();
    private final CrownData.Boss boss = new CrownData.Boss("sample", "樣本", 1, new CrownData.Point(-3, Arena.FLOOR, 0, 0), new CrownData.Point(8, Arena.FLOOR, 0, 0), 9, "「開始。」", 7, "mill");
    private final CrownData data = mock(CrownData.class);
    private Spoils spoils;
    private Lair lair;

    @BeforeEach void build() {
        when(arena.plugin.getDataFolder()).thenReturn(folder.toFile());
        progress = new Progress(arena.plugin, new com.customrpg.players.PlayerFiles(java.util.logging.Logger.getAnonymousLogger()));
        when(data.bosses()).thenReturn(Map.of("sample", boss));
        ItemRefs items = mock(ItemRefs.class);
        when(items.create(anyString(), anyInt())).thenAnswer(call -> {
            ItemStack item = mock(ItemStack.class);
            when(item.effectiveName()).thenReturn(Component.text(call.<String>getArgument(0)));
            return item;
        });
        when(items.give(any(), anyString(), anyInt())).thenAnswer(call -> given.add(name(call.getArgument(0)) + " " + call.getArgument(1) + " " + call.getArgument(2)));
        when(arena.plugin.getItemRefs()).thenReturn(items);
        when(arena.plugin.getKillCredit()).thenReturn(credit);
        when(arena.server.createInventory(any(), anyInt(), any(Component.class))).thenAnswer(call -> {
            ItemStack[] content = new ItemStack[call.<Integer>getArgument(1)];
            Inventory made = mock(Inventory.class);
            when(made.getHolder()).thenReturn(call.getArgument(0));
            when(made.getItem(anyInt())).thenAnswer(ask -> content[ask.<Integer>getArgument(0)]);
            doAnswer(set -> content[set.<Integer>getArgument(0)] = set.getArgument(1)).when(made).setItem(anyInt(), any());
            return made;
        });
        var events = arena.server.getPluginManager();
        doAnswer(call -> { if (call.getArgument(0) instanceof MobSlainEvent slain && slain.mob().equals(lair.fight().body())) lair.slain(slain); return null; }).when(events).callEvent(any());
        var plan = SampleFight.plan();
        spoils = new Spoils(arena.plugin, progress, data, id -> plan.loot());
        lair = new Lair(arena.plugin, progress, boss, plan, new BossArena(new Location(arena.world, 0, Arena.FLOOR, 0), 10), STEP, SampleFight::new, cast, spoils);
        windows(arena.player);
        progress.of(arena.player).step(STEP);
        place(arena.hero, 9, 0);
    }
    private static String name(Player player) { return player.getName(); }
    private void windows(Player player) {
        when(player.openInventory(any(Inventory.class))).thenAnswer(call -> { menus.put(player, call.getArgument(0)); return null; });
        doAnswer(call -> menus.remove(player)).when(player).closeInventory();
    }
    private static void place(Arena.Fighter who, double x, double z) { who.at.setX(x); who.at.setZ(z); }
    /** The clock of the server, with the second hand of the module. */
    private void seconds(int count) { for (int i = 0; i < count; i++) { arena.tick(20); lair.second(); spoils.second(); } }
    private void fightOn() { lair.second(); assertTrue(lair.busy()); seconds(3); assertEquals(Fight.State.FIGHT, lair.fight().state()); }
    private void win(Player... winners) {
        for (Player winner : winners) credit.record(lair.fight().body(), winner, 100);
        cast.boss.health = 0;
        lair.died();
    }

    // ---- who may start it

    @Test void whoIsNotThatFarSeesOnlyAHint() {
        progress.of(arena.player).step(STEP - 1);
        seconds(70);
        assertFalse(lair.busy());
        assertEquals(2, arena.messages.stream().filter(line -> line.contains("hint")).count(), "once a minute is enough");
    }
    @Test void whoIsFarEnoughWakesItWithinFourteenBlocks() {
        place(arena.hero, 14.5, 0);
        seconds(2);
        assertFalse(lair.busy());
        place(arena.hero, 13.5, 0);
        seconds(1);
        assertTrue(lair.busy());
        assertEquals(Fight.State.ENTRANCE, lair.fight().state());
    }
    /** The music asks for this. */
    @Test void aBoutLastsFromTheEntranceToTheLastBlow() {
        assertNull(lair.bout(arena.player));
        lair.second(); seconds(1);
        assertEquals(new BossService.Bout("sample", false), lair.bout(arena.player));
        seconds(3); lair.fight().health(.01); seconds(4);
        assertEquals(lair.fight().phases(), lair.fight().phase());
        assertEquals(new BossService.Bout("sample", true), lair.bout(arena.player));
        win(arena.player);
        assertNull(lair.bout(arena.player));
    }
    @Test void whoWakesUpAtHomeHearsNothingOfIt() {
        arena.friend(5, 5);
        fightOn();
        place(arena.hero, 60, 0);
        seconds(1);
        assertTrue(lair.takesPart(arena.player));
        assertNull(lair.bout(arena.player));
        place(arena.hero, 5, 0);
        seconds(1);
        assertNotNull(lair.bout(arena.player));
    }
    @Test void nobodyWakesItFromTheRoomAbove() {
        arena.hero.at.setY(Arena.FLOOR + 7);
        lair.second();
        assertFalse(lair.busy());
    }
    @Test void ordinaryMonstersMakeRoom() {
        var rat = arena.monster(Silverfish.class, EntityType.SILVERFISH, 2, 2);
        var horse = arena.monster(Husk.class, EntityType.HUSK, 3, 2);
        rat.body.getPersistentDataContainer().set(CrownTags.AREA, org.bukkit.persistence.PersistentDataType.STRING, "mill");
        lair.second();
        assertTrue(rat.removed);
        assertFalse(horse.removed);
    }
    @Test void noRoomForTheBodyMeansNoFight() {
        cast.full = true;
        assertFalse(lair.wake());
        assertFalse(lair.busy());
    }

    // ---- who takes part

    @Test void whoQuitsTakesTheBarAlong() {
        Set<net.kyori.adventure.bossbar.BossBar> bars = new HashSet<>();
        doAnswer(call -> bars.add(call.getArgument(0))).when(arena.player).showBossBar(any(net.kyori.adventure.bossbar.BossBar.class));
        doAnswer(call -> bars.remove(call.<net.kyori.adventure.bossbar.BossBar>getArgument(0))).when(arena.player).hideBossBar(any(net.kyori.adventure.bossbar.BossBar.class));
        fightOn();
        assertEquals(1, bars.size());
        lair.forget(arena.player);
        assertTrue(bars.isEmpty() && !lair.takesPart(arena.player));
        lair.second();
        assertEquals(1, bars.size(), "Back within the same second, the bar is there again");
    }
    @Test void whoStaysAwayForEightSecondsIsOut() {
        var friend = arena.friend(5, 5);
        fightOn();
        assertTrue(lair.takesPart(arena.player) && lair.takesPart((Player) friend.body));
        place(friend, 25, 0);
        seconds(7);
        assertTrue(lair.takesPart((Player) friend.body), "a short trip is forgiven");
        place(friend, 5, 5);
        seconds(1);
        place(friend, 25, 0);
        seconds(8);
        assertFalse(lair.takesPart((Player) friend.body));
        assertTrue(lair.busy(), "the others go on");
        place(friend, 5, 5);
        seconds(1);
        assertTrue(lair.takesPart((Player) friend.body), "everybody may come back");
    }
    @Test void theDeadMayReturn() {
        fightOn();
        arena.friend(5, 5).health(1e9);
        seconds(1);
        arena.hero.health = 0;
        seconds(2);
        assertFalse(lair.takesPart(arena.player));
        arena.hero.health = 100;
        seconds(1);
        assertTrue(lair.takesPart(arena.player));
    }
    @Test void tenSecondsWithoutAnybodyEndIt() {
        fightOn();
        Fight fight = lair.fight();
        place(arena.hero, 40, 0);
        seconds(9);
        assertTrue(lair.busy());
        seconds(1);
        assertFalse(lair.busy());
        assertEquals(Fight.State.OVER, fight.state());
        assertTrue(cast.boss.removed);
        assertEquals(20, lair.rest(), "after a defeat it is soon ready again");
    }

    // ---- victory

    @Test void theSceneComesFirstThenTheSpoils() {
        fightOn();
        win(arena.player);
        assertEquals(Fight.State.FALL, lair.fight().state());
        assertTrue(lair.busy());
        assertEquals(List.of(), given);
        seconds(4);
        assertFalse(lair.busy());
        assertEquals(120, lair.rest(), 1);
        assertTrue(given.contains(arena.player.getName() + " material:core_mill 1"));
        assertTrue(given.stream().anyMatch(line -> line.contains("vanilla:emerald")));
        assertEquals(1, progress.of(arena.player).number("boss.sample.won"));
        seconds(121);
        assertTrue(lair.busy(), "it can be fought again");
    }
    @Test void everybodyWhoFoughtIsPaidAlone() {
        var friend = arena.friend(5, 5);
        windows((Player) friend.body);
        var guest = arena.friend(6, 5);
        windows((Player) guest.body);
        fightOn();
        win(arena.player, (Player) friend.body);
        seconds(4);
        assertEquals(2, given.stream().filter(line -> line.contains("material:core_mill")).count(), "the guest only watched");
    }
    @Test void aVictoryNobodyClaimsPaysNobody() {
        fightOn();
        cast.boss.health = 0;
        lair.died();
        seconds(4);
        assertFalse(lair.busy());
        assertEquals(List.of(), given);
    }
    @Test void whoLeavesDuringTheSceneIsPaidAtTheDoor() {
        fightOn();
        win(arena.player);
        var quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(arena.player);
        spoils.onQuit(quit);
        assertEquals(1, given.stream().filter(line -> line.contains("core_mill")).count());
        seconds(4);
        assertEquals(1, given.stream().filter(line -> line.contains("core_mill")).count(), "only once");
    }
    @Test void whoDiedInTheLastMomentIsPaidWhenHeStandsAgain() {
        fightOn();
        win(arena.player);
        arena.hero.health = 0;
        seconds(5);
        assertEquals(List.of(), given);
        arena.hero.health = 100;
        seconds(1);
        assertFalse(given.isEmpty());
    }

    // ---- the first victory

    private InventoryClickEvent click(Inventory menu, int slot) {
        var event = mock(InventoryClickEvent.class);
        var view = mock(InventoryView.class);
        when(view.getTopInventory()).thenReturn(menu);
        when(event.getView()).thenReturn(view);
        when(event.getWhoClicked()).thenReturn(arena.player);
        when(event.getRawSlot()).thenReturn(slot);
        return event;
    }
    @Test void theFirstVictoryLetsOneChooseAWeaponOnce() {
        fightOn();
        win(arena.player);
        seconds(4);
        var menu = menus.get(arena.player);
        assertNotNull(menu);
        given.clear();
        var frame = click(menu, 3);
        spoils.onClick(frame);
        verify(frame).setCancelled(true);
        assertEquals(List.of(), given, "the frame is no weapon");
        spoils.onClick(click(menu, 11));
        spoils.onClick(click(menu, 15));
        assertEquals(List.of(), given, "each was only looked at");
        spoils.onClick(click(menu, 15));
        spoils.onClick(click(menu, 11));
        spoils.onClick(click(menu, 11));
        assertEquals(List.of(arena.player.getName() + " weapon:millstone_hammer 1"), given, "one, not both");
        assertTrue(progress.of(arena.player).has("boss.sample.first"));
        seconds(121);
        seconds(3);
        win(arena.player);
        seconds(4);
        assertNull(menus.get(arena.player), "only the first time");
    }
    @Test void whoClosesTheMenuIsAskedAgain() {
        fightOn();
        win(arena.player);
        seconds(4);
        var close = mock(InventoryCloseEvent.class);
        when(close.getInventory()).thenReturn(menus.get(arena.player));
        when(close.getPlayer()).thenReturn(arena.player);
        arena.messages.clear();
        spoils.onClose(close);
        assertTrue(arena.messages.getFirst().contains("武器你還沒挑"));
        arena.messages.clear();
        var join = mock(PlayerJoinEvent.class);
        when(join.getPlayer()).thenReturn(arena.player);
        spoils.onJoin(join);
        assertTrue(arena.messages.getFirst().contains("武器你還沒挑"));
        progress.of(arena.player).mark("boss.sample.first");
        arena.messages.clear();
        spoils.onJoin(join);
        assertEquals(List.of(), arena.messages);
    }
}
