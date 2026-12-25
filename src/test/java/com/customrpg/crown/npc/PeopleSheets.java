package com.customrpg.crown.npc;

import com.customrpg.crown.CrownFiles;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.*;
import org.bukkit.entity.EntityType;
import org.joml.Quaternionf;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.*;

/** Pictures of the characters with what they wear and do: target/vfx-sheets/people. */
@EnabledIfSystemProperty(named = "vfx.sheets", matches = "crown-core")
class PeopleSheets {
    /** A dummy with the measures of a villager, so that hats and tools can be judged. */
    private static void villager(Canvas canvas, double s, int slot) {
        double p = .0586 * s;
        canvas.model(slot, Look.block("brown_terracotta").shaded(), new V(0, 12 * p, 0), new V(9 * p, 24 * p, 7 * p), Quat.IDENTITY);
        canvas.model(slot + 1, Look.block("white_terracotta").shaded(), new V(0, 29 * p, 0), new V(8 * p, 10 * p, 8 * p), Quat.IDENTITY);
        canvas.model(slot + 2, Look.block("white_terracotta").shaded(), new V(0, 25 * p, 5 * p), new V(2 * p, 4 * p, 2 * p), Quat.IDENTITY);
        canvas.model(slot + 3, Look.block("brown_terracotta").shaded(), new V(0, 16 * p, 4.5 * p), new V(16 * p, 4 * p, 4 * p), Quat.IDENTITY);
        for (int side = -1; side <= 1; side += 2) canvas.model(slot + 5 + side, Look.block("green_concrete").shaded(), new V(side * 2 * p, 28.5 * p, 4.05 * p), new V(2 * p, p, .2 * p), Quat.IDENTITY);
    }
    @ParameterizedTest @ValueSource(strings = {"elder:0", "elder:1", "keeper", "trainer", "chicken", "mayor", "queen", "innkeep", "judge", "general_dawn", "dwarfking", "smith", "miner", "spymaster", "priest", "ferryman", "council", "lastelder"})
    void picture(String who) throws Exception {
        String id = who.replaceAll(":.*", "");
        Person person = new People(CrownFiles.yaml("people.yml")).of(id);
        Figure figure = person.figures().get(who.endsWith(":1") ? 1 : 0);
        var recorder = new VfxSheet.Recorder();
        var runtime = new VfxRuntime(recorder, Limits.defaults(), () -> 0);
        var pose = new Pose(UUID.randomUUID(), UUID.randomUUID(), new V(0, 64, 0), V.FORWARD, 0, null, true);
        runtime.play("body", pose, Mode.COMBAT, new Effect() {
            public int duration() { return 1000; }
            public int modelBudget() { return 64; }
            public void frame(int age, Canvas canvas) {
                if (figure.body() != EntityType.ALLAY) villager(canvas, figure.scale(), 0);
                int slot = 10;
                for (Gear gear : figure.gear()) for (Gear.Part part : gear.parts()) {
                    double p = figure.pixel();
                    var turn = new Quaternionf().rotationXYZ((float) Math.toRadians(part.turn().x), (float) Math.toRadians(part.turn().y), (float) Math.toRadians(part.turn().z));
                    var quat = new Quat(turn.x, turn.y, turn.z, turn.w);
                    V middle = new V(part.at().x * p, part.at().y * p + (gear.head() ? figure.neck() : 0), part.at().z * p).add(quat.rotate(new V(0, part.size().y * p / 2, 0)));
                    canvas.model(slot++, Look.block(part.block()), middle, new V(part.size().x * p, part.size().y * p, part.size().z * p), quat);
                }
            }
        }, 1, false, 0, VisualStage.AMBIENT);
        Effect work = person.habit().work(figure.scale());
        if (work != null) runtime.play("work", pose, Mode.COMBAT, work, 1, false, 0, VisualStage.AMBIENT);
        List<VfxSheet.Frame> frames = new ArrayList<>();
        for (int i = 0; i < 250; i++) { runtime.tick(); frames.add(recorder.capture(List.of())); }
        if (!recorder.failures.isEmpty()) throw new AssertionError(recorder.failures);
        if (!recorder.unknown.isEmpty()) throw new AssertionError(recorder.unknown);
        int[] wanted = work == null ? new int[]{5} : new int[]{5, 15, 19, 22, 40, 60, 80, 110};
        VfxSheet.write(Path.of("target/vfx-sheets/people/" + who.replace(":", "_") + ".png"), who, frames, wanted, "front", 64);
    }
}
