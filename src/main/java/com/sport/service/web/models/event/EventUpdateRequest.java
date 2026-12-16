package com.sport.service.web.models.event;

import com.sport.service.entities.enums.common.District;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

public record EventUpdateRequest(
        @NotNull Long version,
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 10000) String description,
        @NotNull LocalDate date,
        LocalTime time,
        @NotNull District district,
        @NotBlank @Size(max = 255) String address,
        @NotBlank @Size(max = 255) String placeName,
        @Size(max = 2000) String link,
        @Size(max = 100) String coordinates) {
    @AssertTrue(message = "Укажите конкретный район")
    public boolean isDistrictValid() {
        return district != District.ALL_DISTRICTS;
    }

    @AssertTrue(message = "Ссылка должна начинаться с https:// или http://")
    public boolean isLinkValid() {
        return LocationValidation.link(link);
    }

    @AssertTrue(message = "Координаты: широта, долгота (например, 51.65, 39.15)")
    public boolean isCoordinatesValid() {
        return LocationValidation.coordinates(coordinates);
    }
}
