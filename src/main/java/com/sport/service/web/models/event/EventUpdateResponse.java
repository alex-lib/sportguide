package com.sport.service.web.models.event;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.sport.service.entities.Event;
import com.sport.service.entities.enums.common.District;

import java.time.LocalDate;
import java.time.LocalTime;

public record EventUpdateResponse(
        Long id,
        Long version,
        String name,
        String description,
        @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate date,
        @JsonFormat(shape = JsonFormat.Shape.STRING) LocalTime time,
        District district,
        String address,
        String placeName,
        String link) {
    public static EventUpdateResponse from(Event event) {
        return new EventUpdateResponse(
                event.getId(),
                event.getVersion(),
                event.getName(),
                event.getDescription(),
                event.getDate(),
                event.getTime(),
                event.getDistrict(),
                event.getAddress(),
                event.getPlaceName(),
                event.getLink());
    }
}
