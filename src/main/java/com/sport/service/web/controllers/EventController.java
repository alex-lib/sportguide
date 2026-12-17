package com.sport.service.web.controllers;

import com.sport.service.services.EventService;
import com.sport.service.web.models.event.EventUpdateRequest;
import com.sport.service.web.models.event.EventUpdateResponse;
import com.sport.service.web.models.event.ListEventResponse;

import com.sport.service.web.models.CatalogPagination;
import com.sport.service.web.models.event.EventSubmission;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("api/events")
@RequiredArgsConstructor
public class EventController {
    private final EventService eventService;

    @GetMapping("/permissions")
    @PreAuthorize("hasAnyRole('SUBSCRIBER','ADMIN')")
    public Map<String, Boolean> permissions(Authentication authentication) {
        return Map.of(
                "canEdit",
                authentication.getAuthorities().stream()
                        .anyMatch(role -> role.getAuthority().equals("ROLE_ADMIN")));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public EventUpdateResponse getForEditing(@PathVariable Long id) {
        return eventService.getForEditing(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> create(@Valid @RequestBody EventSubmission request) {
        return Map.of("id", eventService.publishSubmission(request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        eventService.deleteEvent(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public EventUpdateResponse update(
            @PathVariable Long id, @Valid @RequestBody EventUpdateRequest request) {
        return eventService.updateEvent(id, request);
    }

    @PreAuthorize("hasAnyRole('SUBSCRIBER','ADMIN')")
    @GetMapping
    public ListEventResponse getAllEvents(
            @RequestParam(required = false) String district,
            @RequestParam(required = false) String date,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Integer page,
            @RequestParam(defaultValue = "20") int size) {
        if (page != null) return eventService.findAllEventsWithFilter(district, date, search, CatalogPagination.request(page, size));
        return eventService.findAllEventsWithFilter(district, date, search);
    }
}
