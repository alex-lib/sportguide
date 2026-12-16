package com.sport.service.web.models.coach;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.sport.service.entities.enums.coach.Sex;
import com.sport.service.entities.enums.common.SportType;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CoachApplication(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Pattern(regexp = "@[a-zA-Z0-9_]{5,32}") String username,
        @NotEmpty @Size(max = 28) List<@NotNull SportType> sportTypes,
        @NotNull @Min(18) @Max(120) Integer age,
        @NotNull Sex sex,
        @NotNull @Min(0) @Max(100) Integer yearsOfExperience,
        @NotBlank @Size(max = 800) String education,
        @NotBlank @Pattern(regexp = "\\+7[0-9]{10}") String phoneNumber,
        @NotBlank @Size(max = 700) String description,
        @NotNull @Size(max = 10) List<@NotNull @Positive Long> workPlaceIds,
        @Size(max = 500) String otherWorkPlaces) {

    @JsonIgnore
    @AssertTrue
    public boolean isProfileValid() {
        return sportTypes != null && sportTypes.stream().distinct().count() == sportTypes.size()
                && age != null && yearsOfExperience != null && yearsOfExperience <= age
                && workPlaceIds != null && workPlaceIds.stream().distinct().count() == workPlaceIds.size()
                && (!workPlaceIds.isEmpty() || otherWorkPlaces != null && !otherWorkPlaces.isBlank());
    }
}
