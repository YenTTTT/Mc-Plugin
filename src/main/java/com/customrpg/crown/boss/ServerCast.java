package com.customrpg.crown.boss;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownTags;
import com.customrpg.managers.MobManager;
import com.customrpg.vfx.DisplayModels;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.function.Consumer;

/** Bodies and speech bubbles in the real world. Everything it makes is marked, never saved and removed by the fight. */
final class ServerCast implements Cast {
    static final String OWNER = "boss";
    private static final double GEL = .52, TALL = 1.95, ENDLESS = 1e8;
    private static final int BUBBLE = 0xB0101014;
    private final CustomRPG plugin;
    ServerCast(CustomRPG plugin) { this.plugin = plugin; }

    @Override public LivingEntity boss(String kind, Location at, int level) {
        LivingEntity made = spawn(kind, at, level);
        if (made instanceof Mob mob) {
            plugin.getServer().getMobGoals().removeAllGoals(mob);
            // Piglins think with a brain instead of goals; only an unaware one obeys.
            if (mob instanceof PiglinAbstract) mob.setAware(false);
        }
        return made;
    }
    @Override public LivingEntity add(String kind, Location at, int level) { return spawn(kind, at, level); }
    private LivingEntity spawn(String kind, Location at, int level) {
        return plugin.getMobManager().spawnReservedMob(kind, at, level, ServerCast::own);
    }
    private static void own(Entity entity) {
        entity.setPersistent(false);
        CrownTags.own(entity, OWNER);
    }
    @Override public LivingEntity spot(Location at, double width, double height) {
        LivingEntity made = height > width * 1.4
                ? at.getWorld().spawn(at, Husk.class, husk -> { husk.setAdult(); husk.getEquipment().clear(); scale(husk, height / TALL); wait(husk); })
                : at.getWorld().spawn(at, Slime.class, slime -> { slime.setSize(1); scale(slime, width / GEL); wait(slime); });
        // Its own health means nothing, so it must never run out of it.
        MobManager.applyMobMaxHealth(made, ENDLESS);
        return made;
    }
    private static void scale(LivingEntity body, double scale) {
        var attribute = body.getAttribute(Attribute.SCALE);
        if (attribute != null) attribute.setBaseValue(Math.clamp(scale, .1, 8));
    }
    private static void wait(Mob body) {
        own(body);
        body.setInvisible(true);
        body.setSilent(true);
        body.setAI(false);
        body.setGravity(false);
        body.setCollidable(false);
        body.setRemoveWhenFarAway(false);
    }
    @Override public void bubble(LivingEntity who, Component line, int ticks) {
        Consumer<TextDisplay> dress = text -> {
            text.setPersistent(false);
            DisplayModels.mark(text);
            CrownTags.own(text, OWNER);
            text.text(line);
            text.setBillboard(Display.Billboard.CENTER);
            text.setBackgroundColor(Color.fromARGB(BUBBLE));
            text.setLineWidth(180);
            text.setTeleportDuration(2);
            text.setBrightness(new Display.Brightness(15, 15));
        };
        TextDisplay text = who.getWorld().spawn(over(who), TextDisplay.class, dress::accept);
        plugin.getMonsterCombat().scene(() -> text.isValid() && who.isValid()).every(2, 2, Math.max(1, ticks / 2), i -> text.teleport(over(who))).onEnd(done -> text.remove());
    }
    /** Above the name of the creature. */
    private static Location over(LivingEntity who) { return who.getLocation().add(0, who.getHeight() + .75, 0); }
    @Override public void turn(LivingEntity who, float yaw) { who.setRotation(yaw, 0); }
    @Override public void darken(Player who, int ticks) { who.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, ticks, 0, false, false, false)); }
}
