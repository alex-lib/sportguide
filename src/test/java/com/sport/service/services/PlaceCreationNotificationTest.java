package com.sport.service.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sport.service.configurations.MinioService;
import com.sport.service.dto.PlaceDto;
import com.sport.service.entities.Place;
import com.sport.service.mappers.place.PlaceMapper;
import com.sport.service.repositories.PlaceRepository;
import com.sport.service.store.notifications.Notification;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

class PlaceCreationNotificationTest {
    @Test
    void publishesPlaceAnnouncementCreatedFromTemplate() {
        var repository = mock(PlaceRepository.class);
        var mapper = mock(PlaceMapper.class);
        var events = mock(ApplicationEventPublisher.class);
        var creator = mock(NotificationCreatorService.class);
        var service =
                new PlaceService(repository, mapper, mock(MinioService.class), events, creator);
        var dto = new PlaceDto();
        var place = Place.builder().id(42L).name("Зал").build();
        when(mapper.placeDtoToPlace(dto)).thenReturn(place);
        when(creator.createNewPlaceNotification(place)).thenReturn("Объявление о месте");
        service.create(dto);
        var announcement = ArgumentCaptor.forClass(Notification.class);
        verify(events).publishEvent(announcement.capture());
        assertEquals(Notification.NotificationType.PLACE, announcement.getValue().getType());
        assertEquals("Объявление о месте", announcement.getValue().getMessage());
        verify(creator).createNewPlaceNotification(place);
    }
}
