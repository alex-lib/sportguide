package com.sport.service.web.controllers;

import com.sport.service.services.CatalogSubmissionService;
import com.sport.service.web.models.coach.CoachApplication;
import com.sport.service.web.models.event.EventSubmission;
import com.sport.service.web.models.place.PlaceSubmission;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("api/submissions")
@PreAuthorize("hasAnyRole('SUBSCRIBER','ADMIN')")
@ResponseStatus(HttpStatus.ACCEPTED)
@RequiredArgsConstructor
public class CatalogSubmissionController {
    private final CatalogSubmissionService submissions;

    @PostMapping(value = "/coaches", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public void coach(Authentication auth, @Valid @RequestPart("data") CoachApplication form,
                      @RequestPart("photo") MultipartFile photo) {
        submissions.submitCoach(Long.valueOf(auth.getName()), form, SubmissionPhoto.read(photo));
    }

    @PostMapping(value = "/places", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public void place(Authentication auth, @Valid @RequestPart("data") PlaceSubmission form,
                      @RequestPart("photo") MultipartFile photo) {
        submissions.submitPlace(Long.valueOf(auth.getName()), form, SubmissionPhoto.read(photo));
    }

    @PostMapping(value = "/events", consumes = MediaType.APPLICATION_JSON_VALUE)
    public void event(Authentication auth, @Valid @RequestBody EventSubmission form) {
        submissions.submitEvent(Long.valueOf(auth.getName()), form);
    }
}
