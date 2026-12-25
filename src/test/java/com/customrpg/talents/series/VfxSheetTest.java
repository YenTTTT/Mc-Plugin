package com.customrpg.talents.series;

import com.customrpg.talents.*;
import com.customrpg.talents.runtime.*;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.V;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.Path;
import java.util.*;

/**
 * Draws skills as pictures. Not part of a normal build:
 * mvn -o -q test -Dtest=VfxSheetTest -Dvfx.sheets=fire -Dvfx.textures=&lt;unpacked minecraft-assets folder&gt;
 * Optional: -Dvfx.skill=fire_bolt  -Dvfx.frames=0,6,12  -Dvfx.view=side|top|front|back|eye (eye: what the caster sees)
 * -Dvfx.close=true (live only: the enemy stands within reach of a sword)
 * -Dvfx.live=true (a real cast in the arena)  -Dvfx.live=played (the caster also strikes, looks at the enemy and uses the keys a state gives)
 */
@EnabledIfSystemProperty(named = "vfx.sheets", matches = ".+")
class VfxSheetTest {
    /** Sixteen seconds of a player who keeps fighting. */
    private static void play(Arena arena) {
        Arena.Fighter foe = arena.fighters.stream().filter(f -> !(f.body instanceof org.bukkit.entity.Player)).findFirst().orElseThrow();
        for (int i = 0; i < 320 && (i < 5 || arena.vfx.stats().active() > 0); i++) {
            arena.lookAt(foe);
            if (i % 10 == 5) arena.strike(foe);
            if (i % 30 == 20) arena.press(i / 30 % 4);
            arena.tick(1);
        }
    }
    /** The rest of a cast, with what a variant may wait for: the key again at these ticks, or a player who crouches. */
    private static void settle(Arena arena, String skill, List<Integer> again) {
        for (int i = 0; i < 200 && (i < 5 || arena.vfx.stats().active() > 0); i++) { if (again.contains(i)) arena.again(skill); arena.tick(1); }
    }
    @Test void draw() throws Exception {
        String only = System.getProperty("vfx.skill", ""), view = System.getProperty("vfx.view", "");
        String how = System.getProperty("vfx.live", ""); boolean live = !how.isBlank(), played = how.equals("played");
        int[] frames = System.getProperty("vfx.frames", "").isBlank() ? null : Arrays.stream(System.getProperty("vfx.frames").split(",")).mapToInt(s -> Integer.parseInt(s.trim())).toArray();
        List<Integer> again = System.getProperty("vfx.again", "").isBlank() ? List.of() : Arrays.stream(System.getProperty("vfx.again").split(",")).map(s -> Integer.parseInt(s.trim())).toList();
        for (String name : System.getProperty("vfx.sheets").split(",")) {
            TalentBranch branch = TalentBranch.valueOf(name.trim().toUpperCase(Locale.ROOT));
            for (Talent talent : Arena.bundled(branch).talents().values()) {
                if (!only.isBlank() && !List.of(only.split(",")).contains(talent.id())) continue;
                List<VfxSheet.Frame> drawn; double ground;
                if (live) {
                    if (!talent.type().castable() && !talent.variant()) continue;
                    // A variant is seen by using the skill it changes.
                    String skill = talent.variant() ? talent.changes() : talent.id();
                    Arena arena = Boolean.getBoolean("vfx.close") ? EyeReport.close(branch) : SeriesContractTest.scene(branch);
                    if (Boolean.getBoolean("vfx.friend")) { var friend = arena.friend(-1.2, 3.6); friend.health = 40; arena.lookAt(friend); }
                    if (Boolean.getBoolean("vfx.crouch")) arena.crouch(true);
                    if (!SeriesContractTest.prepared(arena, skill)) { System.out.println(talent.id() + " does not cast"); continue; }
                    arena.keepFrames = true; arena.tick(1);
                    if (played) play(arena); else settle(arena, skill, again);
                    drawn = arena.frames; ground = Arena.FLOOR;
                } else {
                    Arena arena = Arena.of(branch);
                    var preview = arena.hub.preview(branch, talent.id(), 42);
                    if (preview == null) { System.out.println(talent.id() + " has no demonstration"); continue; }
                    var recorder = new VfxSheet.Recorder(); var runtime = new VfxRuntime(recorder, VfxRuntime.Limits.defaults(), () -> 0);
                    runtime.play(talent.id(), new VfxRuntime.Pose(UUID.randomUUID(), UUID.randomUUID(), V.ZERO, V.FORWARD, 0, null), VfxRuntime.Mode.PREVIEW, preview.effect(), 42, false, 0, 2);
                    V feet = switch (preview.stand()) { case FEET -> V.ZERO; case EYES -> new V(0, -1.62, 0); case AHEAD -> new V(0, 0, -6); };
                    var people = List.of(new VfxSheet.Figure(feet, .6, 1.8, 0, 0x4F7FB8));
                    drawn = new ArrayList<>(); ground = feet.y();
                    for (int i = 0; i < Math.min(preview.effect().duration(), 400); i++) { runtime.tick(); drawn.add(recorder.capture(people)); }
                    if (!recorder.failures.isEmpty()) System.out.println(talent.id() + " FAILED " + recorder.failures.getFirst());
                }
                Path file = Path.of("target/vfx-sheets", branch.name().toLowerCase(Locale.ROOT), talent.id() + (played ? "_played" : live ? "_live" : "") + (view.isBlank() ? "" : "_" + view) + ".png");
                VfxSheet.write(file, talent.id() + " " + talent.name(), drawn, frames, view, ground);
                System.out.println("sheet " + file);
            }
        }
        if (!VfxSheet.unknownShapes().isEmpty()) System.out.println("no model for " + VfxSheet.unknownShapes());
    }
}
