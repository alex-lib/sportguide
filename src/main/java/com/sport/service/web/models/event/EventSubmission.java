package com.sport.service.web.models.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.sport.service.entities.enums.common.District;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

@JsonIgnoreProperties("coordinates")
public record EventSubmission(
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 1500) String description,
        @NotNull LocalDate date,
        @NotNull LocalTime time,
        @NotNull District district,
        @NotBlank @Size(max = 255) String address,
        @NotBlank @Size(max = 255) String placeName,
        @Size(max = 600) String link) {

    @JsonIgnore
    @AssertTrue
    public boolean isLocationValid() {
        return district != District.ALL_DISTRICTS && LocationValidation.link(link);
    }
}
