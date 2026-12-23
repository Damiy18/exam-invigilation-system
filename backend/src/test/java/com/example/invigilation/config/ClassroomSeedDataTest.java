package com.example.invigilation.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassroomSeedDataTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void schoolClassroomSeedIsCompleteAndConsistent() throws Exception {
        List<Map<String, Object>> records;
        try (InputStream input = new ClassPathResource("db/classrooms-school.json").getInputStream()) {
            records = objectMapper.readValue(input, new TypeReference<>() {
            });
        }

        assertEquals(652, records.size());
        Set<String> codes = records.stream().map(row -> (String) row.get("code")).collect(Collectors.toSet());
        assertEquals(652, codes.size(), "场地编号必须唯一");
        assertTrue(codes.contains("00222"), "应包含 1206 的学校场地记录");
        assertTrue(codes.contains("00007"), "应包含 1101 的学校场地记录");

        Map<String, Long> nameCounts = records.stream()
                .collect(Collectors.groupingBy(row -> (String) row.get("name"), Collectors.counting()));
        assertEquals(631, nameCounts.size());
        assertEquals(21, nameCounts.values().stream().filter(count -> count > 1).count());

        long withCapacity = records.stream().filter(row -> row.get("capacity") != null).count();
        long missingCapacity = records.stream().filter(row -> row.get("capacity") == null).count();
        assertEquals(640, withCapacity);
        assertEquals(12, missingCapacity);
        assertTrue(records.stream().filter(row -> row.get("capacity") != null)
                .allMatch(row -> ((Number) row.get("capacity")).intValue() > 0));
        assertTrue(records.stream().allMatch(row -> ((Number) row.get("needCount")).intValue() == 2));
        assertEquals(177, records.stream().filter(row -> Boolean.TRUE.equals(row.get("borrowable"))).count());
        assertEquals(593, records.stream().filter(row -> Boolean.TRUE.equals(row.get("schedulable"))).count());
    }
}
