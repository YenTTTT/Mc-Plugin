package com.customrpg.races.people;

import com.customrpg.talents.Talent;
import com.customrpg.talents.runtime.*;
import com.customrpg.utils.TalentMitigation;
import com.customrpg.vfx.*;
import org.bukkit.Location;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.*;

/** Stone, and what is under it. */
final class DwarfSkills extends RaceRuntime {
    /** Ticks between two looks at everybody who may stand firm, how long a blow finds him braced, and how far a step has to go to be one. */
    private static final int LOOK = 3, BRACED = 5; private static final double STEP = .06;
    /** How long the digging in takes before he can come up again. */
    static final int DIG = 8;
    /** The first blow of the hammer, the ticks between two, and how early and how late a press still meets one: what the player sees and what he presses each travel for some ticks. */
    static final int FIRST = 26, BEAT = 26, BLOWS = 3, EARLY = 4, LATE = 7;
    /** Whoever goes farther than this from his anvil has finished. */
    private static final double AWAY = 3.5;

    /** Where a dwarf has been since when, whether he stands firm by now, and the stones that were shown last. */
    private static final class Stand { Location at; long since, shown; boolean firm; Anchor stones; }
    /** Somebody at an anvil. The anvil itself counts the good blows, and the presses that missed. */
    private static final class Forge {
        final Cast cast; final Location at; final long since; final Anchor anvil;
        Forge(Cast cast, Location at, long since) { this.cast = cast; this.at = at; this.since = since; anvil = new Anchor(v(at)); }
    }
    private final Map<UUID, Stand> stands = new HashMap<>();
    private final Map<UUID, Forge> forges = new HashMap<>();
    /** How many good blows a glowing weapon has seen. */
    private final Map<UUID, Integer> heat = new HashMap<>();
    /** The walls that walk along, which show where a blow came from. */
    private final Map<UUID, DwarfVfx.Slabs> walls = new HashMap<>();

    DwarfSkills(TalentRuntimes hub) {
        super(hub, "dwarf");
        active("dwarf_bulwark", this::bulwark).value("seconds", 1, 30).value("less", 0, .6).value("slow", 0, .5);
        trait().value("wait", .3, 5).value("less", 0, .3);
        active("dwarf_tunnel", this::tunnel).value("seconds", 1, 5).value("speed", 0, .8).value("radius", 1, 5);
        active("dwarf_forge", this::forge).value("seconds", 1, 20).value("heat", 0, .1);
    }
    @Override protected Timeline scene(String skill) { return DwarfVfx.scene(skill); }

    private boolean bulwark(Cast cast) {
        Player dwarf = cast.source; Boon boon = lend(cast);
        boon.taken = 1 - cast.value("less"); boon.turns = false; speed(cast, dwarf, -cast.value("slow"), cast.ticks("seconds"));
        DwarfVfx.Slabs slabs = new DwarfVfx.Slabs(boon.anchor, cast.ticks("seconds")); walls.put(dwarf.getUniqueId(), slabs);
        boon.end = () -> { walls.remove(dwarf.getUniqueId()); hub.physique().giveBack(dwarf, cast.skill); };
        show(cast, dwarf.getLocation(), new Vector(0, 0, 1), slabs);
        return true;
    }
    @Override public void hurt(Player victim, LivingEntity attacker, double damage) {
        DwarfVfx.Slabs slabs = walls.get(victim.getUniqueId());
        if (slabs == null) return;
        Vector from = attacker.getLocation().toVector().subtract(victim.getLocation().toVector()); slabs.strike(Math.atan2(from.getX(), from.getZ()));
    }
    @Override protected void onTick(long now) {
        super.onTick(now);
        for (Forge forge : List.copyOf(forges.values())) if (away(forge)) finish(forge);
        if (now % LOOK == 0) for (Player dwarf : bearers()) stand(dwarf);
    }
    @Override protected void onCancel(Player player) {
        super.onCancel(player); UUID id = player.getUniqueId();
        Stand stand = stands.remove(id); if (stand != null && stand.stones != null) stand.stones.end();
        Forge forge = forges.remove(id); if (forge != null) forge.anvil.end();
    }
    @Override protected void onClear() { super.onClear(); stands.clear(); forges.values().forEach(forge -> forge.anvil.end()); forges.clear(); }

    // ---- 站得住

    private static boolean stayed(Player dwarf, Location at) { Location here = dwarf.getLocation(); return here.getWorld().equals(at.getWorld()) && here.distanceSquared(at) < STEP * STEP; }
    private void stand(Player dwarf) {
        Talent trait = trait(dwarf); Stand stand = stands.computeIfAbsent(dwarf.getUniqueId(), id -> new Stand());
        if (stand.at == null || !stayed(dwarf, stand.at)) {
            if (stand.stones != null) stand.stones.end();
            stand.at = dwarf.getLocation(); stand.since = now(); stand.firm = false; stand.stones = null;
        } else if (!stand.firm && now() - stand.since >= Math.round(trait.value("wait", 1) * 20)) { stand.firm = true; pile(dwarf, trait, stand); }
    }
    private void pile(Player dwarf, Talent trait, Stand stand) {
        Cast cast = trigger(dwarf, trait); stand.stones = follow(cast, dwarf, 0); stand.shown = now();
        show(cast, dwarf.getLocation(), new Vector(0, 0, 1), new DwarfVfx.Cairn(stand.stones), VisualStage.STATUS);
    }
    @Override public void mitigate(EntityDamageEvent event, Player victim, LivingEntity attacker, double baseline) {
        if (under(victim) != null) { avert(event); return; }
        super.mitigate(event, victim, attacker, baseline);
        Talent trait = trait(victim); Stand stand = trait == null ? null : stands.get(victim.getUniqueId());
        if (stand == null || !stand.firm || !stayed(victim, stand.at)) return;
        TalentMitigation.reduce(event, trait.value("less", 1));
        // The game asks for it right after the blow, and so do the throws of monsters.
        hub.physique().lend(victim, trait.id(), Attribute.KNOCKBACK_RESISTANCE, 1, AttributeModifier.Operation.ADD_NUMBER, BRACED);
        if (now() - stand.shown > DwarfVfx.Cairn.LASTS) pile(victim, trait, stand); stand.stones.phase++;
    }

