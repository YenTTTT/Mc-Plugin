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
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;

/** The same pictures as {@link VfxSheet}, but through the eyes of a player who stands in the room. */
final class EyeSheet {
    private static final double EYE = 1.62, ZOOM = 1 / .84;
    private EyeSheet() {}

    /** @param hero the figure of this hero is left out, the camera stands in its place */
    static void write(String folder, String name, List<VfxSheet.Frame> frames, UUID hero, Location from, Location to, List<BoundingBox> walls, int... ticks) {
        try {
            Class<?> cameras = Class.forName("com.customrpg.vfx.VfxSheet$Camera"), rasters = Class.forName("com.customrpg.vfx.VfxSheet$Raster");
            Constructor<?> camera = cameras.getDeclaredConstructor(V.class, V.class, V.class, V.class, double.class), raster = rasters.getDeclaredConstructor(int.class, int.class, cameras, double.class);
            Method draw = rasters.getDeclaredMethod("draw", VfxSheet.Frame.class);
            camera.setAccessible(true); raster.setAccessible(true); draw.setAccessible(true);
            V eye = new V(from.getX(), Arena.FLOOR + EYE, from.getZ()), forward = new V(to.getX(), Arena.FLOOR + 1.3, to.getZ()).sub(eye).unit(), right = forward.cross(V.UP).unit(), up = right.cross(forward).unit();
            Object view = camera.newInstance(eye, right, up, forward, ZOOM);
            int columns = ticks.length <= 1 ? 1 : ticks.length <= 4 ? 2 : 3, rows = (ticks.length + columns - 1) / columns, w = 1640 / columns, h = w * 9 / 16;
            BufferedImage sheet = new BufferedImage(w * columns, h * rows, BufferedImage.TYPE_INT_RGB);
            Graphics2D pen = sheet.createGraphics();
            for (int i = 0; i < ticks.length; i++) {
                VfxSheet.Frame frame = frames.get(Math.min(ticks[i], frames.size() - 1));
                List<VfxSheet.Body> bodies = new ArrayList<>(frame.bodies());
                for (BoundingBox wall : walls) bodies.add(new VfxSheet.Body(Look.block("stone_bricks"), new V(wall.getCenterX(), wall.getCenterY(), wall.getCenterZ()), new V(wall.getWidthX(), wall.getHeight(), wall.getWidthZ()), Quat.IDENTITY));
                var figures = frame.figures().stream().filter(figure -> Math.hypot(figure.feet().x() - eye.x(), figure.feet().z() - eye.z()) > .5).toList();
                pen.drawImage((BufferedImage) draw.invoke(raster.newInstance(w, h, view, Arena.FLOOR), new VfxSheet.Frame(frame.age(), bodies, frame.motes(), figures)), i % columns * w, i / columns * h, null);
                pen.setColor(Color.WHITE);
                pen.drawString(name + "  t=" + ticks[i] + "  models " + frame.bodies().size(), i % columns * w + 8, i / columns * h + 18);
            }
            pen.dispose();
            Path file = Path.of("target/vfx-sheets", folder, name + "_eye.png");
            Files.createDirectories(file.toAbsolutePath().getParent());
            ImageIO.write(sheet, "png", file.toFile());
        } catch (Exception error) { throw new AssertionError(name, error); }
    }
}
