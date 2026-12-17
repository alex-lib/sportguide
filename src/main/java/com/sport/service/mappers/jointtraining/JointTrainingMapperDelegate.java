package com.sport.service.mappers.jointtraining;

import com.sport.service.entities.JointTraining;
import com.sport.service.entities.Subscriber;
import com.sport.service.entities.enums.common.District;
import com.sport.service.entities.enums.common.SportType;
import com.sport.service.mappers.string.DistrictStringMapper;
import com.sport.service.mappers.string.SportTypeStringMapper;
import com.sport.service.web.models.joint_training.CreateJointTrainingRequest;
import com.sport.service.web.models.joint_training.JointTrainingResponse;
import com.sport.service.web.models.joint_training.ListJointTrainingResponse;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public abstract class JointTrainingMapperDelegate implements JointTrainingMapper {
    @Override
    public ListJointTrainingResponse jointTrainingListToListJointTrainingResponse(List<JointTraining> jointTrainings, Subscriber viewer) {
        List<JointTrainingResponse> jointTrainingResponses = new ArrayList<>();

        for (JointTraining jointTraining : jointTrainings) {
            String sportTypeString = SportTypeStringMapper
                    .listSportTypeEnumToListSportTypeString(List.of(jointTraining.getSportType())).getFirst();
            String districtString = DistrictStringMapper.districtEnumToDistrictString(jointTraining.getDistrict());
            Subscriber author = jointTraining.getSubscriber();
            String username = author == null ? null : author.getUsername();
            String linkToChatWithCreator = username == null || username.isBlank() ? null : "https://t.me/" + username;

            jointTrainingResponses.add(new JointTrainingResponse(
                    jointTraining.getId(),
                    jointTraining.getTitle(),
                    jointTraining.getDescription(),
                    jointTraining.getDate(),
                    jointTraining.getTime(),
                    sportTypeString,
                    jointTraining.getPlaceName(),
                    districtString,
                    jointTraining.getAddress(),
                    jointTraining.getCreatorName(),
                    jointTraining.getPhoneNumber(),
                    linkToChatWithCreator,
                    jointTraining.canBeManagedBy(viewer)));
        }
        return new ListJointTrainingResponse(jointTrainingResponses);
    }

    @Override
    public JointTraining createJointTrainingRequestToJointTraining(CreateJointTrainingRequest request, Subscriber subscriber) {
        String sportTypeRaw = request.getSportType();
        SportType sportType = SportType.valueOf(sportTypeRaw);
        District district = DistrictStringMapper.districtStringToDistrictEnumFromWeb(String.valueOf(Objects.requireNonNull(request.getDistrict())));

        return JointTraining.builder()
                .title(request.getTitle())
                .description(request.getDescription())
                .date(LocalDate.parse(request.getDate()))
                .time(LocalTime.parse(Objects.requireNonNull(request.getTime())))
                .sportType(sportType)
                .subscriber(subscriber)
                .placeName(request.getPlaceName())
                .district(district)
                .address(request.getAddress())
                .creatorName(request.getCreatorName())
                .phoneNumber(request.getPhoneNumber())
                .build();
    }
}