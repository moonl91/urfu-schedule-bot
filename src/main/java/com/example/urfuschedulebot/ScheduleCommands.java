package com.example.urfuschedulebot;

import com.example.urfuschedulebot.UrfuClient.Group;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class ScheduleCommands {
    private static final Logger log = LoggerFactory.getLogger(ScheduleCommands.class);
    private static final int MAX_GROUPS = 10;
    private static final Set<String> SCHEDULE_COMMANDS = Set.of("/today", "/tomorrow", "/week");
    private static final String HELP = """
            Привет! Я показываю расписание академических групп УрФУ.

            /find_group РИ-16 — найти группу
            /today РИ-160901 — пары на сегодня
            /tomorrow РИ-160901 — пары на завтра
            /week РИ-160901 — текущая неделя с понедельника по воскресенье
            /help — показать команды

            Для поиска введи хотя бы 3 символа. Время екатеринбургское.""";

    private final UrfuClient client;
    private final Clock clock;

    public ScheduleCommands(UrfuClient client, Clock clock) {
        this.client = client;
        this.clock = clock;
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
        if (!command.equals("/find_group") && !SCHEDULE_COMMANDS.contains(command)) {
            return "Не знаю такую команду. Напиши /help.";
        }

        String query = parts.length == 2 ? parts[1].strip() : "";
        if (query.isBlank() && !command.equals("/find_group")) {
            return "Укажи полное название группы. Например, " + command + " РИ-160901";
        }
        if (query.length() < 3 || query.length() > 100 || query.chars().anyMatch(Character::isISOControl)) {
            return "Введи от 3 до 100 символов в одной строке. Например, /find_group РИ-16";
        }
        try {
            List<Group> groups = client.findGroups(query);
            if (groups.isEmpty()) {
                return "Группа не найдена. Проверь название или попробуй /find_group РИ-16.";
            }
            if (command.equals("/find_group")) {
                return suggestions(groups, query);
            }
            List<Group> exact = groups.stream()
                    .filter(group -> group.title().equalsIgnoreCase(query))
                    .toList();
            if (exact.size() != 1) {
                return "Укажи полное название одной группы.\n" + suggestions(groups, query);
            }
            return schedule(exact.get(0), command);
        } catch (IOException e) {
            log.warn("Не удалось получить данные УрФУ ({})", e.getClass().getSimpleName());
            return "Расписание УрФУ временно недоступно. Попробуй ещё раз позже.";
        }
    }

    private String schedule(Group group, String command) throws IOException {
        LocalDate today = LocalDate.now(clock);
        LocalDate from = switch (command) {
            case "/tomorrow" -> today.plusDays(1);
            case "/week" -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            default -> today;
        };
        LocalDate to = command.equals("/week") ? from.plusDays(6) : from;
        var lessons = client.getLessons(group.id(), from, to);
        return ScheduleFormatter.format(group.title(), from, to, lessons);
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
        return result.append("\nРасписание: /today ").append(groups.size() == 1
                ? groups.get(0).title() : "НАЗВАНИЕ_ГРУППЫ").toString();
    }

    private int rank(String title, String query) {
        if (title.equalsIgnoreCase(query)) {
            return 0;
        }
        return title.regionMatches(true, 0, query, 0, query.length()) ? 1 : 2;
    }
}
