package com.sport.service.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.sport.service.entities.enums.common.District;
import com.sport.service.entities.enums.place.PlaceType;
import com.sport.service.entities.enums.place.SubDistrict;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.net.URI;
import java.util.regex.Pattern;

@Data
@AllArgsConstructor
@NoArgsConstructor
@ToString
public class PlaceDto {
    private static final Pattern COORDINATES = Pattern.compile("([+-]?\\d+(?:\\.\\d+)?)\\s*,\\s*([+-]?\\d+(?:\\.\\d+)?)");

    @NotNull private District district;
    private SubDistrict subdistrict;
    @NotNull private PlaceType placeType;
    @NotNull private Boolean outdoor;

    @NotBlank
    @Size(max = 255)
    private String name;

    @NotBlank
    @Size(max = 255)
    private String address;

    @Size(max = 10000)
    private String description;

    @Size(max = 2000)
    private String webSite;

    private String photoUrl;
    @ToString.Exclude private byte[] photo;

    @Size(max = 100)
    private String coordinates;

    private int step = 0;

    @JsonIgnore
    @AssertTrue(message = "Укажите конкретный район и подрайон")
    public boolean isDistrictValid() {
        return district != District.ALL_DISTRICTS && subdistrict != SubDistrict.ALL_SUBDISTRICTS;
    }

    @JsonIgnore
    @AssertTrue(message = "Проверьте ссылку и координаты: широта, долгота")
    public boolean isLocationValid() {
        try {
            if (webSite != null && !webSite.isBlank() && !"-".equals(webSite)) {
                URI uri = URI.create(webSite);
                if (!("https".equalsIgnoreCase(uri.getScheme())
                                || "http".equalsIgnoreCase(uri.getScheme()))
                        || uri.getHost() == null) return false;
            }
            if (coordinates == null) return false;
            var pair = COORDINATES.matcher(coordinates.strip());
            return pair.matches()
                    && Math.abs(Double.parseDouble(pair.group(1))) <= 90
                    && Math.abs(Double.parseDouble(pair.group(2))) <= 180;
        } catch (RuntimeException exception) {
            return false;
        }
    }
}
