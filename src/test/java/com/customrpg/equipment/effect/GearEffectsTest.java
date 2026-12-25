package com.customrpg.equipment.effect;

import com.customrpg.balance.DamagePool;
import com.customrpg.crown.CrownData;
import com.customrpg.equipment.*;
import com.customrpg.managers.*;
import com.customrpg.mobs.*;
import com.customrpg.mobs.combat.*;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.*;
import com.customrpg.talents.runtime.Arena.Fighter;
import com.customrpg.testing.TestItems;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.*;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Every effect does what its sentence says, with the numbers of the real files. An ordinary blow here is worth .2 seconds. */
class GearEffectsTest {
    private static final EquipmentCatalog REAL = EquipmentCatalog.load(Path.of("src/main/resources"));
    private static final double BLOW = .2, LITTLE = 1e-6;
    private final Arena arena = Arena.of(TalentBranch.FIRE);
    private double dice = 1;
    private final GearEffects gear = arena.hub.add(new GearEffects(arena.hub, () -> dice));
    private final Fighter foe = arena.foe(0, 2.5), second = arena.foe(1.2, 3), far = arena.foe(0, 40);
    private final Player p = arena.player;
    private final MobManager mobs = mock(MobManager.class);

    @BeforeEach void world() { when(arena.plugin.getMobManager()).thenReturn(mobs); }
    private GearEffect wear(String... origins) {
        Map<String, GearEffect> all = new LinkedHashMap<>();
        GearEffect last = null;
        for (String origin : origins) all.put(origin, last = effect(origin));
        gear.wear(p, all);
        arena.tick(1);
        return last;
    }
    private static GearEffect effect(String origin) {
        if (origin.endsWith(".2")) return REAL.sets().get(origin.substring(0, origin.length() - 2)).two();
        if (origin.endsWith(".4")) return REAL.sets().get(origin.substring(0, origin.length() - 2)).four();
        return REAL.items().get(origin).getPassive();
    }
    private double basic(Fighter target) { double before = target.taken(); arena.basic(target); arena.tick(2); return target.taken() - before; }
    private EntityDamageEvent blow(LivingEntity from, DamageCause cause, double amount) {
        EntityDamageEvent event = from == null ? mock(EntityDamageEvent.class) : mock(EntityDamageByEntityEvent.class);
        double[] damage = {amount};
        boolean[] cancelled = {false};
        when(event.getDamage()).thenAnswer(call -> damage[0]); when(event.getFinalDamage()).thenAnswer(call -> damage[0]);
        when(event.getCause()).thenReturn(cause); when(event.getEntity()).thenReturn(p);
        doAnswer(call -> { damage[0] = call.getArgument(0); return null; }).when(event).setDamage(anyDouble());
        doAnswer(call -> { cancelled[0] = call.getArgument(0); return null; }).when(event).setCancelled(anyBoolean());
        when(event.isCancelled()).thenAnswer(call -> cancelled[0]);
        return event;
    }
    /** The share of a plain blow from the foe that does not arrive. */
    private double less() { return less(foe.body, DamageCause.ENTITY_ATTACK); }
    private double less(LivingEntity from, DamageCause cause) {
        var event = blow(from, cause, 10);
        gear.mitigate(event, p, from, 10);
        TalentMitigation.finish(event);
        return event.isCancelled() ? 1 : 1 - event.getDamage() / 10;
    }
    private void hunted(Fighter target, MobKind.Tier tier) {
        MobKind kind = mock(MobKind.class);
        when(kind.tier()).thenReturn(tier); when(mobs.getCustomMobKey(target.body)).thenReturn(tier.name()); when(mobs.getMobData(tier.name())).thenReturn(kind);
    }
    private double speed() { return p.getAttribute(Attribute.MOVEMENT_SPEED).getValue() / .25 - 1; }
    private void use(boolean ultimate) {
        var talent = mock(com.customrpg.talents.Talent.class);
        when(talent.ultimate()).thenReturn(ultimate); when(talent.cooldown()).thenReturn(100.0); when(talent.id()).thenReturn("big");
        gear.casted(p, talent);
        arena.tick(2);
    }
    @AfterEach void nothingIsBrokenOrLeftBehind() {
        assertEquals(List.of(), arena.recorder.failures); assertTrue(arena.recorder.unknown.isEmpty(), () -> "" + arena.recorder.unknown);
        assertEquals(0, arena.rejectedModels); assertEquals(0, arena.rejectedSamples); assertEquals(0, far.taken(), LITTLE);
        gear.wear(p, Map.of()); arena.hub.cancel(p); arena.tick(50);
        assertEquals(0, speed(), LITTLE); assertEquals(0, p.getAttribute(Attribute.KNOCKBACK_RESISTANCE).getValue(), LITTLE); assertEquals(1, arena.hub.haste(p), LITTLE);
        assertEquals(0, arena.vfx.stats().active());
    }

