package com.customrpg.mobs;

import com.customrpg.CustomRPG;
import com.customrpg.balance.CombatBalance;
import com.customrpg.managers.MobManager;
import com.customrpg.vfx.DisplayModels;
import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Looks after every monster of ours that is loaded: wakes its brain, sets it on players nearby, keeps it close to its home,
 * lets it recover when nobody fights it, gives it a voice, and carries the name of those whose body cannot be seen.
 */
public final class Herd implements Listener {
    /** Names follow every other tick. The rest happens once a second for each monster, spread over the second. */
    private static final int STEP = 2, TURNS = 20 / STEP;
    /** Ticks without a wound or a target until a monster recovers, and the share it gets back each second. */
    private static final int CALM = 200;
    private static final double RECOVERY = .2;
    private static final double AMBIENT_CHANCE = 1 / 14.0, NAME_HEIGHT = .3;
    private static final int HURT_PAUSE = 8;
    private static final class Member {
        final Mob mob;
        final int turn;
        MobKind kind;
        TextDisplay name;
        long hurt, cried;
        Member(Mob mob, MobKind kind, int turn, long now) { this.mob = mob; this.kind = kind; this.turn = turn; this.hurt = now; }
    }
    private final CustomRPG plugin;
    private final MobManager mobs;
    private final MobBrains brains;
    private final Map<UUID, Member> members = new LinkedHashMap<>();
    /** To be taken away with the next tick: the world does not like that while it is just adding or removing something. */
    private final List<Entity> leftovers = new ArrayList<>();
    private BukkitTask task;
    private long now;
    private int joined;

    public Herd(CustomRPG plugin, MobManager mobs, MobBrains brains) { this.plugin = plugin; this.mobs = mobs; this.brains = brains; }

