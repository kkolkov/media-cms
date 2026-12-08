package com.cms.media.controller;

import com.cms.media.dto.Rank;
import com.cms.media.service.StatsService;

import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/stats")
public class StatsController {
    private final StatsService service;

    public StatsController(StatsService service) {
        this.service = service;
    }

    @GetMapping("/top")
    public List<Rank> top() {
        return service.top();
    }
}
