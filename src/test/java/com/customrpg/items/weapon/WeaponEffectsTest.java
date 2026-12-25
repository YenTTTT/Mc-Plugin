package com.customrpg.items.weapon;

import com.customrpg.balance.DamagePool;
import com.customrpg.items.weapon.effect.WeaponEffects;
import com.customrpg.managers.WeaponManager;
import com.customrpg.managers.WeaponManager.*;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.talents.runtime.Arena.Fighter;
import org.bukkit.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Every effect does what its sentence says: the numbers here are read from the same effect that writes the sentence. */
class WeaponEffectsTest {
    private final Arena arena = Arena.of(TalentBranch.FIRE);
    private final WeaponManager weapons = Armoury.open(arena.plugin);
    private final WeaponEffects effects = arena.hub.add(new WeaponEffects(arena.hub));
    private final Fighter foe = arena.foe(0, 2.5), second = arena.foe(1.2, 3), far = arena.foe(0, 15);
    private WeaponData weapon;

    private WeaponData wield(EffectKind kind, Object... values) {
        Map<String, Double> numbers = new HashMap<>();
        for (int i = 0; i < values.length; i += 2) numbers.put((String) values[i], ((Number) values[i + 1]).doubleValue());
        weapon = weapons.getWeaponData("star_sword").with(new WeaponTheme(0x8899AA, 0xFFEECC, "iron_block"), WeaponEffect.of(kind, numbers));
        doReturn(weapon).when(weapons).held(any());
        return weapon;
    }
    private void strike(Fighter target, int times) { for (int i = 0; i < times; i++) { effects.landed(arena.player, weapon, target.body); arena.tick(12); } }
    private double less() {
        var event = mock(EntityDamageByEntityEvent.class); double[] damage = {10};
        when(event.getDamage()).thenAnswer(call -> damage[0]); doAnswer(call -> { damage[0] = call.getArgument(0); return null; }).when(event).setDamage(anyDouble());
        effects.mitigate(event, arena.player, foe.body, 10); com.customrpg.utils.TalentMitigation.finish(event);
        return 1 - damage[0] / 10;
    }
    @AfterEach void nothingIsBrokenOrLeftBehind() {
        assertEquals(List.of(), arena.recorder.failures); assertTrue(arena.recorder.unknown.isEmpty(), () -> "" + arena.recorder.unknown);
        assertEquals(0, arena.rejectedModels); assertEquals(0, far.taken(), 1e-9);
        arena.hub.cancel(arena.player); arena.tick(30); assertEquals(0, arena.vfx.stats().active());
    }

