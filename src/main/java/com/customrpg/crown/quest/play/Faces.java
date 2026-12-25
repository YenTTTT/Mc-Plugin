package com.customrpg.crown.quest.play;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.key.Key;
import org.bukkit.profile.PlayerTextures;

import java.util.List;
import java.util.stream.Stream;

/** Faces for people who play a part. Every client brings these nine along, so nobody has to be asked for a skin. */
public final class Faces {
    private static final List<ResolvableProfile> ALL = Stream.of("steve", "alex", "kai", "zuri", "efe", "noor", "sunny", "ari", "makena").map(Faces::face).toList();
    private Faces() {}
    private static ResolvableProfile face(String name) {
        return ResolvableProfile.resolvableProfile().skinPatch(skin -> skin.body(Key.key("entity/player/wide/" + name)).model(PlayerTextures.SkinModel.CLASSIC)).build();
    }
    /** Neighbouring numbers are different people. */
    public static ResolvableProfile of(int number) { return ALL.get(Math.floorMod(number, ALL.size())); }
}
