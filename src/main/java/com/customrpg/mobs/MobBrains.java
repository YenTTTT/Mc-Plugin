package com.customrpg.mobs;

import com.customrpg.CustomRPG;
import com.customrpg.mobs.ability.*;
import com.customrpg.mobs.combat.MonsterCombat;
import com.customrpg.utils.SkillDamageGuard;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.logging.Level;

/**
 * Decides when monsters use their abilities. Each one thinks four times a second, waits a moment before its first
 * ability, prefers what it has not done for longest, and never adds a third heavy attack to two that are already
 * being wound up against the same player or against somebody beside them: friends who stand together dodge together.
 */
public final class MobBrains implements Listener {
    /** Ticks between two thoughts of one monster. */
    private static final int SLICE = 5;
    /** Ticks without anybody after which a fight is over. */
    private static final int FORGET = 100;
    /** Winding up something heavy counts two, everything else one. */
    private static final int CROWD = 4;
    /** So close to each other, two players stand in each other's attacks. */
    private static final double BESIDE = 5;

    /** One ability of one monster. */
    private static final class Skill {
        final Ability ability;
        final AbilitySpec spec;
        long ready, used = Long.MIN_VALUE;
        Skill(AbilitySpec spec) { this.spec = spec; ability = Abilities.of(spec.type()); }
    }
    private static final class Mind {
        final Actor self;
        final List<Skill> skills;
        final double sight;
        final int slice;
        Cast cast;
        Skill doing;
        long pause, seen = Long.MIN_VALUE, sleep;
        Mind(Actor self, List<Skill> skills, int slice) {
            this.self = self;
            this.skills = skills;
            this.slice = slice;
            sight = skills.stream().mapToDouble(skill -> skill.spec.far()).max().orElse(0);
        }
    }
    /** A wind-up somebody has to watch right now. */
    private record Threat(Player player, int weight, long until) {
        boolean meets(Player other) {
            return player.equals(other) || player.getWorld().equals(other.getWorld()) && player.getLocation().distanceSquared(other.getLocation()) < BESIDE * BESIDE;
        }
    }

    private final CustomRPG plugin;
    private final Random random;
    private final Pack pack = new Pack();
    private final Map<UUID, Mind> minds = new LinkedHashMap<>();
    private final Map<UUID, Threat> threats = new HashMap<>();
    private BukkitTask task;
    private long now;

