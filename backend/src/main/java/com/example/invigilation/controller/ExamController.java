package com.example.invigilation.controller;

import com.example.invigilation.dto.Dtos.ExamRowView;
import com.example.invigilation.dto.Dtos.MessageResponse;
import com.example.invigilation.dto.Dtos.PageResult;
import com.example.invigilation.dto.Requests.ExamRequest;
import com.example.invigilation.service.ExamService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/exams")
public class ExamController {
    private final ExamService examService;

    public ExamController(ExamService examService) {
        this.examService = examService;
    }

    @GetMapping
    public PageResult<ExamRowView> page(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) Long roundId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate examDate,
            @RequestParam(required = false) String subject) {
        return examService.page(page, size, roundId, examDate, subject);
    }

    @GetMapping("/{id}")
    public ExamRowView get(@PathVariable Long id) {
        return examService.get(id);
    }

    @PostMapping
    public ExamRowView create(@RequestBody ExamRequest request) {
        return examService.create(request);
    }

    @PutMapping("/{id}")
    public ExamRowView update(@PathVariable Long id, @RequestBody ExamRequest request) {
        return examService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public MessageResponse delete(@PathVariable Long id) {
        return examService.delete(id);
    }
}
