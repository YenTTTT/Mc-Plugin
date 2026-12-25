package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.talents.runtime.*;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** The skills of firearms. */
final class GunArts extends ArtRuntime {
    GunArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("powder_jump", this::powderJump).value("range", 4, 9).value("back", .4, 1.6);
        active("both_barrels", this::bothBarrels).value("range", 3, 8);
        active("bell_bullet", this::bellBullet).value("targets", 1, 6).value("range", 3, 10);
        active("eight_embers", this::eightEmbers).value("range", 12, 36);
        active("mortar", this::mortar).value("range", 12, 32).value("radius", 2, 6);
        active("hole_in_the_world", this::hole).value("range", 16, 48);
    }
    private static Location muzzle(Player player) {
        Vector way = player.getEyeLocation().getDirection();
        return player.getEyeLocation().add(way.clone().multiply(.9)).add(new Vector(-way.getZ(), 0, way.getX()).multiply(.25)).add(0, -.25, 0);
    }
    private void recoil(Player player, double strength, double lift) { player.setVelocity(Targeting.flat(player).multiply(-strength).setY(lift)); player.setFallDistance(0); }

    private boolean powderJump(Cast cast) {
        Player player = cast.source; double range = cast.value("range"); Vector way = player.getEyeLocation().getDirection();
        show(cast, muzzle(player), way, GunVfx.muzzle(theme(cast), 1, range, Math.toRadians(25), true));
        hitAll(cast, targeting.cone(player, player.getEyeLocation(), way, range, 55), cast.power());
        recoil(player, cast.value("back"), .42); wards.ward(player, .3, 12);
        return true;
    }
    private boolean bothBarrels(Cast cast) {
        Player player = cast.source; double range = cast.value("range"); Vector way = player.getEyeLocation().getDirection();
        show(cast, muzzle(player), way, GunVfx.muzzle(theme(cast), 2, range, Math.toRadians(32), false));
        for (LivingEntity target : hitAll(cast, targeting.cone(player, player.getEyeLocation(), way, range, 68), cast.power())) shove(cast, target, player.getLocation(), .95, .3);
        recoil(player, .35, .12);
        return true;
    }
    private boolean bellBullet(Cast cast) {
        LivingEntity first = targeting.aim(cast.source, 26);
        if (first == null) return noTarget(cast.source);
        List<LivingEntity> chain = chain(cast, first, cast.count("targets"), cast.value("range"));
        for (int i = 0; i < chain.size(); i++) {
            int step = i;
            Runnable jump = () -> {
                Location start = step == 0 ? muzzle(cast.source) : Targeting.chest(chain.get(step - 1)), end = Targeting.chest(chain.get(step));
                show(cast, start, flat(start, end), GunVfx.bellJump(theme(cast), v(end).sub(v(start)), 4, step));
                later(cast, 4, () -> hit(cast, chain.get(step), cast.power() * (step == 0 ? 1 : SECONDARY)));
            };
            if (i == 0) jump.run(); else later(cast, i * 5, jump);
        }
        return true;
    }
    private boolean eightEmbers(Cast cast) {
        every(cast, 1, 3, 8, i -> {
            Player player = cast.source; Location eye = player.getEyeLocation(), muzzle = muzzle(player); Vector way = eye.getDirection();
            double reach = targeting.reach(eye, way, cast.value("range")); LivingEntity target = targeting.aim(player, reach);
            Location end = target == null ? eye.clone().add(way.clone().multiply(reach)) : Targeting.chest(target);
            Vector line = end.toVector().subtract(muzzle.toVector());
            show(cast, muzzle, line, GunVfx.ember(theme(cast), Math.max(.5, line.length()), target != null, i));
            if (target != null) { hit(cast, target, cast.power() / 8); burn(cast, target, 40); }
        });
        return true;
    }
    private boolean mortar(Cast cast) {
        Location at = targeting.aimGround(cast.source, cast.value("range")), from = cast.source.getLocation();
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius");
        show(cast, from, flat(from, at), GunVfx.mortar(theme(cast), v(at).sub(v(from)), 34, radius));
        later(cast, 34, () -> { for (LivingEntity target : strikeAround(cast, at, radius, cast.power())) shove(cast, target, at, .6, .4); });
        return true;
    }
    private boolean hole(Cast cast) {
        Player player = cast.source; double range = cast.value("range"); int shot = 16;
        LivingEntity aimed = targeting.aim(player, range);
        Location from = muzzle(player), eye = player.getEyeLocation(); double reach = targeting.reach(eye, eye.getDirection(), range);
        Location end = aimed == null ? eye.clone().add(eye.getDirection().multiply(reach)) : Targeting.chest(aimed);
        Vector line = end.toVector().subtract(from.toVector());
        show(cast, from, line, GunVfx.hole(theme(cast), shot, Math.min(line.length(), 29)));
        if (aimed != null) controls.slow(player, aimed, .4, shot);
        later(cast, shot, () -> {
            if (aimed != null) hit(cast, aimed, cast.power());
            List<LivingEntity> others = new ArrayList<>(targeting.along(player, from, line.clone().normalize(), reach, .6));
            others.remove(aimed);
            for (int i = 0; i < others.size(); i++) hit(cast, others.get(i), cast.power() * (aimed == null && i == 0 ? 1 : SECONDARY));
        });
        return true;
    }
}
