package com.sport.service.web.controllers;

import com.sport.service.services.CatalogSubmissionService;
import com.sport.service.web.models.coach.CoachApplication;
import com.sport.service.web.models.event.EventSubmission;
import com.sport.service.web.models.place.PlaceSubmission;

import com.sport.service.web.models.coach.CoachReview;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import java.util.List;
import java.util.Map;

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
@RequiredArgsConstructor
public class CatalogSubmissionController {
    private final CatalogSubmissionService submissions;

    @ResponseStatus(HttpStatus.ACCEPTED)
    @PostMapping(value = "/coaches", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public void coach(Authentication auth, @Valid @RequestPart("data") CoachApplication form,
                      @RequestPart("photo") MultipartFile photo) {
        submissions.submitCoach(Long.valueOf(auth.getName()), form, SubmissionPhoto.read(photo));
    }

    @ResponseStatus(HttpStatus.ACCEPTED)
    @PostMapping(value = "/places", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public void place(Authentication auth, @Valid @RequestPart("data") PlaceSubmission form,
                      @RequestPart("photo") MultipartFile photo) {
        submissions.submitPlace(Long.valueOf(auth.getName()), form, SubmissionPhoto.read(photo));
    }

    @ResponseStatus(HttpStatus.ACCEPTED)
    @PostMapping(value = "/events", consumes = MediaType.APPLICATION_JSON_VALUE)
    public void event(Authentication auth, @Valid @RequestBody EventSubmission form) {
        submissions.submitEvent(Long.valueOf(auth.getName()), form);
    }

    @GetMapping("/coaches/mine")
    public CoachReview.Status status(Authentication auth) {
        return submissions.status(Long.valueOf(auth.getName()));
    }

    @GetMapping("/coaches/{id}/edit")
    public CoachReview.Profile edit(Authentication auth, @PathVariable Long id) {
        return submissions.editForm(Long.valueOf(auth.getName()), id);
    }

    @PostMapping(value = "/coaches/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void changes(Authentication auth, @PathVariable Long id, @RequestParam Long version,
                        @Valid @RequestPart("data") CoachApplication form,
                        @RequestPart(value = "photo", required = false) MultipartFile photo) {
        submissions.submitChanges(Long.valueOf(auth.getName()), id, version, form, photo == null ? null : SubmissionPhoto.read(photo));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(value = "/coaches/publish", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> publishCoach(@RequestParam short months, @Valid @RequestPart("data") CoachApplication form,
                                          @RequestPart("photo") MultipartFile photo) {
        return Map.of("id", submissions.publishCoach(form, SubmissionPhoto.read(photo), months));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(value = "/places/publish", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> publishPlace(@Valid @RequestPart("data") PlaceSubmission form,
                                          @RequestPart("photo") MultipartFile photo) {
        return Map.of("id", submissions.publishPlace(form, SubmissionPhoto.read(photo)));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/coaches/reviews")
    public List<CoachReview> reviews() {
        return submissions.reviews();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/coaches/reviews/{id}/photo")
    public ResponseEntity<byte[]> photo(@PathVariable Long id) {
        byte[] bytes = submissions.reviewPhoto(id);
        if (bytes == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(SubmissionPhoto.type(bytes)).body(bytes);
    }

    public record Decision(boolean approve, String reason) {}

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/coaches/reviews/{id}")
    public ResponseEntity<Void> decide(Authentication auth, @PathVariable Long id, @RequestBody Decision decision) {
        if (!decision.approve() && decision.reason() == null) throw new IllegalArgumentException("Укажите причину отказа.");
        if (!submissions.decideCoach(Long.valueOf(auth.getName()), id, decision.approve() ? null : decision.reason())) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
        return ResponseEntity.noContent().build();
    }
}
