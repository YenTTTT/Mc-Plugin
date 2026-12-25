package com.customrpg.crown.boss;

import com.customrpg.crown.CrownData;
import com.customrpg.mobs.combat.Act;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxRuntime.*;
import com.customrpg.vfx.VfxMath.V;
import org.bukkit.Location;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.util.*;

import static com.customrpg.vfx.VfxShapes.*;

/** The smallest complete fight: two blows, a rolling line, one helper, and a lantern that opens it. Copy it to begin a new one. */
final class SampleFight extends Fight {
    static final String YAML = """
            chances: {weapon: 0.35, set: 0.5, accessory: 0.15}
            bosses:
              sample:
                arena: {center: [100, 200], radius: 10}
                phases: [0.5]
                adds: 1
                theme: {color: '#5FD3D3', accent: '#FFFFFF', block: stone}
                attacks:
                  blow: {k: 1.2, windup: 1.2, cooldown: 1, rest: 0.8, weight: 3, far: 7}
                  line: {k: 1.5, windup: 1.5, cooldown: 4, rest: 0.8, weight: 3}
                  call: {k: 0, windup: 1, cooldown: 20, rest: 0.8, weight: 2, from: 2}
                lines: {hint: hint, opening: 「opening」, enrage: enrage, reset: reset, end: end, phase2: 「two」}
                loot:
                  core: core_mill
                  weapons: [hollow_sword, millstone_hammer]
                  set: mill
                  accessory: hollow_helmet
                  items: ['vanilla:emerald*2-4']
            """;
    static final CrownData.Boss BOSS = new CrownData.Boss("sample", "樣本", 1, new CrownData.Point(97, 60, 200, 0), new CrownData.Point(108, 60, 200, 0), 9, "「開始。」", 7, "mill");
    static YamlConfiguration yaml() {
        var yaml = new YamlConfiguration();
        try { yaml.loadFromString(YAML); } catch (InvalidConfigurationException broken) { throw new AssertionError(broken); }
        return yaml;
    }
    static BossPlan plan() { return BossPlan.read(yaml(), new ArrayList<>()).get("sample"); }
    static BossStage stage(int heroes) { return new BossStage(BOSS, plan(), SampleFight::new, heroes, 7); }

    private Anchor lantern;
    private long next;

    SampleFight(Setting setting) {
        super(setting);
        attack("blow", (attack, target) -> strike(attack, circle(target.getLocation(), 2.4), ONLY));
        attack("line", this::line);
        attack("call", (attack, target) -> act().later(attack.windup, () -> add("mill_rat", ahead(2))));
    }
    private Act line(Attack attack, Player target) {
        Act act = act();
        Location from = at();
        var way = forward();
        warn(act, lane(from, way, 12, 2), attack.windup);
        return moving(act, attack.windup, 24, i -> circle(from.clone().add(way.clone().multiply(i * .5)), 1)::covers, attack.k, ONLY);
    }
    @Override protected int entrance() { show("enter", new Puff(40)); return 40; }
    @Override protected int fall() { show("fall", new Puff(60)); return 60; }
    @Override protected int phase(int number) { return 20; }
    @Override protected void tick() {
        if (now() < next || !spots().isEmpty() || isOpen()) return;
        next = now() + 200;
        Location at = arena.at(0, 5).add(0, 1, 0);
        lantern = fixture("lantern", at, forward(), Lamp::new);
        spot(at, 1, 1).tough(.03).onBreak((by, share) -> { lantern.end(); open(80); });
    }
    private record Puff(int duration) implements Effect {
        @Override public void frame(int age, Canvas c) { if (age == 0) c.sound(Layer.IMPACT, "block.bell.use", 1, .6f); if (age % 8 == 0) c.point(Layer.BODY, Paint.of(ParticleKind.SOUL), new V(0, 1, 0)); }
    }
    private static final class Lamp extends TrackedEffect {
        Lamp(Anchor anchor) { super(anchor, VfxRuntime.MAX_DURATION, 10); }
        @Override protected void draw(int age, double closing, Canvas c) {
            c.model(0, Look.block("soul_lantern"), new V(0, .5, 0), 1 - closing, VfxMath.Quat.IDENTITY);
            BossVfx.beckon(c, 1, new V(0, .4, 0), .9, 1 - closing, age);
        }
    }
}
