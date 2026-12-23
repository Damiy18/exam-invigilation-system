package com.example.invigilation.controller;

import com.example.invigilation.dto.Dtos.ArrangementPage;
import com.example.invigilation.dto.Dtos.AutoArrangeResult;
import com.example.invigilation.dto.Dtos.ExamDetailView;
import com.example.invigilation.dto.Dtos.MessageResponse;
import com.example.invigilation.dto.Requests.InvigilatorRequest;
import com.example.invigilation.service.ArrangementService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/arrangements")
public class ArrangementController {
    private final ArrangementService arrangementService;

    public ArrangementController(ArrangementService arrangementService) {
        this.arrangementService = arrangementService;
    }

    @GetMapping
    public ArrangementPage page(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) Long roundId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate examDate,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) String status) {
        return arrangementService.page(page, size, roundId, examDate, subject, status);
    }

    @GetMapping("/{examId}")
    public ExamDetailView detail(@PathVariable Long examId) {
        return arrangementService.detail(examId);
    }

    @PostMapping("/{examId}/auto-arrange")
    public AutoArrangeResult autoArrange(@PathVariable Long examId) {
        return arrangementService.autoArrange(examId);
    }

    @PostMapping("/{examId}/invigilators")
    public MessageResponse addInvigilator(@PathVariable Long examId,
                                          @RequestBody InvigilatorRequest request) {
        return arrangementService.addInvigilator(examId, request == null ? null : request.teacherId());
    }

    @DeleteMapping("/{examId}/invigilators/{invigilatorId}")
    public MessageResponse removeInvigilator(@PathVariable Long examId,
                                             @PathVariable Long invigilatorId) {
        return arrangementService.removeInvigilator(examId, invigilatorId);
    }

    @DeleteMapping("/{examId}/invigilators")
    public MessageResponse clear(@PathVariable Long examId) {
        return arrangementService.clear(examId);
    }
}