    public void start() {
        for (World world : plugin.getServer().getWorlds()) for (Mob mob : world.getEntitiesByClass(Mob.class)) join(mob);
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, STEP, STEP);
    }
    public void shutdown() {
        if (task != null) task.cancel();
        for (Member member : List.copyOf(members.values())) leave(member);
        clean();
    }
    /** The files were read again: everybody gets a fresh mind. Body and health stay as they are until the next spawn. */
    public void renew() {
        for (Member member : List.copyOf(members.values())) {
            MobKind kind = mobs.getMobData(mobs.getCustomMobKey(member.mob));
            if (kind == null) { leave(member); leftovers.add(member.mob); continue; }
            member.kind = kind;
            brains.detach(member.mob.getUniqueId());
            brains.attach(member.mob, kind);
        }
    }
    /** Our living monsters around a place. */
    public List<Mob> near(Location at, double radius) {
        return members.values().stream().map(member -> member.mob).filter(mob -> mob.isValid() && mob.getWorld().equals(at.getWorld())
                && mob.getLocation().distanceSquared(at) <= radius * radius).toList();
    }

    @EventHandler public void onAdd(EntityAddToWorldEvent event) { if (event.getEntity() instanceof Mob mob) join(mob); }
    @EventHandler public void onRemove(EntityRemoveFromWorldEvent event) {
        Member member = members.get(event.getEntity().getUniqueId());
        if (member != null && member.mob == event.getEntity()) leave(member);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onHurt(EntityDamageEvent event) {
        Member member = members.get(event.getEntity().getUniqueId());
        if (member == null) return;
        member.hurt = now;
        if (member.kind.is(MobKind.PATIENT) && member.mob.getTarget() == null && event instanceof EntityDamageByEntityEvent hit
                && CombatBalance.playerSource(hit.getDamager()) instanceof Player player && plugin.getMonsterCombat().fair(player)) member.mob.setTarget(player);
        if (now < member.cried + HURT_PAUSE) return;
        member.cried = now;
        speak(member, member.kind.voice().hurt());
    }
    /** The body falls for another second, but there is no will left in it and no name above it. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onDeath(EntityDeathEvent event) {
        Member member = members.get(event.getEntity().getUniqueId());
        if (member == null) return;
        speak(member, member.kind.voice().death());
        Location middle = member.mob.getLocation().add(0, member.mob.getHeight() / 2, 0);
        double width = member.mob.getWidth() / 3;
        member.mob.getWorld().spawnParticle(Particle.BLOCK, middle, 18, width, member.mob.getHeight() / 4, width, 0, plugin.getServer().createBlockData(member.kind.theme().block()));
        glitter(member, 10);
        leave(member);
    }

    private void join(Mob mob) {
        String id = mobs.getCustomMobKey(mob);
        if (id == null) return;
        MobKind kind = mobs.getMobData(id);
        // Left over from an older release, or its file is broken: nobody could say what it is.
        if (kind == null) { leftovers.add(mob); return; }
        Member before = members.get(mob.getUniqueId());
        if (before != null) { if (before.mob == mob) return; leave(before); }
        members.put(mob.getUniqueId(), new Member(mob, kind, joined++ % TURNS, now));
        MobBody.teach(mob, plugin.getServer().getMobGoals());
        brains.attach(mob, kind);
    }
    private void leave(Member member) {
        members.remove(member.mob.getUniqueId());
        if (member.name != null) leftovers.add(member.name);
        brains.detach(member.mob.getUniqueId());
    }
    private void clean() {
        for (Entity entity : List.copyOf(leftovers)) if (entity.isValid()) entity.remove();
        leftovers.clear();
    }

    void tick() {
        now += STEP;
        clean();
        for (Member member : List.copyOf(members.values())) {
            if (!member.mob.isValid()) continue;
            if (member.name != null) follow(member);
            if (now / STEP % TURNS == member.turn) care(member);
        }
    }
    private void care(Member member) {
        Mob mob = member.mob;
        plugin.getMobLeashManager().update(mob);
        if (!mob.isValid()) return;
        if (!member.kind.is("fight")) {
            // Vanilla leaves this out for some: spiders are peaceful by day, wolves always.
            if (member.kind.is(MobKind.PATIENT)) { if (mob.getTarget() != null && now - member.hurt >= CALM) mob.setTarget(null); }
            else if (mob.getTarget() == null) {
                Player prey = plugin.getMonsterCombat().target(mob, member.kind.stats().follow());
                if (prey != null && !plugin.getTalentRuntimes().overlooked(mob, prey)) mob.setTarget(prey);
            }
            if (mob instanceof Wolf wolf) wolf.setAngry(mob.getTarget() != null);
            if (mob.getTarget() == null && now - member.hurt >= CALM) recover(mob);
        }
        if (member.kind.body().invisible() && member.name == null && mob.isCustomNameVisible()) member.name = label(member);
        if (now >= member.cried + CALM / 2 && ThreadLocalRandom.current().nextDouble() < AMBIENT_CHANCE) {
            member.cried = now;
            speak(member, member.kind.voice().ambient());
        }
        if (member.kind.tier() != MobKind.Tier.NORMAL) glitter(member, 2);
    }
    private void recover(Mob mob) {
        double full = MobManager.getVirtualMaxHP(mob);
        if (MobManager.getVirtualCurrentHP(mob) >= full) return;
        MobManager.healVirtualHP(mob, full * RECOVERY);
        // Whoever wounded it and walked away has no part in a later victory.
        if (MobManager.getVirtualCurrentHP(mob) >= full) plugin.getKillCredit().forget(mob);
    }

    private void speak(Member member, String sound) {
        if (sound.isEmpty()) return;
        float pitch = member.kind.voice().pitch() * (float) ThreadLocalRandom.current().nextDouble(.94, 1.06);
        member.mob.getWorld().playSound(member.mob.getLocation(), sound, SoundCategory.HOSTILE, 1, pitch);
    }
    private void glitter(Member member, int amount) {
        double width = member.mob.getWidth() / 2, height = member.mob.getHeight();
        member.mob.getWorld().spawnParticle(Particle.DUST, member.mob.getLocation().add(0, height / 2, 0), amount, width, height / 3, width, 0,
                new Particle.DustOptions(Color.fromRGB(member.kind.theme().accent()), 1));
    }

    // ---- the name of a body nobody can see

    /**
     * Clients do not draw the name of an invisible creature. A rider would be in the way of teleports, so this one follows.
     * It obeys the same switch as the name itself: a monster that hides its name hides this one.
     */
    private TextDisplay label(Member member) {
        return member.mob.getWorld().spawn(above(member.mob), TextDisplay.class, text -> {
            text.setPersistent(false);
            DisplayModels.mark(text);
            text.text(MobBody.name(member.kind, mobs.getMobLevel(member.mob)));
            text.setBillboard(Display.Billboard.CENTER);
            text.setViewRange(.5f);
            text.setTeleportDuration(STEP + 1);
        });
    }
    private static void follow(Member member) {
        if (!member.mob.isCustomNameVisible()) member.name.remove();
        if (!member.name.isValid()) { member.name = null; return; }
        Location at = above(member.mob);
        if (!at.getWorld().equals(member.name.getWorld()) || at.distanceSquared(member.name.getLocation()) > .0004) member.name.teleport(at);
    }
    private static Location above(Mob mob) {
        Location at = mob.getLocation();
        at.setY(at.getY() + mob.getHeight() + NAME_HEIGHT);
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }
}
