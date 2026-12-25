package com.customrpg.crown.travel;

import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.Path;
import java.util.*;

/** Pictures of the scenes in the first village: target/vfx-sheets/hall. */
@EnabledIfSystemProperty(named = "vfx.sheets", matches = "crown-core")
public class HallSheets {
    /** Draws one effect as a row of pictures; props are the things that stand there anyway. */
    public static void sheet(String folder, String name, String view, Effect effect, Effect props, int... wanted) throws Exception {
        var recorder = new VfxSheet.Recorder();
        var runtime = new VfxRuntime(recorder, Limits.defaults(), () -> 0);
        var pose = new Pose(UUID.randomUUID(), UUID.randomUUID(), new V(0, 64, 0), V.FORWARD, 0, null, true);
        if (props != null) runtime.play("props", pose, Mode.COMBAT, props, 1, false, 0, VisualStage.AMBIENT);
        runtime.play(name, pose, Mode.COMBAT, effect, 1, false, 0, VisualStage.SKILL);
        List<VfxSheet.Frame> frames = new ArrayList<>();
        for (int i = 0; i < effect.duration() + 5; i++) { runtime.tick(); frames.add(recorder.capture(List.of())); }
        if (!recorder.failures.isEmpty()) throw new AssertionError(recorder.failures);
        if (!recorder.unknown.isEmpty()) throw new AssertionError(recorder.unknown);
        if (recorder.models() > 0) throw new AssertionError(name + " leaves " + recorder.models() + " models behind");
        VfxSheet.write(Path.of("target/vfx-sheets", folder, name + ".png"), name, frames, wanted, view, 64);
    }
    private static Effect stones(int ticks, V... feet) {
        return new Effect() {
            @Override public int duration() { return ticks; }
            @Override public double extent() { return 40; }
            @Override public void frame(int age, Canvas canvas) {
                for (int i = 0; i < feet.length; i++) canvas.model(i, Look.block("chiseled_stone_bricks").shaded(), feet[i].add(new V(0, 1.5, 0)), new V(1, 3, 1), Quat.IDENTITY);
            }
        };
    }
    @Test void pictures() throws Exception {
        V[] hall = new V[16];
        for (int i = 0; i < 16; i++) hall[i] = VfxMath.polar(10.4, Math.PI - Math.PI * 2 * i / 16, 0);
        sheet("hall", "chosen", "front", HallVfx.chosen(1, 16, 10.4), stones(150, hall), 10, 30, 54, 66, 80, 98, 110, 124);
        sheet("hall", "glimmer", "front", HallVfx.glimmer(0xFFD97A), stones(40, V.ZERO), 5, 20, 30, 38);
        sheet("hall", "starfall", "front", HallVfx.starfall(), stones(80, V.ZERO), 8, 16, 21, 25, 32, 45, 60, 74);
        sheet("hall", "carved", "front", HallVfx.carved("掌燈人"), stones(160, V.ZERO), 20, 36, 60, 86, 92, 110, 130, 152);
    }
}
