package com.customrpg.mobs.combat;

import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime;
import com.customrpg.vfx.VfxRuntime.*;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DangerTest {
    private static final UUID WORLD = UUID.randomUUID(), OWNER = UUID.randomUUID();
    /** Where the pieces of a warning were put, in world coordinates. */
    private final List<V> drawn = new ArrayList<>();

    private int draw(Shape shape) {
        V origin = Danger.origin(shape);
        var runtime = new VfxRuntime(new Transport() {
            @Override public boolean valid(Pose pose) { return true; }
            @Override public List<Viewer> viewers(Pose pose, Mode mode, double distance) { return List.of(new Viewer(OWNER, WORLD, origin, Quality.HIGH)); }
            @Override public boolean particle(UUID viewer, UUID world, V at, Paint paint) { return true; }
            @Override public boolean sound(UUID viewer, UUID world, V at, String sound, float volume, float pitch) { return true; }
            @Override public Model model(Pose pose, Mode mode, V anchor, Look look, V at, V scale, Quat rotation) { drawn.add(at); return mock(Model.class); }
            @Override public void failed(String id, RuntimeException error) { throw error; }
        }, Limits.defaults(), () -> 0);
        var danger = new Danger(shape, 20, Theme.PLAIN, Danger.Tone.HARM, (x, z) -> origin.y());
        assertNotNull(runtime.play("danger", new Pose(OWNER, WORLD, origin, shape.direction(), 0, null), Mode.COMBAT, danger, 1, false, 0, 1));
        int rejected = 0;
        for (int i = 0; i < 26; i++) { runtime.tick(); rejected += runtime.stats().rejectedModels(); }
        return rejected;
    }

    @Test void aLaneAcrossTheWholeArenaIsDrawnToItsEnd() {
        var lane = new Shape.Lane(new V(100, 64, -50), new V(1, 0, 1), 44, 5);
        assertEquals(0, draw(lane));
        double farthest = drawn.stream().mapToDouble(at -> Math.hypot(at.x() - 100, at.z() + 50)).max().orElse(0);
        assertTrue(farthest > 32 && farthest < 45, "the last piece lies " + farthest + " blocks from the start");
        assertTrue(drawn.stream().allMatch(at -> at.x() > 95 && at.z() > -55), "nothing is drawn behind the start");
    }
    @Test void circlesAndConesStayWhereTheyAre() {
        assertEquals(0, draw(new Shape.Circle(new V(5, 70, 5), 12)));
        assertEquals(0, draw(new Shape.Cone(new V(5, 70, 5), V.FORWARD, 14, 90)));
        assertTrue(drawn.stream().allMatch(at -> Math.hypot(at.x() - 5, at.z() - 5) < 15));
    }
}
