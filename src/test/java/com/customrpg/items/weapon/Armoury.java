package com.customrpg.items.weapon;

import com.customrpg.CustomRPG;
import com.customrpg.managers.WeaponManager;

import java.io.*;
import java.nio.file.*;
import java.util.*;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The bundled weapons, loaded the way a server loads them. */
public final class Armoury {
    private Armoury() {}
    private static final List<WeaponManager.WeaponData> READ = new ArrayList<>();
    private static Path blank;
    /** The same weapons for tests with hundreds of stages, which need nothing of the files: those are read only once. */
    public static synchronized WeaponManager copy(CustomRPG plugin) {
        try {
            if (blank == null) {
                CustomRPG reader = mock(CustomRPG.class); when(reader.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
                WeaponManager first = open(reader); first.getWeaponKeys().forEach(id -> READ.add(first.getWeaponData(id)));
                Path folder = Files.createTempDirectory("weapons"); Files.createDirectories(folder.resolve("config/weapons"));
                for (String file : WeaponCatalog.BUNDLED) Files.writeString(folder.resolve("config/weapons/" + file + ".yml"), "");
                blank = folder;
            }
            when(plugin.getDataFolder()).thenReturn(blank.toFile());
            WeaponManager weapons = spy(new WeaponManager(plugin));
            READ.forEach(weapons::registerSupplemental);
            when(plugin.getWeaponManager()).thenReturn(weapons);
            return weapons;
        } catch (IOException error) { throw new UncheckedIOException(error); }
    }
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
