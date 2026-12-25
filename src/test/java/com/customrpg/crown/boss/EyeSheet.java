package com.customrpg.crown.boss;

import com.customrpg.talents.runtime.Arena;
import com.customrpg.vfx.*;
import com.customrpg.vfx.VfxMath.*;
import com.customrpg.vfx.VfxRuntime.Look;
import org.bukkit.Location;
import org.bukkit.util.BoundingBox;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;

/** The same pictures as {@link VfxSheet}, but through the eyes of a player who stands in the room and looks at the boss, with the walls of the room. */
final class EyeSheet {
    private static final double EYE = 1.62;
    private EyeSheet() {}

    /** The figure who stands where the camera is gets left out. */
    static void write(String folder, String name, List<VfxSheet.Frame> frames, Location from, Location to, List<BoundingBox> walls, int... ticks) {
        V eye = new V(from.getX(), Arena.FLOOR + EYE, from.getZ()), forward = new V(to.getX(), Arena.FLOOR + 1.3, to.getZ()).sub(eye);
        int columns = ticks.length <= 1 ? 1 : ticks.length <= 4 ? 2 : 3, rows = (ticks.length + columns - 1) / columns, w = 1640 / columns, h = w * 9 / 16;
        BufferedImage sheet = new BufferedImage(w * columns, h * rows, BufferedImage.TYPE_INT_RGB);
        Graphics2D pen = sheet.createGraphics();
        for (int i = 0; i < ticks.length; i++) {
            VfxSheet.Frame frame = frames.get(Math.min(ticks[i], frames.size() - 1));
            List<VfxSheet.Body> bodies = new ArrayList<>(frame.bodies());
            for (BoundingBox wall : walls) bodies.add(new VfxSheet.Body(Look.block("stone_bricks"), new V(wall.getCenterX(), wall.getCenterY(), wall.getCenterZ()), new V(wall.getWidthX(), wall.getHeight(), wall.getWidthZ()), Quat.IDENTITY));
            var figures = frame.figures().stream().filter(figure -> Math.hypot(figure.feet().x() - eye.x(), figure.feet().z() - eye.z()) > .5).toList();
            pen.drawImage(VfxSheet.look(new VfxSheet.Frame(frame.age(), bodies, frame.motes(), figures), eye, forward, Arena.FLOOR, w, h), i % columns * w, i / columns * h, null);
            pen.setColor(Color.WHITE);
            pen.drawString(name + "  t=" + ticks[i] + "  models " + frame.bodies().size(), i % columns * w + 8, i / columns * h + 18);
        }
        pen.dispose();
        Path file = Path.of("target/vfx-sheets", folder, name + "_eye.png");
        try { Files.createDirectories(file.toAbsolutePath().getParent()); ImageIO.write(sheet, "png", file.toFile()); }
        catch (IOException error) { throw new UncheckedIOException(name, error); }
    }
}
