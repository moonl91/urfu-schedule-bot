package com.example.urfuschedulebot;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class GroupPreferencesTest {
    @TempDir
    Path directory;

    @Test
    void settingsSurviveRestartAndStaySeparate() throws IOException {
        var file = directory.resolve("settings/groups.properties");
        var groups = new GroupPreferences(file);
        long chat = 5_000_000_001L;
        assertTrue(groups.get(chat).isEmpty());
        assertFalse(Files.exists(file));
        groups.save(chat, "РИ-250901");
        groups.save(2, "Фт-160005");
        var restored = new GroupPreferences(file);
        assertEquals("РИ-250901", restored.get(chat));
        restored.save(chat, "РИ-250902");
        assertEquals("РИ-250902", restored.get(chat));
        restored.forget(chat);
        restored.forget(chat);
        assertEquals("", new GroupPreferences(file).get(chat));
        assertEquals("Фт-160005", restored.get(2));
    }

    @Test
    void invalidSettingsAreNeverSilentlyOverwritten() throws IOException {
        Path file = directory.resolve("groups.properties");
        var groups = new GroupPreferences(file);
        assertThrows(IllegalArgumentException.class, () -> groups.save(42, " "));
        String broken = "42=\\uXYZ";
        Files.writeString(file, broken);
        assertThrows(IOException.class, () -> groups.save(1, "РИ-250901"));
        assertEquals(broken, Files.readString(file));
    }
}
