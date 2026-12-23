package com.example.urfuschedulebot;

import com.example.urfuschedulebot.GroupDirectory.Institute;
import com.example.urfuschedulebot.ScheduleCommands.Command;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class GroupMenu {
    private static final List<String> COURSES = List.of(
            "1 курс", "2 курс", "3 курс", "4 курс", "5 курс", "6 курс");
    private static final String HELP = """

            /group — выбрать или сменить группу
            /forget — удалить сохранённую группу
            После выбора можно писать /today, /tomorrow, /week и /date 25.12.2026 без группы.""";

    private final GroupDirectory directory;
    private final GroupPreferences preferences;
    private final ScheduleCommands commands;
    // Ограничиваем только незавершённые диалоги. Сохранённые группы остаются на диске.
    private final Map<Long, Selection> pending = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Long, Selection> eldest) {
                    return size() > 256;
                }
            });

    public GroupMenu(GroupDirectory directory, GroupPreferences preferences, ScheduleCommands commands) {
        this.directory = directory;
        this.preferences = preferences;
        this.commands = commands;
    }

    MenuPage reply(long chatId, String text, String botName) {
        String input = text.strip();
        Command command = Command.parse(toCommand(input), botName);
        if (command.name().isEmpty()) {
            return MenuPage.plain("");
        }
        try {
            String saved = preferences.get(chatId);
            if (command.name().equals("/forget")) {
                preferences.forget(chatId);
                pending.remove(chatId);
                return MenuPage.home("Сохранённая группа удалена. Выбери группу заново через /group.", "");
            }
            if (command.name().equals("/group")) {
                return open(chatId, saved);
            }
            if (input.equals(MenuPage.CANCEL)) {
                pending.remove(chatId);
                return MenuPage.home("Выбор отменён." + current(saved), saved);
            }
            Selection selection = pending.get(chatId);
            if (selection != null && !command.name().startsWith("/")) {
                return choose(chatId, selection, input);
            }

            pending.remove(chatId);
            if (command.name().equals("/date") && command.arguments().isEmpty()) {
                String hint = saved.isEmpty() ? ScheduleCommands.DATE_HINT + " Или выбери группу через /group."
                        : "Введи дату для " + saved + " в формате ДД.ММ.ГГГГ. Например, 25.12.2026.";
                return MenuPage.home(hint, saved);
            }
            String answer = commands.answer(command, saved);
            if (command.name().equals("/start") || command.name().equals("/help")) {
                answer += HELP + current(saved);
            }
            return MenuPage.home(answer, saved);
        } catch (IOException e) {
            return MenuPage.plain("Не удалось прочитать или сохранить настройки группы. "
                    + "Попробуй позже или обратись к владельцу бота.");
        }
    }

    private String toCommand(String input) {
        return switch (input) {
            case "Выбрать группу", "Сменить группу" -> "/group";
            case "Сегодня" -> "/today";
            case "Завтра" -> "/tomorrow";
            case "Неделя" -> "/week";
            case "На дату" -> "/date";
            case "Помощь" -> "/help";
            default -> input.matches("\\d{1,2}\\.\\d{1,2}\\.\\d{2,4}") ? "/date " + input : input;
        };
    }

    private String current(String saved) {
        return saved.isEmpty() ? "\nГруппа пока не выбрана." : "\nТвоя группа — " + saved + ".";
    }

    private MenuPage open(long chatId, String saved) {
        pending.remove(chatId);
        try {
            var selection = new Selection(directory.institutes());
            pending.put(chatId, selection);
            return selection.show("");
        } catch (IOException e) {
            return MenuPage.home("Список институтов УрФУ временно недоступен. Повтори /group позже.", saved);
        }
    }

    private MenuPage choose(long chatId, Selection selection, String input) throws IOException {
        if (input.equals(MenuPage.BACK)) {
            selection.back();
        } else if (input.equals(MenuPage.NEXT)) {
            selection.page = Math.min(selection.page + 1, MenuPage.lastPage(selection.options()));
        } else if (input.equals(MenuPage.PREVIOUS)) {
            selection.page = Math.max(0, selection.page - 1);
        } else {
            int index = selection.options().indexOf(input);
            if (index < 0) {
                return selection.show("Такого варианта нет. ");
            }
            if (selection.institute == null) {
                selection.institute = selection.institutes.get(index);
            } else if (selection.course == 0) {
                int course = index + 1;
                try {
                    selection.groups = directory.groups(selection.institute, course);
                } catch (IOException e) {
                    return selection.show("Список групп временно недоступен. Повтори выбор позже.\n");
                }
                if (selection.groups.isEmpty()) {
                    return selection.show("На этом курсе групп нет. Попробуй другой курс.\n");
                }
                selection.course = course;
            } else {
                preferences.save(chatId, input);
                pending.remove(chatId);
                return MenuPage.home("Группа " + input + " сохранена. Выбери период расписания.", input);
            }
            selection.page = 0;
        }
        return selection.show("");
    }

    private static final class Selection {
        private final List<Institute> institutes;
        private Institute institute;
        private int course;
        private List<String> groups = List.of();
        private int page;

        Selection(List<Institute> institutes) {
            this.institutes = institutes;
        }

        List<String> options() {
            if (institute == null) {
                return institutes.stream().map(Institute::title).toList();
            }
            return course == 0 ? COURSES : groups;
        }

        void back() {
            if (course == 0) {
                institute = null;
            }
            course = 0;
            groups = List.of();
            page = 0;
        }

        MenuPage show(String prefix) {
            String prompt;
            if (institute == null) {
                prompt = "Выбери институт.";
            } else if (course == 0) {
                prompt = institute.title() + " · Выбери курс.";
            } else {
                prompt = institute.title() + " · " + course + " курс. Выбери группу.";
            }
            return MenuPage.choices(prefix + prompt, options(), page, institute != null);
        }
    }
}
