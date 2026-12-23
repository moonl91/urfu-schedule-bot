package com.example.urfuschedulebot;

import com.example.urfuschedulebot.UrfuClient.Lesson;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

final class ScheduleFormatter {
    private static final DateTimeFormatter DAY =
            DateTimeFormatter.ofPattern("EEEE, d MMMM uuuu", Locale.forLanguageTag("ru"));
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private static final String NOTICE = "\n\nЭто расписание академической группы. "
            + "Занятия по индивидуальной траектории уточняй в личном кабинете УрФУ.";

    private ScheduleFormatter() {
    }

    static String format(String group, LocalDate from, LocalDate to, List<Lesson> lessons) {
        var ordered = lessons.stream()
                .filter(lesson -> !lesson.date().isBefore(from) && !lesson.date().isAfter(to))
                .sorted(Comparator.comparing(Lesson::date).thenComparing(Lesson::timeBegin))
                .toList();

        String period = DAY.format(from);
        if (!from.equals(to)) {
            period += " — " + DAY.format(to);
        }
        if (ordered.isEmpty()) {
            return group + " · " + period + "\nЗанятий в расписании нет." + NOTICE;
        }

        StringBuilder result = new StringBuilder(group);
        LocalDate currentDay = null;
        for (Lesson lesson : ordered) {
            if (!lesson.date().equals(currentDay)) {
                currentDay = lesson.date();
                result.append("\n\n").append(DAY.format(currentDay));
            }
            result.append("\n").append(formatLesson(lesson));
        }
        return result.append(NOTICE).toString();
    }

    private static String formatLesson(Lesson lesson) {
        boolean noTime = lesson.timeBegin().equals(LocalTime.MIDNIGHT)
                && lesson.timeEnd().equals(LocalTime.MIDNIGHT);
        String time = noTime ? "Без времени"
                : TIME.format(lesson.timeBegin()) + "–" + TIME.format(lesson.timeEnd());

        StringBuilder line = new StringBuilder(time).append("  ").append(lesson.title());
        if (hasText(lesson.loadType())) {
            line.append(" (").append(lesson.loadType()).append(")");
        }
        if (hasText(lesson.auditoryTitle())) {
            line.append("\n  ").append(lesson.auditoryTitle());
        }
        if (hasText(lesson.auditoryLocation()) && !lesson.auditoryLocation().equals(lesson.auditoryTitle())) {
            line.append(hasText(lesson.auditoryTitle()) ? ", " : "\n  ").append(lesson.auditoryLocation());
        }
        if (hasText(lesson.teacherName())) {
            line.append("\n  ").append(lesson.teacherName());
        }
        return line.toString();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
