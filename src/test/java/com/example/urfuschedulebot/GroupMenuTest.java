package com.example.urfuschedulebot;

import com.example.urfuschedulebot.GroupDirectory.Institute;
import com.example.urfuschedulebot.UrfuClient.Group;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GroupMenuTest {
    private static final Institute INSTITUTE = new Institute("ИРИТ-РтФ", List.of(78L, 62386L));
    private static final String GROUP = "РИ-250901";

    @TempDir
    Path directory;
    private final GroupDirectory catalog = mock(GroupDirectory.class);
    private final UrfuClient client = mock(UrfuClient.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-23T07:00:00Z"), ZoneId.of("Asia/Yekaterinburg"));
    private GroupPreferences preferences;
    private GroupMenu menu;

    @BeforeEach
    void setUp() throws IOException {
        preferences = new GroupPreferences(directory.resolve("groups.properties"));
        menu = new GroupMenu(catalog, preferences, new ScheduleCommands(client, clock));
        when(catalog.institutes()).thenReturn(List.of(INSTITUTE));
        when(catalog.groups(INSTITUTE, 2)).thenReturn(List.of(GROUP));
        when(client.findGroups(GROUP)).thenReturn(List.of(new Group(42, GROUP)));
    }

    private MenuPage send(String text) {
        return menu.reply(1, text, "test_bot");
    }

    private List<String> buttons(MenuPage page) {
        return page.rows().stream().flatMap(List::stream).toList();
    }

    @Test
    void completesSelectionAndUsesShortcutsWithoutAffectingOtherChats() throws IOException {
        assertTrue(buttons(send("/start")).contains("Выбрать группу"));
        assertTrue(buttons(send("Выбрать группу")).contains(INSTITUTE.title()));
        assertTrue(buttons(send(INSTITUTE.title())).contains("2 курс"));
        assertTrue(buttons(send("2 курс")).contains(GROUP));
        assertTrue(send("/group@other_bot").text().isEmpty());
        assertTrue(send("РИ-999999").text().contains("Такого варианта нет"));
        assertTrue(preferences.get(1).isEmpty());
        var home = send(GROUP);
        assertEquals(GROUP, preferences.get(1));
        assertTrue(buttons(home).containsAll(List.of("Сегодня", "Завтра", "Неделя", "На дату", "Сменить группу")));
        assertTrue(menu.reply(2, "/today", "test_bot").text().contains("полное название"));
        assertTrue(preferences.get(2).isEmpty());
        assertTrue(send("Сегодня").text().contains(GROUP));
        send("Завтра");
        send("Неделя");
        LocalDate today = LocalDate.of(2026, 12, 23);
        verify(client).getLessons(42, today, today);
        verify(client).getLessons(42, today.plusDays(1), today.plusDays(1));
        verify(client).getLessons(42, today.minusDays(2), today.plusDays(4));
    }

    @Test
    void dateAndExplicitGroupDoNotReplaceSavedGroup() throws IOException {
        preferences.save(1, GROUP);
        assertTrue(send("На дату").text().contains("ДД.ММ.ГГГГ"));
        assertTrue(send("31.02.2026").text().contains("ДД.ММ.ГГГГ"));
        send("25.12.2026");
        var date = LocalDate.of(2026, 12, 25);
        verify(client).getLessons(42, date, date);
        send("/today Фт-160005");
        verify(client).findGroups("Фт-160005");
        assertEquals(GROUP, preferences.get(1));
        assertTrue(buttons(send("/forget")).contains("Выбрать группу"));
        assertTrue(preferences.get(1).isEmpty());
    }

    @Test
    void paginatesInstitutesAndGroupsWithoutRepeatingNetworkCalls() throws IOException {
        List<Institute> institutes = IntStream.rangeClosed(1, 9)
                .mapToObj(i -> new Institute("Институт " + i, List.of((long) i))).toList();
        List<String> groups = IntStream.rangeClosed(1, 17).mapToObj(i -> "Группа " + i).toList();
        when(catalog.institutes()).thenReturn(institutes);
        when(catalog.groups(institutes.get(8), 1)).thenReturn(groups);
        assertFalse(buttons(send("/group@test_bot")).contains("Институт 9"));
        assertTrue(buttons(send(MenuPage.NEXT)).contains("Институт 9"));
        send("Институт 9");
        assertTrue(buttons(send("1 курс")).contains("Группа 8"));
        assertTrue(buttons(send(MenuPage.NEXT)).contains("Группа 9"));
        assertTrue(buttons(send(MenuPage.PREVIOUS)).contains("Группа 1"));
        send(MenuPage.NEXT);
        var last = buttons(send(MenuPage.NEXT));
        assertTrue(last.contains("Группа 17"));
        assertFalse(last.contains(MenuPage.NEXT));
        assertTrue(buttons(send(MenuPage.BACK)).contains("1 курс"));
        assertTrue(buttons(send(MenuPage.BACK)).contains("Институт 1"));
        verify(catalog).institutes();
        verify(catalog).groups(institutes.get(8), 1);
    }

    @Test
    void preservesPreviousChoiceOnFailureOrCancellation() throws IOException {
        preferences.save(1, "Фт-160005");
        when(catalog.groups(INSTITUTE, 3)).thenThrow(new IOException());
        send("Сменить группу");
        send(INSTITUTE.title());
        assertTrue(send("6 курс").text().contains("групп нет"));
        assertTrue(send("3 курс").text().contains("временно недоступен"));
        send("2 курс");
        assertTrue(send("Отмена").text().contains("Фт-160005"));
        assertEquals("Фт-160005", preferences.get(1));
        when(catalog.institutes()).thenThrow(new IOException());
        assertTrue(send("/group").text().contains("временно недоступен"));
        assertEquals("Фт-160005", preferences.get(1));
    }
}
