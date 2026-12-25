package com.customrpg.testing;

import com.customrpg.vfx.VfxRuntime.Look;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

import static org.junit.jupiter.api.Assertions.*;

/** Block states are written as text all over the effects. One that does not exist stops its effect on a real server, and only there. */
class VanillaNamesTest {
    private static final Pattern STATE = Pattern.compile("[a-z_]+\\[[a-z_]+=[a-z0-9_,=]+]");

    @Test void everyBlockStateThatIsWrittenSomewhereExists() throws IOException {
        Set<String> wrong = new TreeSet<>(); int found = 0;
        try (var files = Files.walk(Path.of("src/main"))) {
            for (Path file : files.filter(path -> path.toString().matches(".*\\.(java|yml)")).toList())
                for (Matcher state = STATE.matcher(Files.readString(file)); state.find(); found++)
                    if (VanillaNames.unknown(Look.block(state.group())) != null) wrong.add(file.getFileName() + " " + state.group());
        }
        assertEquals(Set.of(), wrong); assertTrue(found > 60, "only " + found);
    }
    @Test void aPropertyTheBlockDoesNotHaveIsNoticed() {
        for (String wrong : List.of("quartz_block[axis=y]", "bone_block[axis=up]", "bone_block[axis=y", "stone[lit=true]", "oak_slab[type=lower]", "no_such_block", "bone_block[no_such=1]")) assertNotNull(VanillaNames.unknown(Look.block(wrong)), wrong);
        for (String right : List.of("quartz_block", "quartz_pillar[axis=y]", "campfire[lit=true]", "cake[bites=3]", "glass_pane[north=true,south=true]", "lantern[hanging=true]", "tall_grass[half=upper]")) assertNull(VanillaNames.unknown(Look.block(right)), right);
        assertNull(VanillaNames.unknown(Look.item("stick"))); assertNotNull(VanillaNames.unknown(Look.item("no_such_item")));
    }
}
