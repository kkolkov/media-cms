package com.cms.media.controller;

import com.cms.media.dto.ContentRequest;
import com.cms.media.dto.ContentResponse;
import com.cms.media.service.ContentService;
import com.cms.media.service.StatsService;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

@RestController
@RequestMapping("/api/content")
public class ContentController {
    private final ContentService service;

    private final StatsService stats;

    public ContentController(ContentService service, StatsService stats) {
        this.service = service;
        this.stats = stats;
    }

    @GetMapping
    public List<ContentResponse> getAll() {
        return service.getAll();
    }

    @GetMapping("/{id}")
    public ContentResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirement(name = "basicAuth")
    public ContentResponse create(@Valid @RequestBody ContentRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @SecurityRequirement(name = "basicAuth")
    public ContentResponse update(@PathVariable Long id, @Valid @RequestBody ContentRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = "basicAuth")
    public void delete(@PathVariable Long id) {
        service.delete(id);
        stats.delete(id);
    }

    @PostMapping("/{id}/views")
    public Map<String, Long> view(@PathVariable Long id) {
        service.get(id);
        return Map.of("views", stats.view(id));
    }

    @GetMapping("/{id}/views")
    public Map<String, Long> views(@PathVariable Long id) {
        service.get(id);
        return Map.of("views", stats.views(id));
    }
}
