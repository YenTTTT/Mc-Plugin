package com.customrpg.listeners;

import com.customrpg.mobs.*;
import com.customrpg.rewards.MobSlainEvent;
import org.bukkit.Material;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.*;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Whom our monsters hunt, and what cannot harm, change or move them. */
class MobListenerTest {
    public static final class Witness implements Listener {
        final List<MobSlainEvent> kills = new ArrayList<>();
        @EventHandler public void onSlain(MobSlainEvent event) { kills.add(event); }
    }
    private final Field field = new Field();
    private final Field.Creature hero = field.join(0, 0);
    private final Field.Creature scout = field.spawn("faceless_scout", 5, 5, 5), zombie = field.wild(Zombie.class, 8, 8);
    private final Witness witness = new Witness();
    {
        field.listen(witness);
        field.listen(new MobListener(field.plugin, field.mobs, new MobRewards(field.plugin)));
    }
    private boolean hunts(Entity hunter, LivingEntity prey) {
        var event = new EntityTargetLivingEntityEvent(hunter, prey, EntityTargetEvent.TargetReason.CLOSEST_ENTITY);
        field.call(event);
        return !event.isCancelled();
    }
    /** Calls an event of which only what matters is known, and tells whether somebody stopped it. */
    private boolean stopped(Event event) {
        boolean[] cancelled = {false};
        when(((Cancellable) event).isCancelled()).thenAnswer(call -> cancelled[0]);
        doAnswer(call -> cancelled[0] = call.getArgument(0)).when((Cancellable) event).setCancelled(anyBoolean());
        field.call(event);
        return cancelled[0];
    }
    private boolean hurts(Field.Creature victim, DamageCause cause) {
        var event = mock(EntityDamageEvent.class);
        when(event.getEntity()).thenReturn(victim.body);
        when(event.getCause()).thenReturn(cause);
        return !stopped(event);
    }
    private Entity shotOf(Entity shooter) {
        var arrow = mock(Arrow.class);
        when(arrow.getShooter()).thenReturn((org.bukkit.projectiles.ProjectileSource) shooter);
        return arrow;
    }

    @Test void theyHuntPlayersAndTheirCompanionsOnly() {
        var golem = field.wild(IronGolem.class, 3, 3);
        var villager = field.wild(Villager.class, 3, 4);
        var dog = field.wild(Wolf.class, 3, 5);
        assertTrue(hunts(scout.body, hero.player()));
        for (var other : List.of(golem, villager, dog, zombie)) assertFalse(hunts(scout.body, (LivingEntity) other.body), other.type.getSimpleName());
        for (var other : List.of(golem, dog, zombie)) assertFalse(hunts(other.body, (LivingEntity) scout.body), other.type.getSimpleName());
        dog.memory.put("Tamed", true);
        assertTrue(hunts(scout.body, (LivingEntity) dog.body));
        assertTrue(hunts(dog.body, (LivingEntity) scout.body));
        assertTrue(hunts(zombie.body, (LivingEntity) villager.body), "The rest of the world goes on");
    }
    @Test void somebodyPatientBeginsNoFightButAnswersOne() {
        var dummy = field.spawn("straw_dummy", 6, 6, 1);
        for (var why : EntityTargetEvent.TargetReason.values()) {
            var event = new EntityTargetLivingEntityEvent(dummy.body, hero.player(), why);
            field.call(event);
            assertEquals(why != EntityTargetEvent.TargetReason.TARGET_ATTACKED_ENTITY && why != EntityTargetEvent.TargetReason.CUSTOM, event.isCancelled(), why.name());
        }
    }
    @Test void onlyPlayersAndTheirCompanionsCanHarmThem() {
        var dog = field.wild(Wolf.class, 3, 5);
        var other = field.spawn("faceless_slinger", 6, 6, 5);
        assertFalse(field.hit(hero.body, scout, 1).isCancelled());
        assertFalse(field.hit(shotOf(hero.body), scout, 1).isCancelled());
        for (var source : List.of(zombie.body, dog.body, other.body, shotOf(other.body))) assertTrue(field.hit(source, scout, 1).isCancelled());
        dog.memory.put("Tamed", true);
        assertFalse(field.hit(dog.body, scout, 1).isCancelled());
        assertFalse(field.hit(scout.body, hero, 1).isCancelled());
        assertFalse(field.hit(dog.body, zombie, 1).isCancelled());
    }
    @ParameterizedTest @EnumSource(value = DamageCause.class, names = {"FIRE", "FIRE_TICK", "LAVA", "HOT_FLOOR", "CAMPFIRE", "CONTACT", "FREEZE", "DROWNING", "DRYOUT", "CRAMMING", "SUFFOCATION"})
    void theirHomeDoesNotHurtThem(DamageCause cause) {
        assertFalse(hurts(scout, cause));
        assertTrue(hurts(zombie, cause));
    }
    @Test void theyStillFallAndCanBeHurtByMagic() {
        for (var cause : List.of(DamageCause.FALL, DamageCause.VOID, DamageCause.MAGIC, DamageCause.CUSTOM, DamageCause.KILL)) assertTrue(hurts(scout, cause), cause.name());
    }

