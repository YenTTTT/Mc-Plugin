package com.customrpg.items.weapon.attack;

import com.customrpg.balance.*;
import com.customrpg.items.weapon.Armoury;
import com.customrpg.items.weapon.art.WeaponArts;
import com.customrpg.items.weapon.effect.WeaponEffects;
import com.customrpg.managers.*;
import com.customrpg.managers.WeaponManager.WeaponData;
import com.customrpg.players.PlayerStats;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.testing.TestItems;
import com.customrpg.utils.SkillDamageGuard;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.junit.jupiter.api.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Bolts, bullets and blows, and which click releases what. */
class AttacksTest {
    private final Arena arena = Arena.of(TalentBranch.FIRE);
    private final WeaponManager weapons = Armoury.open(arena.plugin);
    private final WeaponEffects effects = mock(WeaponEffects.class);
    private final Shots shots = arena.hub.add(new Shots(arena.hub, effects));
    private final WeaponArts arts = mock(WeaponArts.class);
    private final ItemStack item = TestItems.of(Material.IRON_SWORD, 1);
    private final PlayerStats stats = new PlayerStats();
    private final CombatBalance.Attack attack = new CombatBalance.Attack(25, 100, 1, 25, 0, 1.5, InitialBalanceModel.Weapon.STAFF, 0);
    private final Player clicker = mock(Player.class);
    private WeaponClicks clicks;

