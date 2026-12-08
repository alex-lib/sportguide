package com.sport.service.dto;

import com.sport.service.entities.enums.coach.Sex;
import com.sport.service.entities.enums.common.SportType;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class CoachDto {
    private Long chatId;
    private Step step = Step.SUBSCRIBER;
    private Long subscriberId;
    private String name;
    private List<SportType> sportTypes = new ArrayList<>();
    private String description;
    private Integer age;
    private Sex sex;
    private Integer yearsOfExperience;
    private String education;
    private String phoneNumber;
    private List<String> workPlacesNames = new ArrayList<>();
    private Short monthsForSubscriptionToBeCoach;
    private Boolean showInWeb;

    public enum Step {
        SUBSCRIBER,
        NAME,
        SPORTS,
        DESCRIPTION,
        AGE,
        SEX,
        EXPERIENCE,
        EDUCATION,
        PHONE,
        WORK_PLACES,
        MONTHS,
        VISIBILITY,
        PHOTO
    }
}
