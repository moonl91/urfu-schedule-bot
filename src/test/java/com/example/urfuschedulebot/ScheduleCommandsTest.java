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

    @Test
    void acceptsLeapDaysAndShowsTheYearAndTrackWarning() throws IOException {
        var day = LocalDate.of(2028, 2, 29);
        when(client.findGroups(NAME)).thenReturn(List.of(GROUP));
        when(client.getLessons(42, day, day)).thenReturn(List.of(lesson(day, 12, "Математика")));
        String reply = answer("/date@test_bot 29.02.2028 " + NAME);
        assertTrue(reply.contains("29 февраля 2028"));
        assertTrue(reply.contains("12:00–13:00  Математика"));
        assertTrue(reply.contains("индивидуальной траектории"));
    }

    @Test
    void rejectsMissingOrImpossibleDatesBeforeSearching() {
        for (String bad : List.of("", "29.02.2027", "31.04.2026", "00.01.2026", "2.3.26", "01.01.0000")) {
            assertTrue(answer("/date " + bad + " " + NAME).contains("ДД.ММ.ГГГГ"));
        }
        assertTrue(answer("/date 25.12.2026").contains("полное название"));
        assertTrue(answer("/date@other_bot 25.12.2026 " + NAME).isBlank());
        verifyNoInteractions(client);
    }

    @Test
    void usesSavedGroupOnlyWhenNoGroupWasSpecified() throws IOException {
        when(client.findGroups(NAME)).thenReturn(List.of(GROUP));
        var day = LocalDate.of(2026, 12, 25);
        String reply = commands.answer(new ScheduleCommands.Command("/date", "25.12.2026"), NAME);
        verify(client).getLessons(42, day, day);
        assertTrue(reply.contains("Занятий в расписании нет"));
        assertTrue(reply.contains("индивидуальной траектории"));
        commands.answer(new ScheduleCommands.Command("/today", "Фт-160005"), NAME);
        verify(client).findGroups("Фт-160005");
        assertTrue(commands.answer(new ScheduleCommands.Command("/find_group", ""), NAME).contains("от 3"));
    }

    private Lesson lesson(LocalDate date, int hour, String title) {
        return new Lesson(date, LocalTime.of(hour, 0), LocalTime.of(hour + 1, 0),
                title, "лекция", "Т-101", null, null);
    }
}
