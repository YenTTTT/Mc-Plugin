package com.customrpg.crown.quest.play;

import com.customrpg.crown.StoryStage;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.Look;
import com.customrpg.vfx.VfxSheet.Body;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;

import javax.imageio.ImageIO;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * The blocks of the map behind the photos of a scene. They come from a list with one block per line, x y z state, called
 * like the number of the step, in the folder -Dplays.blocks. Without it the photos show the scene on an empty floor.
 */
final class Backdrop {
    private static final Map<Integer, List<Body>> LOADED = new HashMap<>();
    private Backdrop() {}

    private static synchronized List<Body> blocks(int step) {
        return LOADED.computeIfAbsent(step, key -> {
            Path file = Path.of(System.getProperty("plays.blocks", "."), step + ".txt");
            if (!Files.isRegularFile(file)) return List.of();
            List<Body> found = new ArrayList<>();
            try {
                for (String line : Files.readAllLines(file)) {
                    String[] part = line.split(" ", 4);
                    found.add(new Body(Look.block(part[3]).shaded(), new V(Integer.parseInt(part[0]) + .5, Integer.parseInt(part[1]) + .5, Integer.parseInt(part[2]) + .5), new V(1, 1, 1), Quat.IDENTITY));
                }
            } catch (IOException error) { throw new UncheckedIOException(error); }
            return found;
        });
    }
    static void photo(PlayPlan plan, String name, VfxSheet.Frame frame, StoryStage stage, V eye, V to) {
        List<Body> bodies = new ArrayList<>(frame.bodies());
        double sight = 48;
        for (Body block : blocks(plan.step())) if (block.at().sub(eye).length() < sight) bodies.add(block);
        for (var thing : stage.things) if (!thing.removed && thing.type == ItemDisplay.class && thing.memory.get("ItemStack") instanceof ItemStack item)
            bodies.add(new Body(Look.item(item.getType().getKey().getKey()), VisualStage.v(thing.at), new V(.65, .65, .65), Quat.axis(V.UP, Math.toRadians(-thing.at.getYaw()))));
        var picture = VfxSheet.look(new VfxSheet.Frame(frame.age(), bodies, frame.motes(), frame.figures()), eye, to.sub(eye), plan.area().minY() - 1, 1280, 720);
        try {
            Path file = Path.of("target/vfx-sheets/plays", plan.kind() + "_" + name + ".png");
            Files.createDirectories(file.getParent());
            ImageIO.write(picture, "png", file.toFile());
        } catch (IOException error) { throw new UncheckedIOException(error); }
    }
}
