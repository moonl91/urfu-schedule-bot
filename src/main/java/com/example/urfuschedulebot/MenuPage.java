package com.example.urfuschedulebot;

import java.util.ArrayList;
import java.util.List;

record MenuPage(String text, List<List<String>> rows) {
    static final String PREVIOUS = "← Раньше";
    static final String NEXT = "Дальше →";
    static final String BACK = "Назад";
    static final String CANCEL = "Отмена";
    private static final int PAGE_SIZE = 8;

    MenuPage {
        rows = rows.stream().map(List::copyOf).toList();
    }

    static MenuPage plain(String text) {
        return new MenuPage(text, List.of());
    }

    static MenuPage home(String text, String group) {
        if (group.isEmpty()) {
            return new MenuPage(text, List.of(List.of("Выбрать группу", "Помощь")));
        }
        return new MenuPage(text, List.of(
                List.of("Сегодня", "Завтра"),
                List.of("Неделя", "На дату"),
                List.of("Сменить группу", "Помощь")));
    }

    static int lastPage(List<?> options) {
        return (options.size() - 1) / PAGE_SIZE;
    }

    static MenuPage choices(String prompt, List<String> options, int page, boolean canGoBack) {
        var rows = new ArrayList<List<String>>();
        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, options.size());
        for (int i = start; i < end; i += 2) {
            rows.add(options.subList(i, Math.min(i + 2, end)));
        }

        int last = lastPage(options);
        if (last > 0) {
            prompt += "\nСтраница " + (page + 1) + " из " + (last + 1);
            var navigation = new ArrayList<String>();
            if (page > 0) {
                navigation.add(PREVIOUS);
            }
            if (page < last) {
                navigation.add(NEXT);
            }
            rows.add(navigation);
        }
        rows.add(canGoBack ? List.of(BACK, CANCEL) : List.of(CANCEL));
        return new MenuPage(prompt, rows);
    }
}
