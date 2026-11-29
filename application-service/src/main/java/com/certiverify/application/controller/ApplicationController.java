package com.certiverify.application.controller;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.certiverify.application.dto.ApplicationRequest;
import com.certiverify.application.dto.ApplicationResponse;
import com.certiverify.application.dto.StatusHistoryResponse;
import com.certiverify.application.service.ApplicationService;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/applications")
public class ApplicationController {

    private final ApplicationService service;

    public ApplicationController(
            ApplicationService service) {

        this.service = service;
    }

    /** 201 Created + Location header. */
    @PostMapping
    public ResponseEntity<ApplicationResponse> create(
            @Valid
            @RequestBody
            ApplicationRequest request) {

        ApplicationResponse created = service.create(request);

        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.getId())
                .toUri();

        return ResponseEntity.created(location).body(created);
    }

    /** Optional filters: ?status=VALID&institutionName=abc */
    @GetMapping
    public ResponseEntity<List<ApplicationResponse>> getAll(
            @RequestParam(name = "status", required = false)
            String status,

            @RequestParam(name = "institutionName", required = false)
            String institutionName) {

        return ResponseEntity.ok(
                service.search(status, institutionName)
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApplicationResponse> getById(
            @PathVariable("id") Long id) {

        return ResponseEntity.ok(
                service.getById(id)
        );
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<List<StatusHistoryResponse>> getHistory(
            @PathVariable("id") Long id) {

        return ResponseEntity.ok(
                service.getHistory(id)
        );
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApplicationResponse> update(
            @PathVariable("id") Long id,

            @Valid
            @RequestBody
            ApplicationRequest request) {

        return ResponseEntity.ok(
                service.update(id, request)
        );
    }

    /** ADMIN only (enforced in SecurityConfig). */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable("id") Long id) {

        service.delete(id);

        return ResponseEntity.noContent().build();
    }
}