    // ---- 鑽地

    private Boon under(Player dwarf) { return boon(dwarf, "dwarf_tunnel"); }
    private boolean tunnel(Cast cast) {
        if (peaceful(cast)) return false;
        Player dwarf = cast.source; int ticks = cast.ticks("seconds");
        if (!dwarf.isOnGround()) return refuse(dwarf, "腳下要有地才能挖。");
        Boon boon = lend(cast, ticks + 2);
        boon.end = () -> { hub.physique().giveBack(dwarf, cast.skill); hub.stealth().reveal(dwarf); };
        speed(cast, dwarf, cast.value("speed"), ticks + 2); hub.physique().lend(dwarf, cast.skill, Attribute.STEP_HEIGHT, .5, AttributeModifier.Operation.ADD_NUMBER, ticks + 2);
        // Whoever strikes or uses another skill down there gives himself away, and that brings him up.
        hub.stealth().hide(dwarf, ticks + 2, () -> { if (under(dwarf) == boon) burst(boon); });
        show(cast, new DwarfVfx.Dive()); show(cast, new DwarfVfx.Mound(boon.anchor, ticks + 2));
        later(cast, DIG, () -> again(cast, ticks - DIG, () -> burst(boon))); later(cast, ticks, () -> burst(boon));
        return true;
    }
    @Override public boolean dodges(Player victim, Entity attacker) { return under(victim) != null; }
    private void burst(Boon boon) {
        Cast cast = boon.cast; Player dwarf = cast.source; Location at = dwarf.getLocation(); double radius = cast.value("radius");
        List<LivingEntity> near = targeting.around(dwarf, at, radius, 3); hitAll(cast, near, cast.power());
        for (LivingEntity target : near) {
            Vector away = target.getLocation().toVector().subtract(at.toVector()).setY(0); double above = 1 - Math.min(1, away.length() / radius);
            if (!target.isDead()) controls.push(target, (away.length() < .1 ? new Vector() : away.normalize().multiply(.22)).setY(.5 + .35 * above));
        }
        show(cast, at, Targeting.flat(dwarf), new DwarfVfx.Burst(radius)); end(boon);
        dwarf.setFallDistance(0); dwarf.setVelocity(new Vector(0, .42, 0));
    }

    // ---- 打鐵

    private boolean forge(Cast cast) {
        Player dwarf = cast.source; Vector ahead = Targeting.flat(dwarf); Location eye = dwarf.getEyeLocation(), feet = dwarf.getLocation();
        double free = targeting.reach(eye, ahead, 2.3) - .5;
        if (free < 1.1) return refuse(dwarf, "前面沒有地方放鐵砧。");
        Location at = feet.clone().add(ahead.clone().multiply(free)), ground = targeting.ground(at, 1, 2);
        Forge forge = new Forge(cast, ground == null ? at : ground, now()); forges.put(dwarf.getUniqueId(), forge);
        show(cast, forge.at, ahead.clone().multiply(-1), new DwarfVfx.Anvil(forge.anvil));
        for (int i = 0; i < BLOWS; i++) {
            int blow = i, from = i == 0 ? DIG : FIRST + (i - 1) * BEAT + LATE + 1;
            later(cast, from, () -> again(cast, FIRST + blow * BEAT + LATE + 1 - from, () -> press(forge, blow)));
        }
        later(cast, FIRST + (BLOWS - 1) * BEAT + LATE + 1, () -> finish(forge));
        return true;
    }
    private boolean away(Forge forge) { return alive(forge.cast) && forge.cast.source.getLocation().distance(forge.at) > AWAY; }
    /** One press for each blow. A good one shows when the hammer is down, not before. */
    private void press(Forge forge, int blow) {
        int off = (int) (now() - forge.since) - FIRST - blow * BEAT;
        if (off < -EARLY || off > LATE) { forge.anvil.phase++; return; }
        if (off < 0) later(forge.cast, -off, () -> forge.anvil.value++); else forge.anvil.value++;
    }
    /** The third blow is over, or he walks away with what he has. */
    private void finish(Forge forge) {
        Cast cast = forge.cast; Player dwarf = cast.source; int good = (int) forge.anvil.value;
        if (!forges.remove(dwarf.getUniqueId(), forge)) return;
        forge.anvil.end(); close(cast);
        if (good == 0) { cast.stop(); return; }
        Boon boon = lend(cast); heat.put(dwarf.getUniqueId(), good); boon.end = () -> heat.remove(dwarf.getUniqueId());
        show(cast, new DwarfVfx.Glow(boon.anchor, good, cast.ticks("seconds")));
    }
    /** A hot weapon burns once a second, however fast it strikes, and it burns from the allowance for burning. */
    @Override public void basicHit(Player source, LivingEntity target, double damage) {
        super.basicHit(source, target, damage);
        Boon boon = boon(source, "dwarf_forge"); Integer good = heat.get(source.getUniqueId());
        if (boon == null || good == null) return;
        Cast burning = named(source, "dwarf_forge");
        if (!suffers(source, target, burning.skill)) show(burning, target.getLocation().add(0, target.getHeight() * .55, 0), Targeting.flat(source), new DwarfVfx.Scorch(good));
        dot(burning, target, good * boon.cast.value("heat"), 20);
    }
}