    @Test void burningIsItsOwnDamageAndIsRenewedNotStacked() {
        wield(EffectKind.BURN, "power", .3, "seconds", 3); strike(foe, 1); arena.tick(80);
        assertEquals(.3, foe.taken(DamagePool.DOT), 1e-9); assertTrue(arena.ignited.isEmpty(), "it does not rely on vanilla fire");
        foe.hits.clear(); strike(foe, 5); arena.tick(80); assertEquals(.6, foe.taken(), .101);
    }
    @Test void theSixthShotBurstsLikeAFirework() {
        wield(EffectKind.BURN, "power", .05, "seconds", 2, "burst", 6, "burst-power", .15, "burst-radius", 2.5); strike(foe, 5); assertEquals(0, second.taken()); strike(foe, 1); assertEquals(.15, second.taken(), 1e-9);
    }
    @Test void frostHoldsEveryThird() { wield(EffectKind.FROST, "every", 3, "seconds", 1); strike(foe, 2); assertFalse(arena.hub.controls().stunned(foe.body)); strike(foe, 1); assertTrue(arena.hub.controls().stunned(foe.body)); }
    @Test void lightningLooksForSomebodyElseFirst() {
        wield(EffectKind.SHOCK, "every", 3, "power", .22, "range", 5); strike(foe, 3); assertEquals(.22, second.taken(), 1e-9); assertEquals(0, foe.taken());
        arena.kill(second); strike(foe, 3); assertEquals(.22, foe.taken(), 1e-9);
    }
    @Test void woundsHealWorse() { wield(EffectKind.BLEED, "power", .3, "seconds", 3, "wither", .3); strike(foe, 1); assertEquals(.7, arena.hub.controls().healing(foe.body), 1e-9); arena.tick(70); assertEquals(.3, foe.taken(), 1e-9); }
    @Test void venomStacksAndSpreads() {
        wield(EffectKind.VENOM, "power", .09, "seconds", 3, "stacks", 3, "spread", 4); strike(foe, 1); assertTrue(second.taken() == 0); arena.tick(80);
        assertEquals(.09, foe.taken(), 1e-9); assertEquals(.09, second.taken(), 1e-9); foe.hits.clear(); strike(foe, 6); arena.tick(100); assertEquals(.27, foe.hits.reversed().stream().limit(3).mapToDouble(Arena.Hit::k).sum(), 1e-9);
    }
    @Test void harvestHeals() { wield(EffectKind.LEECH, "heal", .02); arena.hero.health = 50; strike(foe, 2); assertEquals(54, arena.hero.health, 1e-9); }
    @Test void everyFourthEchoesWithinTheAllowanceForExtraDamage() { wield(EffectKind.ECHO, "every", 4, "power", .25); strike(foe, 3); assertEquals(0, foe.taken()); strike(foe, 1); assertEquals(.25, foe.taken(DamagePool.PROC), 1e-9); }
    @Test void cleavingTakesOneNeighbour() { wield(EffectKind.CLEAVE, "radius", 2.5, "targets", 1, "power", .06); Fighter third = arena.foe(-1.8, 3.2); strike(foe, 1); assertEquals(.06, second.taken() + third.taken(), 1e-9); assertEquals(0, foe.taken()); }
    @Test void aBackIsAWeakness() {
        wield(EffectKind.BACKSTAB, "power", .1); strike(foe, 1); assertEquals(0, foe.taken());
        foe.at.setYaw(0); strike(foe, 1); assertEquals(.1, foe.taken(), 1e-9);
    }
    @Test void theLastQuarterIsHarder() { wield(EffectKind.EXECUTE, "below", .25, "power", .2); foe.health(1000); strike(foe, 1); assertEquals(0, foe.taken()); foe.health = 200; strike(foe, 1); assertEquals(.2, foe.taken(), 1e-9); }
    @Test void momentumBelongsToOneTargetAndEnds() {
        wield(EffectKind.MOMENTUM, "power", .01, "stacks", 5, "speed", .1); strike(foe, 6); assertEquals(.15, foe.taken(), 1e-9);
        var speed = arena.player.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED); assertEquals(.275, speed.getValue(), 1e-9); strike(foe, 1); assertEquals(.2, foe.taken(), 1e-9);
        strike(second, 1); assertEquals(0, second.taken()); assertEquals(.25, speed.getValue(), 1e-9);
    }
    @Test void everyThirteenthRings() { wield(EffectKind.TOLL, "every", 13, "radius", 5, "power", 1); strike(foe, 12); assertEquals(0, second.taken()); strike(foe, 1); assertEquals(1, foe.taken(), 1e-9); assertEquals(1, second.taken(), 1e-9); }
    @Test void theFirstHitAfterARestIsSofter() { wield(EffectKind.GUARD, "rest", 6, "less", .3); arena.tick(1); assertEquals(.3, less(), 1e-9); assertEquals(0, less(), 1e-9); arena.tick(120); assertEquals(.3, less(), 1e-9); }
    @Test void aFallIsNoBlow() {
        wield(EffectKind.GUARD, "rest", 6, "less", .3); arena.tick(1); org.bukkit.entity.LivingEntity nobody = null;
        effects.mitigate(mock(org.bukkit.event.entity.EntityDamageEvent.class), arena.player, nobody, 10); assertEquals(.3, less(), 1e-9, "it was not used up");
        arena.tick(100); effects.mitigate(mock(org.bukkit.event.entity.EntityDamageEvent.class), arena.player, nobody, 10); arena.tick(20); assertEquals(.3, less(), 1e-9, "and it came back in time");
    }
    @Test void theBannerTurns() { wield(EffectKind.FACES, "every", 4, "power", .15, "less", .12); strike(foe, 4); assertEquals(.6, foe.taken(), 1e-9); assertEquals(.12, less(), 1e-9); strike(foe, 4); assertEquals(.6, foe.taken(), 1e-9); assertEquals(0, less(), 1e-9); }
    @Test void aCrowdHelps() { wield(EffectKind.CROWD, "range", 6, "power", .02, "most", 5); strike(foe, 1); assertEquals(.04, foe.taken(), 1e-9); }
    @Test void twelvePiecesMakeACrown() {
        wield(EffectKind.SHARDS, "every", 1, "power", .01, "radius", 4.5, "strike", .8); strike(foe, 11); assertEquals(0, second.taken()); strike(foe, 1); assertEquals(.8, second.taken(), 1e-9); assertEquals(.8 + .66, foe.taken(), 1e-9); strike(foe, 1); assertEquals(1.46, foe.taken(), 1e-9);
    }
    @Test void angerGrowsWithWounds() { wield(EffectKind.FURY, "power", .2); strike(foe, 1); assertEquals(0, foe.taken()); arena.hero.health = 25; strike(foe, 1); assertEquals(.15, foe.taken(), 1e-9); }
    @Test void theTenthHitHasAPrice() { wield(EffectKind.PACT, "every", 10, "cost", .02, "power", .7); strike(foe, 10); assertEquals(98, arena.hero.health, 1e-9); assertEquals(.7, foe.taken(), 1e-9); }
    @Test void theLanternGoesToTheWeakestFriend() {
        wield(EffectKind.LIGHT, "every", 3, "heal", .02, "range", 12); Fighter friend = arena.friend(-3, 0); friend.health = 40; arena.hero.health = 20; strike(foe, 3); assertEquals(42, friend.health, 1e-9); assertEquals(20, arena.hero.health); friend.health = 100; strike(foe, 3); assertEquals(22, arena.hero.health, 1e-9);
    }
    @Test void honeyHoldsAndStringsTakeTurns() {
        wield(EffectKind.STICKY, "slow", .2, "seconds", 2); strike(foe, 3); assertEquals(.2, arena.hub.controls().slowed(foe.body), 1e-9);
        wield(EffectKind.TRIO, "slow", .25, "power", .2, "fire", .3, "seconds", 3); strike(second, 1); assertEquals(.25, arena.hub.controls().slowed(second.body), 1e-9); strike(second, 1); assertEquals(.2, second.taken(), 1e-9); strike(second, 1); arena.tick(80); assertEquals(.5, second.taken(), 1e-9);
    }
    @Test void staggerHitsPierceAndHunterAddTheirShare() {
        wield(EffectKind.STAGGER, "every", 4, "push", .5, "power", .3, "clang", 1); strike(foe, 4); assertEquals(.3, foe.taken(), 1e-9); assertTrue(foe.at.getZ() > 2.7); foe.hits.clear();
        wield(EffectKind.PIERCE, "armor", .5, "every", 5, "power", .22); strike(foe, 5); assertEquals(.22, foe.taken(), 1e-9); foe.hits.clear();
        weapon = weapons.getWeaponData("star_axe"); strike(foe, 1); assertEquals(0, foe.taken(), "a zombie is no plant");
    }
    @Test void theChickPecksForItsTime() { wield(EffectKind.CHICK, "every", 8, "seconds", 6, "power", .6); strike(foe, 8); arena.tick(160); assertEquals(.6, foe.taken() + second.taken(), .15); }
    @Test void mana() { var mana = mock(com.customrpg.managers.ManaManager.class); when(arena.plugin.getManaManager()).thenReturn(mana); wield(EffectKind.MANA, "every", 3, "mana", 4); strike(foe, 3); verify(mana).restoreMana(arena.player, 4); }
    @Test void friendsAndAnotherWeaponAreLeftAlone() {
        Fighter friend = arena.friend(.5, 2.8); wield(EffectKind.TOLL, "every", 2, "radius", 5, "power", .5); strike(foe, 1); wield(EffectKind.ECHO, "every", 2, "power", .2);
        weapon = weapons.getWeaponData("star_scythe"); strike(foe, 1); assertEquals(.06, second.taken(), 1e-9); assertEquals(0, friend.taken());
    }
    @Test void onlyEnemiesPayTaxes() {
        wield(EffectKind.TAX, "chance", .3);
        try (var made = mockConstruction(org.bukkit.inventory.ItemStack.class)) {
            for (int i = 0; i < 60; i++) { arena.kill(arena.monster(org.bukkit.entity.Cow.class, org.bukkit.entity.EntityType.COW, 0, 4)); arena.tick(3); } assertEquals(0, arena.drops.size());
            for (int i = 0; i < 60; i++) { arena.kill(arena.foe(0, 4)); arena.tick(3); } assertTrue(arena.drops.size() > 0 && arena.drops.size() < 60, "" + arena.drops.size());
        }
    }
    @Test void enemyArrowsStopAtAScreen() {
        boolean[] struck = {false};
        var cast = arena.hub.all(); assertNotNull(cast);
        arena.combat.launch(new Location(arena.world, 0, 65, 8), new org.bukkit.util.Vector(0, 0, -.5)).onHit((missile, player) -> struck[0] = true);
        arena.tick(4); arena.combat.stopMissiles(at -> at.getZ() < 7); arena.tick(30); assertFalse(struck[0]);
    }
}