    @Test void anOrdinaryArrowCarriesNoPotion() {
        for (var shooter : List.of(scout, zombie)) {
            var arrow = mock(Arrow.class);
            var event = mock(EntityShootBowEvent.class);
            when(event.getEntity()).thenReturn((LivingEntity) shooter.body);
            when(event.getProjectile()).thenReturn(arrow);
            field.call(event);
            verify(arrow, times(shooter == scout ? 1 : 0)).clearCustomEffects();
        }
    }
    @Test void anOrdinaryHitDoesNotIgnite() {
        for (var source : List.of(scout, zombie)) {
            var event = mock(EntityCombustByEntityEvent.class);
            when(event.getCombuster()).thenReturn(source.body);
            assertEquals(source == scout, stopped(event));
        }
    }
    @Test void aBiteIsNoPoisonUnlessAnAbilitySaysSo() {
        var friend = field.join(1, 0);
        field.hit(scout.body, hero, 1);
        assertTrue(effect(hero, EntityPotionEffectEvent.Cause.ATTACK));
        assertFalse(effect(hero, EntityPotionEffectEvent.Cause.PLUGIN));
        assertFalse(effect(friend, EntityPotionEffectEvent.Cause.ATTACK));
        field.tick(1);
        assertFalse(effect(hero, EntityPotionEffectEvent.Cause.ATTACK));
        field.hit(zombie.body, hero, 1);
        assertFalse(effect(hero, EntityPotionEffectEvent.Cause.ATTACK));
    }
    private boolean effect(Field.Creature victim, EntityPotionEffectEvent.Cause cause) {
        var event = mock(EntityPotionEffectEvent.class);
        when(event.getEntity()).thenReturn(victim.body);
        when(event.getCause()).thenReturn(cause);
        return stopped(event);
    }

    @Test void theyStayWhatTheyAreAndWhereTheyAre() {
        for (var creature : List.of(scout, zombie)) {
            boolean ours = creature == scout;
            var transform = mock(EntityTransformEvent.class);
            when(transform.getEntity()).thenReturn(creature.body);
            assertEquals(ours, stopped(transform));
            var ride = mock(VehicleEnterEvent.class);
            when(ride.getEntered()).thenReturn(creature.body);
            assertEquals(ours, stopped(ride));
            var dig = mock(EntityChangeBlockEvent.class);
            when(dig.getEntity()).thenReturn(creature.body);
            assertEquals(ours, stopped(dig));
            var blast = mock(EntityExplodeEvent.class);
            when(blast.getEntity()).thenReturn(creature.body);
            when(blast.blockList()).thenReturn(new ArrayList<>(List.of(mock(org.bukkit.block.Block.class))));
            assertFalse(stopped(blast), "The bang may stay");
            assertEquals(ours, blast.blockList().isEmpty());
        }
    }
    @Test void slimesDoNotSplit() {
        var ours = field.spawn("meadow_slime", 9, 9, 3);
        for (var slime : List.of(ours, field.wild(Slime.class, 3, 3))) {
            var event = mock(SlimeSplitEvent.class);
            when(event.getEntity()).thenReturn((Slime) slime.body);
            assertEquals(slime == ours, stopped(event));
        }
    }
    /** A bone, a piece of meat, a lead or a name tag: whatever is held out to it, the hollow wolf does not care. */
    @Test void nobodyTamesFeedsOrNamesThem() {
        var dog = field.wild(Wolf.class, 3, 3);
        for (var touched : List.of(field.spawn("hollow_wolf", 12, 12, 36), scout, field.spawn("honey_slime", 9, 12, 3), dog)) {
            var event = mock(PlayerInteractEntityEvent.class);
            when(event.getRightClicked()).thenReturn(touched.body);
            assertEquals(touched != dog, stopped(event));
        }
    }

    @Test void deathLeavesNothingOfVanillaAndIsToldOnce() {
        var death = field.kill(scout, hero.player());
        assertTrue(death.getDrops().isEmpty());
        assertEquals(0, death.getDroppedExp());
        assertEquals(1, witness.kills.size());
        var kill = witness.kills.getFirst();
        assertEquals(List.of("faceless_scout", "NORMAL", 5, hero.player()), List.of(kill.id(), kill.tier(), kill.level(), kill.killer()));
        assertEquals(List.of(Material.ROTTEN_FLESH), field.kill(zombie, hero.player()).getDrops().stream().map(org.bukkit.inventory.ItemStack::getType).toList());
        assertEquals(1, witness.kills.size());
    }
    @Test void aMonsterDrivenOverACliffBelongsToWhoeverFoughtIt() {
        var helper = field.join(2, 2);
        field.hit(hero.body, scout, 3);
        field.hit(helper.body, scout, 8);
        field.kill(scout, null);
        assertEquals(helper.player(), witness.kills.getFirst().killer());
        assertEquals(List.of(helper.player(), hero.player()), witness.kills.getFirst().fighters());
        field.kill(field.spawn("mill_rat", 6, 6, 3), null);
        assertEquals(1, witness.kills.size(), "Nobody did that");
    }
    @Test void whoLeavesIsPaidFirst() {
        field.kill(scout, hero.player());
        var quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(hero.player());
        field.call(quit);
        assertTrue(field.experience.get(hero.id) > 0);
    }
}
