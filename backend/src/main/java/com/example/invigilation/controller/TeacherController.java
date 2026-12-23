package com.example.invigilation.controller;

import com.example.invigilation.dto.Dtos.MessageResponse;
import com.example.invigilation.dto.Dtos.PageResult;
import com.example.invigilation.dto.Dtos.TeacherDeleteImpact;
import com.example.invigilation.dto.Dtos.TeacherView;
import com.example.invigilation.dto.Requests.TeacherRequest;
import com.example.invigilation.service.TeacherService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/teachers")
public class TeacherController {
    private final TeacherService teacherService;

    public TeacherController(TeacherService teacherService) {
        this.teacherService = teacherService;
    }

    @GetMapping
    public PageResult<TeacherView> page(@RequestParam(required = false) Integer page,
                                        @RequestParam(required = false) Integer size,
                                        @RequestParam(required = false) String name,
                                        @RequestParam(required = false) String dept) {
        return teacherService.page(page, size, name, dept);
    }

    @GetMapping("/options")
    public List<TeacherView> options() {
        return teacherService.options();
    }

    @GetMapping("/{id}")
    public TeacherView get(@PathVariable Long id) {
        return teacherService.get(id);
    }

    @GetMapping("/{id}/delete-impact")
    public TeacherDeleteImpact deleteImpact(@PathVariable Long id) {
        return teacherService.deleteImpact(id);
    }

    @PostMapping
    public TeacherView create(@RequestBody TeacherRequest request) {
        return teacherService.create(request);
    }

    @PutMapping("/{id}")
    public TeacherView update(@PathVariable Long id, @RequestBody TeacherRequest request) {
        return teacherService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public MessageResponse delete(@PathVariable Long id,
                                  @RequestParam(defaultValue = "false") boolean confirmAssignments) {
        return teacherService.delete(id, confirmAssignments);
    }
}
