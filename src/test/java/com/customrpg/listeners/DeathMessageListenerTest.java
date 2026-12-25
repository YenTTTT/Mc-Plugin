package com.customrpg.listeners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DeathMessageListenerTest {
    private final PlayerDeathEvent death = mock(PlayerDeathEvent.class);

    private void die(String key, String... names) {
        when(death.deathMessage()).thenReturn(Component.translatable(key, List.of(names).stream().map(Component::text).toList()));
        new DeathMessageListener().onDeath(death);
    }

    @Test void aSkillWithANamedWeaponGetsASentenceTheGameKnows() {
        die("death.attack.magic.item", "小明", "小華", "割麥鐮");
        var said = ArgumentCaptor.forClass(Component.class);
        verify(death).deathMessage(said.capture());
        var text = assertInstanceOf(TranslatableComponent.class, said.getValue());
        assertEquals("death.attack.indirectMagic.item", text.key());
        assertEquals(3, text.arguments().size(), "victim, killer and weapon stay");
    }
    @Test void everyOtherDeathKeepsItsWords() {
        die("death.attack.mob", "小明", "無面鍛工");
        die("death.attack.magic", "小明");
        die("death.fell.accident.generic", "小明");
        verify(death, never()).deathMessage(any(Component.class));
    }
}