    @BeforeEach void setUp() {
        stats.setLevel(60);
        when(arena.balance.calculate(any(), any(), anyDouble(), anyDouble())).thenReturn(attack);
        when(arena.balance.calculate(any(), any(), anyDouble(), anyDouble(), any())).thenReturn(attack);
        doAnswer(call -> { SkillDamageGuard.damage(call.getArgument(0), 25, call.getArgument(1)); return null; }).when(arena.balance).basicDamage(any(), any(), any());
        var manager = mock(PlayerStatsManager.class); when(manager.getStats(any(Player.class))).thenReturn(stats); when(manager.isDataAvailable(any())).thenReturn(true);
        when(arena.plugin.getPlayerStatsManager()).thenReturn(manager);
        when(clicker.getUniqueId()).thenReturn(java.util.UUID.randomUUID()); when(clicker.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(clicker.getInventory()).thenReturn(mock(PlayerInventory.class));
    }
    private WeaponData weapon(String id) { WeaponData weapon = weapons.getWeaponData(id); doReturn(weapon).when(weapons).weapon(item); return weapon; }
    private PlayerInteractEvent click(Action action) {
        var event = mock(PlayerInteractEvent.class); when(event.getItem()).thenReturn(item); when(event.getAction()).thenReturn(action); when(event.getHand()).thenReturn(EquipmentSlot.HAND);
        when(event.getPlayer()).thenReturn(clicker); when(event.useItemInHand()).thenReturn(Event.Result.DEFAULT);
        clicks.onClick(event); return event;
    }

    @Test void aBoltFliesToTheFirstEnemyAndPassesFriendsAndVillagers() {
        Fighter friend = arena.friend(0, 3), villager = arena.monster((Class) Villager.class, EntityType.VILLAGER, 0, 5), foe = arena.foe(0, 9), behind = arena.foe(0, 11);
        shots.bolt(arena.player, item, weapon("ring_staff")); arena.tick(3); assertEquals(0, foe.taken(), "it has to get there first");
        arena.tick(12); assertEquals(.25, foe.taken(), 1e-9); assertEquals(0, friend.taken() + villager.taken() + behind.taken());
        verify(effects, times(1)).landed(eq(arena.player), any(), eq(foe.body));
    }
    @Test void aWallStopsIt() { Fighter foe = arena.foe(0, 9); arena.wall(-3, 5, 3, 6, 4); shots.bolt(arena.player, item, weapon("ring_staff")); arena.tick(30); assertEquals(0, foe.taken()); assertEquals(0, arena.vfx.stats().active()); }
    @Test void everyStaffAndGunHasItsColours() {
        arena.foe(0, 9);
        for (String id : weapons.getWeaponKeys()) {
            WeaponData weapon = weapon(id);
            switch (weapon.getCategory()) { case STAFF -> shots.bolt(arena.player, item, weapon); case FIREARM -> shots.bullet(arena.player, item, weapon); default -> { continue; } }
            arena.tick(25);
        }
        assertEquals(List.of(), arena.recorder.failures); assertTrue(arena.recorder.unknown.isEmpty(), () -> "" + arena.recorder.unknown); assertEquals(0, arena.rejectedModels);
    }
    @Test void aHeldButtonKeepsTheRateOfTheWeapon() {
        Fighter foe = arena.foe(0, 3); WeaponData staff = weapon("ring_staff");
        for (int i = 0; i < 100; i++) { shots.bolt(arena.player, item, staff); arena.tick(4); }
        assertEquals(20 * 1.4, foe.hits.size(), 1.5);
    }
    @Test void bulletsStrikeAtOnceAndMeetOnlyEnemies() {
        Fighter friend = arena.friend(0, 3), foe = arena.foe(0, 9); shots.bullet(arena.player, item, weapon("gun_dwarf")); assertEquals(.25, foe.taken(), 1e-9); assertEquals(0, friend.taken());
        shots.bullet(arena.player, item, weapon("gun_dwarf")); assertEquals(1, foe.hits.size(), "one shot a second");
    }
    @Test void eachCategoryUsesItsOwnClick() {
        Shots fired = mock(Shots.class); clicks = new WeaponClicks(arena.plugin, weapons, fired, arts);
        WeaponData gun = weapon("gun_dwarf"); click(Action.LEFT_CLICK_AIR); verify(fired).bullet(clicker, item, gun);
        var right = click(Action.RIGHT_CLICK_AIR); verify(right).setUseItemInHand(Event.Result.DENY); verify(fired, times(1)).bullet(any(), any(), any());
        WeaponData staff = weapon("star_staff"); var bolt = click(Action.RIGHT_CLICK_AIR); verify(fired).bolt(clicker, item, staff); verify(bolt, atLeastOnce()).setUseItemInHand(Event.Result.DENY);
        when(clicker.isSneaking()).thenReturn(true); click(Action.RIGHT_CLICK_AIR); verify(arts).use(clicker, staff); verify(fired, times(1)).bolt(clicker, item, staff); when(clicker.isSneaking()).thenReturn(false);
        weapon("star_sword"); click(Action.LEFT_CLICK_AIR); verify(fired, times(1)).bullet(any(), any(), any());
        weapon("star_bow"); var draw = click(Action.RIGHT_CLICK_AIR); verify(draw, never()).setUseItemInHand(any());
    }
    @Test void aBowReleasesItsSkillWhateverTheLeftClickMeets() {
        clicks = new WeaponClicks(arena.plugin, weapons, mock(Shots.class), arts); WeaponData bow = weapon("rotheart_bow");
        click(Action.LEFT_CLICK_AIR); verify(arts).use(clicker, bow);
        click(Action.LEFT_CLICK_BLOCK); verify(arts, times(1)).use(any(), any()); // a builder breaks a block
        when(clicker.getGameMode()).thenReturn(GameMode.ADVENTURE); click(Action.LEFT_CLICK_BLOCK); verify(arts, times(2)).use(clicker, bow);
        var bag = mock(PlayerInventory.class); when(clicker.getInventory()).thenReturn(bag); when(bag.getItemInMainHand()).thenReturn(item);
        var blow = mock(EntityDamageByEntityEvent.class); when(blow.getDamager()).thenReturn(clicker);
        clicks.onButt(blow); verify(blow).setCancelled(true); verify(arts, times(3)).use(clicker, bow);
    }
    @Test void doorsAndConversationsComeFirst() {
        Shots fired = mock(Shots.class); clicks = new WeaponClicks(arena.plugin, weapons, fired, arts); weapon("star_staff");
        var talk = mock(PlayerInteractEntityEvent.class); when(talk.getPlayer()).thenReturn(clicker); when(talk.getRightClicked()).thenReturn(mock(Villager.class));
        clicks.onTalk(talk); click(Action.RIGHT_CLICK_AIR); verifyNoInteractions(fired);
        when(arena.server.getCurrentTick()).thenReturn(10); click(Action.RIGHT_CLICK_AIR); verify(fired).bolt(any(), any(), any());
    }
    @Test void aWeaponTooHeavyDoesNotStrike() {
        var hits = new WeaponHits(arena.plugin, weapons, effects); weapon("truce_sword"); stats.setLevel(10);
        var bag = mock(PlayerInventory.class); when(clicker.getInventory()).thenReturn(bag); when(bag.getItemInMainHand()).thenReturn(item); when(clicker.getAttackCooldown()).thenReturn(1f);
        var event = mock(EntityDamageByEntityEvent.class); when(event.getDamager()).thenReturn(clicker); when(event.getEntity()).thenReturn(arena.foe(0, 2).body);
        hits.onBlow(event); verify(event).setCancelled(true); stats.setLevel(52); hits.onBlow(event); verify(event).setDamage(25);
    }
}
