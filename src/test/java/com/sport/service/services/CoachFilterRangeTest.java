package com.sport.service.services;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.sport.service.bot.constants.CommandsConstants;
import com.sport.service.configurations.MinioService;
import com.sport.service.entities.enums.coach.Sex;
import com.sport.service.entities.enums.common.SportType;
import com.sport.service.mappers.coach.CoachMapper;
import com.sport.service.repositories.CoachRepository;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;

class CoachFilterRangeTest {
    private final CoachRepository repository = mock(CoachRepository.class);
    private final CoachService service =
            new CoachService(
                    repository,
                    mock(SubscriberService.class),
                    mock(PlaceService.class),
                    mock(TrainingProgramService.class),
                    mock(MinioService.class),
                    mock(CoachMapper.class),
                    mock(ApplicationEventPublisher.class),
                    mock(NotificationCreatorService.class));

    @Test
    void rangesReachDatabaseTogetherWithOtherFilters() {
        service.findAllCoaches(
                List.of("FITNESS"),
                null,
                CommandsConstants.CALLBACK_FEMALE,
                null,
                "имя",
                false,
                25,
                40,
                0,
                10);
        verify(repository)
                .findWithFilters(
                        List.of(SportType.FITNESS), Sex.FEMALE, null, null, "имя", 25, 40, 0, 10);
    }

    @Test
    void openEndedRangesAndZeroExperienceAreSupported() {
        service.findAllCoaches(null, null, null, null, null, false, null, 35, 0, null);
        verify(repository).findWithFilters(null, null, null, null, null, null, 35, 0, null);
        service.findAllCoaches(null, null, null, null, null, false, 18, null, null, 0);
        verify(repository).findWithFilters(null, null, null, null, null, 18, null, null, 0);
    }

    @Test
    void invalidRangesNeverQueryDatabase() {
        for (Integer[] range :
                new Integer[][] {
                    {40, 20, null, null},
                    {17, null, null, null},
                    {null, 101, null, null},
                    {null, null, -1, null},
                    {null, null, 7, 3},
                    {null, null, null, 81}
                }) {
            assertThrows(
                    IllegalArgumentException.class,
                    () ->
                            service.findAllCoaches(
                                    null, null, null, null, null, false, range[0], range[1],
                                    range[2], range[3]));
        }
        verifyNoInteractions(repository);
    }

    @Test
    void existingExactFiltersRemainCompatible() {
        service.findAllCoaches(null, 33, CommandsConstants.CALLBACK_MALE, 8, null);
        verify(repository).findWithFilters(null, Sex.MALE, 33, 8, null, null, null, null, null);
    }
}
