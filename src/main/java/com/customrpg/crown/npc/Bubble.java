package com.customrpg.crown.npc;

import com.customrpg.CustomRPG;
import com.customrpg.crown.CrownTags;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.util.Transformation;
import org.joml.*;

import java.util.Collection;

/** A speech bubble that only its readers see. It grows upwards from its place. */
final class Bubble {
    private static final Color BACK = Color.fromARGB(205, 20, 18, 26);
    private final TextDisplay display;

    Bubble(CustomRPG plugin, Location at, float scale, Collection<? extends Player> readers) {
        display = at.getWorld().spawn(at, TextDisplay.class, text -> {
            text.setPersistent(false);
            CrownTags.own(text, "npc");
            text.setVisibleByDefault(false);
            text.setBillboard(Display.Billboard.CENTER);
            text.setLineWidth(175);
            text.setBackgroundColor(BACK);
            text.setBrightness(new Display.Brightness(15, 15));
            text.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()));
        });
        readers.forEach(reader -> reader.showEntity(plugin, display));
    }
    void text(Component text) { display.text(text); }
    void remove() { display.remove(); }
}
