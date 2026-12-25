package com.customrpg.crown.quest;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownTags;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.util.Transformation;
import org.joml.*;

import java.util.ArrayList;
import java.util.List;

/** A light over the place somebody has to reach. Nobody else sees it. */
final class Marker {
    private static final float WIDE = .22f, HIGH = 36, HOVERS = 3.4f;
    private final CustomRPG plugin;
    private final Player player;
    private final List<Entity> parts = new ArrayList<>();
    private Location at;
    private boolean beam, up;
    Marker(CustomRPG plugin, Player player) { this.plugin = plugin; this.player = player; }

    /** @param beam a column of light that shows from afar; otherwise only the arrow hangs there */
    void show(Location wanted, boolean beam) {
        if (parts.isEmpty() || beam != this.beam || at.distanceSquared(wanted) > 1 || parts.stream().anyMatch(part -> !part.isValid())) {
            hide();
            at = wanted.clone();
            this.beam = beam;
            at.setYaw(0); at.setPitch(0);
            if (beam) add(at.getWorld().spawn(at, BlockDisplay.class, column -> {
                own(column);
                column.setBlock(plugin.getServer().createBlockData("minecraft:yellow_stained_glass"));
                column.setBrightness(new Display.Brightness(15, 15));
                column.setViewRange(3);
                column.setTransformation(new Transformation(new Vector3f(-WIDE / 2, 1, -WIDE / 2), new Quaternionf(), new Vector3f(WIDE, HIGH, WIDE), new Quaternionf()));
            }));
            add(at.getWorld().spawn(at, TextDisplay.class, arrow -> {
                own(arrow);
                arrow.text(Component.text("▼", TextColor.color(0xFFD97A)));
                arrow.setBillboard(Display.Billboard.CENTER);
                arrow.setBackgroundColor(Color.fromARGB(0));
                arrow.setSeeThrough(true);
                arrow.setBrightness(new Display.Brightness(15, 15));
                arrow.setViewRange(2);
                arrow.setTransformation(hover(0));
            }));
        }
        up = !up;
        if (parts.getLast() instanceof TextDisplay arrow) {
            arrow.setInterpolationDelay(0);
            arrow.setInterpolationDuration(20);
            arrow.setTransformation(hover(up ? .35f : 0));
        }
    }
    private static Transformation hover(float up) { return new Transformation(new Vector3f(0, HOVERS + up, 0), new Quaternionf(), new Vector3f(2.4f), new Quaternionf()); }
    private static void own(Entity entity) {
        entity.setPersistent(false);
        entity.setVisibleByDefault(false);
        CrownTags.own(entity, "guide");
    }
    private void add(Entity part) { parts.add(part); player.showEntity(plugin, part); }
    void hide() { parts.forEach(Entity::remove); parts.clear(); }
}
