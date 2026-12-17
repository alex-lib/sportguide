package com.sport.service.web.models;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sport.service.configurations.ObjectMapperConfiguration;
import com.sport.service.entities.Event;
import com.sport.service.web.models.event.EventUpdateResponse;
import com.sport.service.web.models.joint_training.JointTrainingResponse;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;

class EditingScheduleJsonTest {
    private final ObjectMapper json = new ObjectMapperConfiguration().objectMapper();
    private final LocalDate date = LocalDate.of(2027, 1, 5);
    private final LocalTime time = LocalTime.of(9, 5);

    @Test
    void eventEditorReceivesCalendarDateAndTimeAsStrings() {
        var event = Event.builder().date(date).time(time.withSecond(15)).build();
        var response = json.valueToTree(EventUpdateResponse.from(event));
        assertThat(response.get("date").textValue()).isEqualTo("2027-01-05");
        assertThat(response.get("time").textValue()).isEqualTo("09:05:15");
    }

    @Test
    void jointTrainingEditorReceivesCalendarDateAndTimeAsStrings() {
        var training = new JointTrainingResponse();
        training.setDate(date);
        training.setTime(time);
        var response = json.valueToTree(training);
        assertThat(response.get("date").textValue()).isEqualTo("2027-01-05");
        assertThat(response.get("time").textValue()).isEqualTo("09:05");
    }
}
