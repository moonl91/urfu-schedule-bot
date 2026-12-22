package com.example.urfuschedulebot;

import com.example.urfuschedulebot.UrfuClient.Group;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class ScheduleCommands {
    private static final Logger log = LoggerFactory.getLogger(ScheduleCommands.class);
    private static final int MAX_GROUPS = 10;
    private static final String HELP = """
            Привет! Я показываю расписание академических групп УрФУ.

            /find_group РИ-16 — найти группу
            /help — показать команды

            Для поиска введи хотя бы 3 символа.""";

    private final UrfuClient client;

    public ScheduleCommands(UrfuClient client) {
        this.client = client;
    }

    public String answer(String text, String botName) {
        String[] parts = text.strip().split("(?U)\\s+", 2);
        String command = parts[0].toLowerCase(Locale.ROOT);
        int at = command.indexOf('@');
        if (at >= 0 && command.startsWith("/")) {
            if (!command.substring(at + 1).equalsIgnoreCase(botName)) {
                return "";
            }
            command = command.substring(0, at);
        }

        if (command.equals("/start") || command.equals("/help")) {
            return HELP;
        }
        if (!command.equals("/find_group")) {
            return "Не знаю такую команду. Напиши /help.";
        }

        String query = parts.length == 2 ? parts[1].strip() : "";
        if (query.length() < 3 || query.length() > 100 || query.chars().anyMatch(Character::isISOControl)) {
            return "Введи от 3 до 100 символов в одной строке. Например, /find_group РИ-16";
        }
        try {
            List<Group> groups = client.findGroups(query);
            if (groups.isEmpty()) {
                return "Группа не найдена. Проверь название или попробуй /find_group РИ-16.";
            }
            return suggestions(groups, query);
        } catch (IOException e) {
            log.warn("Не удалось получить данные УрФУ ({})", e.getClass().getSimpleName());
            return "Расписание УрФУ временно недоступно. Попробуй ещё раз позже.";
        }
    }

    private String suggestions(List<Group> groups, String query) {
        StringBuilder result = new StringBuilder("Найдено групп: ").append(groups.size());
        groups.stream()
                .map(Group::title)
                .sorted(Comparator.comparingInt((String title) -> rank(title, query))
                        .thenComparing(String.CASE_INSENSITIVE_ORDER))
                .limit(MAX_GROUPS)
                .forEach(title -> result.append("\n").append(title));
        if (groups.size() > MAX_GROUPS) {
            result.append("\nПоказаны первые ").append(MAX_GROUPS).append(". Уточни запрос.");
        }
        return result.toString();
    }

    private int rank(String title, String query) {
        if (title.equalsIgnoreCase(query)) {
            return 0;
        }
        return title.regionMatches(true, 0, query, 0, query.length()) ? 1 : 2;
    }
}
