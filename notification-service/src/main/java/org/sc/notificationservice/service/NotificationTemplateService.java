package org.sc.notificationservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.sc.common.error.ServiceException;
import org.sc.notificationservice.domain.StoredTemplate;
import org.sc.notificationservice.dto.NotificationDtos;
import org.sc.notificationservice.error.NotificationProblems;
import org.sc.notificationservice.repository.NotificationTemplateJdbcRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationTemplateService {

    private final NotificationTemplateJdbcRepository templates;

    public List<NotificationDtos.TemplateResponse> list() {
        return templates.findAll().stream().map(this::map).toList();
    }

    @Transactional
    public NotificationDtos.TemplateResponse create(NotificationDtos.CreateTemplateRequest request) {
        String code = request.getCode().trim().toUpperCase();
        if (templates.existsByCode(code)) {
            throw NotificationProblems.templateCodeConflict(code);
        }
        String channel = request.getChannel().trim().toUpperCase();
        int id = templates.insert(
                code,
                request.getName().trim(),
                channel,
                request.getSubjectTemplate(),
                request.getBodyTemplate().trim());
        log.info("Created notification template id={} code={}", id, code);
        return templates.findById(id).map(this::map).orElseThrow();
    }

    @Transactional
    public NotificationDtos.TemplateResponse update(int id, NotificationDtos.UpdateTemplateRequest request) {
        StoredTemplate existing = templates.findById(id).orElseThrow(() -> NotificationProblems.templateNotFound(id));
        if (request.getName() == null
                && request.getChannel() == null
                && request.getSubjectTemplate() == null
                && request.getBodyTemplate() == null) {
            throw new ServiceException(
                    "At least one field must be provided to update a template.",
                    HttpStatus.BAD_REQUEST,
                    "NOTIFICATION_TEMPLATE_VALIDATION");
        }
        String name = request.getName() != null ? request.getName().trim() : existing.name();
        String channel =
                request.getChannel() != null ? request.getChannel().trim().toUpperCase() : existing.channel();
        String subject =
                request.getSubjectTemplate() != null ? request.getSubjectTemplate() : existing.subjectTemplate();
        String body = request.getBodyTemplate() != null ? request.getBodyTemplate().trim() : existing.bodyTemplate();
        templates.update(id, name, channel, subject, body);
        log.info("Updated notification template id={}", id);
        return templates.findById(id).map(this::map).orElseThrow();
    }

    private NotificationDtos.TemplateResponse map(StoredTemplate t) {
        return NotificationDtos.TemplateResponse.builder()
                .id(t.id())
                .code(t.code())
                .name(t.name())
                .channel(t.channel())
                .subjectTemplate(t.subjectTemplate())
                .bodyTemplate(t.bodyTemplate())
                .createdAt(t.createdAt())
                .updatedAt(t.updatedAt())
                .build();
    }
}
