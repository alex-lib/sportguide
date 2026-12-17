package com.sport.service.web.controllers;

import com.sport.service.services.TourRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("api/assistant")
@PreAuthorize("hasAnyRole('SUBSCRIBER','ADMIN')")
@RequiredArgsConstructor
public class AssistantController {
    private final TourRecordService tourRecordService;

    @GetMapping
    public List<String> assistant(Authentication auth) {
        return tourRecordService.assistantState(Long.valueOf(auth.getName()));
    }

    @PostMapping
    public void updateAssistant(Authentication auth, @RequestParam String action) {
        tourRecordService.updateAssistant(Long.valueOf(auth.getName()), action);
    }
}
