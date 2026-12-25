package com.customrpg.party;

import com.customrpg.crown.StoryStage;
import com.customrpg.crown.StoryStage.Body;
import com.customrpg.crown.StoryStage.Hero;
import org.bukkit.entity.BlockDisplay;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The command, the panel, the window and the stars, with players who come and go. */
class PartyDeskTest {
    @TempDir Path folder;
    private StoryStage stage;
    private PartyDesk desk;
    private Hero a, b, c;

    @BeforeEach void gather() {
        stage = new StoryStage(folder).start();
        desk = new PartyDesk(stage.plugin, stage.plugin.getParties());
        desk.start();
        a = stage.join("Ann"); b = stage.join("Bo"); c = stage.join("Cy");
        for (Hero hero : java.util.List.of(a, b, c)) org.mockito.Mockito.doReturn(true).when(hero.player).canSee(org.mockito.ArgumentMatchers.any(org.bukkit.entity.Player.class));
    }
    private void type(Hero hero, String text) { hero.chat.clear(); desk.onCommand(hero.player, null, "party", text.isEmpty() ? new String[0] : text.split(" ")); }
    private void pair() { type(a, "invite Bo"); type(b, "accept"); }
    private List<Body> stars() { return stage.things.stream().filter(thing -> !thing.removed && thing.type == BlockDisplay.class && "party".equals(com.customrpg.crown.CrownTags.owner(thing.entity))).toList(); }

    @Test void fromTheQuestionToTheEnd() {
        type(a, "invite Bo");
        assertTrue(b.said().contains("Ann 想跟你組隊"));
        type(b, "accept");
        assertTrue(a.said().contains("Bo 加入隊伍") && b.said().contains("Bo 加入隊伍"));
        type(a, "invite Cy");
        type(c, "accept Ann");
        stage.tick(40);
        assertTrue(stage.board(a).lines().stream().anyMatch(line -> line.contains("Bo") && line.contains("旁邊")), () -> "" + stage.board(a).lines());
        type(a, "leave");
        assertTrue(b.said().contains("Bo 現在是隊長"));
        type(b, "kick Cy");
        assertTrue(c.said().contains("請出隊伍"));
        assertTrue(b.said().contains("就散了"));
        assertNull(stage.plugin.getParties().of(b.id));
    }
    @Test void wordsThatMakeNoSenseAreAnswered() {
        for (String word : List.of("accept", "decline", "leave", "kick Bo", "lead Bo", "chat", "chat hello", "glow", "invite", "invite Nobody", "invite Ann", "dance", "list")) {
            type(a, word);
            assertFalse(a.chat.isEmpty(), word);
            assertNull(stage.plugin.getParties().of(a.id), word);
        }
    }
    @Test void thePartyHearsItsOwnChannelOnly() {
        pair();
        c.chat.clear();
        type(a, "chat 走這邊");
        assertTrue(b.said().contains("走這邊"));
        assertTrue(c.chat.isEmpty());
        type(a, "chat");
        assertTrue(desk.whispers(a.player));
        type(b, "leave");
        assertFalse(desk.whispers(a.player), "who is alone speaks to everybody again");
    }
    @Test void starsAreThereForThoseWhoAskedAndGoWithTheParty() {
        pair();
        type(a, "glow");
        stage.tick(4);
        assertEquals(1, stars().size());
        Body star = stars().getFirst();
        assertTrue(a.sees(star));
        assertFalse(b.sees(star) || c.sees(star));
        stage.quit(b);
        assertTrue(star.removed);
        stage.tick(4);
        assertTrue(stars().isEmpty());
        assertTrue(a.said().contains("位子留五分鐘"));
        Hero again = stage.join("Bo", b.id);
        assertTrue(again.said().contains("Bo 回來了"));
        stage.tick(4);
        assertEquals(1, stars().size());
        type(a, "leave");
        stage.tick(4);
        assertTrue(stars().isEmpty());
        desk.shutdown();
    }
    @Test void thePartyOutlivesTheServer() {
        pair();
        desk.shutdown();
        assertNull(stage.plugin.getParties().of(a.id));
        new PartyDesk(stage.plugin, stage.plugin.getParties()).start();
        assertEquals(a.id, stage.plugin.getParties().of(b.id).leader());
    }
    @Test void aCrashForgetsNothingOlderThanAMoment() throws Exception {
        pair();
        stage.tick(22);
        String text = java.nio.file.Files.readString(folder.resolve("data/parties.yml"));
        assertTrue(text.contains(a.id.toString()) && text.contains("Bo"), text);
        type(a, "leave");
        stage.tick(22);
        assertFalse(java.nio.file.Files.readString(folder.resolve("data/parties.yml")).contains("Bo"));
    }
    @Test void theWindowOpensAloneAndInAParty() {
        type(a, "");
        assertNotNull(a.menu);
        a.pick(0);
        assertTrue(b.said().contains("想跟你組隊"));
        type(b, "");
        b.pick(0);
        type(a, "");
        assertTrue(stage.plugin.getItemRefs() != null && a.menu.getItem(24) != null, "the window says how experience is shared");
        a.pick(22);
        assertTrue(desk.glowing(a.player));
        a.pick(2);
        assertEquals(b.id, stage.plugin.getParties().of(a.id).leader());
        a.pick(26);
        assertNull(stage.plugin.getParties().of(b.id));
    }
}
