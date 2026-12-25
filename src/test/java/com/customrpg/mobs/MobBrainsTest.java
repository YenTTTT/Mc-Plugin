package com.customrpg.mobs;

import com.customrpg.managers.WorldZoneManager;
import com.customrpg.mobs.ability.Duel;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.utils.SkillDamageGuard;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.entity.*;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** When monsters use what they can do. */
class MobBrainsTest {
    /** One use of an ability as seen from outside. */
    private record Use(Mob mob, String type, long from, long to) {}

    private final Duel duel = new Duel();
    private final Arena arena = duel.arena;
    private MobBrains brains = new MobBrains(arena.plugin, new Random(5));
    private final List<Use> uses = new ArrayList<>();
    private final Map<Mob, Use> running = new LinkedHashMap<>();
    private final List<Mob> watched = new ArrayList<>();

    private static AbilitySpec spec(String type, double every, double near, double far, Object... changes) {
        AbilitySpec usual = Duel.spec(type, changes);
        return new AbilitySpec(type, every, near, far, usual.windup(), usual.damage(), usual.below(), usual.values());
    }
    private static AbilitySpec below(AbilitySpec spec, double share) { return new AbilitySpec(spec.type(), spec.every(), spec.near(), spec.far(), spec.windup(), spec.damage(), share, spec.values()); }
    private Arena.Fighter monster(double x, double z, AbilitySpec... abilities) {
        Arena.Fighter made = arena.monster(Husk.class, EntityType.HUSK, x, z);
        arena.hero.health(1_000_000);
        watched.add((Mob) made.body);
        brains.attach((Mob) made.body, Duel.kind("dummy", Duel.SOLDIER, abilities));
        return made;
    }
    private void run(int ticks) {
        for (int i = 0; i < ticks; i++) {
            arena.tick(1);
            brains.tick();
            // He stays where he is, whoever pushes him: the monsters here cannot follow.
            arena.hero.at = new Location(arena.world, 0, Arena.FLOOR, 0);
            for (Mob mob : watched) {
                String now = brains.doing(mob);
                Use last = running.get(mob);
                if (last != null && now.isEmpty()) { uses.add(new Use(mob, last.type, last.from, arena.now())); running.remove(mob); }
                if (last == null && !now.isEmpty()) running.put(mob, new Use(mob, now, arena.now(), 0));
            }
        }
        assertEquals(List.of(), arena.recorder.failures);
    }
    private EntityDamageByEntityEvent hit(Entity by, Entity victim) {
        EntityDamageByEntityEvent event = mock(EntityDamageByEntityEvent.class);
        when(event.getDamager()).thenReturn(by);
        when(event.getEntity()).thenReturn(victim);
        return event;
    }

