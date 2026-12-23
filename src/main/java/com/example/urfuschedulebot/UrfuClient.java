package com.example.urfuschedulebot;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Component
public class UrfuClient {
    public record Division(long id, Long parentId, String title) {
        public Division {
            if (id <= 0 || title == null || title.isBlank()) {
                throw new IllegalArgumentException("Некорректные данные подразделения");
            }
        }
    }

    public record Group(long id, String title) {
        public Group {
            if (id <= 0 || title == null || title.isBlank()) {
                throw new IllegalArgumentException("Некорректные данные группы");
            }
        }
    }

    public record Lesson(LocalDate date, LocalTime timeBegin, LocalTime timeEnd,
                         String title, String loadType, String auditoryTitle,
                         String auditoryLocation, String teacherName) {
        public Lesson {
            if (date == null || timeBegin == null || timeEnd == null || title == null || title.isBlank()) {
                throw new IllegalArgumentException("Не указаны дата, время или название занятия");
            }
        }
    }

    private record Schedule(Group group, List<Lesson> events) {
    }

    private final URI baseUri;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .build();
    private final ObjectMapper json = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    public UrfuClient() {
        this(URI.create("https://urfu.ru/api/v2/schedule/"));
    }

    UrfuClient(URI baseUri) {
        this.baseUri = baseUri;
    }

    public List<Group> findGroups(String query) throws IOException {
        String search = URLEncoder.encode(query, StandardCharsets.UTF_8);
        return checkedList(get("groups?search=" + search, Group[].class));
    }

    public List<Division> getDivisions() throws IOException {
        return checkedList(get("divisions", Division[].class));
    }

    public List<Group> getGroups(long divisionId, int course) throws IOException {
        if (divisionId <= 0 || course <= 0) {
            throw new IllegalArgumentException("Нужны подразделение и курс");
        }
        String path = "divisions/" + divisionId + "/groups?course=" + course;
        return checkedList(get(path, Group[].class));
    }

    private static <T> List<T> checkedList(T[] items) throws IOException {
        for (T item : items) {
            if (item == null) {
                throw new IOException("Пустая запись в ответе УрФУ");
            }
        }
        return List.of(items);
    }

    public List<Lesson> getLessons(long groupId, LocalDate from, LocalDate to) throws IOException {
        String path = "groups/" + groupId + "/schedule?date_gte=" + from + "&date_lte=" + to;
        Schedule schedule = get(path, Schedule.class);
        if (schedule.group() == null || schedule.group().id() != groupId
                || schedule.events() == null || schedule.events().contains(null)) {
            throw new IOException("Некорректный ответ сервиса расписания");
        }
        return List.copyOf(schedule.events());
    }

    private <T> T get(String path, Class<T> type) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(baseUri.resolve(path))
                .timeout(Duration.ofSeconds(8))
                .header("Accept", "application/json")
                .header("User-Agent", "UrFU-Schedule-Bot/1.0 (student project)")
                .GET()
                .build();

        try {
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new IOException("Сервис УрФУ вернул HTTP " + response.statusCode());
            }
            T result = json.readValue(response.body(), type);
            if (result == null) {
                throw new IOException("Пустой ответ сервиса УрФУ");
            }
            return result;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Запрос расписания прерван", e);
        }
    }
}
