package com.customrpg.mobs;

import com.destroystokyo.paper.entity.ai.*;
import com.destroystokyo.paper.profile.ProfileProperty;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.*;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.util.BoundingBox;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Gives a creature the body, the strength and the clothes of its kind, and takes away what vanilla would add. */
public final class MobBody {
    static final TextColor GREY = TextColor.color(0x9AA0AC), WHITE = TextColor.color(0xF2F2F2), GOLD = TextColor.color(0xE8B84B), RED = TextColor.color(0xD9483B);
    /** Elites stand out even when their author forgot about it. */
    private static final double ELITE_SCALE = 1.2, BIG = 1.4, BIG_STEP = 1.1;
    private MobBody() {}

    /**
     * To be called before the creature enters the world and before it gets its health.
     * @return the space it is going to fill; the creature itself grows only with its first tick
     */
    public static BoundingBox dress(Mob mob, MobKind kind, Location at) {
        var body = kind.body();
        if (mob instanceof Slime slime) slime.setSize(body.size());
        if (mob instanceof Ageable ageable) { if (body.baby()) ageable.setBaby(); else ageable.setAdult(); }
        if (mob instanceof Breedable breedable) breedable.setAgeLock(true);
        double scale = kind.tier() == MobKind.Tier.ELITE && body.scale() == 1 ? ELITE_SCALE : body.scale(), half = mob.getWidth() * scale / 2;
        var room = new BoundingBox(at.getX() - half, at.getY(), at.getZ() - half, at.getX() + half, at.getY() + mob.getHeight() * scale, at.getZ() + half);

        set(mob, Attribute.SCALE, scale);
        if (scale >= BIG) set(mob, Attribute.STEP_HEIGHT, BIG_STEP);
        set(mob, Attribute.KNOCKBACK_RESISTANCE, kind.stats().knockback());
        set(mob, Attribute.FOLLOW_RANGE, kind.stats().follow());
        set(mob, Attribute.SPAWN_REINFORCEMENTS, 0);
        var speed = mob.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(speed.getBaseValue() * (1 + kind.stats().speed()));

        mob.setInvisible(body.invisible());
        mob.setSilent(body.silent());
        mob.setCanPickupItems(false);
        mob.setRemoveWhenFarAway(false);
        switch (mob) {
            case Zombie zombie -> zombie.setShouldBurnInDay(false);
            case AbstractSkeleton skeleton -> skeleton.setShouldBurnInDay(false);
            case Phantom phantom -> phantom.setShouldBurnInDay(false);
            case PiglinAbstract piglin -> piglin.setImmuneToZombification(true);
            case Hoglin hoglin -> hoglin.setImmuneToZombification(true);
            case Raider raider -> raider.setCanJoinRaid(false);
            default -> {}
        }
        var worn = mob.getEquipment();
        worn.clear();
        kind.look().forEach((slot, piece) -> worn.setItem(slot.place, item(piece, kind.tier() != MobKind.Tier.NORMAL && slot == MobKind.Slot.HAND), true));
        for (var slot : MobKind.Slot.values()) worn.setDropChance(slot.place, 0);
        return room;
    }
    /** Habits are not saved with a creature, so this is repeated whenever its chunk is loaded. */
    static void teach(Mob mob, MobGoals goals) {
        if (mob instanceof Creature creature) {
            goals.removeGoal(creature, VanillaGoal.RESTRICT_SUN);
            goals.removeGoal(creature, VanillaGoal.FLEE_SUN);
        }
        if (mob instanceof Wolf wolf) goals.removeGoal(wolf, VanillaGoal.WOLF_BEG);
        if (mob instanceof Drowned drowned) {
            goals.removeGoal(drowned, VanillaGoal.DROWNED_GO_TO_WATER);
            goals.removeGoal(drowned, VanillaGoal.DROWNED_ATTACK);
            goals.addGoal(drowned, 2, new AshoreGoal(drowned));
        }
    }
    private static void set(Mob mob, Attribute attribute, double value) {
        var instance = mob.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    /** {@code [Lv.12] 無面斥候}, with a sign in front of elites and bosses. */
    public static Component name(MobKind kind, int level) {
        var title = Component.text("[Lv." + level + "] ", GREY);
        return switch (kind.tier()) {
            case NORMAL -> title.append(Component.text(kind.name(), WHITE));
            case ELITE -> Component.text("◆ ", GOLD).append(title).append(Component.text(kind.name(), GOLD));
            case BOSS -> Component.text("☠ ", RED).append(title).append(Component.text(kind.name(), RED));
        };
    }

    private static ItemStack item(MobKind.Piece piece, boolean shine) {
        var item = ItemStack.of(Material.matchMaterial(piece.item()));
        if (piece.color() >= 0) item.editMeta(LeatherArmorMeta.class, leather -> leather.setColor(Color.fromRGB(piece.color())));
        if (!piece.trim().isEmpty()) item.editMeta(ArmorMeta.class, armor -> armor.setTrim(trim(piece.trim())));
        if (!piece.texture().isEmpty()) item.editMeta(SkullMeta.class, skull -> {
            var profile = Bukkit.createProfile(UUID.nameUUIDFromBytes(piece.texture().getBytes(StandardCharsets.UTF_8)));
            profile.setProperty(new ProfileProperty("textures", piece.texture()));
            skull.setPlayerProfile(profile);
        });
        if (piece.glint() || shine) item.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
        return item;
    }
    private static ArmorTrim trim(String text) {
        int slash = text.indexOf('/');
        return new ArmorTrim(MobKind.TRIM_MATERIALS.get(NamespacedKey.minecraft(text.substring(slash + 1))), MobKind.TRIM_PATTERNS.get(NamespacedKey.minecraft(text.substring(0, slash))));
    }
}
