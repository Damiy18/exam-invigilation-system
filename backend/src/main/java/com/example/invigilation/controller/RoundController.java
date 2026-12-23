package com.example.invigilation.controller;

import com.example.invigilation.dto.Dtos.MessageResponse;
import com.example.invigilation.dto.Dtos.PageResult;
import com.example.invigilation.dto.Dtos.RoundDetailView;
import com.example.invigilation.dto.Dtos.RoundGenerateResult;
import com.example.invigilation.dto.Dtos.RoundView;
import com.example.invigilation.dto.Requests.RoundRequest;
import com.example.invigilation.service.RoundService;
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
@RequestMapping("/api/rounds")
public class RoundController {
    private final RoundService roundService;

    public RoundController(RoundService roundService) {
        this.roundService = roundService;
    }

    @GetMapping
    public PageResult<RoundView> page(@RequestParam(required = false) Integer page,
                                      @RequestParam(required = false) Integer size,
                                      @RequestParam(required = false) String name) {
        return roundService.page(page, size, name);
    }

    @GetMapping("/options")
    public List<RoundView> options() {
        return roundService.options();
    }

    @GetMapping("/{id}")
    public RoundDetailView detail(@PathVariable Long id) {
        return roundService.getDetail(id);
    }

    @PostMapping
    public RoundView create(@RequestBody RoundRequest request) {
        return roundService.create(request);
    }

    @PutMapping("/{id}")
    public RoundView update(@PathVariable Long id, @RequestBody RoundRequest request) {
        return roundService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public MessageResponse delete(@PathVariable Long id) {
        return roundService.delete(id);
    }

    @PostMapping("/{id}/generate")
    public RoundGenerateResult generate(@PathVariable Long id) {
        return roundService.generate(id);
    }
}
