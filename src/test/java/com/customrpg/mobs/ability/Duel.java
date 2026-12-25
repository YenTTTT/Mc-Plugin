package com.customrpg.mobs.ability;

import com.customrpg.mobs.*;
import com.customrpg.mobs.MobKind.*;
import com.customrpg.mobs.combat.Theme;
import com.customrpg.talents.TalentBranch;
import com.customrpg.talents.runtime.Arena;
import com.customrpg.managers.MobManager;
import com.customrpg.testing.TestItems;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The hero of the arena at 0,0 and monsters that face him from the +z side. */
public final class Duel {
    public static final Theme SOLDIER = new Theme(0x4A78C8, 0xDCE8FF, "iron_block"), BEAST = new Theme(0xE8502C, 0xFFD27A, "magma_block");
    public final Arena arena = Arena.of(TalentBranch.FIRE);
    final Pack pack = new Pack();
    /** Brought into the world by abilities. */
    final List<Arena.Fighter> helpers = new ArrayList<>();
    final ItemStack[] bag = TestItems.bag(arena.player);
    private final MobManager mobs = mock(MobManager.class, withSettings().stubOnly());

    public Duel() {
        bag[0] = TestItems.of(Material.EMERALD, 10);
        when(arena.plugin.getMobManager()).thenReturn(mobs);
        when(mobs.spawnReservedMob(anyString(), any(), anyInt(), any())).thenAnswer(call -> {
            Location at = call.getArgument(1);
            Arena.Fighter made = arena.monster(Husk.class, EntityType.HUSK, at.getX(), at.getZ());
            made.height = 1.2;
            call.<Consumer<LivingEntity>>getArgument(3).accept(made.body);
            helpers.add(made);
            return made.body;
        });
    }

    public static MobKind kind(String id, Theme theme, AbilitySpec... abilities) {
        return new MobKind(id, "木樁", "", Family.CONSTRUCT, Tier.NORMAL, 1, 60, Map.of(), null, new Body(EntityType.HUSK, 1, false, false, false, 0),
                new Stats(1, 1, 0, 0, 24), Map.of(), theme, Voice.NONE, List.of(abilities), List.of(), List.of(), Set.of());
    }
    /** An ability with the numbers its author suggests and some changes. */
    public static AbilitySpec spec(String type, Object... changes) {
        AbilitySpec usual = Abilities.of(type).example();
        Map<String, Object> values = new HashMap<>(usual.values());
        double damage = usual.damage();
        int windup = usual.windup();
        for (int i = 0; i < changes.length; i += 2) switch ((String) changes[i]) {
            case "damage" -> damage = ((Number) changes[i + 1]).doubleValue();
            case "windup" -> windup = (int) changes[i + 1];
            default -> values.put((String) changes[i], changes[i + 1]);
        }
        return new AbilitySpec(type, usual.every(), usual.near(), usual.far(), windup, damage, usual.below(), values);
    }
    Arena.Fighter last;
    Actor monster(double x, double z, Theme theme) { return monster(x, z, kind("dummy", theme)); }
    Actor monster(double x, double z, MobKind kind) {
        last = arena.monster(Husk.class, EntityType.HUSK, x, z);
        Actor actor = new Actor(arena.plugin, pack, (Mob) last.body, kind);
        pack.join(actor);
        return actor;
    }
    Actor opponent(AbilitySpec spec, Theme theme) { return opponent(spec, kind("dummy", theme)); }
    /** A monster that can use the ability against the hero, with everything around it that gives the ability a meaning. */
    Actor opponent(AbilitySpec spec, MobKind kind) {
        double distance = Math.clamp((spec.near() + spec.far()) / 2, 1.5, 6.5);
        if (spec.type().equals("burst")) distance = 1.5;
        if (spec.type().equals("mend")) { monster(3, distance + 1.5, kind); last.health(1000).health = 400; }
        Actor actor = monster(0, distance, kind);
        if (spec.type().equals("trail")) last.walking(0, -.15);
        if (spec.type().equals("fade")) last.walking(0, -.2);
        return actor;
    }
    /** Uses it. What only happens at death kills the monster first, and there is no cast then. */
    Cast cast(Actor actor, AbilitySpec spec) {
        Abilities.validate(spec);
        if (spec.type().equals("burst")) {
            arena.kill(last);
            Abilities.of("burst").gone(actor, spec, true);
            actor.calm();
            return null;
        }
        Cast cast = new Cast(actor, spec, arena.player);
        Abilities.of(spec.type()).use(cast);
        return cast;
    }
}
