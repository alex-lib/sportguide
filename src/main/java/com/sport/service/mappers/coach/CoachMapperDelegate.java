package com.sport.service.mappers.coach;

import com.sport.service.entities.Coach;
import com.sport.service.entities.Place;
import com.sport.service.entities.Subscriber;
import com.sport.service.entities.enums.coach.Sex;
import com.sport.service.entities.enums.common.SportType;
import com.sport.service.mappers.place.PlaceMapper;
import com.sport.service.mappers.string.SexStringMapper;
import com.sport.service.mappers.string.SportTypeStringMapper;
import com.sport.service.web.models.coach.CoachRequest;
import com.sport.service.web.models.coach.CoachResponse;
import com.sport.service.web.models.coach.ListCoachResponse;

import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public abstract class CoachMapperDelegate implements CoachMapper {

    @Autowired private PlaceMapper placeMapper;

    @Override
    public Coach coachRequestToCoach(
            CoachRequest request, String photoUrl, Subscriber subscriber, List<Place> workPlaces) {

        LocalDate dateForSubscriptionToBeCoach =
                LocalDate.now().plusMonths(request.getMonthsForSubscriptionToBeCoach());
        Sex sex = SexStringMapper.sexStringToSexEnum(request.getSex());

        List<SportType> sportTypesEnum =
                SportTypeStringMapper.listSportTypeStringToListSportTypeEnum(
                        request.getSportTypes());

        return Coach.builder()
                .subscriber(subscriber)
                .name(request.getName())
                .sportTypes(sportTypesEnum)
                .description(request.getDescription())
                .age(request.getAge())
                .sex(sex)
                .yearsOfExperience(request.getYearsOfExperience())
                .education(request.getEducation())
                .phoneNumber(request.getPhoneNumber())
                .workPlaces(workPlaces)
                .otherWorkPlaces(request.getOtherWorkPlaces())
                .photoUrl(photoUrl)
                .monthsForSubscriptionToBeCoach(request.getMonthsForSubscriptionToBeCoach())
                .createdAt(LocalDate.now())
                .expiredDateForSubscriptionToBeCoach(dateForSubscriptionToBeCoach)
                .showInWeb(request.getShowInWeb())
                .build();
    }

    @Override
    public CoachRequest coachToRequest(Coach coach) {
        CoachRequest request = new CoachRequest();
        request.setSubscriberId(coach.getSubscriber().getId());
        request.setSubscriberUsername(coach.getSubscriber().getUsername());
        request.setName(coach.getName());
        request.setDescription(coach.getDescription());
        request.setSportTypes(
                SportTypeStringMapper.listSportTypeEnumToListSportTypeString(
                        coach.getSportTypes()));
        request.setAge(coach.getAge());
        request.setSex(coach.getSex() == Sex.MALE ? "Мужчина" : "Женщина");
        request.setYearsOfExperience(coach.getYearsOfExperience());
        request.setEducation(coach.getEducation());
        request.setPhoneNumber(coach.getPhoneNumber());
        request.setOtherWorkPlaces(coach.getOtherWorkPlaces());
        request.setWorkPlacesNames(coach.getWorkPlaces().stream().map(Place::getName).toList());
        request.setMonthsForSubscriptionToBeCoach(coach.getMonthsForSubscriptionToBeCoach());
        request.setShowInWeb(coach.getShowInWeb());
        request.setPhotoUrl(coach.getPhotoUrl());
        return request;
    }

    @Override
    public ListCoachResponse listCoachToListCoachResponse(List<Coach> coaches) {
        List<CoachResponse> coachResponses = new ArrayList<>();

        for (Coach coach : coaches) {
            List<String> sportTypesStrings =
                    SportTypeStringMapper.listSportTypeEnumToListSportTypeString(
                            coach.getSportTypes());
            String sexString = SexStringMapper.sexEnumToSexString(coach.getSex());
            List<String> workPlacesName =
                    coach.getWorkPlaces().stream().map(Place::getName).toList();
            String telegramUsername = coach.getSubscriber().getUsername();
            String link =
                    String.format(
                            "[@%s](%s)", telegramUsername, "https://t.me/" + telegramUsername);

            coachResponses.add(
                    CoachResponse.builder()
                            .id(coach.getId())
                            .name(coach.getName())
                            .sportTypes(sportTypesStrings)
                            .description(coach.getDescription())
                            .age(coach.getAge())
                            .sex(sexString)
                            .yearsOfExperience(coach.getYearsOfExperience())
                            .education(coach.getEducation())
                            .phoneNumber(coach.getPhoneNumber())
                            .workPlacesNames(workPlacesName)
                            .otherWorkPlaces(coach.getOtherWorkPlaces())
                            .workPlaces(
                                    coach.getWorkPlaces().isEmpty()
                                            ? List.of()
                                            : placeMapper
                                                    .listPlaceToListPlaceResponse(
                                                            coach.getWorkPlaces())
                                                    .getList())
                            .photoUrl(coach.getPhotoUrl())
                            .telegramUsername(link)
                            .build());
        }
        return new ListCoachResponse(coachResponses);
    }
}
