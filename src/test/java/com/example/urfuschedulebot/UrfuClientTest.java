package com.example.urfuschedulebot;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UrfuClientTest {
    private final LocalDate date = LocalDate.of(2026, 9, 2);
    private HttpServer server;
    private UrfuClient client;
    private volatile String requestPath;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        client = new UrfuClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/"));
        server.start();
    }

    private void respond(int status, String json) {
        server.createContext("/", exchange -> {
            try (exchange) {
                requestPath = exchange.getRequestURI().toString();
                byte[] body = json.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, body.length);
                exchange.getResponseBody().write(body);
            }
        });
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void encodesQueryAndIgnoresExtraProperties() throws IOException {
        respond(200, """
                [{"id":42, "title":"РИ-160901", "course":1}]
                """);
        assertEquals(List.of(new UrfuClient.Group(42, "РИ-160901")), client.findGroups("РИ &+"));
        assertFalse(requestPath.contains("&"));
        assertEquals("/groups?search=РИ &+", URLDecoder.decode(requestPath, StandardCharsets.UTF_8));
    }

    @Test
    void loadsInstitutesAndSchoolsWithParentIds() throws IOException {
        respond(200, """
                [{"id":1,"title":"УрФУ","parentId":null},
                 {"id":78,"title":"ИРИТ-РтФ","parentId":1},
                 {"id":62386,"title":"ШБ","parentId":78}]
                """);
        var divisions = client.getDivisions();
        assertEquals("/divisions", requestPath);
        assertNull(divisions.get(0).parentId());
        assertEquals(new UrfuClient.Division(62386, 78L, "ШБ"), divisions.get(2));
    }

    @Test
    void requestsGroupsForOneCourseAndDivision() throws IOException {
        respond(200, """
                [{"id":64236,"divisionId":62386,"course":2,"title":"РИ-250901"}]
                """);
        assertEquals(List.of(new UrfuClient.Group(64236, "РИ-250901")), client.getGroups(62386, 2));
        assertEquals("/divisions/62386/groups?course=2", requestPath);
    }

    @Test
    void rejectsBrokenCatalogsAndInvalidParameters() {
        respond(200, "[null]");
        assertThrows(IllegalArgumentException.class, () -> client.getGroups(0, 1));
        assertThrows(IllegalArgumentException.class, () -> client.getGroups(78, -1));
        assertNull(requestPath);
        assertThrows(IOException.class, client::getDivisions);
        assertThrows(IOException.class, () -> client.getGroups(78, 1));
    }

    @Test
    void readsScheduleWithInclusiveDatesAndOptionalFields() throws IOException {
        respond(200, """
                {"group":{"id":42,"title":"РИ-160901"}, "events":[
                  {"title":"Физика","date":"2026-09-02","timeBegin":"08:30:00","timeEnd":"10:00:00"}
                ]}
                """);
        var lessons = client.getLessons(42, date, date.plusDays(1));
        assertEquals("/groups/42/schedule?date_gte=2026-09-02&date_lte=2026-09-03", requestPath);
        assertEquals(1, lessons.size());
        assertEquals(LocalTime.of(8, 30), lessons.get(0).timeBegin());
        assertNull(lessons.get(0).teacherName());
    }

    @Test
    void distinguishesEmptyScheduleFromError() throws IOException {
        respond(200, """
                {"group":{"id":42,"title":"РИ-160901"}, "events":[]}
                """);
        assertTrue(client.getLessons(42, date, date).isEmpty());
    }

    @Test
    void rejectsMismatchedGroup() {
        respond(200, """
                {"group":{"id":99,"title":"Другая"}, "events":[]}
                """);
        assertThrows(IOException.class, () -> client.getLessons(42, date, date));
    }

    @Test
    void rejectsIncompleteLesson() {
        respond(200, """
                {"group":{"id":42,"title":"РИ-160901"}, "events":[{"date":"2026-09-02"}]}
                """);
        assertThrows(IOException.class, () -> client.getLessons(42, date, date));
    }

    @Test
    void rejectsNonJsonResponse() {
        respond(200, "<html>Ошибка</html>");
        assertThrows(IOException.class, () -> client.findGroups("РИ-"));
    }

    @Test
    void rejectsServerFailure() {
        respond(503, "[]");
        assertThrows(IOException.class, () -> client.findGroups("РИ-"));
    }
}
