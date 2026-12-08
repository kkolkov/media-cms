package com.cms.media.controller;

import com.cms.media.dto.RegisterRequest;
import com.cms.media.service.UserService;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import java.security.Principal;
import java.util.Map;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserService service;

    public AuthController(UserService service) {
        this.service = service;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> register(@Valid @RequestBody RegisterRequest request) {
        service.register(request);
        return Map.of("username", request.username());
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "basicAuth")
    public Map<String, String> me(Principal principal) {
        return Map.of("username", principal.getName());
    }
}
