package com.customrpg.worldevent.kinds;

import com.customrpg.gui.ActionBar;
import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.vfx.*;
import com.customrpg.worldevent.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * A bell nobody can find, fog, and people in it who do not fight. One of them has been counting for three hundred years
 * and always gets the same wrong answer from everybody. Thirteen is right.
 */
public final class FogBell extends WorldEvent {
    private static final int FOLK = 6, TOLL = 24;
    private record Echo(ArmorStand body, double phase, double far) {}
    private final Anchor fog = new Anchor(VisualStage.v(site().at()));
    private final List<Echo> folk = new ArrayList<>();
    private final Map<UUID, Integer> patience = new HashMap<>();
    private final Set<String> met = new HashSet<>();
    private Anchor count;
    private ArmorStand counter;
    private Location middle = site().at();
    private int age;
    private boolean angry;

    public FogBell(Start start) { super(start); }

    @Override protected void begin() {
        Location floor = Ground.near(site().at(), 12);
        if (floor != null) middle = floor;
        fog.move(VisualStage.v(middle));
        keep("fog", site().at(), new Vector(0, 0, 1), fresh -> new FogVfx.Fog(fog, fresh));
        toll(false);
        for (int i = 0; i < FOLK; i++) {
            Echo echo = new Echo(null, i * Math.PI * 2 / FOLK, random.nextDouble(6, 15));
            Location at = step(echo, 0);
            if (at != null) folk.add(new Echo(person(at, false), echo.phase, echo.far));
        }
        Location at = null;
        for (int i = 0; i < 20 && at == null; i++) {
            double angle = random.nextDouble(Math.PI * 2);
            at = Ground.near(middle.clone().add(Math.sin(angle) * 17, 0, Math.cos(angle) * 17), 7);
        }
        counter = person(at == null ? middle : at, true);
        count = new Anchor(VisualStage.v(counter.getLocation()));
        show("count", counter.getLocation(), new Vector(0, 0, 1), new FogVfx.Counting(count));
    }
    /** An empty white dress, as at the dance on the last evening. */
    private ArmorStand person(Location at, boolean sitting) {
        return actor(ArmorStand.class, at.setDirection(middle.toVector().subtract(at.toVector()).add(new Vector(0, 0, 1e-3))), body -> {
            body.setInvisible(true);
            body.setBasePlate(false);
            body.setArms(true);
            body.setGravity(false);
            Color dress = sitting ? Color.fromRGB(0xA9D3D3) : Color.fromRGB(0xDDE0DE);
            for (var part : List.of(EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                ItemStack item = new ItemStack(part == EquipmentSlot.CHEST ? Material.LEATHER_CHESTPLATE : part == EquipmentSlot.LEGS ? Material.LEATHER_LEGGINGS : Material.LEATHER_BOOTS);
                if (item.getItemMeta() instanceof LeatherArmorMeta leather) { leather.setColor(dress); item.setItemMeta(leather); }
                body.getEquipment().setItem(part, item);
            }
            if (sitting) body.getEquipment().setItemInMainHand(new ItemStack(Material.FLINT));
        });
    }
    private void toll(boolean last) {
        show("bell", middle, new Vector(0, 0, 1), new FogVfx.Bell(last));
        for (Player player : audience(160)) if (flat(player.getLocation(), middle) > 36) player.playSound(player.getLocation(), "block.bell.use", SoundCategory.AMBIENT, .35f, .5f);
    }
    /** Where an echo is after so many ticks: slow circles, as in a dance. */
    private Location step(Echo echo, int ticks) {
        double angle = echo.phase + ticks * .0032, far = echo.far + 1.6 * Math.sin(ticks * .011 + echo.phase);
        return Ground.near(middle.clone().add(Math.sin(angle) * far, 0, Math.cos(angle) * far), 6);
    }
    @Override protected Location place() { return middle; }
    @Override protected void tick() {
        if (!running() || ++age % 2 != 0) return;
        for (Echo echo : folk) {
            if (echo.body == null || !echo.body.isValid()) continue;
            Location at = step(echo, age);
            if (at == null) continue;
            at.add(0, .12 + .08 * Math.sin(age * .06 + echo.phase), 0);
            at.setYaw((float) Math.toDegrees(-echo.phase - age * .0032) - 90 + 12 * (float) Math.sin(age * .05));
            echo.body.teleport(at);
        }
    }
    @Override protected void second(int second) {
        for (Player player : near(FogVfx.RADIUS + 4)) {
            contribution.add(player.getUniqueId(), .03);
            if (second % 13 == 5) player.playSound(player.getLocation(), random.nextBoolean() ? "ambient.soul_sand_valley.mood" : "entity.allay.ambient_without_item", SoundCategory.AMBIENT, .35f, .5f);
        }
        if (angry) {
            revealLast();
            if (foes() == 0) { angry = false; tell("他們散開了。數數的聲音又從頭開始。"); contribution.players().forEach(patience::remove); }
            return;
        }
        if (second % TOLL == 0) toll(false);
        if (counter != null && second % 12 == 3) near(counter.getLocation(), 11).forEach(player -> player.sendMessage(Component.text("有人在數：", NamedTextColor.GRAY).append(Component.text(spec.line("counting"), NamedTextColor.WHITE))));
    }
    @Override protected void clicked(Player player, Entity actor) {
        if (!running() || angry) return;
        if (actor == counter) { ask(player); return; }
        sound(actor.getLocation(), "entity.allay.ambient_with_item", .7f, .6f);
        player.sendMessage(Component.text("霧裡的人：", spec.color()).append(Component.text(spec.line("echoes"), NamedTextColor.WHITE)));
        if (met.add(player.getUniqueId() + "/" + actor.getUniqueId())) contribution.add(player.getUniqueId(), .5);
    }
    @Override protected void struck(Player player, Entity actor) { if (running()) ActionBar.say(player, Component.text("手穿過去了，有點涼。", NamedTextColor.GRAY)); }
    private void ask(Player player) {
        if (patience.getOrDefault(player.getUniqueId(), 0) > now()) { ActionBar.say(player, Component.text("他還在數。等一下再問。", NamedTextColor.GRAY)); return; }
        patience.put(player.getUniqueId(), now() + 10);
        boolean[] answered = {false};
        plugin.getWorldEventManager().choices().ask(player, Component.text("數數的人", spec.color()), spec.line("question"), List.of("十二族。", "十三族。", "你數到哪裡了？"), number -> {
            if (answered[0] || !running() || angry || !playing(player) || flat(player.getLocation(), counter.getLocation()) > 12) return;
            answered[0] = true;
            contribution.add(player.getUniqueId(), number == 1 ? 3 : 1);
            switch (number) {
                case 0 -> twelve();
                case 1 -> { say("數數的人", spec.line("right")); finish(true); }
                default -> say("數數的人", spec.line("silly"));
            }
        });
    }
    private int now() { return age / 20; }
    /** He has heard that answer before, and so have the others. */
    private void twelve() {
        angry = true;
        say("數數的人", spec.line("wrong"));
        toll(false);
        int crowd = crowd();
        List<String> kinds = new ArrayList<>(Collections.nCopies(2 + crowd, "crown_echo"));
        kinds.addAll(Collections.nCopies((1 + crowd) / 2, "crown_echo_archer"));
        wave(kinds, counter.getLocation(), 5, 10, RaidVfx.ASSEMBLY, at -> show("assemble", at, counter.getLocation().toVector().subtract(at.toVector()).setY(0).add(new Vector(0, 0, 1e-3)), new RaidVfx.Assemble(false)));
    }
    @Override protected void slain(MobSlainEvent event) { credit(event); }
    @Override protected void decided(boolean won) {
        if (won) {
            count.phase = 1;
            later(20, () -> toll(true));
            later(70, fog::end);
            for (Echo echo : folk) later(70 + random.nextInt(30), () -> leave(echo.body));
            later(120, () -> { count.end(); leave(counter); });
        } else { fog.end(); count.end(); }
    }
    private void leave(ArmorStand body) {
        if (body == null || !body.isValid()) return;
        body.getWorld().spawnParticle(Particle.END_ROD, body.getLocation().add(0, 1, 0), 12, .25, .6, .25, .03);
        dismiss(body);
    }
    @Override protected int linger() { return 9; }

    @Override protected Component goal(Player player) {
        return Component.text(angry ? "他們生氣了，剩 " + foes() : "找到正在數數的人　" + clock(), NamedTextColor.WHITE);
    }
}
