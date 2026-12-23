package com.example.urfuschedulebot;

import com.example.urfuschedulebot.UrfuClient.Group;
import com.example.urfuschedulebot.UrfuClient.Lesson;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ScheduleCommandsTest {
    private static final String NAME = "РИ-160901";
    private static final Group GROUP = new Group(42, NAME);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 31);

    private final UrfuClient client = mock(UrfuClient.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-30T19:01:00Z"), ZoneId.of("Asia/Yekaterinburg"));
    private final ScheduleCommands commands = new ScheduleCommands(client, clock);

    private String answer(String text) {
        return commands.answer(text, "test_bot");
    }

    @Test
    void showsHelpAndOnlyAnswersCommandsForThisBot() {
        assertTrue(answer(" /START@test_bot  ").contains("/week"));
        assertEquals(answer("/help"), answer("/start"));
        assertTrue(answer("/today@other_bot " + NAME).isEmpty());
        assertTrue(answer("/today123 " + NAME).contains("Не знаю"));
        verifyNoInteractions(client);
    }

    @Test
    void validatesArgumentsBeforeMakingRequests() {
        assertTrue(answer("/find_group РИ").contains("от 3"));
        assertTrue(answer("/week").contains("полное название"));
        assertTrue(answer("/today " + "я".repeat(101)).contains("100"));
        assertTrue(answer("/find_group а\nбв").contains("одной строке"));
        verifyNoInteractions(client);
    }

    @Test
    void givesPriorityToExactMatchAndLimitsLongLists() throws IOException {
        var groups = IntStream.rangeClosed(1, 12)
                .mapToObj(id -> new Group(id, "К" + NAME + id))
                .collect(java.util.stream.Collectors.toList());
        groups.add(GROUP);
        when(client.findGroups(NAME)).thenReturn(groups);
        String result = answer("/find_group  " + NAME);
        assertEquals(NAME, result.lines().skip(1).findFirst().orElseThrow());
        assertTrue(result.contains("Показаны первые 10"));
        assertEquals(9, result.lines().filter(line -> line.startsWith("КРИ")).count());
    }

    @Test
    void neverChoosesAnArbitraryGroup() throws IOException {
        when(client.findGroups("РИ-16")).thenReturn(List.of(GROUP, new Group(51, "РИ-160902")));
        String reply = answer("/today РИ-16");
        assertTrue(reply.contains(NAME));
        assertTrue(reply.contains("РИ-160902"));
        verify(client, never()).getLessons(anyLong(), any(), any());
    }

    @Test
    void distinguishesMissingGroupFromUnavailableService() throws IOException {
        when(client.findGroups(NAME)).thenReturn(List.of()).thenThrow(new IOException("internal"));
        assertTrue(answer("/today " + NAME).contains("не найдена"));
        String reply = answer("/today " + NAME);
        assertTrue(reply.contains("временно недоступно"));
        assertFalse(reply.contains("internal"));
    }

    @Test
    void todayUsesLocalDateAndIgnoresCase() throws IOException {
        when(client.findGroups("ри-160901")).thenReturn(List.of(GROUP));
        String result = answer("/today ри-160901");
        verify(client).getLessons(42, TODAY, TODAY);
        assertTrue(result.contains("Занятий в расписании нет"));
    }

    @Test
    void tomorrowCanBeInNextYear() throws IOException {
        when(client.findGroups(NAME)).thenReturn(List.of(GROUP));
        answer("/tomorrow " + NAME);
        LocalDate nextYear = LocalDate.of(2027, 1, 1);
        verify(client).getLessons(42, nextYear, nextYear);
    }

    @Test
    void weekStartsOnMondayAndEndsOnSunday() throws IOException {
        when(client.findGroups(NAME)).thenReturn(List.of(GROUP));
        LocalDate monday = LocalDate.of(2026, 12, 28);
        LocalDate sunday = LocalDate.of(2027, 1, 3);
        when(client.getLessons(42, monday, sunday)).thenReturn(List.of(
                lesson(sunday, 10, "Физика"), lesson(monday, 14, "Анализ"),
                lesson(monday, 9, "Программирование"), lesson(monday.minusDays(1), 11, "Лишняя")
        ));
        String result = answer("/week " + NAME);
        assertTrue(result.contains("09:00–10:00  Программирование"));
        assertTrue(result.indexOf("Программирование") < result.indexOf("Анализ"));
        assertTrue(result.indexOf("Анализ") < result.indexOf("Физика"));
        assertTrue(result.contains("Т-101"));
        assertFalse(result.contains("Лишняя"));
        assertFalse(result.contains("null"));
    }

    @Test
    void handlesScheduleFailureAfterSuccessfulSearch() throws IOException {
        when(client.findGroups(NAME)).thenReturn(List.of(GROUP));
        when(client.getLessons(42, TODAY, TODAY)).thenThrow(new IOException());
        assertTrue(answer("/today " + NAME).contains("временно недоступно"));
    }

    private Lesson lesson(LocalDate date, int hour, String title) {
        return new Lesson(date, LocalTime.of(hour, 0), LocalTime.of(hour + 1, 0),
                title, "лекция", "Т-101", null, null);
    }
}