    public MobBrains(CustomRPG plugin) { this(plugin, new Random()); }
    MobBrains(CustomRPG plugin, Random random) {
        this.plugin = plugin;
        this.random = random;
    }
    public void start() { task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, 1); }
    public void shutdown() {
        if (task != null) { task.cancel(); task = null; }
        // Nobody will be there any more to make them crumble.
        for (Mind mind : minds.values()) mind.self.abandon();
        for (UUID id : List.copyOf(minds.keySet())) detach(id);
    }

    /** Called for every monster that enters the world. */
    public void attach(Mob mob, MobKind kind) {
        detach(mob.getUniqueId());
        // A crash may have left it faded.
        if (mob.isInvisible() != kind.body().invisible()) mob.setInvisible(kind.body().invisible());
        Actor self = new Actor(plugin, pack, mob, kind);
        pack.join(self);
        minds.put(mob.getUniqueId(), new Mind(self, kind.abilities().stream().map(Skill::new).toList(), random.nextInt(SLICE)));
    }
    /** It has died, or it leaves the world. */
    public void detach(UUID id) {
        Mind mind = minds.remove(id);
        if (mind == null) return;
        threats.remove(id);
        if (mind.cast != null) mind.cast.stop();
        boolean beaten = mind.self.beaten();
        for (Skill skill : mind.skills) skill.ability.gone(mind.self, skill.spec, beaten);
        mind.self.calm();
        pack.leave(id);
    }
    /** @throws IllegalArgumentException when the type is unknown or one of its numbers is out of range */
    public void validate(AbilitySpec spec) { Abilities.validate(spec); }

    /**
     * The share of damage that gets through to a monster from where its attacker stands: 1 unless it holds up a
     * shield that way. Whoever settles damage against monsters multiplies with it.
     */
    public double guarded(LivingEntity mob, Location attacker) {
        Actor self = pack.of(mob);
        return self == null || !mob.getWorld().equals(attacker.getWorld()) ? 1 : self.guarded(attacker);
    }

    /** The ability a monster is using right now, or an empty text. */
    String doing(Mob mob) {
        Mind mind = minds.get(mob.getUniqueId());
        return mind == null || mind.cast == null ? "" : mind.doing.spec.type();
    }

    // ---- the clock

    void tick() {
        now++;
        for (Mind mind : List.copyOf(minds.values())) {
            if ((now + mind.slice) % SLICE != 0 || now < mind.sleep) continue;
            try { think(mind); }
            catch (RuntimeException error) {
                mind.sleep = now + 1200;
                plugin.getLogger().log(Level.SEVERE, "怪物 " + mind.self.kind.id() + " 的技能出錯，這一隻先停一分鐘不放技能", error);
            }
        }
    }
    private void think(Mind mind) {
        Actor self = mind.self;
        if (!self.alive()) { detach(self.body.getUniqueId()); return; }
        self.refresh();
        if (mind.cast != null || mind.skills.isEmpty()) return;
        MonsterCombat combat = plugin.getMonsterCombat();
        Player target = self.kind.is(MobKind.PATIENT) ? combat.prey(self.body, mind.sight) : combat.target(self.body, mind.sight);
        if (target == null || combat.sheltered(self.body.getLocation())) { rest(mind); return; }
        if (mind.seen == Long.MIN_VALUE) mind.pause = now + 20 + random.nextInt(41);
        mind.seen = now;
        if (now < mind.pause || plugin.getTalentRuntimes().controls().stunned(self.body)) return;
        Skill skill = choose(mind, target);
        if (skill != null) use(mind, skill, target);
    }
    /** Nobody is here. After a while the fight is over; until then it looks around less often. */
    private void rest(Mind mind) {
        if (mind.seen != Long.MIN_VALUE && now - mind.seen > FORGET) { mind.seen = Long.MIN_VALUE; mind.self.calm(); }
        if (mind.seen == Long.MIN_VALUE) mind.sleep = now + 15;
    }
    private Skill choose(Mind mind, Player target) {
        Actor self = mind.self;
        double far = Math.sqrt(target.getLocation().distanceSquared(self.body.getLocation())), health = self.health();
        int room = CROWD - threats.values().stream().filter(threat -> threat.until > now && threat.meets(target)).mapToInt(Threat::weight).sum();
        Boolean sees = null;
        Skill best = null;
        double longest = -1;
        for (Skill skill : mind.skills) {
            if (now < skill.ready || far < skill.spec.near() || far > skill.spec.far() || health > skill.spec.below() || weight(skill) > room) continue;
            if (skill.ability.moves() && self.held() || !skill.ability.ready(self, target, skill.spec)) continue;
            if (skill.ability.sight()) {
                if (sees == null) sees = plugin.getMonsterCombat().sees(self.body, target);
                if (!sees) continue;
            }
            double waited = (skill.used == Long.MIN_VALUE ? 2400 : now - skill.used) * (.6 + .8 * random.nextDouble());
            if (waited > longest) { longest = waited; best = skill; }
        }
        return best;
    }
    private static int weight(Skill skill) { return skill.ability.heavy(skill.spec) ? 2 : 1; }
    private void use(Mind mind, Skill skill, Player target) {
        UUID id = mind.self.body.getUniqueId();
        long every = Math.round(skill.spec.every() * 20);
        skill.used = now;
        skill.ready = now + every;
        Cast cast = new Cast(mind.self, skill.spec, target);
        mind.cast = cast;
        mind.doing = skill;
        threats.put(id, new Threat(target, weight(skill), now + cast.windup()));
        cast.onEnd(finished -> {
            mind.cast = null;
            threats.remove(id);
            if (!finished && cast.wasted()) skill.ready = Math.min(skill.ready, now + every / 2);
            mind.pause = now + 32 + random.nextInt(17);
        });
        skill.ability.use(cast);
    }

    // ---- one thing at a time

    private boolean casting(Entity entity) {
        Mind mind = entity == null ? null : minds.get(entity.getUniqueId());
        return mind != null && mind.cast != null && mind.cast.busy();
    }
    /** Whoever winds up something does not bite at the same time. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onHit(EntityDamageByEntityEvent event) {
        if (casting(event.getDamager()) && !SkillDamageGuard.isSkillDamage(event.getDamager())) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true) public void onShoot(ProjectileLaunchEvent event) {
        if (event.getEntity().getShooter() instanceof Mob mob && casting(mob)) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onStruck(EntityDamageByEntityEvent event) {
        Mind mind = minds.get(event.getEntity().getUniqueId());
        if (mind == null || mind.cast == null) return;
        Entity by = event.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Entity shooter ? shooter : event.getDamager();
        mind.cast.struck(by.getLocation());
    }
    /** Banners have no body that could be hit. */
    @EventHandler public void onSwing(PlayerAnimationEvent event) { if (plugin.getMonsterCombat().fair(event.getPlayer())) pack.swing(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onDeath(EntityDeathEvent event) { detach(event.getEntity().getUniqueId()); }
}