    // ---- sets

    @Test void starPeopleWalkFasterUntilSomebodyFights() {
        wear("star.2"); assertEquals(.08, speed(), LITTLE);
        arena.basic(foe); arena.tick(2); assertEquals(0, speed(), LITTLE);
        arena.tick(165); assertEquals(.08, speed(), LITTLE);
    }
    @Test void theLampIsLitOnceWhenItGetsDark() {
        wear("star.4"); arena.hurt(foe, 60); arena.tick(2); assertEquals(0, arena.hero.absorption);
        arena.hurt(foe, 20); arena.tick(2); assertEquals(15, arena.hero.absorption, LITTLE);
        arena.hero.absorption = 0; arena.hurt(foe, 5); arena.tick(2); assertEquals(0, arena.hero.absorption);
        arena.tick(1200); arena.hurt(foe, 1); arena.tick(2); assertEquals(15, arena.hero.absorption, LITTLE);
    }
    @Test void takingItOffAndOnDoesNotLightTheLampAgain() {
        wear("star.4"); arena.hurt(foe, 80); arena.tick(2); arena.tick(200); assertEquals(0, arena.hero.absorption);
        gear.wear(p, Map.of()); wear("star.4"); arena.hurt(foe, 1); arena.tick(2); assertEquals(0, arena.hero.absorption);
    }
    @Test void millersAreTough() { wear("mill.2"); assertEquals(.04, less(), LITTLE); assertEquals(0, less(null, DamageCause.FALL), LITTLE); }
    @Test void nobodyIsInTheArmour() { wear("mill.4"); assertEquals(0, less(), LITTLE); dice = .01; assertEquals(1, less(), LITTLE); assertEquals(0, less(null, DamageCause.FALL)); }
    @Test void blessedHealingGivesMoreToBothSides() {
        wear("dawn_oath.2"); assertEquals(1.05, gear.helping(p), LITTLE);
        var heal = mock(EntityRegainHealthEvent.class); when(heal.getEntity()).thenReturn(p); when(heal.getAmount()).thenReturn(10.0);
        gear.onHeal(heal); verify(heal).setAmount(10.5);
    }
    @Test void theVowCoversWhoeverNeedsItMost() {
        Fighter well = arena.friend(3, 0), hurt = arena.friend(-3, 0); hurt.health = 40;
        wear("dawn_oath.4"); use(false); assertEquals(5, hurt.absorption, LITTLE); assertEquals(0, well.absorption); assertEquals(0, arena.hero.absorption);
        use(false); assertEquals(5, hurt.absorption, LITTLE);
    }
    @Test void aloneTheVowIsForOneself() { wear("dawn_oath.4"); use(false); assertEquals(5, arena.hero.absorption, LITTLE); }
    @Test void rootsEndureSlowPain() { wear("tree.2"); assertEquals(.3, less(null, DamageCause.POISON), LITTLE); assertEquals(0, less(), LITTLE); }
    @Test void thirteenRingsGiveBackPartOfTheWounds() {
        wear("tree.4"); for (int i = 0; i < 7; i++) { arena.hurt(foe, 5); arena.tick(3); } assertEquals(0, arena.hero.healed, LITTLE);
        arena.hurt(foe, 5); arena.tick(2); assertEquals(40 * .12, arena.hero.healed, LITTLE);
    }
    @Test void ringsFadeWhenTheFightIsOver() {
        wear("tree.4"); for (int i = 0; i < 7; i++) arena.hurt(foe, 5); arena.tick(200); arena.hurt(foe, 5); arena.tick(2); assertEquals(0, arena.hero.healed, LITTLE);
    }
    @Test void minersStandFirm() {
        wear("mine.2"); assertEquals(.03, less(), LITTLE); assertEquals(.7, p.getAttribute(Attribute.KNOCKBACK_RESISTANCE).getValue(), LITTLE);
        arena.hub.controls().push(p, new org.bukkit.util.Vector(1, 0, 0)); assertEquals(.3, p.getVelocity().getX(), LITTLE);
    }
    @Test void theThirteenthBlowRings() {
        wear("mine.4"); for (int i = 0; i < 12; i++) basic(foe); assertEquals(0, foe.taken(), LITTLE);
        basic(foe); assertEquals(.8, foe.taken(), LITTLE); assertEquals(.8, second.taken(), LITTLE); assertTrue(arena.hub.controls().stunned(second.body));
    }
    @Test void hastyClicksDoNotCount() { wear("mine.4"); for (int i = 0; i < 30; i++) { arena.hub.basicHit(p, foe.body, 5); arena.tick(2); } assertEquals(0, foe.taken(), LITTLE); }
    @Test void standingStillHelps() {
        wear("deep_oath.2"); arena.tick(31); assertEquals(.08, less(), LITTLE);
        arena.hero.at.add(1, 0, 0); arena.tick(1); assertEquals(0, less(), LITTLE); arena.tick(31); assertEquals(.08, less(), LITTLE);
    }
    @Test void threeQuickBlowsTurnSkinToStone() {
        wear("deep_oath.4"); assertEquals(0, less(), LITTLE); assertEquals(0, less(), LITTLE); assertEquals(0, less(), LITTLE);
        arena.tick(5); assertEquals(.35, less(), LITTLE); arena.tick(3); assertEquals(.12, foe.taken(), LITTLE);
        arena.tick(80); assertEquals(0, less(), LITTLE);
    }
    @Test void aKingStepsInAndPaysItBack() {
        wear("crypt.4"); assertEquals(.8, less(), LITTLE); assertEquals(0, less(), LITTLE); arena.tick(12); assertEquals(.4, foe.taken(), LITTLE);
        arena.tick(360); assertEquals(.8, less(), LITTLE);
    }
    @Test void theMoonDrinks() { wear("moon.2"); arena.hero.health = 50; basic(foe); assertEquals(1, arena.hero.healed, LITTLE); }
    @Test void woundedWolvesAreFaster() {
        wear("moon.4"); assertEquals(1, arena.hub.haste(p), LITTLE); arena.hero.health = 40; arena.tick(1); assertEquals(1.12, arena.hub.haste(p), LITTLE);
        arena.hero.health = 100; arena.tick(1); assertEquals(1, arena.hub.haste(p), LITTLE);
    }
    @Test void wolvesSwingFasterAtNight() {
        var bag = mock(org.bukkit.inventory.PlayerInventory.class); ItemStack sword = TestItems.of(Material.IRON_SWORD, 1); when(bag.getItemInMainHand()).thenReturn(sword); arena.hero.memory.put("Inventory", bag);
        WeaponManager weapons = mock(WeaponManager.class); when(arena.plugin.getWeaponManager()).thenReturn(weapons);
        var pace = new com.customrpg.balance.BalanceItemRefresh(arena.plugin); when(arena.plugin.getBalanceItemRefresh()).thenReturn(pace);
        wear("moon.4"); pace.updateSpeed(p); double day = p.getAttribute(Attribute.ATTACK_SPEED).getValue();
        when(p.getWorld().getTime()).thenReturn(14000L); arena.tick(1); assertEquals(day * 1.12, p.getAttribute(Attribute.ATTACK_SPEED).getValue(), LITTLE);
        when(p.getWorld().getTime()).thenReturn(1000L); arena.tick(1); assertEquals(day, p.getAttribute(Attribute.ATTACK_SPEED).getValue(), LITTLE);
    }
    @Test void spellsHitHarderButNothingElseDoes() {
        wear("meteor.2"); double[] seen = new double[1];
        var event = mock(EntityDamageByEntityEvent.class); when(event.getDamager()).thenReturn(p); when(event.getEntity()).thenReturn(foe.body); when(event.getDamage()).thenReturn(100.0);
        doAnswer(call -> { seen[0] = call.getArgument(0); return null; }).when(event).setDamage(anyDouble());
        gear.onSkill(event); assertEquals(0, seen[0]);
        LivingEntity dummy = mock(LivingEntity.class); doAnswer(call -> { gear.onSkill(event); return null; }).when(dummy).damage(anyDouble(), any(Entity.class));
        com.customrpg.utils.SkillDamageGuard.strike(dummy, 1, p, DamagePool.PROC); assertEquals(0, seen[0]);
        com.customrpg.utils.SkillDamageGuard.strike(dummy, 1, p, DamagePool.TALENT); assertEquals(105, seen[0], LITTLE);
    }
    @Test void everyFifthSkillCallsAStone() {
        wear("meteor.4"); basic(foe); for (int i = 0; i < 4; i++) use(false); arena.tick(20); assertEquals(0, foe.taken(), LITTLE);
        use(false); arena.tick(20); assertEquals(1, foe.taken(), LITTLE); assertEquals(.6, second.taken(), LITTLE);
    }
    /** One skill that strikes this foe, as the server reports it. */
    private void skill(Fighter target) {
        var event = mock(EntityDamageByEntityEvent.class); when(event.getDamager()).thenReturn(p); when(event.getEntity()).thenReturn(target.body); when(event.getDamage()).thenReturn(1.0);
        LivingEntity dummy = mock(LivingEntity.class); doAnswer(call -> { gear.onSkill(event); return null; }).when(dummy).damage(anyDouble(), any(Entity.class));
        com.customrpg.utils.SkillDamageGuard.strike(dummy, 1, p, DamagePool.TALENT);
    }
    @Test void theStoneFindsThoseWhoWereOnlyStruckBySkills() {
        wear("meteor.4"); skill(foe); for (int i = 0; i < 5; i++) use(false); arena.tick(20);
        assertEquals(1, foe.taken(), LITTLE);
    }
    @Test void fightingWithSkillsAloneIsFightingToo() {
        wear("star.2"); assertEquals(.08, speed(), LITTLE);
        skill(foe); arena.tick(2); assertEquals(0, speed(), LITTLE);
        arena.tick(170); assertEquals(.08, speed(), LITTLE);
    }
    @Test void championsLikeBigGame() { wear("arena.2"); assertEquals(0, basic(foe), LITTLE); hunted(foe, MobKind.Tier.ELITE); assertEquals(.08 * BLOW, basic(foe), LITTLE); hunted(second, MobKind.Tier.NORMAL); assertEquals(0, basic(second), LITTLE); }
    @Test void theCrowdCheers() { wear("arena.4"); assertEquals(2 * .04 * BLOW, basic(foe), LITTLE); assertEquals(.04, less(), LITTLE); for (int i = 0; i < 8; i++) arena.foe(i - 4, 5); assertEquals(5 * .04 * BLOW, basic(foe), LITTLE); }
    @Test void embersBurnAndJumpToOthers() {
        wear("ember_oath.2", "ember_oath.4"); arena.basic(foe); arena.tick(60); assertEquals(.08, foe.taken(DamagePool.DOT), LITTLE);
        arena.basic(foe); arena.tick(3); arena.kill(foe); arena.tick(90); assertEquals(.35, second.taken(), LITTLE);
    }
    @Test void coldFoesPassNothingOn() { wear("ember_oath.4"); arena.kill(foe); arena.tick(80); assertEquals(0, second.taken(), LITTLE); }
    @Test void shieldsAreThickerAndLast() {
        wear("forge.2"); assertEquals(11, arena.hub.shield(p, p, "x", .1, 100), LITTLE); arena.tick(120); assertEquals(11, arena.hero.absorption, LITTLE); arena.tick(12); assertEquals(0, arena.hero.absorption, LITTLE);
    }
    @Test void woundsTurnIntoGoldAndBurst() {
        wear("forge.4"); arena.hurt(foe, 10); arena.tick(2); assertEquals(0, arena.hero.absorption); arena.hurt(foe, 6); arena.tick(2); assertEquals(6, arena.hero.absorption, LITTLE);
        arena.hero.absorption = 0; arena.tick(2); assertEquals(.5, foe.taken(), LITTLE); assertEquals(.5, second.taken(), LITTLE);
    }
    @Test void goldThatRunsOutDoesNotBurst() { wear("forge.4"); arena.hurt(foe, 16); arena.tick(170); assertEquals(0, arena.hero.absorption, LITTLE); assertEquals(0, foe.taken(), LITTLE); }
    @Test void turningToSomebodyElseIsQuick() { wear("marshal.2"); basic(foe); assertEquals(0, speed(), LITTLE); basic(second); assertEquals(.15, speed(), LITTLE); arena.tick(60); assertEquals(0, speed(), LITTLE); }
    @Test void theMarshalChangesCoats() {
        wear("marshal.4"); assertEquals(0, basic(foe), LITTLE); assertEquals(.2 * BLOW, basic(foe), LITTLE); assertEquals(0, less(), LITTLE);
        arena.basics(foe, 16); assertEquals(.15, less(), LITTLE); assertEquals(0, speed(), LITTLE);
        arena.basics(foe, 16); assertEquals(.15, speed(), LITTLE); assertEquals(0, less(), LITTLE);
    }
    @Test void dressingInTheMiddleOfAFightStartsWithTheRedCoat() {
        wear("star.2"); basic(foe); wear("star.2", "marshal.4"); assertEquals(0, less(), LITTLE); assertEquals(.2 * BLOW, basic(foe), LITTLE);
        arena.basics(foe, 16); assertEquals(.15, less(), LITTLE);
    }
    @Test void namelessOnesAreNoticedLate() {
        wear("nameless.2");
        for (double[] row : new double[][]{{9, 1}, {7, 0}}) {
            var event = mock(EntityTargetLivingEntityEvent.class); Fighter watcher = arena.foe(0, row[0]);
            when(event.getTarget()).thenReturn(p); when(event.getEntity()).thenReturn(watcher.body); when(event.getReason()).thenReturn(EntityTargetEvent.TargetReason.CLOSEST_PLAYER);
            arena.hub.onTarget(event); verify(event, times((int) row[1])).setCancelled(true);
            assertEquals(row[1] == 1, gear.overlooked(watcher.body, p));
        }
    }
    @Test void aKillIsForgottenAndTheNextBlowCounts() {
        wear("nameless.4"); arena.basic(foe); arena.kill(foe); arena.tick(2); assertTrue(arena.hub.stealth().hidden(p));
        assertEquals(BLOW, basic(second), LITTLE); arena.tick(1); assertFalse(arena.hub.stealth().hidden(p)); assertEquals(0, basic(second), LITTLE);
    }

