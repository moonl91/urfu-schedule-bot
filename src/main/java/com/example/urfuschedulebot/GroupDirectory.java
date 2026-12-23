package com.example.urfuschedulebot;

import com.example.urfuschedulebot.UrfuClient.Division;
import com.example.urfuschedulebot.UrfuClient.Group;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

@Service
public class GroupDirectory {
    public record Institute(String title, List<Long> divisionIds) {
        public Institute {
            divisionIds = List.copyOf(divisionIds);
        }
    }

    private final UrfuClient client;

    public GroupDirectory(UrfuClient client) {
        this.client = client;
    }

    public List<Institute> institutes() throws IOException {
        var divisions = client.getDivisions();
        Set<Long> roots = new LinkedHashSet<>();
        for (Division division : divisions) {
            if (division.parentId() == null) {
                roots.add(division.id());
            }
        }
        List<Institute> institutes = new ArrayList<>();
        for (Division division : divisions) {
            if (division.parentId() != null && roots.contains(division.parentId())) {
                institutes.add(new Institute(division.title(), subtree(division.id(), divisions)));
            }
        }
        if (institutes.isEmpty()) {
            throw new IOException("В справочнике УрФУ нет институтов");
        }
        institutes.sort(Comparator.comparing(Institute::title, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(institutes);
    }

    // У части институтов группы прикреплены непосредственно к школам или кафедрам.
    private List<Long> subtree(long root, List<Division> divisions) {
        var pending = new ArrayDeque<Long>();
        var visited = new LinkedHashSet<Long>();
        pending.add(root);
        while (!pending.isEmpty()) {
            Long id = pending.remove();
            if (visited.add(id)) {
                for (Division division : divisions) {
                    if (id.equals(division.parentId())) {
                        pending.add(division.id());
                    }
                }
            }
        }
        return List.copyOf(visited);
    }

    public List<String> groups(Institute institute, int course) throws IOException {
        var titles = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (long id : institute.divisionIds()) {
            for (Group group : client.getGroups(id, course)) {
                titles.add(group.title());
            }
        }
        return List.copyOf(titles);
    }
}
