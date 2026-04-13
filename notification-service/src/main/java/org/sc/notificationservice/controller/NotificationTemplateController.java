package org.sc.notificationservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.sc.common.api.ApiSuccessMetadata;
import org.sc.notificationservice.dto.NotificationDtos;
import org.sc.notificationservice.service.NotificationTemplateService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/notifications/templates")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('ADMIN') or hasAuthority('ROLE_ADMIN')")
@Tag(name = "Notification templates", description = "ADMIN-only CRUD for EMAIL/SMS templates.")
public class NotificationTemplateController {

    private final NotificationTemplateService templateService;

    @PostMapping
    @Operation(summary = "Create template", description = "See CreateTemplateRequest for field max lengths and channel.")
    @ApiSuccessMetadata(code = "NOTIFICATION_TEMPLATE_CREATED", message = "")
    public ResponseEntity<NotificationDtos.TemplateResponse> create(
            @Valid @RequestBody NotificationDtos.CreateTemplateRequest request) {
        return ResponseEntity.ok(templateService.create(request));
    }

    @GetMapping
    @Operation(summary = "List templates")
    @ApiSuccessMetadata(code = "NOTIFICATION_TEMPLATE_LISTED", message = "")
    public ResponseEntity<List<NotificationDtos.TemplateResponse>> list() {
        return ResponseEntity.ok(templateService.list());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update template", description = "Partial-style body; only non-null fields updated per service logic.")
    @ApiSuccessMetadata(code = "NOTIFICATION_TEMPLATE_UPDATED", message = "")
    public ResponseEntity<NotificationDtos.TemplateResponse> update(
            @PathVariable int id, @Valid @RequestBody NotificationDtos.UpdateTemplateRequest request) {
        return ResponseEntity.ok(templateService.update(id, request));
    }
}
