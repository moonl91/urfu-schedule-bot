package com.example.urfuschedulebot;

import com.example.urfuschedulebot.UrfuClient.Division;
import com.example.urfuschedulebot.UrfuClient.Group;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GroupDirectoryTest {
    private final UrfuClient client = mock(UrfuClient.class);
    private final GroupDirectory directory = new GroupDirectory(client);

    @Test
    void combinesAllLevelsOfOneInstituteAndRemovesDuplicates() throws IOException {
        when(client.getDivisions()).thenReturn(List.of(
                new Division(88, 1L, "ФТИ"), new Division(78, 1L, "ИРИТ-РтФ"),
                new Division(101, 81L, "Кафедра"), new Division(81, 78L, "Школа 1"),
                new Division(82, 78L, "Школа 2"), new Division(1, null, "УрФУ")
        ));
        var institutes = directory.institutes();
        assertEquals(List.of("ИРИТ-РтФ", "ФТИ"),
                institutes.stream().map(GroupDirectory.Institute::title).toList());
        assertEquals(List.of(78L, 81L, 82L, 101L), institutes.get(0).divisionIds());
        var first = new Group(1, "РИ-250901");
        when(client.getGroups(81, 2)).thenReturn(List.of(new Group(2, "РИ-250902")));
        when(client.getGroups(82, 2)).thenReturn(List.of(first));
        when(client.getGroups(101, 2)).thenReturn(List.of(first));
        assertEquals(List.of("РИ-250901", "РИ-250902"), directory.groups(institutes.get(0), 2));
        verify(client).getGroups(78, 2);
        verify(client, never()).getGroups(eq(88L), anyInt());
    }

    @Test
    void distinguishesEmptyCourseFromFailedRequests() throws IOException {
        var institute = new GroupDirectory.Institute("ФТИ", List.of(88L));
        when(client.getGroups(88, 6)).thenReturn(List.of()).thenThrow(new IOException());
        assertTrue(directory.groups(institute, 6).isEmpty());
        assertThrows(IOException.class, () -> directory.groups(institute, 6));
        assertThrows(IOException.class, directory::institutes);
    }
}