    @Test void theFirstAbilityComesAfterOneToThreeSeconds() {
        Set<Long> moments = new HashSet<>();
        for (int seed = 0; seed < 12; seed++) {
            MobBrainsTest other = new MobBrainsTest();
            other.brains = new MobBrains(other.arena.plugin, new Random(seed));
            other.monster(0, 3, spec("cleave", 5, 0, 4));
            other.run(90);
            long first = other.uses.isEmpty() ? other.running.values().iterator().next().from : other.uses.getFirst().from;
            assertTrue(first >= 20 && first <= 70, "after " + first);
            moments.add(first);
        }
        assertTrue(moments.size() > 4, "not everybody at the same moment");
    }
    @Test void pausesBetweenAbilitiesAndKeepsTheirOwnTime() {
        monster(0, 3, spec("cleave", 6, 0, 4), spec("slam", 8, 0, 4), spec("ring", 10, 0, 6), spec("guard", 12, 0, 8));
        run(2400);
        assertTrue(uses.size() >= 20, "only " + uses.size());
        Map<String, Long> last = new HashMap<>();
        Map<String, Integer> count = new HashMap<>();
        for (int i = 0; i < uses.size(); i++) {
            Use use = uses.get(i);
            if (i > 0) {
                long pause = use.from - uses.get(i - 1).to;
                assertTrue(pause >= 30, "pause of " + pause);
                assertNotEquals(uses.get(i - 1).type, use.type, "there was something else to do");
            }
            if (last.containsKey(use.type)) assertTrue(use.from - last.get(use.type) >= switch (use.type) { case "cleave" -> 120; case "slam" -> 160; case "ring" -> 200; default -> 240; }, use.type);
            last.put(use.type, use.from);
            count.merge(use.type, 1, Integer::sum);
        }
        assertEquals(4, count.size());
        assertTrue(Collections.min(count.values()) >= 4, count.toString());
    }
    @Test void aCrowdNeverWindsUpMoreThanTwoHeavyAttacks() {
        for (int i = 0; i < 7; i++) monster(Math.sin(i) * 3, Math.cos(i) * 3, spec("slam", 5, 0, 4), spec("cleave", 5, 0, 4));
        run(1200);
        assertTrue(uses.size() > 40, "only " + uses.size());
        for (Use use : uses) assertTrue(uses.stream().filter(other -> other.from <= use.from && use.from < other.from + 16).count() <= 2, "at " + use.from);
        assertEquals(7, uses.stream().map(Use::mob).distinct().count(), "everybody gets a turn");
    }
    @Test void friendsSideBySideDoNotMultiplyTheHeavyAttacks() {
        Arena.Fighter beside = arena.friend(2, 0), away = arena.friend(20, 0);
        Set<Mob> far = new HashSet<>();
        for (int i = 0; i < 12; i++) {
            double x = i < 8 ? 1 : 20;
            Arena.Fighter made = monster(x + Math.sin(i) * 3, Math.cos(i) * 3, spec("slam", 5, 0, 5), spec("cleave", 5, 0, 5));
            made.memory.put("Target", i >= 8 ? away.body : i % 2 == 0 ? beside.body : arena.player);
            if (i >= 8) far.add((Mob) made.body);
        }
        for (int i = 0; i < 1200; i++) {
            run(1);
            beside.health(1_000_000); away.health(1_000_000);
            beside.at = new Location(arena.world, 2, Arena.FLOOR, 0); away.at = new Location(arena.world, 20, Arena.FLOOR, 0);
        }
        for (boolean there : new boolean[]{false, true}) {
            List<Use> here = uses.stream().filter(use -> far.contains(use.mob) == there).toList();
            assertTrue(here.size() > 40, "only " + here.size());
            for (Use use : here) assertTrue(here.stream().filter(other -> other.from <= use.from && use.from < other.from + 16).count() <= 2, "at " + use.from);
        }
        assertTrue(uses.stream().anyMatch(use -> uses.stream().filter(other -> other.from <= use.from && use.from < other.from + 16).count() > 2), "whoever stands elsewhere has a fight of their own");
    }
    @Test void nothingHappensWithoutSomebodyToFightOrInTowns() {
        AbilitySpec cleave = spec("cleave", 3, 0, 4);
        monster(0, 30, cleave);
        run(300);
        assertTrue(uses.isEmpty() && running.isEmpty(), "too far away");
        Arena.Fighter near = monster(0, 3, cleave);
        WorldZoneManager towns = mock(WorldZoneManager.class);
        when(towns.isSafeZone(any(Location.class))).thenReturn(true);
        when(arena.plugin.getWorldZoneManager()).thenReturn(towns);
        run(300);
        assertTrue(uses.isEmpty() && running.isEmpty(), "in a town");
        when(towns.isSafeZone(any(Location.class))).thenReturn(false);
        run(100);
        assertFalse(uses.isEmpty());
        arena.hero.health = 0;
        run(60);
        int before = uses.size();
        run(300);
        assertEquals(before, uses.size(), "the hero is dead");
        assertTrue(near.body.getAttribute(Attribute.MOVEMENT_SPEED).getModifiers().isEmpty());
    }
    @Test void someThingsNeedLowHealth() {
        Arena.Fighter body = monster(0, 3, below(spec("slam", 3, 0, 4), .5));
        run(300);
        assertTrue(uses.isEmpty());
        body.health = body.maxHealth * .4;
        run(120);
        assertFalse(uses.isEmpty());
    }
    @Test void whoeverIsRootedDoesNotLunge() {
        Arena.Fighter body = monster(0, 5, spec("lunge", 3, 2, 8));
        arena.hub.controls().root(arena.player, body.body, 100);
        run(95);
        assertTrue(uses.isEmpty() && running.isEmpty());
        run(60);
        assertTrue(!uses.isEmpty() || !running.isEmpty());
    }
    @Test void whoeverCannotBeSeenIsNotAimedAt() {
        Arena.Fighter body = monster(0, 3, spec("cleave", 3, 0, 4), spec("banner", 5, 0, 16));
        doReturn(false).when(body.body).hasLineOfSight(any(Entity.class));
        run(240);
        assertEquals(Set.of("banner"), new HashSet<>(uses.stream().map(Use::type).toList()), "behind a wall");
        doReturn(true).when(body.body).hasLineOfSight(any(Entity.class));
        run(160);
        assertTrue(uses.stream().anyMatch(use -> use.type.equals("cleave")));
    }
    @Test void aStunCostsHalfTheWaitingTime() {
        Arena.Fighter body = monster(0, 3, spec("slam", 20, 0, 4));
        while (running.isEmpty()) run(1);
        run(6);
        arena.hub.controls().stun(arena.player, body.body, 20);
        run(2);
        assertEquals(1, uses.size());
        assertEquals(0, arena.hero.taken());
        run(260);
        assertEquals(2, uses.size());
        long wait = uses.get(1).from - uses.get(0).from;
        assertTrue(wait >= 200 && wait <= 215, "waited " + wait);
    }
    @Test void onlyTheFrontOfAShieldCounts() {
        Arena.Fighter body = monster(0, 3, spec("guard", 5, 0, 8));
        Location front = arena.player.getLocation(), behind = front.clone().add(0, 0, 6);
        assertEquals(1, brains.guarded(body.body, front));
        while (running.isEmpty()) run(1);
        run(12);
        assertEquals(.3, brains.guarded(body.body, front), 1e-9);
        assertEquals(1, brains.guarded(body.body, behind), 1e-9);
        assertEquals(1, brains.guarded(arena.foe(3, 3).body, front), "somebody without a mind");
        brains.onStruck(hit(arena.player, body.body));
        run(1);
        EntityDamageByEntityEvent own = hit(body.body, arena.player);
        brains.onHit(own);
        verify(own, never()).setCancelled(true);
    }
    @Test void aWindUpAndAnOrdinaryHitDoNotGoTogether() {
        Arena.Fighter body = monster(0, 3, spec("slam", 20, 0, 4));
        EntityDamageByEntityEvent idle = hit(body.body, arena.player), busy = hit(body.body, arena.player), skill = hit(body.body, arena.player);
        brains.onHit(idle);
        verify(idle, never()).setCancelled(true);
        while (running.isEmpty()) run(1);
        brains.onHit(busy);
        verify(busy).setCancelled(true);
        Player victim = mock(Player.class);
        doAnswer(call -> { brains.onHit(skill); return null; }).when(victim).damage(anyDouble(), any(Entity.class));
        SkillDamageGuard.damage(victim, 5, body.body);
        verify(victim).damage(anyDouble(), any(Entity.class));
        verify(skill, never()).setCancelled(true);
    }
    @Test void deathEndsEverythingButTheLastWords() {
        Arena.Fighter body = monster(0, 2, spec("slam", 20, 0, 4), spec("burst", 120, 0, 48));
        while (running.isEmpty()) run(1);
        run(8);
        arena.kill(body);
        EntityDeathEvent death = mock(EntityDeathEvent.class);
        when(death.getEntity()).thenReturn(body.body);
        brains.onDeath(death);
        run(20);
        assertEquals(0, arena.hero.taken(), "the slam does not come any more");
        run(20);
        assertEquals(1.4, arena.hero.taken(), 1e-9);
        arena.settle(100);
        assertEquals(0, arena.vfx.stats().active());
    }
    @Test void leavingTheWorldCleansUp() {
        Arena.Fighter body = monster(0, 2, below(spec("rage", 120, 0, 32), .9), spec("burst", 120, 0, 48));
        body.health = body.maxHealth * .5;
        run(140);
        assertEquals(1, uses.size());
        assertFalse(body.body.getAttribute(Attribute.MOVEMENT_SPEED).getModifiers().isEmpty());
        brains.shutdown();
        assertTrue(body.body.getAttribute(Attribute.MOVEMENT_SPEED).getModifiers().isEmpty());
        arena.tick(60);
        assertEquals(0, arena.hero.taken(), "it has not been beaten");
        assertEquals(0, arena.vfx.stats().active());
    }
    @Test void aFadedMonsterFromBeforeACrashCanBeSeenAgain() {
        Arena.Fighter made = arena.monster(Husk.class, EntityType.HUSK, 0, 3);
        made.memory.put("Invisible", true);
        brains.attach((Mob) made.body, Duel.kind("dummy", Duel.SOLDIER));
        assertEquals(false, made.memory.get("Invisible"));
    }
}
