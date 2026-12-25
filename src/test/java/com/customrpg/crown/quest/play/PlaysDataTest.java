package com.customrpg.crown.quest.play;

import com.customrpg.crown.CrownFiles;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

import static org.junit.jupiter.api.Assertions.*;

/** crown/plays.yml against the map, the monsters and the classes that play it. */
class PlaysDataTest {
    private static final Path KINDS = Path.of("src/main/java/com/customrpg/crown/quest/play/kinds");
    private static final Pattern LITERAL = Pattern.compile("\"([a-z][a-z0-9_]*)\"");
    static PlayBook book() { return new PlayBook(CrownFiles.yaml("plays.yml"), CrownFiles.data(), CrownFiles.monsters()::contains); }
    private static PlayBook book(String yaml) {
        var read = new YamlConfiguration();
        try { read.loadFromString(yaml); } catch (org.bukkit.configuration.InvalidConfigurationException error) { throw new AssertionError(error); }
        return new PlayBook(read, CrownFiles.data(), CrownFiles.monsters()::contains);
    }
    private static String source(PlayPlan plan) {
        try { return Files.readString(KINDS.resolve(Character.toUpperCase(plan.kind().charAt(0)) + plan.kind().substring(1) + ".java")); }
        catch (IOException error) { throw new AssertionError(error); }
    }

    @Test void everySceneCanBeRead() {
        var book = book();
        assertEquals(List.of(), book.problems());
        assertEquals(PlayKinds.ALL.keySet(), new HashSet<>(book.all().stream().map(PlayPlan::kind).toList()), "Every kind is used");
        assertEquals(book.all().size(), book.all().stream().map(PlayPlan::kind).distinct().count(), "Every step is played in its own way");
    }
    /** The part of the panel where the goal stands is narrow, and nobody reads a whole paragraph in the middle of a fight. */
    @Test void goalsAndLinesAreShort() {
        for (var plan : book().all()) {
            for (var stage : plan.stages()) {
                assertTrue(stage.goal().length() <= 16, plan.step() + " " + stage.goal());
                assertFalse(stage.tell().isEmpty(), plan.step() + " " + stage.id() + " begins without a word");
                assertFalse(stage.hints().isEmpty(), plan.step() + " " + stage.id() + " leaves people alone who do not get on");
                assertTrue(plan.area().contains(stage.start().x(), stage.start().y(), stage.start().z()), plan.step() + " " + stage.id() + " begins outside of its area");
            }
            for (var lines : plan.texts().values()) for (String line : lines) assertTrue(line.length() <= 60, plan.step() + " " + line);
        }
    }
    @Test void everythingSaidStandsInTheFileAndEverythingInTheFileIsSaid() {
        for (var plan : book().all()) {
            Set<String> said = new TreeSet<>(), keys = new TreeSet<>(plan.texts().keySet());
            keys.addAll(plan.foes().keySet());
            if (plan.people() != null) keys.addAll(plan.people().getKeys(false));
            Matcher found = LITERAL.matcher(source(plan));
            while (found.find()) said.add(found.group(1));
            for (String key : keys) assertTrue(said.contains(key) || said.stream().anyMatch(word -> word.endsWith("_") && key.startsWith(word)), plan.kind() + " never uses " + key);
        }
    }
    @Test void everyCueExists() {
        var cues = CrownFiles.yaml("music.yml").getConfigurationSection("cues").getKeys(true);
        for (var plan : book().all()) if (!plan.cue().isEmpty()) assertTrue(cues.contains(plan.cue()), plan.step() + " " + plan.cue());
    }
    @Test void aBrokenSceneIsNamedAndTheOthersStay() {
        String good = "\n    start: [1, 60, 1]\n    area: {at: [0, 0], radius: 20, height: [40, 80]}\n    stages:\n      barrels: {goal: a}\n      runner: {goal: b}\n";
        var book = book("steps:\n  7:\n    kind: knocking" + good
                + "  8:\n    kind: knocking" + good
                + "  11:\n    kind: knoking" + good
                + "  13:\n    kind: knocking\n    foes: {a: [dragon_king]}" + good
                + "  16:\n    kind: knocking\n    colour: red" + good
                + "  18:\n    kind: knocking\n    start: [1, 2, 3]\n    area: {at: [0, 0], radius: 20, height: [40, 80]}\n    stages:\n      runner: {goal: b}\n"
                + "  99:\n    kind: knocking" + good);
        assertNotNull(book.of(7));
        assertEquals(1, book.all().size());
        assertEquals(6, book.problems().size());
        String all = String.join("\n", book.problems());
        for (String part : List.of("steps.8：只有打怪和說話的步驟", "steps.11", "knocking", "dragon_king", "colour", "barrels、runner", "steps.99：主線沒有這一步")) assertTrue(all.contains(part), part + " in " + all);
        assertEquals(1, book("nothing: 1").problems().size());
    }
}
