package com.customrpg.items.weapon.art;

import com.customrpg.items.weapon.effect.Wards;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.Anchor;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/** The skills of the weapons from world events. */
final class EventArts extends ArtRuntime {
    EventArts(TalentRuntimes hub, Wards wards) {
        super(hub, wards);
        active("red_crescent", this::redCrescent).value("range", 5, 14);
        active("eclipse", this::eclipse).value("radius", 2.5, 5);
        active("small_meteor", this::smallMeteor).value("radius", 2, 5);
        active("six_stars", this::sixStars).value("range", 5, 14).value("seconds", 3, 10);
        active("false_flag", this::falseFlag).value("seconds", 1, 4).value("radius", 2.5, 6).value("reach", 4, 10);
        active("three_masks", this::threeMasks).value("range", 10, 30);
        active("gold_glide", this::goldGlide).value("range", 4, 14);
        active("big_egg", this::bigEgg).value("radius", 2, 5);
    }

    private boolean redCrescent(Cast cast) {
        int ticks = 26; double range = cast.value("range"); VfxPlace place = new VfxPlace(cast.source.getLocation(), Targeting.flat(cast.source));
        show(cast, EventVfx.redCrescent(theme(cast), ticks, range));
        sweep(cast, 1, ticks, i -> { Location at = place.at(EventVfx.orbit((i + 1.0) / ticks, range)); return at.add(0, -1.1, 0); }, 2, i -> i * 2 < ticks ? 0 : 1, round -> cast.power() * (round == 0 ? .55 : .45), null);
        return true;
    }
    private boolean eclipse(Cast cast) {
        Location at = ahead(cast, 2.8);
        show(cast, EventVfx.eclipse(theme(cast), 16, cast.value("radius")));
        later(cast, 16, () -> { for (LivingEntity target : strikeAround(cast, at, cast.value("radius"), cast.power())) controls.slow(cast.source, target, .5, 40); });
        return true;
    }
    private boolean smallMeteor(Cast cast) {
        Location at = targeting.aimGround(cast.source, 16);
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius");
        show(cast, at, Targeting.flat(cast.source), EventVfx.smallMeteor(theme(cast), 18, radius));
        later(cast, 18, () -> { for (LivingEntity target : strikeAround(cast, at, radius, cast.power())) shove(cast, target, at, .4, .35); });
        return true;
    }
    private boolean sixStars(Cast cast) {
        Player player = cast.source; int[] left = {6}; int ticks = cast.ticks("seconds"), apart = 7; Anchor ring = follow(cast, player, 0);
        Vector way = Targeting.flat(player);
        show(cast, player.getLocation(), way, EventVfx.sixStars(theme(cast), ring, ticks, left));
        every(cast, 14, apart, (ticks - 14) / apart, i -> {
            if (left[0] <= 0) return;
            List<LivingEntity> near = targeting.around(player, player.getLocation(), cast.value("range"), 4);
            if (near.isEmpty()) return;
            LivingEntity target = near.getFirst();
            Location from = new VfxPlace(player.getLocation(), way).at(EventVfx.starAt(--left[0], 14 + i * apart));
            Vector aim = Targeting.chest(target).toVector().subtract(from.toVector()).normalize().multiply(.9);
            Shot star = shoot(cast, from, aim).homing(target, .35).thickness(.45).life(40);
            launch(star.onHit((shot, met) -> { hit(cast, met, cast.power() / 6); return true; }), EventVfx.starShot(theme(cast), star.anchor));
            if (left[0] == 0) ring.end();
        });
        return true;
    }
    private boolean falseFlag(Cast cast) {
        Player player = cast.source; Location at = player.getLocation(); int ticks = cast.ticks("seconds"); double radius = cast.value("radius");
        show(cast, EventVfx.falseFlag(theme(cast), ticks, radius));
        hub.stealth().hide(player, ticks, () -> {});
        player.setVelocity(Targeting.flat(player).multiply(-.9).setY(.35)); player.setFallDistance(0);
        every(cast, 2, 6, ticks / 6, i -> {
            for (LivingEntity target : targeting.around(player, at, cast.value("reach"))) {
                if (i == 0 && target instanceof Mob mob && !controls.boss(target)) mob.setTarget(null);
                if (target.getLocation().distance(at) > 1.4) shove(cast, target, at, -.24, .04);
            }
        });
        later(cast, ticks, () -> strikeAround(cast, at, radius, cast.power()));
        return true;
    }
    private boolean threeMasks(Cast cast) {
        Player player = cast.source; int shots = 8, ticks = 10 + shots * 10; Anchor masks = follow(cast, player, 0); Vector way = Targeting.flat(player);
        show(cast, player.getLocation(), way, EventVfx.threeMasks(theme(cast), masks, ticks));
        every(cast, 12, 10, shots, i -> {
            LivingEntity target = targeting.aim(player, cast.value("range"));
            if (target == null) target = targeting.around(player, player.getLocation(), 10, 4).stream().findFirst().orElse(null);
            if (target == null) return;
            LivingEntity met = target; Location from = new VfxPlace(player.getLocation(), way).at(EventVfx.MASKS[i % 3]), chest = Targeting.chest(met);
            show(cast, from, flat(from, chest), EventVfx.maskArrow(theme(cast), v(chest).sub(v(from)), 4));
            later(cast, 4, () -> hit(cast, met, cast.power() / shots));
        });
        return true;
    }
    private boolean goldGlide(Cast cast) {
        Player player = cast.source; Location start = player.getLocation(); Vector way = Targeting.flat(player); int ticks = 12; Anchor wings = follow(cast, player, 0); Set<UUID> met = new HashSet<>();
        boolean moves = rush(cast, way, cast.value("range"), ticks, at -> {
            for (LivingEntity target : targeting.around(player, at, 1.8, 2.5)) if (met.add(target.getUniqueId())) hit(cast, target, cast.power() * .5 * (met.size() == 1 ? 1 : SECONDARY));
        }, null);
        if (!moves) { wings.end(); return refuse(player, "前面飛不過去。雞也是這樣說的。"); }
        show(cast, EventVfx.goldWings(theme(cast), wings, ticks));
        show(cast, EventVfx.featherRain(theme(cast), 14, 10, cast.value("range")));
        later(cast, 22, () -> hitAll(cast, targeting.along(player, start.clone().add(0, .8, 0), way, cast.value("range"), 1.8), cast.power() * .5));
        return true;
    }
    private boolean bigEgg(Cast cast) {
        Location at = targeting.aimGround(cast.source, 16), from = cast.source.getLocation();
        if (at == null) return noGround(cast.source);
        double radius = cast.value("radius");
        show(cast, from, flat(from, at), EventVfx.bigEgg(theme(cast), v(at).sub(v(from)), 14, 28, radius));
        later(cast, 14, () -> strikeAround(cast, at, radius, cast.power() * .5));
        later(cast, 28, () -> strikeAround(cast, at, radius + .5, cast.power() * .5));
        return true;
    }
}
