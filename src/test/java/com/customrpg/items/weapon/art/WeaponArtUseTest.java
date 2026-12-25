package com.customrpg.items.weapon.art;

import com.customrpg.gui.ActionBar;
import com.customrpg.items.weapon.WeaponArt;
import com.customrpg.managers.ManaManager;
import com.customrpg.talents.runtime.Arena.Fighter;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** What a click with a special weapon costs, what the next one does, and what the line above the hotbar says about it. */
class WeaponArtUseTest {
    private static final String GUN = "gun_bell";
    private final ArtStage stage = new ArtStage();
    private final ManaManager mana = mock(ManaManager.class);
    private final Fighter foe = stage.arena.foe(0, 6).health(1e6);

    @BeforeEach void setUp() {
        when(stage.arena.plugin.getManaManager()).thenReturn(mana); when(mana.hasMana(any(), anyDouble())).thenReturn(true);
        doAnswer(call -> stage.weapon(GUN)).when(stage.weapons).held(any());
        ActionBar.forget(stage.arena.player); stage.arena.lookAt(foe);
    }
    private boolean click() { return stage.arts.use(stage.arena.player, stage.weapon(GUN)); }
    private String line() { return PlainTextComponentSerializer.plainText().serialize(stage.arts.line(stage.arena.player)); }
    private String said() { return stage.arena.messages.isEmpty() ? "" : stage.arena.messages.getLast(); }

    @Test void theSecondPressIsFreeAndWorksDuringTheCooldownButOnlyOnce() {
        assertTrue(click()); verify(mana, times(1)).consumeMana(any(), eq(12.0));
        stage.arena.tick(20); assertTrue(stage.arts.offering(stage.arena.player)); assertTrue(click()); assertFalse(stage.arts.offering(stage.arena.player));
        stage.arena.tick(20); double both = foe.taken(); assertEquals(1.55, both, 1e-9);
        assertFalse(click()); assertTrue(said().contains("還要"), said()); verify(mana, times(1)).consumeMana(any(), anyDouble());
        stage.arena.tick(230); assertTrue(click()); verify(mana, times(2)).consumeMana(any(), anyDouble());
    }
    @Test void aButtonHeldDownAndTheTwoClicksOnABlockAreOnePress() {
        int used = 0;
        for (int i = 0; i < 200; i++) { if (i % 4 == 0) { if (click()) used++; if (click()) used++; } stage.arena.tick(1); }
        assertEquals(1, used); assertEquals(1.1, foe.taken(), 1e-9);
        stage.arena.tick(6); assertFalse(click()); assertTrue(said().contains("還要"), "letting go counts as a new press: " + said());
    }
    @Test void theLineSaysWhichClickDoesWhat() {
        assertEquals("右鍵　會響的子彈", line()); click(); stage.arena.tick(5); assertEquals("▶ 右鍵　回音", line());
        stage.arena.tick(60); assertEquals("右鍵　會響的子彈 9", line()); stage.arena.tick(200); assertEquals("右鍵　會響的子彈", line());
        stage.weapons.rearm("star_sword", null); doAnswer(call -> stage.weapon("star_sword")).when(stage.weapons).held(any()); assertNull(stage.arts.line(stage.arena.player));
    }
    @Test void withoutManaNothingHappens() {
        when(mana.hasMana(any(), anyDouble())).thenReturn(false); assertFalse(click()); assertTrue(said().contains("魔力不足")); stage.arena.tick(20); assertEquals(0, foe.taken());
        verify(mana, never()).consumeMana(any(), anyDouble());
    }
    @Test void leavingDoesNotMakeItReady() {
        click(); stage.arena.tick(10); var left = mock(PlayerQuitEvent.class); when(left.getPlayer()).thenReturn(stage.arena.player); stage.arts.onQuit(left);
        stage.arena.hub.cancel(stage.arena.player); stage.arena.tick(20); assertFalse(click()); assertTrue(said().contains("還要"), said());
        stage.arts.resetCooldowns(stage.arena.player); stage.arena.tick(6); assertTrue(click(), "an administrator tries it out");
    }
    @Test void aWeaponOfTheOwnerMayGoWithoutASecondPressAndABrokenOneIsLeftOut() {
        WeaponArt whole = stage.weapon(GUN).art();
        stage.weapons.rearm(GUN, whole.alone()); assertEquals(List.of(), stage.arts.adopt(stage.weapons));
        assertTrue(click()); stage.arena.tick(20); assertFalse(stage.arts.offering(stage.arena.player)); assertFalse(click()); assertEquals("右鍵　會響的子彈 11", line());
        var numbers = new YamlConfiguration(); numbers.set("name", "回音"); numbers.set("text", List.of("一行")); numbers.set("power", 9);
        stage.weapons.rearm(GUN, new WeaponArt(whole.type(), whole.skill(), com.customrpg.talents.TalentCatalog.part(whole.again().id(), "CROSSBOW", numbers)));
        List<String> problems = stage.arts.adopt(stage.weapons); assertEquals(1, problems.size()); assertTrue(problems.getFirst().contains("art.again") && problems.getFirst().contains("power"), problems.getFirst());
        assertNull(stage.weapon(GUN).art().again()); assertEquals(whole.skill(), stage.weapon(GUN).art().skill());
    }
}
