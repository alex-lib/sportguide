package com.sport.service.web.models.place;

import com.sport.service.dto.PlaceDto;
import com.sport.service.entities.enums.common.District;
import com.sport.service.entities.enums.place.PlaceType;
import com.sport.service.entities.enums.place.SubDistrict;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PlaceSubmission(
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 1500) String description,
        @NotNull District district,
        SubDistrict subdistrict,
        @NotNull PlaceType placeType,
        @NotNull Boolean outdoor,
        @NotBlank @Size(max = 255) String address,
        @Size(max = 600) String webSite,
        @NotBlank @Size(max = 100) String coordinates) {

    public PlaceDto toPlace(byte[] photo) {
        return new PlaceDto(district, subdistrict, placeType, outdoor, name.strip(), address.strip(),
                description.strip(), webSite, null, photo, coordinates, 0);
    }
}