    // ---- accessories

    @Test void theStrawHatTeachesBeginners() { wear("straw_hat"); assertEquals(1, gear.lesson(p), LITTLE); when(arena.plugin.getPlayerStatsManager().getStats(p).getLevel()).thenReturn(9); assertEquals(1.2, gear.lesson(p), LITTLE); }
    @Test void slimeBounces() {
        wear("slime_button"); foe.at = new Location(p.getWorld(), 0, Arena.FLOOR, 1); var fall = blow(null, DamageCause.FALL, 10); gear.onFall(fall);
        assertEquals(5, fall.getDamage(), LITTLE); assertTrue(foe.velocity.getZ() > .1);
    }
    @Test void pursesFindEmeraldsAndTheTaxmanFindsThemToo() {
        wear("tax_receipt"); ItemStack money = TestItems.of(Material.EMERALD, 20), sword = TestItems.of(Material.IRON_SWORD, 1);
        var death = mock(PlayerDeathEvent.class); when(death.getEntity()).thenReturn(p); when(death.getDrops()).thenReturn(new ArrayList<>(List.of(money, sword)));
        gear.onDeath(death); assertEquals(17, money.getAmount()); assertEquals(1, sword.getAmount());
    }
    @Test void aPurseFindsAnEmeraldWithItsChance() {
        wear("bandit_purse");
        try (var made = mockConstruction(ItemStack.class)) {
            dice = .11; hunted(foe, MobKind.Tier.NORMAL); arena.kill(foe); arena.tick(2); assertEquals(0, arena.drops.size());
            dice = .09; hunted(second, MobKind.Tier.NORMAL); arena.kill(second); arena.tick(2); assertEquals(made.constructed(), arena.drops); assertEquals(1, arena.drops.size());
        }
    }
    @Test void lampOilShowsTheNightAndTheCave() {
        arena.skyLight = 15; wear("lamp_oil"); arena.tick(80); assertEquals(0, sight());
        when(p.getWorld().getTime()).thenReturn(14000L); arena.tick(40);
        for (int i = 0; i < 600; i++) { assertTrue(sight() > 200, "below ten seconds it would flicker"); arena.tick(1); }
        when(p.getWorld().getTime()).thenReturn(1000L); arena.tick(40); assertEquals(0, sight());
        arena.skyLight = 0; arena.tick(40); assertTrue(sight() > 200); gear.wear(p, Map.of()); assertEquals(0, sight());
    }
    private long sight() { return arena.hero.potion(PotionEffectType.NIGHT_VISION); }
    @Test void theTearOfTheMoonOnlyWorksAtNight() {
        wear("moon_tear"); arena.hero.health = 50; assertEquals(0, basic(foe), LITTLE); assertEquals(0, arena.hero.healed, LITTLE);
        when(p.getWorld().getTime()).thenReturn(14000L); assertEquals(.08 * BLOW, basic(foe), LITTLE); assertEquals(20 * .03, arena.hero.healed, LITTLE);
    }
    @Test void mistHidesThoseWhoWait() {
        wear("mist_veil"); arena.tick(42); assertTrue(arena.hub.stealth().hidden(p)); arena.hero.at.add(.5, 0, 0); arena.tick(2); assertFalse(arena.hub.stealth().hidden(p));
        arena.tick(42); assertTrue(arena.hub.stealth().hidden(p)); arena.hurt(foe, 1); arena.tick(2); assertFalse(arena.hub.stealth().hidden(p));
    }
    @Test void oneRingForOneBlow() { wear("ring_of_rings"); assertEquals(.5, less(), LITTLE); assertEquals(0, less(), LITTLE); arena.tick(260); assertEquals(.5, less(), LITTLE); }
    @Test void onlyOneGuardianPerBlow() { wear("ring_of_rings", "crypt.4"); assertEquals(.5, less(), LITTLE); assertEquals(.8, less(), LITTLE); }
    @Test void theMedalHasTwoSides() { wear("two_faced_medal"); assertEquals(.08 * BLOW, basic(foe), LITTLE); assertEquals(0, less(), LITTLE); arena.hero.health = 40; assertEquals(0, basic(foe), LITTLE); assertEquals(.08, less(), LITTLE); }
    @Test void theWhistleMeansRun() { wear("foreman_whistle"); arena.kill(foe); arena.tick(2); assertEquals(.15, speed(), LITTLE); arena.tick(82); assertEquals(0, speed(), LITTLE); }
    @Test void bogWaterMakesSlownessShort() {
        wear("bog_bottle"); var event = mock(TalentControlEvent.class); when(event.getTarget()).thenReturn(p); when(event.getKind()).thenReturn(TalentControlEvent.Kind.SLOW); when(event.getTicks()).thenReturn(100); when(event.getStrength()).thenReturn(.3);
        gear.onControl(event); verify(event).setCancelled(true); assertEquals(.3, arena.hub.controls().slowed(p), LITTLE); arena.tick(55); assertTrue(arena.hub.controls().slowed(p) > 0); arena.tick(8); assertEquals(0, arena.hub.controls().slowed(p), LITTLE);
    }
    @Test void theBottleMakesPotionsStronger() {
        wear("bog_bottle"); assertEquals(1.15, gear.draught(p), LITTLE);
        for (boolean potion : new boolean[]{true, false}) {
            var heal = mock(EntityRegainHealthEvent.class); when(heal.getEntity()).thenReturn(p); when(heal.getAmount()).thenReturn(10.0); when(arena.balance.isPotionHeal(heal)).thenReturn(potion);
            gear.onHeal(heal); verify(heal, times(potion ? 1 : 0)).setAmount(11.5);
        }
    }
    @Test void soulsHeal() { wear("tomb_rosary"); arena.hero.health = 50; arena.kill(foe); arena.tick(2); assertEquals(4, arena.hero.healed, LITTLE); }
    @Test void thePauldronStopsWhatFlies() {
        wear("siege_pauldron"); assertEquals(0, less(), LITTLE); var event = (EntityDamageByEntityEvent) blow(foe.body, DamageCause.PROJECTILE, 10); when(event.getDamager()).thenReturn(mock(Arrow.class));
        gear.mitigate(event, p, foe.body, 10); assertEquals(8, event.getDamage(), LITTLE);
    }
    @Test void runningMakesTheNextBlowHot() {
        wear("mane_cloak"); arena.hero.memory.put("Sprinting", true); for (int i = 0; i < 64; i++) { arena.hero.at.add(0, 0, .02); arena.tick(1); }
        assertEquals(.5, basic(foe), LITTLE); arena.tick(50); assertEquals(.7, foe.taken(), LITTLE); assertEquals(0, basic(foe), LITTLE);
    }
    @Test void embersBiteBack() { wear("scorch_ember"); assertEquals(.5, less(null, DamageCause.FIRE_TICK), LITTLE); assertEquals(0, less(), LITTLE); arena.tick(60); assertEquals(.1, foe.taken(), LITTLE); }
    @Test void tongsLikeHotIron() { wear("crucible_tongs"); assertEquals(0, basic(foe), LITTLE); foe.body.setFireTicks(60); assertEquals(.1 * BLOW, basic(foe), LITTLE); }
    @Test void ranksCloseOrOneFightsAlone() {
        wear("colonel_epaulette"); assertEquals(.08 * BLOW, basic(foe), LITTLE); Fighter friend = arena.friend(2, 0); assertEquals(.04 * BLOW, basic(foe), LITTLE);
        double before = foe.taken(); arena.hub.basicHit((Player) friend.body, foe.body, 20); arena.tick(2); assertEquals(.04 * BLOW, foe.taken() - before, LITTLE);
    }
    @Test void theFirstBlowIsAWelcome() { wear("usher_gloves"); foe.health(100).health = 80; assertEquals(.8 * BLOW, basic(foe), LITTLE); foe.health = 60; assertEquals(0, basic(foe), LITTLE); }
    @Test void theKeyFitsOncePerFight() { wear("gate_key"); assertEquals(0, less(), LITTLE); hunted(foe, MobKind.Tier.BOSS); assertEquals(.5, less(), LITTLE); arena.hurt(foe, 1); arena.tick(2); assertEquals(0, less(), LITTLE); arena.tick(170); assertEquals(.5, less(), LITTLE); }
    @Test void theSeedSprouts() { wear("rotheart_seed"); arena.hurt(foe, 70); arena.tick(110); assertEquals(15, arena.hero.healed, LITTLE); arena.hurt(foe, 30); arena.tick(110); assertEquals(15, arena.hero.healed, LITTLE); }
    @Test void aNarrowEscapeIsAnAnswer() {
        wear("champion_belt"); Shape ring = new Shape.Circle(new V(0, Arena.FLOOR, 0), 2);
        arena.combat.warn(foe.body, ring, 30, mock(Theme.class)); arena.tick(25); arena.hero.at.add(4, 0, 0); arena.tick(7); assertEquals(.3 * BLOW, basic(foe), LITTLE); arena.tick(85); assertEquals(0, basic(foe), LITTLE);
        arena.hero.at.add(-4, 0, 0); arena.combat.warn(foe.body, ring, 30, mock(Theme.class)); arena.tick(5); arena.hero.at.add(4, 0, 0); arena.tick(30); assertEquals(0, basic(foe), LITTLE);
    }
    @Test void goldenTearsComeLaterButNeverKill() {
        wear("gold_tear"); assertEquals(.25, less(), LITTLE); arena.tick(100); assertEquals(97.5, arena.hero.health, LITTLE);
        arena.hero.health = 1.5; less(); arena.tick(100); assertEquals(1, arena.hero.health, LITTLE);
    }
    @Test void takingTheTearOffDoesNotCancelTheDebt() { wear("gold_tear"); less(); gear.wear(p, Map.of()); assertEquals(97.5, arena.hero.health, LITTLE); }
    @Test void peaceHeals() { wear("truce_ribbon"); arena.hero.health = 50; arena.basic(foe); arena.tick(95); assertEquals(0, arena.hero.healed, LITTLE); arena.tick(65); assertTrue(arena.hero.healed >= 2 && arena.hero.healed <= 4, "" + arena.hero.healed); }
    @Test void theCrownHurriesOnlyTheGreatOnes() {
        var skills = mock(TalentSkillManager.class); when(arena.plugin.getTalentSkillManager()).thenReturn(skills);
        wear("broken_crown"); use(false); verify(skills, never()).reduceCooldown(any(), any(), anyDouble()); use(true); verify(skills).reduceCooldown(p, "big", 12);
    }
    @Test void thePlumeMakesFallsHarmless() { wear("golden_plume"); var fall = blow(null, DamageCause.FALL, 99); gear.onFall(fall); assertTrue(fall.isCancelled()); }
    @Test void whoeverCrouchesInTheAirGlidesAllTheWay() {
        wear("golden_plume"); arena.hero.at.setY(Arena.FLOOR + 140); fall(20, false); assertEquals(0, arena.hero.potion(PotionEffectType.SLOW_FALLING), "only those who crouch");
        fall(10, true); assertEquals(60, fall(60, true), "without falling in between"); fall(15, false); assertEquals(0, arena.hero.potion(PotionEffectType.SLOW_FALLING));
        arena.hero.at.setY(Arena.FLOOR); arena.hero.memory.put("FallDistance", 0f); arena.tick(5);
        arena.hero.memory.put("sneaking", true); arena.tick(20); assertEquals(0, arena.hero.potion(PotionEffectType.SLOW_FALLING), "nobody glides on the ground");
    }
    /** Like on the server, where slow falling sets the fallen height back to zero. Returns for how many ticks the hero glided. */
    private int fall(int ticks, boolean crouching) {
        int gliding = 0; arena.hero.memory.put("sneaking", crouching);
        for (int i = 0; i < ticks; i++) {
            double before = arena.hero.at.getY(); arena.tick(1); boolean slow = arena.hero.potion(PotionEffectType.SLOW_FALLING) > 0; if (slow) gliding++;
            arena.hero.memory.put("FallDistance", slow ? 0f : (float) (p.getFallDistance() + before - arena.hero.at.getY()));
        }
        return gliding;
    }
    @Test void aStarFallsNowAndThen() { wear("star_core"); basic(foe); arena.tick(12); assertEquals(.4, foe.taken(), LITTLE); basic(foe); arena.tick(12); assertEquals(.4, foe.taken(), LITTLE); arena.tick(200); basic(foe); arena.tick(12); assertEquals(.8, foe.taken(), LITTLE); }
    @Test void thirteenPagesRememberEveryVictory() {
        var crown = mock(com.customrpg.crown.CrownModule.class, RETURNS_DEEP_STUBS); when(arena.plugin.getCrownModule()).thenReturn(crown);
        Map<String, CrownData.Boss> bosses = new LinkedHashMap<>(); for (String id : List.of("mill", "tree", "mine")) bosses.put(id, null);
        when(crown.data().bosses()).thenReturn(bosses); when(crown.progress().of(p).number(anyString())).thenAnswer(call -> call.getArgument(0).equals("boss.mine.won") ? 0 : 2);
        wear("thirteen_pages"); assertEquals(2 * .012 * BLOW, basic(foe), LITTLE);
    }
    /** However much somebody collects, all per-blow bonuses arrive as one hit from the allowance for extra damage. */
    @Test void bonusesOfManyPiecesComeAsOneBlow() {
        hunted(foe, MobKind.Tier.BOSS); wear("arena.2", "arena.4", "kings_confession", "two_faced_medal"); basic(foe);
        assertEquals(1, foe.hits.size()); assertEquals(DamagePool.PROC, foe.hits.getFirst().pool()); assertEquals((.08 + .08 + .08 + .08) * BLOW, foe.taken(), LITTLE);
    }
    @Test void aDeadPlayerLeavesNothing() { wear("star.2", "mine.2"); gear.forget(p); assertEquals(0, speed(), LITTLE); assertEquals(0, p.getAttribute(Attribute.KNOCKBACK_RESISTANCE).getValue(), LITTLE); }

