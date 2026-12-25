package com.customrpg.crown.npc;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownTags;
import com.customrpg.crown.npc.Conversation.Sign;
import com.customrpg.utils.VisualActors;
import com.customrpg.vfx.VisualStage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.*;
import org.joml.*;

import java.lang.Math;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

/**
 * A character standing in the world: the body, the box one clicks on, the name above the head and everything that moves with it.
 * A look that belongs to certain steps of the story is hidden from everybody until they are let in.
 */
final class Actor {
    static final NamespacedKey NPC = new NamespacedKey("customrpg", "crown_npc");
    /** How far away the eyes notice somebody, at rest and at work. */
    private static final double NOTICES = 8, NOTICES_AT_WORK = 4, NEAR = 40, EARSHOT = 11;
    private static final Transformation SIGN = scaled(2.6f), STONE = scaled(.5f);
    final String id;
    final Person person;
    final Location home;
    private final Figure figure;
    private final CustomRPG plugin;
    /** Owner of the effects this character works with. */
    private final UUID workplace = UUID.randomUUID();
    private final List<Entity> parts = new ArrayList<>();
    private final List<Display> hat = new ArrayList<>();
    private final Map<Sign, Display> signs = new EnumMap<>(Sign.class);
    private final Map<UUID, Sign> reading = new HashMap<>();
    private final Set<UUID> admitted = new HashSet<>();
    private final LivingEntity body;
    private List<Player> near = List.of();
    private Bubble remark;
    private float yaw, pitch, glance;
    private int time = ThreadLocalRandom.current().nextInt(200), restless, quiet = 8 + ThreadLocalRandom.current().nextInt(20), remarkEnds;
    private long workEnds;

