package com.customrpg.worldevent.kinds;

import com.customrpg.rewards.MobSlainEvent;
import com.customrpg.vfx.*;
import com.customrpg.worldevent.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Soldiers in the colours of one alliance attack a camp of another. Under the uniforms there is nobody. The flag of the
 * camp has to fly until three waves and their officer are beaten; in his empty armour lies the order.
 */
public final class FacelessRaid extends WorldEvent {
    private static final int WAVES = 3, GRASP = 4, REST = 5;
    private final Anchor camp = new Anchor(VisualStage.v(site().at()));
    private Props.Colours ours, theirs;
    private Location flag;
    private double health = 1;
    private int wave, rest = 3, quiet;
    private boolean officer;
    private Location fallen;

    public FacelessRaid(Start start) { super(start); }

    @Override protected void called() {
        ours = Props.Colours.of(alliance());
        var others = new ArrayList<>(List.of(Props.Colours.values()));
        others.remove(ours);
        theirs = others.get(random.nextInt(others.size()));
    }
    /** Whose camp it is: that of the nearest people with an alliance. */
    private String alliance() {
        var crown = plugin.getCrownWorld();
        if (crown == null || !crown.is(site().world())) return Props.Colours.values()[random.nextInt(3)].people;
        Location at = site().at();
        return crown.data().places().values().stream().filter(place -> !Props.Colours.of(place.alliance()).people.isEmpty() && !place.alliance().isEmpty() && !place.alliance().equals("中立"))
                .min(Comparator.comparingDouble(place -> place.area().distance(at.getX(), at.getZ()))).map(com.customrpg.crown.CrownData.Place::alliance).orElse("曙光");
    }
    @Override protected void begin() {
        Location ground = Ground.near(site().at(), 12);
        flag = ground == null ? site().at() : ground;
        camp.value = 1;
        camp.move(VisualStage.v(flag));
        show("camp", site().at(), new Vector(0, 0, 1), new RaidVfx.Camp(camp, ours));
        for (int i = 0; i < 2; i++) {
            Location at = Ground.near(flag.clone().add(i == 0 ? -2.6 : 1.6, 0, i == 0 ? 3.4 : -2.8), 3);
            int which = i;
            if (at != null) actor(Villager.class, at.setDirection(flag.toVector().subtract(at.toVector())), villager -> {
                villager.setVillagerType(which == 0 ? Villager.Type.PLAINS : Villager.Type.SNOW);
                villager.setProfession(which == 0 ? Villager.Profession.CARTOGRAPHER : Villager.Profession.NONE);
                villager.setPose(Pose.SNEAKING, true);
            });
        }
        say("旅人", spec.line("hello").replace("{enemy}", theirs.people));
    }
    @Override protected Location place() { return flag == null ? site().at() : flag; }

    @Override protected void second(int second) {
        for (Player player : near(14)) contribution.add(player.getUniqueId(), foes() > 0 ? .12 : 0);
        pullAtTheFlag();
        if (health <= 0) { finish(false); return; }
        if (foes() > 0) {
            quiet = 0;
            revealLast();
            return;
        }
        // A wave is over. A short breath, then the next; after the officer it is decided.
        if (officer) { finish(true); return; }
        if (wave > 0 && quiet++ == 0) say("旅人", spec.line("between"));
        if (--rest > 0) return;
        rest = REST;
        quiet = 0;
        next();
    }
    private void next() {
        int crowd = crowd();
        if (wave == WAVES) {
            officer = true;
            title("軍官", theirs.people + "的軍服，燙得很平", 48);
            sound(flag, "event.raid.horn", 1.2f, .7f);
            wave(List.of(level() >= 45 ? "faceless_colonel" : level() >= 30 ? "faceless_siege" : "faceless_standard"), flag, 12, 16, RaidVfx.ASSEMBLY, at -> arrive(at, true));
            wave(squad(Math.min(6, crowd)), flag, 14, 20, RaidVfx.ASSEMBLY, at -> arrive(at, false));
            return;
        }
        wave++;
        sound(flag, "item.goat_horn.sound.2", 1.1f, .7f);
        tell("第 " + wave + " 波，穿" + theirs.people + "的衣服。");
        wave(squad(Math.min(14, 2 + wave + (int) Math.round(1.6 * (crowd - 1)))), flag, 15, 21, RaidVfx.ASSEMBLY, at -> arrive(at, false));
    }
    private void arrive(Location at, boolean big) { show("assemble", at, flag.toVector().subtract(at.toVector()).setY(0).add(new Vector(0, 0, 1e-3)), new RaidVfx.Assemble(big)); }
    /** Who wears these colours at this level; every third one shoots. */
    private List<String> squad(int size) {
        String shooter = level() >= 30 ? "faceless_crossbow" : level() >= 12 ? "faceless_archer" : "faceless_slinger";
        String soldier = level() < 8 ? "faceless_scout" : switch (theirs) {
            case DAWN -> level() >= 45 ? "faceless_elite_blue" : "faceless_soldier_blue";
            case DEEP -> level() >= 45 ? "faceless_elite_purple" : level() >= 30 ? "faceless_heavy_purple" : "faceless_soldier_purple";
            case EMBER -> level() >= 45 ? "faceless_elite_red" : "faceless_heavy_red";
        };
        List<String> squad = new ArrayList<>();
        for (int i = 0; i < size; i++) squad.add(i % 3 == 2 ? shooter : soldier);
        return squad;
    }
    /** Whoever has no one to fight walks to the flag and pulls it down. Friends beside it pull it up again. */
    private void pullAtTheFlag() {
        int hands = 0;
        for (LivingEntity foe : foeBodies()) {
            if (foe.getLocation().distanceSquared(flag) < GRASP * GRASP) hands++;
            else if (foe instanceof Mob mob && mob.getTarget() == null) mob.getPathfinder().moveTo(flag, 1.1);
        }
        camp.phase = hands;
        if (hands > 0) {
            health -= .011 * Math.min(hands, 6);
            sound(flag, "entity.leash_knot.break", .8f, .6f);
        } else if (health < 1 && !near(flag, GRASP).isEmpty()) health = Math.min(1, health + .015);
        camp.value = Math.max(0, health);
    }
    @Override protected void slain(MobSlainEvent event) {
        credit(event);
        if (event.tier().equals("ELITE")) fallen = event.mob().getLocation();
    }
    @Override protected void decided(boolean won) {
        if (!won) {
            camp.value = 0;
            sound(flag, "block.wool.break", 1, .5f);
            later(60, camp::end);
            return;
        }
        Location at = fallen == null ? flag : fallen;
        show("order", at, new Vector(0, 0, 1), new RaidVfx.Order());
        sound(flag, "ui.toast.challenge_complete", .6f, 1);
        later(30, () -> tell("空盔甲裡有一張命令：「" + spec.line("orders") + "」"));
        later(90, () -> say("旅人", spec.line("thanks")));
        later(200, camp::end);
    }
    @Override protected int linger() { return 12; }

    @Override protected Component goal(Player player) {
        String now = officer ? "打倒軍官" : foes() > 0 ? "第 " + wave + "/" + WAVES + " 波，剩 " + foes() : "守住旗子";
        return Component.text(now + "　旗 " + Math.round(health * 100) + "%", health < .35 ? NamedTextColor.RED : NamedTextColor.WHITE);
    }
}