    /** Only when asked for with -Dvfx.sheets=gear: what the larger signs look like. */
    @Test void pictures() {
        org.junit.jupiter.api.Assumptions.assumeTrue("gear".equals(System.getProperty("vfx.sheets")));
        far.removed = true;
        picture("lamp", () -> arena.hurt(foe, 80), "star.4");
        picture("years", () -> { for (int i = 0; i < 6; i++) arena.hurt(foe, 5); }, "tree.4");
        picture("toll", () -> { for (int i = 0; i < 13; i++) arena.basic(foe); }, "mine.4");
        picture("king", this::less, "crypt.4");
        picture("meteor", () -> { arena.basic(foe); for (int i = 0; i < 5; i++) use(false); }, "meteor.4");
        picture("coat", () -> arena.basic(foe), "marshal.4");
        picture("hollow", () -> { dice = .01; less(); dice = 1; }, "mill.4");
        picture("vow", () -> use(false), "dawn_oath.4");
        picture("closed", () -> { for (int i = 0; i < 8; i++) arena.hurt(foe, 5); }, "tree.4");
        picture("stone", () -> { for (int i = 0; i < 3; i++) { less(); arena.tick(3); } }, "deep_oath.4");
        picture("molten", () -> { arena.hurt(foe, 16); arena.tick(2); arena.hero.absorption = 0; }, "forge.4");
        picture("jump", () -> { Fighter gone = arena.foe(-1.2, 3); arena.basic(gone); arena.tick(2); arena.kill(gone); gone.removed = true; }, "ember_oath.4");
        picture("forgotten", () -> { Fighter gone = arena.foe(-1.2, 3); arena.basic(gone); arena.kill(gone); gone.removed = true; }, "nameless.4");
        picture("drink", () -> { arena.hero.health = 50; arena.basic(foe); }, "moon.2");
        picture("chips", () -> arena.basic(foe), "colonel_epaulette");
        picture("one_ring", this::less, "ring_of_rings");
        picture("ward", () -> { hunted(foe, MobKind.Tier.BOSS); less(); }, "gate_key");
        picture("whistle", () -> { Fighter gone = arena.foe(-1.2, 3); arena.basic(gone); arena.kill(gone); gone.removed = true; }, "foreman_whistle");
        picture("sprout", () -> arena.hurt(foe, 70), "rotheart_seed");
        picture("small_star", () -> arena.basic(foe), "star_core");
        picture("veil", () -> { arena.tick(170); arena.hero.at.add(.5, 0, 0); arena.tick(38); arena.frames.clear(); }, "mist_veil");
    }
    private void picture(String name, Runnable what, String origin) {
        arena.hero.health = 100; wear(origin); arena.frames.clear(); arena.keepFrames = true;
        what.run(); arena.tick(24); arena.keepFrames = false;
        arena.picture("gear", name, "");
        gear.wear(p, Map.of()); arena.hub.cancel(p); arena.tick(60);
    }
}
