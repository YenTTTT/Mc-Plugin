package com.customrpg.items.weapon;

import com.customrpg.CustomRPG;
import com.customrpg.managers.WeaponManager;

import java.io.*;
import java.nio.file.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The bundled weapons, loaded the way a server loads them. */
public final class Armoury {
    private Armoury() {}
    public static WeaponManager open(CustomRPG plugin) {
        try {
            Path home = Files.createTempDirectory("weapons");
            when(plugin.getDataFolder()).thenReturn(home.toFile());
            doAnswer(call -> {
                Path goal = home.resolve(call.<String>getArgument(0));
                Files.createDirectories(goal.getParent());
                try (InputStream in = Armoury.class.getClassLoader().getResourceAsStream(call.getArgument(0))) { Files.copy(in, goal); }
                return null;
            }).when(plugin).saveResource(anyString(), anyBoolean());
            WeaponManager weapons = spy(new WeaponManager(plugin));
            when(plugin.getWeaponManager()).thenReturn(weapons);
            return weapons;
        } catch (IOException error) { throw new UncheckedIOException(error); }
    }
}
