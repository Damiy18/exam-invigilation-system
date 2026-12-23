package com.example.invigilation.controller;

import com.example.invigilation.dto.Dtos.LeaveImpact;
import com.example.invigilation.dto.Dtos.LeaveSaveResult;
import com.example.invigilation.dto.Dtos.LeaveView;
import com.example.invigilation.dto.Dtos.MessageResponse;
import com.example.invigilation.dto.Dtos.PageResult;
import com.example.invigilation.dto.Requests.LeaveRequest;
import com.example.invigilation.service.LeaveService;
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

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/leaves")
public class LeaveController {
    private final LeaveService leaveService;

    public LeaveController(LeaveService leaveService) {
        this.leaveService = leaveService;
    }

    @GetMapping
    public PageResult<LeaveView> page(@RequestParam(required = false) Integer page,
                                      @RequestParam(required = false) Integer size,
                                      @RequestParam(required = false) Long teacherId) {
        return leaveService.page(page, size, teacherId);
    }

    @GetMapping("/preview")
    public LeaveImpact preview(
            @RequestParam Long teacherId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        return leaveService.previewImpact(teacherId, startTime, endTime);
    }

    @GetMapping("/{id}/impact")
    public LeaveImpact impact(@PathVariable Long id) {
        return leaveService.getImpact(id);
    }

    @PostMapping
    public LeaveSaveResult create(@RequestBody LeaveRequest request) {
        return leaveService.create(request);
    }

    @PutMapping("/{id}")
    public LeaveSaveResult update(@PathVariable Long id, @RequestBody LeaveRequest request) {
        return leaveService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public MessageResponse delete(@PathVariable Long id) {
        return leaveService.delete(id);
    }
}
