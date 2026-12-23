package com.example.invigilation.controller;

import com.example.invigilation.dto.Dtos.ClassroomView;
import com.example.invigilation.dto.Dtos.MessageResponse;
import com.example.invigilation.dto.Dtos.PageResult;
import com.example.invigilation.dto.Requests.ClassroomRequest;
import com.example.invigilation.service.ClassroomService;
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
@RequestMapping("/api/classrooms")
public class ClassroomController {
    private final ClassroomService classroomService;

    public ClassroomController(ClassroomService classroomService) {
        this.classroomService = classroomService;
    }

    @GetMapping
    public PageResult<ClassroomView> page(@RequestParam(required = false) Integer page,
                                          @RequestParam(required = false) Integer size,
                                          @RequestParam(required = false) String name,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String campus,
                                          @RequestParam(required = false) String roomType,
                                          @RequestParam(required = false) String building,
                                          @RequestParam(required = false) Boolean borrowable,
                                          @RequestParam(required = false) Boolean schedulable) {
        return classroomService.page(page, size, name, keyword, campus, roomType,
                building, borrowable, schedulable);
    }

    @GetMapping("/options")
    public List<ClassroomView> options() {
        return classroomService.options();
    }

    @PostMapping
    public ClassroomView create(@RequestBody ClassroomRequest request) {
        return classroomService.create(request);
    }

    @PutMapping("/{id}")
    public ClassroomView update(@PathVariable Long id, @RequestBody ClassroomRequest request) {
        return classroomService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public MessageResponse delete(@PathVariable Long id) {
        return classroomService.delete(id);
    }
}