    Actor(CustomRPG plugin, String id, String name, Location home, Person person, Figure figure) {
        this.plugin = plugin; this.id = id; this.home = home; this.person = person; this.figure = figure;
        yaw = home.getYaw();
        body = (LivingEntity) spawn(home, figure.body().getEntityClass(), this::dress);
        spawn(home, Interaction.class, box -> {
            box.setInteractionWidth((float) Math.max(.95, figure.width() + .35));
            box.setInteractionHeight((float) Math.max(1.1, figure.height() + .15));
            box.setResponsive(true);
        });
        spawn(above(.18), TextDisplay.class, plate -> {
            var text = Component.text(name, person.side().color);
            plate.text(person.title().isEmpty() ? text : text.append(Component.newline()).append(Component.text(person.title(), NamedTextColor.GRAY)));
            plate.setBillboard(Display.Billboard.CENTER);
            plate.setBackgroundColor(Color.fromARGB(0));
            plate.setShadowed(true);
            plate.setViewRange(.45f);
        });
        for (Gear gear : figure.gear()) for (Gear.Part part : gear.parts()) {
            Display made = spawn(gear.head() ? home.clone().add(0, figure.neck(), 0) : home, BlockDisplay.class, display -> {
                display.setBlock(plugin.getServer().createBlockData("minecraft:" + part.block()));
                display.setTransformation(part.placed(figure.pixel()));
                display.setTeleportDuration(3);
            });
            if (gear.head()) hat.add(made);
        }
    }
    private static Transformation scaled(float scale) { return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()); }
    private <T extends Entity> T spawn(Location at, Class<T> type, java.util.function.Consumer<T> dress) {
        T made = at.getWorld().spawn(at, type, entity -> {
            entity.setPersistent(false);
            CrownTags.own(entity, "npc");
            entity.getPersistentDataContainer().set(NPC, PersistentDataType.STRING, id);
            if (!everybody()) entity.setVisibleByDefault(false);
            dress.accept(entity);
        });
        parts.add(made);
        return made;
    }
    private void dress(Entity entity) {
        LivingEntity actor = (LivingEntity) entity;
        VisualActors.mark(actor);
        actor.setAI(false);
        actor.setGravity(false);
        actor.setInvulnerable(true);
        actor.setSilent(true);
        actor.setCollidable(false);
        actor.setCanPickupItems(false);
        actor.setRemoveWhenFarAway(false);
        figure.dress(actor);
    }
    private boolean everybody() { return figure.seen().equals(StepRange.ALWAYS); }
    LivingEntity body() { return body; }
    boolean alive() { return body != null && body.isValid(); }
    /** A place above the head. */
    Location above(double height) { return home.clone().add(0, figure.height() + height, 0); }
    /** Where a bubble stands: over the name. */
    Location mouth() { return above(person.title().isEmpty() ? .55 : .8); }
    void remove() {
        parts.forEach(Entity::remove);
        signs.values().forEach(Entity::remove);
        if (remark != null) remark.remove();
        if (plugin.getVfxService() != null) plugin.getVfxService().cancel(workplace);
    }

    // ---- once a second

    /** @param allowed everybody in this world whose story has this look in it; @param wanted what floats over the head for a player */
    void second(List<Player> allowed, Set<UUID> listening, Function<Player, Sign> wanted) {
        near = allowed.stream().filter(player -> player.getLocation().distance(home) <= NEAR).toList();
        if (!everybody()) admit(allowed);
        for (Player player : near) sign(player, listening.contains(player.getUniqueId()) ? Sign.NONE : wanted.apply(player));
        if (near.isEmpty()) return;
        work();
        if (remark == null && --quiet <= 0) say(near.stream().filter(player -> player.getLocation().distance(home) <= EARSHOT && !listening.contains(player.getUniqueId())).toList());
    }
    private void admit(List<Player> allowed) {
        Set<UUID> now = new HashSet<>();
        for (Player player : allowed) if (now.add(player.getUniqueId()) && admitted.add(player.getUniqueId())) parts.forEach(part -> player.showEntity(plugin, part));
        admitted.removeIf(known -> {
            if (now.contains(known)) return false;
            Player player = plugin.getServer().getPlayer(known);
            if (player != null) {
                parts.forEach(part -> player.hideEntity(plugin, part));
                sign(player, Sign.NONE);
            }
            return true;
        });
    }
    /** Tools and sparks are one effect after the other, so nothing is left when everybody goes. */
    private void work() {
        var effect = person.habit().work(figure.scale());
        if (effect == null || plugin.getVfxService() == null || time < workEnds) return;
        double facing = Math.toRadians(home.getYaw());
        plugin.getVfxService().show(workplace, "npc_" + id, home, new org.bukkit.util.Vector(-Math.sin(facing), 0, Math.cos(facing)), effect, 0, VisualStage.AMBIENT);
        workEnds = time + effect.duration();
    }
    private void say(List<Player> readers) {
        quiet = 25 + ThreadLocalRandom.current().nextInt(30);
        if (readers.isEmpty() || person.remarks().isEmpty()) return;
        String text = person.remarks().get(ThreadLocalRandom.current().nextInt(person.remarks().size()));
        remark = new Bubble(plugin, mouth(), .9f, readers);
        remark.text(Component.text(text, NamedTextColor.GRAY));
        remarkEnds = time + 70 + text.length();
        for (Player reader : readers) reader.playSound(home, person.hello().sound(), .3f, person.hello().pitch());
    }
    void hush() { if (remark != null) { remark.remove(); remark = null; } }

    // ---- signs

    void sign(Player player, Sign wanted) {
        Sign before = wanted == Sign.NONE ? reading.remove(player.getUniqueId()) : reading.put(player.getUniqueId(), wanted);
        if (before == wanted || before == null && wanted == Sign.NONE) return;
        if (before != null && signs.containsKey(before)) player.hideEntity(plugin, signs.get(before));
        if (wanted != Sign.NONE) player.showEntity(plugin, signs.computeIfAbsent(wanted, this::hang));
        if (before != null && !reading.containsValue(before)) Optional.ofNullable(signs.remove(before)).ifPresent(Entity::remove);
    }
    private Display hang(Sign sign) {
        Location at = mouth();
        Display made = sign == Sign.SHOP ? at.getWorld().spawn(at.add(0, .25, 0), ItemDisplay.class, stone -> { veiled(stone); stone.setItemStack(ItemStack.of(Material.EMERALD)); stone.setTransformation(STONE); })
                : at.getWorld().spawn(at, TextDisplay.class, text -> {
            veiled(text);
            text.text(switch (sign) {
                case NEW -> Component.text("!", TextColor.color(0xFFC838), TextDecoration.BOLD);
                case READY -> Component.text("?", TextColor.color(0xFFC838), TextDecoration.BOLD);
                default -> Component.text("…", NamedTextColor.GRAY, TextDecoration.BOLD);
            });
            text.setBackgroundColor(Color.fromARGB(0));
            text.setShadowed(true);
            text.setTransformation(SIGN);
        });
        return made;
    }
    private void veiled(Display sign) {
        sign.setPersistent(false);
        CrownTags.own(sign, "npc");
        sign.setVisibleByDefault(false);
        sign.setBillboard(Display.Billboard.CENTER);
        sign.setBrightness(new Display.Brightness(15, 15));
        sign.setInterpolationDuration(20);
    }
    private void bob() {
        float lift = time / 20 % 2 == 0 ? .1f : 0;
        signs.forEach((sign, display) -> {
            var still = sign == Sign.SHOP ? STONE : SIGN;
            display.setInterpolationDelay(0);
            display.setTransformation(new Transformation(new Vector3f(0, lift, 0), still.getLeftRotation(), still.getScale(), still.getRightRotation()));
        });
    }
    /** Somebody left the server. */
    void forget(UUID player) {
        reading.remove(player);
        admitted.remove(player);
        near = near.stream().filter(other -> !other.getUniqueId().equals(player)).toList();
    }

    // ---- every other tick

    /** @param partner whom this one talks to right now, or null */
    void tick(Player partner) {
        time += 2;
        if (remark != null && time >= remarkEnds) hush();
        if (near.isEmpty()) return;
        if (time % 20 == 0) bob();
        double nod = gesture();
        Player seen = partner != null ? partner : closest(person.habit().busy() ? NOTICES_AT_WORK : NOTICES);
        if (seen != null) lookAt(seen.getEyeLocation(), nod);
        else {
            if (time >= restless) {
                var random = ThreadLocalRandom.current();
                glance = person.habit().busy() || random.nextInt(3) == 0 ? 0 : random.nextInt(-38, 39);
                restless = time + 50 + random.nextInt(120);
            }
            turn(home.getYaw() + glance, nod + (person.habit().busy() ? 24 : 0));
        }
    }
    private Player closest(double reach) {
        Player best = null;
        double distance = reach;
        for (Player player : near) {
            if (player.isDead() || !player.getWorld().equals(home.getWorld())) continue;
            double away = player.getLocation().distance(home);
            if (away <= distance) { best = player; distance = away; }
        }
        return best;
    }
    private void lookAt(Location eyes, double nod) {
        double x = eyes.getX() - home.getX(), z = eyes.getZ() - home.getZ(), y = eyes.getY() - home.getY() - figure.height() * .88;
        turn(Math.toDegrees(Math.atan2(-x, z)), Math.clamp(-Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), -45, 45) + nod);
    }
    /** The head goes first and slows down towards the end; the client lets the body follow. */
    private void turn(double wantedYaw, double wantedPitch) {
        float aside = Location.normalizeYaw((float) wantedYaw - yaw), down = (float) wantedPitch - pitch;
        if (Math.abs(aside) < 1 && Math.abs(down) < 1) return;
        yaw = Location.normalizeYaw(yaw + Math.clamp(aside * .3f, -13f, 13f));
        pitch += Math.clamp(down * .4f, -14f, 14f);
        if (body instanceof ArmorStand stand) {
            stand.setRotation(yaw, 0);
            stand.setHeadPose(new EulerAngle(Math.toRadians(pitch), 0, 0));
        } else body.setRotation(yaw, pitch);
        hat.forEach(part -> part.setRotation(yaw, pitch));
    }
    /** Small movements of the body itself. @return how far the head is lowered by them */
    private double gesture() {
        if (body instanceof ArmorStand stand && figure.arms().size() == 2) {
            double breath = Math.sin(time * .07) * .045;
            stand.setRightArmPose(figure.arms().get(0).add(breath, 0, breath * .5));
            stand.setLeftArmPose(figure.arms().get(1).add(-breath, 0, -breath * .5));
        }
        switch (person.habit()) {
            case PECK -> {
                int t = time % 160;
                if (t >= 60 && t < 96) {
                    if (t % 12 == 6) sound("entity.chicken.step", .4f, .6f);
                    return 62 * Math.abs(Math.sin((t - 60) * Math.PI / 12));
                }
            }
            case CHEER -> { if (time % 110 == 0) body.swingMainHand(); }
            case SHAKE -> {
                if (time % 420 == 0) { body.playEffect(EntityEffect.WOLF_SHAKE); sound("entity.wolf.shake", .5f, .6f); }
                else if (time % 420 == 200) sound("entity.wolf.pant", .4f, .6f);
            }
            case FLOWER -> {
                if (time % 700 == 0) { body.playEffect(EntityEffect.IRON_GOLEM_ROSE); sound("block.stone.step", .6f, .5f); }
                else if (time % 700 == 260) body.playEffect(EntityEffect.IRON_GOLEM_SHEATH);
            }
            default -> {}
        }
        return 0;
    }
    private void sound(String sound, float volume, float pitch) { for (Player player : near) player.playSound(home, sound, volume, pitch); }
}
