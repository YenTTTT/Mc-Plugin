package com.customrpg.mobs;

import com.customrpg.mobs.ability.Abilities;
import com.customrpg.mobs.ability.Duel;
import com.customrpg.talents.runtime.Arena;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Mob;
import org.junit.jupiter.api.Test;

import java.nio.file.*;
import java.util.*;

class DraftFights {
    @Test void table() throws Exception {
        Map<String, YamlConfiguration> files = new TreeMap<>();
        try (var list = Files.list(Path.of(System.getProperty("mobs.folder")))) {
            for (Path file : list.filter(path -> path.toString().endsWith(".yml")).toList()) { var yaml = new YamlConfiguration(); yaml.load(file.toFile()); files.put(file.getFileName().toString(), yaml); }
        }
        MobKinds kinds = MobKinds.read(files, spec -> {});
        StringBuilder out = new StringBuilder();
        for (MobKind kind : kinds.all()) {
            try { kind.abilities().forEach(Abilities::validate); } catch (IllegalArgumentException wrong) { out.append("BAD ").append(kind.id()).append(": ").append(wrong.getMessage()).append('\n'); continue; }
            Map<String, Integer> uses = new TreeMap<>();
            double still = 0; int busy = 0, total = 0, minutes = 4, errors = 0;
            for (int seed = 0; seed < minutes; seed++) {
                Duel duel = new Duel();
                Arena arena = duel.arena;
                MobBrains brains = new MobBrains(arena.plugin, new Random(seed));
                boolean shy = Set.of(EntityType.PILLAGER, EntityType.STRAY, EntityType.SKELETON, EntityType.BOGGED, EntityType.BLAZE).contains(kind.body().entity());
                Arena.Fighter made = arena.monster(Husk.class, EntityType.HUSK, 0, 12);
                made.health(1000);
                arena.hero.health(1_000_000);
                brains.attach((Mob) made.body, kind);
                String last = "";
                for (int i = 0; i < 1200; i++) {
                    arena.tick(1);
                    brains.tick();
                    arena.hero.at = new Location(arena.world, 0, Arena.FLOOR, 0);
                    if (i == 600) made.health = 250;
                    String now = brains.doing((Mob) made.body);
                    if (!now.isEmpty()) busy++;
                    if (!now.isEmpty() && !now.equals(last)) { uses.merge(now, 1, Integer::sum); total++; }
                    last = now;
                    double far = Math.hypot(made.at.getX(), made.at.getZ()), want = shy ? 9 : 2, step = .14 * (1 + kind.stats().speed());
                    if (now.isEmpty() && far > want) { made.at.setX(made.at.getX() * (1 - step / far)); made.at.setZ(made.at.getZ() * (1 - step / far)); }
                    if (far > .1) made.at.setDirection(new org.bukkit.util.Vector(-made.at.getX(), 0, -made.at.getZ()));
                }
                errors += arena.recorder.failures.size();
                still += arena.hero.taken();
            }
            out.append(String.format(Locale.ROOT, "%-24s %-6s %4.1f uses/min  busy %2d%%  %5.1f k/min  %s%s speed %.2f%n", kind.id(), kind.tier(), total / (double) minutes, busy / (12 * minutes), still / minutes, uses, errors > 0 ? " ERRORS " + errors : "", kind.stats().speed()));
        }
        Files.writeString(Path.of(System.getProperty("mobs.table")), out);
    }
}
