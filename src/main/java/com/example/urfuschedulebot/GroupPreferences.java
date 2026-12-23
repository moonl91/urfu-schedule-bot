package com.example.urfuschedulebot;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

@Component
public class GroupPreferences {
    private final Path file;

    public GroupPreferences() {
        this(Path.of(System.getProperty("user.home"), ".urfu-schedule-bot", "groups.properties"));
    }

    GroupPreferences(Path file) {
        this.file = file.toAbsolutePath();
    }

    public synchronized String get(long chatId) throws IOException {
        return read().getProperty(Long.toString(chatId), "");
    }

    public synchronized void save(long chatId, String group) throws IOException {
        if (group == null || group.isBlank()) {
            throw new IllegalArgumentException("Пустое название группы");
        }
        var data = read();
        data.setProperty(Long.toString(chatId), group);
        write(data);
    }

    public synchronized void forget(long chatId) throws IOException {
        var data = read();
        if (data.remove(Long.toString(chatId)) != null) {
            write(data);
        }
    }

    private Properties read() throws IOException {
        var data = new Properties();
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            data.load(reader);
        } catch (NoSuchFileException ignored) {
            return new Properties();
        } catch (IllegalArgumentException e) {
            throw new IOException("Повреждён файл настроек групп", e);
        }
        return data;
    }

    private void write(Properties data) throws IOException {
        Path directory = Files.createDirectories(file.getParent());
        Path temp = Files.createTempFile(directory, "groups-", ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                data.store(writer, null);
            }
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
